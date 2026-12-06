# Luồng khảo sát từng cột đèn (bản v0.2 để nhóm review)

Bản nháp v0.2, 2026-11-28. Đã sửa theo góp ý của nhóm. Chưa chốt với BE và chủ dự án.

## 3. Luồng chi tiết

### Bước 1: Bắt đầu lệnh khảo sát

- Kỹ sư mở lệnh ở tab Hôm nay, bấm "Bắt đầu".
- App tải danh sách cột của lệnh (`GET /work-orders/{id}/poles`), sắp theo thứ tự dọc tuyến (`position`), và lưu vào máy.
- Từ đây làm được cả khi mất mạng. Máy phải có mạng ít nhất một lần lúc mở lệnh để tải danh sách.

### Bước 2: Xác định cột

- App gợi ý cột theo hai cách: cột kế tiếp chưa làm (theo thứ tự), và cột gần nhất (theo GPS).
- Kỹ sư **luôn phải bấm xác nhận**, hoặc tự chọn cột khác. App không tự gán, vì GPS ban đêm lệch 5–15 m trong khi cột chỉ cách nhau 10–20 m.
- Cột chưa có toạ độ thì chỉ gợi ý được theo thứ tự.
- Tuỳ chọn: quét mã QR trên cột để chắc chắn hơn.

### Bước 3: Chụp ảnh hoặc quay video ngắn

- Kỹ sư đứng ở chỗ thấy rõ đầu đèn, chụp 1 ảnh hoặc quay 1 video ngắn.
- App ghi kèm thời điểm và GPS.
- Ở luồng này không chọn ảnh từ thư viện.

### Bước 4: Kỹ sư chọn Sáng hoặc Tắt

- Kỹ sư chọn **Sáng** hoặc **Tắt** theo những gì mắt mình thấy.
- Kỹ sư **không thấy kết quả AI**.
- Không có đáp án chọn sẵn.

### Bước 5: Đo độ sáng bằng module cảm biến

**Chọn Sáng:** bắt buộc đo. Muốn bỏ qua thì phải chọn lý do (module hỏng, mất kết nối, không đứng dưới đèn được vì xe cộ...).

**Chọn Tắt:** không cần đo.

Cách đo:

1. Chọn tấm lọc đang dùng: **Không dùng** (mặc định), hoặc một trong các tấm lọc của nhóm.
2. Đứng ngay dưới đầu đèn, đặt module trên sào cao 1,0 m.
3. App lấy 12 mẫu liên tiếp (khoảng 3 giây). Chỉ bấm được "Ghi nhận" khi số đã ổn định.
4. App lấy GPS **lúc đo**, vì lúc này kỹ sư đứng ngay dưới cột. Nếu GPS cách cột đã chọn quá xa, app cảnh báo "Có thể đang đo nhầm cột". Kỹ sư kiểm tra lại, nhưng cảnh báo không chặn việc lưu.

App không hiện "mờ", "đạt" hay "không đạt". Việc đánh giá do server làm.

### Bước 6: Lưu ô của cột

Mỗi cột là **một ô**. Ô được coi là **xong** khi có đủ:

- ảnh hoặc video,
- nhãn Sáng/Tắt,
- số đo, hoặc lý do bỏ qua (chỉ cần khi chọn Sáng).

Thiếu thứ nào thì ô còn **dở**, và app hiện rõ cột đó còn thiếu gì. Lưu xong, app gợi ý cột kế tiếp (quay lại bước 2).

### Bước 7: Đồng bộ (chạy nền)

- Có mạng thì app tự đẩy lên.
- Thứ tự: ảnh trước, rồi nhãn, rồi số đo kèm `photo_id` để nối với ảnh.
- **Số đo luôn phải gắn với ảnh.** Không gửi số đo đứng một mình, vì server chỉ đánh giá số đo khi Quản lý duyệt ảnh đi kèm.
- Ảnh bị lỗi hẳn (server từ chối) thì ô quay về **dở**. App báo kỹ sư chụp lại và đo lại cột đó.
- Mỗi thao tác có `client_op_id`, gửi lại nhiều lần không sinh bản ghi trùng.

### Bước 8: Hoàn tất lệnh

- Kỹ sư bấm "Hoàn tất" khi mọi cột đều đã xong hoặc đã bỏ qua kèm lý do.
- Cột không làm được (bị che, không tới được, không có cột...) phải có lý do. Server để trạng thái `unknown`, không đoán.
- Bấm được khi offline. Nhưng app **chỉ gửi "Hoàn tất" lên server khi tất cả ảnh, nhãn và số đo đã lên xong**.

### Bước 9: AI kiểm tra chéo (server)

- AI chấm từng ảnh độc lập, không biết kỹ sư chọn gì.
- Server so sánh:
  - **Khớp:** đánh dấu duyệt nhanh.
  - **Lệch**, hoặc AI không kết luận được/lỗi: **gắn cờ**.

### Bước 10: Quản lý duyệt (Web GIS)

- Quản lý **chỉ duyệt lệnh đã hoàn tất**. Nhờ vậy số đo không bị từ chối vì ảnh đã được duyệt trước khi số đo kịp lên.
- **Cột khớp:** duyệt cả loạt. Riêng clip video vẫn phải mở xem từng clip, vì server bắt Quản lý xem clip trước khi xác nhận.
- **Cột lệch:** xem ảnh, quyết định nhãn cuối, ghi lý do lệch (kỹ sư sai, AI sai, hay ảnh xấu).
- **Kiểm tra ngẫu nhiên** một phần nhỏ cột khớp, để bắt trường hợp chọn bừa hoặc cả hai bên cùng sai.
- Khi duyệt ảnh Sáng có số đo, server đánh giá mờ hay không. Cột chưa đủ dữ liệu nền thì web hiện "**Chưa đủ baseline**" (xem mục 6).

### Bước 11: Trả về và khảo sát lại

- Đoạn không đạt chất lượng (nhiều ảnh xấu, thiếu cột, nghi đo nhầm...): Quản lý **trả lệnh về**, ghi lý do.
- Kỹ sư thấy lệnh mở lại. App giữ nguyên các ô đã xong, kỹ sư chỉ làm lại các cột được yêu cầu, rồi hoàn tất lại.

## 4. Chụp lại

- Chụp lại thì ảnh mới thay ảnh cũ, app tự rút ảnh cũ trên server.
- Chụp lại thì phải chọn lại nhãn và đo lại (nếu chọn Sáng).
- Ảnh Quản lý đã duyệt thì không thay được nữa.

## 5. Quy tắc

| Mã | Quy tắc |
|---|---|
| R1 | App gợi ý cột nhưng không tự gán. Kỹ sư luôn phải xác nhận. |
| R2 | Kỹ sư chọn Sáng/Tắt trước khi thấy kết quả AI. Đã chọn thì không sửa được sau khi thấy AI. |
| R3 | Chọn Sáng thì bắt buộc đo, bỏ qua phải có lý do. Chọn Tắt thì không cần đo. |
| R4 | Đo đứng yên dưới đầu đèn, sào cao 1,0 m, đủ 12 mẫu ổn định, khai đúng tấm lọc. |
| R5 | Số đo luôn gắn với ảnh. Không gửi số đo đứng một mình. |
| R6 | Mọi thao tác lưu vào máy trước, đồng bộ sau. Mất mạng không ảnh hưởng. |
| R7 | Chỉ gửi "Hoàn tất" khi ảnh, nhãn và số đo đã lên server hết. |
| R8 | Quản lý chỉ duyệt lệnh đã hoàn tất. |
| R9 | Cột không làm được phải có lý do. Không đoán trạng thái. |
| R10 | App không hiện "mờ", "đạt" hay "không đạt". |
| R11 | Mặc áo phản quang khi đo. |

## 6. Dữ liệu nền (baseline) và đèn mờ

- Server so số đo của cột với **số đo nền của chính cột đó** để biết có mờ không.
- Số đo nền chỉ có khi cột đã được đo bình thường ở **3 đêm khảo sát khác nhau**. Từ **lần thứ 4** mới phát hiện được mờ.
- Hệ quả: **mỗi cột phải được khảo sát ít nhất 4 đêm**. Nhóm cần lên lịch khảo sát theo con số này, nếu không thì cả đợt thử thực địa sẽ không phát hiện được đèn mờ nào.
- Số đo có dùng tấm lọc không vào số đo nền. Đây là lý do phải khai tấm lọc đúng.

## 7. Dữ liệu cho đề tài (RQ1)

- Lưu **riêng ba nhãn**: nhãn kỹ sư (chọn mù), nhãn AI, và quyết định cuối của Quản lý. Từ đó báo được precision/recall theo từng lớp.
- **F1 của AI tính trên một tập kiểm tra riêng**, do một người gán nhãn độc lập, không tính trên nhãn của Quản lý. Lý do: Quản lý đã thấy kết quả AI trước khi quyết định.
- Ảnh chọn từ thư viện, và dữ liệu review theo luồng cũ (kỹ sư thấy AI trước), không đưa vào thống kê.

## 8. So với hiện tại

| Phần | Trạng thái | Ai làm |
|---|---|---|
| Tải và cache danh sách cột | Đã có | — |
| Chụp ảnh/video, lưu offline, đồng bộ | Đã có | — |
| Chụp lại thay ảnh cũ | Đã có | — |
| Bỏ qua cột kèm lý do | Đã có (chỉ ghi trong ghi chú lúc hoàn tất) | — |
| Trả lệnh về, mở lại danh sách cột | Đã có (trả cả lệnh) | — |
| Gợi ý cột theo GPS và thứ tự | Mới | Mobile |
| Quét QR | Mới, cần thêm thư viện quét mã | Mobile |
| Kỹ sư chọn Sáng/Tắt trước AI | Mới | BE (contract mới) + Mobile |
| Bắt buộc đo khi Sáng, lý do bỏ qua | Mới, **đảo quy tắc "lux tuỳ chọn" đã chốt** | Chủ dự án xác nhận, rồi Mobile |
| Chọn tấm lọc | Contract đã có, mobile chưa làm | Mobile |
| GPS lúc đo và cảnh báo xa cột | Mới. API số đo chưa có field toạ độ | Mobile (cảnh báo), BE (lưu) |
| Bỏ đường gửi số đo không kèm ảnh | Đổi hành vi hiện tại | Mobile |
| "Hoàn tất" chờ cả số đo | Hiện chỉ chờ ảnh và review, **chưa chờ số đo** | Mobile |
| Quản lý chỉ duyệt lệnh đã hoàn tất | Hiện server cho duyệt cả khi lệnh đang làm | BE |
| So khớp, gắn cờ lệch | Mới | BE |
| Lưu riêng 3 nhãn, viết lại luật `source_channel` | Mới | BE |
| Duyệt cả loạt | Chưa có endpoint. Clip vẫn phải xem từng cái | BE + Web |
| Hiện "Chưa đủ baseline" | Server đã trả `baseline_missing` | Web |

## 9. Câu hỏi cần chốt

### Với chủ dự án

1. Đồng ý đổi "đo tuỳ chọn" thành "bắt buộc khi chọn Sáng" không?

### Với BE

2. Nhãn kỹ sư gửi kèm lúc upload ảnh hay qua endpoint riêng? Lưu ở field nào, tách khỏi `final_cv_state` thế nào?
3. Server có ẩn kết quả AI với kỹ sư tới khi kỹ sư gửi nhãn không?
4. Chặn quyết định ảnh khi lệnh chưa `done` được không?
5. Có thêm endpoint duyệt loạt không? Clip có được miễn bước "phải mở xem" khi đã khớp không?
6. Có thêm field toạ độ lúc đo vào `POST /lux-readings` không?
7. Có thêm field lý do bỏ qua cột, và lý do bỏ qua số đo, không?
8. Một lệnh khảo sát chứa một hay nhiều đoạn? Có cần trả về một phần lệnh không?
9. Luật `source_channel` mới khi kỹ sư chọn nhãn mù là gì?

### Với nhóm

10. Danh sách tấm lọc và độ truyền thật của từng tấm?
11. Ngưỡng "GPS cách cột quá xa" là bao nhiêu mét?
12. Mã QR trên cột chứa `pole_id` hay link báo sự cố của công dân?
13. Chụp lại sau khi ảnh lỗi: gắn số đo cũ vào ảnh mới, hay bắt đo lại?
14. Tập kiểm tra riêng để tính F1 do ai gán nhãn, gồm bao nhiêu ảnh?
15. Lịch khảo sát có đủ 4 đêm cho mỗi cột không?
16. Kiểm tra ngẫu nhiên bao nhiêu phần trăm cột khớp?
