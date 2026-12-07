#!/usr/bin/env python3
import glob
import os
import re
import subprocess
import sys
import tempfile
import zipfile

API_CLASS = re.compile(r"^com\.luxmap\..*Api$")
OBJECT_TYPE = re.compile(r"<[+-]?Ljava/lang/Object;>")


def read_mapping(path):
    apis = {}
    current = None
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            if line[0] not in " #":
                if " -> " not in line:
                    continue
                original, obfuscated = line.rstrip(":\n").split(" -> ")
                descriptor = "L" + obfuscated.replace(".", "/") + ";"
                current = original if API_CLASS.match(original) else None
                if current:
                    apis[descriptor] = {"name": original, "methods": {}}
                    current_descriptor = descriptor
            elif current:
                match = re.match(r"\s+\S+ (\w+)\(.*\) -> (\w+)", line)
                if match:
                    apis[current_descriptor]["methods"][match.group(2)] = match.group(1)
    return apis


def find_dexdump():
    root = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not root:
        sys.exit("dexdump not given and ANDROID_HOME is not set")
    candidates = sorted(glob.glob(os.path.join(root, "build-tools", "*", "dexdump*")))
    if not candidates:
        sys.exit("no dexdump under " + root)
    return candidates[-1]


def signatures(apk, dexdump, apis):
    found = []
    with tempfile.TemporaryDirectory() as workdir, zipfile.ZipFile(apk) as archive:
        for entry in archive.namelist():
            if not re.fullmatch(r"classes\d*\.dex", entry):
                continue
            dex = os.path.join(workdir, entry)
            with open(dex, "wb") as out:
                out.write(archive.read(entry))
            dump = subprocess.run(
                [dexdump, "-a", dex], capture_output=True, text=True, encoding="utf-8", errors="replace", check=True
            ).stdout
            for block in re.split(r"\nClass #\d+ annotations:\n", dump)[1:]:
                descriptor = re.search(r"Class descriptor\s+: '([^']+)'", block)
                if not descriptor or descriptor.group(1) not in apis:
                    continue
                api = apis[descriptor.group(1)]
                pattern = r"Annotations on method #\d+ '(\w+)'\n(.*?)(?=\nAnnotations on|\n\n|\nClass #)"
                for method in re.finditer(pattern, block, re.S):
                    value = re.search(r"Signature;? value=\{([^}]*)\}", method.group(2))
                    signature = "".join(re.findall(r'"([^"]*)"', value.group(1))) if value else None
                    found.append((api["name"], api["methods"].get(method.group(1), method.group(1)), signature))
    return found


def main():
    if len(sys.argv) < 3:
        sys.exit("usage: check_r8_api_types.py <apk> <mapping.txt> [dexdump]")
    apk, mapping = sys.argv[1], sys.argv[2]
    dexdump = sys.argv[3] if len(sys.argv) > 3 else find_dexdump()
    apis = read_mapping(mapping)
    if not apis:
        sys.exit("no Retrofit API interfaces found in the mapping file: wrong file, or R8 not applied")
    methods = signatures(apk, dexdump, apis)
    if not methods:
        sys.exit("no API method signatures found in the APK: refusing to pass a check that looked at nothing")
    broken = [m for m in methods if m[2] is None or OBJECT_TYPE.search(m[2])]
    print(f"checked {len(methods)} methods in {len(apis)} API interfaces")
    for api, name, signature in broken:
        reason = "generic signature stripped" if signature is None else "type reduced to Object"
        print(f"BROKEN {api}.{name}: {reason}")
    if broken:
        print("R8 changed a Retrofit response type; Retrofit would fail at runtime. Add a keep rule for the class.")
        sys.exit(1)


if __name__ == "__main__":
    main()
