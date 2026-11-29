# Khai báo Play Console — Data safety, quyền, nội dung

Soạn theo code ngày 2026-11-29 (manifest + thư viện). Dùng để điền các form trong Play Console, nhãn form bằng tiếng Anh. Nếu sau này thêm Firebase/analytics/FCM thì phải làm lại tài liệu này.

## 1. Data safety — câu hỏi chung

| Câu hỏi | Trả lời | Căn cứ |
|---|---|---|
| App có thu thập hoặc chia sẻ dữ liệu người dùng? | Có | Xem mục 2 |
| Dữ liệu được mã hoá khi truyền? | Có | HTTPS tới `luxmap.com.vn`, bản release chặn HTTP |
| Người dùng có thể yêu cầu xoá dữ liệu? | Có, qua email liên hệ | Tài khoản do admin quản lý, không có nút xoá trong app |
| Có tuân thủ Families policy? | Không áp dụng | Không hướng tới trẻ em |
| Có dùng SDK quảng cáo? | Không | |

## 2. Các loại dữ liệu

Chỉ đánh dấu loại dữ liệu có thật. **Collected** = gửi khỏi thiết bị tới máy chủ LuxMap. **Shared** = chuyển cho bên thứ ba; ở đây để **không**, vì máy chủ do chính dự án vận hành (Google chỉ xác thực đăng nhập).

| Nhóm / loại | Collected | Shared | Bắt buộc? | Mục đích |
|---|---|---|---|---|
| Location → Precise location | Có | Không | Bắt buộc | App functionality |
| Personal info → Name | Có | Không | Bắt buộc | App functionality, Account management |
| Personal info → Email address | Có | Không | Bắt buộc | App functionality, Account management |
| Personal info → User IDs | Có | Không | Bắt buộc | App functionality, Account management |
| Photos and videos → Photos | Có | Không | Tuỳ chọn theo luồng | App functionality |
| Photos and videos → Videos | Có | Không | Tuỳ chọn theo luồng | App functionality |
| App activity / Other user-generated content (ghi chú, báo cáo) | Có | Không | Bắt buộc | App functionality |

Không đánh dấu: Financial info, Health, Messages, Contacts, Audio, Files and docs, Calendar, Web browsing, Device or other IDs, App info and performance, Diagnostics.

Với mỗi loại: **Processed ephemerally = Không**, vì dữ liệu được lưu trên máy chủ.

## 3. Ghi chú cần kiểm lại trước khi nộp

- **Mật khẩu / ID token Google:** xem là "Personal info → User IDs" hay "Authentication info" tuỳ giao diện form; chọn mục khớp nhất.
- **Máy đo lux (Bluetooth):** số đo là dữ liệu của cột đèn, không phải dữ liệu cá nhân. Không cần khai riêng.
- Nếu máy chủ giữ log địa chỉ IP, backend nên xác nhận để khai thêm nếu cần.

## 4. Khai báo quyền nhạy cảm

| Quyền | Cần form khai báo riêng? | Ghi chú |
|---|---|---|
| ACCESS_FINE/COARSE_LOCATION | Không | Chỉ foreground. Không có quyền nền |
| CAMERA | Không | |
| BLUETOOTH_SCAN (neverForLocation), BLUETOOTH_CONNECT | Không | |
| ACCESS_MEDIA_LOCATION | Có thể bị hỏi | Đã xác nhận dùng thật: `PoleGpsMeasureScreen` đọc EXIF GPS từ ảnh người dùng chọn qua `OpenDocument`. Giải thích: "reads the GPS coordinates embedded in a photo the user picks to record a pole location; no media library scanning" |

Không có READ_MEDIA_*, READ_EXTERNAL_STORAGE, quyền nền hay Foreground service, nên không rơi vào các chính sách nhạy cảm đó.

## 5. App content

- **Privacy policy URL:** xem `privacy-policy.md`, đăng công khai rồi dán URL.
- **App access:** *All or some functionality is restricted* → cung cấp tài khoản test (xem `reviewer-access.md`).
- **Ads:** Không có quảng cáo.
- **Content rating:** làm bảng câu hỏi IARC. Đây là app công vụ, không bạo lực/tình dục/cờ bạc/UGC công khai; kết quả thường là "Everyone".
- **Target audience:** 18 trở lên. Không chọn nhóm trẻ em.
- **News app / COVID / Government app:** News = Không. Mục *Government apps* nếu form hỏi: app do **[CẦN ĐIỀN: tổ chức]** vận hành, cần xác nhận có phải app của cơ quan nhà nước hay không.
- **Financial features, Health:** Không.
- **Data deletion (form riêng):** nhập email yêu cầu xoá, hoặc URL mô tả cách yêu cầu.

## 6. Internal testing — thứ tự thao tác

1. Tạo tài khoản Play Developer, xác minh danh tính.
2. Create app: tên "LuxMap Field", ngôn ngữ mặc định Tiếng Việt, loại App, Free. Package name sẽ lấy từ file `.aab` (`com.luxmap.server`) và **không đổi được sau này**.
3. Bật **Play App Signing**, upload file `.aab` đã ký bằng upload key ở `luxmap-keys`.
4. Testing → Internal testing → tạo danh sách tester (email Google của kỹ sư) → upload `.aab` → rollout.
5. Internal testing không yêu cầu hoàn tất hết store listing, nhưng yêu cầu form App content cơ bản khi lên Production.
6. Lấy **App signing SHA-1** ở Play Console (Setup → App signing), thêm vào OAuth client Android của `com.luxmap.server` trong project `luxmap-514205`. Nếu không, đăng nhập Google sẽ hỏng trên bản cài từ Play.
