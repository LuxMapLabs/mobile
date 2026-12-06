# Kế hoạch sửa lệnh lấy và cập nhật GPS cột đèn

> **Cho người triển khai:** Dùng `superpowers:executing-plans` hoặc `superpowers:subagent-driven-development` để thực hiện theo từng nhiệm vụ. Các ô đánh dấu theo dõi việc triển khai và kiểm thử.

**Mục tiêu.** Ảnh và tọa độ thuộc cùng lần đo. Kỹ sư có thể giữ kết quả hợp lệ khi nộp lại và biết cách xử lý mất tín hiệu, thiếu ảnh hoặc xung đột.

**Phạm vi.** Repo Android `mobile`, loại lệnh `pole_gps_update`, từ chi tiết lệnh đến lúc báo cáo được nhận. Dùng các API chi tiết, danh sách ảnh, tải ảnh và hoàn tất lệnh hiện có. Quản lý duyệt và công bố GPS qua luồng hiện hành.

**Kiến trúc.** Chốt mẫu GPS cùng ảnh trước khi mở màn xem lại. Tái sử dụng cache bằng chứng theo tài khoản và lệnh để kiểm tra ảnh cũ theo mã cột. Khôi phục xung đột dựa trên nội dung thực tế của bản nộp và trạng thái máy chủ, rồi dùng chung dữ liệu đó để hiển thị tiến độ.

**Công nghệ.** Kotlin, Compose, Room, WorkManager, Fused Location Provider và Retrofit.

**Đặc tả tham chiếu.** [Nghiệp vụ GPS](../specs/2026-11-22-pole-gps-update-business-flow.md), [kiểm tra mẫu GPS](../specs/2026-11-18-pole-gps-hardening-design.md) và [hợp đồng ảnh theo cột](../../contract-drift.md).

## Quy tắc xuyên suốt

- Giữ các ngưỡng mobile đang dùng. Mẫu GPS camera có cửa sổ 10 giây, sai số trên 20 m cần xác nhận và cách tuyến trên 25 m cần cảnh báo. Khoảng dời so với vị trí cũ chỉ để tham khảo.
- Báo cáo được nộp một phần. Mỗi cột có tọa độ trong báo cáo phải có ảnh `observation` gắn đúng `pole_id`. Tọa độ và ảnh hợp lệ từ lần báo trước được dùng lại khi nộp lại.
- Lưu tại máy trước, tải ảnh mới trước khi hoàn tất lệnh. Nộp khi mất mạng dựa trên những gì thiết bị đã lưu. Trạng thái chưa kiểm tra được ảnh cũ phải được hiển thị riêng với thiếu ảnh đã xác nhận.
- Dùng token giao diện hiện có, kiểm tra cỡ chữ 1,3 và màn hình thấp hơn. Khi triển khai, các PR nhắm vào `dev`.
- Giữ lựa chọn thư viện hiện tại trong bản sửa. Dùng giờ và tọa độ EXIF gốc. Đề xuất cảnh báo khi ảnh cũ theo ngưỡng đang dùng ở luồng khảo sát và để kỹ sư chọn lại hoặc xác nhận. Việc áp giới hạn tuổi ảnh cứng hoặc chỉ cho chụp tại chỗ cần nhóm nghiệp vụ chốt riêng.

## Thứ tự triển khai

| Bước | Công việc | Điều kiện nghiệm thu |
|---|---|---|
| 1 | Cố định mẫu GPS của ảnh camera | Xem lại ảnh ở vị trí B vẫn lưu tọa độ chốt cho ảnh ở A |
| 2 | Giữ ảnh và tọa độ cũ khi nộp lại | Đổi thiết bị rồi chỉ đo lại cột cần sửa vẫn nộp đủ dữ liệu |
| 3 | Mở lại an toàn khi đồng bộ xung đột | App phân biệt đã được nhận, được mở lại và đang bị khóa |
| 4 | Khôi phục ảnh thư viện và kiểm tra dữ liệu trước lưu | Xoay màn hoặc tạo lại tiến trình vẫn xác nhận được ảnh hợp lệ |
| 5 | Thống nhất tiến độ và cảnh báo trước nộp | Chi tiết lệnh và màn xác nhận cùng đếm, tìm được cột ngoài hành lang |

## Các tình huống cần review kỹ

- Mẫu ở A đã hết cửa sổ khi camera trả ảnh, sau đó xuất hiện mẫu B. Ảnh A phải yêu cầu đo lại (bước 1).
- Ảnh cũ nằm ngoài trang đầu, hoặc thiết bị mất mạng giữa hai trang. Chỉ dùng danh sách cache đã tải đủ và nói rõ khi chưa kiểm tra được (bước 2).
- Hai bản nộp có cùng ghi chú và tọa độ khác nhau. App chỉ đánh dấu đã nhận khi đối chiếu đúng bản ghi GPS (bước 3).
- Tiến trình bị tạo lại khi sao chép ảnh thư viện, hoặc ảnh ở màn xem lại đã mất. Hiển thị hành động chọn/chụp lại, tránh nút lưu không phản hồi (bước 4).
- Lệnh có cột đo lần này, cột giữ từ lần trước và cột ngoài hành lang. Màn nộp đếm đúng và dẫn về đúng mã cột (bước 5).

## 1. Cố định mẫu GPS cho ảnh camera

**Mã chính:** `PoleGpsMeasureScreen.kt`, `PoleGpsMeasureViewModel.kt`, `PoleGpsMeasureUiState.kt` trong `feature/workorder/polegps/ui/measure/`, cùng `GpsClock.kt` và `GpsFixQuality.kt` trong `polegps/data/`.

- [x] Thêm ca vào `PoleGpsMeasureViewModelTest`: camera trả ảnh khi còn mẫu ở A, sau đó phát mẫu ở B trước khi bấm **Dùng ảnh này**. Kiểm tra EXIF và tọa độ lưu đều dùng A. Thêm ca thiếu mẫu hợp lệ, mẫu đã quá cửa sổ và đổi ảnh khi đang có hộp thoại cảnh báo.
- [x] Tách lúc camera trả ảnh khỏi lúc xác nhận. Khi camera trả kết quả thành công, lấy mốc thời gian đơn điệu trước khi xử lý tệp và chốt mẫu hợp lệ cho đúng đường dẫn của ảnh. Camera hệ thống dùng mốc trả kết quả vì app không nhận sự kiện bấm nút chụp. Trạng thái xem lại, cảnh báo sai số và kiểm tra hành lang đọc cùng mẫu đã chốt.
- [x] Nếu lúc đó chưa có mẫu hợp lệ, cho kỹ sư lấy được GPS rồi chụp lại ở cột. Dùng tuổi mẫu tại mốc chốt để kiểm tra độ mới. Xác nhận muộn sau khi đọc cảnh báo vẫn lưu đúng mẫu đã chốt.
- [x] Chạy `PoleGpsMeasureViewModelTest`, `GpsFixQualityTest` và các ca Compose về chất lượng GPS.

## 2. Giữ kết quả và ảnh cũ khi nộp lại

**Mã chính:** `WorkOrderCompletionDto.kt` có `EvidenceItemDto`, `RealWorkOrderEvidenceRepository.kt`, `PoleGpsRepository.kt`, `PoleGpsDetailSync.kt`, `WorkOrderDetailViewModel.kt` và `WorkOrderDetailUiState.kt`.

- [x] Thêm ca dữ liệu vào `RealWorkOrderEvidenceRepositoryTest`, `PoleGpsRepositoryTest` và `PoleGpsSubmissionTest`: server trả ảnh gắn cột ở trang hai, Room không có ảnh cũ, kỹ sư đo lại một cột rồi nộp báo cáo gồm cả cột giữ lại. Thêm ca ảnh sai `pole_id`, ảnh sai loại, cache thiếu trang và đổi tài khoản trong lúc tải.
- [x] Đọc `pole_id` nullable từ `EvidenceItemDto`. Tái sử dụng `GET /work-orders/{id}/evidence` và cache đã có theo tài khoản và mã lệnh. Tải khi mở lệnh và làm mới. Chỉ nhận ảnh `observation` của đúng cột. Dùng cache hoàn chỉnh khi offline, giữ trạng thái chưa xác minh nếu chưa có dữ liệu.
- [x] Cho cả kiểm tra nút nộp và lúc tạo bản nộp dùng cùng điều kiện. Cột giữ lại chấp nhận bằng chứng hợp lệ đã có trên server hoặc bằng chứng đã gửi được xác nhận tại máy. Cột vừa đo cần ảnh của lần đo mới, đưa vào hàng đợi tải trước `complete`. Với `POLE_EVIDENCE_REQUIRED`, làm mới cache và đánh dấu đúng cột cần xử lý.
- [x] Chạy test cache, repository và nộp GPS. Kiểm tra lệnh bị trả trên thiết bị khác, lần lượt ở trạng thái online và offline với cache hợp lệ.

## 3. Khôi phục báo cáo GPS khi xung đột

**Mã chính:** `CompletionRecovery.kt`, `WorkOrderDetailViewModel.kt`, `RealWorkOrderCompletionRepository.kt`, `WorkOrderCompletionDao.kt`, `CompleteWorkOrderSyncHandler.kt`.

- [x] Thêm ca vào `CompletionRecoveryActionsTest`, `WorkOrderDetailViewModelTest` và `GpsCompletionSnapshotTest` cho bản nộp đã được nhận, bản nộp khác có cùng ghi chú, lệnh còn được nộp, ảnh tải bị xung đột, lệnh bị khóa và mất mạng lúc đối chiếu.
- [x] Đường xử lý GPS gọi API chi tiết khi kỹ sư bấm đối chiếu. Nếu GPS trên server khớp bản nộp, đánh dấu đã đồng bộ. Tái sử dụng phép so khớp ảnh chụp dữ liệu GPS hiện có, gồm tọa độ, sai số, giờ UTC đến microsecond và nhãn đèn. Nếu còn quyền nộp, mở lại bản nháp bằng giao dịch có kiểm tra đúng mã thao tác và tài khoản. Đưa kỹ sư đến cột có ảnh xung đột để thay ảnh và tạo mã thao tác mới cho ảnh mới.
- [x] Khi server chưa cho nộp hoặc lần kiểm tra chưa hoàn thành, giữ nguyên bản lưu và cho biết lý do. Cập nhật các nút hiển thị theo kết quả đối chiếu.
- [x] Chạy test xử lý bản nộp, bảo đảm việc đối chiếu GPS không ảnh hưởng lệnh sửa chữa và kiểm tra.

## 4. Khôi phục màn xem lại ảnh thư viện

**Mã chính:** `PoleGpsMeasureScreen.kt`, `PoleGpsMeasureViewModel.kt` và mã đọc EXIF đang dùng trong `core/camera/`.

- [x] Thêm ca vào `PoleGpsMeasureLifecycleTest` và `PoleGpsMeasureViewModelTest`: xoay khi chọn ảnh, khôi phục khi đang xem ảnh, ảnh đã bị xóa, EXIF thiếu vị trí hoặc giờ, ảnh ghi giờ tương lai và ảnh cũ hợp lệ.
- [x] Lưu nguồn ảnh, đường dẫn và bước đang làm để đọc lại EXIF từ bản gốc khi khôi phục hoặc tiếp tục sao chép. Bảo toàn vị trí và giờ gốc nếu ảnh được nén. Tách việc dừng theo dõi GPS khỏi việc bỏ ảnh. Nếu ảnh mất hoặc EXIF không đọc được, hiện **Chọn ảnh khác**.
- [x] Chặn sớm ảnh ghi giờ vượt quá dung sai máy chủ hiện hành. Với ảnh cũ hợp lệ, thêm cảnh báo và hiển thị giờ chụp rõ ràng. Dùng cùng tọa độ, giờ và tên nguồn trên màn xem lại và khi nộp.
- [x] Kiểm tra trực tiếp trên máy Android bằng ảnh thư viện có EXIF, ảnh đã bị ứng dụng chat loại EXIF và ảnh đang mở khi xoay màn.

## 5. Thống nhất UI kiểm tra trước khi nộp

**Mã chính:** `PoleGpsSection.kt`, `WorkOrderDetailScreen.kt`, `WorkOrderCta.kt` và `WorkOrderDetailUiState.kt`.

- [x] Thêm ca vào `WorkOrderDetailScreenTest`: hai cột đo mới, ba cột giữ lại, một cột chưa có trong báo cáo và một cột ngoài hành lang trong số đã đo. Kiểm tra tổng và mục điều hướng.
- [x] Dùng một phép tính trên tập cột được giao để hiển thị **Đo lần này · Giữ từ lần trước · Chưa đưa vào báo cáo**. Khi lệnh bị trả về, so phép đo và bằng chứng cục bộ với bản đã nộp để phân loại. Một phép đo cũ vẫn phải tính là giữ lại dù Room còn đánh dấu nguồn DEVICE. Hiển thị riêng **Thiếu ảnh** và **Chưa xác minh ảnh**. Khi còn cột chưa đo, ghi rõ số cột sẽ vắng trong lần nộp này.
- [x] Hiện mã cột và khoảng cách cho các cột ngoài hành lang, có thao tác về đúng dòng để xem hoặc đo lại. Giữ khả năng nộp khi đã xác nhận cảnh báo.
- [x] Kiểm tra nhãn, thao tác chạm và cuộn với cỡ chữ 1,3. Kiểm tra lời nhắc trước nộp ở cả online và offline.

## Lệnh kiểm tra

- JVM: `.\gradlew.bat :app:testLocalDebugUnitTest --tests 'com.luxmap.feature.workorder.polegps.*' --tests '*GpsCompletionSnapshotTest' --tests '*CompleteWorkOrderSyncHandlerTest' --tests '*WorkOrderDetailViewModelTest' --tests '*CompletionRecoveryActionsTest' --tests '*RealWorkOrderEvidenceRepositoryTest' --tests '*WorkOrderPoleGpsDtoTest'`.
- Kiểm tra style và build: `.\gradlew.bat :app:ktlintCheck :app:assembleLocalDebug`.
- Máy Android: `.\gradlew.bat :app:connectedLocalDebugAndroidTest` với các lớp GPS và màn chi tiết liên quan. Nghiệm thu một vòng gồm đo tại cột, mất mạng, nộp khi có mạng, trả lệnh, đổi thiết bị và nộp lại. Dùng dữ liệu thử để kiểm tra tọa độ trước và sau khi Quản lý duyệt.
