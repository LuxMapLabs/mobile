# Lịch làm việc thay tab "Hôm nay" — thiết kế

- Ngày: 2026-12-15
- Trạng thái: chờ chủ dự án duyệt
- Liên quan: `2026-12-15-ui-polish-for-defense-design.md` (màn này thay phần Home ở Ngày 5 của spec đó)
- Mock: `.superpowers/brainstorm/1680-1797321273/content/schedule-mock.html` (gitignored, mở trực tiếp bằng trình duyệt)

## 1. Bối cảnh

Tab "Hôm nay" hiện liệt kê mọi lệnh còn mở của kỹ sư, chia tab con theo loại lệnh, có 3 ô chỉ số ở hero. Kỹ sư không thấy được ngày nào phải làm việc gì. Chủ dự án muốn một màn kiểu thời khóa biểu: vào là thấy lịch được phân cho mình theo ngày.

Mỗi lệnh chỉ có `scheduled_date` (ngày làm) và `due_date` (hạn), không có giờ, nên lịch chia theo **ngày**, không có lưới khung giờ.

## 2. Quyết định đã chốt

| # | Quyết định |
|---|---|
| S1 | Dạng **dải tuần + việc trong ngày**: thẻ tuần 7 ngày ở trên, danh sách lệnh của ngày đang chọn ở dưới. |
| S2 | **Thay nội dung tab Hôm nay**, tab đổi tên thành **"Lịch"** (icon lịch). `Routes.Home`, thứ tự 4 tab và đích sau đăng nhập giữ nguyên. |
| S3 | Lịch hiện **cả lệnh đã xong** (`done`/`verified`/`cancelled`), không chỉ lệnh còn mở. |
| S4 | Nguồn dữ liệu **hướng A**: ghép `HomeRepository` (lệnh còn mở) và `HistoryRepository` (lệnh đã đóng) đang có. Không đổi BE, không thêm bảng Room, không thêm endpoint. |
| S5 | **Bỏ nhóm "Chưa xếp lịch"**. Web luôn gửi `scheduled_date` khi tạo/giao lệnh (`WorkSchedulePage.tsx`, `MaintenanceCreateDialog.tsx`, `AutoDispatchModal`); lệnh còn mở mà `scheduled_date = null` chỉ có thể đến từ việc gọi API trực tiếp, coi là dữ liệu lỗi và không hiện trên lịch. |
| S6 | **Bỏ 3 ô chỉ số** ở hero; thẻ tuần là thẻ tóm tắt. Không thêm dòng "Tuần dd/MM – dd/MM" vào hero (trùng với thẻ tuần); dòng chào hiện có giữ nguyên. |
| S7 | Dải cảnh báo quá lịch **chỉ hiện khi đang chọn hôm nay**. |

Hướng C (gọi `GET /work-orders?scheduled_from=&scheduled_to=` theo tuần — BE đã hỗ trợ, `WorkOrdersController.cs:42-43`) không chọn vì phải viết thêm cache offline theo tuần; để dành nếu sau này cần lịch đầy đủ cho tuần rất xa.

## 3. Dữ liệu

### 3.1 Nguồn

- Lệnh còn mở: `HomeRepository.observeHomeData()` — y nguyên như hiện tại (`wo_status` còn mở, bản lưu `local_offline_snapshot`, tải trước tài sản bảo dưỡng / cột lệnh sửa chữa).
- Lệnh đã đóng: `HistoryRepository.observeHistory()` — y nguyên (`done,verified,cancelled`, 200 lệnh mới nhất, cache `local_history_item`).
- Trạng thái nộp cục bộ: `WorkOrderCompletionRepository.observeCompletionSyncStates()` như Home đang dùng, để thẻ lệnh vẫn hiện "Đã nộp, chờ đồng bộ".

Hai nguồn không ngang nhau: lệnh còn mở là nguồn bắt buộc, lệnh đã đóng là phần bổ sung (xem 3.4).

### 3.2 Xếp lệnh vào ngày — hàm thuần `buildSchedule`

Một hàm thuần, không Android, test được bằng JUnit:

```
buildSchedule(open: List<ScheduleItem>, closed: List<ScheduleItem>, today: LocalDate): Schedule
```

- Lệnh còn mở → ngày = `scheduled_date`. Null hoặc sai định dạng → bỏ qua (S5).
- Lệnh đã đóng → ngày = `scheduled_date`; nếu null thì `closed_at`, rồi `completed_at` (đổi sang ngày theo múi giờ máy). Không có ngày nào → bỏ qua.
- Một `work_order_id` có ở cả hai nguồn (vừa nộp, cache chưa làm mới) → lấy bản của nguồn lệnh còn mở.
- **Quá lịch** = còn mở và `scheduled_date < today` — dùng lại `workOrderScheduleWindow(...).isPastSchedule` hiện có, không viết luật mới.
- Thứ tự trong ngày: quá lịch → đang làm → đã giao/khác còn mở → đã nộp → đã duyệt → đã hủy; cùng hạng thì giữ thứ tự nguồn.
- Kết quả: `Map<LocalDate, List<ScheduleItem>>` + danh sách lệnh quá lịch (sắp theo ngày tăng dần).

`ScheduleItem` gộp các field cần cho thẻ: `workOrderId, title, taskKind, woStatus, communeName/communeId, scheduledDate, dueDate, faultCount, closedAt, completedAt`.

### 3.3 Lọc theo loại

Chip "Tất cả" + một chip cho mỗi `task_kind` **có ít nhất một lệnh** trong dữ liệu đã tải (cả mở lẫn đóng). Lọc áp dụng cho cả số đếm trên dải tuần lẫn danh sách ngày. Loại `UNKNOWN` không có chip riêng, chỉ hiện trong "Tất cả".

### 3.4 Trạng thái màn (đủ 4 nhánh)

| Trạng thái | Khi nào | Hiển thị |
|---|---|---|
| Đang tải | Chưa có kết quả nào từ hai nguồn | Khung xương: thẻ tuần + 3 thẻ lệnh |
| Có dữ liệu | Nguồn lệnh còn mở có dữ liệu (thật hoặc bản lưu) | Lịch. Nếu nguồn nào là bản lưu (`cachedAt`/`isStale`) → dải "Đang offline · lịch tải lúc HH:mm", lấy mốc **cũ hơn** của hai nguồn |
| Rỗng | Cả hai nguồn thành công và không có lệnh nào xếp được ngày | Minh hoạ cột đèn + "Chưa có lệnh nào được giao" + gợi ý kéo xuống để làm mới |
| Lỗi | Nguồn lệnh còn mở lỗi và không có bản lưu (kể cả khi Lịch sử có dữ liệu) | Minh hoạ + "Không tải được lịch" + nút "Thử lại" |

Lịch sử lỗi (không có bản lưu) → vẫn "Có dữ liệu", chỉ thiếu lệnh đã đóng. Lệnh còn mở lỗi → "Lỗi": nếu chỉ hiện lệnh đã đóng, ô hôm nay sẽ trống và kỹ sư tưởng mình không có việc. Không thêm trạng thái thứ 5.

## 4. Giao diện

Theo layout grammar ① Tab gốc của spec polish (token vNext, `LuxTheme.brand`, không gradient).

1. **Hero navy** (`LuxTabHero`): overline "LUXMAP VẬN HÀNH", tiêu đề "Lịch làm việc", dòng chào `homeGreeting(...)` giữ như hiện tại, chuông thông báo + badge như hiện tại. Không có ô chỉ số, không thêm dòng "Tuần dd/MM – dd/MM".
2. **Thẻ tuần** (tier Summary, đè lên hero ~28dp):
   - Hàng đầu: "Tháng M, YYYY" (tháng của thứ Năm trong tuần), nút chữ "Hôm nay" (chỉ hiện khi ngày đang chọn ≠ hôm nay), nút ‹ › 48dp.
   - 7 cột T2…CN, tuần bắt đầu thứ Hai. Mỗi cột: thứ, số ngày trong vòng tròn, số lệnh (chữ số; "–" khi 0). Ngày có lệnh quá lịch thêm icon cảnh báo nhỏ cạnh số.
   - Ngày đang chọn: nền `brand.lumen`, chữ `brand.onLumen`. Hôm nay (khi không chọn): viền 2dp `colorScheme.primary`.
   - Vuốt ngang trên thẻ để đổi tuần (`HorizontalPager`, trang giữa = tuần hiện tại). Đổi tuần → chọn hôm nay nếu nằm trong tuần, không thì thứ Hai.
   - Mỗi ô ngày là vùng chạm ≥ 48dp, `contentDescription` dạng "Thứ Hai 14/12, 2 lệnh, có lệnh quá lịch", `selected` state.
3. **Chip lọc** cuộn ngang (chip chọn: nền Lumen, theo spec polish).
4. **Dải quá lịch** (chỉ khi chọn hôm nay và có lệnh quá lịch): nền/chữ cảnh báo của `LuxTheme.colors`, "N lệnh quá lịch chưa xong · Sớm nhất T2 14/12", bấm → nhảy tới ngày đó.
5. **Tiêu đề ngày**: "Thứ Ba, 15/12" + nhãn "Hôm nay" khi là hôm nay; bên phải "N lệnh".
6. **Thẻ lệnh** (tier Content): ô icon loại lệnh 40dp; tiêu đề tối đa 2 dòng; hàng badge riêng (badge loại lệnh trung tính + badge trạng thái, hoặc "Quá lịch dd/MM"); dòng phụ 1 dòng: xã · số sự cố · "Hạn dd/MM" (chỉ lệnh còn mở). Lệnh đã đóng vẫn giữ nguyên độ tương phản (không làm mờ), xếp sau dòng ngăn "Đã xong". Badge "Đã nộp, chờ đồng bộ" của completion cục bộ giữ như thẻ Home hiện tại. Bấm thẻ → F09 như hiện tại.
7. **Ngày trống**: minh hoạ cột đèn nhỏ + "Không có lệnh ngày dd/MM" + nút viền "Xem ngày có lệnh · T6 18/12" (ngày gần nhất phía sau có lệnh, không có thì phía trước; không có ngày nào thì ẩn nút).
8. **Kéo để làm mới** (`PullToRefreshBox`): làm mới cả hai nguồn + `syncNow()` như Home hiện tại.

Chữ tuân luật xuống hàng của spec polish: badge/nhãn 1 dòng, tiêu đề thẻ tối đa 2 dòng, tiêu đề ngày 1 dòng. Ở `fontScale ≥ 1.3` thẻ tuần giữ 7 cột, chữ số đếm có thể ẩn icon cảnh báo nhưng `contentDescription` vẫn đủ.

**Bỏ khỏi màn:** tab con theo loại lệnh (`HomeTaskTab`, `TabEmptyState`), `HomeSummaryTiles` (3 `LuxStatTile`).

## 5. Code dự kiến đụng tới

- `feature/home/ui/schedule/` (mới): `ScheduleBuilder.kt` (`ScheduleItem`, `buildSchedule`), `WeekStrip.kt`, `ScheduleDayList.kt`, `ScheduleCard.kt` (tách từ phần dùng lại được của `HomeTaskCard`).
- `HomeViewModel.kt`: thêm `HistoryRepository`, combine hai nguồn + completion states, giữ `retry`/`onPullRefresh`/`onResume`. State ngày đang chọn/tuần/chip để ở Composable (`rememberSaveable`), vì là state hiển thị.
- `HomeUiState.kt`: `Success` mang `Schedule` thay `HomeData.clusters`; giữ `isStale`/`lastSyncedAt`/`completionSyncStates`.
- `HomeScreen.kt`: dựng lại theo mục 4. `HomeTaskList.kt` / phần tab của `HomeTaskCard.kt` không còn dùng thì xoá.
- `NavGraph.kt:69`: nhãn "Lịch", icon `CalendarMonth`.
- Không đổi: `RealHomeRepository`, `RealHistoryRepository`, Room, DTO, route, tab Lịch sử.

## 6. Kiểm thử

- Unit `ScheduleBuilderTest`: xếp ngày mở/đóng, fallback `closed_at`/`completed_at`, bỏ lệnh mở không có ngày, trùng id giữa hai nguồn, quá lịch, thứ tự trong ngày, lọc theo loại, tìm ngày gần nhất có lệnh.
- `HomeViewModelTest`: cập nhật cho hai nguồn — một nguồn lỗi vẫn ra `Success`, cả hai lỗi ra `Error`, cả hai rỗng ra `Empty`, mốc offline lấy mốc cũ hơn.
- Xoá/viết lại các test chỉ còn phục vụ tab con cũ (`HomeTaskListTest`, phần tab trong `HomeScreenTest`).
- Compose (`HomeScreenTest`, `HomeLargeFontTest`): chọn ngày đổi danh sách; dải quá lịch nhảy đúng ngày; ô ngày ≥ 48dp; fontScale 1.3 không vỡ thẻ tuần.
- `./gradlew ktlintCheck` mỗi commit. Hỏi trước khi chạy cả bộ test. Kiểm tay trên SM-A075F: Light/Night Field, offline, kéo làm mới.

## 7. Chia commit (≤ 400 dòng/commit)

1. `buildSchedule` + `ScheduleBuilderTest`.
2. `HomeViewModel`/`HomeUiState` ghép hai nguồn + test VM.
3. `WeekStrip` (thẻ tuần + pager).
4. `ScheduleDayList`/`ScheduleCard` + dựng lại `HomeScreen`, xoá tab con/ô chỉ số.
5. Đổi nhãn tab + cập nhật Compose test.

Nhánh: `feat/home-schedule-calendar` từ `dev`, PR vào `dev`. Ước lượng 1,5–2 ngày; lấy vào ngày dự phòng của spec polish, bỏ nhóm C trước nếu thiếu thời gian.

## 8. Ngoài phạm vi

- Lưới theo giờ (BE không có giờ làm).
- Lịch tháng, chọn ngày bằng date picker.
- Gọi `scheduled_from/to` theo tuần (hướng C).
- Đổi tab Lịch sử, F09, bản đồ.
