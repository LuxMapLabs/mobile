# Làm đẹp giao diện trước buổi bảo vệ — mẫu bố cục chung + nâng cấp component

- Ngày: 2026-12-15, **viết lại 2026-12-16** sau khi tab Hôm nay đổi thành Lịch (#297) và chốt ngày bảo vệ
- Trạng thái: chờ chủ dự án duyệt bản viết lại
- **Bảo vệ: Thứ Tư 23/12/2026.** Còn 6 ngày làm (16–21/12), 22/12 tổng duyệt demo
- Phạm vi: các màn trong kịch bản demo
- Mockup đã duyệt (local, không commit): `.superpowers/brainstorm/1680-1797321273/content/layout-grammar-v2.html`, `component-sheet.html`, `schedule-mock-v2.html`. **Phần tab gốc trong `layout-grammar-v2.html` (hero "Hôm nay" + 3 ô chỉ số) chỉ còn là tham chiếu cũ**; chuẩn đầu màn của Lịch, Lịch sử, Cá nhân là D9 (thanh navy gọn như `schedule-mock-v2.html`)

## 1. Bối cảnh

Đợt Brand Visual Refresh "Cột đèn" (2026-11-25) đã thêm hero navy, Lumen và minh hoạ cột đèn. Chủ dự án vẫn thấy 3 điểm yếu trước buổi bảo vệ:

1. **Thiếu nhất quán giữa các màn:** mỗi màn tự xếp khối, tự đặt khoảng cách, tự dựng thẻ.
2. **Màn nghiệp vụ rối, dày chữ:** Chi tiết lệnh, khảo sát cột, đo GPS… nhiều khối và banner, khó thấy việc chính.
3. **Vẫn nhạt, chưa ấn tượng.**

Ngoài ra còn lỗi **xuống dòng lỡ cỡ** (chữ phụ rơi lẻ sau badge, nhãn bị bẻ đôi, tiêu đề dài 3–4 dòng).

**Đã thay đổi từ bản 2026-12-15:**
- Tab "Hôm nay" đã thành **"Lịch"** — lịch tuần với thanh navy gọn, khối lịch cố định, 7 hàng ngày (`2026-12-15-schedule-calendar-design.md`, #297 đã merge). Phần Home trong kế hoạch cũ coi như xong; màn này chỉ kiểm tra lại, không làm thêm.
- Việc làm màn Lịch đã dùng hết ngày dự phòng của kế hoạch cũ.

Số liệu đo trên `dev` (2026-12-16, sau #297):
- Kỷ luật token vẫn tốt; **vấn đề nằm ở cấp bố cục.**
- 20 chỗ dựng `Card`/`Surface` trực tiếp trong `feature/`, tập trung ở `survey/ui/polephoto/` (10).
- 26 hàm `private fun *Card/*Section/*Header/*Summary/*Hero` viết riêng trong từng màn.
- `RequirementList` có sẵn nhưng không màn nào dùng. `BottomActionBar` chỉ F09 dùng.
- 2 kiểu chip tự chế còn lại: `StageChip` (`CaptureReviewScaffold.kt`), `InfoChip` (`MapKpiChipRow.kt`).
- `LuxStatTile` không còn màn nào dùng (Home cũ đã xoá).
- 2 kiểu đầu màn ở tab gốc: Lịch dùng thanh navy gọn; Lịch sử và Cá nhân dùng `LuxTabHero` lớn.
- Hằng số v2.1 còn sót trong `Dimens.kt`: `ScreenMargin`, `NavBarHeight`, `RecordButtonSize` (không nơi dùng), `Radius.*` (6 chỗ dùng ở `CancelRequestSheet`, `EvidencePicker`, `WorkOrderDetailScreen`).

## 2. Mục tiêu và tiêu chí thành công

**Mục tiêu:** mọi màn trong kịch bản demo dùng chung một ngữ pháp bố cục, mỗi màn nghiệp vụ nhìn là thấy việc chính và nút chính, tổng thể chỉn chu khi trình chiếu.

**Thành công khi** (theo phạm vi ở mục 6.0):
- Màn **bắt buộc chuyển đổi** thuộc đúng 1 trong 4 loại màn (mục 4), dùng component chung, không còn `Card`/`Surface` tự dựng cho thẻ nội dung.
- Màn **chuyển nếu kịp** đã chuyển như trên, hoặc nếu bị cắt thì vẫn qua kiểm hồi quy.
- Màn **chỉ kiểm hồi quy** chạy đúng luồng demo, không lỗi xuống dòng mới, không vỡ ở 200%.
- Ảnh trước/sau (SM-A075F, Light + Night Field) cho thấy khác biệt rõ ở màn bắt buộc chuyển đổi.
- Không còn lỗi xuống dòng thuộc các dạng ở mục 4.4 trên màn demo ở 100% và 130%; ở **200% không mất nội dung** (mục 4.5).
- Không hồi quy luồng demo; tương phản vẫn đạt WCAG AA (AAA cho nội dung chính và CTA).
- **APK demo được chốt theo mục 7.1** và đã chạy qua đủ luồng demo bắt buộc.

## 3. Quyết định

| # | Quyết định |
|---|---|
| D1 | Hướng **A: làm nền chung trước, rồi áp lên màn demo** |
| D2 | Phạm vi theo kịch bản demo: Đăng nhập → Lịch; Khảo sát từng cột; Lệnh kiểm tra/sửa chữa/bảo dưỡng; Bản đồ + màn phụ |
| D3 | **Nới quy tắc vừa phải:** bóng nhẹ cho thẻ tóm tắt, Lumen ở điểm nhấn. **Vẫn không gradient, không M3 Expressive, không dynamic color, vẫn WCAG AA** |
| D4 | Mẫu bố cục chung 4 loại màn (mục 4); màn chi tiết và danh sách thao tác có thẻ tóm tắt nổi đè mép navy làm "chữ ký" |
| D5 | "Cần xong để nộp" chỉ liệt kê điều kiện app **đã kiểm thật** (không suy diễn trạng thái) |
| D6 | Thanh đáy chuẩn: lý do khoá ở trên → 1 nút chính + tối đa 1 nút phụ. "Yêu cầu hủy" giữ là nút phụ cạnh "Bắt đầu" |
| D7 | **Nhóm C (cảm giác) mặc định không làm**; chỉ làm C3 nếu ngày 6 còn thời gian. Nhóm A và B bắt buộc |
| D8 | Không đổi nghiệp vụ, navigation, DTO, endpoint, Room |
| D9 | **Mới:** tab gốc theo kiểu màn **Lịch** — thanh navy gọn (tiêu đề + hành động + chuông). Lịch sử và Cá nhân bỏ `LuxTabHero` lớn để 3 tab gốc giống nhau. Phần đăng nhập vẫn dùng `LuxHero` riêng |
| D10 | **Mới:** bỏ nâng cấp A6 (`LuxStatTile`) vì không còn nơi dùng; xoá component nếu sau mục 6 vẫn không dùng |
| D11 | **Mới:** mỗi phần một PR, chủ dự án duyệt và **merge vào `dev` trong ngày** để `dev` luôn chạy demo được. **Đóng băng code tối 21/12**; APK demo chỉ build từ `dev` đã chạy qua luồng demo bắt buộc (mục 7.1), không bao giờ từ nhánh polish chưa merge; 22/12 chỉ sửa lỗi chặn demo |

## 4. Mẫu bố cục chung

### 4.1 Bốn loại màn

| Loại | Khung | Áp dụng |
|---|---|---|
| ① **Tab gốc** | Thanh navy gọn (tiêu đề `titleLarge` 1 dòng, hành động chữ, chuông) → khối cố định nếu có (chip lọc, lịch tuần) → nội dung cuộn → bottom nav | Lịch (đã làm), Lịch sử, Cá nhân |
| ② **Chi tiết** | `LuxChildTopBar` kéo dài → `LuxSummaryCard` nổi đè (overline loại·mã, tiêu đề, badge, lưới nhãn–giá trị) → "Cần xong để nộp" (nếu có) → các section → section thu gọn → `BottomActionBar` | Chi tiết lệnh (mọi `task_kind`), Chi tiết cột (bản đồ), Chi tiết tài sản bảo dưỡng, Kết quả AI ảnh cột |
| ③ **Danh sách thao tác** | `LuxChildTopBar` kéo dài → `LuxSummaryCard` tiến độ (đã xong/tổng, thanh tiến độ navy, lưới 3 cột đếm) → segmented → `LuxRowGroup` → `BottomActionBar` | Danh sách cột khảo sát, Kiểm tra trước khi gửi, Đo GPS cột, Thông báo (không có thẻ tóm tắt) |
| ④ **Form** | `LuxChildTopBar` thường (✕ hoặc ←) → nhãn nhóm → thẻ lựa chọn dạng radio → thẻ nhóm field → `BottomActionBar` | Khai báo bộ đèn, Yêu cầu hủy, phần nộp báo cáo kiểm tra/bảo dưỡng, Quên mật khẩu |

**Ngoài 4 loại (giữ cấu trúc, chỉ đổi component con):** Đăng nhập (`LuxHero` riêng), màn camera chụp/quay (chỉ chuẩn hoá thanh đáy xem lại), Bản đồ (chỉ chrome — **marker giữ nguyên**, làm nếu còn thời gian), xem PDF.

### 4.2 Quy tắc khung
- Lề màn 16 · giữa các section 24 · giữa các thẻ 12 · padding trong thẻ 16 (12 cho thẻ dày).
- Màn loại ② ③: khối tóm tắt nổi đè mép navy khoảng 28dp.
- Tối đa **1 nút chính** mỗi màn, luôn ở thanh đáy cố định; lý do khoá đặt ngay trên nút và được đọc trước nút (TalkBack).
- Thông tin phụ dùng lưới nhãn–giá trị, không dùng câu dài nối bằng "·".
- Ghi chú & lịch sử, tệp đính kèm: thu gọn mặc định, có dòng tóm tắt.
- Banner (`LuxBanner`) chỉ cho tình huống ngoại lệ (offline, lỗi, bị trả về, chờ duyệt hủy). Điều kiện còn thiếu để nộp đưa vào "Cần xong để nộp".

### 4.3 Ba cấp thẻ
| Cấp | Hình thức | Số lượng |
|---|---|---|
| 1 – Tóm tắt | Light: không viền, bóng nhẹ. Night Field: `surfaceContainerHigh` + viền `outlineVariant`, không bóng | 1 cái mỗi màn ② ③ |
| 2 – Nội dung | Viền `outlineVariant` 1dp, phẳng | Tuỳ |
| 3 – Dòng | Nằm trong thẻ cấp 2, ngăn bằng divider, không tự là thẻ | Tuỳ |

### 4.4 Quy tắc xuống dòng
- Badge, chip, mã (`LB-003`, `WO-0012`), overline: **luôn 1 dòng**.
- Tiêu đề thẻ nội dung/dòng: tối đa 2 dòng, ellipsis, chia dòng cân đối. Tiêu đề thanh trên: 1 dòng + ellipsis.
- **Ngoại lệ:** tiêu đề trong `LuxSummaryCard` **không giới hạn số dòng** — đây là nơi luôn thấy tên đầy đủ, nên thanh trên và thẻ con được phép cắt.
- Hàng badge và chữ phụ tách riêng.

### 4.5 Cỡ chữ lớn (tới 200%, `ACCESSIBILITY.md` mục 8 và 15)
- `LuxKeyValueGrid`: 3 cột ở mặc định → 2 cột khi `fontScale ≥ 1.3` → **1 cột khi `fontScale ≥ 1.8`** hoặc khi một ô không đủ 96dp. Giá trị trong lưới 1 dòng ellipsis ở 2–3 cột, **xuống dòng tự do khi 1 cột** để không mất nội dung.
- Badge/chip được xuống hàng (FlowRow), không cắt chữ.
- Màn có `BottomActionBar` + ô nhập: nội dung cuộn được tới hết, thanh đáy đi theo bàn phím (`imePadding`) và không che ô đang nhập.
- Kiểm tay ở 200%: F09 (mọi `task_kind`), Khai báo bộ đèn, Yêu cầu hủy, Quên mật khẩu, phần nộp báo cáo kiểm tra/bảo dưỡng — **có bàn phím mở**.

### 4.6 Lumen
Được dùng: cột đèn trên hero đăng nhập, chip lọc đang chọn, nền tab đang chọn, chấm số trên chuông, ngày/nhãn "Hôm nay" ở Lịch. **Không** làm chữ/icon trên nền sáng, **không** làm thanh tiến độ hay màu trạng thái.

## 5. Nâng cấp component dùng chung (`core/ui/components/`, `core/theme/`)

### 5.1 Nhóm A — Khung (bắt buộc)

| # | Component | Loại | Nội dung |
|---|---|---|---|
| A1 | `LuxSpacing`, `LuxElevation` (`core/theme/`) | Mới | `screen = 16`, `sectionGap = 24`, `cardGap = 12`, `cardPadding = 16` (alias trên `Spacing`). `LuxElevation.summary` theo theme. Xoá `ScreenMargin`, `NavBarHeight`, `RecordButtonSize`. `Radius.*` đổi sang `MaterialTheme.shapes` ở 6 chỗ đang dùng |
| A2 | `LuxCard(tier = Summary \| Content)` | Nâng cấp | Mặc định `Content` (giữ hành vi hiện tại). `Summary` theo mục 4.3 |
| A3 | `LuxSummaryCard` | Mới | Slot: overline, tiêu đề (**không giới hạn dòng**, mục 4.4), hàng badge (FlowRow, mục 4.5), nội dung dưới (lưới nhãn–giá trị hoặc tiến độ). Dùng `LuxCard(tier = Summary)`, đặt với offset âm dưới top bar kéo dài |
| A4 | `LuxChildTopBar(extended = true)` + `LuxRootTopBar` | Nâng cấp / Mới | `extended`: thêm khoảng navy phía dưới để thẻ tóm tắt đè lên; tiêu đề 1 dòng. `LuxRootTopBar`: tách thanh navy gọn của màn Lịch (`ScheduleTopBar`) thành component chung cho 3 tab gốc (D9) |
| A5 | `BottomActionBar` | Gộp | Giữ API hiện có. Các màn tự dựng `bottomBar` (`PoleListScreen`, `PoleSurveySummaryScreen`) và màn đặt nút chính giữa nội dung (Kết quả AI, Đo GPS cột, Chi tiết tài sản bảo dưỡng) chuyển sang khi áp ở mục 6 |

### 5.2 Nhóm B — Nội dung (bắt buộc)

| # | Component | Loại | Nội dung |
|---|---|---|---|
| B1 | `LuxKeyValueGrid` | Mới | Số cột và cách xuống dòng theo mục 4.5 (3 → 2 → 1 cột; 1 dòng ellipsis khi 2–3 cột, xuống dòng tự do khi 1 cột); nhãn `bodySmall`/`onSurfaceVariant`, giá trị `labelLarge`; `mergeDescendants` theo từng cặp |
| B2 | `LuxSectionHeader(count = ...)` | Nâng cấp | Số đếm dạng pill nhỏ cạnh tiêu đề; khoảng cách trên 24 / dưới 8 |
| B3 | `LuxRowGroup` + `LuxListItem` | Nâng cấp | Nhóm dòng trong 1 thẻ cấp 2 với divider; `LuxListItem` thêm slot ảnh thu nhỏ trái, badge phải |
| B4 | `LuxCollapsibleSection` | Mới | Đóng mặc định, dòng tóm tắt, `role = Button` + `stateDescription` "Đã thu gọn/Đã mở rộng" |
| B5 | `RequirementList` → "Cần xong để nộp" | Nâng cấp | Tiêu đề + đếm x/y, dòng đã xong có ✓ màu `success`. Quy tắc nguồn ở mục 5.3 |
| B6 | `StatusBadge` | Gộp | **Bắt buộc:** gộp `StageChip` (thanh đáy xem lại, mục 6.2). **Hoãn cùng 6.5:** `InfoChip` (bản đồ). Hình thức: icon + nhãn, 1 dòng, `shapes.extraSmall`, `labelMedium`; màu giữ theo từng miền `LuxTheme.status.*` |

### 5.3 Điều kiện của "Cần xong để nộp"

`WorkOrderCta.kt` hiện chỉ trả về **điều kiện thiếu đầu tiên** qua một chuỗi `when`, lẫn 3 loại khác nhau. Tách chúng như sau:

| Loại | Ví dụ (code hiện tại) | Ở đâu |
|---|---|---|
| **Điều kiện hồ sơ** (chặn nộp) | thiếu ảnh cột, chưa xác minh ảnh, chưa đo cột nào, ghi chú < 10 ký tự, sự cố chưa có kết quả, cột chưa khai bộ đèn, ảnh chưa gắn tài sản | Là các dòng của "Cần xong để nộp"; **chỉ loại này vào mẫu số y** |
| **Khoá theo ngày** (`submitLock`, "Nộp được từ …") | lệnh chưa tới `scheduled_date` | Chỉ ở hint thanh đáy, **không** vào danh sách |
| **Cảnh báo vẫn cho nộp** | "N cột chưa đo, vẫn nộp được", nhắc trễ lịch | Dòng ghi chú dưới danh sách (không ✓, không đếm) hoặc hint thanh đáy khi hồ sơ đã đủ |

- Tách các điều kiện hồ sơ thành **một hàm thuần dùng chung** (ví dụ `submissionRequirements(state): List<Requirement>`, mỗi phần tử có nhãn + đã xong/chưa) cho từng `task_kind`. Hàm này **chỉ trả lời "hồ sơ đã đủ chưa"**, không biết gì về ngày, `allowedActions` hay trạng thái đang gửi. Không thêm hay bớt điều kiện so với `canSubmit()` hiện tại.
- `canSubmit()` (`WorkOrderDetailUiState.kt`) đổi thành "mọi dòng của `submissionRequirements()` đã xong". **Giữ nhánh `task_kind` không hỗ trợ trả `false` trước khi gọi `all`** — `all` trên danh sách rỗng trả `true`, sẽ mở nút nộp cho loại lệnh lạ (`UNKNOWN`). Thêm 1 unit test cho ca này. Danh sách "Cần xong để nộp", CTA và `ViewModel.submit()` (đang gọi `canSubmit()`) cùng dùng kết quả này, nên nút và thao tác nộp thật luôn khớp với danh sách.
- CTA **giữ nguyên các khoá hiện hành** và chỉ thay phần kiểm tra hồ sơ: nhánh `when` vẫn chọn theo `"complete" in allowedActions` + `task_kind`; `enabled = canSubmit() && !isSubmitting && submitLock == null` như hiện tại.
- Thứ tự hint ở thanh đáy: **khoá theo ngày (`submitLock`) trước**, rồi dòng hồ sơ chưa xong đầu tiên, rồi cảnh báo vẫn cho nộp / nhắc trễ lịch.
- Ca nghiệm thu bắt buộc (unit test):
  1. Hồ sơ đủ nhưng chưa tới ngày nộp → danh sách y/y, nút khoá với hint "Nộp được từ …".
  2. Lệnh GPS còn cột chưa đo nhưng đã đo ít nhất 1 cột, đủ ảnh và ghi chú → danh sách y/y, nút bật, có cảnh báo "N cột chưa đo, vẫn nộp được".
  3. Thiếu 1 điều kiện hồ sơ → (y−1)/y, hint thanh đáy đúng dòng đó.

### 5.4 Nhóm C — Cảm giác (mặc định không làm, D7)

| # | Nội dung |
|---|---|
| C3 | `LuxEmptyState`/`LuxErrorState`: minh hoạ cột đèn lớn hơn, luôn có 1 nút hành động — **chỉ làm nếu ngày 6 còn thời gian** |
| C1, C2, C4 | Thu nhỏ khi nhấn, hiện dần, skeleton lấp lánh — **không làm** trước buổi bảo vệ |

## 6. Áp dụng vào màn (theo thứ tự ưu tiên)

### 6.0 Phạm vi nghiệm thu

| Mức | Màn |
|---|---|
| **Bắt buộc chuyển đổi** | F09 mọi `task_kind` (6.1); Danh sách cột, Kết quả AI, Kiểm tra trước khi gửi, thanh đáy màn xem lại (6.2); Lịch sử, Cá nhân, Lịch dùng `LuxRootTopBar` (6.3) |
| **Chuyển nếu kịp** — bị cắt thì chỉ kiểm hồi quy | Thông báo (6.3); Chi tiết cột, Chi tiết tài sản bảo dưỡng, Đo GPS cột, Khai báo bộ đèn, Yêu cầu hủy, Quên mật khẩu (6.4); Bản đồ chrome + `InfoChip` (6.5) |
| **Chỉ kiểm hồi quy** (không chuyển đổi) | Đăng nhập, màn camera chụp/quay, Bản đồ (nếu 6.5 bị cắt), xem PDF, nội dung màn Lịch |

Thay đổi **được hoãn** khi cắt: B6 phần `InfoChip`; C3; `LuxStatTile` xoá ở ngày 6 nếu vẫn không dùng.

1. **Chi tiết lệnh F09** (mọi `task_kind`, loại ②): thẻ tóm tắt + lưới nhãn–giá trị thay khối thông tin hiện tại; tách điều kiện nộp theo mục 5.3 và hiện "Cần xong để nộp"; "Ghi chú & lịch sử", "Tệp đính kèm" thu gọn; sự cố dùng `LuxRowGroup`; `Radius.*` đổi sang shapes.
2. **Khảo sát từng cột:** danh sách cột (③), Kết quả AI (②), Kiểm tra trước khi gửi (③), thanh đáy màn xem lại sau chụp (gộp `StageChip`).
3. **Tab gốc + màn phụ:** Lịch sử và Cá nhân sang `LuxRootTopBar` (D9); Lịch chuyển sang dùng `LuxRootTopBar` chung; Thông báo (③); Đăng nhập chỉ kiểm tra xuống dòng.
4. **Màn chi tiết khác:** Chi tiết cột, Chi tiết tài sản bảo dưỡng, Đo GPS cột, Khai báo bộ đèn, Yêu cầu hủy, Quên mật khẩu — **chỉ áp component, không chỉnh riêng**.
5. **Nếu còn thời gian:** Bản đồ chrome (thanh tìm, chip lọc `InfoChip`, legend, quick view sheet).

## 7. Lịch làm

Mỗi bước dừng chờ duyệt; mỗi commit ≤ 400 dòng; mỗi phần một nhánh `style/ui-polish-*` từ `dev`, PR vào `dev`, merge trong ngày (D11).

| Ngày | Việc | PR |
|---|---|---|
| 1 · T4 16/12 | Chụp ảnh hiện trạng các màn ở mục 6 (Light + Night). A1–A4 | `style/ui-polish-foundation` (mở) |
| 2 · T5 17/12 | A5, B1–B6; preview Light/Night cho component mới | `style/ui-polish-foundation` (merge) |
| 3 · T6 18/12 | F09 (mục 6.1) | `style/ui-polish-workorder-detail` |
| 4 · T7 19/12 | Khảo sát từng cột (mục 6.2) | `style/ui-polish-survey` |
| 5 · CN 20/12 | Tab gốc + Thông báo + Đăng nhập (6.3); màn ở 6.4 | `style/ui-polish-screens` |
| 6 · T2 21/12 | Kiểm tra trên máy Light/Night, cỡ chữ 100%/130%/200% (mục 4.5), TalkBack F09; sửa lỗi; ảnh trước/sau; cập nhật tài liệu (mục 11); C3 / 6.5 nếu còn thời gian. **Tối: đóng băng code, chốt APK demo theo 7.1** | `style/ui-polish-fixes` |
| T3 22/12 | Tổng duyệt demo bằng APK đã chốt. Chỉ sửa lỗi chặn demo (7.1) | — |
| T4 23/12 | Bảo vệ bằng APK đã chốt | — |

**Nếu trễ:** cắt theo thứ tự 6.5 → C3 → 6.4 (giữ component cũ) → phần Thông báo của 6.3. Không cắt 6.1 và 6.2. Phần đã cắt không vào `dev`; APK demo không chờ phần đó.

### 7.1 Chốt APK demo

- **Nguồn duy nhất:** một commit trên `dev` (sau khi mọi PR định đưa vào đã merge). Không build demo từ nhánh polish chưa merge.
- **Luồng demo bắt buộc**, chạy trên SM-A075F với đúng APK sẽ dùng:
  1. Đăng nhập → Lịch → mở 1 lệnh.
  2. Khảo sát từng cột: chụp → kết quả AI → Kiểm tra trước khi gửi → gửi.
  3. Lệnh kiểm tra: Bắt đầu → chọn kết quả sự cố → ảnh → nộp.
  4. Lệnh sửa chữa: khai báo bộ đèn → ảnh sau → nộp.
  5. Lệnh bảo dưỡng: danh sách tài sản → hoàn thành.
  6. Bản đồ → chi tiết cột.
  7. Thông báo → mở lệnh.
  8. Lịch sử.
- **Ghi lại vào cuối spec này (mục 12):** commit SHA, build variant (`local`/`server`, debug/release theo môi trường BE dùng khi bảo vệ), tên file APK, ngày giờ, máy đã chạy, kết quả từng luồng.
- **Sửa lỗi ngày 22/12:** chỉ lỗi chặn một luồng ở trên. Sửa → merge vào `dev` → build lại → **chạy lại luồng bị ảnh hưởng và luồng 1** → chỉ khi đạt mới thay APK đã chốt và cập nhật mục 12. Không đạt thì giữ APK cũ.

## 8. Ngoài phạm vi
- Không đổi nghiệp vụ, navigation, DTO, endpoint, Room, nội dung thông báo của server.
- Không đổi marker/lớp bản đồ.
- Không đổi luồng camera chụp/quay ngoài thanh đáy màn xem lại.
- Không thêm thư viện mới.
- Không hiển thị dữ liệu app chưa có (khoảng cách km, tiến độ suy đoán).
- Không làm lại màn Lịch ngoài việc dùng `LuxRootTopBar` chung.

## 9. Rủi ro

| Rủi ro | Kiểm soát |
|---|---|
| Test UI hiện có tìm theo chữ/cấu trúc bị vỡ (vd. `WorkOrderDetailScreenTest`) | Sửa test cùng commit với màn; chạy đúng test của màn đó trên máy thật, hỏi trước khi chạy toàn bộ suite |
| Thẻ tóm tắt + top bar kéo dài ăn chiều cao trên SM-A075F | Đo trên máy: F09 phải thấy đầu section đầu tiên không cần cuộn |
| Bóng không thấy ở Night Field | Cấp Summary Night = nền bậc cao + viền |
| Trễ lịch | Cắt theo thứ tự ở mục 7; đóng băng code tối 21/12 không đổi |
| PR chờ duyệt lâu làm `dev` không có bản demo | Merge trong ngày (D11); PR chưa merge trước tối 21/12 coi như bị cắt, APK chốt từ `dev` hiện có (7.1) |
| Gộp badge làm đổi màu ngữ nghĩa | Giữ đúng bộ màu từng miền `LuxTheme.status.*`, chỉ đổi hình thức |

## 10. Kiểm thử
- Mỗi commit: `./gradlew ktlintCheck`.
- Nếu thêm cặp màu mới (nền Summary Night + viền) thì khoá tương phản trong `ExtendedColorsTest`.
- Unit: hàm điều kiện nộp dùng chung (mục 5.3) với 3 ca nghiệm thu, cho từng `task_kind` có nút nộp.
- Compose UI test cho component mới có trạng thái: `LuxCollapsibleSection` (mở/đóng, `stateDescription`), `RequirementList` (đếm x/y), `LuxKeyValueGrid` (2 cột ở 1.3, 1 cột ở 2.0), `LuxSummaryCard` (tiêu đề dài hiện đủ), vùng chạm ≥ 48dp.
- Chạy lại test màn đã sửa trên máy thật (F09, danh sách cột, Kiểm tra trước khi gửi, Lịch sử, Cá nhân, Lịch).
- Thủ công trên máy thật: mỗi màn demo ở Light/Night, cỡ chữ 100%/130%; các màn ở mục 4.5 ở 200% có bàn phím mở; TalkBack trên F09.

## 11. Tài liệu cần cập nhật (ngày 6)
- `docs/design-system/vNext/SPACING_LAYOUT.md`: 4 loại màn, quy tắc khung, quy tắc xuống dòng.
- `docs/design-system/vNext/SHAPE_SURFACE.md`: 3 cấp thẻ, `LuxElevation.summary`.
- `docs/design-system/vNext/COMPONENT_SPECIFICATIONS.md`: A3, A4, B1, B4, B5 và các thay đổi A2, B2, B3, B6.
- `docs/design-system/vNext/README.md`: mục duyệt bổ sung (D3, D9).
- `CLAUDE.md` mục Design tokens: 1 đoạn ngắn trỏ tới spec này.

## 12. APK demo đã chốt

Điền ở ngày 6 (21/12) và cập nhật nếu thay ở ngày 22/12 (mục 7.1).

| Trường | Giá trị |
|---|---|
| Commit SHA trên `dev` | _(chưa chốt)_ |
| Build variant | _(chưa chốt)_ |
| File APK | _(chưa chốt)_ |
| Thời điểm build | _(chưa chốt)_ |
| Máy đã chạy | _(chưa chốt)_ |

| # | Luồng demo (mục 7.1) | Kết quả | Ghi chú |
|---|---|---|---|
| 1 | Đăng nhập → Lịch → mở 1 lệnh | | |
| 2 | Khảo sát từng cột: chụp → kết quả AI → Kiểm tra trước khi gửi → gửi | | |
| 3 | Lệnh kiểm tra: Bắt đầu → kết quả sự cố → ảnh → nộp | | |
| 4 | Lệnh sửa chữa: khai báo bộ đèn → ảnh sau → nộp | | |
| 5 | Lệnh bảo dưỡng: danh sách tài sản → hoàn thành | | |
| 6 | Bản đồ → chi tiết cột | | |
| 7 | Thông báo → mở lệnh | | |
| 8 | Lịch sử | | |
