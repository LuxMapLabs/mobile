# Triển khai khảo sát từng cột trên mobile

## Phạm vi đã chốt ngày 05/12/2026

Người dùng yêu cầu chỉ sửa repo mobile. Các thay đổi do trợ lý tạo tại backend và web đã được khôi phục. Backend còn tệp IotFeederRepairTests.cs đã được chỉnh từ trước phiên làm việc.

## Các phần triển khai trên Android

- Giữ đúng bằng chứng chụp lại khi ảnh cũ được gửi lại sau lỗi mạng.
- Lưu bản đọc lux và thao tác đồng bộ trong cùng giao dịch Room.
- Phục hồi đường dẫn ảnh/video và file thư viện khi Activity được tạo lại.
- Giữ metadata thời gian và vị trí khi chuyển ảnh sang JPEG.
- Báo lỗi liên kết lux để kỹ sư xử lý, ghi lý do gửi thiếu lux vào report_note hiện có.
- Hoàn tất báo cáo bằng API hiện có sau khi ảnh, nhãn và số đo đã ghi đạt điều kiện.
- Dành diện tích chính cho ảnh/video, thu gọn phần lux, danh sách cột dựng lười theo khóa.
- Xem lại bằng chứng, tiếp tục phương thức chụp vừa dùng sau thao tác chủ động của kỹ sư.
- Ưu tiên cột cần xử lý ở màn kiểm tra, mở một thẻ đối chiếu mỗi lần, hỗ trợ xem ảnh toàn màn hình.

## Tương thích

DTO và endpoint nộp/đọc lệnh dùng hợp đồng đang có trong repo. Các đề xuất survey_results, survey_revision_id, duyệt toàn phiên và trả theo cột đã được rút khỏi mã mobile. Lý do bỏ qua cột và gửi thiếu lux được đưa vào report_note.

Room nâng từ 40 lên 41 để lưu lý do miễn số đo ở thiết bị. Migration giữ dữ liệu đang có.

## Kiểm tra nghiệm thu

- ktlintCheck, unit test khảo sát và hoàn tất lệnh, build localDebug.
- Compose test màn xem lại, danh sách và kiểm tra báo cáo trên Samsung.
- Migration Room 40 lên 41 giữ bản đọc cũ và lưu được lý do miễn số đo.
- Kiểm tra git status ở backend và web sau khi hoàn nguyên.
