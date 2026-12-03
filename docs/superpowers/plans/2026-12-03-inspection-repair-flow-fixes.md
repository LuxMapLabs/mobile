# Inspection and Repair Flow Fixes Implementation Plan

> **For agentic workers** — Use `superpowers:executing-plans` to implement task by task. Track steps with the checkboxes below.

**Trạng thái (03/12/2026)** — Đã triển khai trên nhánh `fix/inspection-repair-flow` và kiểm chứng thực tế hai phiếu WO-0114, WO-0115. Xem kết quả và giới hạn kiểm chứng cuối tài liệu. Các checklist bên dưới giữ lại trình tự kế hoạch ban đầu, không phải danh sách xác nhận mọi ca đã chạy.

**Goal** — Kỹ sư nộp và nộp lại phiếu kiểm tra, sửa chữa đúng hợp đồng backend, dùng được ảnh đã gửi từ thiết bị khác và biết rõ báo cáo đã tới máy chủ hay đang chờ gửi.

**Architecture** — Tiếp tục dùng ViewModel, repository, Room và hàng đợi hiện có. Bổ sung đọc metadata bằng chứng từ API hiện hữu, lưu vào `local_offline_snapshot`. Mọi quyết định mở lại bản nộp có xung đột cần đối chiếu trạng thái máy chủ và giữ bản báo cáo cục bộ để người dùng xem lại.

**Tech Stack** — Kotlin, Compose, Hilt, Retrofit, kotlinx.serialization, Room, WorkManager, JUnit, MockK, Turbine.

**Spec** — Các quyết định và tiêu chí nghiệm thu trong tài liệu này, cùng `../luxmap_backend/docs/contract-drift.md` mục BE-24, FR-2a và `../luxmap_backend/docs/IOT-FEEDER-REPAIR.md`. Đối chiếu với `WorkOrderService.Act`, `WorkOrderRules` và `WorkOrderEvidenceService` của backend khi bắt đầu triển khai.

## Global Constraints

- Ghi báo cáo, ảnh mới và thao tác hàng đợi vào Room theo transaction trước khi đồng bộ.
- Ghi chú hoàn tất sau khi trim có ít nhất 10 ký tự cho cả inspection và repair.
- Inspection cần kết quả cho toàn bộ sự cố liên kết, gồm `fault_present`, `fault_absent`, `inconclusive`. Phiếu không có sự cố liên kết gửi thiếu trường `fault_outcomes`, theo hành vi backend.
- Ảnh observation của inspection là tùy chọn theo BE-24. Ảnh after của repair là bắt buộc và có thể đã nằm trên máy chủ.
- Giữ các ảnh inspection mà người dùng đã chọn trong chuỗi phụ thuộc đồng bộ trước complete, vì server chỉ nhận upload mới khi phiếu còn in_progress.
- Xung đột 409 phải được đối chiếu. Mở lại một bản nộp cần giữ nội dung báo cáo và bằng chứng để người dùng xử lý.
- Dùng semantic tokens vNext, Kotlin bốn khoảng trắng, tối đa 120 ký tự mỗi dòng.
- Dùng dependency hiện có. Phạm vi triển khai là mobile và các API backend hiện hữu.
- Kiểm tra checkout và diff khi triển khai. Tạo nhánh sửa từ dev theo quy tắc repo khi cần, giữ các thay đổi đang làm của người dùng.
- Mỗi bước triển khai trình bày thay đổi để chủ dự án đọc và xác nhận theo CLAUDE.md. Mỗi commit tối đa 400 dòng thêm và xóa, chia nhỏ task khi vượt giới hạn.

## Review Focus

1. Phiếu bị trả bổ sung nhiều vòng, cùng nội dung ghi chú, trong khi màn chi tiết vẫn mở. Task 1 phải kiểm tra vòng trả mới và snapshot cũ.
2. Đổi thiết bị, mất mạng giữa các trang evidence hoặc đổi tài khoản trong lúc request đang chạy. Task 3 phải giữ cache đã xác thực và bỏ kết quả của session cũ.
3. Server đã nhận complete nhưng client mất phản hồi, hoặc Quản lý đã verify/return trước lần retry. Task 5 phải đối chiếu đúng bản báo cáo trước khi thay trạng thái local.
4. Worker đang chạy trong lúc người dùng mở lại báo cáo. Task 5 phải kiểm tra clientOpId và trạng thái ngay trong transaction.
5. Bản ghi, payload và cache tạo trước thay đổi vẫn đọc được. Tasks 1, 3, 4, 5 phải có ca dữ liệu thiếu field mới và cache chưa có.

## Thiết kế đề xuất

Chọn sửa trên các repository và hàng đợi hiện tại. Metadata evidence trên server được đọc qua GET evidence và lưu snapshot. Cách này cho phép dùng ảnh đã gửi từ máy khác, hỗ trợ offline và giữ API triển khai hiện có.

Các lựa chọn đã cân nhắc gồm yêu cầu chụp ảnh mới ở mọi máy, hoặc thêm API backend trả số ảnh ngay trong chi tiết phiếu. Cách đầu tiếp tục gây thao tác thừa. Cách sau tạo phụ thuộc triển khai backend trong khi GET evidence đã cung cấp dữ liệu cần thiết.

Quyết định do người lập kế hoạch đề xuất, cần chủ dự án duyệt cùng kế hoạch

- Theo BE-24, bỏ điều kiện bắt buộc ảnh kiểm tra trên mobile.
- Ảnh after đã xác nhận từ server được tính cho điều kiện hoàn tất sửa chữa. Ảnh của vòng trước vẫn có giá trị theo quy tắc backend hiện tại.
- Giai đoạn sửa này hiển thị số ảnh đã có trên server và các ảnh đang giữ trên máy. Đây là đủ thông tin để giải thích điều kiện hoàn tất và tránh bắt chụp lại.
- Mở lại xung đột bằng thao tác đối chiếu và xác nhận của kỹ sư. Phiếu đã đóng, đổi người được giao hoặc chứa báo cáo khác trên server hiển thị kết quả đối chiếu để kỹ sư xử lý cùng Quản lý.

## Task 1 — Cho phép nộp lại sau khi Quản lý trả bổ sung

**Files**

- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailViewModel.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderCta.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/WorkOrderDetail.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/RealWorkOrderDetailRepository.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/RealWorkOrderCompletionRepository.kt` khi cần truy xuất vòng nộp
- Test `app/src/test/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailViewModelTest.kt`
- Test `app/src/test/java/com/luxmap/feature/workorder/ui/detail/WorkOrderClosedStateTest.kt`

**Interfaces** — Giữ `start()`, `submit()`, `onPullRefresh()` và chữ ký public của repository. Bổ sung `updatedAt: String? = null` và `isStale: Boolean = false` vào domain `WorkOrderDetail`, ánh xạ timestamp từ DTO và đặt isStale khi đọc cache. Các caller cũ nhận giá trị mặc định.

- [ ] Viết regression test cho chuỗi submit → local synced → server done → manager return → refresh ngay trong cùng ViewModel. Assert form sửa được, `justSubmitted` được reset và nộp lại tạo đúng một bản nộp mới.
- [ ] Thêm test cho vòng trả thứ hai dùng cùng reviewNote, snapshot in_progress cũ, worker còn pending, draft đang gõ và dữ liệu cũ thiếu updatedAt. Snapshot cũ hoặc pending phải giữ khóa bản nộp đang gửi.
- [ ] Chạy test mục tiêu, xác nhận lỗi cờ `justSubmitted` tái hiện.
- [ ] Khi nhận kết quả mạng mới xác nhận phiếu đã trả, reset cờ phiên nộp và cho phép `prepareEvidenceRework` chuẩn bị vòng mới. Dùng trạng thái local synced, quyền complete, trạng thái in_progress và mốc `baselineUpdatedAt`/`postStarted` đã lưu trong payload để phân biệt snapshot trước lần nộp. Nếu dữ liệu cũ thiếu mốc thời gian thì tải lại chi tiết sau khi xác nhận bản nộp đã synced trước khi mở form.
- [ ] Giữ draft đang sửa. Khi mở lại lần đầu, dùng báo cáo local trước đó hoặc report server và inspection outcomes để điền nội dung, chỉ khởi tạo khi người dùng chưa sửa. Form chỉ hiện kết quả cho các fault còn thuộc phiếu.
- [ ] Chạy lại tests và test instrumentation đang có cho trạng thái returned. Kết quả mong đợi là pass và người dùng nộp lại được ngay trong màn đang mở.

**Commit dự kiến** — `fix(workorder): restore editing after a returned report`

## Task 2 — Đồng nhất điều kiện nộp kiểm tra với BE-24

**Files**

- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailUiState.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderCta.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailScreen.kt`
- Test `app/src/test/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailViewModelTest.kt`
- Test `app/src/test/java/com/luxmap/feature/workorder/data/RealWorkOrderCompletionRepositoryTest.kt`
- Test `app/src/androidTest/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailScreenTest.kt`

**Interfaces** — `Success.canSubmit(): Boolean` dùng note hợp lệ và đủ outcomes cho inspection. Ảnh observation tiếp tục đi qua `stageEvidenceCompletion(completion, "observation")` khi được thêm.

- [ ] Đổi test hiện đang yêu cầu ảnh kiểm tra thành ca không ảnh vẫn nộp được khi note đủ 10 ký tự và có đủ outcomes.
- [ ] Kiểm tra thiếu note, thiếu outcome, ba giá trị outcome, phiếu không có fault và ảnh observation tùy chọn đã chọn nhưng chưa upload xong.
- [ ] Chạy tests để thấy điều kiện ảnh hiện tại chặn ca hợp lệ.
- [ ] Sửa validation và hint, đánh dấu ảnh kiểm tra là tùy chọn, giữ luồng chụp ảnh hiện có. Hint cho biết thiếu ghi chú hoặc thiếu kết quả tương ứng.
- [ ] Kiểm tra complete không ảnh tạo queue đúng. Khi có ảnh, complete vẫn đợi upload thành công.
- [ ] Chạy lại tests unit và UI mục tiêu, xác nhận repair vẫn yêu cầu ảnh after.

**Commit dự kiến** — `fix(workorder): make inspection evidence optional`

## Task 3 — Đọc và cache bằng chứng đã có trên server

**Files**

- Modify `app/src/main/java/com/luxmap/core/network/WorkOrdersApi.kt`
- Create `app/src/main/java/com/luxmap/feature/workorder/data/WorkOrderEvidenceRepository.kt`
- Create `app/src/main/java/com/luxmap/feature/workorder/data/RealWorkOrderEvidenceRepository.kt`
- Modify `app/src/main/java/com/luxmap/core/offline/OfflineSnapshotDao.kt`
- Modify `app/src/main/java/com/luxmap/di/RepositoryModule.kt`
- Create `app/src/test/java/com/luxmap/feature/workorder/data/RealWorkOrderEvidenceRepositoryTest.kt`

**Interfaces**

- Retrofit `suspend fun evidence(id: String, page: Int = 1, pageSize: Int = 100): PagedResultDto<EvidenceItemDto>` dùng GET `api/v1/work-orders/{id}/evidence` và query `page`, `page_size`.
- Repository `suspend fun cached(workOrderId: String): List<EvidenceItemDto>` và `suspend fun refresh(workOrderId: String): List<EvidenceItemDto>`.
- Repository `suspend fun invalidate(workOrderId: String)` xóa metadata đã bị server phủ nhận. DAO thêm `suspend fun remove(key: String)`.
- Snapshot key `work_order_evidence:<ownerUserId>:<workOrderId>`, dùng envelope serialization có `items` với default emptyList. Dùng session guard hiện có trong `RealHistoryRepository` làm mẫu.

- [ ] Viết tests cho nhiều trang, danh sách rỗng, lỗi ở trang giữa, cache cũ chưa có, mất mạng, 403/404, logout và đổi session giữa request.
- [ ] Chạy test mới, xác nhận thiếu implementation.
- [ ] Tải đủ trang và chỉ thay cache sau khi hoàn thành. Loại trùng theo evidenceId. Kiểm tra đúng user/session trước khi ghi và trả dữ liệu.
- [ ] IO lỗi giữ cache hợp lệ của chính user. 403/404 loại cache của phiếu và báo lỗi truy cập. Hủy coroutine phải được truyền lên.
- [ ] Bind Hilt và chạy tests cùng compileLocalDebugKotlin. Backend endpoint và DTO hiện có đáp ứng yêu cầu, schema Room vẫn dùng bảng snapshot.

**Commit dự kiến** — `feat(workorder): cache server evidence metadata`

## Task 4 — Tính ảnh server vào điều kiện hoàn tất sửa chữa

**Files**

- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailUiState.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailViewModel.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderCta.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailScreen.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/RealWorkOrderCompletionRepository.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/dao/WorkOrderCompletionDao.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/sync/CompleteWorkOrderSyncHandler.kt`
- Test các file `WorkOrderDetailViewModelTest`, `RealWorkOrderCompletionRepositoryTest`, `CompleteWorkOrderSyncHandlerTest`, `WorkOrderCompletionDaoTest`, `WorkOrderDetailScreenTest` ở package tương ứng.

**Interfaces** — Thêm `serverAfterEvidenceCount: Int = 0` vào Success. Repository completion tự đọc metadata cache Task 3 khi stage. DAO mở rộng `stageEvidenceCompletion(completion, kind, hasServerAfterEvidence: Boolean = false): Boolean`, giữ kiểm tra ảnh after ngay tại transaction. Giá trị này chỉ được suy ra từ cache đúng user và phiếu.

- [ ] Viết ca repair chỉ có ảnh after trên server và note hợp lệ vẫn nộp được, có cả local/server, có before nhưng thiếu after, cache chưa có và cache đang tải lỗi.
- [ ] Chạy test và xác nhận ca server-only đang bị chặn.
- [ ] Tải cache khi mở màn và refresh evidence khi có mạng. UI hiển thị `Máy chủ đã có N ảnh sau sửa chữa`; local thumbnails tiếp tục phản ánh ảnh trên máy. Yêu cầu ảnh được đáp ứng bởi ảnh after hợp lệ ở ít nhất một trong hai nguồn.
- [ ] Stage chỉ tạo upload operation cho ảnh local. Với server-only, complete được queue trực tiếp sau start dependency nếu có. Room kiểm tra đồng thời bằng chứng local và cờ server đã xác nhận.
- [ ] Nếu complete trả AFTER_EVIDENCE_REQUIRED dù các dependency đã hoàn tất, vô hiệu hóa metadata server, chuyển sang trạng thái cần bổ sung ảnh và dùng recovery ở Task 5. Thêm regression test để tránh retry tới giới hạn với cùng bằng chứng không còn hợp lệ.
- [ ] Chạy tests unit/DAO/UI, gồm mở lại app offline sau khi đã cache và fixture payload tạo trước thay đổi.

**Commit dự kiến** — Chia phần nối UI và phần stage/sync thành hai commit nếu tổng diff vượt 400 dòng.

## Task 5 — Phân biệt chờ gửi và đã gửi, bổ sung xử lý conflict

**Files**

- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderCta.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderMessages.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailScreen.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/WorkOrderDetailViewModel.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/ui/detail/CompletionRecovery.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/WorkOrderCompletionRepository.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/RealWorkOrderCompletionRepository.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/dao/WorkOrderCompletionDao.kt`
- Modify `app/src/main/java/com/luxmap/feature/workorder/data/sync/CompleteWorkOrderSyncHandler.kt` nếu cần dùng chung so sánh báo cáo
- Modify `app/src/main/java/com/luxmap/core/ui/components/LuxOverlays.kt` bằng tham số từ caller, kiểm tra các caller hiện có.
- Test `WorkOrderMessagesTest`, `WorkOrderDetailViewModelTest`, `RealWorkOrderCompletionRepositoryTest`, `CompleteWorkOrderSyncHandlerTest`, `CompletionRecoveryTest`, `WorkOrderDetailScreenTest` ở package tương ứng.

**Interfaces** — Bổ sung action `RECONCILE` vào CompletionRecovery. Repository thêm `suspend fun reconcileEvidenceSubmission(workOrderId: String): EvidenceReconciliation`, kết quả gồm `Accepted`, `CanReopen(clientOpId: String)`, `NeedsPhotoReplacement(clientOpId: String)`, `Blocked`, `Unavailable`. Mở draft bằng `suspend fun reopenConflictedEvidenceSubmission(workOrderId: String, checkedClientOpId: String): Boolean`, kiểm tra mạng lại và chuyển trạng thái trong transaction.

Ảnh conflict được bỏ khỏi lần nộp mới bằng `suspend fun supersedeConflictedEvidence(workOrderId: String, clientOpId: String): Boolean` trong repository. DAO chỉ đổi `uploadStatus` thành `superseded` khi operation upload tương ứng còn conflict và bản nộp đã được mở về draft. Giữ file và operation cũ để đối chiếu. Danh sách dùng để validation và stage loại các ảnh superseded, còn UI có thể hiển thị ở phần bằng chứng cũ. Trạng thái này dùng cột chuỗi hiện có, dữ liệu cũ giữ nguyên giá trị khi đọc.

- [ ] Viết tests cho matrix pending online/offline, synced, failed, conflict và phiếu remote done/verified/cancelled/returned. Thêm UI assertion cho badge, CTA và hộp thoại.
- [ ] Viết recovery tests cho POST mất phản hồi nhưng server đã nhận đúng báo cáo, server giữ báo cáo khác, trả bổ sung, đổi người được giao, IO lỗi và worker đổi trạng thái giữa GET với transaction.
- [ ] Hiển thị đồng nhất `Báo cáo đang chờ gửi`, `Đã gửi báo cáo`, `Báo cáo chưa gửi được`, `Báo cáo có xung đột`. Chỉ báo chờ Quản lý duyệt khi remote done hoặc bản nộp đã synced. Hộp thoại ngay sau lưu local dùng `Đã lưu báo cáo` và giải thích tự gửi khi có mạng.
- [ ] Conflict hiện `Tải lại và đối chiếu`. Nếu server đã có cùng báo cáo, xác nhận synced. So sánh note, materials và toàn bộ fault outcomes theo faultId cho inspection. Retry với phản hồi POST bị mất phải dùng cùng phép so sánh để tránh nhận nhầm bản báo cáo khác.
- [ ] Nếu phiếu còn in_progress và người dùng còn quyền complete, hiện xác nhận mở lại bản local. Tải lại remote khi xác nhận, rồi CAS theo workOrderId, clientOpId và trạng thái conflict trong transaction. Giữ note, materials, outcomes và ảnh để sửa. Lần nộp mới có clientOpId mới.
- [ ] Nếu ảnh có IDEMPOTENCY_CONFLICT, đưa người dùng tới thao tác thay ảnh được chỉ rõ. Sau xác nhận, gọi supersedeConflictedEvidence rồi mở luồng chụp hiện có với UUID mới. DAO stage, hasInspectionPhoto, repairRequirements và canSubmit phải loại ảnh superseded. Query observeEvidenceList cần ưu tiên trạng thái superseded đã lưu trước trạng thái queue cũ. Nếu người dùng hủy chụp, bản draft và ảnh cũ vẫn xem được, repair tiếp tục yêu cầu ảnh after hợp lệ. Thêm test khởi động lại app sau bước supersede.
- [ ] Nếu server đã đóng phiếu, mất quyền hoặc giữ báo cáo khác, hiện kết quả đối chiếu và nội dung local để người dùng mang trao đổi với Quản lý. Khi offline, cho xem bản local và yêu cầu kết nối để đối chiếu.
- [ ] Chạy unit/DAO/UI tests. Kiểm tra thao tác nộp lặp, hủy coroutine và khởi động lại app giữa các bước recovery.

**Commit dự kiến** — Hai phần có thể review riêng gồm wording/status và conflict recovery. Chia tiếp theo transaction/UI nếu vượt 400 dòng.

## Task 6 — Kiểm chứng hai luồng qua entry point thật

- [ ] Chạy `./gradlew.bat ktlintCheck testLocalDebugUnitTest assembleServerDebug`. Mong đợi BUILD SUCCESSFUL, test failure = 0.
- [ ] Chạy instrumentation mục tiêu qua `connectedLocalDebugAndroidTest` cho package workorder trên emulator hoặc thiết bị test đã có dữ liệu phù hợp. Thu ảnh chụp các trạng thái UI thay đổi để review.
- [ ] Trên backend local, chạy các tests chọn lọc `Repair_propagation_and_inspection_outcomes_and_release`, `A_verified_inspection_confirms_present_faults_and_follows_up_into_a_repair_on_one_case`, `A_repair_needs_an_after_photo_before_it_can_be_completed`, `IotInspectionLifecycleTests`, `IotFeederRepairTests`. Dùng build output dưới `luxmap_backend/artifacts/` để fixture tìm được LuxMap.slnx và tránh file của API đang chạy. Fixture cần Docker, lệnh python3 trỏ Python thật và PYTHONIOENCODING=utf-8 trên Windows, như lần đối chiếu trước đã kiểm chứng.
- [ ] Dùng môi trường và tài khoản test để chạy Android → backend. Kiểm tra không ảnh, repair có ảnh after, start offline → chụp → nộp → có mạng, server-only evidence trên máy thứ hai, manager return trong màn đang mở, return lần hai, POST mất phản hồi và conflict khác báo cáo.
- [ ] Kiểm tra sửa mạch vẫn yêu cầu kết nối, start được gửi trước /repair, và server đóng khoảng sửa khi complete thành công. Ghi rõ kết quả nào từ test tự động, kết quả nào đã thao tác thực tế.
- [ ] Đọc lại diff, xác nhận từng finding có test hoặc bằng chứng thao tác. Chỉ đánh dấu hoàn tất các ca đã kiểm chứng.

## Thứ tự và bàn giao

Triển khai Task 1 → 2 → 3 → 4 → 5 → 6. Task 3 cung cấp cache cho Task 4. Task 5 dùng các trạng thái và metadata đã nối từ trước.

Kế hoạch đã được chủ dự án duyệt và triển khai trực tiếp trong phiên, theo từng bước có xác nhận theo CLAUDE.md. Chủ dự án yêu cầu hỏi trước khi chạy test; tiếp tục áp dụng yêu cầu này cho các lần chạy tiếp theo.

## Kết quả kiểm chứng ngày 03/12/2026

### Kiểm chứng tự động đã thực hiện

- Rà soát trước commit phát hiện refresh có thể nhận phiếu trả về trước khi trạng thái local thành synced, làm mất mốc so sánh và giữ khóa nộp. Đã giữ snapshot tại lần nộp và đánh giá lại khi completion thay đổi, bổ sung regression cho pending → synced. Sau sửa, unit test localDebug đạt 960/960 và ktlintCheck đạt. Test mới đã được bổ sung import và chỉnh thứ tự import sau lỗi compile/style ở các lần đầu. Nhóm instrumentation 108 ca bên dưới được chạy trước sửa race này; chưa chạy lại instrumentation sau đó.
- Lần chạy tổng hợp mới nhất sau khi người dùng cho phép chạy test: `ktlintCheck testLocalDebugUnitTest` đạt; 959/959 unit test thuộc 130 suite, không lỗi và không bỏ qua. Lần đầu dừng ở compile vì ba fake OfflineSnapshotDao chưa có `remove`; đã bổ sung thao tác xóa key cho fake trong RealHomeRepositoryTest, RealFeederRepairRepositoryTest, RealWorkOrderDetailRepositoryTest rồi chạy lại thành công.
- Lần instrumentation mới nhất trên Samsung SM-A075F / Android 16: 108/108 đạt, không lỗi và không bỏ qua, gồm CompletionRecoveryTest, WorkOrderCompletionDaoTest, PoleGpsSubmissionTest, WorkOrderDetailScreenTest và FeederRepairSectionTest. Đây là nhóm mục tiêu, không phải toàn bộ instrumentation của repo.
- Bộ unit test workorder: 337/337 đạt ở lần chạy đã báo cáo trước đó; `ktlintCheck` đạt.
- Nhóm instrumentation Room/Compose liên quan: 98/98 đạt ở lần chạy đã báo cáo trước đó.
- Sau thay đổi câu chữ thông báo sửa chữa: 13/13 unit test FeederRepairViewModel và 8/8 instrumentation FeederRepairSection đạt. Một lỗi vòng đời Compose ban đầu đã đạt khi chạy lại cùng code.
- Sau bổ sung ghi chú kiểm tra ở chế độ chỉ đọc: 62/62 WorkOrderDetailScreenTest đạt; `ktlintCheck` đạt. Assertion mới đã được sửa để kiểm tra đúng khả năng chỉnh sửa thay vì trùng nhãn hướng dẫn.
- Đã build thành công serverDebug trước hai thay đổi cuối về câu chữ và ghi chú chỉ đọc. APK localDebug dùng kiểm chứng thực tế đã có cả hai thay đổi này; chưa xác nhận lại serverDebug sau đó.
- Các số liệu trên thuộc các lần chạy riêng, không cộng thành số test duy nhất. Lần tổng hợp mới nhất đã chạy toàn bộ unit test localDebug; instrumentation chỉ chạy nhóm mục tiêu được liệt kê.

### Kiểm tra — WO-0114

Thiết bị Samsung SM-A075F, Android 16; app localDebug kết nối backend local qua ADB reverse. Người dùng thao tác yêu cầu làm lại và nghiệm thu trên phía Quản lý.

- Bắt đầu phiếu, nhập đủ ba kết quả `fault_present`, `fault_absent`, `inconclusive` và ghi chú; không thêm ảnh.
- Đóng/mở app vẫn giữ bản nháp và kết quả đã chọn. Nộp không ảnh thành công, backend chuyển `done`.
- Quản lý yêu cầu làm lại khi màn chi tiết còn mở: tải lại mở được biểu mẫu, giữ nội dung cũ và cho sửa ghi chú.
- Mô phỏng backend không truy cập được bằng cách đóng app, gỡ ADB reverse rồi mở lại: lưu báo cáo hiển thị đang chờ gửi; backend vẫn giữ bản cũ. Nối lại và tải lại: backend nhận bản mới, vẫn không có ảnh.
- Quản lý nghiệm thu: backend `verified`, app hiển thị Đã nghiệm thu, phiếu xuất hiện trong Lịch sử → Kiểm tra và khóa nộp/chỉnh sửa.
- Phát hiện ghi chú kiểm tra không hiện ở chế độ chỉ đọc; đã sửa, chạy regression UI và kiểm chứng lại trên phiếu thật.

### Sửa chữa — WO-0115

Cùng thiết bị và môi trường; người dùng tự tạo lệnh, chụp ảnh test, yêu cầu làm lại và nghiệm thu.

- Bắt đầu lệnh thành công. Báo bắt đầu sửa chữa tự xác định mạch FDR-015 qua cột đèn dù fault không có feeder_id.
- Backend ghi khoảng sửa từ `2026-12-03T07:59:14.145268Z`, trạng thái mạch `repairing`. Đây là thông báo sửa chữa, không phải lệnh điều khiển phần cứng.
- Chọn Chưa xong trong xác nhận kết thúc: khoảng sửa vẫn mở. Xác nhận Báo sửa xong: khoảng sửa đóng tại `2026-12-03T08:00:13.255624Z`, app hiển thị Đã sửa xong.
- Thiếu ảnh after thì chưa hoàn thành được. Sau khi chụp một ảnh, nộp thành công: EVD-0055 được upload trước complete, backend `done` và app chờ Quản lý duyệt.
- Quản lý yêu cầu bổ sung ghi chú: tải lại ngay trong màn đang mở cho sửa báo cáo và hiển thị Máy chủ đã có 1 ảnh sau sửa chữa.
- Gửi lại ghi chú mới, không chụp ảnh mới: backend nhận bản mới tại `2026-12-03T08:11:42.967525Z`, vẫn chỉ một ảnh EVD-0055, thời gian upload không đổi.
- Sau nghiệm thu: backend `verified`, closed_at `2026-12-03T08:13:17.638763Z`; app hiển thị Đã nghiệm thu và ghi chú duyệt, khóa trường báo cáo, không còn nút nộp.
- Home không còn phiếu; Lịch sử → Sửa chữa hiển thị WO-0115 với ngày duyệt 03/12/2026. Mở lại từ lịch sử đúng trạng thái đã nghiệm thu.

### Giới hạn và phần chưa kiểm chứng thực tế

- Lần đầu chỉ gỡ ADB reverse chưa cắt kết nối HTTP đang mở, nên không tính là bằng chứng offline. Kết quả offline ở trên là lần đã đóng app và xác nhận cổng không kết nối được.
- Home có thể giữ snapshot cũ nếu chưa tải lại sau yêu cầu làm lại. Đã tải lại Home trước khi kiểm chứng mở phiếu trả về từ cache; chưa thay đổi cơ chế snapshot Home trong phạm vi này.
- Gửi lại WO-0115 có cả metadata ảnh máy chủ và bản local đã đồng bộ. Chưa thử trên thiết bị thứ hai chỉ có metadata máy chủ; trường hợp chỉ có ảnh máy chủ có kiểm tra tự động nhưng chưa có bằng chứng E2E riêng.
- Chưa chủ động tạo xung đột thật với backend hoặc làm mất phản hồi POST trong E2E; không coi các kịch bản đó đã được xác nhận bằng thao tác thực tế.
- WO-0115 đã đóng thông báo sửa chữa trước khi nộp, nên không dùng phiếu này để kết luận complete tự đóng khoảng sửa đã được kiểm chứng E2E.
- Đóng gói trên nhánh `fix/inspection-repair-flow`, chia các phần hợp lý thành commit không quá 400 dòng theo CLAUDE.md; tên nhánh/commit không chứa Agent theo yêu cầu người dùng. Tài liệu khảo sát có sẵn và thư mục `.kotlin/` không thuộc phạm vi đóng gói này.

Bằng chứng JSON/ảnh kiểm chứng được lưu cục bộ dưới `.gradle/inspection-e2e/` và `.gradle/repair-e2e/` (được ignore, không đưa vào Git). Không đưa thông tin đăng nhập hoặc token vào tài liệu.
