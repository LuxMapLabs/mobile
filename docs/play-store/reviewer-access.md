# Tài khoản test cho reviewer (mục "App access")

Google đòi tài khoản đăng nhập được để duyệt app. App không có đăng ký, nên phải tạo sẵn.

## Việc cần làm

1. Nhờ System Admin tạo 1 tài khoản **Field Engineer** riêng cho review, qua `POST /admin/users` (Web GIS).
   - Dùng email/tên đăng nhập riêng, không dùng tài khoản thật của kỹ sư.
   - Đặt mật khẩu cố định đủ mạnh, không hết hạn.
   - Phân công địa bàn có sẵn dữ liệu test.
2. Trên Web GIS, tạo vài lệnh mẫu giao cho tài khoản này: 1 khảo sát, 1 kiểm tra, 1 sửa chữa, để reviewer thấy màn hình có dữ liệu.
3. Kiểm tra đăng nhập thật trên bản cài từ Play (internal testing) trước khi nộp.
4. Điền vào Play Console → App content → App access: tên đăng nhập, mật khẩu, và hướng dẫn bên dưới.

## Nội dung điền vào form (Tiếng Anh)

> The app requires a pre-provisioned account; there is no self-registration. Sign in on the first screen with the username and password below (do not use "Sign in with Google").
>
> Username: [CẦN ĐIỀN]
> Password: [CẦN ĐIỀN]
>
> After login, the "Today" tab lists assigned work orders. Camera and location permissions are requested when the user captures a pole photo. The Bluetooth lux meter is optional hardware; the app works without it (measurement step can be skipped).

## Lưu ý

- Local login có giới hạn 5 lần sai/15 phút. Báo reviewer dùng đúng mật khẩu, không đăng nhập thử nhiều lần.
- Không đưa mật khẩu này vào git. Chỉ điền trực tiếp trong Play Console.
- Máy đo lux là phần cứng tuỳ chọn trong luồng đo; reviewer không có máy thì vẫn đi hết luồng được. Nếu có bước nào bắt buộc phần cứng, ghi rõ trong form.
