package com.luxmap.core.security

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Base64

internal fun jwtSubject(token: String): String? = jwtClaim(token, "sub")

fun jwtRole(token: String): String? = jwtClaim(token, "role")

private fun jwtClaim(
    token: String,
    name: String,
): String? =
    runCatching {
        val payload = token.split('.').getOrNull(1) ?: return null
        val json = String(Base64.getUrlDecoder().decode(payload.trimEnd('=')), Charsets.UTF_8)
        (Json.parseToJsonElement(json).jsonObject[name] as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()
