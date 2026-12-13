# Khai báo bộ đèn khi hoàn thành lệnh sửa chữa — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Kỹ sư khai báo, cho từng cột có sự cố trong lệnh sửa chữa, mình đã sửa tại chỗ, thay bộ đèn, lắp mới hay chưa sửa được. Nếu có bộ đèn mới thì nhập thông tin bóng, thời hạn bảo hành và chụp ảnh tem nhãn. App gửi phần khai báo này lên `POST /work-orders/{id}/complete` dưới dạng `fixture_changes[]`.

**Architecture:** Package mới `feature/workorder/repairfixture/`:
- `data/`: luật kiểm tra thuần, bảng Room `local_repair_fixture_change` làm bản nháp theo cột, và repository.
- `ui/`: section trên màn chi tiết và bottom sheet khai báo.

Lúc bấm Nộp, repository chép bản khai vào payload `sync_queue` (`CompletionSyncPayload.fixtureChanges`), giống cách lệnh đo GPS cột chép `pole_locations`. Ảnh tem nhãn là evidence `kind=fixture_label` gắn `pole_id`. Ảnh này đi chung luồng upload ảnh của lệnh, và handler `complete_work_order` chờ ảnh lên xong mới gửi. Thông tin bóng hiện tại của từng cột lấy từ `GET /work-orders/{id}/poles`, vốn đã được cache trong `local_pole_list_item`; plan chỉ thêm 4 cột vào bảng đó.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room 2.6.1, Hilt, kotlinx.serialization, WorkManager sync queue, JUnit + MockK, Compose UI test.

**Spec:**
- Backend: `luxmap_backend` nhánh `dev`, PR #357, mục `REPAIR-FIXTURE-CHANGES` (RFC-1…RFC-13) trong `docs/contract-drift.md`.
- Code nguồn của backend: `src/LuxMap.Modules.WorkOrders/WorkOrderFixtureChanges.cs`.
- Nghiệp vụ đã chốt với chủ dự án ngày 2026-12-11 được tóm tắt ngay bên dưới.

## Nghiệp vụ đã chốt (tóm tắt để đối chiếu)

1. Mỗi cột có sự cố trong lệnh (cột của `detail.faults[].pole_id`) bắt buộc chọn một trong 4 cách:

   | Lựa chọn (giá trị gửi lên) | Nhãn trong app |
   |---|---|
   | `repaired_in_place` | Sửa tại chỗ |
   | `replaced` | Thay bộ đèn |
   | `installed_new` | Lắp mới |
   | `not_fixed` | Chưa sửa được |

2. Chọn "Thay bộ đèn" hoặc "Lắp mới" thì nhập:
   - ngày thay `replaced_on`, mặc định là hôm nay;
   - hãng `manufacturer`: bắt buộc, có chip "Không rõ";
   - `lamp_model` và `lamp_code`: tuỳ chọn;
   - `lamp_watt` và `lamp_count`: điền sẵn từ bộ đèn cũ nếu có;
   - `warranty_months`: 0 nghĩa là không bảo hành, để trống nghĩa là chưa rõ;
   - ảnh tem nhãn, hoặc lý do không chụp được.
3. "Chưa sửa được" bắt buộc có ghi chú. Sự cố của cột đó vẫn mở sau khi Quản lý duyệt.
4. Thay bộ đèn mà bộ cũ còn bảo hành tới ngày thay hoặc sau đó: app nhắc mang bộ cũ về. Đây chỉ là lời nhắc, không chặn nộp.
5. Bản khai chỉ được ghi vào tài sản lúc Quản lý duyệt. Nộp lại thì thay toàn bộ danh sách cũ. Ngày thay được giữ qua các lần nộp lại.
6. Luôn gửi `performed_at` (giờ máy lúc bấm Nộp) cho lệnh sửa chữa.

## Global Constraints

- Chat bằng tiếng Việt. Code, tên commit và tên nhánh viết tiếng Anh.
- **Không thêm comment nào vào code.**
- Commit theo `type(scope): description`, scope `repair-fixture`. **Không có dòng `Co-Authored-By: Claude`**, PR không có dòng "Generated with Claude Code".
- Mỗi commit ≤ 400 dòng thay đổi.
- Nhánh `feat/repair-fixture-changes` tạo từ `dev`. Không đụng `main`.
- Làm từng task, dừng lại sau mỗi task cho người dùng xác nhận rồi mới sang task tiếp.
- Không chạy cả bộ test Gradle khi chưa hỏi. Chỉ chạy test của task bằng `--tests`. Chạy `./gradlew ktlintCheck` sau mỗi task.
- UI chỉ dùng token theme (`MaterialTheme.*`, `LuxTheme.*`). Không dùng primitive màu, không `Color(0x…)`. Vùng chạm ≥ 48dp. Typography chỉ dùng 15 slot M3.
- Offline-first: mọi khai báo ghi Room trước, đồng bộ qua `sync_queue`. Không gọi API từ ViewModel.
- Giới hạn server phải khớp đúng:
  - `manufacturer` ≤ 128, `lamp_model` ≤ 128, `lamp_code` ≤ 64;
  - `label_photo_missing_reason` ≤ 500, `note` ≤ 2000;
  - `lamp_watt` 1..10000, `lamp_count` 1..4, `warranty_months` 0..120;
  - `replaced_on` không sau hôm nay và không trước ngày `assigned_at`.
- Cột "Sửa tại chỗ" hoặc "Chưa sửa được" **chỉ gửi** `pole_id`, `action`, `note`. Gửi thêm field bóng thì server trả 400.
- Mã lỗi mới, server đều trả kèm `details.pole_ids`:

  | Mã lỗi | HTTP |
  |---|---|
  | `FIXTURE_CHANGES_REQUIRED` | 409 |
  | `FIXTURE_NOT_IN_SERVICE` | 409 |
  | `FIXTURE_ALREADY_IN_SERVICE` | 409 |
  | `FIXTURE_LABEL_REQUIRED` | 409 |
  | `LAMP_CODE_TAKEN` | 409 |
  | `VALIDATION_FAILED` (khi lỗi thuộc một cột cụ thể) | 400 |

## Review Focus

1. **Lệnh bị trả về rồi nộp lại trên máy khác, hoặc sau khi cài lại app.** Máy không còn bản nháp, nên app phải nạp lại bản khai server đã nhận (`detail.fixture_changes`) thay vì bắt khai lại từ đầu. Test nằm ở Task 7: `seeds declarations from the server report when the device has none`.
2. **Gửi bị gián đoạn: server đã nhận báo cáo nhưng app chưa kịp ghi nhận.** Phải so cả `fixture_changes` để không đánh dấu nhầm là "đã gửi" khi server giữ bản khai khác. Test nằm ở Task 5: `treats a server report with different fixture changes as not received`.
3. **Người dùng đổi một cột từ "Thay bộ đèn" sang "Sửa tại chỗ" sau khi đã chụp ảnh tem nhãn.** Ảnh tem nhãn của cột đó không được upload, và payload không được mang field bóng. Test nằm ở Task 4 (`only uploads label photos of poles that install a fixture`) và Task 2 (`a non-installing action sends only pole, action and note`).
4. **Offline và chưa từng tải danh sách cột.** Không có thông tin bóng cũ, nhưng kỹ sư vẫn phải khai được: không điền sẵn, không chặn "Thay bộ đèn"/"Lắp mới" theo tình trạng bộ đèn. Test nằm ở Task 2: `unknown fixture presence allows both installing actions`.
5. **Server trả lỗi theo cột sau khi đã nộp offline.** Báo cáo phải mở lại được để sửa. Cột lỗi phải hiện đúng câu giải thích. Nút "Gửi lại" không được hiện, vì gửi lại y nguyên sẽ lỗi lần nữa. Test nằm ở Task 5 (`marks the poles named by a fixture error and fails without retry`) và Task 7 (`a fixture error hides resend`).

---

## File Structure

| File | Trách nhiệm |
|---|---|
| `feature/workorder/data/dto/FixtureChangeDto.kt` (mới) | `FixtureChangeRequestDto` (gửi đi), `WorkOrderFixtureChangeDto` (detail trả về) |
| `feature/workorder/data/dto/WorkOrderDetailDto.kt` | thêm `assigned_at`, `fixture_changes` |
| `feature/workorder/data/WorkOrderDetail.kt` | domain `WorkOrderFixtureChange`, `assignedAt`, mapping |
| `feature/survey/data/dto/PoleListItemDto.kt`, `PoleListRepository.kt`, `RealPoleListRepository.kt`, `entity/LocalPoleListItemEntity.kt` | 4 field bộ đèn mới của `/poles` |
| `feature/workorder/data/EvidenceKind.kt` | thêm `FIXTURE_LABEL` |
| `feature/workorder/repairfixture/data/FixtureDeclaration.kt` (mới) | enum `FixtureChangeAction`, `FixtureDeclaration`, luật `problems()`, `toRequestDto()`, `toDeclaration()` |
| `feature/workorder/repairfixture/data/LocalRepairFixtureChangeEntity.kt` (mới) | bảng nháp theo cột |
| `feature/workorder/repairfixture/data/RepairFixtureDao.kt` (mới) | DAO |
| `feature/workorder/repairfixture/data/RepairFixtureRepository.kt` (mới) | interface + `RealRepairFixtureRepository` |
| `core/database/AppDatabase.kt`, `AppMigrations.kt`, `di/DatabaseModule.kt`, `di/RepositoryModule.kt` | v42→v43, đăng ký DAO/repository |
| `feature/workorder/ui/completion/EvidenceCaptureHost.kt`, `EvidenceCaptureViewModel.kt` | chụp ảnh có `poleId` |
| `feature/workorder/data/WorkOrderCompletionRepository.kt`, `RealWorkOrderCompletionRepository.kt`, `dao/WorkOrderCompletionDao.kt`, `sync/WorkOrderSyncPayloads.kt` | chép bản khai vào payload, kèm ảnh tem nhãn, `performed_at` |
| `feature/workorder/data/sync/CompleteWorkOrderSyncHandler.kt`, `WorkOrderReportComparison.kt` | gửi `fixture_changes`, xử lý mã lỗi mới, so báo cáo |
| `feature/workorder/repairfixture/ui/FixtureChangeText.kt` (mới) | nhãn tiếng Việt, câu lỗi |
| `feature/workorder/repairfixture/ui/FixtureDeclarationSheet.kt` (mới) | bottom sheet khai báo một cột |
| `feature/workorder/repairfixture/ui/RepairFixtureSection.kt` (mới) | danh sách cột cần khai và bản tóm tắt chỉ đọc |
| `feature/workorder/ui/detail/WorkOrderDetailUiState.kt`, `WorkOrderDetailViewModel.kt`, `WorkOrderDetailScreen.kt`, `CompletionRecovery.kt` | nối state, chặn nộp, nối màn |
| `feature/home/data/RealHomeRepository.kt` | tải trước danh sách cột của lệnh sửa chữa |

Mọi đường dẫn `feature/...`, `core/...`, `di/...` đều nằm dưới `app/src/main/java/com/luxmap/`. Test nằm dưới `app/src/test/java/com/luxmap/` (unit) hoặc `app/src/androidTest/java/com/luxmap/` (chạy trên máy).

---

### Task 1: Hợp đồng API và model

**Files:**
- Create: `feature/workorder/data/dto/FixtureChangeDto.kt`
- Modify: `feature/workorder/data/dto/WorkOrderDetailDto.kt`
- Modify: `feature/workorder/data/WorkOrderDetail.kt`
- Modify: `feature/workorder/data/EvidenceKind.kt`
- Modify: `feature/survey/data/dto/PoleListItemDto.kt`
- Modify: `feature/survey/data/PoleListRepository.kt`
- Modify: `feature/survey/data/RealPoleListRepository.kt` (chỉ hàm `PoleListItemDto.toDomain()`)
- Test: `test/.../feature/workorder/data/WorkOrderDetailMappingTest.kt`, `test/.../feature/survey/data/PoleListItemMappingTest.kt` (mới)

**Interfaces:**
- Produces:
  - `FixtureChangeRequestDto(poleId: String, action: String, replacedOn: String? = null, manufacturer: String? = null, lampModel: String? = null, lampCode: String? = null, lampWatt: Int? = null, lampCount: Int? = null, warrantyMonths: Int? = null, labelPhotoMissingReason: String? = null, note: String? = null)`
  - `WorkOrderFixtureChangeDto`: các field như trên, cộng `oldFixtureId`, `newFixtureId`, `fixtureMissing: Boolean`; hàm `WorkOrderFixtureChangeDto.asRequest(): FixtureChangeRequestDto`
  - `WorkOrderDetail.assignedAt: Instant?`, `WorkOrderDetail.fixtureChanges: List<WorkOrderFixtureChange>`
  - `WorkOrderFixtureChange(poleId, action, replacedOn: String?, manufacturer, lampModel, lampCode, lampWatt: Int?, lampCount: Int?, warrantyMonths: Int?, labelPhotoMissingReason, note, newFixtureId: String?, fixtureMissing: Boolean)`
  - `EvidenceKind.FIXTURE_LABEL` (`"fixture_label"`)
  - `PoleListItem.fixtureId / warrantyExpiry / manufacturer / lampModel` (đều `String?`)

- [ ] **Step 1: Viết test parse JSON chi tiết lệnh (fail)**

Thêm vào `WorkOrderDetailMappingTest.kt`:

```kotlin
@Test
fun `maps assigned_at and the fixture changes the server holds`() {
    val dto =
        Json { ignoreUnknownKeys = true }.decodeFromString<WorkOrderDetailDto>(
            """
            {"work_order_id":"WO-1","title":"t","task_kind":"repair","wo_status":"done",
             "assigned_at":"2026-12-10T02:00:00Z",
             "fixture_changes":[
               {"pole_id":"P-1","action":"replaced","replaced_on":"2026-12-11","manufacturer":"Rạng Đông",
                "lamp_model":null,"lamp_code":"RD-01","lamp_watt":100,"lamp_count":1,"warranty_months":24,
                "label_photo_missing_reason":null,"note":null,"old_fixture_id":"FX-1","new_fixture_id":null,
                "fixture_missing":false},
               {"pole_id":"P-2","action":"repaired_in_place","replaced_on":null,"manufacturer":null,
                "lamp_model":null,"lamp_code":null,"lamp_watt":null,"lamp_count":null,"warranty_months":null,
                "label_photo_missing_reason":null,"note":"Siết lại đầu cốt","old_fixture_id":null,
                "new_fixture_id":null,"fixture_missing":true}
             ]}
            """.trimIndent(),
        )

    val detail = dto.toWorkOrderDetail()

    assertEquals(Instant.parse("2026-12-10T02:00:00Z"), detail.assignedAt)
    assertEquals(2, detail.fixtureChanges.size)
    assertEquals("replaced", detail.fixtureChanges[0].action)
    assertEquals(24, detail.fixtureChanges[0].warrantyMonths)
    assertTrue(detail.fixtureChanges[1].fixtureMissing)
    assertEquals(
        FixtureChangeRequestDto(
            poleId = "P-1", action = "replaced", replacedOn = "2026-12-11", manufacturer = "Rạng Đông",
            lampCode = "RD-01", lampWatt = 100, lampCount = 1, warrantyMonths = 24,
        ),
        dto.fixtureChanges[0].asRequest(),
    )
}

@Test
fun `an order without fixture_changes maps to an empty list`() {
    val dto =
        Json { ignoreUnknownKeys = true }.decodeFromString<WorkOrderDetailDto>(
            """{"work_order_id":"WO-1","title":"t","task_kind":"repair","wo_status":"in_progress"}""",
        )
    assertEquals(emptyList<WorkOrderFixtureChange>(), dto.toWorkOrderDetail().fixtureChanges)
    assertNull(dto.toWorkOrderDetail().assignedAt)
}
```

Nếu file test chưa import thì thêm: `kotlinx.serialization.json.Json`, `java.time.Instant`, `com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto`, `org.junit.Assert.assertNull`, `org.junit.Assert.assertTrue`.

Tạo `test/.../feature/survey/data/PoleListItemMappingTest.kt`:

```kotlin
package com.luxmap.feature.survey.data

import com.luxmap.feature.survey.data.dto.PoleListItemDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class PoleListItemMappingTest {
    @Test
    fun `maps the fixture identity and warranty of the lamp in service`() {
        val dto =
            Json { ignoreUnknownKeys = true }.decodeFromString<PoleListItemDto>(
                """
                {"pole_id":"P-1","fixture_status":"out","fixture_id":"FX-9","warranty_expiry":"2027-01-31",
                 "manufacturer":"Philips","lamp_model":"BRP131","lamp_watt":60,"lamp_count":2}
                """.trimIndent(),
            )
        val item = dto.toDomain()
        assertEquals("FX-9", item.fixtureId)
        assertEquals("2027-01-31", item.warrantyExpiry)
        assertEquals("Philips", item.manufacturer)
        assertEquals("BRP131", item.lampModel)
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.data.WorkOrderDetailMappingTest" --tests "com.luxmap.feature.survey.data.PoleListItemMappingTest"`
Expected: FAIL biên dịch (`FixtureChangeRequestDto`, `fixtureChanges`, `fixtureId` chưa có).

- [ ] **Step 3: Viết DTO**

`feature/workorder/data/dto/FixtureChangeDto.kt`:

```kotlin
package com.luxmap.feature.workorder.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FixtureChangeRequestDto(
    @SerialName("pole_id") val poleId: String,
    val action: String,
    @SerialName("replaced_on") val replacedOn: String? = null,
    val manufacturer: String? = null,
    @SerialName("lamp_model") val lampModel: String? = null,
    @SerialName("lamp_code") val lampCode: String? = null,
    @SerialName("lamp_watt") val lampWatt: Int? = null,
    @SerialName("lamp_count") val lampCount: Int? = null,
    @SerialName("warranty_months") val warrantyMonths: Int? = null,
    @SerialName("label_photo_missing_reason") val labelPhotoMissingReason: String? = null,
    val note: String? = null,
)

@Serializable
data class WorkOrderFixtureChangeDto(
    @SerialName("pole_id") val poleId: String,
    val action: String,
    @SerialName("replaced_on") val replacedOn: String? = null,
    val manufacturer: String? = null,
    @SerialName("lamp_model") val lampModel: String? = null,
    @SerialName("lamp_code") val lampCode: String? = null,
    @SerialName("lamp_watt") val lampWatt: Int? = null,
    @SerialName("lamp_count") val lampCount: Int? = null,
    @SerialName("warranty_months") val warrantyMonths: Int? = null,
    @SerialName("label_photo_missing_reason") val labelPhotoMissingReason: String? = null,
    val note: String? = null,
    @SerialName("old_fixture_id") val oldFixtureId: String? = null,
    @SerialName("new_fixture_id") val newFixtureId: String? = null,
    @SerialName("fixture_missing") val fixtureMissing: Boolean = false,
)

fun WorkOrderFixtureChangeDto.asRequest() =
    FixtureChangeRequestDto(
        poleId = poleId,
        action = action,
        replacedOn = replacedOn,
        manufacturer = manufacturer,
        lampModel = lampModel,
        lampCode = lampCode,
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason,
        note = note,
    )
```

Trong `WorkOrderDetailDto`, thêm hai field sau `maintenance_ids`:

```kotlin
    @SerialName("assigned_at") val assignedAt: String? = null,
    @SerialName("fixture_changes") val fixtureChanges: List<WorkOrderFixtureChangeDto> = emptyList(),
```

- [ ] **Step 4: Viết domain và mapping**

Trong `WorkOrderDetail.kt`:
- Thêm vào `WorkOrderDetail`, sau `assetTargets`:

```kotlin
    val assignedAt: Instant? = null,
    val fixtureChanges: List<WorkOrderFixtureChange> = emptyList(),
```

- Thêm class:

```kotlin
data class WorkOrderFixtureChange(
    val poleId: String,
    val action: String,
    val replacedOn: String?,
    val manufacturer: String?,
    val lampModel: String?,
    val lampCode: String?,
    val lampWatt: Int?,
    val lampCount: Int?,
    val warrantyMonths: Int?,
    val labelPhotoMissingReason: String?,
    val note: String?,
    val newFixtureId: String?,
    val fixtureMissing: Boolean,
)
```

- Trong `toWorkOrderDetail()`, thêm:

```kotlin
        assignedAt = assignedAt?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() },
        fixtureChanges =
            fixtureChanges.map {
                WorkOrderFixtureChange(
                    poleId = it.poleId,
                    action = it.action,
                    replacedOn = it.replacedOn,
                    manufacturer = it.manufacturer,
                    lampModel = it.lampModel,
                    lampCode = it.lampCode,
                    lampWatt = it.lampWatt,
                    lampCount = it.lampCount,
                    warrantyMonths = it.warrantyMonths,
                    labelPhotoMissingReason = it.labelPhotoMissingReason,
                    note = it.note,
                    newFixtureId = it.newFixtureId,
                    fixtureMissing = it.fixtureMissing,
                )
            },
```

`EvidenceKind.kt`:

```kotlin
enum class EvidenceKind(val wireValue: String) {
    AFTER("after"),
    OBSERVATION("observation"),
    FIXTURE_LABEL("fixture_label"),
}
```

`PoleListItemDto`: thêm 4 dòng sau `segment_name`:

```kotlin
    @SerialName("fixture_id") val fixtureId: String? = null,
    @SerialName("warranty_expiry") val warrantyExpiry: String? = null,
    val manufacturer: String? = null,
    @SerialName("lamp_model") val lampModel: String? = null,
```

`PoleListItem`: thêm `val fixtureId: String? = null, val warrantyExpiry: String? = null, val manufacturer: String? = null, val lampModel: String? = null,` sau `segmentName`.

Trong `PoleListItemDto.toDomain()` (file `RealPoleListRepository.kt`), thêm `fixtureId = fixtureId, warrantyExpiry = warrantyExpiry, manufacturer = manufacturer, lampModel = lampModel,`.

- [ ] **Step 5: Chạy lại test, xác nhận pass**

Run: lệnh ở Step 2. Expected: PASS.

- [ ] **Step 6: ktlint và commit**

```bash
./gradlew ktlintCheck
git add -A app/src/main/java/com/luxmap/feature/workorder/data app/src/main/java/com/luxmap/feature/survey/data app/src/test/java/com/luxmap/feature/workorder/data/WorkOrderDetailMappingTest.kt app/src/test/java/com/luxmap/feature/survey/data/PoleListItemMappingTest.kt
git commit -m "feat(repair-fixture): read fixture changes and lamp identity from the server"
```

---

### Task 2: Luật khai báo (thuần Kotlin)

**Files:**
- Create: `feature/workorder/repairfixture/data/FixtureDeclaration.kt`
- Test: `test/.../feature/workorder/repairfixture/data/FixtureDeclarationRulesTest.kt`

**Interfaces:**
- Consumes: `FixtureChangeRequestDto`, `WorkOrderFixtureChange` (Task 1)
- Produces:
  - `enum class FixtureChangeAction(val wireValue: String) { REPAIRED_IN_PLACE, REPLACED, INSTALLED_NEW, NOT_FIXED }`, có `installsFixture: Boolean` và `fromWire(String?)`
  - `data class FixtureDeclaration(poleId: String, action: FixtureChangeAction, replacedOn: LocalDate? = null, manufacturer: String = "", lampModel: String = "", lampCode: String = "", lampWatt: Int? = null, lampCount: Int? = null, warrantyMonths: Int? = null, labelPhotoMissingReason: String = "", note: String = "", serverErrorCode: String? = null)`
  - `enum class FixtureField { ACTION, REPLACED_ON, MANUFACTURER, LAMP_MODEL, LAMP_CODE, LAMP_WATT, LAMP_COUNT, WARRANTY, LABEL, NOTE }`
  - `data class FixtureContext(today: LocalDate, assignedOn: LocalDate?, hasFixture: Boolean?, hasLabelPhoto: Boolean)`
  - `fun FixtureDeclaration.problems(context: FixtureContext): Set<FixtureField>`
  - `fun FixtureDeclaration.toRequestDto(): FixtureChangeRequestDto`
  - `fun WorkOrderFixtureChange.toDeclaration(): FixtureDeclaration?`
  - `fun FixtureDeclaration.oldFixtureStillUnderWarranty(warrantyExpiry: String?): Boolean`
  - `const val UNKNOWN_MANUFACTURER = "Không rõ"`

- [ ] **Step 1: Viết test (fail)**

```kotlin
package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FixtureDeclarationRulesTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val context = FixtureContext(today, assignedOn = LocalDate.of(2026, 12, 9), hasFixture = true, hasLabelPhoto = true)

    private fun replaced() =
        FixtureDeclaration(
            poleId = "P-1",
            action = FixtureChangeAction.REPLACED,
            replacedOn = today,
            manufacturer = "Rạng Đông",
            lampWatt = 100,
            lampCount = 1,
            warrantyMonths = 24,
        )

    @Test
    fun `a complete replacement has no problems`() {
        assertEquals(emptySet<FixtureField>(), replaced().problems(context))
    }

    @Test
    fun `an installing action needs date, manufacturer, watt, count and a label`() {
        val blank = FixtureDeclaration("P-1", FixtureChangeAction.INSTALLED_NEW)
        assertEquals(
            setOf(
                FixtureField.REPLACED_ON,
                FixtureField.MANUFACTURER,
                FixtureField.LAMP_WATT,
                FixtureField.LAMP_COUNT,
                FixtureField.LABEL,
                FixtureField.ACTION,
            ),
            blank.problems(context.copy(hasLabelPhoto = false)),
        )
    }

    @Test
    fun `the replacement date must fall between the assignment day and today`() {
        assertTrue(FixtureField.REPLACED_ON in replaced().copy(replacedOn = today.plusDays(1)).problems(context))
        assertTrue(FixtureField.REPLACED_ON in replaced().copy(replacedOn = LocalDate.of(2026, 12, 8)).problems(context))
        assertFalse(FixtureField.REPLACED_ON in replaced().copy(replacedOn = LocalDate.of(2026, 12, 9)).problems(context))
        assertFalse(FixtureField.REPLACED_ON in replaced().copy(replacedOn = LocalDate.of(2020, 1, 1)).problems(context.copy(assignedOn = null)))
    }

    @Test
    fun `numbers stay inside the server ranges`() {
        assertTrue(FixtureField.LAMP_WATT in replaced().copy(lampWatt = 0).problems(context))
        assertTrue(FixtureField.LAMP_WATT in replaced().copy(lampWatt = 10_001).problems(context))
        assertTrue(FixtureField.LAMP_COUNT in replaced().copy(lampCount = 5).problems(context))
        assertTrue(FixtureField.WARRANTY in replaced().copy(warrantyMonths = 121).problems(context))
        assertFalse(FixtureField.WARRANTY in replaced().copy(warrantyMonths = 0).problems(context))
        assertFalse(FixtureField.WARRANTY in replaced().copy(warrantyMonths = null).problems(context))
    }

    @Test
    fun `text lengths stay inside the server limits`() {
        assertTrue(FixtureField.MANUFACTURER in replaced().copy(manufacturer = "x".repeat(129)).problems(context))
        assertTrue(FixtureField.LAMP_MODEL in replaced().copy(lampModel = "x".repeat(129)).problems(context))
        assertTrue(FixtureField.LAMP_CODE in replaced().copy(lampCode = "x".repeat(65)).problems(context))
        assertTrue(FixtureField.NOTE in replaced().copy(note = "x".repeat(2001)).problems(context))
    }

    @Test
    fun `a missing label photo is fine with a reason`() {
        val noPhoto = context.copy(hasLabelPhoto = false)
        assertTrue(FixtureField.LABEL in replaced().problems(noPhoto))
        assertFalse(FixtureField.LABEL in replaced().copy(labelPhotoMissingReason = "Tem bị bong").problems(noPhoto))
        assertTrue(FixtureField.LABEL in replaced().copy(labelPhotoMissingReason = "x".repeat(501)).problems(noPhoto))
    }

    @Test
    fun `replaced needs a fixture in service and installed new needs an empty pole`() {
        assertTrue(FixtureField.ACTION in replaced().problems(context.copy(hasFixture = false)))
        val installed = replaced().copy(action = FixtureChangeAction.INSTALLED_NEW)
        assertTrue(FixtureField.ACTION in installed.problems(context.copy(hasFixture = true)))
        assertFalse(FixtureField.ACTION in installed.problems(context.copy(hasFixture = false)))
    }

    @Test
    fun `unknown fixture presence allows both installing actions`() {
        val unknown = context.copy(hasFixture = null)
        assertEquals(emptySet<FixtureField>(), replaced().problems(unknown))
        assertEquals(emptySet<FixtureField>(), replaced().copy(action = FixtureChangeAction.INSTALLED_NEW).problems(unknown))
    }

    @Test
    fun `not fixed needs a note, repaired in place does not`() {
        assertEquals(setOf(FixtureField.NOTE), FixtureDeclaration("P-1", FixtureChangeAction.NOT_FIXED).problems(context))
        assertEquals(emptySet<FixtureField>(), FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE).problems(context))
    }

    @Test
    fun `an installing action sends trimmed lamp fields and blanks as null`() {
        val dto = replaced().copy(manufacturer = "  Rạng Đông ", lampModel = "  ", lampCode = " RD-01 ").toRequestDto()
        assertEquals(
            FixtureChangeRequestDto(
                poleId = "P-1", action = "replaced", replacedOn = "2026-12-11", manufacturer = "Rạng Đông",
                lampModel = null, lampCode = "RD-01", lampWatt = 100, lampCount = 1, warrantyMonths = 24,
                labelPhotoMissingReason = null, note = null,
            ),
            dto,
        )
    }

    @Test
    fun `a non-installing action sends only pole, action and note`() {
        val dto =
            replaced().copy(action = FixtureChangeAction.REPAIRED_IN_PLACE, note = " Siết đầu cốt ").toRequestDto()
        assertEquals(FixtureChangeRequestDto(poleId = "P-1", action = "repaired_in_place", note = "Siết đầu cốt"), dto)
    }

    @Test
    fun `the old fixture is still under warranty on or after the replacement day`() {
        assertTrue(replaced().oldFixtureStillUnderWarranty("2026-12-11"))
        assertTrue(replaced().oldFixtureStillUnderWarranty("2027-06-01"))
        assertFalse(replaced().oldFixtureStillUnderWarranty("2026-12-10"))
        assertFalse(replaced().oldFixtureStillUnderWarranty(null))
        assertFalse(replaced().copy(action = FixtureChangeAction.INSTALLED_NEW).oldFixtureStillUnderWarranty("2027-06-01"))
    }

    @Test
    fun `a server report becomes an editable declaration`() {
        val report =
            WorkOrderFixtureChange(
                poleId = "P-1", action = "replaced", replacedOn = "2026-12-10", manufacturer = "Philips",
                lampModel = null, lampCode = null, lampWatt = 60, lampCount = 2, warrantyMonths = 0,
                labelPhotoMissingReason = null, note = null, newFixtureId = null, fixtureMissing = false,
            )
        val declaration = report.toDeclaration()!!
        assertEquals(LocalDate.of(2026, 12, 10), declaration.replacedOn)
        assertEquals("", declaration.lampModel)
        assertEquals(0, declaration.warrantyMonths)
        assertNull(report.copy(action = "unknown").toDeclaration())
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.repairfixture.data.FixtureDeclarationRulesTest"`
Expected: FAIL biên dịch.

- [ ] **Step 3: Viết code**

`feature/workorder/repairfixture/data/FixtureDeclaration.kt`:

```kotlin
package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import com.luxmap.feature.workorder.data.dto.FixtureChangeRequestDto
import java.time.LocalDate

const val UNKNOWN_MANUFACTURER = "Không rõ"

enum class FixtureChangeAction(val wireValue: String) {
    REPAIRED_IN_PLACE("repaired_in_place"),
    REPLACED("replaced"),
    INSTALLED_NEW("installed_new"),
    NOT_FIXED("not_fixed"),
    ;

    val installsFixture: Boolean get() = this == REPLACED || this == INSTALLED_NEW

    companion object {
        fun fromWire(value: String?): FixtureChangeAction? = entries.firstOrNull { it.wireValue == value }
    }
}

data class FixtureDeclaration(
    val poleId: String,
    val action: FixtureChangeAction,
    val replacedOn: LocalDate? = null,
    val manufacturer: String = "",
    val lampModel: String = "",
    val lampCode: String = "",
    val lampWatt: Int? = null,
    val lampCount: Int? = null,
    val warrantyMonths: Int? = null,
    val labelPhotoMissingReason: String = "",
    val note: String = "",
    val serverErrorCode: String? = null,
)

enum class FixtureField { ACTION, REPLACED_ON, MANUFACTURER, LAMP_MODEL, LAMP_CODE, LAMP_WATT, LAMP_COUNT, WARRANTY, LABEL, NOTE }

data class FixtureContext(
    val today: LocalDate,
    val assignedOn: LocalDate?,
    val hasFixture: Boolean?,
    val hasLabelPhoto: Boolean,
)

fun FixtureDeclaration.problems(context: FixtureContext): Set<FixtureField> =
    buildSet {
        if (note.trim().length > MAX_NOTE) add(FixtureField.NOTE)
        if (action == FixtureChangeAction.NOT_FIXED && note.isBlank()) add(FixtureField.NOTE)
        if (!action.installsFixture) return@buildSet
        if (action == FixtureChangeAction.REPLACED && context.hasFixture == false) add(FixtureField.ACTION)
        if (action == FixtureChangeAction.INSTALLED_NEW && context.hasFixture == true) add(FixtureField.ACTION)
        val date = replacedOn
        if (date == null || date > context.today || context.assignedOn?.let { date < it } == true) {
            add(FixtureField.REPLACED_ON)
        }
        if (manufacturer.isBlank() || manufacturer.trim().length > MAX_NAME) add(FixtureField.MANUFACTURER)
        if (lampModel.trim().length > MAX_NAME) add(FixtureField.LAMP_MODEL)
        if (lampCode.trim().length > MAX_CODE) add(FixtureField.LAMP_CODE)
        if (lampWatt == null || lampWatt !in 1..MAX_WATT) add(FixtureField.LAMP_WATT)
        if (lampCount == null || lampCount !in 1..MAX_COUNT) add(FixtureField.LAMP_COUNT)
        if (warrantyMonths != null && warrantyMonths !in 0..MAX_WARRANTY_MONTHS) add(FixtureField.WARRANTY)
        val reason = labelPhotoMissingReason.trim()
        if (reason.length > MAX_REASON || (!context.hasLabelPhoto && reason.isEmpty())) add(FixtureField.LABEL)
    }

fun FixtureDeclaration.toRequestDto(): FixtureChangeRequestDto {
    val trimmedNote = note.trim().ifEmpty { null }
    if (!action.installsFixture) return FixtureChangeRequestDto(poleId = poleId, action = action.wireValue, note = trimmedNote)
    return FixtureChangeRequestDto(
        poleId = poleId,
        action = action.wireValue,
        replacedOn = replacedOn?.toString(),
        manufacturer = manufacturer.trim().ifEmpty { null },
        lampModel = lampModel.trim().ifEmpty { null },
        lampCode = lampCode.trim().ifEmpty { null },
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason.trim().ifEmpty { null },
        note = trimmedNote,
    )
}

fun FixtureDeclaration.oldFixtureStillUnderWarranty(warrantyExpiry: String?): Boolean {
    if (action != FixtureChangeAction.REPLACED) return false
    val expiry = warrantyExpiry?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
    val date = replacedOn ?: return false
    return !expiry.isBefore(date)
}

fun WorkOrderFixtureChange.toDeclaration(): FixtureDeclaration? {
    val parsed = FixtureChangeAction.fromWire(action) ?: return null
    return FixtureDeclaration(
        poleId = poleId,
        action = parsed,
        replacedOn = replacedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        manufacturer = manufacturer.orEmpty(),
        lampModel = lampModel.orEmpty(),
        lampCode = lampCode.orEmpty(),
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason.orEmpty(),
        note = note.orEmpty(),
    )
}

private const val MAX_NAME = 128
private const val MAX_CODE = 64
private const val MAX_REASON = 500
private const val MAX_NOTE = 2000
private const val MAX_WATT = 10_000
private const val MAX_COUNT = 4
private const val MAX_WARRANTY_MONTHS = 120
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: lệnh ở Step 2. Expected: PASS (13 test).

- [ ] **Step 5: ktlint và commit**

```bash
./gradlew ktlintCheck
git add app/src/main/java/com/luxmap/feature/workorder/repairfixture app/src/test/java/com/luxmap/feature/workorder/repairfixture
git commit -m "feat(repair-fixture): add fixture declaration rules"
```

---

### Task 3: Bảng nháp Room, cache cột, repository

**Files:**
- Create: `feature/workorder/repairfixture/data/LocalRepairFixtureChangeEntity.kt`, `RepairFixtureDao.kt`, `RepairFixtureRepository.kt`
- Modify: `core/database/AppDatabase.kt` (`DATABASE_VERSION = 43`, thêm entity + `abstract fun repairFixtureDao()`)
- Modify: `core/database/AppMigrations.kt` (`MIGRATION_42_43`), `di/DatabaseModule.kt` (đăng ký migration + provide DAO), `di/RepositoryModule.kt` (bind)
- Modify: `feature/survey/data/entity/LocalPoleListItemEntity.kt`, `RealPoleListRepository.kt` (`toEntity`, `LocalPoleListItemEntity.toDomain`)
- Modify: `feature/home/data/RealHomeRepository.kt` (tải trước cột của lệnh sửa chữa)
- Test: `test/.../repairfixture/data/RealRepairFixtureRepositoryTest.kt`, `androidTest/.../core/database/Migration42To43Test.kt`

**Interfaces:**
- Consumes: `FixtureDeclaration`, `FixtureChangeAction`, `toDeclaration()` (Task 2); `WorkOrderFixtureChange` (Task 1)
- Produces:

```kotlin
interface RepairFixtureRepository {
    fun observe(workOrderId: String): Flow<List<FixtureDeclaration>>
    suspend fun declarations(workOrderId: String): List<FixtureDeclaration>
    suspend fun save(workOrderId: String, declaration: FixtureDeclaration)
    suspend fun remove(workOrderId: String, poleId: String)
    suspend fun seedFromServer(workOrderId: String, reports: List<WorkOrderFixtureChange>)
    suspend fun markServerErrors(workOrderId: String, code: String, poleIds: List<String>)
}
```

- [ ] **Step 1: Viết test repository (fail)**

```kotlin
package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RealRepairFixtureRepositoryTest {
    private val dao = mockk<RepairFixtureDao>(relaxed = true)
    private val tokens = mockk<TokenStore> { coEvery { cachedUserId() } returns "U" }
    private val repository = RealRepairFixtureRepository(dao, tokens)

    @Test
    fun `saving a declaration stores it for the signed-in user and clears the server error`() =
        runTest {
            val row = slot<LocalRepairFixtureChangeEntity>()
            coEvery { dao.upsert(capture(row)) } returns Unit
            repository.save(
                "WO-1",
                FixtureDeclaration(
                    "P-1",
                    FixtureChangeAction.REPLACED,
                    replacedOn = LocalDate.of(2026, 12, 11),
                    serverErrorCode = "LAMP_CODE_TAKEN",
                ),
            )
            assertEquals("U", row.captured.ownerUserId)
            assertEquals("replaced", row.captured.action)
            assertEquals("2026-12-11", row.captured.replacedOn)
            assertNull(row.captured.serverErrorCode)
        }

    @Test
    fun `seeds declarations from the server report when the device has none`() =
        runTest {
            coEvery { dao.all("U", "WO-1") } returns emptyList()
            repository.seedFromServer(
                "WO-1",
                listOf(
                    WorkOrderFixtureChange(
                        "P-1", "not_fixed", null, null, null, null, null, null, null, null, "Thiếu xe nâng", null, false,
                    ),
                ),
            )
            coVerify { dao.upsert(match { it.poleId == "P-1" && it.action == "not_fixed" && it.note == "Thiếu xe nâng" }) }
        }

    @Test
    fun `does not overwrite declarations already on the device`() =
        runTest {
            coEvery { dao.all("U", "WO-1") } returns listOf(entity("P-1"))
            repository.seedFromServer(
                "WO-1",
                listOf(WorkOrderFixtureChange("P-1", "not_fixed", null, null, null, null, null, null, null, null, "x", null, false)),
            )
            coVerify(exactly = 0) { dao.upsert(any()) }
        }

    @Test
    fun `server errors are written on the named poles`() =
        runTest {
            repository.markServerErrors("WO-1", "LAMP_CODE_TAKEN", listOf("P-1", "P-2"))
            coVerify { dao.markError("WO-1", listOf("P-1", "P-2"), "LAMP_CODE_TAKEN") }
        }

    @Test
    fun `nothing is read without a signed-in user`() =
        runTest {
            coEvery { tokens.cachedUserId() } returns null
            assertEquals(emptyList<FixtureDeclaration>(), repository.declarations("WO-1"))
        }

    private fun entity(poleId: String) =
        LocalRepairFixtureChangeEntity(
            ownerUserId = "U", workOrderId = "WO-1", poleId = poleId, action = "repaired_in_place",
            replacedOn = null, manufacturer = "", lampModel = "", lampCode = "", lampWatt = null, lampCount = null,
            warrantyMonths = null, labelPhotoMissingReason = "", note = "", serverErrorCode = null,
        )
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.repairfixture.data.RealRepairFixtureRepositoryTest"`
Expected: FAIL biên dịch.

- [ ] **Step 3: Viết entity, DAO, repository**

`LocalRepairFixtureChangeEntity.kt`:

```kotlin
package com.luxmap.feature.workorder.repairfixture.data

import androidx.room.Entity

@Entity(tableName = "local_repair_fixture_change", primaryKeys = ["ownerUserId", "workOrderId", "poleId"])
data class LocalRepairFixtureChangeEntity(
    val ownerUserId: String,
    val workOrderId: String,
    val poleId: String,
    val action: String,
    val replacedOn: String?,
    val manufacturer: String,
    val lampModel: String,
    val lampCode: String,
    val lampWatt: Int?,
    val lampCount: Int?,
    val warrantyMonths: Int?,
    val labelPhotoMissingReason: String,
    val note: String,
    val serverErrorCode: String?,
)
```

`RepairFixtureDao.kt`:

```kotlin
package com.luxmap.feature.workorder.repairfixture.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RepairFixtureDao {
    @Query("SELECT * FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId ORDER BY poleId")
    fun observe(owner: String, workOrderId: String): Flow<List<LocalRepairFixtureChangeEntity>>

    @Query("SELECT * FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId ORDER BY poleId")
    suspend fun all(owner: String, workOrderId: String): List<LocalRepairFixtureChangeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: LocalRepairFixtureChangeEntity)

    @Query("DELETE FROM local_repair_fixture_change WHERE ownerUserId = :owner AND workOrderId = :workOrderId AND poleId = :poleId")
    suspend fun delete(owner: String, workOrderId: String, poleId: String)

    @Query("UPDATE local_repair_fixture_change SET serverErrorCode = :code WHERE workOrderId = :workOrderId AND poleId IN (:poleIds)")
    suspend fun markError(workOrderId: String, poleIds: List<String>, code: String)
}
```

`RepairFixtureRepository.kt`:

```kotlin
package com.luxmap.feature.workorder.repairfixture.data

import com.luxmap.core.security.TokenStore
import com.luxmap.feature.workorder.data.WorkOrderFixtureChange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface RepairFixtureRepository {
    fun observe(workOrderId: String): Flow<List<FixtureDeclaration>>

    suspend fun declarations(workOrderId: String): List<FixtureDeclaration>

    suspend fun save(workOrderId: String, declaration: FixtureDeclaration)

    suspend fun remove(workOrderId: String, poleId: String)

    suspend fun seedFromServer(workOrderId: String, reports: List<WorkOrderFixtureChange>)

    suspend fun markServerErrors(workOrderId: String, code: String, poleIds: List<String>)
}

@Singleton
class RealRepairFixtureRepository
    @Inject
    constructor(
        private val dao: RepairFixtureDao,
        private val tokenStore: TokenStore,
    ) : RepairFixtureRepository {
        override fun observe(workOrderId: String): Flow<List<FixtureDeclaration>> =
            flow {
                val owner = tokenStore.cachedUserId()
                if (owner == null) emit(emptyList()) else emitAll(dao.observe(owner, workOrderId).map { rows -> rows.mapNotNull { it.toDeclaration() } })
            }

        override suspend fun declarations(workOrderId: String): List<FixtureDeclaration> {
            val owner = tokenStore.cachedUserId() ?: return emptyList()
            return dao.all(owner, workOrderId).mapNotNull { it.toDeclaration() }
        }

        override suspend fun save(workOrderId: String, declaration: FixtureDeclaration) {
            val owner = tokenStore.cachedUserId() ?: return
            dao.upsert(declaration.copy(serverErrorCode = null).toEntity(owner, workOrderId))
        }

        override suspend fun remove(workOrderId: String, poleId: String) {
            val owner = tokenStore.cachedUserId() ?: return
            dao.delete(owner, workOrderId, poleId)
        }

        override suspend fun seedFromServer(workOrderId: String, reports: List<WorkOrderFixtureChange>) {
            val owner = tokenStore.cachedUserId() ?: return
            if (reports.isEmpty() || dao.all(owner, workOrderId).isNotEmpty()) return
            reports.mapNotNull { it.toDeclaration() }.forEach { dao.upsert(it.toEntity(owner, workOrderId)) }
        }

        override suspend fun markServerErrors(workOrderId: String, code: String, poleIds: List<String>) {
            if (poleIds.isNotEmpty()) dao.markError(workOrderId, poleIds, code)
        }
    }

private fun FixtureDeclaration.toEntity(owner: String, workOrderId: String) =
    LocalRepairFixtureChangeEntity(
        ownerUserId = owner,
        workOrderId = workOrderId,
        poleId = poleId,
        action = action.wireValue,
        replacedOn = replacedOn?.toString(),
        manufacturer = manufacturer,
        lampModel = lampModel,
        lampCode = lampCode,
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason,
        note = note,
        serverErrorCode = serverErrorCode,
    )

private fun LocalRepairFixtureChangeEntity.toDeclaration(): FixtureDeclaration? {
    val parsed = FixtureChangeAction.fromWire(action) ?: return null
    return FixtureDeclaration(
        poleId = poleId,
        action = parsed,
        replacedOn = replacedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        manufacturer = manufacturer,
        lampModel = lampModel,
        lampCode = lampCode,
        lampWatt = lampWatt,
        lampCount = lampCount,
        warrantyMonths = warrantyMonths,
        labelPhotoMissingReason = labelPhotoMissingReason,
        note = note,
        serverErrorCode = serverErrorCode,
    )
}
```

- [ ] **Step 4: Migration, đăng ký DB/DI, cache cột**

Trong `AppMigrations.kt`:

```kotlin
val MIGRATION_42_43: Migration =
    object : Migration(42, 43) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS local_repair_fixture_change (ownerUserId TEXT NOT NULL, " +
                    "workOrderId TEXT NOT NULL, poleId TEXT NOT NULL, action TEXT NOT NULL, replacedOn TEXT, " +
                    "manufacturer TEXT NOT NULL, lampModel TEXT NOT NULL, lampCode TEXT NOT NULL, lampWatt INTEGER, " +
                    "lampCount INTEGER, warrantyMonths INTEGER, labelPhotoMissingReason TEXT NOT NULL, " +
                    "note TEXT NOT NULL, serverErrorCode TEXT, PRIMARY KEY(ownerUserId, workOrderId, poleId))",
            )
            db.execSQL("ALTER TABLE local_pole_list_item ADD COLUMN fixtureId TEXT")
            db.execSQL("ALTER TABLE local_pole_list_item ADD COLUMN warrantyExpiry TEXT")
            db.execSQL("ALTER TABLE local_pole_list_item ADD COLUMN manufacturer TEXT")
            db.execSQL("ALTER TABLE local_pole_list_item ADD COLUMN lampModel TEXT")
        }
    }
```

- `AppDatabase.kt`: `DATABASE_VERSION = 43`; thêm `LocalRepairFixtureChangeEntity::class` vào `entities`; thêm `abstract fun repairFixtureDao(): RepairFixtureDao`.
- `DatabaseModule.kt`: import và thêm `MIGRATION_42_43` sau `MIGRATION_41_42`. Thêm:

```kotlin
    @Provides
    fun provideRepairFixtureDao(db: AppDatabase): RepairFixtureDao = db.repairFixtureDao()
```

- `RepositoryModule.kt`:

```kotlin
    @Binds
    @Singleton
    abstract fun bindRepairFixtureRepository(impl: RealRepairFixtureRepository): RepairFixtureRepository
```

Chép đúng annotation mà các binding khác trong file đang dùng.

- `LocalPoleListItemEntity`: thêm `val fixtureId: String? = null, val warrantyExpiry: String? = null, val manufacturer: String? = null, val lampModel: String? = null,`.
- Trong `RealPoleListRepository.kt`, hàm `PoleListItem.toEntity()` và `LocalPoleListItemEntity.toDomain()`: thêm `fixtureId = fixtureId, warrantyExpiry = warrantyExpiry, manufacturer = manufacturer, lampModel = lampModel,`.

Trong `RealHomeRepository`:
- inject thêm `private val poleLists: PoleListRepository`;
- ngay sau lời gọi `maintenanceAssets.prefetch(...)`, thêm:

```kotlin
                snapshot.items
                    .filter { it.taskKind == "repair" && it.woStatus in setOf("assigned", "in_progress") }
                    .forEach { runCatching { poleLists.poles(it.workOrderId) } }
```

`PoleListRepository.poles` trả `Result`, nên lỗi mạng không làm hỏng Home. Phải giữ `runCatching` để lỗi bất ngờ khác cũng không làm hỏng. Sửa test `RealHomeRepositoryTest` (nếu có) để truyền thêm mock `PoleListRepository(relaxed = true)`.

- [ ] **Step 5: Viết test migration (chạy trên máy)**

`androidTest/.../core/database/Migration42To43Test.kt`: chép đúng khung của `Migration34To35Test.kt` (cùng `MigrationTestHelper`). Test cần:
1. Tạo DB v42 và chèn 1 dòng `local_pole_list_item`.
2. Chạy `MIGRATION_42_43`.
3. Assert dòng cũ còn, 4 cột mới là `NULL`.
4. Chèn và đọc lại được một dòng `local_repair_fixture_change`.

Trước khi viết, kiểm tra `app/schemas/com.luxmap.core.database.AppDatabase/42.json` có tồn tại. File `43.json` do Room tự sinh khi build.

- [ ] **Step 6: Chạy test**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.repairfixture.data.*" --tests "com.luxmap.feature.home.*"`
Expected: PASS.

Test migration: hỏi người dùng trước khi chạy `connectedDebugAndroidTest`, vì lệnh này gỡ app trên máy (`reference_device_test_gotchas`). Nếu được đồng ý: `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.luxmap.core.database.Migration42To43Test`

- [ ] **Step 7: ktlint và commit**

Ước tính ~330 dòng, kể cả file schema `43.json`. Nếu vượt 400 dòng thì tách 2 commit: (a) Room + DI + migration, (b) repository + Home prefetch.

```bash
./gradlew ktlintCheck
git add -A app/src/main/java app/src/test/java app/src/androidTest/java app/schemas
git commit -m "feat(repair-fixture): store fixture declarations on the device"
```

---

### Task 4: Ảnh tem nhãn theo cột và đưa bản khai vào hàng đợi

**Files:**
- Modify: `feature/workorder/ui/completion/EvidenceCaptureHost.kt`, `EvidenceCaptureViewModel.kt`
- Modify: `feature/workorder/data/WorkOrderCompletionRepository.kt`, `RealWorkOrderCompletionRepository.kt`
- Modify: `feature/workorder/data/dao/WorkOrderCompletionDao.kt` (`stageEvidenceCompletion`)
- Modify: `feature/workorder/data/sync/WorkOrderSyncPayloads.kt`
- Modify: `feature/workorder/ui/detail/WorkOrderDetailScreen.kt` (kiểu của `evidenceRequest`)
- Test: `test/.../workorder/data/RealWorkOrderCompletionRepositoryTest.kt`

**Interfaces:**
- Consumes: `RepairFixtureRepository.declarations()`, `toRequestDto()`, `installsFixture` (Task 2–3), `EvidenceKind.FIXTURE_LABEL` (Task 1)
- Produces:
  - `data class EvidenceRequest(val kind: EvidenceKind, val poleId: String? = null)` (file `EvidenceCaptureHost.kt`)
  - `EvidenceCaptureHost(request: EvidenceRequest?, onRequestHandled: () -> Unit, ...)`
  - `WorkOrderCompletionRepository.captureEvidence(..., poleId: String? = null)`
  - `CompletionSyncPayload.fixtureChanges: List<FixtureChangeRequestDto>?` (`@SerialName("fixture_changes")`)
  - `WorkOrderCompletionDao.stageEvidenceCompletion(completion, kind, hasServerAfterEvidence = false, performedAt = null, fixtureChanges = null, labelPoleIds = emptySet())`

- [ ] **Step 1: Viết test repository (fail)**

Thêm vào `RealWorkOrderCompletionRepositoryTest.kt`. Constructor của repository nhận thêm `repairFixtureRepository`, nên sửa hàm dựng hiện có trong test để truyền `mockk<RepairFixtureRepository>(relaxed = true)`.

```kotlin
@Test
fun `a repair report carries its fixture declarations, the label photos and the time it was sent`() =
    runTest {
        coEvery { repairFixtures.declarations("WO-1") } returns
            listOf(
                FixtureDeclaration(
                    "P-1", FixtureChangeAction.REPLACED, replacedOn = LocalDate.of(2026, 12, 11),
                    manufacturer = "Philips", lampWatt = 60, lampCount = 1,
                ),
                FixtureDeclaration("P-2", FixtureChangeAction.REPAIRED_IN_PLACE),
            )
        coEvery { evidence.cached("WO-1") } returns emptyList()
        val changes = slot<List<FixtureChangeRequestDto>>()
        val labels = slot<Set<String>>()
        val performed = slot<String>()
        coEvery {
            dao.stageEvidenceCompletion(any(), "after", false, capture(performed), capture(changes), capture(labels))
        } returns true

        repository.submitCompletion("WO-1", "repair", "Đã thay bộ đèn cột 1", null, null)

        assertEquals(listOf("P-1", "P-2"), changes.captured.map { it.poleId })
        assertEquals(setOf("P-1"), labels.captured)
        assertTrue(Instant.parse(performed.captured) <= Instant.now())
    }

@Test
fun `a repair without declarations sends no fixture_changes`() =
    runTest {
        coEvery { repairFixtures.declarations("WO-1") } returns emptyList()
        coEvery { evidence.cached("WO-1") } returns emptyList()
        coEvery { dao.stageEvidenceCompletion(any(), "after", false, any(), isNull(), emptySet()) } returns true

        repository.submitCompletion("WO-1", "repair", "Đã đấu lại dây nguồn", null, null)

        coVerify { dao.stageEvidenceCompletion(any(), "after", false, any(), isNull(), emptySet()) }
    }
```

Trong test, tên các biến mock (`dao`, `evidence`, `repository`) chỉnh cho khớp tên đang dùng trong file.

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.data.RealWorkOrderCompletionRepositoryTest"`
Expected: FAIL biên dịch.

- [ ] **Step 3: Payload và DAO**

`CompletionSyncPayload`: thêm field cuối:

```kotlin
    @SerialName("fixture_changes") val fixtureChanges: List<FixtureChangeRequestDto>? = null,
```

`stageEvidenceCompletion` trong `WorkOrderCompletionDao`:
- Đổi chữ ký và phần lấy ảnh như dưới.
- Vòng lặp `for (photo in evidence)` giữ nguyên.
- Payload đổi thành `CompletionSyncPayload(workOrderId, evidence.map { it.clientOpId }, performedAt = performedAt, fixtureChanges = fixtureChanges)`.

```kotlin
    @Transaction
    suspend fun stageEvidenceCompletion(
        completion: LocalWorkOrderCompletionEntity,
        kind: String,
        hasServerAfterEvidence: Boolean = false,
        performedAt: String? = null,
        fixtureChanges: List<FixtureChangeRequestDto>? = null,
        labelPoleIds: Set<String> = emptySet(),
    ): Boolean {
        val workOrderId = completion.workOrderId
        val previous = completionByWorkOrderId(workOrderId)
        if (previous != null && previous.submitStatus != "draft") return false

        val primary = evidenceForCompletion(workOrderId, kind)
        check(kind != "after" || primary.isNotEmpty() || hasServerAfterEvidence) {
            "An after photo is required for repair completion"
        }
        val labels =
            if (labelPoleIds.isEmpty()) {
                emptyList()
            } else {
                evidenceForCompletion(workOrderId, EvidenceKind.FIXTURE_LABEL.wireValue).filter { it.poleId in labelPoleIds }
            }
        val evidence = primary + labels
```

- [ ] **Step 4: Repository và luồng chụp**

Trong `RealWorkOrderCompletionRepository`:
- inject `private val repairFixtureRepository: RepairFixtureRepository`;
- trong `submitCompletion`, thay khối `if (evidenceKind != null) { ... }` bằng:

```kotlin
            if (evidenceKind != null) {
                val hasServerAfterEvidence =
                    taskKind == "repair" && evidenceRepository.cached(workOrderId).any { it.kind == "after" }
                val performedAt = if (taskKind == "maintenance" || taskKind == "repair") nowMillis() else null
                val declarations =
                    if (taskKind == "repair") repairFixtureRepository.declarations(workOrderId) else emptyList()
                val staged =
                    dao.stageEvidenceCompletion(
                        completion,
                        evidenceKind.wireValue,
                        hasServerAfterEvidence,
                        performedAt,
                        declarations.map { it.toRequestDto() }.ifEmpty { null },
                        declarations.filter { it.action.installsFixture }.map { it.poleId }.toSet(),
                    )
                if (staged) {
                    syncQueueManager.triggerSync()
                }
                return
            }
```

`captureEvidence` (interface và Real) nhận thêm `poleId: String? = null`, truyền vào `LocalWorkOrderEvidenceEntity(poleId = poleId, ...)`.

`EvidenceCaptureViewModel`:

```kotlin
        private var poleId: String? = savedStateHandle.get<String>("evidencePoleId")

        fun beginCapture(captureKind: EvidenceKind, capturePoleId: String? = null) {
            kind = captureKind
            poleId = capturePoleId
            savedStateHandle["evidencePoleId"] = capturePoleId
            clientOpId = UUID.randomUUID().toString().also { savedStateHandle["cameraOperationId"] = it }
            missingLocation.forEach { it.file.delete() }
            missingLocation.clear()
            _state.value = EvidenceCaptureState()
        }
```

Trong `persist(...)`, truyền `poleId = poleId` vào `repository.captureEvidence(...)`.

`EvidenceCaptureHost.kt`:
- thêm `data class EvidenceRequest(val kind: EvidenceKind, val poleId: String? = null)`;
- đổi tham số `request: EvidenceKind?` thành `request: EvidenceRequest?`;
- chỗ đang gọi `viewModel.beginCapture(request)` đổi thành `viewModel.beginCapture(request.kind, request.poleId)`;
- `activeKind` lưu `request.kind.wireValue`.

`WorkOrderDetailScreen.kt`:
- `var evidenceRequest by remember { mutableStateOf<EvidenceRequest?>(null) }`;
- hai chỗ gán đổi thành `EvidenceRequest(EvidenceKind.OBSERVATION)` và `EvidenceRequest(EvidenceKind.AFTER)`.

- [ ] **Step 5: Chạy test, xác nhận pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.data.RealWorkOrderCompletionRepositoryTest" --tests "com.luxmap.feature.workorder.ui.completion.*"`
Expected: PASS. Nếu test có sẵn của `EvidenceCaptureViewModel` gọi `beginCapture(kind)` thì vẫn chạy được, nhờ tham số mặc định.

- [ ] **Step 6: Test ảnh tem nhãn chỉ upload cho cột lắp bộ đèn**

DAO là abstract class có `@Transaction`, nên không dùng mockk được. Thêm test instrumented vào `androidTest/.../workorder/data/dao/` (nếu đã có test DAO completion thì thêm vào file đó, chưa có thì tạo `WorkOrderCompletionDaoLabelTest.kt`, dùng in-memory `AppDatabase`):

```kotlin
@Test
fun only_uploads_label_photos_of_poles_that_install_a_fixture() = runTest {
    dao.insertEvidence(evidence("A1", kind = "after"))
    dao.insertEvidence(evidence("L1", kind = "fixture_label", poleId = "P-1"))
    dao.insertEvidence(evidence("L2", kind = "fixture_label", poleId = "P-2"))

    dao.stageEvidenceCompletion(completion(), "after", labelPoleIds = setOf("P-1"))

    val queued = syncQueueDao.all().filter { it.opType == "upload_work_order_evidence" }.map { it.clientOpId }
    assertEquals(setOf("A1", "L1"), queued.toSet())
}
```

`evidence(...)`, `completion()` và `syncQueueDao.all()` dùng helper đang có trong các test DAO cùng thư mục. Nếu chưa có `all()` thì đọc bằng `syncQueueDao.observeStatusesFor(listOf("A1","L1","L2")).first()`. Chỉ chạy trên máy khi người dùng đồng ý.

- [ ] **Step 7: ktlint và commit**

```bash
./gradlew ktlintCheck
git add -A app/src/main/java/com/luxmap/feature/workorder app/src/test/java app/src/androidTest/java
git commit -m "feat(repair-fixture): queue fixture declarations and label photos with the report"
```

---

### Task 5: Gửi lên server, xử lý lỗi theo cột, đối chiếu báo cáo

**Files:**
- Modify: `feature/workorder/data/dto/WorkOrderCompletionDto.kt` (`CompleteWorkOrderRequestDto`)
- Modify: `feature/workorder/data/sync/CompleteWorkOrderSyncHandler.kt`
- Modify: `feature/workorder/data/WorkOrderReportComparison.kt`
- Modify: `feature/workorder/data/dao/WorkOrderCompletionDao.kt` (`retryEvidenceSubmission`)
- Test: `test/.../workorder/data/sync/CompleteWorkOrderSyncHandlerTest.kt`, `test/.../workorder/data/EvidenceReconciliationTest.kt`

**Interfaces:**
- Consumes: `CompletionSyncPayload.fixtureChanges` (Task 4), `RepairFixtureRepository.markServerErrors` (Task 3), `WorkOrderFixtureChangeDto.asRequest()` (Task 1)
- Produces:
  - `CompleteWorkOrderRequestDto.fixtureChanges: List<FixtureChangeRequestDto>?`
  - `internal val FIXTURE_REPORT_ERRORS: Set<String>`
  - `internal val REOPEN_ONLY_ERRORS: Set<String>` (`FIXTURE_REPORT_ERRORS + POLE_EVIDENCE_REQUIRED`)

- [ ] **Step 1: Viết test handler (fail)**

Thêm vào `CompleteWorkOrderSyncHandlerTest.kt`:
- Handler nhận thêm `repairFixtures: RepairFixtureRepository`, nên sửa chỗ dựng handler trong test.
- Hàm `httpException` có sẵn chỉ tạo body không có `details`. Thêm helper:

```kotlin
private fun fixtureError(code: Int, errorCode: String, poles: List<String>) =
    HttpException(
        Response.error<Any>(
            code,
            """{"error":{"code":"$errorCode","message":"x","details":{"pole_ids":${poles.joinToString(",", "[", "]") { "\"$it\"" }}}}}"""
                .toResponseBody("application/json".toMediaType()),
        ),
    )
```

Các test:

```kotlin
@Test
fun `sends the queued fixture changes with the report`() =
    runTest {
        val changes = listOf(FixtureChangeRequestDto(poleId = "P-1", action = "repaired_in_place"))
        val body = slot<CompleteWorkOrderRequestDto>()
        coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
        coEvery { api.detail("WO-1") } returns detailDto().copy(woStatus = "in_progress")
        coEvery { api.complete("WO-1", capture(body)) } returns detailDto()

        handler.handle(Json.encodeToString(CompletionSyncPayload("WO-1", fixtureChanges = changes)))

        assertEquals(changes, body.captured.fixtureChanges)
    }

@Test
fun `marks the poles named by a fixture error and fails without retry`() =
    runTest {
        coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
        coEvery { api.detail("WO-1") } returns detailDto().copy(woStatus = "in_progress")
        coEvery { api.complete("WO-1", any()) } throws fixtureError(409, "LAMP_CODE_TAKEN", listOf("P-1"))

        val result =
            handler.handle(
                Json.encodeToString(
                    CompletionSyncPayload("WO-1", fixtureChanges = listOf(FixtureChangeRequestDto("P-1", "replaced"))),
                ),
            )

        assertEquals(SyncOpResult.Failed("LAMP_CODE_TAKEN"), result)
        coVerify { repairFixtures.markServerErrors("WO-1", "LAMP_CODE_TAKEN", listOf("P-1")) }
        coVerify { dao.updateCompletionSubmitStatus("WO-1", "failed") }
    }

@Test
fun `a missing label photo on the server refreshes the evidence cache`() =
    runTest {
        coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
        coEvery { api.detail("WO-1") } returns detailDto().copy(woStatus = "in_progress")
        coEvery { api.complete("WO-1", any()) } throws fixtureError(409, "FIXTURE_LABEL_REQUIRED", listOf("P-1"))

        handler.handle(
            Json.encodeToString(
                CompletionSyncPayload("WO-1", fixtureChanges = listOf(FixtureChangeRequestDto("P-1", "replaced"))),
            ),
        )

        coVerify { evidenceRepository.invalidate("WO-1") }
    }

@Test
fun `a validation error without poles stays a plain failure`() =
    runTest {
        coEvery { dao.completionByWorkOrderId("WO-1") } returns completion()
        coEvery { api.detail("WO-1") } returns detailDto().copy(woStatus = "in_progress")
        coEvery { api.complete("WO-1", any()) } throws httpException(400, "VALIDATION_FAILED")

        handler.handle(
            Json.encodeToString(
                CompletionSyncPayload("WO-1", fixtureChanges = listOf(FixtureChangeRequestDto("P-1", "replaced"))),
            ),
        )

        coVerify(exactly = 0) { repairFixtures.markServerErrors(any(), any(), any()) }
    }
```

Tên `evidenceRepository` trong test chỉnh cho khớp mock đang có. `completion()` và `detailDto()` dùng helper có sẵn đầu file.

Thêm vào `EvidenceReconciliationTest.kt` (hoặc tạo `RepairReportComparisonTest.kt` cùng package `com.luxmap.feature.workorder.data`):

```kotlin
@Test
fun `treats a server report with different fixture changes as not received`() {
    val completion =
        LocalWorkOrderCompletionEntity("WO-1", "Đã thay bộ đèn cột 1", null, null, "C-1", "pending")
    val sent = listOf(FixtureChangeRequestDto("P-1", "replaced", replacedOn = "2026-12-11", manufacturer = "Philips", lampWatt = 60, lampCount = 1))
    val remote =
        WorkOrderDetailDto(
            workOrderId = "WO-1", title = "t", taskKind = "repair", woStatus = "done",
            reportNote = "Đã thay bộ đèn cột 1",
            fixtureChanges =
                listOf(
                    WorkOrderFixtureChangeDto("P-1", "replaced", replacedOn = "2026-12-11", manufacturer = "Philips", lampWatt = 60, lampCount = 2),
                ),
        )
    val payload = CompletionSyncPayload("WO-1", fixtureChanges = sent)

    assertFalse(remote.holdsReportOf(completion, payload))
    assertTrue(remote.copy(fixtureChanges = listOf(remote.fixtureChanges[0].copy(lampCount = 1))).holdsReportOf(completion, payload))
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.data.sync.CompleteWorkOrderSyncHandlerTest" --tests "com.luxmap.feature.workorder.data.*Report*" --tests "com.luxmap.feature.workorder.data.EvidenceReconciliationTest"`
Expected: FAIL.

- [ ] **Step 3: Viết code**

`CompleteWorkOrderRequestDto`: thêm `@SerialName("fixture_changes") val fixtureChanges: List<FixtureChangeRequestDto>? = null,`.

`CompleteWorkOrderSyncHandler`:
- inject `private val repairFixtures: RepairFixtureRepository`;
- trong `api.complete(...)`, thêm `fixtureChanges = payload.fixtureChanges,`;
- trong `catch (e: HttpException)`, thêm nhánh **trước** nhánh `e.code() == 409 -> resolveConflict(...)`:

```kotlin
                    payload.fixtureChanges != null && error != null && error.isFixtureReportError() -> {
                        if (error.code == FIXTURE_LABEL_REQUIRED) evidenceRepository.invalidate(payload.workOrderId)
                        repairFixtures.markServerErrors(payload.workOrderId, error.code, error.poleIds())
                        dao.updateCompletionSubmitStatus(payload.workOrderId, "failed")
                        SyncOpResult.Failed(error.code)
                    }
```

Cuối file, thêm:

```kotlin
internal const val FIXTURE_LABEL_REQUIRED = "FIXTURE_LABEL_REQUIRED"

internal val FIXTURE_REPORT_ERRORS =
    setOf(
        "FIXTURE_CHANGES_REQUIRED",
        "FIXTURE_NOT_IN_SERVICE",
        "FIXTURE_ALREADY_IN_SERVICE",
        FIXTURE_LABEL_REQUIRED,
        "LAMP_CODE_TAKEN",
        "VALIDATION_FAILED",
    )

internal val REOPEN_ONLY_ERRORS = FIXTURE_REPORT_ERRORS + POLE_EVIDENCE_REQUIRED

private fun ApiErrorBody.isFixtureReportError(): Boolean =
    code in FIXTURE_REPORT_ERRORS && (code != "VALIDATION_FAILED" || poleIds().isNotEmpty())
```

`WorkOrderCompletionDao.retryEvidenceSubmission`: đổi `if (operation.lastError == POLE_EVIDENCE_REQUIRED) return false` thành `if (operation.lastError in REOPEN_ONLY_ERRORS) return false`.

`WorkOrderReportComparison.kt`, trong `holdsReportOf`:
- ngay sau dòng `if (payload?.poleLocations != null) return false`, thêm:

```kotlin
    if (taskKind == "repair" && payload?.fixtureChanges != null) return matchesFixtureReport(payload.fixtureChanges)
```

- và thêm hàm:

```kotlin
private fun WorkOrderDetailDto.matchesFixtureReport(expected: List<FixtureChangeRequestDto>): Boolean {
    val received = fixtureChanges.associateBy { it.poleId }
    return received.size == fixtureChanges.size && fixtureChanges.size == expected.size &&
        expected.all { sent -> received[sent.poleId]?.asRequest() == sent }
}
```

- [ ] **Step 4: Chạy test, xác nhận pass**

Run: lệnh ở Step 2. Expected: PASS. Các test cũ của handler vẫn phải xanh.

- [ ] **Step 5: ktlint và commit**

```bash
./gradlew ktlintCheck
git add -A app/src/main/java/com/luxmap/feature/workorder/data app/src/test/java/com/luxmap/feature/workorder/data
git commit -m "feat(repair-fixture): send fixture changes and reopen the report on per-pole errors"
```

---

### Task 6: Bottom sheet khai báo một cột

**Files:**
- Create: `feature/workorder/repairfixture/ui/FixtureChangeText.kt`
- Create: `feature/workorder/repairfixture/ui/FixtureDeclarationSheet.kt`
- Test: `test/.../repairfixture/ui/FixtureChangeTextTest.kt`, `androidTest/.../repairfixture/ui/FixtureDeclarationSheetTest.kt`

**Interfaces:**
- Consumes: `FixtureDeclaration`, `FixtureField`, `FixtureContext`, `problems()`, `oldFixtureStillUnderWarranty()`, `UNKNOWN_MANUFACTURER` (Task 2); `PoleListItem` (Task 1); `LocalWorkOrderEvidenceEntity`; `LuxBottomSheet`
- Produces:
  - `fun FixtureChangeAction.label(): String`
  - `fun FixtureField.message(): String`
  - `fun fixtureServerErrorMessage(code: String): String`
  - `fun FixtureDeclaration.summary(): String`
  - `fun newDeclaration(poleId: String, action: FixtureChangeAction, pole: PoleListItem?, today: LocalDate): FixtureDeclaration`
  - Composable:

```kotlin
@Composable
fun FixtureDeclarationSheet(
    poleLabel: String,
    initial: FixtureDeclaration?,
    pole: PoleListItem?,
    contextFor: (FixtureDeclaration) -> FixtureContext,
    labelPhotos: List<LocalWorkOrderEvidenceEntity>,
    onCaptureLabel: (FixtureDeclaration) -> Unit,
    onRemoveLabel: (String) -> Unit,
    onSave: (FixtureDeclaration) -> Unit,
    onDismiss: () -> Unit,
)
```

- [ ] **Step 1: Viết test chữ và giá trị mặc định (fail)**

```kotlin
package com.luxmap.feature.workorder.repairfixture.ui

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class FixtureChangeTextTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val pole = PoleListItem("P-1", 1, null, null, "out", lampWatt = 100, lampCount = 2, fixtureId = "FX-1")

    @Test
    fun `labels match the agreed wording`() {
        assertEquals("Sửa tại chỗ", FixtureChangeAction.REPAIRED_IN_PLACE.label())
        assertEquals("Thay bộ đèn", FixtureChangeAction.REPLACED.label())
        assertEquals("Lắp mới", FixtureChangeAction.INSTALLED_NEW.label())
        assertEquals("Chưa sửa được", FixtureChangeAction.NOT_FIXED.label())
    }

    @Test
    fun `a new installing declaration starts today with the old lamp numbers`() {
        val declaration = newDeclaration("P-1", FixtureChangeAction.REPLACED, pole, today)
        assertEquals(today, declaration.replacedOn)
        assertEquals(100, declaration.lampWatt)
        assertEquals(2, declaration.lampCount)
        assertEquals("", declaration.manufacturer)
    }

    @Test
    fun `a non-installing declaration carries no lamp numbers`() {
        val declaration = newDeclaration("P-1", FixtureChangeAction.NOT_FIXED, pole, today)
        assertNull(declaration.replacedOn)
        assertNull(declaration.lampWatt)
    }

    @Test
    fun `every field and server error has a message`() {
        FixtureField.entries.forEach { assert(it.message().isNotBlank()) }
        listOf(
            "FIXTURE_CHANGES_REQUIRED", "FIXTURE_NOT_IN_SERVICE", "FIXTURE_ALREADY_IN_SERVICE",
            "FIXTURE_LABEL_REQUIRED", "LAMP_CODE_TAKEN", "VALIDATION_FAILED", "SOMETHING_NEW",
        ).forEach { assert(fixtureServerErrorMessage(it).isNotBlank()) }
    }

    @Test
    fun `summary names the action and the new lamp`() {
        val declaration =
            FixtureDeclaration("P-1", FixtureChangeAction.REPLACED, today, manufacturer = "Philips", lampWatt = 60, lampCount = 2, warrantyMonths = 24)
        assertEquals("Thay bộ đèn · Philips · 2 × 60W · BH 24 tháng", declaration.summary())
        assertEquals("Sửa tại chỗ", FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE).summary())
    }
}
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.repairfixture.ui.FixtureChangeTextTest"`
Expected: FAIL biên dịch.

- [ ] **Step 3: Viết `FixtureChangeText.kt`**

```kotlin
package com.luxmap.feature.workorder.repairfixture.ui

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import java.time.LocalDate

fun FixtureChangeAction.label(): String =
    when (this) {
        FixtureChangeAction.REPAIRED_IN_PLACE -> "Sửa tại chỗ"
        FixtureChangeAction.REPLACED -> "Thay bộ đèn"
        FixtureChangeAction.INSTALLED_NEW -> "Lắp mới"
        FixtureChangeAction.NOT_FIXED -> "Chưa sửa được"
    }

fun FixtureField.message(): String =
    when (this) {
        FixtureField.ACTION -> "Cách xử lý không khớp tình trạng bộ đèn của cột"
        FixtureField.REPLACED_ON -> "Ngày thay phải từ ngày nhận lệnh tới hôm nay"
        FixtureField.MANUFACTURER -> "Nhập hãng, hoặc chọn \"Không rõ\""
        FixtureField.LAMP_MODEL -> "Model tối đa 128 ký tự"
        FixtureField.LAMP_CODE -> "Mã đèn tối đa 64 ký tự"
        FixtureField.LAMP_WATT -> "Công suất từ 1 đến 10000 W"
        FixtureField.LAMP_COUNT -> "Số bóng từ 1 đến 4"
        FixtureField.WARRANTY -> "Bảo hành từ 0 đến 120 tháng"
        FixtureField.LABEL -> "Chụp ảnh tem nhãn, hoặc ghi lý do không chụp được"
        FixtureField.NOTE -> "Ghi rõ lý do chưa sửa được (tối đa 2000 ký tự)"
    }

fun fixtureServerErrorMessage(code: String): String =
    when (code) {
        "FIXTURE_CHANGES_REQUIRED" -> "Cột này chưa được khai báo."
        "FIXTURE_NOT_IN_SERVICE" -> "Cột không còn bộ đèn đang lắp. Hãy chọn \"Lắp mới\"."
        "FIXTURE_ALREADY_IN_SERVICE" -> "Cột đã có bộ đèn. Hãy chọn \"Thay bộ đèn\"."
        "FIXTURE_LABEL_REQUIRED" -> "Máy chủ chưa nhận ảnh tem nhãn. Chụp lại hoặc ghi lý do."
        "LAMP_CODE_TAKEN" -> "Mã đèn đã được dùng ở cột khác trong xã."
        else -> "Thông tin khai báo chưa hợp lệ. Kiểm tra ngày thay và các số liệu."
    }

fun FixtureDeclaration.summary(): String {
    if (!action.installsFixture) return action.label()
    val parts = mutableListOf(action.label())
    manufacturer.trim().takeIf { it.isNotEmpty() }?.let(parts::add)
    if (lampWatt != null && lampCount != null) parts += "$lampCount × ${lampWatt}W"
    when (warrantyMonths) {
        null -> Unit
        0 -> parts += "Không bảo hành"
        else -> parts += "BH $warrantyMonths tháng"
    }
    return parts.joinToString(" · ")
}

fun newDeclaration(
    poleId: String,
    action: FixtureChangeAction,
    pole: PoleListItem?,
    today: LocalDate,
): FixtureDeclaration =
    if (action.installsFixture) {
        FixtureDeclaration(poleId, action, replacedOn = today, lampWatt = pole?.lampWatt, lampCount = pole?.lampCount)
    } else {
        FixtureDeclaration(poleId, action)
    }
```

- [ ] **Step 4: Chạy test chữ, xác nhận pass**

Run: lệnh ở Step 2. Expected: PASS.

- [ ] **Step 5: Viết `FixtureDeclarationSheet.kt`**

Cấu trúc, từ trên xuống:
1. `LuxBottomSheet(title = "Khai báo $poleLabel", onDismiss)`. Nội dung là `Column` cuộn được, padding ngang `Spacing.lg`.
2. **Cách xử lý:** 4 `FilterChip` chia 2 hàng (`FlowRow`), nhãn `label()`. Đổi lựa chọn thì giữ `note`, còn các field khác lấy từ `newDeclaration(...)`. Trường hợp riêng: đổi giữa REPLACED và INSTALLED_NEW thì giữ nguyên các field bóng đã nhập.
3. Khi `action.installsFixture`:
   - **Ngày thay:** `OutlinedTextField` readOnly, hiện `dd/MM/yyyy`; bấm vào mở `DatePickerDialog` (Material 3, `rememberDatePickerState`, đổi millis ↔ `LocalDate` theo `ZoneOffset.UTC`).
   - **Hãng:** `OutlinedTextField` + `AssistChip("Không rõ")` gán `UNKNOWN_MANUFACTURER`.
   - **Model**, **Mã đèn:** tuỳ chọn, một dòng.
   - **Công suất mỗi bóng (W)**, **Số bóng:** hai ô `KeyboardType.Number` cùng một hàng. Ô rỗng ↔ `null`, chỉ nhận chữ số.
   - **Bảo hành (tháng):** số; `supportingText = "0 = không bảo hành · để trống = chưa rõ"`.
   - **Ảnh tem nhãn:** dùng lại `CompletionEvidenceSection(title = "Ảnh tem nhãn", required = labelPhotoMissingReason.isBlank(), photos = labelPhotos, editable = true, onAdd = { onCaptureLabel(draft) }, onRemove = onRemoveLabel)`. Bên dưới là `Checkbox` "Không chụp được tem nhãn". Tick vào thì hiện ô lý do, bỏ tick thì xoá lý do.
   - Nếu `draft.oldFixtureStillUnderWarranty(pole?.warrantyExpiry)`: thẻ `surfaceContainerHigh` có icon `Icons.Outlined.Info`, nội dung: "Bộ đèn cũ còn bảo hành tới dd/MM/yyyy. Mang bộ cũ về để làm thủ tục bảo hành."
4. **Ghi chú:** bắt buộc khi NOT_FIXED (`CompletionFieldHeader(required = action == NOT_FIXED)`), nhiều dòng.
5. Mỗi field có lỗi trong `draft.problems(contextFor(draft))` thì hiện `isError = true` và `supportingText = field.message()`. **Chỉ hiện lỗi sau khi người dùng đã bấm "Lưu" một lần** (`var showErrors by rememberSaveable { mutableStateOf(false) }`), để form mới mở không đỏ cả màn.
6. Nút `Button("Lưu khai báo")` full width, ≥ 48dp, bật khi đã chọn cách xử lý. Bấm thì `showErrors = true`; sau đó `onSave(draft)` **luôn được gọi**, kể cả khi còn lỗi. Bản nháp được lưu lại, chặn nộp là việc của Task 7. Sheet chỉ đóng khi `problems` rỗng; còn lỗi thì sheet vẫn mở và hiện lỗi.

State của form: `var draft by rememberSaveable(stateSaver = FixtureDeclarationSaver) { mutableStateOf(initial) }`, kiểu `FixtureDeclaration?`. `FixtureDeclarationSaver` là `listSaver` đặt trong cùng file:

```kotlin
private val FixtureDeclarationSaver =
    listSaver<FixtureDeclaration?, String?>(
        save = { value ->
            if (value == null) {
                emptyList()
            } else {
                listOf(
                    value.poleId, value.action.wireValue, value.replacedOn?.toString(), value.manufacturer,
                    value.lampModel, value.lampCode, value.lampWatt?.toString(), value.lampCount?.toString(),
                    value.warrantyMonths?.toString(), value.labelPhotoMissingReason, value.note,
                )
            }
        },
        restore = { saved ->
            if (saved.isEmpty()) {
                null
            } else {
                FixtureDeclaration(
                    poleId = saved[0]!!,
                    action = FixtureChangeAction.fromWire(saved[1])!!,
                    replacedOn = saved[2]?.let(LocalDate::parse),
                    manufacturer = saved[3].orEmpty(),
                    lampModel = saved[4].orEmpty(),
                    lampCode = saved[5].orEmpty(),
                    lampWatt = saved[6]?.toIntOrNull(),
                    lampCount = saved[7]?.toIntOrNull(),
                    warrantyMonths = saved[8]?.toIntOrNull(),
                    labelPhotoMissingReason = saved[9].orEmpty(),
                    note = saved[10].orEmpty(),
                )
            }
        },
    )
```

Chữ chỉ dùng slot `bodyLarge`/`bodyMedium`/`labelLarge`/`titleMedium`, màu chỉ dùng `MaterialTheme.colorScheme.*`.

- [ ] **Step 6: Compose UI test (chạy trên máy)**

`androidTest/.../repairfixture/ui/FixtureDeclarationSheetTest.kt`, 4 case:
1. Chọn "Thay bộ đèn": hiện ô "Ngày thay", và ô công suất đã điền `100`.
2. Bấm "Lưu khai báo" khi hãng trống: hiện chữ "Nhập hãng, hoặc chọn \"Không rõ\"", `onSave` vẫn được gọi 1 lần, sheet không đóng (`onDismiss` không được gọi).
3. Bấm chip "Không rõ": ô hãng có giá trị "Không rõ".
4. Bộ cũ còn bảo hành (`pole.warrantyExpiry = "2027-01-01"`): hiện lời nhắc chứa "Mang bộ cũ về".

Nút ở cuối sheet luôn gọi `.performScrollTo()` trước `.performClick()` (`reference_compose_scroll_click_gotcha`). Chỉ chạy trên máy khi người dùng đồng ý.

- [ ] **Step 7: ktlint và commit**

Ước tính ~330 dòng. Nếu vượt 400 thì tách: (a) `FixtureChangeText` + test, (b) sheet + UI test.

```bash
./gradlew ktlintCheck
git add -A app/src/main/java/com/luxmap/feature/workorder/repairfixture/ui app/src/test/java app/src/androidTest/java
git commit -m "feat(repair-fixture): add the per-pole fixture declaration sheet"
```

---

### Task 7: Section trên màn chi tiết, chặn nộp, nạp lại bản khai, khôi phục khi lỗi

**Files:**
- Create: `feature/workorder/repairfixture/ui/RepairFixtureSection.kt`
- Modify: `feature/workorder/ui/detail/WorkOrderDetailUiState.kt`, `WorkOrderDetailViewModel.kt`, `WorkOrderDetailScreen.kt`, `CompletionRecovery.kt` (nếu cần)
- Test: `test/.../ui/detail/RepairFixtureSubmitGateTest.kt` (mới), `test/.../ui/detail/WorkOrderDetailViewModelTest.kt`, `test/.../ui/detail/DetailViewModelFixture.kt`

**Interfaces:**
- Consumes: mọi thứ của Task 1–6
- Produces:
  - Trong `WorkOrderDetailUiState.Success`: `fixtureDeclarations: List<FixtureDeclaration> = emptyList()`, `orderPoles: List<PoleListItem> = emptyList()`, `serverLabelPoleIds: Set<String> = emptySet()`, `today: LocalDate = LocalDate.now()`
  - `fun Success.fixturePoleIds(): List<String>`
  - `fun Success.fixtureContext(poleId: String): FixtureContext`
  - `fun Success.fixtureDeclarationsReady(): Boolean`
  - `fun Success.hasFixtureServerError(): Boolean`
  - Trong ViewModel: `fun saveFixtureDeclaration(declaration: FixtureDeclaration)`, `fun captureFixtureLabel(declaration: FixtureDeclaration, onReady: () -> Unit)`

- [ ] **Step 1: Viết test cổng nộp (fail)**

```kotlin
package com.luxmap.feature.workorder.ui.detail

import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class RepairFixtureSubmitGateTest {
    private val today = LocalDate.of(2026, 12, 11)

    private fun fault(id: String, poleId: String?) =
        WorkOrderFaultDetail(id, poleId, 10.0, 106.0, "lamp_out", "in_progress", "high", null)

    private val detail =
        WorkOrderDetail(
            workOrderId = "WO-1", title = "Sửa đèn", woStatus = "in_progress", taskKind = "repair",
            dueDate = null, scheduledDate = null, note = null, allowedActions = listOf("complete"),
            faults = listOf(fault("F-1", "P-1"), fault("F-2", "P-1"), fault("F-3", "P-2"), fault("F-4", null)),
            assignedAt = Instant.parse("2026-12-09T01:00:00Z"),
        )

    private val after =
        LocalWorkOrderEvidenceEntity("A-1", "WO-1", "after", "/f", Instant.EPOCH, 0.0, 0.0, "draft")

    private fun state(declarations: List<FixtureDeclaration>) =
        WorkOrderDetailUiState.Success(
            detail = detail,
            localEvidence = listOf(after),
            reportNote = "Đã thay bộ đèn cột 1",
            fixtureDeclarations = declarations,
            orderPoles = listOf(PoleListItem("P-1", 1, null, null, "out", fixtureId = "FX-1")),
            serverLabelPoleIds = setOf("P-1"),
            today = today,
        )

    @Test
    fun `fixture poles are the distinct poles of the order's faults`() {
        assertEquals(listOf("P-1", "P-2"), state(emptyList()).fixturePoleIds())
    }

    @Test
    fun `a repair cannot be submitted until every fault pole is declared without problems`() {
        val p1 =
            FixtureDeclaration("P-1", FixtureChangeAction.REPLACED, today, manufacturer = "Philips", lampWatt = 60, lampCount = 1)
        assertFalse(state(listOf(p1)).canSubmit())
        assertFalse(state(listOf(p1, FixtureDeclaration("P-2", FixtureChangeAction.NOT_FIXED))).canSubmit())
        assertTrue(state(listOf(p1, FixtureDeclaration("P-2", FixtureChangeAction.NOT_FIXED, note = "Thiếu xe nâng"))).canSubmit())
    }

    @Test
    fun `the context knows the pole's fixture, the assignment day and the label photo`() {
        val context = state(emptyList()).fixtureContext("P-1")
        assertEquals(true, context.hasFixture)
        assertEquals(LocalDate.of(2026, 12, 9), context.assignedOn)
        assertTrue(context.hasLabelPhoto)
        assertEquals(null, state(emptyList()).fixtureContext("P-2").hasFixture)
    }

    @Test
    fun `a fixture error hides resend`() {
        val failed = state(listOf(FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE, serverErrorCode = "FIXTURE_CHANGES_REQUIRED")))
        assertTrue(failed.hasFixtureServerError())
        assertEquals(
            listOf(CompletionRecovery.EDIT_REPORT),
            completionRecoveryActions("repair", listOf("synced"), photoMissingOnServer = failed.hasFixtureServerError()),
        )
    }
}
```

`assignedOn` đổi `Instant` sang ngày theo `ZoneId.of("Asia/Ho_Chi_Minh")`, khớp giờ địa phương server dùng (RFC-5). Test dùng 01:00Z nên ra ngày 09.

Thêm vào `WorkOrderDetailViewModelTest.kt`:
- `DetailViewModelFixture` nhận thêm `repairFixtures: RepairFixtureRepository = mockk(relaxed = true)`, `every { repairFixtures.observe("W") } returns flowOf(emptyList())`.

```kotlin
@Test
fun `seeds declarations from the server report when the device has none`() =
    runTest {
        val report = WorkOrderFixtureChange("P-1", "not_fixed", null, null, null, null, null, null, null, null, "Thiếu xe nâng", null, false)
        fixture.create(fixture.detail("repair").copy(allowedActions = listOf("complete"), fixtureChanges = listOf(report)))
        advanceUntilIdle()
        coVerify { fixture.repairFixtures.seedFromServer("W", listOf(report)) }
    }

@Test
fun `saving a declaration goes through the repository`() =
    runTest {
        val vm = fixture.create(fixture.detail("repair").copy(allowedActions = listOf("complete")))
        advanceUntilIdle()
        val declaration = FixtureDeclaration("P-1", FixtureChangeAction.REPAIRED_IN_PLACE)
        vm.saveFixtureDeclaration(declaration)
        advanceUntilIdle()
        coVerify { fixture.repairFixtures.save("W", declaration) }
    }
```

- [ ] **Step 2: Chạy test, xác nhận fail**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.ui.detail.RepairFixtureSubmitGateTest" --tests "com.luxmap.feature.workorder.ui.detail.WorkOrderDetailViewModelTest"`
Expected: FAIL.

- [ ] **Step 3: UiState**

Trong `WorkOrderDetailUiState.kt`:
- thêm 4 field vào `Success` như phần Interfaces;
- đổi nhánh `"repair"` của `canSubmit()` thành `"repair" -> noteValid && hasAfterEvidence() && fixtureDeclarationsReady()`;
- thêm:

```kotlin
private val serverZone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

fun WorkOrderDetailUiState.Success.fixturePoleIds(): List<String> =
    if (detail.taskKind == "repair") detail.faults.mapNotNull { it.poleId }.distinct() else emptyList()

fun WorkOrderDetailUiState.Success.fixtureContext(poleId: String): FixtureContext {
    val pole = orderPoles.firstOrNull { it.poleId == poleId }
    val hasLabel =
        poleId in serverLabelPoleIds ||
            localEvidence.any { it.kind == "fixture_label" && it.poleId == poleId && it.uploadStatus != "superseded" }
    return FixtureContext(
        today = today,
        assignedOn = detail.assignedAt?.atZone(serverZone)?.toLocalDate(),
        hasFixture = pole?.let { it.fixtureId != null },
        hasLabelPhoto = hasLabel,
    )
}

fun WorkOrderDetailUiState.Success.fixtureDeclarationsReady(): Boolean =
    fixturePoleIds().all { poleId ->
        val declaration = fixtureDeclarations.firstOrNull { it.poleId == poleId }
        declaration != null && declaration.problems(fixtureContext(poleId)).isEmpty()
    }

fun WorkOrderDetailUiState.Success.hasFixtureServerError(): Boolean =
    fixtureDeclarations.any { it.serverErrorCode != null }
```

Nếu `orderPoles` rỗng (chưa từng tải được danh sách cột) thì `hasFixture = null`, và luật ở Task 2 cho chọn cả hai cách lắp. Đây chính là Review Focus #4.

- [ ] **Step 4: ViewModel**

Trong `WorkOrderDetailViewModel`:
- inject `private val repairFixtureRepository: RepairFixtureRepository`;
- thêm `private val orderPolesState = MutableStateFlow<List<PoleListItem>>(emptyList())` và `private val serverLabelPoleIds = MutableStateFlow<Set<String>>(emptySet())`;
- trong `refreshPoleLabels`: sau mỗi lần gán `poleLabelsState.value = orderPoleLabels(detail, X)`, gán thêm `orderPolesState.value = X` (`cached` rồi `it.poles`);
- trong `refreshServerEvidence`, nhánh `repair`: thay hai dòng đếm ảnh "after" bằng:

```kotlin
                val cached = evidenceRepository.cached(workOrderId)
                serverAfterEvidenceCount.value = cached.count { it.kind == "after" }
                serverLabelPoleIds.value = cached.filter { it.kind == "fixture_label" }.mapNotNull { it.poleId }.toSet()
                val fresh = evidenceRepository.refresh(workOrderId)
                serverAfterEvidenceCount.value = fresh.count { it.kind == "after" }
                serverLabelPoleIds.value = fresh.filter { it.kind == "fixture_label" }.mapNotNull { it.poleId }.toSet()
```

- trong `collectDetail`, ngay sau `detailState.value = detail`, thêm:

```kotlin
                        if (detail.taskKind == "repair" && "complete" in detail.allowedActions) {
                            launch { repairFixtureRepository.seedFromServer(workOrderId, detail.fixtureChanges) }
                        }
```

- Nối 3 flow mới vào chuỗi `combine` đang có: thêm một `.combine(combine(repairFixtureRepository.observe(workOrderId), orderPolesState, serverLabelPoleIds) { d, p, l -> Triple(d, p, l) })` ở cuối chuỗi, rồi chép 3 giá trị vào `Success(...)` ở nơi đang dựng state (`fixtureDeclarations = d, orderPoles = p, serverLabelPoleIds = l`). Giữ nguyên cách dựng state hiện có; chỉ thêm tham số.
- Thêm:

```kotlin
        fun saveFixtureDeclaration(declaration: FixtureDeclaration) {
            viewModelScope.launch { repairFixtureRepository.save(workOrderId, declaration) }
        }

        fun captureFixtureLabel(declaration: FixtureDeclaration, onReady: () -> Unit) {
            val current = _uiState.value as? WorkOrderDetailUiState.Success ?: return
            viewModelScope.launch {
                repairFixtureRepository.save(workOrderId, declaration)
                flushDraft()
                prepareReworkIfNeeded(current)
                onReady()
            }
        }
```

`DetailViewModelFixture.create(...)`: truyền thêm `repairFixtures`.

- [ ] **Step 5: Section và nối màn**

`RepairFixtureSection.kt`:

```kotlin
@Composable
internal fun RepairFixtureSection(
    poleIds: List<String>,
    poleLabel: (String) -> String,
    declarations: List<FixtureDeclaration>,
    problemsOf: (FixtureDeclaration) -> Set<FixtureField>,
    locked: Boolean,
    onOpen: (String) -> Unit,
)
```

- `CountedSectionHeader(title = "Khai báo bộ đèn", count = "$done/${poleIds.size} cột")`. `done` là số cột đã khai và không có vấn đề nào.
- Trong `LuxCard`, mỗi cột là một hàng (`ListItem`, chiều cao ≥ 56dp, `Modifier.clickable(enabled = !locked)`):
  - headline: `poleLabel(id)`;
  - supporting: `declaration?.summary() ?: "Chưa khai báo"`;
  - nếu có `serverErrorCode`, dòng thứ hai là `fixtureServerErrorMessage(code)` màu `colorScheme.error`;
  - còn nếu đã khai mà còn vấn đề: "Chưa đủ thông tin" màu `colorScheme.error`;
  - trailing: icon `Icons.Outlined.ChevronRight` khi còn sửa được.
- Hàng chưa khai: badge icon + nhãn, không dùng màu đơn thuần.

Trong `WorkOrderDetailScreen.kt`, ở khối repair (nơi gọi `RepairCompletionSection`, dòng ~904):
1. Đặt `RepairFixtureSection` **trước** `RepairCompletionSection`. Hiện khi `state.fixturePoleIds().isNotEmpty() && (canComplete || state.fixtureDeclarations.isNotEmpty())`.
   - `poleLabel = { state.poleLabels.poleCodes[it] ?: it }`
   - `problemsOf = { it.problems(state.fixtureContext(it.poleId)) }`
   - `locked = !canComplete || state.isSubmitting`
   - `onOpen = { editingFixturePoleId = it }`
2. Khi không sửa được nữa (`!canComplete`) và `state.fixtureDeclarations.isEmpty()` mà `state.detail.fixtureChanges.isNotEmpty()`: gọi cùng section với `declarations = state.detail.fixtureChanges.mapNotNull { it.toDeclaration() }`, `locked = true`. Đây là bản tóm tắt chỉ đọc sau khi đã nộp hoặc đã duyệt.
3. Thêm state `var editingFixturePoleId by rememberSaveable { mutableStateOf<String?>(null) }`. Khi khác null thì hiện `FixtureDeclarationSheet`:
   - `initial = state.fixtureDeclarations.firstOrNull { it.poleId == id }`
   - `pole = state.orderPoles.firstOrNull { it.poleId == id }`
   - `contextFor = { state.fixtureContext(it.poleId) }`
   - `labelPhotos = state.localEvidence.filter { it.kind == "fixture_label" && it.poleId == id }`
   - `onCaptureLabel = { viewModel.captureFixtureLabel(it) { evidenceRequest = EvidenceRequest(EvidenceKind.FIXTURE_LABEL, id) } }`
   - `onRemoveLabel = onRemoveEvidence`
   - `onSave = viewModel::saveFixtureDeclaration`
   - `onDismiss = { editingFixturePoleId = null }`
4. `RepairCompletionSection` vẫn nhận `photos = state.localEvidence.filter { it.kind == "after" }` như cũ. Ảnh tem nhãn không lẫn vào ảnh sau sửa chữa.
5. Đổi placeholder ô "Vật tư đã thay" thành "VD: dây nguồn 2m, đầu cốt". Thông tin bóng giờ nằm trong phần khai báo.
6. Trong khối khôi phục báo cáo lỗi (gọi `completionRecoveryActions`, dòng ~926): `photoMissingOnServer = state.poleMeasurements.any { it.photoMissingOnServer } || state.hasFixtureServerError()`.

Nếu cột có sự cố nằm ngoài phạm vi xã của người gọi, `/poles` không trả cột đó. Khi đó `poleLabel` hiện `pole_id`.

- [ ] **Step 6: Chạy test, xác nhận pass**

Run: `./gradlew :app:testDebugUnitTest --tests "com.luxmap.feature.workorder.ui.detail.*"`
Expected: PASS, kể cả `WorkOrderDetailViewModelTest` và `MaintenanceCompletionRulesTest` cũ.

Sau đó hỏi người dùng có chạy `WorkOrderDetailScreenTest` (instrumented) trên máy không. Nếu chạy và test cũ về lệnh sửa chữa fail vì giờ cần khai báo, thì sửa dữ liệu test đó: cho lệnh không có fault, hoặc fault không có `poleId`.

- [ ] **Step 7: ktlint và commit**

Ước tính ~380 dòng. Nếu vượt 400 thì tách: (a) UiState + ViewModel + test, (b) section + nối màn.

```bash
./gradlew ktlintCheck
git add -A app/src/main/java/com/luxmap/feature/workorder app/src/test/java/com/luxmap/feature/workorder
git commit -m "feat(repair-fixture): require a fixture declaration for every fault pole before completing"
```

---

### Task 8: Tài liệu và kiểm tra trên máy thật

**Files:**
- Modify: `CLAUDE.md` (thêm mục "Khai báo bộ đèn khi hoàn thành lệnh sửa chữa (REPAIR-FIXTURE-CHANGES) — THÊM 2026-12-11")
- Modify: `docs/contract-drift.md` (một dòng `fixture_changes` / `fixture_label` / 4 field `/poles` / `assigned_at`, kèm nguồn RFC-1…13)

- [ ] **Step 1: Viết mục CLAUDE.md**

Theo khuôn các mục khác, ngắn gọn, gồm:
- nguồn (BE PR #357, drift RFC-1…13, SELF-SIGNED);
- luồng 4 cách xử lý;
- bảng `local_repair_fixture_change` (Room v43, `MIGRATION_42_43`) và 4 cột mới của `local_pole_list_item`;
- `fixture_changes` nằm trong payload `sync_queue`;
- ảnh `fixture_label` gắn `pole_id`, upload trước `complete`;
- lỗi theo cột → mở lại báo cáo, không gửi lại;
- `performed_at` gửi cho cả lệnh sửa chữa;
- những gì chưa làm: cờ đổi bảo hành, API bộ đèn đã gỡ (RFC-13);
- những gì chưa thử thật (điền sau Step 3).

- [ ] **Step 2: Commit tài liệu**

```bash
git add CLAUDE.md docs/contract-drift.md
git commit -m "docs(repair-fixture): note the fixture declaration flow"
```

- [ ] **Step 3: Kiểm tra trên máy thật (người dùng làm cùng, BE local nhánh `dev`)**

Danh sách kiểm, chạy lần lượt và ghi kết quả vào mục CLAUDE.md:
1. Lệnh sửa chữa có 2 cột lỗi. Khai 1 cột "Thay bộ đèn" có ảnh tem nhãn, 1 cột "Chưa sửa được". Nộp khi online → `POST /evidence` (`kind=fixture_label`) 201 rồi `POST /complete` 200. `GET` chi tiết trả về `fixture_changes` đúng.
2. Cùng luồng nhưng nộp khi offline → "Đã lưu báo cáo". Bật mạng → các request đi đúng thứ tự.
3. Nhập trùng `lamp_code` của một bộ đèn khác trong xã → báo cáo bị lỗi, cột hiện "Mã đèn đã được dùng...", không có nút "Gửi lại". Mở lại, sửa mã, nộp lại → 200.
4. Quản lý trả về trên Web → mở lại lệnh, bản khai còn nguyên. Xoá app data rồi mở lại → bản khai được nạp từ server.
5. Quản lý duyệt → trên Web, cột có bộ đèn mới với đúng hãng, công suất và hạn bảo hành.
6. Chọn "Thay bộ đèn" cho cột có bộ cũ còn bảo hành → hiện lời nhắc mang bộ cũ về.

- [ ] **Step 4: Mở PR vào `dev`**

Tiêu đề: `feat(repair-fixture): declare fixture changes when completing a repair`. Thân PR liệt kê 8 task, kết quả test, và mục nào trong danh sách kiểm trên máy chưa làm. Không có dòng "Generated with Claude Code".

---

## Self-Review

- **Đủ nghiệp vụ:** 4 cách xử lý (Task 2, 6, 7); các field bóng và giới hạn của chúng (Task 2); "Không rõ" (Task 6); điền sẵn công suất và số bóng (Task 6, dữ liệu từ Task 1/3); bảo hành 0 hoặc để trống (Task 2, 6); ảnh tem nhãn hoặc lý do (Task 4, 6); lời nhắc bảo hành bộ cũ (Task 2, 6); chưa sửa được cần ghi chú (Task 2); nộp lại thay toàn bộ, giữ ngày thay (bảng nháp ở Task 3, nạp lại ở Task 7); `performed_at` (Task 4); lỗi theo cột (Task 5, 7); offline (Task 3 cache + Home prefetch, Task 4 sync queue).
- **Kiểu dữ liệu thống nhất:** dùng xuyên suốt `FixtureDeclaration`, `FixtureChangeAction.wireValue`, `FixtureChangeRequestDto`, `CompletionSyncPayload.fixtureChanges`, `RepairFixtureRepository.markServerErrors(workOrderId, code, poleIds)`, `EvidenceRequest(kind, poleId)`.
- **Ngoài phạm vi, cố ý:**
  - khai báo cho cột không có sự cố (BE cho phép, nghiệp vụ không yêu cầu);
  - kiểm ngày thay so với ngày lắp bộ cũ (mobile không có `install_date`; server trả 400 kèm `pole_ids` và Task 5 hiện lỗi đúng cột);
  - cờ đổi bảo hành trên Web (RFC-13).
