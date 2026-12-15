# Lịch làm việc thay tab "Hôm nay" — thiết kế

- Ngày: 2026-12-15 (bố cục đổi sang lịch tuần cùng ngày, theo mẫu "Weekly timetable" chủ dự án gửi)
- Trạng thái: chờ chủ dự án duyệt bản bố cục mới
- Liên quan: `2026-12-15-ui-polish-for-defense-design.md` (màn này thay phần Home ở Ngày 5 của spec đó)
- Mock đã duyệt: `.superpowers/brainstorm/1680-1797321273/content/schedule-mock-v2.html` (gitignored, mở trực tiếp bằng trình duyệt). Bản `schedule-mock.html` (dải tuần + danh sách một ngày) đã bị thay thế.

## 1. Bối cảnh

Tab "Hôm nay" hiện liệt kê mọi lệnh còn mở của kỹ sư, chia tab con theo loại lệnh, có 3 ô chỉ số ở hero. Kỹ sư không thấy được ngày nào phải làm việc gì. Chủ dự án muốn một màn kiểu thời khóa biểu tuần: vào là thấy lịch được phân cho mình theo từng ngày trong tuần.

Mỗi lệnh chỉ có `scheduled_date` (ngày làm) và `due_date` (hạn), không có giờ, nên lịch chia theo **ngày**, không có lưới khung giờ.

## 2. Quyết định đã chốt

| # | Quyết định |
|---|---|
| S1 | Dạng **lịch tuần**: khối lịch cố định ở trên (chip lọc, tiêu đề tuần, 7 ô ngày), bên dưới là **7 hàng ngày của cả tuần** cuộn được, mỗi hàng chứa các thẻ lệnh của ngày đó. Bấm ô ngày → cuộn tới hàng ngày đó. |
| S2 | **Thay nội dung tab Hôm nay**, tab đổi tên thành **"Lịch"** (icon lịch). `Routes.Home`, thứ tự 4 tab và đích sau đăng nhập giữ nguyên. |
| S3 | Lịch hiện **cả lệnh đã xong** (`done`/`verified`/`cancelled`), không chỉ lệnh còn mở. |
| S4 | Nguồn dữ liệu **hướng A**: ghép `HomeRepository` (lệnh còn mở) và `HistoryRepository` (lệnh đã đóng) đang có. Không đổi BE, không thêm bảng Room, không thêm endpoint. |
| S5 | **Bỏ nhóm "Chưa xếp lịch"**. Web luôn gửi `scheduled_date` khi tạo/giao lệnh (`WorkSchedulePage.tsx`, `MaintenanceCreateDialog.tsx`, `AutoDispatchModal`); lệnh còn mở mà `scheduled_date = null` chỉ có thể đến từ việc gọi API trực tiếp, coi là dữ liệu lỗi và không hiện trên lịch. |
| S6 | **Bỏ hero lớn, 3 ô chỉ số và dòng chào.** Thay bằng thanh tiêu đề navy gọn: "Lịch làm việc", nút chữ "Hôm nay", chuông thông báo. |
| S7 | Dải cảnh báo quá lịch chỉ báo lệnh quá lịch **ở các tuần trước**, và chỉ hiện khi đang xem **tuần hiện tại**. Lệnh quá lịch trong tuần đang xem đã thấy ngay trên lịch. |
| S8 | **Ngày không có lệnh để trống**, không ghi chữ (trình đọc màn hình vẫn đọc "Không có lệnh"). Tuần không có lệnh nào vẫn hiện đủ 7 hàng trống, không thay bằng khung thông báo. |
| S9 | Bấm thẻ lệnh → mở **F09** như hiện tại. Hộp thoại chi tiết trong mock chỉ để minh hoạ, không làm trong app. |

Hướng C (gọi `GET /work-orders?scheduled_from=&scheduled_to=` theo tuần — BE đã hỗ trợ, `WorkOrdersController.cs:42-43`) không chọn vì phải viết thêm cache offline theo tuần; để dành nếu sau này cần lịch đầy đủ cho tuần rất xa.

## 3. Dữ liệu

### 3.1 Nguồn

- Lệnh còn mở: `HomeRepository.observeHomeData()` — y nguyên như hiện tại (`wo_status` còn mở, bản lưu `local_offline_snapshot`, tải trước tài sản bảo dưỡng / cột lệnh sửa chữa).
- Lệnh đã đóng: `HistoryRepository.observeHistory()` — y nguyên (`done,verified,cancelled`, 200 lệnh mới nhất, cache `local_history_item`).
- Trạng thái nộp cục bộ: `WorkOrderCompletionRepository.observeCompletionSyncStates()` như Home đang dùng, để thẻ lệnh vẫn hiện "Đã nộp, chờ đồng bộ".

Hai nguồn không ngang nhau: lệnh còn mở là nguồn bắt buộc, lệnh đã đóng là phần bổ sung (xem 3.4).

### 3.2 Xếp lệnh vào ngày — hàm thuần `buildSchedule` (đã làm, commit 1)

```
buildSchedule(open: List<ScheduleItem>, closed: List<ScheduleItem>, today: LocalDate, zone: ZoneId): Schedule
```

- Lệnh còn mở → ngày = `scheduled_date`. Null hoặc sai định dạng → bỏ qua (S5).
- Lệnh đã đóng → ngày = `scheduled_date`; nếu null thì `closed_at`, rồi `completed_at` (đổi sang ngày theo múi giờ máy). Không có ngày nào → bỏ qua.
- Một `work_order_id` có ở cả hai nguồn (vừa nộp, cache chưa làm mới) → lấy bản của nguồn lệnh còn mở.
- **Quá lịch** = còn mở và `scheduled_date < today` — dùng lại `workOrderScheduleWindow(...).isPastSchedule` hiện có, không viết luật mới.
- Thứ tự trong ngày: quá lịch → đang thực hiện → chưa bắt đầu → đã nộp → đã nghiệm thu → đã hủy; cùng hạng thì giữ thứ tự nguồn.
- `Schedule` có sẵn: lệnh trong ngày, số lệnh, ngày có quá lịch, danh sách quá lịch, các loại lệnh có mặt, ngày gần nhất có lệnh — đều nhận bộ lọc loại.

`ScheduleItem`: `workOrderId, title, taskKind, woStatus, communeId, communeName, scheduledDate, dueDate, faultCount, completedAt, closedAt`. Lệnh từ Lịch sử không có `dueDate`/`faultCount` (API Lịch sử không mang) — thẻ của lệnh đã đóng không hiện số sự cố.

### 3.3 Lọc theo loại

Chip "Tất cả" + một chip cho mỗi `task_kind` **có ít nhất một lệnh** trong dữ liệu đã tải (cả mở lẫn đóng), theo thứ tự Sửa chữa · Kiểm tra · Khảo sát · Cập nhật GPS cột · Bảo dưỡng. Lọc áp dụng cho dấu trên ô ngày, dải quá lịch và các hàng ngày. Loại `UNKNOWN` không có chip riêng, chỉ hiện trong "Tất cả".

### 3.4 Trạng thái màn (đủ 4 nhánh)

| Trạng thái | Khi nào | Hiển thị |
|---|---|---|
| Đang tải | Chưa có kết quả từ nguồn lệnh còn mở | Khối lịch (ô ngày không có dấu) + 7 hàng khung xương |
| Có dữ liệu | Nguồn lệnh còn mở có dữ liệu (thật hoặc bản lưu) | Lịch. Nếu nguồn nào là bản lưu (`cachedAt`/`isStale`) → dải "Đang ngoại tuyến · Lịch lưu lúc HH:mm", lấy mốc **cũ hơn** của hai nguồn |
| Rỗng | Không có lệnh nào xếp được ngày (kể cả khi Lịch sử lỗi) | Khối lịch không có chip lọc + icon lịch, "Chưa có lệnh nào được giao", "Lệnh sẽ xuất hiện vào ngày làm việc khi được giao." |
| Lỗi | Nguồn lệnh còn mở lỗi và không có bản lưu (kể cả khi Lịch sử có dữ liệu) | Chỉ thanh tiêu đề + icon, "Không tải được lịch", "Kiểm tra kết nối rồi thử lại.", nút "Thử lại" |

Lịch sử lỗi (không có bản lưu) → vẫn "Có dữ liệu", chỉ thiếu lệnh đã đóng. Lệnh còn mở lỗi → "Lỗi": nếu chỉ hiện lệnh đã đóng, hàng hôm nay sẽ trống và kỹ sư tưởng mình không có việc. Không thêm trạng thái thứ 5.

## 4. Giao diện

Token vNext, `LuxTheme.brand`, không gradient. Chữ ≥ 14sp, vùng chạm ≥ 48dp, viền trang trí dùng `outlineVariant`.

### 4.1 Thanh tiêu đề (navy `brand.hero`, không có nút back)

- Trái: "Lịch làm việc".
- Phải: nút chữ "Hôm nay" (chọn hôm nay, đưa lịch về tuần hiện tại và cuộn tới hàng hôm nay; ẩn ở trạng thái Lỗi) + chuông thông báo với số chưa đọc như các tab gốc khác (polling F14 giữ nguyên).

### 4.2 Khối lịch (nền `surface`, cố định, không cuộn theo danh sách)

1. **Chip lọc** cuộn ngang, dạng viên thuốc cao 48dp; chip chọn nền `brand.lumen`, chữ `brand.onLumen`; chip thường viền `outline`.
2. **Tiêu đề tuần**: nút ‹ (Tuần trước) · khối giữa · nút › (Tuần sau), 48dp. Khối giữa 2 dòng: "Tuần này" (tuần hiện tại) hoặc "Tuần làm việc" (tuần khác), dòng dưới là khoảng ngày "14/12 – 20/12/2026" (khác năm thì "29/12/2026 – 04/01/2027"). Khối giữa đọc lại khi đổi tuần (`liveRegion = Polite`).
3. **7 ô ngày** T2…CN, tuần bắt đầu thứ Hai, mỗi ô ≥ 48dp:
   - Thứ (T2…CN), số ngày trong vòng tròn, dấu dưới cùng.
   - Ngày đang chọn: vòng tròn tô `colorScheme.primary`, chữ `onPrimary`. Hôm nay (khi không chọn): viền 2dp `primary`.
   - Dấu: **chấm tròn `primary`** = có lệnh; **hình thoi `dueOverdue`** = có lệnh quá lịch (khác nhau cả hình lẫn màu); không có lệnh thì không có dấu.
   - `Role.Tab` + `selected`; mô tả đọc: "Thứ Hai, 14/12/2026, 2 lệnh, có lệnh quá lịch" / "…, không có lệnh".
4. Vuốt ngang trên hàng ô ngày để đổi tuần (`HorizontalPager`). Đổi tuần (vuốt hoặc ‹ ›) → chọn hôm nay nếu nằm trong tuần, không thì thứ Hai; danh sách cuộn về đầu.

### 4.3 Vùng cuộn (nền `background`, kéo để làm mới)

1. **Dải ngoại tuyến** (khi có bản lưu): icon mất mạng + "Đang ngoại tuyến · Lịch lưu lúc HH:mm hôm nay".
2. **Dải quá lịch** (S7): nền/chữ cảnh báo của `LuxTheme.colors`, "N lệnh quá lịch từ các tuần trước" + "Sớm nhất dd/MM", mũi tên; bấm → nhảy tới tuần và hàng của lệnh sớm nhất.
3. **7 hàng ngày**, ngăn bằng đường kẻ `outlineVariant`, mỗi hàng cao tối thiểu 64dp:
   - Cột trái (~68dp): "14/12" đậm 18sp + thứ đầy đủ ("Thứ Hai") 14sp. Hôm nay: ngày màu `primary` + nhãn "Hôm nay" nền Lumen.
   - Cột phải: các thẻ lệnh xếp dọc theo thứ tự 3.2; ngày trống để trống (S8).
   - Mỗi hàng là một vùng có tiêu đề (heading) để trình đọc màn hình nhảy theo ngày.
4. **Thẻ lệnh** (nền `surface`, viền 1dp `outlineVariant`, **viền trái 3dp màu theo trạng thái**; quá lịch dùng `dueOverdue`), cả thẻ bấm được → F09:
   - Hàng trên: loại lệnh (chữ `primary`, đậm) bên trái; mốc ngày bên phải: "Hạn dd/MM" (còn mở có hạn), "Chưa có hạn", "Nộp dd/MM" (`done`, theo `completed_at`), "Nghiệm thu dd/MM" (`verified`, theo `closed_at`), "Hủy dd/MM" (`cancelled`, theo `closed_at`). Thiếu mốc thì bỏ phần ngày.
   - Tiêu đề lệnh: đậm 16sp, tối đa 2 dòng.
   - Địa bàn: icon ghim + tên xã (`communeName`, không có thì `communeId`).
   - Dòng phụ: "WO-0090 · 4 sự cố" (bỏ phần sự cố khi 0 hoặc không có).
   - Hàng badge: badge trạng thái (`WorkOrderStatus.label()` + màu `LuxTheme.status.workOrder`), thêm badge "Quá lịch" (icon cảnh báo) khi quá lịch, thêm badge đồng bộ completion cục bộ như thẻ Home hiện tại.

Chữ tuân luật xuống hàng của spec polish: badge/nhãn 1 dòng, tiêu đề thẻ tối đa 2 dòng, ngày ở cột trái 1 dòng.

**Bỏ khỏi màn:** `LuxTabHero` + dòng chào (`homeGreeting`), `HomeSummaryTiles` (3 `LuxStatTile`), tab con theo loại lệnh (`HomeTaskTab`, `TabEmptyState`).

## 5. Code

Đã làm trên nhánh `feat/home-schedule-calendar`:

- `6456d318` — `ScheduleBuilder.kt` (`ScheduleItem`, `Schedule`, `buildSchedule`) + `ScheduleBuilderTest`. Giữ nguyên.
- `dd7de469` — `HomeViewModel` ghép hai nguồn, `ScheduleSources.kt`, `HomeUiState.Success.schedule` (đang có mặc định tạm là lịch rỗng). Giữ nguyên.
- `82cc361e` — `WeekStrip.kt` theo bố cục cũ (thẻ tóm tắt, số đếm, ngày chọn màu Lumen). **Sửa lại** theo 4.2.

Còn làm:

- `WeekStrip.kt` → khối lịch 4.2: bỏ thẻ tóm tắt/bóng đổ và số đếm, thêm tiêu đề tuần 2 dòng, dấu chấm/hình thoi, ngày chọn tô `primary`; chip lọc đặt trong khối này. Giữ pager và logic đổi tuần.
- `ScheduleAgenda.kt` (mới): 7 hàng ngày, cuộn tới hàng được chọn (`LazyColumn` + `animateScrollToItem`), dải ngoại tuyến/quá lịch.
- `ScheduleOrderCard.kt` (mới): thẻ lệnh 4.3.4; dùng lại `badgeColors()`/`label()` và hiển thị badge đồng bộ như `HomeTaskCard`.
- `HomeScreen.kt`: dựng lại theo mục 4; state ngày đang chọn/tuần/chip để ở Composable (`rememberSaveable`). Bỏ mặc định tạm của `HomeUiState.Success.schedule`. Xoá `HomeTaskList.kt`, phần không còn dùng của `HomeTaskCard.kt`, `homeGreeting` nếu không còn nơi gọi.
- `NavGraph.kt:69`: nhãn "Lịch", icon `CalendarMonth`.
- Không đổi: `RealHomeRepository`, `RealHistoryRepository`, Room, DTO, route, tab Lịch sử, F09.

## 6. Kiểm thử

- Unit `ScheduleBuilderTest` (10 case, đã có) và `HomeViewModelTest` (22 case, đã có).
- Unit cho phần thuần mới: mốc ngày của thẻ (Hạn/Chưa có hạn/Nộp/Nghiệm thu/Hủy), khoảng ngày của tiêu đề tuần (cùng năm/khác năm), dải quá lịch chỉ lấy tuần trước.
- Xoá/viết lại test chỉ còn phục vụ màn cũ: `HomeTaskListTest`, `HomeGreetingTest` (nếu bỏ `homeGreeting`), phần tab/ô chỉ số trong `HomeScreenTest`, `HomeLargeFontTest`.
- Compose (`HomeScreenTest`, `HomeLargeFontTest`): bấm ô ngày cuộn tới đúng hàng; "Hôm nay" quay về tuần hiện tại; dải quá lịch nhảy đúng tuần/hàng; ngày trống không có chữ nhưng có mô tả; ô ngày và chip ≥ 48dp; fontScale 1.3/2.0 không vỡ khối lịch.
- `./gradlew ktlintCheck` mỗi commit. Hỏi trước khi chạy cả bộ test. Kiểm tay trên SM-A075F: Light/Night Field, offline, kéo làm mới, mở F09 từ thẻ.

## 7. Chia commit còn lại (≤ 400 dòng/commit)

4. Sửa `WeekStrip` thành khối lịch 4.2 (gồm chip lọc).
5. `ScheduleOrderCard` + hàm mốc ngày + test.
6. `ScheduleAgenda` (7 hàng, cuộn tới hàng, hai dải) + test phần thuần.
7. Dựng lại `HomeScreen`, bỏ mặc định tạm, xoá code/test màn cũ.
8. Đổi nhãn/icon tab + cập nhật Compose test.

Nhánh: `feat/home-schedule-calendar` từ `dev`, PR vào `dev`. Ước lượng còn khoảng 1,5 ngày; lấy vào ngày dự phòng của spec polish, bỏ nhóm C trước nếu thiếu thời gian.

## 8. Ngoài phạm vi

- Lưới theo giờ (BE không có giờ làm).
- Lịch tháng, chọn ngày bằng date picker.
- Gọi `scheduled_from/to` theo tuần (hướng C).
- Hộp thoại chi tiết lệnh ngay trên lịch (S9).
- Đổi tab Lịch sử, F09, bản đồ.
