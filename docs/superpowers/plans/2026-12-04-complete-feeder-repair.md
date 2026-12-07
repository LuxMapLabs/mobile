# Gộp báo sửa xong vào thao tác Hoàn thành lệnh

**Mục tiêu** — Kỹ sư gửi báo cáo qua **Hoàn thành lệnh**. Khi máy chủ chấp nhận báo cáo, máy chủ ghi nhận sửa xong cho mọi mạch còn mở của lệnh và chuyển lệnh sang chờ duyệt.

**Cách thực hiện** — Dùng luồng lưu Room và đồng bộ WorkManager hiện tại để gọi `POST /api/v1/work-orders/{id}/complete`. Backend đã gọi `CloseFeederRepairsAsync` trong cùng giao dịch với hoàn thành lệnh. Đây là cơ chế ghi nhận sửa chữa và kết thúc tạm ngưng chẩn đoán mạch. Phạm vi là màn chi tiết lệnh sửa chữa trên Android, với kiểm thử hợp đồng backend hiện có.

**Quyết định trong kế hoạch** — Giữ hộp xác nhận gửi báo cáo hiện tại của **Hoàn thành lệnh**. Một lần xác nhận gửi xử lý cả báo cáo và các mạch liên quan. Nếu offline, báo cáo tiếp tục được lưu để gửi lại khi có mạng.

## 1. Kiểm chứng hợp đồng backend

- [ ] Trong `../luxmap_backend/tests/LuxMap.Api.Tests/IotFeederRepairTests.cs`, bổ sung ca hoàn thành lệnh có hai mạch đang sửa bằng `/complete`. Xác nhận HTTP 200, lệnh ở `done`, cả hai khoảng sửa có `ended_at` và không cần gọi `/repair` với `action=finish`. Bao phủ khoảng đã đóng trước đó để kiểm tra `ended_at` cũ được giữ nguyên.
- [ ] Kiểm thử `/complete` thiếu ảnh sau sửa trả `AFTER_EVIDENCE_REQUIRED`, lệnh vẫn `in_progress` và các khoảng sửa vẫn mở. Kiểm tra lệnh sửa hợp lệ chưa từng báo bắt đầu sửa mạch vẫn hoàn thành được.
- [ ] Chạy `dotnet test tests/LuxMap.Api.Tests/LuxMap.Api.Tests.csproj --filter FullyQualifiedName~IotFeederRepairTests` trong repo backend. Các ca mới xác nhận hành vi hiện có của `WorkOrderService.Act` và `CloseFeederRepairsAsync`.

## 2. Gộp thao tác trên Android

- [ ] Cập nhật `FeederRepairSectionTest.kt` để xác nhận mạch đang sửa vẫn hiển thị trạng thái và thời gian bắt đầu, tìm theo nhãn nút **Báo sửa xong** không có kết quả, và các thao tác báo bắt đầu, chọn mạch khác, báo sửa lại cho mạch đã đóng vẫn hoạt động theo điều kiện hiện tại.
- [ ] Trong `FeederRepairSection.kt` và `WorkOrderDetailScreen.kt`, bỏ nút và hộp xác nhận **Báo sửa xong** riêng cùng callback `onFinish`. Gỡ nhánh finish không còn người gọi trong `FeederRepairViewModel.kt` và lớp repository Android sau khi rà soát tham chiếu. API backend `/repair` tiếp tục phục vụ thao tác báo bắt đầu.
- [ ] Dùng `WorkOrderDetailViewModel.submit()` và `CompleteWorkOrderSyncHandler` làm đường gửi báo cáo. Duy trì thứ tự upload ảnh trước khi gọi `/complete`, kiểm tra nội dung và ảnh, khóa gửi trùng, cùng trạng thái chờ duyệt khi backend xác nhận.
- [ ] Cập nhật `FeederRepairAvailability.kt` để phân biệt **đã lưu trên máy/chờ gửi** với **máy chủ đã hoàn thành lệnh**. Chỉ dọn snapshot mạch đang sửa qua `forgetOpen` khi chi tiết lệnh xác nhận `done`, `verified` hoặc `cancelled`. Khi gửi thất bại và cần nộp lại, giữ trạng thái mạch để kỹ sư tiếp tục từ báo cáo hiện có. Sửa câu hướng dẫn trong thẻ thông báo cho phù hợp với thao tác mới.

## 3. Kiểm thử trước khi bàn giao

- [ ] Điều chỉnh `FeederRepairViewModelTest.kt` và `CompleteWorkOrderSyncHandlerTest.kt` để khóa các hành vi sau. Trạng thái chờ gửi hoặc thất bại không làm mất snapshot mạch mở. Retry dùng đường gửi hiện có và không phát sinh request `/repair finish`. Kết quả `done` mới cho phép dọn snapshot. Lệnh kiểm tra và cập nhật GPS giữ hành vi nộp báo cáo hiện tại.
- [ ] Chạy `.\gradlew.bat testLocalDebugUnitTest ktlintCheck assembleLocalDebug` với JDK 17. Chạy Compose test `FeederRepairSectionTest` trên thiết bị kết nối.
- [ ] Cài APK local và thử với một lệnh sửa được giao cho kỹ sư. Báo bắt đầu sửa, thêm ảnh và ghi chú, gửi **Hoàn thành lệnh**, xác nhận lệnh chờ duyệt và các mạch đã đóng ở backend. Lặp lại với mạng bị ngắt sau bước báo bắt đầu, rồi bật lại và xác nhận báo cáo tự đồng bộ mà kỹ sư không cần bấm thêm.


## Kết quả triển khai

- Đã gỡ thao tác báo sửa xong riêng trên màn chi tiết và nhánh finish trong ViewModel.
- Đã sửa điều kiện dọn snapshot mạch để chờ trạng thái kết thúc từ máy chủ.
- Đã đạt 969 JVM test, ktlintCheck, assembleLocalDebug và 8 Compose test FeederRepairSectionTest trên Samsung SM-A075F.
- Đã cài lại APK localDebug và xác nhận MainActivity mở thành công.
- Đã bổ sung kiểm thử API hoàn thành với ảnh sau sửa và từ chối thiếu ảnh. Kết quả cuối được ghi trong bàn giao.
- Chưa thao tác thủ công toàn bộ luồng offline và lệnh nhiều mạch. Repository finish được giữ để bảo toàn API hiện có, màn chi tiết đã gỡ đường gọi.
- Kiểm thử API cuối cùng đạt 4/4 ca, gồm hoàn thành trực tiếp và thiếu ảnh sau sửa.

## Kiểm thử mất mạng trên điện thoại ngày 04/12/2026

- Thiết bị Samsung SM-A075F, backend local cổng 5141, lệnh thử WO-0006, sự cố FAULT-0004, mạch FDR-001. Lệnh và sự cố được tạo riêng cho kiểm thử.
- Báo bắt đầu sửa lúc 12:06:08 giờ Việt Nam, nhập ghi chú và thêm ảnh sau sửa trên app.
- Tắt Wi-Fi và dữ liệu di động, gỡ adb reverse cổng 5141 rồi bấm Hoàn thành lệnh và xác nhận nộp báo cáo.
- App hiển thị Chờ mạng và Báo cáo đang chờ gửi. Backend giữ in_progress, completed_at và ended_at đều null.
- Force-stop rồi mở lại app trong lúc offline. Danh sách vẫn hiển thị Đã nộp, chờ đồng bộ. Mở chi tiết vẫn thấy báo cáo chờ gửi.
- Khôi phục adb reverse, Wi-Fi và dữ liệu di động. App tự đồng bộ mà không bấm gửi lại, hiển thị Đã gửi và Đã đồng bộ, chờ Quản lý duyệt.
- Backend ghi done, completed_at và ended_at cùng bằng 2026-12-04T05:08:27.024520Z (12:08:27 giờ Việt Nam). Có 1 ảnh after, 1 khoảng sửa đã đóng và đúng 1 audit completed.
- Lệnh thử WO-0006 được giữ ở trạng thái chờ duyệt để đối chiếu. Các kết nối đã được khôi phục về trạng thái ban đầu.
- Ca này thêm ảnh trước khi ngắt mạng. Việc chụp và upload ảnh mới hoàn toàn trong thời gian offline chưa được kiểm thử thủ công.
