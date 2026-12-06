# Bản đồ mobile khớp Web GIS — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bản đồ mobile (F12) và chi tiết cột hiển thị trạng thái cột, mạch điện, mã thực địa và thông tin cột giống Web GIS.

**Architecture:** Thêm trạng thái hiển thị `PoleLampState` gộp `fixture_status` với `power_state` của mạch, giống `poleLampState()` của web. Repository bản đồ phát dữ liệu bản đồ trước, rồi phát lần hai sau khi ghép mã `external_ref` và sức khoẻ mạch từ `/assets/*`; lỗi ở bước ghép không làm hỏng bản đồ. Chi tiết cột đọc thêm `power_state`, `asset_photos`, thông số bộ đèn và gọi `/assets/poles/{id}` để lấy mã thực địa và cờ vị trí nhạy cảm.

**Tech Stack:** Kotlin, Jetpack Compose, MapLibre Native, Retrofit + kotlinx.serialization, Hilt, JUnit + MockK + Turbine, Compose UI Test.

**Spec:** Không có file spec riêng. Nguồn là bản review bản đồ ngày 2026-12-06 (đối chiếu `luxmap-web` `origin/dev` 60bc37c..e8985af) và bốn quyết định của chủ dự án ghi ở Global Constraints. Mã backend đọc tại `luxmap_backend` `origin/dev` 70840e1.

## Global Constraints

- Phạm vi: mục 1–6 của bản review. Không đổi huy hiệu gần trường/cầu, màu tuyến đường, kiểu marker 3D, bộ lọc theo tuyến, biểu đồ lux (quyết định giữ bản đồ ngày 2026-11-25 vẫn áp dụng cho các mục này).
- Cột `fixture_status = normal` hiện theo mạch: `power_state = on` → "Đang bật" xanh, `off` → "Đang tắt" trắng, còn lại → "Đang bật" xanh. `dim`, `out`, `unknown` luôn theo `fixture_status`.
- Nhãn trạng thái cột giống hệt web: `Đang bật` · `Đang tắt` · `Đèn mờ` · `Hỏng` · `Chưa quét`. Nhãn nút lọc (đếm theo `fixture_status`): `Bình thường` · `Đèn mờ` · `Hỏng` · `Chưa quét`.
- Bộ lọc, chip "cần xử lý" và màu cụm vẫn đếm theo `fixture_status`, không theo trạng thái hiển thị.
- Sức khoẻ mạch lấy từ `GET /api/v1/assets/feeders`: `power_state ∈ normal|warning|incident|offline|repairing|unknown`, `lamp_state ∈ on|off|unknown`. Nhãn sức khoẻ: Bình thường, Cảnh báo, Sự cố (cả `incident` và `offline`), Đang sửa, Chưa có IoT. Nhãn bật/tắt: Đang bật, Đang tắt, Chưa rõ.
- Màu đường mạch: `normal` + `lamp off` → `#F8FAFC`; còn lại theo sức khoẻ: normal `#10B981`, warning `#F59E0B`, incident/offline `#EF4444`, repairing `#0EA5E9`, unknown hoặc chưa có dữ liệu `#94A3B8`. Viền dưới `#0F172A`, độ mờ 0.55.
- Bật/tắt của một mạch: lấy `lamp_state` từ `/assets/feeders` nếu mạch có trong danh sách đó; nếu không có, lấy `power_state` của `/map/cabinets`.
- Tủ điện luôn dùng icon thường, không đổi sang đỏ khi có mạch tắt.
- Mã hiển thị: `external_ref` nếu có, không thì mã nội bộ. Định danh, route, khoá cache vẫn là mã nội bộ. Tìm kiếm khớp mã hiển thị và tên.
- `/assets/*` phân trang, `page_size` tối đa 200; đọc `total` để biết khi nào dừng.
- Không còn dòng "Thiết bị IoT" ở xem nhanh và chi tiết cột (backend luôn trả `has_iot_node = false`).
- Badge "Đang tắt" dùng token riêng `LuxTheme.status.lampOff`; badge sức khoẻ mạch dùng `LuxTheme.status.feeder`. Không viết `Color(0x…)` trong `feature/` trừ `core/map/MapMarkerColors.kt`.
- Không thêm comment mới vào code. Commit tiếng Anh, `type(scope): description`, mỗi commit ≤ 400 dòng. Nhánh `fix/map-web-parity` tạo từ `dev`, PR vào `dev`.
- Chạy test JVM theo lệnh trong từng task; không tự chạy toàn bộ `testLocalDebugUnitTest` nếu chưa hỏi.

## Review Focus

- Mạch vừa đổi trạng thái giữa hai lần tải: cột và đường mạch phải cùng nguồn dữ liệu của lần tải gần nhất, không lẫn hai lần.
- `/assets/*` trả 403/timeout hoặc trang giữa chừng lỗi: bản đồ vẫn hiện từ lần phát đầu, mã giữ mã nội bộ, không báo lỗi toàn màn.
- Cột không có trong `/assets/poles` (dữ liệu hiệu chuẩn, khác xã): mã hiển thị lùi về `pole_id`, tìm theo `pole_id` vẫn ra.
- Mạch có trong `/map/cabinets` nhưng không có trong `/assets/feeders`: badge sức khoẻ ẩn, đường tô xám, bật/tắt theo `/map/cabinets`.
- Tuổi thọ bộ đèn thiếu giờ định mức hoặc giờ chạy, hoặc số không hữu hạn: không hiện dòng tuổi thọ, không hiện số bịa.

---

## Cấu trúc file

| File | Trách nhiệm |
|---|---|
| `core/theme/ExtendedColors.kt` | Thêm `FeederHealth`, `lampOff`, `feeder` vào `LuxStatusColors` |
| `core/map/PoleLampState.kt` (mới) | Enum `PoleLampState`, giá trị gửi lên GeoJSON, id icon |
| `core/map/MapMarkerIcons.kt`, `core/map/MapMarkerColors.kt` | Icon cột tắt, màu đường mạch, bỏ icon tủ lỗi |
| `res/drawable/ic_marker_off.xml` (mới) | Marker cột "Đang tắt" |
| `feature/map/data/PoleMarker.kt`, `dto/PoleFeatureDto.kt` | Đọc `power_state`, mã hiển thị |
| `feature/map/data/FeederState.kt` (mới) | `poleLampState()`, parse sức khoẻ/bật tắt, màu đường mạch |
| `feature/map/data/AssetIndex.kt` (mới), `dto/AssetListDto.kt` (mới) | Đọc `/assets/*` toàn bộ trang, ghép vào dataset |
| `core/network/AssetsApi.kt` | 5 endpoint đọc mới |
| `feature/map/data/RealMapRepository.kt` | Phát hai lần: dữ liệu bản đồ, rồi dữ liệu đã ghép |
| `feature/map/ui/MapLabels.kt` | Nhãn lọc, nhãn/badge/icon trạng thái hiển thị, nhãn mạch |
| `feature/map/ui/*` | Marker, chú giải, lọc, tìm kiếm, ba bottom sheet, lớp mạch |
| `feature/map/data/PoleDetail.kt`, `dto/PoleDetailDto.kt`, `FixtureLifetime.kt` (mới), `RealPoleDetailRepository.kt` | Dữ liệu chi tiết cột |
| `feature/map/ui/PoleDetailScreen.kt` | Giao diện chi tiết cột |

Đường dẫn `core/...`, `feature/...` tính từ `app/src/main/java/com/luxmap/`. Test JVM ở `app/src/test/java/com/luxmap/`, test Compose ở `app/src/androidTest/java/com/luxmap/`.

---

### Task 1: Token badge cho cột tắt và sức khoẻ mạch

**Files:**
- Modify: `core/theme/ExtendedColors.kt`
- Test: `core/theme/ExtendedColorsTest.kt`

**Interfaces:**
- Produces: `enum class FeederHealth { NORMAL, WARNING, INCIDENT, OFFLINE, REPAIRING, UNKNOWN }` (package `com.luxmap.core.theme`); `LuxStatusColors.lampOff: BadgeColors`; `LuxStatusColors.feeder: Map<FeederHealth, BadgeColors>`.

- [ ] **Step 1: Viết test hỏng**

Thêm vào `ExtendedColorsTest`:

```kotlin
    @Test
    fun `lamp off and feeder health badges cover every value and reach AA`() {
        listOf("light" to LightStatusColors, "night" to NightFieldStatusColors).forEach { (name, status) ->
            assertEquals("$name feeder", FeederHealth.entries.toSet(), status.feeder.keys)
            assertContrast("$name lampOff", status.lampOff.text, status.lampOff.background, 4.5)
            status.feeder.forEach { (health, colors) ->
                assertContrast("$name feeder.$health", colors.text, colors.background, 4.5)
            }
        }
    }

    @Test
    fun `lamp off uses the slate pair`() {
        assertEquals(BadgeColors(Color(0xFFF1F5F9), Color(0xFF475569)), LightStatusColors.lampOff)
        assertEquals(BadgeColors(Color(0xFF262626), Color(0xFFBDBDBD)), NightFieldStatusColors.lampOff)
    }
```

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*ExtendedColorsTest'`
Expected: FAIL, biên dịch lỗi `Unresolved reference 'FeederHealth'` / `lampOff`.

- [ ] **Step 3: Cài đặt**

Trong `ExtendedColors.kt`, ngay dưới `enum class IotStatus`:

```kotlin
enum class FeederHealth { NORMAL, WARNING, INCIDENT, OFFLINE, REPAIRING, UNKNOWN }
```

Thêm hai trường vào cuối `data class LuxStatusColors(...)`:

```kotlin
    val lampOff: BadgeColors,
    val feeder: Map<FeederHealth, BadgeColors>,
```

Trong `LightStatusColors`, sau `kind = pair(0xFFF1F5F9, 0xFF334155),`:

```kotlin
        lampOff = LightSlate,
        feeder =
            mapOf(
                FeederHealth.NORMAL to LightGreen,
                FeederHealth.WARNING to LightAmber,
                FeederHealth.INCIDENT to LightRed,
                FeederHealth.OFFLINE to LightRed,
                FeederHealth.REPAIRING to LightNavy,
                FeederHealth.UNKNOWN to LightNeutral,
            ),
```

Trong `NightFieldStatusColors`, sau `kind = pair(0xFF262626, 0xFFD4D4D4),`:

```kotlin
        lampOff = NightSlate,
        feeder =
            mapOf(
                FeederHealth.NORMAL to pair(0xFF123D34, 0xFF8CE3D1),
                FeederHealth.WARNING to NightAmber,
                FeederHealth.INCIDENT to NightRed,
                FeederHealth.OFFLINE to NightRed,
                FeederHealth.REPAIRING to NightNavy,
                FeederHealth.UNKNOWN to NightNeutral,
            ),
```

`pair(0xFF123D34, 0xFF8CE3D1)` là đúng cặp mà `NightFieldStatusColors.asset[AssetCondition.NORMAL]` đang dùng (bảng Night không có biến `NightGreen`).

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*ExtendedColorsTest' --tests '*ColorSchemeContrastTest'`
Expected: PASS toàn bộ.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/luxmap/core/theme/ExtendedColors.kt app/src/test/java/com/luxmap/core/theme/ExtendedColorsTest.kt
git commit -m "feat(map): add badge tokens for lamp off and feeder health"
```

---

### Task 2: Trạng thái hiển thị của cột theo mạch

**Files:**
- Create: `core/map/PoleLampState.kt`
- Create: `feature/map/data/FeederState.kt`
- Modify: `feature/map/data/dto/PoleFeatureDto.kt`, `feature/map/data/PoleMarker.kt`, `feature/map/data/CabinetMarker.kt`, `feature/map/ui/MapLabels.kt`
- Test: `feature/map/data/PoleLampStateTest.kt` (mới), `feature/map/data/PoleMarkerTest.kt`, `feature/map/ui/MapLabelsTest.kt` (mới)

**Interfaces:**
- Consumes: `FeederHealth`, `LuxTheme.status.lampOff` (Task 1).
- Produces:
  - `enum class PoleLampState { ON, OFF, NORMAL, DIM, OUT, UNKNOWN }` với `val wire: String` (`"on"`, `"off"`, `"normal"`, `"dim"`, `"out"`, `"unknown"`) — package `com.luxmap.core.map`.
  - `fun poleLampState(fixture: AssetCondition, power: FeederPower): PoleLampState` — package `com.luxmap.feature.map.data`.
  - `fun String?.toFeederPower(): FeederPower`, `fun String?.toFeederHealth(): FeederHealth?` — package `com.luxmap.feature.map.data`.
  - `PoleMarker.powerState: FeederPower = FeederPower.UNKNOWN`, `PoleMarker.externalRef: String? = null`, `PoleMarker.lampState: PoleLampState`, `PoleMarker.displayCode: String`.
  - Trong `MapLabels.kt`: `AssetCondition.filterLabel(): String`, `PoleLampState.label(): String`, `@Composable PoleLampState.badgeColors(): BadgeColors`, `PoleLampState.markerIconResId(): Int`, `MAP_LAMP_LEGEND: List<PoleLampState>`. Xoá `AssetCondition.mapLabel()` và `AssetCondition.markerIconResId()`.

- [ ] **Step 1: Viết test hỏng**

`app/src/test/java/com/luxmap/feature/map/data/PoleLampStateTest.kt`:

```kotlin
package com.luxmap.feature.map.data

import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.FeederHealth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PoleLampStateTest {
    @Test
    fun `a normal pole follows its circuit`() {
        assertEquals(PoleLampState.ON, poleLampState(AssetCondition.NORMAL, FeederPower.ON))
        assertEquals(PoleLampState.OFF, poleLampState(AssetCondition.NORMAL, FeederPower.OFF))
        assertEquals(PoleLampState.NORMAL, poleLampState(AssetCondition.NORMAL, FeederPower.UNKNOWN))
    }

    @Test
    fun `dim, out and unknown ignore the circuit`() {
        FeederPower.entries.forEach { power ->
            assertEquals(PoleLampState.DIM, poleLampState(AssetCondition.DIM, power))
            assertEquals(PoleLampState.OUT, poleLampState(AssetCondition.OUT, power))
            assertEquals(PoleLampState.UNKNOWN, poleLampState(AssetCondition.UNKNOWN, power))
        }
    }

    @Test
    fun `wire values parse to power and health`() {
        assertEquals(FeederPower.ON, "on".toFeederPower())
        assertEquals(FeederPower.OFF, "off".toFeederPower())
        assertEquals(FeederPower.UNKNOWN, null.toFeederPower())
        assertEquals(FeederPower.UNKNOWN, "flicker".toFeederPower())
        assertEquals(FeederHealth.OFFLINE, "offline".toFeederHealth())
        assertEquals(FeederHealth.REPAIRING, "repairing".toFeederHealth())
        assertEquals(FeederHealth.UNKNOWN, "unknown".toFeederHealth())
        assertNull(null.toFeederHealth())
        assertNull("other".toFeederHealth())
    }
}
```

`app/src/test/java/com/luxmap/feature/map/ui/MapLabelsTest.kt`:

```kotlin
package com.luxmap.feature.map.ui

import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import org.junit.Assert.assertEquals
import org.junit.Test

class MapLabelsTest {
    @Test
    fun `lamp labels match the web`() {
        assertEquals(
            listOf("Đang bật", "Đang tắt", "Đang bật", "Đèn mờ", "Hỏng", "Chưa quét"),
            PoleLampState.entries.map { it.label() },
        )
    }

    @Test
    fun `filter labels match the web pills`() {
        assertEquals(
            listOf("Bình thường", "Đèn mờ", "Hỏng", "Chưa quét"),
            MAP_STATUS_ORDER.map { it.filterLabel() },
        )
    }

    @Test
    fun `the legend lists the five web states in order`() {
        assertEquals(
            listOf(PoleLampState.NORMAL, PoleLampState.OFF, PoleLampState.DIM, PoleLampState.OUT, PoleLampState.UNKNOWN),
            MAP_LAMP_LEGEND,
        )
    }
}
```

Thêm vào `PoleMarkerTest`:

```kotlin
    @Test
    fun `power_state of the circuit reaches the marker`() {
        val dto =
            PoleFeatureDto(
                type = "Feature",
                geometry = PoleGeometryDto(type = "Point", coordinates = listOf(106.0, 10.0)),
                properties =
                    PolePropertiesDto(
                        poleId = "POLE-1",
                        segmentId = null,
                        fixtureStatus = "normal",
                        powerState = "off",
                        warrantyStatus = "unknown",
                        communeId = "COM-001",
                        openFaultCount = 0,
                        hasIotNode = false,
                        nearSensitivePoi = false,
                    ),
            )

        val marker = dto.toPoleMarker()

        assertEquals(FeederPower.OFF, marker.powerState)
        assertEquals(PoleLampState.OFF, marker.lampState)
        assertEquals("POLE-1", marker.displayCode)
        assertEquals("TB-047", marker.copy(externalRef = "TB-047").displayCode)
    }
```

(Thêm import `com.luxmap.core.map.PoleLampState` vào đầu `PoleMarkerTest`.)

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*PoleLampStateTest' --tests '*MapLabelsTest' --tests '*PoleMarkerTest'`
Expected: FAIL, biên dịch lỗi `Unresolved reference 'PoleLampState'`.

- [ ] **Step 3: Cài đặt**

`core/map/PoleLampState.kt`:

```kotlin
package com.luxmap.core.map

enum class PoleLampState(val wire: String) {
    ON("on"),
    OFF("off"),
    NORMAL("normal"),
    DIM("dim"),
    OUT("out"),
    UNKNOWN("unknown"),
}
```

`feature/map/data/FeederState.kt`:

```kotlin
package com.luxmap.feature.map.data

import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.FeederHealth

fun poleLampState(
    fixture: AssetCondition,
    power: FeederPower,
): PoleLampState =
    when (fixture) {
        AssetCondition.NORMAL ->
            when (power) {
                FeederPower.ON -> PoleLampState.ON
                FeederPower.OFF -> PoleLampState.OFF
                FeederPower.UNKNOWN -> PoleLampState.NORMAL
            }
        AssetCondition.DIM -> PoleLampState.DIM
        AssetCondition.OUT -> PoleLampState.OUT
        AssetCondition.UNKNOWN -> PoleLampState.UNKNOWN
    }

fun String?.toFeederPower(): FeederPower =
    when (this) {
        "on" -> FeederPower.ON
        "off" -> FeederPower.OFF
        else -> FeederPower.UNKNOWN
    }

fun String?.toFeederHealth(): FeederHealth? =
    when (this) {
        "normal" -> FeederHealth.NORMAL
        "warning" -> FeederHealth.WARNING
        "incident" -> FeederHealth.INCIDENT
        "offline" -> FeederHealth.OFFLINE
        "repairing" -> FeederHealth.REPAIRING
        "unknown" -> FeederHealth.UNKNOWN
        else -> null
    }
```

Trong `CabinetMarker.kt`, thay khối `power = when (powerState) { … }` bằng `power = powerState.toFeederPower(),`.

Trong `PolePropertiesDto`, thêm sau `poleId`:

```kotlin
    @SerialName("power_state") val powerState: String? = null,
```

`PoleMarker.kt` — thêm hai trường có mặc định và hai thuộc tính tính toán; ánh xạ `powerState`:

```kotlin
data class PoleMarker(
    val poleId: String,
    val segmentId: String?,
    val lat: Double,
    val lng: Double,
    val fixtureStatus: AssetCondition,
    val powerSource: String?,
    val hasIotNode: Boolean,
    val nearSensitivePoi: Boolean,
    val powerState: FeederPower = FeederPower.UNKNOWN,
    val externalRef: String? = null,
) {
    val lampState: PoleLampState get() = poleLampState(fixtureStatus, powerState)
    val displayCode: String get() = poleDisplayCode(poleId, externalRef)
}
```

Trong `toPoleMarker()` thêm `powerState = properties.powerState.toFeederPower(),`. Import `com.luxmap.core.map.PoleLampState` và `com.luxmap.core.common.poleDisplayCode`.

`MapLabels.kt` — thay toàn bộ nội dung (giữ `MAP_STATUS_ORDER` và `mapErrorText`):

```kotlin
package com.luxmap.feature.map.ui

import androidx.compose.runtime.Composable
import com.luxmap.R
import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.BadgeColors
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.badgeColors

internal val MAP_STATUS_ORDER =
    listOf(AssetCondition.NORMAL, AssetCondition.DIM, AssetCondition.OUT, AssetCondition.UNKNOWN)

internal val MAP_LAMP_LEGEND =
    listOf(PoleLampState.NORMAL, PoleLampState.OFF, PoleLampState.DIM, PoleLampState.OUT, PoleLampState.UNKNOWN)

internal fun AssetCondition.filterLabel(): String =
    when (this) {
        AssetCondition.NORMAL -> "Bình thường"
        AssetCondition.DIM -> "Đèn mờ"
        AssetCondition.OUT -> "Hỏng"
        AssetCondition.UNKNOWN -> "Chưa quét"
    }

internal fun PoleLampState.label(): String =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> "Đang bật"
        PoleLampState.OFF -> "Đang tắt"
        PoleLampState.DIM -> "Đèn mờ"
        PoleLampState.OUT -> "Hỏng"
        PoleLampState.UNKNOWN -> "Chưa quét"
    }

@Composable
internal fun PoleLampState.badgeColors(): BadgeColors =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> AssetCondition.NORMAL.badgeColors()
        PoleLampState.OFF -> LuxTheme.status.lampOff
        PoleLampState.DIM -> AssetCondition.DIM.badgeColors()
        PoleLampState.OUT -> AssetCondition.OUT.badgeColors()
        PoleLampState.UNKNOWN -> AssetCondition.UNKNOWN.badgeColors()
    }

internal fun PoleLampState.markerIconResId(): Int =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> R.drawable.ic_marker_normal
        PoleLampState.OFF -> R.drawable.ic_marker_off
        PoleLampState.DIM -> R.drawable.ic_marker_dim
        PoleLampState.OUT -> R.drawable.ic_marker_out
        PoleLampState.UNKNOWN -> R.drawable.ic_marker_unknown
    }

internal fun mapErrorText(isNetworkError: Boolean): String =
    if (isNetworkError) {
        "Không tải được dữ liệu bản đồ. Kiểm tra kết nối rồi thử lại."
    } else {
        "Không tải được dữ liệu bản đồ. Vui lòng thử lại sau ít phút."
    }
```

Tạo luôn `app/src/main/res/drawable/ic_marker_off.xml` (cần cho `R.drawable.ic_marker_off`):

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="18dp"
    android:height="18dp"
    android:viewportWidth="18"
    android:viewportHeight="18">
    <path
        android:fillColor="#FFF1F5F9"
        android:strokeColor="#FF64748B"
        android:strokeWidth="2"
        android:pathData="M9,2 A7,7 0 1,1 8.99,2 Z" />
    <path
        android:fillColor="#00000000"
        android:strokeColor="#FF0F172A"
        android:strokeWidth="1"
        android:pathData="M9,0.5 A8.5,8.5 0 1,1 8.99,0.5 Z" />
</vector>
```

Sửa ba chỗ gọi hàm đã xoá để biên dịch được:
- `MapStatusFilterRow.kt`: `label = condition.mapLabel(),` → `label = condition.filterLabel(),`.
- `MapLegend.kt`: `MAP_STATUS_ORDER.forEach { IconLegendRow(it.markerIconResId(), it.mapLabel()) }` → `MAP_LAMP_LEGEND.forEach { IconLegendRow(it.markerIconResId(), it.label()) }`.
- `PoleDetailScreen.kt` dòng `text = detail.fixtureStatus.mapLabel(),` → `text = detail.fixtureStatus.filterLabel(),` (Task 8 đổi tiếp sang trạng thái hiển thị).

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*PoleLampStateTest' --tests '*MapLabelsTest' --tests '*PoleMarkerTest' --tests '*CabinetMappingTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/luxmap/core/map/PoleLampState.kt app/src/main/java/com/luxmap/feature/map app/src/main/res/drawable/ic_marker_off.xml app/src/test/java/com/luxmap/feature/map
git commit -m "feat(map): derive the pole lamp state from its circuit like the web"
```

---

### Task 3: Marker, chú giải, lọc và xem nhanh cột

**Files:**
- Modify: `core/map/MapMarkerIcons.kt`, `feature/map/ui/PoleGeoJsonRenderer.kt`, `feature/map/ui/MapScreen.kt` (`buildPoleIconLayer`), `feature/map/ui/MapSearchResultsList.kt`, `feature/map/ui/PoleQuickViewBottomSheet.kt`
- Test: `feature/map/ui/PoleGeoJsonRendererTest.kt` (mới, JVM), `feature/map/ui/MapChromeTest.kt`, `feature/map/ui/MapQuickViewTest.kt` (androidTest)

**Interfaces:**
- Consumes: `PoleLampState`, `PoleMarker.lampState`, `label()`, `badgeColors()` (Task 2).
- Produces: thuộc tính GeoJSON `lamp_state` trên mỗi cột; `MARKER_OFF_ICON_ID`; `fun PoleLampState.markerIconId(): String` (package `com.luxmap.core.map`). Xoá `AssetCondition.markerIconId()`.

- [ ] **Step 1: Viết test hỏng**

`app/src/test/java/com/luxmap/feature/map/ui/PoleGeoJsonRendererTest.kt`:

```kotlin
package com.luxmap.feature.map.ui

import com.luxmap.core.theme.AssetCondition
import com.luxmap.feature.map.data.FeederPower
import com.luxmap.feature.map.data.PoleMarker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class PoleGeoJsonRendererTest {
    private fun pole(
        id: String,
        status: AssetCondition,
        power: FeederPower,
    ) = PoleMarker(id, null, 10.0, 106.0, status, null, false, false, powerState = power)

    @Test
    fun `each pole carries its lamp state for the marker`() {
        val json =
            listOf(
                pole("P-1", AssetCondition.NORMAL, FeederPower.OFF),
                pole("P-2", AssetCondition.NORMAL, FeederPower.ON),
                pole("P-3", AssetCondition.OUT, FeederPower.ON),
            ).toGeoJson()

        val states =
            Json.parseToJsonElement(json).jsonObject.getValue("features").jsonArray.map {
                it.jsonObject.getValue("properties").jsonObject.getValue("lamp_state").jsonPrimitive.content
            }
        assertEquals(listOf("off", "on", "out"), states)
    }
}
```

Trong `MapChromeTest.the_legend_uses_the_web_labels_and_announces_its_state`, thay bốn dòng đầu của danh sách `"Đạt chuẩn", "Đèn mờ", "Hỏng/Tắt", "Chưa quét",` bằng:

```kotlin
            "Đang bật",
            "Đang tắt",
            "Đèn mờ",
            "Hỏng",
            "Chưa quét",
```

(Hai dòng mạch `"Sơ đồ cấp nguồn (Tủ → Cột)"`, `"Lộ ngắt điện / Mất nguồn"` giữ nguyên ở task này; Task 5 đổi.)

Trong `MapChromeTest.status_filters_use_the_web_labels_and_selection`, đổi `"Đạt chuẩn"` → `"Bình thường"` và `"Hỏng/Tắt"` → `"Hỏng"`.

Trong `MapQuickViewTest.the_pole_sheet_has_close_navigate_and_detail_actions`, đổi `composeRule.onNodeWithText("Hỏng/Tắt", substring = true).assertExists()` thành:

```kotlin
        composeRule.onNodeWithText("Hỏng").assertExists()
        composeRule.onNodeWithText("Thiết bị IoT").assertDoesNotExist()
```

Thêm test mới vào `MapQuickViewTest`:

```kotlin
    @Test
    fun a_normal_pole_on_a_switched_off_circuit_says_it_is_off() {
        composeRule.setContent {
            LuxMapTheme {
                PoleQuickViewBottomSheet(
                    pole = pole.copy(fixtureStatus = AssetCondition.NORMAL, powerState = FeederPower.OFF),
                    onDismiss = {},
                    onOpenDetail = {},
                    onNavigate = {},
                )
            }
        }
        composeRule.onNodeWithText("Đang tắt").assertExists()
    }
```

(Import `com.luxmap.feature.map.data.FeederPower` nếu file chưa có.)

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*PoleGeoJsonRendererTest'`
Expected: FAIL `NoSuchElementException: Key lamp_state is missing`.

Run (máy thật đã mở khoá): `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.luxmap.feature.map.ui.MapQuickViewTest'`
Expected: FAIL ở hai test sheet cột (chưa có "Hỏng" đứng riêng, còn "Thiết bị IoT").

- [ ] **Step 3: Cài đặt**

`MapMarkerIcons.kt`:
- Thêm `const val MARKER_OFF_ICON_ID = "marker_icon_off"`.
- Trong `registerMarkerBadgeIcons`, thêm:

```kotlin
    if (style.getImage(MARKER_OFF_ICON_ID) == null) {
        style.addImage(MARKER_OFF_ICON_ID, context.drawableToBitmap(R.drawable.ic_marker_off))
    }
```

- Thay `fun AssetCondition.markerIconId()` bằng:

```kotlin
fun PoleLampState.markerIconId(): String =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> MARKER_NORMAL_ICON_ID
        PoleLampState.OFF -> MARKER_OFF_ICON_ID
        PoleLampState.DIM -> MARKER_DIM_ICON_ID
        PoleLampState.OUT -> MARKER_OUT_ICON_ID
        PoleLampState.UNKNOWN -> MARKER_UNKNOWN_ICON_ID
    }
```

`PoleGeoJsonRenderer.kt`: thêm vào `RenderProperties`

```kotlin
    @SerialName("lamp_state") val lampState: String,
```

và trong `toRenderFeature()` thêm `lampState = lampState.wire,`.

`MapScreen.kt` — trong `buildPoleIconLayer()` thay khối `Expression.match(Expression.get("fixture_status"), …)` của `iconImage` bằng:

```kotlin
                Expression.match(
                    Expression.get("lamp_state"),
                    Expression.literal(PoleLampState.UNKNOWN.markerIconId()),
                    Expression.stop("on", Expression.literal(PoleLampState.ON.markerIconId())),
                    Expression.stop("normal", Expression.literal(PoleLampState.NORMAL.markerIconId())),
                    Expression.stop("off", Expression.literal(PoleLampState.OFF.markerIconId())),
                    Expression.stop("dim", Expression.literal(PoleLampState.DIM.markerIconId())),
                    Expression.stop("out", Expression.literal(PoleLampState.OUT.markerIconId())),
                ),
```

Giữ nguyên `poleSortKeyExpression`, `buildClusterOptions`, `buildClusterCircleLayer` (vẫn theo `fixture_status`). Đổi import `markerIconId` sang bản mới.

`MapSearchResultsList.kt`: `subtitle = pole.fixtureStatus.label(),` → `subtitle = pole.lampState.label(),` (bỏ import `AssetCondition.label` nếu không còn dùng).

`PoleQuickViewBottomSheet.kt`:
- Khối `StatusBadge` nhánh `else`:

```kotlin
                StatusBadge(
                    text = pole.lampState.label(),
                    colors = pole.lampState.badgeColors(),
                    icon = Icons.Rounded.Lightbulb,
                )
```

- Xoá dòng `QuickViewFactRow(label = "Thiết bị IoT", value = if (pole.hasIotNode) "Có" else "Không")`.
- Xoá các dòng comment trên hàm nói về "IoT presence stat".

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*'`
Expected: PASS.

Run: `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.luxmap.feature.map.ui.MapQuickViewTest,com.luxmap.feature.map.ui.MapChromeTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/luxmap/core/map app/src/main/java/com/luxmap/feature/map/ui app/src/test/java/com/luxmap/feature/map/ui app/src/androidTest/java/com/luxmap/feature/map/ui
git commit -m "feat(map): show switched-off poles and web status labels on the map"
```

---

### Task 4: Ghép mã thực địa và sức khoẻ mạch từ `/assets/*`

**Files:**
- Create: `feature/map/data/dto/AssetListDto.kt`, `feature/map/data/AssetIndex.kt`
- Modify: `core/network/AssetsApi.kt`, `feature/map/data/RealMapRepository.kt`, `feature/map/data/RoadSegmentLine.kt`, `feature/map/data/CabinetMarker.kt`
- Test: `feature/map/data/RealMapRepositoryTest.kt`, `feature/map/data/AssetIndexTest.kt` (mới)

**Interfaces:**
- Consumes: `toFeederPower()`, `toFeederHealth()` (Task 2), `PoleMarker.externalRef` (Task 2).
- Produces:
  - `RoadSegmentLine.externalRef: String? = null`, `RoadSegmentLine.displayCode: String`.
  - `CabinetMarker.externalRef: String? = null`, `CabinetMarker.displayCode: String`.
  - `CabinetFeeder.externalRef: String? = null`, `CabinetFeeder.health: FeederHealth? = null`, `CabinetFeeder.displayCode: String`. `CabinetFeeder.power` giữ nghĩa bật/tắt quan sát được.
  - `data class FeederInfo(val externalRef: String?, val health: FeederHealth?, val lamp: FeederPower)`.
  - `data class AssetIndex(val poleRefs: Map<String, String>, val segmentRefs: Map<String, String>, val cabinetRefs: Map<String, String>, val feeders: Map<String, FeederInfo>)`.
  - `fun GisMapDataset.withAssets(index: AssetIndex): GisMapDataset`.
  - `suspend fun <T> fetchAllPages(fetch: suspend (page: Int) -> AssetPage<T>): List<T>`; `data class AssetPage<T>(val items: List<T>, val total: Int)`.
  - `RealMapRepository(userApi, mapApi, assetsApi)`; flow phát dataset gốc, rồi (nếu đọc được `/assets/*`) phát dataset đã ghép.

- [ ] **Step 1: Viết test hỏng**

`app/src/test/java/com/luxmap/feature/map/data/AssetIndexTest.kt`:

```kotlin
package com.luxmap.feature.map.data

import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.FeederHealth
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssetIndexTest {
    private val dataset =
        GisMapDataset(
            poles = listOf(PoleMarker("POLE-56", "SEG-3", 10.0, 106.0, AssetCondition.NORMAL, null, false, false)),
            segments = listOf(RoadSegmentLine("SEG-3", "Liên thôn 3", false, 100, 1, emptyList())),
            cabinets =
                listOf(
                    CabinetMarker(
                        cabinetId = "CAB-1",
                        name = "Tủ chợ",
                        communeId = "COM-001",
                        lat = 10.0,
                        lng = 106.0,
                        feeders =
                            listOf(
                                CabinetFeeder("FDR-1", 1, FeederMode.AUTO, FeederPower.ON),
                                CabinetFeeder("FDR-9", 2, FeederMode.OFF, FeederPower.OFF),
                            ),
                        iotNodeCount = 1,
                    ),
                ),
        )

    @Test
    fun `codes and feeder health are merged by internal id`() {
        val merged =
            dataset.withAssets(
                AssetIndex(
                    poleRefs = mapOf("POLE-56" to "POLE-0002"),
                    segmentRefs = mapOf("SEG-3" to "DX-03"),
                    cabinetRefs = mapOf("CAB-1" to "TĐ-01"),
                    feeders = mapOf("FDR-1" to FeederInfo("L1", FeederHealth.NORMAL, FeederPower.OFF)),
                ),
            )

        assertEquals("POLE-0002", merged.poles.single().displayCode)
        assertEquals("DX-03", merged.segments.single().displayCode)
        assertEquals("TĐ-01", merged.cabinets.single().displayCode)
        val (known, missing) = merged.cabinets.single().feeders
        assertEquals("L1", known.displayCode)
        assertEquals(FeederHealth.NORMAL, known.health)
        assertEquals(FeederPower.OFF, known.power)
        assertEquals("FDR-9", missing.displayCode)
        assertNull(missing.health)
        assertEquals(FeederPower.OFF, missing.power)
    }

    @Test
    fun `fetchAllPages stops at total and on an empty page`() =
        runTest {
            val pages = mapOf(1 to listOf("a", "b"), 2 to listOf("c"))
            assertEquals(listOf("a", "b", "c"), fetchAllPages { AssetPage(pages[it].orEmpty(), total = 3) })
            assertEquals(
                listOf("a", "b"),
                fetchAllPages { if (it == 1) AssetPage(listOf("a", "b"), total = 99) else AssetPage(emptyList(), total = 99) },
            )
        }
}
```

Trong `RealMapRepositoryTest`:
- Helper `repository(...)` thêm tham số `assetsApi: AssetsApi = mockk()` (mock không stub: mọi lời gọi ném lỗi, nên chỉ có một lần phát như cũ), đổi `RealMapRepository(userApi, mapApi)` thành `RealMapRepository(userApi, mapApi, assetsApi)`.
- Thêm test:

```kotlin
    @Test
    fun `emits the map first, then the same map with field codes and feeder health`() =
        runTest {
            val assetsApi = mockk<AssetsApi>()
            coEvery { assetsApi.poles(1, 200) } returns
                AssetPolePageDto(total = 1, items = listOf(AssetPoleItemDto("POLE-1", "POLE-0002")))
            coEvery { assetsApi.segments(1, 200) } returns AssetSegmentPageDto(total = 0, items = emptyList())
            coEvery { assetsApi.cabinets(1, 200) } returns AssetCabinetPageDto(total = 0, items = emptyList())
            coEvery { assetsApi.feeders(1, 200) } returns AssetFeederPageDto(total = 0, items = emptyList())
            val pole =
                PoleFeatureDto(
                    type = "Feature",
                    geometry = PoleGeometryDto(type = "Point", coordinates = listOf(105.85, 10.55)),
                    properties =
                        PolePropertiesDto(
                            poleId = "POLE-1",
                            segmentId = null,
                            fixtureStatus = "normal",
                            warrantyStatus = "unknown",
                            communeId = "COM-001",
                            openFaultCount = 0,
                            hasIotNode = false,
                            nearSensitivePoi = false,
                        ),
                )
            val (repository, _, _) =
                repository(
                    polesResponse = PoleFeatureCollectionDto("FeatureCollection", listOf(pole)),
                    assetsApi = assetsApi,
                )

            repository.observeGisMapDataset().test {
                assertEquals("POLE-1", awaitItem().poles.single().displayCode)
                assertEquals("POLE-0002", awaitItem().poles.single().displayCode)
                awaitComplete()
            }
        }

    @Test
    fun `a failing assets call keeps the first map and completes`() =
        runTest {
            val (repository, _, _) = repository()

            repository.observeGisMapDataset().test {
                awaitItem()
                awaitComplete()
            }
        }
```

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*AssetIndexTest' --tests '*RealMapRepositoryTest'`
Expected: FAIL, biên dịch lỗi `Unresolved reference 'AssetIndex'` / `AssetPolePageDto`.

- [ ] **Step 3: Cài đặt**

`feature/map/data/dto/AssetListDto.kt`:

```kotlin
package com.luxmap.feature.map.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AssetPolePageDto(val total: Int, val items: List<AssetPoleItemDto>)

@Serializable
data class AssetPoleItemDto(
    @SerialName("pole_id") val poleId: String,
    @SerialName("external_ref") val externalRef: String? = null,
)

@Serializable
data class AssetSegmentPageDto(val total: Int, val items: List<AssetSegmentItemDto>)

@Serializable
data class AssetSegmentItemDto(
    @SerialName("segment_id") val segmentId: String,
    @SerialName("external_ref") val externalRef: String? = null,
)

@Serializable
data class AssetCabinetPageDto(val total: Int, val items: List<AssetCabinetItemDto>)

@Serializable
data class AssetCabinetItemDto(
    @SerialName("cabinet_id") val cabinetId: String,
    @SerialName("external_ref") val externalRef: String? = null,
)

@Serializable
data class AssetFeederPageDto(val total: Int, val items: List<AssetFeederItemDto>)

@Serializable
data class AssetFeederItemDto(
    @SerialName("feeder_id") val feederId: String,
    @SerialName("external_ref") val externalRef: String? = null,
    @SerialName("power_state") val healthState: String? = null,
    @SerialName("lamp_state") val lampState: String? = null,
)

@Serializable
data class AssetPoleDetailDto(val pole: AssetPoleSummaryDto)

@Serializable
data class AssetPoleSummaryDto(
    @SerialName("external_ref") val externalRef: String? = null,
    @SerialName("near_sensitive_poi") val nearSensitivePoi: Boolean = false,
)
```

`core/network/AssetsApi.kt` — thêm (import `retrofit2.http.Query` và các DTO trên):

```kotlin
    @GET("api/v1/assets/poles")
    suspend fun poles(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetPolePageDto

    @GET("api/v1/assets/segments")
    suspend fun segments(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetSegmentPageDto

    @GET("api/v1/assets/cabinets")
    suspend fun cabinets(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetCabinetPageDto

    @GET("api/v1/assets/feeders")
    suspend fun feeders(
        @Query("page") page: Int,
        @Query("page_size") pageSize: Int,
    ): AssetFeederPageDto

    @GET("api/v1/assets/poles/{pole_id}")
    suspend fun pole(
        @Path("pole_id") poleId: String,
    ): AssetPoleDetailDto
```

`RoadSegmentLine` thêm `val externalRef: String? = null,` ở cuối danh sách tham số và thân lớp:

```kotlin
) {
    val displayCode: String get() = externalRef?.takeIf { it.isNotBlank() } ?: segmentId
}
```

`CabinetMarker.kt`:

```kotlin
data class CabinetFeeder(
    val feederId: String,
    val relayNo: Int?,
    val mode: FeederMode,
    val power: FeederPower,
    val externalRef: String? = null,
    val health: FeederHealth? = null,
) {
    val displayCode: String get() = externalRef?.takeIf { it.isNotBlank() } ?: feederId
}

data class CabinetMarker(
    val cabinetId: String,
    val name: String,
    val communeId: String,
    val lat: Double,
    val lng: Double,
    val feeders: List<CabinetFeeder>,
    val iotNodeCount: Int,
    val externalRef: String? = null,
) {
    val displayCode: String get() = externalRef?.takeIf { it.isNotBlank() } ?: cabinetId
}
```

(`hasPowerOff` bị xoá ở Task 5; ở task này giữ nguyên dòng `val hasPowerOff` trong thân `CabinetMarker`.)

`feature/map/data/AssetIndex.kt`:

```kotlin
package com.luxmap.feature.map.data

import com.luxmap.core.theme.FeederHealth

data class FeederInfo(
    val externalRef: String?,
    val health: FeederHealth?,
    val lamp: FeederPower,
)

data class AssetIndex(
    val poleRefs: Map<String, String>,
    val segmentRefs: Map<String, String>,
    val cabinetRefs: Map<String, String>,
    val feeders: Map<String, FeederInfo>,
)

data class AssetPage<T>(val items: List<T>, val total: Int)

private const val MAX_PAGES = 100

suspend fun <T> fetchAllPages(fetch: suspend (page: Int) -> AssetPage<T>): List<T> {
    val items = mutableListOf<T>()
    for (page in 1..MAX_PAGES) {
        val result = fetch(page)
        items += result.items
        if (result.items.isEmpty() || items.size >= result.total) break
    }
    return items
}

fun GisMapDataset.withAssets(index: AssetIndex): GisMapDataset =
    copy(
        poles = poles.map { it.copy(externalRef = index.poleRefs[it.poleId]) },
        segments = segments.map { it.copy(externalRef = index.segmentRefs[it.segmentId]) },
        cabinets =
            cabinets.map { cabinet ->
                cabinet.copy(
                    externalRef = index.cabinetRefs[cabinet.cabinetId],
                    feeders =
                        cabinet.feeders.map { feeder ->
                            val info = index.feeders[feeder.feederId] ?: return@map feeder
                            feeder.copy(externalRef = info.externalRef, health = info.health, power = info.lamp)
                        },
                )
            },
    )
```

`RealMapRepository.kt`:
- Constructor thêm `private val assetsApi: AssetsApi,`.
- Trong `flow { … }`, thay `emit(GisMapDataset(...))` bằng:

```kotlin
                    val dataset =
                        GisMapDataset(
                            poles = poles,
                            segments = segments,
                            center = center,
                            bbox = gisBbox,
                            cabinets = cabinets,
                            communes = communes,
                        )
                    emit(dataset)
                    loadAssetIndex()?.let { emit(dataset.withAssets(it)) }
```

- Thêm hàm private:

```kotlin
        private suspend fun loadAssetIndex(): AssetIndex? =
            try {
                val poles = fetchAllPages { page -> assetsApi.poles(page, PAGE_SIZE).let { AssetPage(it.items, it.total) } }
                val segments =
                    fetchAllPages { page -> assetsApi.segments(page, PAGE_SIZE).let { AssetPage(it.items, it.total) } }
                val cabinets =
                    fetchAllPages { page -> assetsApi.cabinets(page, PAGE_SIZE).let { AssetPage(it.items, it.total) } }
                val feeders =
                    fetchAllPages { page -> assetsApi.feeders(page, PAGE_SIZE).let { AssetPage(it.items, it.total) } }
                AssetIndex(
                    poleRefs = poles.mapNotNull { p -> p.externalRef?.let { p.poleId to it } }.toMap(),
                    segmentRefs = segments.mapNotNull { s -> s.externalRef?.let { s.segmentId to it } }.toMap(),
                    cabinetRefs = cabinets.mapNotNull { c -> c.externalRef?.let { c.cabinetId to it } }.toMap(),
                    feeders =
                        feeders.associate {
                            it.feederId to FeederInfo(it.externalRef, it.healthState.toFeederHealth(), it.lampState.toFeederPower())
                        },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
```

và ở cấp file (ngoài lớp): `private const val PAGE_SIZE = 200`.

Lưu ý `fetchAllPages` dừng khi `items.size >= total`: backend có thể kẹp `page_size` xuống thấp hơn 200, vòng lặp vẫn đúng vì đếm theo số dòng nhận được.

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*'`
Expected: PASS (gồm các test cũ của `RealMapRepositoryTest` vẫn thấy một lần phát rồi `awaitComplete()`).

- [ ] **Step 5: Commit**

Nếu diff > 400 dòng, tách: commit 1 = DTO + `AssetsApi` + `AssetIndex` + `AssetIndexTest`; commit 2 = repository + test.

```powershell
git add app/src/main/java/com/luxmap/core/network/AssetsApi.kt app/src/main/java/com/luxmap/feature/map/data app/src/test/java/com/luxmap/feature/map/data
git commit -m "feat(map): merge field codes and feeder health from the asset inventory"
```

---

### Task 5: Mạch điện và tủ điện như web

**Files:**
- Modify: `core/map/MapMarkerColors.kt`, `core/map/MapMarkerIcons.kt`, `feature/map/data/CabinetMarker.kt`, `feature/map/data/FeederState.kt`, `feature/map/ui/MapNetworkGeoJson.kt`, `feature/map/ui/MapNetworkLayers.kt`, `feature/map/ui/CabinetQuickViewBottomSheet.kt`, `feature/map/ui/MapLegend.kt`, `feature/map/ui/MapLabels.kt`
- Delete: `app/src/main/res/drawable/ic_cabinet_fault.xml` (sau khi grep không còn nơi dùng)
- Test: `feature/map/ui/MapNetworkGeoJsonTest.kt` (JVM), `feature/map/ui/MapQuickViewTest.kt`, `feature/map/ui/MapChromeTest.kt`, `feature/map/ui/MapLargeFontTest.kt` (androidTest)

**Interfaces:**
- Consumes: `CabinetFeeder.health`, `CabinetFeeder.power`, `CabinetFeeder.displayCode`, `CabinetMarker.displayCode` (Task 4); `LuxTheme.status.feeder` (Task 1).
- Produces: `fun feederLineColor(health: FeederHealth?, lamp: FeederPower): Color` (package `com.luxmap.feature.map.data`); thuộc tính GeoJSON `line_color` (chuỗi `#RRGGBB`) trên mỗi cạnh sơ đồ; `FeederHealth.label()`, `@Composable FeederHealth.badgeColors()`, `FeederPower.lampLabel()` trong `MapLabels.kt`. Xoá `CabinetMarker.hasPowerOff`, `CABINET_FAULT_ICON_ID`, `MapMarkerColors.FeederPowered/FeederUnpowered/CabinetFault`.

- [ ] **Step 1: Viết test hỏng**

Trong `MapNetworkGeoJsonTest`:
- Xoá test `cabinets carry their id and power-off flag`, thay bằng:

```kotlin
    @Test
    fun `cabinets carry only their id`() {
        val properties =
            Json.parseToJsonElement(listOf(cabinet).toCabinetGeoJson()).jsonObject
                .getValue("features").jsonArray.single().jsonObject.getValue("properties").jsonObject
        assertEquals(setOf("cabinet_id"), properties.keys)
    }
```

- Thay test `diagram edges take the power state of their feeder` bằng:

```kotlin
    @Test
    fun `diagram edges take the web colour of their feeder`() {
        val cab =
            cabinet.copy(
                feeders =
                    listOf(
                        CabinetFeeder("F-ON", 1, FeederMode.AUTO, FeederPower.ON, health = FeederHealth.NORMAL),
                        CabinetFeeder("F-OFF", 2, FeederMode.OFF, FeederPower.OFF, health = FeederHealth.NORMAL),
                        CabinetFeeder("F-BAD", 3, FeederMode.ON, FeederPower.OFF, health = FeederHealth.INCIDENT),
                        CabinetFeeder("F-NEW", 4, FeederMode.ON, FeederPower.ON),
                    ),
            )
        val topology =
            CabinetTopology(
                edges = listOf("F-ON", "F-OFF", "F-BAD", "F-NEW").map { TopologyEdge(it, "P-$it", listOf(0.0 to 0.0, 1.0 to 1.0)) },
                unlocatedPoleCount = 0,
                unroutedPoleCount = 0,
            )

        val colors =
            Json.parseToJsonElement(topology.toTopologyGeoJson(cab)).jsonObject.getValue("features").jsonArray.map {
                it.jsonObject.getValue("properties").jsonObject.getValue("line_color").jsonPrimitive.content
            }
        assertEquals(listOf("#10B981", "#F8FAFC", "#EF4444", "#94A3B8"), colors)
    }
```

(Biến `cabinet` có sẵn trong file test; thêm import `FeederHealth`, `jsonPrimitive` nếu thiếu.)

Trong `MapQuickViewTest`, fixture cabinet đổi hai feeder thành:

```kotlin
                    CabinetFeeder("F-1", 1, FeederMode.AUTO, FeederPower.ON, externalRef = "L1", health = FeederHealth.NORMAL),
                    CabinetFeeder("F-2", 2, FeederMode.OFF, FeederPower.OFF, health = FeederHealth.INCIDENT),
```

và danh sách chữ trong `the_cabinet_sheet_lists_each_feeder_with_mode_and_power` thành:

```kotlin
        listOf(
            "Tủ chợ Phước Hiệp",
            "Lộ L1",
            "Rơ-le 1",
            "Tự động",
            "Đang bật",
            "Bình thường",
            "Lộ F-2",
            "Đang tắt",
            "Sự cố",
            "2 thiết bị IoT",
            "3 cột chưa có vị trí",
        ).forEach { composeRule.onNodeWithText(it, substring = true).assertExists() }
        composeRule.onNodeWithText("Mất nguồn", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Có nguồn", substring = true).assertDoesNotExist()
```

Trong `MapLargeFontTest` (khoảng dòng 151), đổi `composeRule.onNodeWithText("Mất nguồn").assertExists()` thành `composeRule.onNodeWithText("Đang tắt", substring = true).assertExists()`.

Trong `MapChromeTest.the_legend_uses_the_web_labels_and_announces_its_state`, thay hai dòng `"Sơ đồ cấp nguồn (Tủ → Cột)", "Lộ ngắt điện / Mất nguồn",` bằng:

```kotlin
            "Mạch đang bật",
            "Mạch đang tắt",
            "Mạch cảnh báo",
            "Mạch sự cố",
            "Mạch đang sửa",
            "Mạch chưa có IoT",
```

và thêm sau vòng lặp: `composeRule.onNodeWithText("Lộ ngắt điện / Mất nguồn").assertDoesNotExist()`.

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*MapNetworkGeoJsonTest'`
Expected: FAIL (`line_color` thiếu; còn `has_power_off`).

- [ ] **Step 3: Cài đặt**

`MapMarkerColors.kt` — xoá `CabinetFault`, `FeederPowered`, `FeederUnpowered`; thêm:

```kotlin
    val FeederOn = Color(0xFF10B981)
    val FeederOff = Color(0xFFF8FAFC)
    val FeederWarning = Color(0xFFF59E0B)
    val FeederIncident = Color(0xFFEF4444)
    val FeederRepairing = Color(0xFF0EA5E9)
    val FeederUnknown = Color(0xFF94A3B8)
    val FeederCasing = Color(0xFF0F172A)
```

`FeederState.kt` — thêm:

```kotlin
fun feederLineColor(
    health: FeederHealth?,
    lamp: FeederPower,
): Color =
    if (health == FeederHealth.NORMAL && lamp == FeederPower.OFF) {
        MapMarkerColors.FeederOff
    } else {
        when (health) {
            FeederHealth.NORMAL -> MapMarkerColors.FeederOn
            FeederHealth.WARNING -> MapMarkerColors.FeederWarning
            FeederHealth.INCIDENT, FeederHealth.OFFLINE -> MapMarkerColors.FeederIncident
            FeederHealth.REPAIRING -> MapMarkerColors.FeederRepairing
            FeederHealth.UNKNOWN, null -> MapMarkerColors.FeederUnknown
        }
    }

fun Color.toHexRgb(): String = "#%06X".format(toArgb() and 0xFFFFFF)
```

(Import `androidx.compose.ui.graphics.Color`, `androidx.compose.ui.graphics.toArgb`, `com.luxmap.core.map.MapMarkerColors`.)

`CabinetMarker.kt`: xoá `val hasPowerOff`.

`MapNetworkGeoJson.kt`:
- `toCabinetGeoJson()`: xoá `put("has_power_off", cabinet.hasPowerOff)`.
- `toTopologyGeoJson()`:

```kotlin
fun CabinetTopology.toTopologyGeoJson(cabinet: CabinetMarker): String {
    val feeders = cabinet.feeders.associateBy { it.feederId }
    return featureCollection(
        edges.map { edge ->
            val feeder = feeders[edge.feederId]
            feature(
                geometry = geometry("LineString", JsonArray(edge.coordinates.map(::position))),
                properties =
                    buildJsonObject {
                        put("to_pole_id", edge.toPoleId)
                        put(
                            "line_color",
                            feederLineColor(feeder?.health, feeder?.power ?: FeederPower.UNKNOWN).toHexRgb(),
                        )
                    },
            )
        },
    )
}
```

`MapNetworkLayers.kt`:
- `addTopologyLayers`:

```kotlin
internal fun addTopologyLayers(style: Style) {
    style.addLayer(
        LineLayer("$TOPOLOGY_LINE_LAYER_ID-casing", TOPOLOGY_SOURCE_ID).withProperties(
            PropertyFactory.lineWidth(5f),
            PropertyFactory.lineColor(MapMarkerColors.FeederCasing.toArgb()),
            PropertyFactory.lineOpacity(0.55f),
        ),
    )
    style.addLayer(
        LineLayer(TOPOLOGY_LINE_LAYER_ID, TOPOLOGY_SOURCE_ID).withProperties(
            PropertyFactory.lineWidth(3f),
            PropertyFactory.lineColor(Expression.toColor(Expression.get("line_color"))),
        ),
    )
}
```

Lớp viền nằm **dưới** lớp màu, nên thứ tự lớp đổi. Trong `app/src/androidTest/java/com/luxmap/feature/map/ui/MapLayerOrderTest.kt` (khoảng dòng 49–50), thay hai dòng

```kotlin
                    "topology-line-layer",
                    "topology-line-layer-off",
```

bằng

```kotlin
                    "topology-line-layer-casing",
                    "topology-line-layer",
```

và thêm file này vào danh sách test của Step 4.
- `showCabinetLayer`: `PropertyFactory.iconImage(CABINET_NORMAL_ICON_ID),` thay cho khối `Expression.switchCase(...)`; bỏ import `CABINET_FAULT_ICON_ID`.

`MapMarkerIcons.kt`: xoá `CABINET_FAULT_ICON_ID` và khối đăng ký nó. Chạy `git grep -n "ic_cabinet_fault\|CabinetFault\|CABINET_FAULT" app/src` — nếu không còn kết quả, xoá `app/src/main/res/drawable/ic_cabinet_fault.xml`.

`MapLabels.kt` — thêm:

```kotlin
internal fun FeederHealth.label(): String =
    when (this) {
        FeederHealth.NORMAL -> "Bình thường"
        FeederHealth.WARNING -> "Cảnh báo"
        FeederHealth.INCIDENT, FeederHealth.OFFLINE -> "Sự cố"
        FeederHealth.REPAIRING -> "Đang sửa"
        FeederHealth.UNKNOWN -> "Chưa có IoT"
    }

@Composable
internal fun FeederHealth.badgeColors(): BadgeColors = LuxTheme.status.feeder.getValue(this)

internal fun FeederPower.lampLabel(): String =
    when (this) {
        FeederPower.ON -> "Đang bật"
        FeederPower.OFF -> "Đang tắt"
        FeederPower.UNKNOWN -> "Chưa rõ"
    }
```

`CabinetQuickViewBottomSheet.kt`:
- Dưới `QuickViewHeader`, trong `Column { … }` đầu tiên, thêm trước vòng feeder:

```kotlin
                cabinet.externalRef?.let { QuickViewFactRow(label = "Mã tủ", value = it) }
```

- Thay `FeederRow` và xoá `FeederPower.label()`:

```kotlin
@Composable
private fun FeederRow(feeder: CabinetFeeder) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Lộ ${feeder.displayCode}", style = MaterialTheme.typography.bodyLarge)
            Text(
                text =
                    listOfNotNull(
                        feeder.relayNo?.let { "Rơ-le $it" },
                        "Chế độ: ${feeder.mode.label()}",
                        feeder.power.lampLabel(),
                    ).joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        feeder.health?.let { health ->
            StatusBadge(text = health.label(), colors = health.badgeColors(), icon = health.icon())
        }
    }
}

private fun FeederHealth.icon(): ImageVector =
    when (this) {
        FeederHealth.NORMAL -> Icons.Rounded.CheckCircle
        FeederHealth.WARNING -> Icons.Rounded.Warning
        FeederHealth.INCIDENT, FeederHealth.OFFLINE -> Icons.Rounded.Error
        FeederHealth.REPAIRING -> Icons.Rounded.Build
        FeederHealth.UNKNOWN -> Icons.AutoMirrored.Rounded.HelpOutline
    }
```

Bỏ import `IotStatus`, `Icons.Rounded.Power`, `Icons.Rounded.PowerOff` nếu không còn dùng.

`MapLegend.kt` — thay hai dòng `LineLegendRow(color = MapMarkerColors.FeederPowered, …)` và `LineLegendRow(color = MapMarkerColors.FeederUnpowered, …, dashed = true)` bằng:

```kotlin
                    LineLegendRow(color = MapMarkerColors.FeederOn, label = "Mạch đang bật")
                    LineLegendRow(color = MapMarkerColors.FeederOff, label = "Mạch đang tắt")
                    LineLegendRow(color = MapMarkerColors.FeederWarning, label = "Mạch cảnh báo")
                    LineLegendRow(color = MapMarkerColors.FeederIncident, label = "Mạch sự cố")
                    LineLegendRow(color = MapMarkerColors.FeederRepairing, label = "Mạch đang sửa")
                    LineLegendRow(color = MapMarkerColors.FeederUnknown, label = "Mạch chưa có IoT")
```

Thay `LineLegendRow` để vẽ viền tối dưới nét mạch (nét trắng mới nhìn được trên nền sáng); bỏ tham số `dashed` vì không còn dòng nét đứt:

```kotlin
@Composable
private fun LineLegendRow(
    color: Color,
    label: String,
    casing: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Canvas(modifier = Modifier.size(LEGEND_ICON_SIZE)) {
            val start = Offset(0f, size.height / 2)
            val end = Offset(size.width, size.height / 2)
            if (casing) {
                drawLine(
                    color = MapMarkerColors.FeederCasing.copy(alpha = 0.55f),
                    start = start,
                    end = end,
                    strokeWidth = 5.dp.toPx(),
                )
            }
            drawLine(color = color, start = start, end = end, strokeWidth = 3.dp.toPx())
        }
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}
```

Dòng ranh giới xã đổi thành `LineLegendRow(color = MapMarkerColors.CommuneOutline, label = "Ranh giới xã", casing = false)`. Bỏ import `PathEffect` nếu không còn dùng.

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*'`
Expected: PASS.

Run: `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.package=com.luxmap.feature.map'`
Expected: PASS toàn bộ gói `feature.map`.

- [ ] **Step 5: Commit**

```powershell
git add -A app/src/main/java/com/luxmap/core/map app/src/main/java/com/luxmap/feature/map app/src/main/res/drawable app/src/test/java/com/luxmap/feature/map app/src/androidTest/java/com/luxmap/feature/map
git commit -m "fix(map): colour feeders by health and stop calling switched-off feeders unpowered"
```

---

### Task 6: Mã thực địa trên bản đồ và tìm kiếm

**Files:**
- Modify: `feature/map/ui/MapViewModel.kt` (`matching`), `feature/map/ui/MapSearchResultsList.kt`, `feature/map/ui/PoleQuickViewBottomSheet.kt`, `feature/map/ui/RoadSegmentQuickViewBottomSheet.kt`
- Test: `feature/map/ui/MapViewModelTest.kt` (JVM), `feature/map/ui/MapQuickViewTest.kt` (androidTest)

**Interfaces:**
- Consumes: `PoleMarker.displayCode`, `RoadSegmentLine.displayCode`, `CabinetMarker.displayCode` (Task 2, 4).

- [ ] **Step 1: Viết test hỏng**

Thêm vào `MapViewModelTest`:

```kotlin
    @Test
    fun `search matches the field code, not the internal id, once codes are known`() =
        runTest {
            val coded = pole("POLE-0056").copy(externalRef = "POLE-0002")
            val dataset = GisMapDataset(poles = listOf(coded), segments = emptyList())
            val repository = mockk<MapRepository>()
            every { repository.observeGisMapDataset() } returns flowOf(dataset)
            val viewModel = MapViewModel(repository, fakeConnectivityObserver())

            viewModel.searchResults.test {
                awaitItem()
                viewModel.setSearchQuery("0002")
                assertEquals(listOf(coded), awaitItem().poles)
                viewModel.setSearchQuery("0056")
                assertEquals(emptyList<PoleMarker>(), awaitItem().poles)
            }
        }
```

Thêm vào `MapQuickViewTest`:

```kotlin
    @Test
    fun the_pole_sheet_titles_the_pole_by_its_field_code() {
        composeRule.setContent {
            LuxMapTheme {
                PoleQuickViewBottomSheet(
                    pole = pole.copy(externalRef = "TB-2024-047"),
                    onDismiss = {},
                    onOpenDetail = {},
                    onNavigate = {},
                )
            }
        }
        composeRule.onNodeWithText("TB-2024-047").assertExists()
        composeRule.onNodeWithText("POLE-0047").assertDoesNotExist()
    }
```

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*MapViewModelTest'`
Expected: FAIL ở test mới (đang khớp `poleId`).

- [ ] **Step 3: Cài đặt**

`MapViewModel.kt`:

```kotlin
private fun GisMapDataset.matching(query: String): MapSearchResults =
    MapSearchResults(
        poles = poles.filter { it.displayCode.contains(query, ignoreCase = true) },
        segments =
            segments.filter {
                it.name.contains(query, ignoreCase = true) || it.displayCode.contains(query, ignoreCase = true)
            },
        cabinets =
            cabinets.filter {
                it.name.contains(query, ignoreCase = true) || it.displayCode.contains(query, ignoreCase = true)
            },
    )
```

`MapSearchResultsList.kt`: `title = pole.poleId,` → `title = pole.displayCode,`; `subtitle = segment.segmentId,` → `subtitle = segment.displayCode,`; `subtitle = cabinet.cabinetId,` → `subtitle = cabinet.displayCode,`. Khoá `items(..., key = { it.poleId })` giữ mã nội bộ.

`PoleQuickViewBottomSheet.kt`: `QuickViewHeader(title = pole.poleId, …)` → `QuickViewHeader(title = pole.displayCode, …)`.

`RoadSegmentQuickViewBottomSheet.kt`: `subtitle = segment.segmentId` → `subtitle = segment.displayCode`.

Kiểm tra test cũ `cabinet search still works in a dataset without poles` (tìm "CAB-A", cabinet không có `externalRef`) vẫn qua vì `displayCode` lùi về `cabinetId`.

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*'`
Expected: PASS.

Run: `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.luxmap.feature.map.ui.MapQuickViewTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/luxmap/feature/map/ui app/src/test/java/com/luxmap/feature/map/ui app/src/androidTest/java/com/luxmap/feature/map/ui
git commit -m "feat(map): show and search poles, routes and cabinets by field code"
```

---

### Task 7: Dữ liệu chi tiết cột như web

**Files:**
- Create: `feature/map/data/FixtureLifetime.kt`
- Modify: `feature/map/data/dto/PoleDetailDto.kt`, `feature/map/data/PoleDetail.kt`, `feature/map/data/RealPoleDetailRepository.kt`
- Test: `feature/map/data/FixtureLifetimeTest.kt` (mới), `feature/map/data/PoleDetailMappingTest.kt`, `feature/map/data/RealPoleDetailRepositoryTest.kt`

**Interfaces:**
- Consumes: `toFeederPower()`, `poleLampState()` (Task 2); `AssetsApi.pole()` + `AssetPoleDetailDto` (Task 4).
- Produces:
  - `fun fixtureLifetimeAlert(ratedHours: Double?, onHours: Double?, remainingHours: Double?): String?`.
  - `data class PoleAssetPhoto(val photoId: String, val createdAt: String, val thumbnailUrl: String)`.
  - `PoleDetail` thêm (đều có mặc định): `powerState: FeederPower = FeederPower.UNKNOWN`, `lampCount: Int? = null`, `lifetimeAlert: String? = null`, `assetPhotos: List<PoleAssetPhoto> = emptyList()`, `externalRef: String? = null`, `nearSensitivePoi: Boolean = false`; thuộc tính `lampState: PoleLampState`, `displayCode: String`.
  - `RealPoleDetailRepository(mapApi: MapApi, assetsApi: AssetsApi)`.

- [ ] **Step 1: Viết test hỏng**

`app/src/test/java/com/luxmap/feature/map/data/FixtureLifetimeTest.kt`:

```kotlin
package com.luxmap.feature.map.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FixtureLifetimeTest {
    @Test
    fun `nothing to say while lifetime is healthy or unknown`() {
        assertNull(fixtureLifetimeAlert(50_000.0, 10_000.0, 40_000.0))
        assertNull(fixtureLifetimeAlert(null, 10_000.0, 40_000.0))
        assertNull(fixtureLifetimeAlert(50_000.0, null, null))
        assertNull(fixtureLifetimeAlert(0.0, 10.0, -10.0))
        assertNull(fixtureLifetimeAlert(50_000.0, Double.NaN, 1.0))
    }

    @Test
    fun `low and over lifetime use the web wording`() {
        assertEquals("Còn 4.000 giờ (8%)", fixtureLifetimeAlert(50_000.0, 46_000.0, 4_000.0))
        assertEquals("Quá tuổi thọ 1.250 giờ", fixtureLifetimeAlert(50_000.0, 51_250.0, -1_250.0))
    }
}
```

Thêm vào `PoleDetailMappingTest` (theo cách dựng DTO sẵn có trong file; dùng helper đang có nếu có, nếu không dựng `PoleDetailDto` đầy đủ như dưới):

```kotlin
    @Test
    fun `circuit, lamp count, lifetime and asset photos are mapped`() {
        val dto =
            PoleDetailDto(
                poleId = "POLE-1",
                communeId = "COM-001",
                powerState = "off",
                fixture =
                    PoleDetailFixtureDto(
                        fixtureType = "led_road_lamp",
                        powerSource = "grid",
                        lampWatt = 60,
                        lampCount = 2,
                        installDate = "2024-03-18",
                        ratedLifetimeHours = 50_000.0,
                        totalOnHours = 51_250.0,
                        remainingLifetimeHours = -1_250.0,
                    ),
                currentStatus = PoleDetailCurrentStatusDto(fixtureStatus = "normal"),
                assetPhotos =
                    listOf(
                        PoleAssetPhotoDto(
                            photoId = "APH-1",
                            createdAt = "2026-11-25T10:00:00Z",
                            thumbnailUrl = "/api/v1/assets/poles/POLE-1/photos/APH-1/thumbnail",
                        ),
                    ),
            )

        val detail = dto.toPoleDetail()

        assertEquals(PoleLampState.OFF, detail.lampState)
        assertEquals(2, detail.lampCount)
        assertEquals("Quá tuổi thọ 1.250 giờ", detail.lifetimeAlert)
        assertEquals("APH-1", detail.assetPhotos.single().photoId)
        assertTrue(detail.assetPhotos.single().thumbnailUrl.endsWith("/api/v1/assets/poles/POLE-1/photos/APH-1/thumbnail"))
    }
```

Trong `RealPoleDetailRepositoryTest`, mọi chỗ `RealPoleDetailRepository(mapApi)` đổi thành `RealPoleDetailRepository(mapApi, assetsApi)` với `val assetsApi = mockk<AssetsApi>()` (không stub, mặc định ném lỗi). Thêm:

```kotlin
    @Test
    fun `the field code and sensitive flag come from the asset inventory`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } returns detailDto()
            val assetsApi = mockk<AssetsApi>()
            coEvery { assetsApi.pole(POLE_ID) } returns
                AssetPoleDetailDto(AssetPoleSummaryDto(externalRef = "TB-047", nearSensitivePoi = true))

            RealPoleDetailRepository(mapApi, assetsApi).observePoleDetail(POLE_ID).test {
                val detail = awaitItem()
                assertEquals("TB-047", detail?.displayCode)
                assertEquals(true, detail?.nearSensitivePoi)
                awaitComplete()
            }
        }

    @Test
    fun `a failing inventory call still shows the map detail`() =
        runTest {
            val mapApi = mockk<MapApi>()
            coEvery { mapApi.poleDetail(POLE_ID) } returns detailDto()

            RealPoleDetailRepository(mapApi, mockk()).observePoleDetail(POLE_ID).test {
                assertEquals(POLE_ID, awaitItem()?.displayCode)
                awaitComplete()
            }
        }
```

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests '*FixtureLifetimeTest' --tests '*PoleDetailMappingTest' --tests '*RealPoleDetailRepositoryTest'`
Expected: FAIL, biên dịch lỗi `Unresolved reference 'fixtureLifetimeAlert'` / `powerState`.

- [ ] **Step 3: Cài đặt**

`feature/map/data/FixtureLifetime.kt`:

```kotlin
package com.luxmap.feature.map.data

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val LIFETIME_LOW_RATIO = 0.1

fun fixtureLifetimeAlert(
    ratedHours: Double?,
    onHours: Double?,
    remainingHours: Double?,
): String? {
    val rated = ratedHours?.takeIf { it.isFinite() && it > 0 } ?: return null
    onHours?.takeIf { it.isFinite() } ?: return null
    val remaining = remainingHours?.takeIf { it.isFinite() } ?: return null
    return when {
        remaining < 0 -> "Quá tuổi thọ ${formatHours(-remaining)} giờ"
        remaining / rated < LIFETIME_LOW_RATIO ->
            "Còn ${formatHours(remaining)} giờ (${(remaining / rated * 100).roundToInt()}%)"
        else -> null
    }
}

private fun formatHours(hours: Double): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(hours.roundToLong())
```

`PoleDetailDto.kt`:
- `PoleDetailDto` thêm `@SerialName("power_state") val powerState: String? = null,` và `@SerialName("asset_photos") val assetPhotos: List<PoleAssetPhotoDto> = emptyList(),`. Cho `currentStatus`, các tham số khác giữ nguyên; nếu test cần dựng DTO thiếu `segmentId`/`segmentName`, kiểm tra chúng đã có mặc định `= null` (đã có).
- `PoleDetailFixtureDto` thêm:

```kotlin
    @SerialName("lamp_count") val lampCount: Int? = null,
    @SerialName("rated_lifetime_hours") val ratedLifetimeHours: Double? = null,
    @SerialName("total_on_hours") val totalOnHours: Double? = null,
    @SerialName("remaining_lifetime_hours") val remainingLifetimeHours: Double? = null,
```

- Thêm:

```kotlin
@Serializable
data class PoleAssetPhotoDto(
    @SerialName("photo_id") val photoId: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("thumbnail_url") val thumbnailUrl: String,
)
```

`PoleDetail.kt`:
- Thêm vào cuối `data class PoleDetail(...)`:

```kotlin
    val powerState: FeederPower = FeederPower.UNKNOWN,
    val lampCount: Int? = null,
    val lifetimeAlert: String? = null,
    val assetPhotos: List<PoleAssetPhoto> = emptyList(),
    val externalRef: String? = null,
    val nearSensitivePoi: Boolean = false,
) {
    val lampState: PoleLampState get() = poleLampState(fixtureStatus, powerState)
    val displayCode: String get() = poleDisplayCode(poleId, externalRef)
}

data class PoleAssetPhoto(
    val photoId: String,
    val createdAt: String,
    val thumbnailUrl: String,
)
```

- Trong `toPoleDetail()` thêm:

```kotlin
        powerState = powerState.toFeederPower(),
        lampCount = fixture?.lampCount,
        lifetimeAlert =
            fixture?.let { fixtureLifetimeAlert(it.ratedLifetimeHours, it.totalOnHours, it.remainingLifetimeHours) },
        assetPhotos = assetPhotos.map { PoleAssetPhoto(it.photoId, it.createdAt, it.thumbnailUrl.toAbsoluteUrl()) },
```

`RealPoleDetailRepository.kt`:

```kotlin
@Singleton
class RealPoleDetailRepository
    @Inject
    constructor(
        private val mapApi: MapApi,
        private val assetsApi: AssetsApi,
    ) : PoleDetailRepository {
        override fun observePoleDetail(poleId: String): Flow<PoleDetail?> =
            flow {
                val detail =
                    try {
                        mapApi.poleDetail(poleId).toPoleDetail()
                    } catch (e: HttpException) {
                        if (e.code() == 404) null else throw e
                    }
                if (detail == null) {
                    emit(null)
                    return@flow
                }
                val asset =
                    try {
                        assetsApi.pole(poleId).pole
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                emit(
                    if (asset == null) {
                        detail
                    } else {
                        detail.copy(externalRef = asset.externalRef, nearSensitivePoi = asset.nearSensitivePoi)
                    },
                )
            }
    }
```

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `.\gradlew.bat testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/luxmap/feature/map/data app/src/test/java/com/luxmap/feature/map/data
git commit -m "feat(map): read circuit state, fixture lifetime and asset photos for pole detail"
```

---

### Task 8: Giao diện chi tiết cột như web

**Files:**
- Modify: `feature/map/ui/PoleDetailScreen.kt`
- Test: `feature/map/ui/PoleDetailScreenTest.kt` (androidTest)

**Interfaces:**
- Consumes: `PoleDetail.lampState`, `displayCode`, `lampCount`, `lifetimeAlert`, `assetPhotos`, `nearSensitivePoi` (Task 7); `PoleLampState.label()`, `badgeColors()` (Task 2); `poleLampLabel()` (`core/common/PoleIdentification.kt`, đã có).

- [ ] **Step 1: Viết test hỏng**

Trong `PoleDetailScreenTest`:
- Thay helper `detail(...)` ở đầu file bằng:

```kotlin
private fun detail(
    iotStatus: String? = "online",
    lat: Double? = 10.8,
    fixtureStatus: AssetCondition = AssetCondition.OUT,
    powerState: FeederPower = FeederPower.UNKNOWN,
    externalRef: String? = null,
    lifetimeAlert: String? = null,
    nearSensitivePoi: Boolean = false,
    assetPhotos: List<PoleAssetPhoto> = emptyList(),
) = PoleDetail(
    poleId = "POLE-0047",
    segmentId = "SEG-1",
    segmentName = "Đường liên xã",
    lat = lat,
    lng = 106.7,
    fixtureType = "led_road_lamp",
    powerSource = "grid",
    lampWatt = 60,
    installDate = "2024-03-18",
    warrantyExpiry = "2027-01-01",
    fixtureStatus = fixtureStatus,
    statusConfidence = 0.9,
    determinedAt = "2026-11-10T03:00:00Z",
    sourceChannel = "cv",
    hasIotNode = iotStatus != null,
    iotNodeStatus = iotStatus,
    iotLastReportAt = "2026-11-17T01:00:00Z",
    luminanceHistory = emptyList(),
    runtimeHistory = emptyList(),
    openFaults = emptyList(),
    recentFrames = emptyList(),
    note = null,
    powerState = powerState,
    lampCount = 2,
    lifetimeAlert = lifetimeAlert,
    assetPhotos = assetPhotos,
    externalRef = externalRef,
    nearSensitivePoi = nearSensitivePoi,
)
```

  Các trường IoT (`hasIotNode`, `iotNodeStatus`, `iotLastReportAt`) vẫn giữ trong model vì DTO còn trả về; chỉ giao diện bỏ dòng IoT.

- Đổi test `iot_status_is_vietnamese_and_navigate_keeps_a_48dp_target` thành:

```kotlin
    @Test
    fun there_is_no_iot_row_and_navigate_keeps_a_48dp_target() {
        var navigated = 0
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState = PoleDetailUiState.Success(detail()),
                    onBack = {},
                    onNavigateToPole = { _, _ -> navigated++ },
                )
            }
        }
        composeRule.onNodeWithText("Trực tuyến", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("IoT").assertDoesNotExist()
        composeRule
            .onNode(hasText("Đường đi") and hasClickAction())
            .performScrollTo()
            .assertTouchTargetIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, navigated)
    }
```

- Thêm:

```kotlin
    @Test
    fun a_broken_lamp_uses_the_web_label_and_alert() {
        composeRule.setContent {
            LuxMapTheme { PoleDetailScreen(uiState = PoleDetailUiState.Success(detail()), onBack = {}) }
        }
        composeRule.onNodeWithText("Hỏng").assertExists()
        composeRule.onNodeWithText("Cần xử lý ngay — đèn hỏng").assertExists()
        composeRule.onNodeWithText("đèn đang tắt", substring = true).assertDoesNotExist()
    }

    @Test
    fun a_normal_lamp_on_a_switched_off_circuit_says_it_is_off() {
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState =
                        PoleDetailUiState.Success(
                            detail(fixtureStatus = AssetCondition.NORMAL, powerState = FeederPower.OFF),
                        ),
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("Đang tắt").assertExists()
    }

    @Test
    fun the_detail_shows_the_web_fixture_facts() {
        composeRule.setContent {
            LuxMapTheme {
                PoleDetailScreen(
                    uiState =
                        PoleDetailUiState.Success(
                            detail(
                                externalRef = "TB-2024-047",
                                lifetimeAlert = "Còn 4.000 giờ (8%)",
                                nearSensitivePoi = true,
                                assetPhotos = listOf(PoleAssetPhoto("APH-1", "2026-11-25T10:00:00Z", "http://x/thumb")),
                            ),
                        ),
                    onBack = {},
                )
            }
        }
        composeRule.onNodeWithText("TB-2024-047").assertExists()
        listOf("Bộ đèn", "Đèn LED, 60W × 2", "Lắp đặt", "Tuổi thọ", "Còn 4.000 giờ (8%)", "Gần trường, cầu", "Ảnh cột đèn")
            .forEach { composeRule.onNodeWithText(it).performScrollTo().assertExists() }
        composeRule.onNodeWithText("Công suất").assertDoesNotExist()
    }
```

(Import `com.luxmap.feature.map.data.FeederPower`, `PoleAssetPhoto`, `com.luxmap.core.theme.AssetCondition` nếu thiếu.)

- [ ] **Step 2: Chạy, xác nhận hỏng**

Run: `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.luxmap.feature.map.ui.PoleDetailScreenTest'`
Expected: FAIL ở 4 test mới/sửa (còn dòng IoT, nhãn cũ, thiếu "Bộ đèn"…).

- [ ] **Step 3: Cài đặt**

`PoleDetailScreen.kt`:
- Top bar: `subtitle = (uiState as? PoleDetailUiState.Success)?.detail?.displayCode,`.
- `PoleHeaderSection`:

```kotlin
        StatusBadge(
            text = detail.lampState.label(),
            colors = detail.lampState.badgeColors(),
            icon = Icons.Rounded.Lightbulb,
        )
```

- `PriorityAlertCard`: `title = "Cần xử lý ngay — đèn đang tắt"` → `title = "Cần xử lý ngay — đèn hỏng"`.
- `PoleDetailContent`: thêm `AssetPhotosSection(photos = detail.assetPhotos)` ngay trước `RecentFramesSection(...)`.
- Thay thân `FixtureInfoSection` (giữ khung `Column` và tiêu đề "Thông tin nhanh"):

```kotlin
        if (detail.fixtureType == null) {
            InfoRow(icon = Icons.Rounded.Lightbulb, label = "Bộ đèn", value = "Chưa lắp đèn")
        } else {
            InfoRow(
                icon = Icons.Rounded.Lightbulb,
                label = "Bộ đèn",
                value = poleLampLabel(detail.fixtureType, detail.lampWatt, detail.lampCount, null) ?: "—",
            )
            InfoRow(
                icon = if (detail.powerSource == "solar") Icons.Rounded.WbSunny else Icons.Rounded.Power,
                label = "Nguồn điện",
                value = if (detail.powerSource == "solar") "Năng lượng mặt trời" else "Lưới điện",
            )
            InfoRow(
                icon = Icons.Rounded.Event,
                label = "Lắp đặt",
                value = detail.installDate?.let { DateFormatUtils.formatPlainDate(it) } ?: "—",
            )
            InfoRow(
                icon = Icons.Rounded.VerifiedUser,
                label = "Bảo hành",
                value = detail.warrantyExpiry?.let { "Đến ${DateFormatUtils.formatPlainDate(it)}" } ?: "—",
            )
            detail.lifetimeAlert?.let {
                InfoRow(icon = Icons.Rounded.HourglassBottom, label = "Tuổi thọ", value = it)
            }
        }
        InfoRow(
            icon = Icons.Rounded.LocationOn,
            label = "Vị trí",
            value =
                if (detail.lat != null && detail.lng != null) {
                    "%.4f, %.4f".format(Locale.US, detail.lat, detail.lng)
                } else {
                    "Chưa có toạ độ"
                },
        )
        if (detail.nearSensitivePoi) {
            InfoRow(icon = Icons.Rounded.Warning, label = "Vị trí nhạy cảm", value = "Gần trường, cầu")
        }
```

  Giữ khối hiển thị `detail.note` phía sau như cũ. Xoá hàm `toIotValueLabel()` và mọi helper chỉ nó dùng (nhãn "Trực tuyến"/"Mất kết nối"); xoá các dòng comment kèm theo.

- Thêm composable mới (cạnh `RecentFramesSection`):

```kotlin
@Composable
private fun AssetPhotosSection(photos: List<PoleAssetPhoto>) {
    if (photos.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(text = "Ảnh cột đèn", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            photos.forEach { photo ->
                Box(modifier = Modifier.size(FRAME_THUMBNAIL_SIZE).clip(MaterialTheme.shapes.small)) {
                    AsyncImage(
                        model = photo.thumbnailUrl,
                        contentDescription = "Ảnh cột đèn ${DateFormatUtils.formatIsoDateOnly(photo.createdAt)}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}
```

  Imports cần thêm: `Icons.Rounded.Event`, `Icons.Rounded.HourglassBottom`, `Icons.Rounded.Warning`, `androidx.compose.foundation.horizontalScroll`, `androidx.compose.foundation.rememberScrollState` (nếu chưa có), `com.luxmap.core.common.poleLampLabel`, `com.luxmap.feature.map.data.PoleAssetPhoto`. Bỏ import `Icons.Rounded.Bolt`, `Icons.Rounded.Wifi` nếu không còn dùng.

- [ ] **Step 4: Chạy, xác nhận qua**

Run: `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.package=com.luxmap.feature.map'`
Expected: PASS toàn bộ gói `feature.map`.

Run: `.\gradlew.bat ktlintCheck testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*' --tests 'com.luxmap.core.theme.*' assembleLocalDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```powershell
git add app/src/main/java/com/luxmap/feature/map/ui/PoleDetailScreen.kt app/src/androidTest/java/com/luxmap/feature/map/ui/PoleDetailScreenTest.kt
git commit -m "feat(map): show the web pole facts, lamp state and asset photos on pole detail"
```

---

## Kiểm tra cuối

- JVM: `.\gradlew.bat ktlintCheck testLocalDebugUnitTest --tests 'com.luxmap.feature.map.*' --tests 'com.luxmap.core.theme.*' --tests 'com.luxmap.core.map.*'`
- Build release và kiểm tra R8 như CI: `.\gradlew.bat assembleServerRelease`, rồi `python scripts/check_r8_api_types.py` (DTO mới phải còn sau R8).
- Máy thật (mở khoá màn hình trước): `$env:ANDROID_SERIAL='R83L50A7C9H'; .\gradlew.bat connectedLocalDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.package=com.luxmap.feature.map'`
- Kiểm tay với BE thật, đặt cạnh Web GIS cùng tài khoản xã:
  - Một mạch đang tắt: cột bình thường trên mạch đó trắng "Đang tắt" ở cả hai bên; đường sơ đồ cấp nguồn trắng có viền tối.
  - Một cột hỏng: đỏ "Hỏng"; chi tiết ghi "Cần xử lý ngay — đèn hỏng".
  - Mã cột, tuyến, tủ, lộ trùng với web; tìm theo mã thực địa ra đúng cột.
  - Chi tiết cột vừa được duyệt lệnh đo GPS: có "Ảnh cột đèn".
  - Cỡ chữ 1,3 và Night Field: badge "Đang tắt", "Sự cố" đọc được.
