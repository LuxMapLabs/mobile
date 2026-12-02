# Pole Survey AI Confirmation — Design Spec

**Date:** 2026-12-03
**Status:** Business flow approved by the user in chat (2026-12-03); technical design below awaiting review

## 1. Background and confirmed decisions

The per-pole survey (`feature/survey/ui/polephoto/`, `task_kind = survey`) uploads one photo or one short video per pole. The engineer labels it at capture; the server AI returns `cv_state` = `on` / `off` / `inconclusive` (or `ai_status = unavailable`). On "Gửi khảo sát", mobile sends one `PATCH /work-orders/{id}/pole-photos/{photo_id}/review` per pole with `final_cv_state`, then `POST /work-orders/{id}/complete`.

Review of the code on `dev` @ `5c60d420` found that the "Kiểm tra trước khi gửi" screen does not decide anything:
- `final_cv_state` is the label picked at capture (`RealPolePhotoRepository` copies `engineerObservation` into `draftFinalCvState` when it is `on`/`off`).
- "Xác nhận" only sets `local_pole_photo.aiComparisonAcknowledged`. It is not required, not sent, and not in the report note.
- The status can only be changed by retaking the photo.
- An "unsure" pole sends no review at all, so the server keeps `final_cv_state = null`.

Confirmed with the user (2026-12-03):
- **D1 — Capture label (revised 2026-12-03):** **Sáng** / **Tắt** / **Không rõ** stay at capture. A "Không rõ" pole must be settled to Sáng or Tắt on the summary screen before sending, so the server always receives `on`/`off`. Rationale: forcing a guess at the pole would record a guess as a field observation (bad RQ1 ground truth), and a guess that happens to match the AI would never be looked at again.
- **D2 — Confirm on the card:** the engineer can switch a pole between Sáng and Tắt directly on its card on the summary screen, without retaking.
- **D3 — Mandatory:** every pole in the "Cần đối chiếu" group must be confirmed before "Gửi khảo sát" is enabled.
- **D4 — Groups (approved proposal):** only poles that disagree with the AI need confirmation; poles whose AI result is still pending do not block sending (offline-first).
- **D5 — Note:** when the confirmed status differs from the AI, mobile writes the required `review_note` itself; the engineer may add text but is not forced to type.
- **D6 — After sending:** no new prompts. An AI result that arrives after sending is checked by the Manager on the Web.
- **D7 — Revised after the first device test (2026-12-03):**
  - After "Gửi", one dialog with fixed wording ("Đã lưu báo cáo") is shown, whatever the sync state. A dialog that switched from "đang chờ gửi" to "đã nộp" about half a second later, as sync finished, read as two dialogs. The live send state stays on the pole list bottom bar and on F09.
  - "Khớp AI" poles are shown as read-only cards with their photo or video, not as a folded list of codes.
  - A video card shows a frame: the clip's first frame while the file is still on the phone (platform `MediaMetadataRetriever`, no new library), otherwise the server frame `GET /work-orders/{id}/pole-photos/{photo_id}/thumbnail` (the frame the AI judged). `UploadPoleVideoSyncHandler` deletes the local clip after a successful upload, so by the check screen it is usually gone.
  - Only "Cần đối chiếu" video cards play: tapping the frame (with ▶) opens a full-screen ExoPlayer (`media3`, already a dependency) on the local file, or on the server `video_url` with the bearer token. Nothing is downloaded until tapped. Offline or on error the player says it needs a connection; the pole can still be confirmed. "Khớp AI" video cards show the frame with a "Video" label and do not play.
  - `video.video_url` from the `PUT .../pole-videos/{client_op_id}` response is stored in Room at upload. Before this it was only stored after "Gửi" (from the review response), so the check screen had no address to play.

## 2. Backend contract (unchanged, confirmed from source earlier)

`PATCH /api/v1/work-orders/{id}/pole-photos/{photo_id}/review`, body `{final_cv_state: "on"|"off", review_note?}`. `review_note` is required when `final_cv_state != cv_state`, including when `cv_state` is `null` or `inconclusive` → otherwise `400`. Sending the same value again is a no-op. A photo that already has a Manager `decision` → `409 POLE_PHOTO_ALREADY_DECIDED`. No backend change is needed.

## 3. Business flow

1. **At the pole:** take one photo or one short video → pick **Sáng**, **Tắt** or **Không rõ** (required) → optional lux → save. Or skip the pole with a reason. Upload and AI run in the background.
2. **Pole list:** "Hoàn tất" opens when every pole has labelled media or a skip reason (unchanged).
3. **Kiểm tra trước khi gửi:** every labelled pole falls into exactly one group. The group is decided by the **capture label** (`engineerObservation`), never by the confirmed status, so a pole stays in its group after the engineer flips it:

| Group | Rule | Engineer action |
|---|---|---|
| **Cần đối chiếu** | AI result is known and (`cv_state` ≠ capture label, or `cv_state` is `inconclusive`, or `ai_status = unavailable`); **or** the capture label is `unsure`, whatever the AI state (AI result known or still pending) | Pick Sáng/Tắt on the card (preselected: the capture label, nothing for `unsure`) → **Xác nhận**. Required |
| **Khớp AI** | AI result is known and `cv_state` = capture label | None. Counted as confirmed. Shown as a count, expandable |
| **Chờ AI** | Upload not done or AI not finished, and the label is `on`/`off` | None. Does not block sending |

   "Gửi khảo sát" is enabled only when every pole in "Cần đối chiếu" is confirmed. "Chụp lại" stays on each card; a retake creates a new media row, so the pole starts again from step 1.
4. **Send:** offline-first as today. Each pole sends `final_cv_state` = its confirmed status (or its capture label for "Khớp AI" / "Chờ AI").
5. **After sending:** the screen is locked. A Manager return reopens the order (existing mechanism).

### Data rules

- Keep three values per media row and never overwrite the first: capture label (`engineerObservation`), AI (`cvState`), confirmed status (`draftFinalCvState`, later `finalCvState` from the server). This is the RQ1 audit trail.
- A confirmation belongs to one media row. Changing the selection on a card after confirming clears the confirmation until "Xác nhận" is pressed again.
- Mobile never classifies "dim"; the server does it from lux.

## 4. Technical design

### 4.1 Capture (D1)
- No change: `ObservationCapture.kt` keeps Sáng / Tắt / Không rõ, and the overview keeps its three counts.

### 4.2 State (`PoleListUiState.kt`)
- Replace `AiMismatch` / `aiMismatches` / `aiAgreementCount` / `awaitingAiCount` with one grouping function, `PoleListRowState.reviewGroup(): SurveyReviewGroup?` (`NEEDS_CONFIRMATION`, `MATCHES_AI`, `AWAITING_AI`; `null` for skipped poles and poles whose upload was rejected), and a per-row `confirmedStatus: Observation?` (the `draftFinalCvState` or `finalCvState` of the latest media, when `isAiComparisonAcknowledged`).
- `Success.canComplete` additionally requires every `NEEDS_CONFIRMATION` row to have `confirmedStatus != null`.
- `PoleListRowState` gets `draftFinalCvState` and `finalCvState` from `PoleSyncInfo` so the card shows the current selection.

### 4.3 Repository and DAO
- `PolePhotoRepository.confirmStatus(workOrderId, localMediaId, status: String, note: String?)` replaces `acknowledgeAiComparison`. One `@Transaction` DAO method sets `draftFinalCvState = status`, `draftReviewNote = note`, `aiComparisonAcknowledged = 1`, with the same "latest unskipped media of the pole" guard used today. No Room migration: the columns already exist (v40).
- `PolePhotoRepository.clearConfirmation(workOrderId, localMediaId)` sets `aiComparisonAcknowledged = 0` and restores `draftFinalCvState` to the capture label (`on`/`off`, or `null` for `unsure`).
- Capture keeps copying `on`/`off` into `draftFinalCvState` (unchanged), so "Khớp AI" and "Chờ AI" poles still send their label.

### 4.4 Review note (D5)
`SubmitPolePhotoReviewSyncHandler.observationNote` becomes:
- `draftReviewNote` if the engineer typed one, else
- if `aiComparisonAcknowledged` and `final_cv_state != cv_state`: `"Kỹ sư đã xem lại ảnh và chốt trạng thái ở bước kiểm tra trước khi gửi."` (true whether or not the AI result was known when the engineer confirmed)
- else if `final_cv_state != cv_state` (AI finished after the label, "Chờ AI" pole): the existing `"Kỹ sư quan sát trực tiếp tại cột, chọn trước khi có kết quả AI."`
- else `null`.
The engineer's optional text is appended after the generated sentence, so the required note is never empty.

### 4.5 Summary screen (`PoleSurveySummaryScreen.kt`)
- Section **"Cần đối chiếu · N cột"**: one card per pole with media preview (first frame for a video, D7), the capture label, the AI label and confidence (or "AI chưa có kết quả"), a Sáng/Tắt segmented choice (preselected: current status), an optional note field, "Chụp lại", and "Xác nhận". A confirmed card shows a "Đã xác nhận: Sáng/Tắt" badge and keeps the choice editable until sending.
- Section **"Khớp AI · N cột"**: one read-only card per pole (media preview, capture label, AI label). No confirm action (D7).
- Banner **"Chờ AI · N cột"**: unchanged wording; does not block.
- Bottom bar: "Gửi khảo sát" disabled with the hint "Còn N cột cần xác nhận" while any `NEEDS_CONFIRMATION` row is unconfirmed.
- `PoleListViewModel.onConfirmAiComparison` becomes `onConfirmStatus(localMediaId, status, note)`; add `onChangeStatus(localMediaId)` → `clearConfirmation`.

### 4.6 Report note (`SurveyReportNote.kt`)
- Counts: unchanged ("sáng N, tắt N, không rõ N", counted on the capture label).
- New line: "Chốt lại ở bước kiểm tra N cột: POLE-x (Tắt → Sáng), POLE-y (Không rõ → Tắt); …" for rows where the confirmed status differs from the capture label (every `unsure` row is listed).
- New line: "Chưa đối chiếu AI N cột: POLE-x, …" for `AWAITING_AI` rows at send time.
- Drop the existing "Không rõ N cột: …" line: those poles now appear in the "Chốt lại" line with their settled status. Other lines unchanged.

### 4.7 Out of scope
- Inspection/repair evidence, `pole_gps_update`, lux.
- Prompting the engineer after sending when a late AI result disagrees (D6).
- Any backend change.

## 5. Error handling

- Confirm/clear are local Room writes; a failure shows the existing snackbar "Chưa lưu được xác nhận. Vui lòng thử lại." and leaves the card unconfirmed.
- A review rejected with `400` (missing note) cannot happen with 4.4; if it does, the existing path marks the report `failed` and "Mở lại" applies.
- `409 POLE_PHOTO_ALREADY_DECIDED`: existing handling, unchanged.

## 6. Testing

- Unit: `reviewGroup` for every combination (label on/off/unsure × AI on/off/inconclusive/unavailable/pending × skipped/rejected); `canComplete` with unconfirmed rows; `observationNote` branches; `surveyReportNote` new lines; `PoleListViewModel` confirm/change.
- DAO (device): `confirmStatus` / `clearConfirmation` respect the latest-unskipped guard.
- Compose UI (device): an `unsure` pole with the AI still pending is listed under "Cần đối chiếu" and blocks sending until settled; summary card switch + confirm enables "Gửi khảo sát"; "Khớp AI" expands; "Chờ AI" does not block.
- Manual on SM-A075F: a route with one mismatch flipped to the AI's label, one kept, and one "Không rõ" settled → server `final_cv_state` matches the confirmed values for all three; report note lists the flip and the settled one.
