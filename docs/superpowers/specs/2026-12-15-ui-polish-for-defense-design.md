# Làm đẹp giao diện trước buổi bảo vệ — mẫu bố cục chung + nâng cấp component

Ngày: 2026-12-15 · Trạng thái: **ĐÃ DUYỆT hướng và nội dung trong buổi brainstorm, chờ duyệt bản viết** · Phạm vi: các màn có trong kịch bản demo (gần như toàn app) · Khung thời gian: < 1 tuần

Mockup đã duyệt (local, không commit): `.superpowers/brainstorm/1680-1797321273/content/layout-grammar-v2.html` và `component-sheet.html`.

## 1. Bối cảnh

Đợt Brand Visual Refresh "Cột đèn" (2026-11-25, `2026-11-25-brand-visual-refresh-design.md`) đã thêm hero navy, Lumen và minh hoạ cột đèn. Chủ dự án vẫn thấy giao diện còn 3 điểm yếu trước buổi bảo vệ:

1. **Thiếu nhất quán giữa các màn:** mỗi màn tự xếp khối, tự đặt khoảng cách, tự dựng thẻ.
2. **Màn nghiệp vụ rối, dày chữ:** Chi tiết lệnh, khảo sát cột, đo GPS... nhiều khối và banner, khó thấy việc chính.
3. **Vẫn nhạt, chưa ấn tượng.**

Ngoài ra còn lỗi **xuống dòng lỡ cỡ** (chữ phụ rơi lẻ sau badge, nhãn ô số liệu bị bẻ đôi, tiêu đề dài 3–4 dòng).

Số liệu đo trên code (2026-12-15):
- Kỷ luật token đã tốt: 0 `fontSize` tự đặt, 2 chỗ padding hardcode, `Spacing.` dùng 424 lần. **Vấn đề nằm ở cấp bố cục.**
- 19 chỗ dùng `Card`/`Surface` trực tiếp cạnh 29 chỗ `LuxCard`, tập trung ở `survey/ui/polephoto/`.
- 32 hàm `private fun *Card/*Section/*Header/*Summary/*Hero` viết riêng trong từng màn.
- `RequirementList` có sẵn nhưng không màn nào dùng.
- `BottomActionBar` chỉ F09 dùng; danh sách cột và Kiểm tra trước khi gửi tự dựng `bottomBar`, một số màn khác đặt nút chính giữa nội dung.
- 3 kiểu badge tự chế: `HomeTaskBadgeView`, `StageChip`, `InfoChip`.
- Hằng số v2.1 còn sót trong `Dimens.kt`: `ScreenMargin = 20dp` (mâu thuẫn lề 16, không còn nơi dùng), `NavBarHeight`, `RecordButtonSize` (không nơi dùng), `Radius.*` (5 chỗ dùng).

## 2. Mục tiêu và tiêu chí thành công

**Mục tiêu:** mọi màn trong kịch bản demo dùng chung một ngữ pháp bố cục, mỗi màn nghiệp vụ nhìn là thấy việc chính và nút chính, tổng thể chỉn chu hơn khi trình chiếu.

**Thành công khi:**
- Mọi màn trong phạm vi thuộc đúng 1 trong 4 loại màn (mục 4) và dùng component chung, không còn `Card`/`Surface` tự dựng cho thẻ nội dung.
- Ảnh chụp trước/sau (máy SM-A075F, Light + Night Field) cho thấy khác biệt rõ.
- Không còn lỗi xuống dòng thuộc 3 dạng ở mục 4.4 trên các màn demo, ở cỡ chữ mặc định và 130%.
- Không hồi quy luồng demo; tương phản vẫn đạt WCAG AA (AAA cho nội dung chính và CTA).

## 3. Quyết định đã chốt (2026-12-15)

| # | Quyết định |
|---|---|
| D1 | Hướng **A: làm nền chung trước, rồi chăm chút màn demo** (không làm từng màn rời, không chỉ làm "mặt tiền") |
| D2 | Phạm vi: cả 4 nhóm luồng demo (Đăng nhập → Hôm nay; Khảo sát từng cột; Lệnh kiểm tra/sửa chữa; Bản đồ + màn phụ) |
| D3 | **Nới quy tắc vừa phải:** thêm bóng nhẹ cho thẻ tóm tắt, Lumen dùng nhiều hơn ở điểm nhấn, chuyển động nhỏ, chỉnh chrome/legend bản đồ. **Vẫn không gradient, không M3 Expressive, không dynamic color, vẫn WCAG AA** |
| D4 | Mẫu bố cục chung 4 loại màn (mục 4), có khối tóm tắt nổi đè mép navy làm "chữ ký" |
| D5 | Mục "Cần xong để nộp" chỉ liệt kê điều kiện app **đã kiểm thật** (không suy diễn trạng thái — đúng feedback "No inferred status UI") |
| D6 | Thanh đáy chuẩn: lý do khoá ở trên → 1 nút chính + tối đa 1 nút phụ. "Yêu cầu hủy" giữ là nút phụ cạnh "Bắt đầu" (F09 đã làm vậy, áp chuẩn này cho màn khác) |
| D7 | Thiếu thời gian thì **bỏ nhóm C (mục 5.3) trước**; nhóm A và B bắt buộc |
| D8 | Không đổi nghiệp vụ, navigation, DTO, endpoint, Room |

## 4. Mẫu bố cục chung

### 4.1 Bốn loại màn

| Loại | Khung | Áp dụng |
|---|---|---|
| ① **Tab gốc** | `LuxTabHero` (navy, cột đèn, chuông) → hàng `LuxStatTile` nổi đè mép hero → chip lọc → section + thẻ → bottom nav | Hôm nay, Lịch sử, Cá nhân |
| ② **Chi tiết** | `LuxChildTopBar` kéo dài → `LuxSummaryCard` nổi đè (overline loại·mã, tiêu đề, badge, lưới nhãn–giá trị) → "Cần xong để nộp" (nếu có) → các section → section thu gọn → `BottomActionBar` | Chi tiết lệnh (mọi `task_kind`), Chi tiết cột (bản đồ), Chi tiết tài sản bảo dưỡng, Kết quả AI ảnh cột |
| ③ **Danh sách thao tác** | `LuxChildTopBar` kéo dài → `LuxSummaryCard` tiến độ (số đã xong/tổng, thanh tiến độ navy, lưới 3 cột đếm) → segmented → `LuxRowGroup` → `BottomActionBar` | Danh sách cột khảo sát, Kiểm tra trước khi gửi, Đo GPS cột, Thông báo (không có thẻ tóm tắt) |
| ④ **Form** | `LuxChildTopBar` thường (✕ hoặc ←) → nhãn nhóm viết hoa → thẻ lựa chọn dạng radio → thẻ nhóm field → `BottomActionBar` | Khai báo bộ đèn, Yêu cầu hủy, phần nộp báo cáo kiểm tra/bảo dưỡng, Quên mật khẩu |

**Ngoài 4 loại (giữ cấu trúc, chỉ đổi component con):** Đăng nhập (`LuxHero` riêng, đã duyệt T-07), màn camera chụp/quay (Night Field tối giản, chỉ chuẩn hoá thanh đáy xem lại), Bản đồ (chỉ chrome: thanh tìm, chip lọc, nút lớp, legend, quick view sheet — **marker giữ nguyên**), xem PDF.

### 4.2 Quy tắc khung
- Lề màn 16 · giữa các section 24 · giữa các thẻ 12 · padding trong thẻ 16 (12 cho thẻ dày).
- Header navy luôn trên cùng; khối tóm tắt nổi đè mép navy khoảng 28dp.
- Tối đa **1 nút chính** mỗi màn, luôn ở thanh đáy cố định; lý do khoá đặt ngay trên nút và được đọc trước nút (TalkBack).
- Thông tin phụ dùng lưới nhãn–giá trị, không dùng câu dài nối bằng "·".
- Ghi chú & lịch sử, tệp đính kèm: thu gọn mặc định, có dòng tóm tắt.
- Banner (`LuxBanner`) chỉ cho tình huống ngoại lệ (offline, lỗi, bị trả về, chờ duyệt hủy). Điều kiện còn thiếu để nộp đưa vào "Cần xong để nộp".

### 4.3 Ba cấp thẻ
| Cấp | Hình thức | Số lượng |
|---|---|---|
| 1 – Tóm tắt | Light: không viền, bóng nhẹ. Night Field: `surfaceContainerHigh` + viền `outlineVariant`, không bóng | 1 cái mỗi màn (hoặc hàng ô số liệu ở tab gốc) |
| 2 – Nội dung | Viền `outlineVariant` 1dp, phẳng | Tuỳ |
| 3 – Dòng | Nằm trong thẻ cấp 2, ngăn bằng divider, không tự là thẻ | Tuỳ |

### 4.4 Quy tắc xuống dòng
- Badge, chip, mã (`LB-003`, `WO-0012`), nhãn ô số liệu, overline: **luôn 1 dòng** (`maxLines = 1`, `softWrap = false` hoặc ellipsis).
- Tiêu đề thẻ: tối đa 2 dòng, ellipsis; chia dòng cân đối (`LineBreak.Heading`). Tiêu đề thanh trên: 1 dòng + ellipsis (hiện `LuxTopBars.kt` cho 2 dòng). Tên đầy đủ luôn có ở thẻ tóm tắt.
- Hàng badge và chữ phụ tách riêng: badge một hàng, thông tin phụ xuống dòng riêng.
- Nhãn ngắn khi chật: "Tổng việc / Quá lịch / Chưa làm".
- Cỡ chữ ≥ 130%: hàng ô số liệu tự chuyển 2 hàng thay vì bóp chữ.

### 4.5 Lumen
Được dùng: cột đèn trên hero, chip lọc đang chọn, nền tab đang chọn (đã có), chấm số trên chuông. **Không** làm chữ/icon trên nền sáng, **không** làm thanh tiến độ hay màu trạng thái (giữ D4 của spec 2026-11-25).

## 5. Nâng cấp component dùng chung (`core/ui/components/`, `core/theme/`)

### 5.1 Nhóm A — Khung (bắt buộc)

| # | Component | Loại | Nội dung |
|---|---|---|---|
| A1 | `LuxSpacing`, `LuxElevation` (`core/theme/`) | Mới | `LuxSpacing.screen = 16`, `sectionGap = 24`, `cardGap = 12`, `cardPadding = 16` (alias trên `Spacing`, không đổi giá trị cũ). `LuxElevation.summary` theo theme (bóng Light / nền + viền Night). Xoá `ScreenMargin`, `NavBarHeight`, `RecordButtonSize` (không nơi dùng). `Radius.*` đổi sang `MaterialTheme.shapes` ở 5 chỗ đang dùng |
| A2 | `LuxCard(tier = Summary \| Content)` | Nâng cấp | Mặc định `Content` (giữ hành vi hiện tại). `Summary` theo mục 4.3 |
| A3 | `LuxSummaryCard` | Mới | Slot: overline, tiêu đề (2 dòng), hàng badge, nội dung dưới (lưới nhãn–giá trị hoặc tiến độ). Dùng `LuxCard(tier = Summary)`; đặt với offset âm dưới top bar kéo dài |
| A4 | `LuxChildTopBar(extended = true)` | Nâng cấp | Thêm khoảng navy phía dưới để thẻ tóm tắt đè lên; tiêu đề 1 dòng |
| A5 | `BottomActionBar` | Gộp | Giữ API hiện có (hint, nút phụ, `progressSegments`). Chuyển 2 `bottomBar` tự dựng (`PoleListScreen.kt:209`, `PoleSurveySummaryScreen.kt:159`) sang dùng nó. Màn có nút chính nằm giữa nội dung (Kết quả AI dùng `LuxActionPair`, Đo GPS cột, Chi tiết tài sản bảo dưỡng) chuyển nút chính xuống `BottomActionBar` khi áp loại màn ở mục 6 |
| A6 | `LuxStatTile` | Nâng cấp | Lên cấp Summary, nhãn 1 dòng, tham số icon cho ô cảnh báo, hàng ô tự xuống 2 hàng khi `fontScale ≥ 1.3` |

### 5.2 Nhóm B — Nội dung (bắt buộc)

| # | Component | Loại | Nội dung |
|---|---|---|---|
| B1 | `LuxKeyValueGrid` | Mới | 2 hoặc 3 cột; nhãn `bodySmall`/`onSurfaceVariant`, giá trị `labelLarge` 1 dòng ellipsis; `mergeDescendants` theo từng cặp để TalkBack đọc "Lịch, 15/12/2026" |
| B2 | `LuxSectionHeader(count = ...)` | Nâng cấp | Số đếm dạng pill nhỏ cạnh tiêu đề; khoảng cách chuẩn trên 24 / dưới 8 |
| B3 | `LuxRowGroup` + `LuxListItem` | Nâng cấp | Nhóm dòng trong 1 thẻ cấp 2 với divider; `LuxListItem` thêm slot ảnh thu nhỏ trái, badge phải; tên/mã 1 dòng |
| B4 | `LuxCollapsibleSection` | Mới | Đóng mặc định, dòng tóm tắt, `role = Button` + `stateDescription` "Đã thu gọn/Đã mở rộng" |
| B5 | `RequirementList` → "Cần xong để nộp" | Nâng cấp | Tiêu đề + đếm x/y, dòng đã xong gạch mờ với dấu ✓ màu `success`. Nguồn dữ liệu là các điều kiện CTA đang dùng (vd. `fixtureDeclarationsReady()`, ảnh bắt buộc, ghi chú) — không thêm điều kiện mới |
| B6 | `StatusBadge` | Gộp | Gộp `HomeTaskBadgeView`, `StageChip`, `InfoChip`: icon + nhãn, 1 dòng, `shapes.extraSmall`, `labelMedium`. Màu giữ theo từng miền `LuxTheme.status.*` |

### 5.3 Nhóm C — Cảm giác (bỏ trước nếu thiếu thời gian)

| # | Nội dung |
|---|---|
| C1 | `Modifier.luxPressable()`: thẻ bấm được thu nhỏ 2% khi nhấn |
| C2 | Nội dung hiện dần 150ms sau khi hết loading |
| C3 | `LuxEmptyState`/`LuxErrorState`: minh hoạ cột đèn lớn hơn, luôn có 1 nút hành động |
| C4 | Skeleton có ánh sáng chạy nhẹ |

C1, C2, C4 tự tắt khi `Settings.Global.ANIMATOR_DURATION_SCALE == 0` (mục 9 `ACCESSIBILITY.md`).

## 6. Áp dụng vào màn (thứ tự ưu tiên)

1. **Chi tiết lệnh F09** (mọi `task_kind`): loại ②. Thẻ tóm tắt + lưới nhãn–giá trị thay khối thông tin hiện tại; gom điều kiện nộp vào "Cần xong để nộp"; "Ghi chú & lịch sử", "Tệp đính kèm" thu gọn; sự cố dùng `LuxRowGroup`.
2. **Khảo sát cột:** danh sách cột (③), Kết quả AI (②), Kiểm tra trước khi gửi (③), thanh đáy màn xem lại sau chụp.
3. **Đăng nhập, Hôm nay, Lịch sử, Cá nhân, Thông báo:** ① / ③; thẻ việc theo quy tắc 4.4.
4. **Bản đồ** (chrome + legend + quick view sheet), **Chi tiết cột**, **Chi tiết tài sản bảo dưỡng**, **Đo GPS cột**, **Khai báo bộ đèn**, **Yêu cầu hủy**, **Quên mật khẩu**.

## 7. Lịch làm (mỗi bước dừng chờ duyệt, mỗi commit ≤ 400 dòng)

| Ngày | Việc |
|---|---|
| 1 | Chụp ảnh hiện trạng mọi màn demo (Light + Night). A1–A4 |
| 2 | A5–A6, B1–B6. Preview Light/Night cho mọi component mới |
| 3 | F09 |
| 4 | Khảo sát cột |
| 5 | Tab gốc + Thông báo; Bản đồ chrome; các màn còn lại ở mục 6.4 |
| 6 | Nhóm C (nếu kịp); kiểm tra trên máy thật Light/Night, cỡ chữ 100% và 130%; ảnh trước/sau |
| 7 | Dự phòng, sửa lỗi |

Nhánh: mỗi phần một nhánh từ `dev` (`style/ui-polish-*`), PR vào `dev`.

## 8. Ngoài phạm vi
- Không đổi nghiệp vụ, navigation, DTO, endpoint, Room, nội dung thông báo của server.
- Không đổi marker/lớp bản đồ (T-09/T-10 đã đảo lại).
- Không đổi luồng camera chụp/quay ngoài thanh đáy màn xem lại.
- Không thêm thư viện mới (chuyển động dùng `animate*AsState`/`AnimatedVisibility` sẵn có).
- Không hiển thị dữ liệu app chưa có (khoảng cách km, tiến độ suy đoán).
- Không làm mới chữ thông báo lỗi (chỉ đổi cách trình bày).

## 9. Rủi ro

| Rủi ro | Kiểm soát |
|---|---|
| Test UI hiện có tìm theo chữ/cấu trúc bị vỡ (vd. `WorkOrderDetailScreenTest`) | Sửa test cùng commit với màn; chạy đúng test của màn đó trên máy thật, hỏi trước khi chạy toàn bộ suite |
| Thẻ tóm tắt + top bar kéo dài ăn chiều cao trên SM-A075F | Đo trên máy: F09 phải thấy được đầu section đầu tiên không cần cuộn |
| Bóng không thấy ở Night Field | Đã chốt cấp Summary Night = nền bậc cao + viền |
| Không đủ 1 tuần | Bỏ nhóm C trước (D7); màn ở mục 6.4 chỉ áp component, không chỉnh riêng |
| Gộp badge làm đổi màu ngữ nghĩa | Giữ đúng bộ màu từng miền `LuxTheme.status.*`, chỉ đổi hình thức |

## 10. Kiểm thử
- Mỗi commit: `./gradlew ktlintCheck`.
- Unit: test cho `LuxSpacing`/`LuxElevation` không cần; nếu thêm cặp màu mới (nền Summary Night + viền) thì khoá tương phản trong `ExtendedColorsTest`.
- Compose UI test cho component mới có trạng thái: `LuxCollapsibleSection` (mở/đóng, `stateDescription`), `RequirementList` (đếm x/y), `LuxStatTile` (xuống 2 hàng khi `fontScale` 1.3), vùng chạm ≥ 48dp.
- Thủ công trên máy thật: mỗi màn demo ở Light/Night, cỡ chữ 100%/130%, TalkBack trên F09 (hint đọc trước nút).

## 11. Tài liệu cần cập nhật khi làm
- `docs/design-system/vNext/SPACING_LAYOUT.md`: 4 loại màn, quy tắc khung, quy tắc xuống dòng.
- `docs/design-system/vNext/SHAPE_SURFACE.md`: 3 cấp thẻ, `LuxElevation.summary`.
- `docs/design-system/vNext/COMPONENT_SPECIFICATIONS.md`: A3, A4, B1, B4, B5 và các thay đổi A2, A6, B2, B3, B6.
- `docs/design-system/vNext/README.md`: mục duyệt bổ sung 2026-12-15 (D3 nới vừa phải).
- `CLAUDE.md` mục Design tokens: 1 đoạn ngắn trỏ tới spec này.
