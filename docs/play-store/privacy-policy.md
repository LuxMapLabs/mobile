# Chính sách quyền riêng tư — LuxMap Field

*Bản nháp. Mục đánh dấu **[CẦN ĐIỀN]** phải được chủ dự án xác nhận trước khi công bố. Phải đăng ở một URL công khai (không phải file PDF cần đăng nhập) và dán URL đó vào Play Console.*

Cập nhật lần cuối: **[CẦN ĐIỀN: ngày công bố]**

## 1. Về ứng dụng

LuxMap Field là ứng dụng Android dành cho kỹ sư khảo sát và sửa chữa chiếu sáng đường giao thông nông thôn trong hệ thống LuxMap. Ứng dụng chỉ dành cho nhân sự được quản trị viên hệ thống cấp tài khoản. Ứng dụng không dành cho công dân và không có chức năng đăng ký tài khoản.

Đơn vị vận hành: **[CẦN ĐIỀN: tên tổ chức/nhóm]** — liên hệ: **[CẦN ĐIỀN: email]**.

## 2. Dữ liệu ứng dụng thu thập và mục đích

| Dữ liệu | Mục đích | Khi nào |
|---|---|---|
| Tên đăng nhập, mật khẩu hoặc mã định danh Google (ID token) | Xác thực tài khoản | Khi đăng nhập |
| Địa chỉ email và tên hiển thị của tài khoản | Hiển thị tài khoản, đối chiếu quyền | Sau khi đăng nhập |
| Vị trí chính xác (GPS) | Ghi toạ độ cột đèn, gắn vào ảnh/video bằng chứng, hiển thị bản đồ hiện trường | Chỉ khi ứng dụng đang mở và đang dùng |
| Ảnh và video | Bằng chứng khảo sát, kiểm tra, sửa chữa cột đèn | Khi người dùng chụp/quay hoặc chọn |
| Số đo ánh sáng (lux) từ máy đo ESP32 | Đánh giá độ sáng của cột đèn | Khi người dùng đo qua Bluetooth |
| Dữ liệu công việc: lệnh, ghi chú, vật tư, kết quả kiểm tra | Thực hiện và báo cáo công việc | Khi người dùng nhập |
| Thông tin thiết bị gửi kèm yêu cầu đồng bộ (mã thao tác ngẫu nhiên) | Chống gửi trùng khi đồng bộ | Khi đồng bộ |

Ứng dụng **không** thu thập: danh bạ, tin nhắn, lịch sử duyệt web, thông tin thanh toán, định danh quảng cáo. Ứng dụng **không** chứa quảng cáo, công cụ phân tích hành vi hay công cụ báo cáo lỗi của bên thứ ba.

## 3. Quyền truy cập thiết bị

- **Vị trí (chính xác/gần đúng):** ghi toạ độ cột đèn và vị trí chụp. Không thu thập vị trí khi ứng dụng chạy nền.
- **Máy ảnh:** chụp ảnh, quay video bằng chứng.
- **Bluetooth (thiết bị lân cận):** quét và kết nối máy đo lux. Ứng dụng khai báo không dùng quét Bluetooth để suy ra vị trí.
- **Vị trí trong ảnh (ACCESS_MEDIA_LOCATION):** khi bạn chọn một ảnh từ thư viện để ghi toạ độ cột đèn, ứng dụng đọc toạ độ gắn sẵn trong chính ảnh đó. Ứng dụng chỉ đọc ảnh bạn chủ động chọn, không quét thư viện ảnh.
- **Mạng:** đồng bộ dữ liệu với máy chủ.

## 4. Chia sẻ dữ liệu

Dữ liệu được gửi tới máy chủ LuxMap (`luxmap.com.vn`) qua kết nối HTTPS. Dữ liệu này chỉ cán bộ có quyền trong hệ thống LuxMap (Kỹ sư bảo trì, Quản trị viên, Cơ quan quản lý) truy cập được, theo địa bàn được phân công. Chúng tôi không bán dữ liệu và không chia sẻ với bên thứ ba vì mục đích quảng cáo.

Khi dùng đăng nhập bằng Google, Google xử lý việc xác thực tài khoản Google của bạn theo chính sách của Google. Chúng tôi chỉ nhận mã xác thực do Google cấp.

## 5. Lưu trữ và bảo mật

- Mã đăng nhập được lưu trên thiết bị trong vùng lưu trữ bảo vệ bằng Android Keystore.
- Dữ liệu truyền qua mạng được mã hoá bằng HTTPS.
- Ứng dụng lưu tạm dữ liệu công việc trên thiết bị để làm việc khi không có mạng, và tự đồng bộ khi có mạng trở lại.
- Thời gian lưu trữ dữ liệu trên máy chủ: **[CẦN ĐIỀN]**.

## 6. Quyền của bạn và xoá dữ liệu

Tài khoản do quản trị viên hệ thống tạo và quản lý. Để yêu cầu xem, chỉnh sửa hoặc xoá dữ liệu cá nhân và tài khoản, liên hệ **[CẦN ĐIỀN: email]**. Chúng tôi xử lý yêu cầu trong **[CẦN ĐIỀN: số ngày]** ngày. Gỡ cài đặt ứng dụng sẽ xoá dữ liệu lưu cục bộ trên thiết bị.

## 7. Trẻ em

Ứng dụng dành cho người lao động trưởng thành, không hướng tới trẻ em.

## 8. Thay đổi chính sách

Khi chính sách thay đổi, chúng tôi cập nhật ngày ở đầu trang này.
