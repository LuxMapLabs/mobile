# Review UX/UI luồng lệnh khảo sát và kế hoạch thiết kế lại

Ngày: 2026-12-03 · Trạng thái: **đề xuất, chờ chủ dự án chốt các điểm ở mục 5**
Phạm vi: lệnh `task_kind=survey`, từ thẻ ở Hôm nay tới lúc gửi khảo sát. Không đổi backend, không đổi Room schema, không đổi luật nghiệp vụ đã chốt (R1–R7 lux, nhãn lúc chụp không ghi đè, "Không rõ" giữ lại).
Nguồn token và component: Design System vNext "Civic Utility" (`docs/design-system/vNext/`), brand refresh 2026-11-25 (`LuxChildTopBar`, `LuxHero`).

---

## 1. Luồng hiện tại của kỹ sư

```
Hôm nay ─► F09 Chi tiết lệnh ─[Bắt đầu]─► Danh sách cột ─[chạm 1 cột]─► Sheet "Khảo sát cột" (5 lựa chọn)
                                              ▲                          │
                                              │                          ├─ Chụp ảnh / Quay video ─► camera hệ thống
                                              │                          │        └─► Màn xem lại (tối): ảnh + Đo lux + "Đèn đang thế nào?"
                                              │                          │                 └─ chọn Sáng/Tắt/Không rõ = lưu ngay ─► về danh sách
                                              │                          ├─ Ảnh / Video từ thư viện
                                              │                          └─ Bỏ qua ─► Sheet lý do
                                              │
                          (cột đã tải lên) chạm ─► Màn "Kết quả AI" (xem ảnh, AI, ReviewCard, Hủy kết quả)
                                              │
                         [Hoàn tất] (chỉ bật khi đủ mọi cột) ─► "Kiểm tra trước khi gửi"
                                              │   Cần đối chiếu (chốt Sáng/Tắt) · Khớp AI · Chờ AI
                                              └─[Gửi khảo sát]─► Xác nhận ─► "Đã lưu báo cáo" ─► F09
```

File chính: `feature/workorder/ui/detail/sections/SurveySection.kt`, `feature/survey/ui/polephoto/{PoleListScreen, PoleListOverview, PolePhotoCaptureScreen, PoleVideoCaptureScreen, PoleMediaPreviewFrame, ObservationCapture, PolePhotoResultScreen, PoleSurveySummaryScreen, SurveyConfirmationCard}.kt`, `lux/LuxMeasureCard.kt`.

---

## 2. Điểm đang làm tốt (giữ lại)

- Nhãn Sáng/Tắt to (72dp), có viền và màu theo trạng thái tài sản, có rung khi chọn. Hợp với đeo găng, một tay, ban đêm.
- Chọn nhãn là lưu luôn, không có bước "Dùng ảnh này" thừa.
- Màn xem lại ép tối, đọc được ban đêm.
- Màn kiểm tra chia nhóm theo nhãn lúc chụp, chặn gửi tới khi chốt xong, không chặn vì đang chờ AI.
- Đủ 4 trạng thái (tải / có dữ liệu / rỗng / lỗi), có banner dữ liệu cũ khi offline.
- Badge luôn có icon + nhãn.

---

## 3. Vấn đề phát hiện

Mức độ: **C** = gây sai thao tác hoặc mất dữ liệu · **M** = chậm, rối · **m** = thẩm mỹ, nhất quán.

### 3.1 Luồng và kiến trúc thông tin

| # | Mức | Vấn đề | Chỗ |
|---|---|---|---|
| L1 | C | **Hai chỗ xác nhận nhãn AI.** Màn "Kết quả AI" có `ReviewCard` (gửi `PATCH …/review`), màn "Kiểm tra trước khi gửi" có `SurveyConfirmationCard` (cũng `PATCH …/review`). Hai tên gọi khác nhau ("Kỹ sư xác nhận nhãn" và "Chốt trạng thái"), kỹ sư không biết chỗ nào là chỗ chính. Xác nhận ở màn AI xong vẫn có thể bị bắt chốt lại ở màn kiểm tra. | `PolePhotoResultScreen.kt` ReviewCard; `SurveyConfirmationCard.kt` |
| L2 | M | **Không có vòng "cột tiếp theo".** Lưu xong một cột thì quay về danh sách, kỹ sư phải tự tìm dòng kế tiếp, chạm, chọn lại cách chụp. 30 cột là 30 lần như vậy. Badge "Tiếp theo" có nhưng không bấm thẳng được từ chỗ cố định. | `PoleListScreen` bottom bar |
| L3 | M | **Nút chính ở danh sách bị khoá gần như suốt buổi.** "Hoàn tất" chỉ bật khi đủ mọi cột. Phần lớn thời gian, vùng nút to nhất màn là nút xám. | `PoleListBottomBar` |
| L4 | M | **Chạm vào dòng cột làm việc khác nhau tuỳ trạng thái**: chưa tải lên thì mở sheet chụp, tải lên rồi thì mở màn Kết quả AI. Muốn chụp lại cột đã tải lên phải đi vòng qua màn AI. Chỉ dòng đã tải lên mới có chevron. | `poleRowAction()` |
| L5 | m | **F09 không cho biết tiến độ.** Thẻ "Khảo sát tuyến" chỉ có một câu và nút "Mở danh sách cột". Không biết đã làm bao nhiêu cột, đã gửi chưa. | `SurveySection.kt` |

### 3.2 Màn xem lại sau khi chụp/quay

| # | Mức | Vấn đề |
|---|---|---|
| C1 | C | **Thứ tự đo lux và gán nhãn không rõ.** Chọn Sáng/Tắt là lưu ngay, nên lux phải ghi nhận *trước*. Thẻ lux nằm phía trên, nhưng không có gì nói "đo trước rồi mới chọn". Kỹ sư bấm Sáng khi số còn đang ổn định thì số đo mất, không báo. |
| C2 | M | **Thẻ lux chiếm chỗ của ảnh.** Trạng thái Live có số to + 3 dòng chữ + nút, giới hạn 280dp có cuộn. Màn nhỏ thì ảnh co về 160dp, đúng lúc cần nhìn ảnh để chọn Sáng/Tắt. |
| C3 | C | **"Quay lại" vừa là quay video lại, vừa là quay về.** Nhãn nút quay lại video trùng nghĩa với điều hướng lùi. Dễ bấm nhầm khi đang vội. |
| C4 | m | Tiêu đề "Cột 3/12, C-012" dùng dấu phẩy, đọc như một câu; số thứ tự và mã cột cùng cỡ chữ. |

### 3.3 Danh sách cột

| # | Mức | Vấn đề |
|---|---|---|
| D1 | M | **Sheet chọn cách làm có 5 lựa chọn ngang hàng.** "Ảnh từ thư viện" và "Video từ thư viện" nổi bằng "Chụp ảnh", dù ảnh thư viện không đo lux được và yếu hơn làm bằng chứng. "Bỏ qua" cùng kiểu với các lựa chọn chụp. |
| D2 | M | **Dòng cột có thể có 3 chip** (nhãn + đồng bộ + lux) xuống dòng, độ cao dòng không đều, mắt khó quét. Đã có nhãn thì không thấy AI nói gì, nên chỉ tới màn kiểm tra mới biết lệch. |
| D3 | m | Thẻ tổng quan ("Xong d/t" + thanh + 3 ô đếm + ghi chú) lặp y hệt ở màn kiểm tra. Ở danh sách, thẻ cuộn đi mất nên không thấy tiến độ khi đang ở cuối tuyến. |
| D4 | m | Sheet lý do bỏ qua chỉ là chữ trơn, không icon, không có "Lý do khác". |

### 3.4 Màn "Kiểm tra trước khi gửi"

| # | Mức | Vấn đề |
|---|---|---|
| K1 | M | Mỗi thẻ "Cần đối chiếu" luôn hiện ô ghi chú. 8 cột lệch là 8 ô nhập, màn rất dài. |
| K2 | M | Chốt xong một thẻ không tự chuyển tới thẻ chưa chốt kế tiếp. Không có chỉ báo "Đã chốt 3/8" ngay trong nhóm. |
| K3 | m | Có thể chồng 3–4 banner (mở lại, máy chủ từ chối, chờ AI) trước khi tới nội dung chính. |
| K4 | m | Nhóm "Khớp AI" là các thẻ cao 88dp chỉ để xem, nên là danh sách gọn, có thể thu lại. |

### 3.5 Nhất quán chữ và giao diện

- Cùng một việc có nhiều tên: "Hoàn tất" / "Gửi khảo sát" / "Nộp báo cáo" / "Đã lưu báo cáo"; "Kỹ sư xác nhận nhãn" / "Xác nhận" / "Chốt" / "Đã xác nhận".
- Đổi theme đột ngột: danh sách sáng ↔ màn xem lại tối ↔ danh sách sáng, ngay giữa đêm.

---

## 4. Thiết kế đề xuất

### 4.1 Nguyên tắc

1. **Một việc, một chỗ.** Gán nhãn lúc chụp, chốt lệch AI ở màn kiểm tra. Màn chi tiết cột chỉ để xem và làm lại.
2. **Vòng chụp liên tục.** Từ màn nào cũng có đường ngắn nhất tới "cột tiếp theo".
3. **Bố cục 3 vùng cố định** cho mọi màn trong luồng: thanh tiêu đề (vị trí trong tuyến) · nội dung · thanh hành động dưới cùng (luôn có một nút chính bấm được).
4. **Một chip trạng thái chính mỗi dòng**, phần phụ (lux, đồng bộ) là icon nhỏ cố định chỗ.
5. Giữ token vNext, không gradient, chạm ≥ 48dp, chữ ≥ 14sp.

### 4.2 Bảng thuật ngữ thống nhất

| Khái niệm | Dùng | Bỏ |
|---|---|---|
| Kỹ sư gán khi chụp | **Nhãn lúc chụp** | — |
| Kỹ sư chốt khi lệch AI | **Chốt trạng thái** / nút **Chốt** | "Xác nhận nhãn", "Xác nhận" |
| Rời danh sách sang màn kiểm tra | **Kiểm tra & gửi** | "Hoàn tất" |
| Nút gửi cuối | **Gửi khảo sát** | "Nộp báo cáo" (trong luồng này) |
| Làm lại ảnh/video | **Chụp lại ảnh** / **Quay lại video** | "Chụp lại", "Quay lại" trơn |
| Không làm cột | **Bỏ qua cột** | — |

### 4.3 F09 — thẻ "Khảo sát tuyến"

```
┌ Khảo sát tuyến ───────────────────────────┐
│ 8/12 cột   ▓▓▓▓▓▓▓▓░░░░                   │
│ ☀ 5 Sáng   ○ 2 Tắt   ? 1 Không rõ · 1 bỏ qua│
│ [ Tiếp tục khảo sát → ]                   │
└───────────────────────────────────────────┘
```
Số liệu đọc từ cache Room của danh sách cột (dữ liệu thật, không suy đoán). Chưa bắt đầu thì chỉ hiện số cột của tuyến.

### 4.4 Danh sách cột

```
[←] Khảo sát cột đèn
    Tuyến ĐX-03 · WO-2001
──────────────────────────────────────────── (sticky)
 8/12 cột  ▓▓▓▓▓▓▓▓░░░░   2 chờ gửi · 1 lỗi
──────────────────────────────────────────────
┌──────────────────────────────────────────┐
│ ③  C-012            [☀ Sáng]     ☼ ⟳  ›│
│ ④  C-013            [▶ Tiếp theo]       ›│
│ ⑤  C-014            Chưa làm            ›│
└──────────────────────────────────────────┘
══════════════════════════════════════════════
 [ 📷 Chụp cột tiếp theo · C-013 ]  [Kiểm tra & gửi]
```
- Thanh tiến độ gọn 1 dòng, sticky; thẻ tổng quan lớn chỉ còn ở màn kiểm tra.
- Dòng: số thứ tự · mã cột · **1 chip chính** · cụm icon phụ cố định (lux ☼ khi có số đo, ⟳/⚠ đồng bộ) · chevron. Chạm dòng **luôn** mở "Chi tiết cột" (đã có dữ liệu) hoặc sheet chụp (chưa có).
- Chip "AI lệch" nhỏ khi AI đã trả kết quả khác nhãn lúc chụp, để kỹ sư biết sớm mà chưa phải chốt ngay.
- Bottom bar: nút chính = **Chụp cột tiếp theo** (mở thẳng camera theo cách chụp gần nhất); khi đủ cột thì **Kiểm tra & gửi** thành nút chính.

### 4.5 Sheet "Khảo sát cột"

```
 C-013 · Cột 4/12
 ┌────────────┐ ┌────────────┐
 │  📷        │ │  🎥        │     ← 2 ô lớn, ≥ 96dp
 │ Chụp ảnh   │ │ Quay video │
 └────────────┘ └────────────┘
 🖼  Chọn từ thư viện (không đo lux được) ›
 ─────────────────────────────
 ⏭  Bỏ qua cột này                        ›
```
"Chọn từ thư viện" mở sheet con chọn ảnh/video. Cột thiếu vị trí giữ nguyên banner hiện tại.

### 4.6 Màn xác nhận sau khi chụp/quay (thiết kế lại chi tiết — bổ sung 2026-12-03)

Áp dụng chung cho ảnh và video, chụp trực tiếp và chọn từ thư viện. Vẫn ép Night Field (đọc được ban đêm). Thay `PoleMediaPreviewScaffold` + `ObservationActions` + `LuxMeasureCard` trong bối cảnh này.

#### Vì sao màn hiện tại trông sơ sài

- Chỉ có 3 khối chồng nhau không có cấu trúc: một hàng chữ (✕ + mã cột), một tấm đen tràn viền, một cụm nút. Không có tầng nền, không có nhóm, không có điểm nhấn.
- Ảnh là tấm đen chữ nhật tràn hai mép, bo 0, nối thẳng xuống vùng nút. Ảnh dọc bị viền đen hai bên trông như lỗi hiển thị.
- Thẻ lux là một `Surface` đặt lửng giữa ảnh và nút, kiểu chữ/khoảng cách khác hẳn phần còn lại.
- "Đèn đang thế nào?" và "Chọn xong, ảnh được lưu ngay." là hai dòng chữ trơn cùng cỡ, không có thứ bậc.
- Hàng dưới trộn 3 kiểu nút (nút tô màu, nút viền "Không rõ", nút chữ "Chụp lại") cạnh nhau, không cân.
- Không có thông tin ngữ cảnh: đang ở cột mấy, ảnh hay video, từ camera hay thư viện, đã đo lux chưa.

#### Bố cục mới — 3 tầng

```
┌──────────────────────────────────────────────┐
│ ✕   CỘT 4/12 · TUYẾN ĐX-03       ↻ Chụp lại  │  ① Thanh trên (nền background)
│     C-013                                    │
│ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬░░░░░░░░░░░░░░░░░░░░░  │     tiến độ tuyến, 4dp
├──────────────────────────────────────────────┤
│  ╭────────────────────────────────────────╮  │
│  │                                        │  │  ② Sân khấu ảnh/video
│  │              ẢNH / VIDEO               │  │     lề 16dp, bo 16dp (large)
│  │                                        │  │     nền surfaceContainerLowest
│  │ [📷 Ảnh · 21:47]              [⤢]      │  │     chip phủ trên scrim
│  ╰────────────────────────────────────────╯  │
├══════════════════════════════════════════════┤
│ ╭ Bảng xác nhận (surfaceContainer, bo 24) ─╮ │  ③ Bảng xác nhận
│   (1) Đo lux · tuỳ chọn                      │
│       12,40 lux  ✓ Đã ghi 21:47     [Đo lại] │
│   ─────────────────────────────────────────  │
│   (2) Đèn đang thế nào?                      │
│   ┌──────────────────┐ ┌──────────────────┐  │
│   │       ☀          │ │       ○          │  │  ô 96dp, icon 32dp
│   │      Sáng        │ │       Tắt        │  │  titleLarge
│   └──────────────────┘ └──────────────────┘  │
│   ┌──────────────────────────────────────┐   │
│   │ ?  Không rõ                          │   │  56dp, viền outline
│   └──────────────────────────────────────┘   │
│   Chạm để lưu ngay · tự gửi khi có mạng      │  bodySmall
╰──────────────────────────────────────────────╯
```

**① Thanh trên**
- Dòng trên: `labelMedium` chữ hoa, `onSurfaceVariant`: "CỘT 4/12 · TUYẾN ĐX-03". Dòng dưới: mã cột `titleLarge`. Bỏ kiểu "Cột 3/12, C-012" một dòng.
- Trái: ✕ (Đóng, 48dp). Phải: nút chữ có icon **↻ Chụp lại** / **↻ Quay lại video** / **↻ Chọn ảnh khác** (thư viện). Đưa "làm lại" lên đây để bảng dưới chỉ còn việc chọn nhãn.
- Dưới cùng: thanh tiến độ tuyến 4dp (`primary` trên `surfaceContainerHighest`), cho biết đang ở đâu trong tuyến mà không cần chữ.

**② Sân khấu ảnh/video**
- Lề 16dp, bo `large` (16dp), nền `surfaceContainerLowest` thay cho đen tuyền tràn viền. Ảnh `Fit`, video dùng `PlayerView` như cũ.
- Chiếm phần còn lại sau bảng xác nhận, tối thiểu 200dp. Ảnh dọc đứng giữa khung, hai bên là nền tối dịu chứ không phải dải đen gắt.
- Chip phủ góc dưới trái, trên scrim mờ: `📷 Ảnh · 21:47` / `🎥 Video · 0:12` / `🖼 Từ thư viện`. Chỉ hiện dữ liệu có thật (loại media, giờ chụp, độ dài clip), **không** hiện độ chính xác GPS vì GPS chỉ lấy lúc lưu.
- Góc dưới phải (chỉ với ảnh): nút ⤢ xem toàn màn, phóng to để soi đèn có sáng không.
- Video sai độ dài/dung lượng: dải cảnh báo `errorContainer` nằm **trong** khung, ngay trên mép dưới ("Clip 2 giây — cần 3–30 giây"), thay cho dòng chữ đỏ lơ lửng.

**③ Bảng xác nhận**
- Nền `surfaceContainer`, bo trên `extraLarge` (24dp), lề trong 16dp. Đây là "tầng" tạo chiều sâu cho màn, tách rõ "xem" và "quyết định".
- Hai bước đánh số bằng vòng tròn 24dp (`primary` viền khi chưa xong, tô `primary` + dấu ✓ khi xong). Giữa hai bước là `outlineVariant` divider.

*Bước (1) Đo lux* — một hàng gọn, chỉ bung khi đang đo:

| Trạng thái | Hiển thị |
|---|---|
| Chưa ghép máy | "Chưa ghép máy đo" · nút chữ **Ghép nối** |
| Thiếu quyền / Bluetooth tắt / mất kết nối | 1 dòng lý do · nút chữ **Cấp quyền** / **Bật Bluetooth** / **Thử lại** |
| Đang kết nối | vòng quay 20dp · "Đang kết nối máy đo…" |
| Đang đo (Live) | bung ra: số `displaySmall` + "lux, số đo tương đối"; vòng tiến độ 12 mẫu quanh icon cảm biến; nút **Ghi nhận** bên phải (bật khi ổn định); 1 dòng hướng dẫn tư thế (R7) |
| Đã ghi | "12,40 lux · ✓ Đã ghi 21:47" · nút chữ **Đo lại** — vòng (1) chuyển ✓ |
| Kỹ sư chọn không đo | "Không đo" màu `onSurfaceVariant` · nút chữ **Đo** |
| Ảnh/video từ thư viện | thay cả bước (1) bằng ghi chú "Ảnh từ thư viện không đo lux được" + các cảnh báo vị trí/thời gian hiện có (`GalleryOriginNotices`), không đánh số bước |

Số > 200 lux vẫn có dòng nhắc "có thể đang đo ban ngày" (R5). Không bao giờ hiện "đạt/mờ" (R3).

*Bước (2) Đèn đang thế nào?*
- Tiêu đề `titleMedium`. Bỏ dòng "Chọn xong, ảnh được lưu ngay." ở trên, chuyển thành chú thích `bodySmall` ở đáy bảng: "Chạm để lưu ngay · tự gửi khi có mạng".
- **Sáng** và **Tắt**: hai ô ngang nhau cao 96dp, icon 32dp ở trên, nhãn `titleLarge` ở dưới, nền/chữ theo badge tài sản Night Field (`normal` `#123D34`/`#8CE3D1`, `out` `#4A1717`/`#FF9A9A`), viền 2dp cùng màu chữ, bo `medium`.
- **Không rõ**: một hàng ngang toàn chiều rộng cao 56dp, viền `outline`, nền trong suốt. Vẫn dễ chạm nhưng rõ là lựa chọn phụ.
- Font scale lớn (≥ 1,3): hai ô Sáng/Tắt giữ cạnh nhau, chữ được xuống dòng, không cắt.

#### Hành vi

- **Đang lưu:** ô vừa chọn hiện vòng quay + "Đang lưu…", các ô khác mờ (alpha 0,38), nút ✕ và ↻ khoá. Rung nhẹ khi chạm như hiện tại.
- **Lưu xong:** ô được chọn hiện ✓ khoảng 400ms rồi quay về danh sách cột, snackbar **"Đã lưu C-013 · Chụp C-014"** (hành động mở camera cột kế tiếp; không có cột kế thì chỉ "Đã lưu C-013").
- **Chưa ghi lux mà đã chọn nhãn** (đang Live hoặc đang kết nối): hộp thoại "Chưa ghi nhận số lux" — **Lưu không kèm số đo** / **Đo tiếp**. Không chặn lưu (R1). Các trạng thái khác (chưa ghép, không đo, thư viện) không hỏi.
- **Không lấy được vị trí / lưu lỗi:** giữ 2 hộp thoại hiện có (`LuxConfirmDialog`), chỉ sửa chữ cho khớp thuật ngữ.
- **Màn nhỏ (cao < 700dp):** bảng xác nhận ưu tiên giữ đủ bước (2); bước (1) khi Live thu về 1 hàng (số + nút Ghi nhận), sân khấu co tới tối thiểu 200dp.

#### Component

| Mới / sửa | Vai trò |
|---|---|
| `CaptureReviewTopBar` (mới) | overline + mã cột + ✕ + nút làm lại + thanh tiến độ tuyến |
| `CaptureMediaStage` (mới) | khung bo góc, chip phủ, nút toàn màn, dải cảnh báo trong khung |
| `CaptureStep` (mới) | vòng số/✓ + tiêu đề + nội dung bước |
| `LuxStepRow` (sửa từ `LuxMeasureCard`, thêm chế độ gọn) | bước (1); `LuxMeasureCard` cũ không còn nơi dùng thì xoá |
| `ObservationChoiceTile` (thay `ObservationButton`) | ô Sáng/Tắt 96dp và hàng Không rõ 56dp, có trạng thái đang lưu/đã lưu |
| `PoleMediaPreviewScaffold` | dựng lại theo 3 tầng; `PoleMediaPreviewFrame` (dùng ở chỗ khác) giữ nguyên API |

Chỉ đọc token qua `MaterialTheme.*` và `LuxTheme.*`/`badgeColors()`, không `Color(0x…)` trong màn. Không gradient.

### 4.7 Chi tiết cột (thay màn "Kết quả AI")

- Tiêu đề "Chi tiết cột" + "Cột 4/12 · C-013".
- Khối 1: ảnh/video. Khối 2: so sánh 2 cột **Nhãn lúc chụp | AI** (+ độ tin cậy), lux, trạng thái gửi, quyết định của Quản lý nếu có.
- Hành động: **Chụp lại ảnh / Quay lại video** (chính) · **Hủy kết quả** (chữ đỏ, xác nhận).
- Bỏ `ReviewCard` ở đây (xem Q1). Thông tin kỹ thuật thu vào "Chi tiết kỹ thuật" gập lại.

### 4.8 Kiểm tra trước khi gửi

```
[←] Kiểm tra trước khi gửi
 Tổng quan: 12 cột · 5 Sáng · 4 Tắt · 1 Không rõ · 2 bỏ qua
 ⚠ Lưu ý (gộp 1 khối): 1 cột máy chủ chưa nhận · 2 cột chờ AI
 Cần chốt · đã chốt 2/5
 ┌ C-012  [ảnh]  Lúc chụp: Sáng │ AI: Tắt 87% ┐
 │ [ ☀ Sáng ] [ ○ Tắt ]   + Thêm ghi chú     │
 │ [Chụp lại ảnh]              [ Chốt ]      │
 └────────────────────────────────────────────┘
 ▸ Khớp AI · 5 cột (thu gọn, mở ra là danh sách 1 dòng/cột)
══════════════════════════════════════════════
 Còn 3 cột cần chốt
 [ Gửi khảo sát ]
```
- Ghi chú ẩn sau "+ Thêm ghi chú".
- Chốt xong thì thẻ thu về 1 dòng "Đã chốt: Tắt · Đổi" và tự cuộn tới thẻ chưa chốt kế tiếp.
- Banner gộp thành một khối "Lưu ý".

---

## 5. Điểm cần chủ dự án chốt trước khi code

Chủ dự án đồng ý hướng thiết kế (2026-12-03). Q1 và Q2 lấy theo đề xuất; Q3 và Q4: không làm. **Đã chốt hết.**

- **Q1 — Bỏ xác nhận nhãn ở màn Kết quả AI, chỉ chốt ở màn kiểm tra?** → **Có** (theo đề xuất). Đổi hành vi: kỹ sư không gửi `PATCH …/review` từ màn chi tiết cột nữa. Cột đã chốt sẵn từ trước vẫn giữ.
- **Q2 — Sau khi lưu một cột:** → **(a)** về danh sách + snackbar "Chụp cột kế" (theo đề xuất). Không tự mở camera vì dễ chụp nhầm cột khi đứng chưa đúng chỗ.
- **Q3 — Ép Night Field cho cả luồng khảo sát?** → **Không.** Danh sách cột và màn kiểm tra giữ theo hệ thống; chỉ màn xác nhận sau khi chụp/quay ép tối như hiện tại.
- **Q4 — Bộ lọc chip trên danh sách cột?** → **Không.** Chỉ dùng nút "Chụp cột tiếp theo".

---

## 6. Kế hoạch triển khai

Mỗi giai đoạn một PR vào `dev`, chia commit ≤ 400 dòng, dừng sau mỗi bước để duyệt. Không đổi Repository/Room, chỉ UI và ViewModel.

| GĐ | Nội dung | File chính | Ước lượng | Test cần sửa |
|---|---|---|---|---|
| P0 | Thuật ngữ (mục 4.2), sửa "Quay lại" → "Quay lại video", tiêu đề 2 dòng | `ObservationCapture`, `SurveyConfirmationCard`, `PoleMediaPreviewFrame`, `PoleListScreen` | ~120 dòng | `PoleListScreenTest`, test theo chữ |
| P1 | Danh sách cột: tiến độ sticky, dòng 1 chip + icon phụ, chạm dòng thống nhất, bottom bar "Chụp cột tiếp theo" | `PoleListScreen`, `PoleListOverview`, `PoleListUiState` (thêm `nextPole`, cờ AI lệch) | ~350 dòng, 2 commit | `PoleListScreenTest`, `PoleListViewModelTest` |
| P2 | Sheet chọn cách làm + sheet lý do bỏ qua | `PoleListScreen` (ReportMethodSheet), `ObservationCapture` | ~150 dòng | `PoleListScreenTest` |
| P3 | Màn xác nhận sau khi chụp/quay theo mục 4.6: (a) thanh trên + sân khấu, (b) bảng xác nhận + ô nhãn, (c) bước lux gọn + hộp thoại chưa ghi lux + snackbar cột kế | `PoleMediaPreviewFrame`, `ObservationCapture`, `LuxMeasureCard`, `PolePhotoCaptureScreen`, `PoleVideoCaptureScreen`, `PoleListScreen` (snackbar) | ~500 dòng, 3 commit (a/b/c) | test Compose cho ô nhãn + bước lux, ViewModel test lux, kiểm tra tay trên máy (màn nhỏ, font 1,3, video sai độ dài) |
| P4 | Màn kiểm tra: khối Lưu ý, ghi chú gập, thu thẻ đã chốt, tự cuộn, Khớp AI gọn | `PoleSurveySummaryScreen`, `SurveyConfirmationCard` | ~300 dòng | test màn kiểm tra |
| P5 | Chi tiết cột (thay Kết quả AI) — phụ thuộc Q1 | `PolePhotoResultScreen` (901 dòng, tách file) | ~400+ dòng, 2–3 commit | `PolePhotoResultBottomSheetTest` |
| P6 | F09 thẻ tiến độ tuyến | `SurveySection`, `WorkOrderDetailViewModel` (đọc cache cột) | ~150 dòng | `WorkOrderDetailScreenTest` |

Thứ tự đề xuất: P0 → P1 → P2 → P3 → P4 → P5 → P6 (P0–P2 không phụ thuộc câu hỏi nào, làm được ngay).

Kiểm tra cuối mỗi GĐ: `./gradlew ktlintCheck`, unit test liên quan (hỏi trước khi chạy cả bộ), kiểm tra tay trên máy thật (SM-A075F) cả Light và Night Field, font scale 1.3.
