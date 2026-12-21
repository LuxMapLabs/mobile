package com.luxmap.feature.workorder.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.feature.survey.data.PoleListItem
import com.luxmap.feature.survey.ui.polephoto.SurveyProgress
import com.luxmap.feature.workorder.data.WorkOrderDetail
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.WorkOrderPoleLocation
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderCompletionEntity
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.polegps.data.AttachmentStatus
import com.luxmap.feature.workorder.polegps.data.CorridorCheck
import com.luxmap.feature.workorder.polegps.data.MeasurementSource
import com.luxmap.feature.workorder.polegps.data.ObservedLampState
import com.luxmap.feature.workorder.polegps.data.PoleGpsAttachment
import com.luxmap.feature.workorder.polegps.data.PoleMeasurement
import com.luxmap.feature.workorder.polegps.data.PoleReference
import com.luxmap.feature.workorder.ui.detail.sections.POLE_GPS_REPORT_OVERVIEW_TAG
import com.luxmap.feature.workorder.ui.detail.sections.poleGpsRowTag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

private fun repairDetail(
    woStatus: String = "in_progress",
    allowedActions: List<String> = emptyList(),
) = WorkOrderDetail(
    workOrderId = "WO-1042",
    title = "Sửa đèn tuyến A",
    woStatus = woStatus,
    taskKind = "repair",
    dueDate = "2026-10-10",
    scheduledDate = null,
    note = null,
    allowedActions = allowedActions,
    faults =
        listOf(
            WorkOrderFaultDetail(
                faultId = "FAULT-1",
                poleId = "POLE-0047",
                lat = 10.97,
                lng = 106.49,
                faultType = "lamp_out",
                faultStatus = "confirmed",
                severity = "high",
                inspectionOutcome = "fault_present",
            ),
        ),
)

private fun inspectionPhoto(workOrderId: String) =
    LocalWorkOrderEvidenceEntity(
        clientOpId = "inspection-photo",
        workOrderId = workOrderId,
        kind = "observation",
        filePath = "/data/inspection.jpg",
        capturedAt = Instant.parse("2026-10-06T10:00:00Z"),
        lat = 10.0,
        lng = 106.0,
        uploadStatus = "draft",
    )

private fun inspectionDetail(faults: List<WorkOrderFaultDetail>) =
    repairDetail(allowedActions = listOf("complete")).copy(taskKind = "inspection", faults = faults)

private fun poleGpsDetail(
    allowedActions: List<String> = listOf("complete"),
    poleIds: List<String> = listOf("P-1", "P-2"),
) = repairDetail(
    allowedActions = allowedActions,
).copy(taskKind = "pole_gps_update", faults = emptyList(), poleIds = poleIds)

private fun fault(
    id: String,
    poleId: String,
) = WorkOrderFaultDetail(
    faultId = id,
    poleId = poleId,
    lat = 10.0,
    lng = 106.0,
    faultType = "lamp_out",
    faultStatus = "confirmed",
    severity = "high",
    inspectionOutcome = null,
)

private fun electricalFault() =
    WorkOrderFaultDetail(
        faultId = "FAULT-E",
        poleId = null,
        lat = 10.0,
        lng = 106.0,
        faultType = "current_anomaly",
        faultStatus = "detected",
        severity = "high",
        inspectionOutcome = null,
        iotAnomalyCode = "current_drop",
    )

class WorkOrderDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val inSheet = hasAnyAncestor(hasTestTag(SUBMIT_SHEET_TAG))

    private fun realPhoto(name: String): String =
        File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "$name.jpg")
            .apply { writeBytes(byteArrayOf(1)) }
            .absolutePath

    private fun setContent(
        uiState: WorkOrderDetailUiState,
        onStart: () -> Unit = {},
        onNavigateFault: (Double, Double) -> Unit = { _, _ -> },
        onReportNoteChanged: (String) -> Unit = {},
        onFaultOutcomeSelected: (String, String) -> Unit = { _, _ -> },
        onFaultDiagnosisSelected: (String, String) -> Unit = { _, _ -> },
        onSubmit: () -> Unit = {},
        submitEvents: Flow<ReportSubmitEvent> = emptyFlow(),
        onOpenMap: (String, Double?, Double?, Boolean) -> Unit = { _, _, _, _ -> },
        onCaptureEvidence: () -> Unit = {},
        onCaptureBeforeEvidence: () -> Unit = {},
        onCaptureEvidenceForPole: (String) -> Unit = {},
        onRemoveEvidence: (String) -> Unit = {},
        onRecoverEvidence: (Boolean) -> Unit = {},
        onOpenPdf: (String) -> Unit = {},
        onMeasurePole: (String) -> Unit = {},
        onRetryAttachment: (String) -> Unit = {},
        onRetry: () -> Unit = {},
        onBack: () -> Unit = {},
        onOpenSurvey: (String) -> Unit = {},
        onPullRefresh: () -> Unit = {},
        surveyProgress: SurveyProgress? = null,
        compact: Boolean = false,
        initialTaskKind: String? = null,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides if (compact) Density(density.density, 1.3f) else density,
            ) {
                Box(if (compact) Modifier.size(320.dp, 568.dp) else Modifier.fillMaxSize()) {
                    LuxMapTheme {
                        WorkOrderDetailScreen(
                            uiState = uiState,
                            initialTaskKind = initialTaskKind,
                            onBack = onBack,
                            onRetry = onRetry,
                            onOpenSurvey = onOpenSurvey,
                            surveyProgress = surveyProgress,
                            onStart = onStart,
                            onNavigateFault = onNavigateFault,
                            onReportNoteChanged = onReportNoteChanged,
                            onFaultOutcomeSelected = onFaultOutcomeSelected,
                            onFaultDiagnosisSelected = onFaultDiagnosisSelected,
                            onSubmit = onSubmit,
                            submitEvents = submitEvents,
                            onOpenMap = onOpenMap,
                            onCaptureEvidence = onCaptureEvidence,
                            onCaptureBeforeEvidence = onCaptureBeforeEvidence,
                            onCaptureEvidenceForPole = onCaptureEvidenceForPole,
                            onRemoveEvidence = onRemoveEvidence,
                            onRecoverEvidence = onRecoverEvidence,
                            onOpenPdf = onOpenPdf,
                            onMeasurePole = onMeasurePole,
                            onRetryAttachment = onRetryAttachment,
                            onPullRefresh = onPullRefresh,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun local_save_event_shows_submitted_dialog_until_acknowledged() {
        val events = MutableSharedFlow<ReportSubmitEvent>(extraBufferCapacity = 1)
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()), submitEvents = events)
        composeRule.runOnIdle { events.tryEmit(ReportSubmitEvent.SavedLocally) }
        composeRule.onNodeWithTag("submitted_dialog").assertExists()
        composeRule.onNodeWithText("Đã lưu báo cáo").assertExists()
        composeRule.onNodeWithText("Ứng dụng sẽ tự gửi cho Quản lý, kể cả khi đang mất mạng.").assertExists()
        composeRule.onNodeWithText("Nộp báo cáo thành công", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("submitted_dialog_confirm").performClick()
        composeRule.onNodeWithTag("submitted_dialog").assertDoesNotExist()
    }

    @Test
    fun local_save_failure_does_not_show_submitted_dialog() {
        val events = MutableSharedFlow<ReportSubmitEvent>(extraBufferCapacity = 1)
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()), submitEvents = events)
        composeRule.runOnIdle { events.tryEmit(ReportSubmitEvent.Failed("disk full")) }
        composeRule.onNodeWithTag("submitted_dialog").assertDoesNotExist()
    }

    @Test
    fun local_save_failure_shows_the_reason() {
        val events = MutableSharedFlow<ReportSubmitEvent>(extraBufferCapacity = 1)
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()), submitEvents = events)
        composeRule.runOnIdle { events.tryEmit(ReportSubmitEvent.Failed("disk full")) }
        composeRule.onNodeWithText("Không lưu được báo cáo: disk full").assertExists()
    }

    @Test
    fun a_persisted_draft_shows_a_discreet_local_hint() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail(), hasDraft = true))
        composeRule.onNodeWithText("Đã lưu nháp trên máy").assertExists()
    }

    @Test
    fun loading_state_shows_progress_indicator() {
        setContent(uiState = WorkOrderDetailUiState.Loading)
        composeRule.onNodeWithTag("work_order_detail_loading").assertExists()
    }

    @Test
    fun loading_an_order_opened_from_its_card_already_names_its_kind_in_the_bar() {
        setContent(uiState = WorkOrderDetailUiState.Loading, initialTaskKind = "maintenance")
        composeRule.onNodeWithText("Lệnh bảo dưỡng").assertExists()
        composeRule.onNodeWithText("Chi tiết lệnh").assertDoesNotExist()
    }

    @Test
    fun the_summary_names_the_kind_in_its_overline_without_a_multi_step_tracker() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()))
        composeRule.onNode(hasText("Sửa chữa") and hasAnyAncestor(hasTestTag("work_order_summary"))).assertExists()
        composeRule.onNodeWithText("Giai đoạn hiện tại").assertDoesNotExist()
        listOf("Khảo sát", "Duyệt #1", "Kiểm tra", "Duyệt #2").forEach { label ->
            composeRule.onNodeWithText(label).assertDoesNotExist()
        }
    }

    @Test
    fun an_overdue_due_date_shows_the_date_and_a_separate_overdue_line() {
        val detail = repairDetail().copy(dueDate = LocalDate.now().minusDays(2).toString())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Quá hạn 2 ngày").assertExists()
    }

    @Test
    fun a_cancelled_work_order_shows_its_status_but_no_current_stage() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail(woStatus = "cancelled")))
        composeRule.onNodeWithText("Đã hủy").assertExists()
        composeRule.onNodeWithText("Giai đoạn hiện tại", substring = true).assertDoesNotExist()
    }

    @Test
    fun no_order_shows_materials_fields() {
        val detail =
            repairDetail(
                allowedActions = listOf("complete"),
            ).copy(taskKind = "maintenance", faults = emptyList())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithContentDescription("Vật tư đã dùng").assertDoesNotExist()
        composeRule.onNodeWithText("Vật tư, thiết bị cần mang").assertDoesNotExist()
    }

    @Test
    fun a_review_note_shows_the_maintenance_engineers_request() {
        val detail = repairDetail().copy(reviewNote = "Chụp thêm ảnh góc rộng")
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Quản lý yêu cầu bổ sung").assertExists()
        composeRule.onNodeWithText("Chụp thêm ảnh góc rộng").assertExists()
    }

    @Test
    fun only_the_most_urgent_message_is_a_banner_and_the_rest_go_to_the_notes_card() {
        val yesterday = LocalDate.now().minusDays(1).toString()
        val detail =
            repairDetail(allowedActions = listOf("complete"))
                .copy(scheduledDate = yesterday, reviewNote = "Bổ sung ảnh", note = "Ưu tiên trước mưa")
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Đã quá lịch").assertExists()
        composeRule.onNodeWithText("Ghi chú & lịch sử").assertExists()
        composeRule.onNodeWithText("Quản lý yêu cầu bổ sung").assertExists()
        composeRule.onNodeWithText("Ghi chú giao việc").assertExists()
        composeRule.onNodeWithText("Ưu tiên trước mưa").assertExists()
    }

    @Test
    fun plain_notes_start_collapsed_behind_a_summary_line() {
        val detail = repairDetail(woStatus = "verified").copy(note = "Ưu tiên trước mưa")
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Ghi chú & lịch sử").assertExists()
        composeRule.onNodeWithText("Ưu tiên trước mưa").assertDoesNotExist()
        composeRule.onNodeWithText("Ghi chú & lịch sử").performScrollTo().performClick()
        composeRule.onNodeWithText("Ưu tiên trước mưa").assertExists()
    }

    @Test
    fun a_late_report_warns_but_keeps_the_form_open() {
        val yesterday = LocalDate.now().minusDays(1).toString()
        val detail = repairDetail(allowedActions = listOf("complete")).copy(scheduledDate = yesterday)
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Đã khoá do quá hạn").assertDoesNotExist()
        composeRule.onNodeWithText(
            "Bạn vẫn làm và nộp báo cáo được. Quản lý sẽ thấy lệnh này trễ lịch.",
        ).assertExists()
    }

    @Test
    fun a_passed_schedule_is_flagged_but_stays_workable_even_when_the_due_date_is_later() {
        val yesterday = LocalDate.now().minusDays(1).toString()
        val later = LocalDate.now().plusDays(4).toString()
        val detail =
            repairDetail(allowedActions = listOf("complete")).copy(scheduledDate = yesterday, dueDate = later)
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Đã quá lịch").assertExists()
        composeRule.onNodeWithText("Đã qua lịch").assertExists()
        composeRule.onNodeWithText("vẫn làm và nộp báo cáo được", substring = true).assertExists()
        composeRule.onNodeWithText("Quá hạn nộp báo cáo").assertDoesNotExist()
    }

    @Test
    fun an_open_form_does_not_flag_the_schedule_row() {
        val today = LocalDate.now().toString()
        val detail =
            repairDetail(allowedActions = listOf("complete"))
                .copy(scheduledDate = today, dueDate = LocalDate.now().minusDays(3).toString())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Quá hạn 3 ngày").assertExists()
        composeRule.onNodeWithText("Đã qua lịch").assertDoesNotExist()
    }

    @Test
    fun the_title_comes_before_the_status_badge_in_the_summary() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()))
        val title = composeRule.onNodeWithText("Sửa đèn tuyến A").fetchSemanticsNode()
        val badge = composeRule.onNodeWithText("Đang thực hiện").fetchSemanticsNode()
        assertTrue(title.boundsInRoot.top < badge.boundsInRoot.top)
    }

    @Test
    fun the_offline_banner_shows_alongside_the_business_banner() {
        val detail = repairDetail(woStatus = "assigned").copy(cancellationRequestStatus = "pending")
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail, isOnline = false))
        composeRule.onNodeWithText("Đang ngoại tuyến").assertExists()
        composeRule.onNodeWithText("Đã gửi yêu cầu hủy").assertExists()
    }

    @Test
    fun no_text_on_the_screen_mentions_manager_or_an_internal_review_gate() {
        val detail =
            repairDetail(woStatus = "done").copy(
                allowedActions = emptyList(),
                reviewNote = "Đạt",
                note = "Giao việc",
            )
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Manager", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("cổng", substring = true).assertDoesNotExist()
    }

    // Client-only lock (not enforced server-side - allowed_actions still has "start" while
    // pending, see WorkOrderRules.cs), per explicit user decision 2026-11-11 overriding the
    // earlier "pending does not lock start" rule (CLAUDE.md WO-CANCEL-REQUEST, 2026-10-29): a
    // Manager rejecting the request after the schedule window closes leaves the work order
    // genuinely stuck, an accepted tradeoff for this change.
    @Test
    fun a_pending_cancellation_locks_the_start_button_and_hints_why() {
        val detail =
            repairDetail(woStatus = "assigned", allowedActions = listOf("start"))
                .copy(cancellationRequestStatus = "pending")
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Đã gửi yêu cầu hủy").assertExists()
        composeRule.onNodeWithText("Đang chờ duyệt yêu cầu hủy").assertExists()
        composeRule.onNodeWithText("Bắt đầu").assertIsNotEnabled()
    }

    @Test
    fun cancel_request_lives_in_the_top_bar_menu_and_opens_the_reason_sheet() {
        val detail = repairDetail(woStatus = "assigned", allowedActions = listOf("start", "request_cancellation"))
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Bắt đầu").assertIsEnabled()
        composeRule.onNodeWithText("Yêu cầu hủy").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Tùy chọn lệnh").performClick()
        composeRule.onNodeWithText("Yêu cầu hủy").performClick()
        composeRule.onNodeWithText("Yêu cầu hủy lệnh").assertExists()
    }

    @Test
    fun a_start_error_is_shown_once_right_above_the_button() {
        val detail = repairDetail(woStatus = "assigned", allowedActions = listOf("start"))
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(detail = detail, startError = "Mất kết nối. Vui lòng thử lại."),
        )
        composeRule.onAllNodesWithText("Mất kết nối. Vui lòng thử lại.").assertCountEquals(1)
    }

    @Test
    fun confirming_the_submit_sheet_submits_the_report() {
        var submitted = 0
        val faults = listOf(fault("FAULT-1", "POLE-0047"))
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = inspectionDetail(faults),
                    faultOutcomes = mapOf("FAULT-1" to "fault_present"),
                    reportNote = "Đèn tắt hẳn, chóa bị nứt",
                    localEvidence = listOf(inspectionPhoto(inspectionDetail(faults).workOrderId)),
                ),
            onSubmit = { submitted++ },
        )
        composeRule.onNodeWithText("Nộp báo cáo kiểm tra").performClick()
        composeRule.onNodeWithText("Nộp báo cáo?").assertExists()
        composeRule.onNodeWithText("Nộp báo cáo").performClick()
        assertEquals(1, submitted)
        composeRule.onNodeWithText("Nộp báo cáo thành công", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Đã lưu báo cáo trên máy", substring = true).assertDoesNotExist()
    }

    @Test
    fun dismissing_the_submit_sheet_does_not_submit() {
        var submitted = 0
        val faults = listOf(fault("FAULT-1", "POLE-0047"))
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = inspectionDetail(faults),
                    faultOutcomes = mapOf("FAULT-1" to "fault_present"),
                    reportNote = "Đèn tắt hẳn, chóa bị nứt",
                    localEvidence = listOf(inspectionPhoto(inspectionDetail(faults).workOrderId)),
                ),
            onSubmit = { submitted++ },
        )
        composeRule.onNodeWithText("Nộp báo cáo kiểm tra").performClick()
        composeRule.onNodeWithText("Kiểm tra lại").performClick()
        composeRule.onNodeWithText("Nộp báo cáo?").assertDoesNotExist()
        assertEquals(0, submitted)
    }

    @Test
    fun a_done_work_order_with_no_allowed_actions_shows_the_submitted_message_and_no_action() {
        val detail = repairDetail(woStatus = "done").copy(allowedActions = emptyList())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Đã gửi báo cáo chờ Quản lý duyệt").assertExists()
        composeRule.onNodeWithText("Hoàn thành sửa chữa").assertDoesNotExist()
    }

    @Test
    fun repair_faults_do_not_show_location_or_navigation() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()))
        composeRule.onNodeWithContentDescription("Điều hướng").assertDoesNotExist()
        composeRule.onNodeWithText("Tọa độ", substring = true).assertDoesNotExist()
    }

    @Test
    fun fault_rows_have_no_severity_badge() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()))
        composeRule.onNodeWithText("POLE-0047", substring = true).assertExists()
        composeRule.onNodeWithText("Cao").assertDoesNotExist()
    }

    @Test
    fun a_fault_without_coordinates_shows_no_location_note_and_no_severity_badge() {
        val noLocation = repairDetail().faults.single().copy(lat = 0.0, lng = 0.0)
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail().copy(faults = listOf(noLocation))))
        composeRule.onNodeWithText("POLE-0047", substring = true).assertExists()
        composeRule.onNodeWithText("Chưa có tọa độ").assertDoesNotExist()
        composeRule.onNodeWithText("Cao").assertDoesNotExist()
    }

    @Test
    fun empty_state_shows_the_no_work_order_message_and_a_way_back() {
        var backed = false
        setContent(uiState = WorkOrderDetailUiState.Empty, onBack = { backed = true })
        composeRule.onNodeWithText("Không tìm thấy lệnh này", substring = true).assertExists()
        composeRule.onAllNodesWithText("Quay lại").onFirst().performClick()
        assertTrue(backed)
    }

    @Test
    fun error_state_offers_retry_and_hides_the_raw_exception_message() {
        var retries = 0
        setContent(
            uiState = WorkOrderDetailUiState.Error("java.net.SocketTimeoutException: timeout"),
            onRetry = { retries++ },
        )
        composeRule.onNodeWithText("Không tải được dữ liệu", substring = true).assertExists()
        composeRule.onNodeWithText("SocketTimeoutException", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Thử lại").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun a_network_error_says_saved_data_is_safe() {
        setContent(uiState = WorkOrderDetailUiState.Error("timeout", isNetworkError = true))
        composeRule.onNodeWithText("Không có kết nối mạng", substring = true).assertExists()
        composeRule.onNodeWithText("vẫn an toàn", substring = true).assertExists()
    }

    @Test
    fun the_top_bar_keeps_the_same_back_button_while_loading_and_when_loaded() {
        setContent(uiState = WorkOrderDetailUiState.Loading)
        composeRule.onNodeWithText("Chi tiết lệnh").assertExists()
        composeRule.onNodeWithContentDescription("Quay lại").assertExists()
    }

    @Test
    fun the_top_bar_shows_only_the_kind_and_the_card_holds_title_and_full_code() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail()))
        composeRule.onNodeWithText("Lệnh sửa chữa").assertExists()
        composeRule.onNodeWithText("Sửa chữa WO-1042").assertDoesNotExist()
        composeRule.onNodeWithText("Sửa đèn tuyến A").assertExists()
        composeRule.onNodeWithText("WO-1042").assertExists()
        composeRule.onNodeWithText("Sửa chữa · WO-1042").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Quay lại").assertExists()
    }

    @Test
    fun server_after_evidence_allows_completion_without_another_local_photo() {
        val state =
            WorkOrderDetailUiState.Success(
                detail = repairDetail(allowedActions = listOf("complete")),
                reportNote = "Đã sửa chữa và kiểm tra đèn",
                serverAfterEvidenceCount = 2,
                serverAfterPoleIds = setOf("POLE-0047"),
                fixtureDeclarations =
                    listOf(
                        com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration(
                            "POLE-0047",
                            com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction.REPAIRED_IN_PLACE,
                        ),
                    ),
            )
        setContent(uiState = state)

        composeRule.onNodeWithText("Máy chủ đã có", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Hoàn thành sửa chữa").assertIsEnabled()
    }

    @Test
    fun a_repair_offers_an_optional_before_photo_above_the_after_photo() {
        var before = 0
        var after = 0
        val detail = repairDetail(allowedActions = listOf("complete")).copy(faults = emptyList())
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = detail),
            onCaptureEvidence = { after++ },
            onCaptureBeforeEvidence = { before++ },
        )
        composeRule.onNodeWithContentDescription("Ảnh trước sửa chữa").performScrollTo().assertExists()
        composeRule.onAllNodesWithText("Thêm ảnh")[0].performScrollTo().performClick()
        assertEquals(1, before)
        assertEquals(0, after)
    }

    @Test
    fun a_repair_with_complete_allowed_shows_the_add_tile_and_the_unmet_requirement() {
        var captured = 0
        val detail = repairDetail(allowedActions = listOf("complete")).copy(faults = emptyList())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail), onCaptureEvidence = { captured++ })
        composeRule.onNodeWithContentDescription("Ảnh sau sửa chữa, bắt buộc").assertExists()
        composeRule.onNodeWithText("Có ít nhất 1 ảnh sau sửa chữa").assertDoesNotExist()
        composeRule.onAllNodesWithText("Thêm ảnh sau sửa chữa").onFirst().assertExists()
        composeRule.onNodeWithText("Cần có ít nhất 1 ảnh sau sửa chữa").assertExists()
        composeRule.onAllNodesWithText("Thêm ảnh")[1].performScrollTo().performClick()
        assertEquals(1, captured)
    }

    @Test
    fun a_repair_with_fault_poles_takes_photos_per_pole_and_keeps_old_unassigned_ones_apart() {
        val unassigned =
            LocalWorkOrderEvidenceEntity("A-9", "WO-1042", "after", "/f", java.time.Instant.EPOCH, 0.0, 0.0, "draft")
        val detail = repairDetail(allowedActions = listOf("complete"))
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail, localEvidence = listOf(unassigned)))
        composeRule.onNodeWithText("bắt buộc", substring = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Ảnh sau sửa chữa, bắt buộc").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Ảnh chưa gắn cột").performScrollTo().assertExists()
        composeRule.onNodeWithText("Thêm ảnh").assertDoesNotExist()
    }

    @Test
    fun an_inspection_takes_one_photo_section_per_fault_pole() {
        val captured = mutableListOf<String>()
        val faults = listOf(fault("FAULT-1", "POLE-1"), fault("FAULT-2", "POLE-1"), fault("FAULT-3", "POLE-2"))
        val old =
            LocalWorkOrderEvidenceEntity(
                "O-1",
                "WO-1042",
                "observation",
                "/f",
                java.time.Instant.EPOCH,
                0.0,
                0.0,
                "draft",
            )
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = inspectionDetail(faults), localEvidence = listOf(old)),
            onCaptureEvidenceForPole = { captured += it },
        )
        composeRule.onNodeWithContentDescription("Ảnh cột POLE-1").assertExists()
        composeRule.onNodeWithContentDescription("Ảnh cột POLE-2").assertExists()
        composeRule.onNodeWithContentDescription("Ảnh hiện trường").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Ảnh chưa gắn cột").performScrollTo().assertExists()
        composeRule.onAllNodesWithText("Thêm ảnh")[1].performScrollTo().performClick()
        assertEquals(listOf("POLE-2"), captured)
    }

    @Test
    fun an_inspection_can_open_the_shared_photo_picker() {
        var opened = false
        val detail = inspectionDetail(emptyList()).copy(allowedActions = listOf("complete"))
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail), onCaptureEvidence = { opened = true })

        composeRule.onNodeWithContentDescription("Ảnh hiện trường").assertExists()
        composeRule.onNodeWithText("Thêm ảnh").performScrollTo().performClick()
        assertEquals(true, opened)
    }

    @Test
    fun a_repair_in_progress_lists_only_the_real_completion_fields_without_fake_steps() {
        val detail = repairDetail(allowedActions = listOf("complete")).copy(faults = emptyList())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("0/2 bắt buộc").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Kết quả sửa chữa, bắt buộc").assertExists()
        composeRule.onNodeWithContentDescription("Vật tư đã thay").assertDoesNotExist()
        composeRule.onNodeWithText("Bắt buộc").assertDoesNotExist()
        composeRule.onNodeWithText("Không bắt buộc").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Kết quả sửa chữa, bắt buộc").assertExists()
        composeRule.onNodeWithContentDescription("Ảnh sau sửa chữa, bắt buộc").assertExists()
        composeRule.onNodeWithContentDescription("Vật tư đã thay").assertDoesNotExist()
        composeRule.onNodeWithText("Bắt đầu thực hiện").assertDoesNotExist()
        composeRule.onNodeWithText("Xác nhận sự cố").assertDoesNotExist()
    }

    @Test
    fun a_conflicting_report_requires_confirmation_after_reconciliation() {
        var reopened = false
        val detail = repairDetail(allowedActions = listOf("complete"))
        val completion =
            LocalWorkOrderCompletionEntity(
                detail.workOrderId,
                "Đã sửa bóng đèn",
                null,
                null,
                "C-1",
                "conflict",
            )
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = detail,
                    localCompletion = completion,
                    evidenceReconciliation = com.luxmap.feature.workorder.data.EvidenceReconciliation.CanReopen("C-1"),
                ),
            onRecoverEvidence = { reopened = it },
        )
        composeRule.onNodeWithText("Mở lại báo cáo").performScrollTo().performClick()
        assertEquals(false, reopened)
        composeRule.onNodeWithText("Mở lại bản nộp?").assertExists()
        composeRule.onAllNodesWithText("Mở lại báo cáo").onLast().performClick()
        assertEquals(true, reopened)
    }

    @Test
    fun a_repair_already_submitted_locally_shows_the_pending_message_instead_of_the_submit_button() {
        val detail = repairDetail(allowedActions = listOf("complete"))
        val completion =
            LocalWorkOrderCompletionEntity(
                workOrderId = detail.workOrderId,
                reportNote = "Đã thay bóng đèn mới",
                materialsUsed = null,
                faultOutcomesJson = null,
                clientOpId = "CLIENT-OP-1",
                submitStatus = "pending",
            )
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail, localCompletion = completion))
        composeRule.onNodeWithText("Hoàn thành sửa chữa").assertDoesNotExist()
        composeRule.onNodeWithText("Báo cáo đang chờ gửi").assertExists()
        composeRule.onNode(hasText("Báo cáo đang chờ gửi") and hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun a_rejected_photo_can_reopen_the_submission_for_replacement_after_confirmation() {
        var replaceRequested = false
        val detail = repairDetail(allowedActions = listOf("complete"))
        val completion =
            LocalWorkOrderCompletionEntity(detail.workOrderId, "Đã thay bóng đèn mới", null, null, "report", "failed")
        val photo =
            LocalWorkOrderEvidenceEntity(
                "photo",
                detail.workOrderId,
                "after",
                "/data/evidence/photo.jpg",
                Instant.EPOCH,
                10.0,
                106.0,
                "replaceable_error",
            )
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail,
                    localEvidence = listOf(photo),
                    localCompletion = completion,
                ),
            onRecoverEvidence = { replaceRequested = it },
        )
        composeRule.onNodeWithText("Cần thay ảnh").assertExists()
        composeRule.onNodeWithText("Thay ảnh lỗi").performScrollTo().performClick()
        composeRule.onNodeWithText("Mở lại để thay ảnh").performClick()
        assertTrue(replaceRequested)
    }

    @Test
    fun a_repair_returned_for_rework_shows_the_submit_button_instead_of_the_locked_cta() {
        // A manager returning the order puts "complete" back in allowedActions while the OLD
        // completion row is still "synced" in Room - the CTA must unlock, not stay stuck on
        // "Da nop" forever.
        val detail =
            repairDetail(
                allowedActions = listOf("complete"),
            ).copy(reviewNote = "Chụp lại ảnh rõ hơn").copy(faults = emptyList())
        val completion =
            LocalWorkOrderCompletionEntity(
                workOrderId = detail.workOrderId,
                reportNote = "Đã thay bóng đèn mới",
                materialsUsed = null,
                faultOutcomesJson = null,
                clientOpId = "CLIENT-OP-1",
                submitStatus = "synced",
            )
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = detail,
                    localCompletion = completion,
                    reportNote = "Đã chụp lại ảnh rõ hơn",
                    serverAfterEvidenceCount = 1,
                ),
        )
        composeRule.onNodeWithText("Đã gửi", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Hoàn thành sửa chữa").assertIsEnabled()
    }

    @Test
    fun the_repair_submit_sheet_counts_after_photos_but_not_before_photos() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = repairDetail(allowedActions = listOf("complete")).copy(faults = emptyList()),
                    reportNote = "Đã thay bóng đèn mới",
                    serverAfterEvidenceCount = 1,
                ),
        )
        composeRule.onNodeWithText("Hoàn thành sửa chữa").performClick()
        composeRule.onNode(inSheet and hasText("Ảnh nghiệm thu")).assertExists()
        composeRule.onNode(inSheet and hasText("Ảnh trước sửa chữa")).assertDoesNotExist()
    }

    @Test
    fun an_inspection_lists_each_fault_once_with_its_own_outcome_choice() {
        val faults = listOf(fault("FAULT-1", "POLE-0047"), fault("FAULT-2", "POLE-0048"))
        val state =
            WorkOrderDetailUiState.Success(
                detail = inspectionDetail(faults),
                faultOutcomes = mapOf("FAULT-1" to "fault_present"),
            )
        setContent(uiState = state)
        composeRule.onAllNodesWithText("FAULT-1", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("FAULT-2", substring = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("Có sự cố").assertCountEquals(2)
        composeRule.onNodeWithText("Chưa rõ").assertDoesNotExist()
        composeRule.onNodeWithText("1/2 sự cố đã có kết quả").assertExists()
        composeRule.onNodeWithText("0/10 ký tự tối thiểu").assertExists()
    }

    @Test
    fun selecting_an_outcome_invokes_onFaultOutcomeSelected_with_the_fault_and_wire_value() {
        var picked: Pair<String, String>? = null
        val faults = listOf(fault("FAULT-1", "POLE-0047"), fault("FAULT-2", "POLE-0048"))
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = inspectionDetail(faults)),
            onFaultOutcomeSelected = { faultId, outcome -> picked = faultId to outcome },
        )
        composeRule.onAllNodesWithText("Không có")[1].performScrollTo().performClick()
        assertEquals("FAULT-2" to "fault_absent", picked)
    }

    @Test
    fun an_electrical_iot_fault_present_asks_for_a_diagnosis_before_the_note() {
        var picked: Pair<String, String>? = null
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = inspectionDetail(listOf(electricalFault())),
                    faultOutcomes = mapOf("FAULT-E" to "fault_present"),
                ),
            onFaultDiagnosisSelected = { faultId, diagnosis -> picked = faultId to diagnosis },
        )
        composeRule.onNodeWithText("Nguyên nhân", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Lỗi mạch").assertExists()
        composeRule.onNodeWithText("Ghi chú kết luận", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("IoT đo sai").performScrollTo().performClick()
        assertEquals("FAULT-E" to "iot_measurement_fault", picked)
    }

    @Test
    fun a_chosen_diagnosis_shows_the_shared_note_field_with_its_recipients() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = inspectionDetail(listOf(electricalFault())),
                    faultOutcomes = mapOf("FAULT-E" to "fault_present"),
                    faultDiagnoses = mapOf("FAULT-E" to "iot_measurement_fault"),
                ),
        )
        composeRule.onNodeWithText("Ghi chú kết luận", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Báo cáo gửi Quản lý").assertExists()
        composeRule.onNodeWithText("0/2000 ký tự").assertExists()
    }

    @Test
    fun an_electrical_iot_fault_marked_absent_needs_no_diagnosis_or_note() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = inspectionDetail(listOf(electricalFault())),
                    faultOutcomes = mapOf("FAULT-E" to "fault_absent"),
                    faultDiagnoses = mapOf("FAULT-E" to "circuit_fault"),
                    faultDiagnosisNotes = mapOf("FAULT-E" to "Ghi chú cũ"),
                ),
        )
        composeRule.onNodeWithText("Nguyên nhân", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Ghi chú kết luận", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Chưa rõ").assertDoesNotExist()
    }

    @Test
    fun an_inspection_not_yet_started_shows_the_faults_without_outcome_choices() {
        val detail =
            inspectionDetail(listOf(fault("FAULT-1", "POLE-0047")))
                .copy(woStatus = "assigned", allowedActions = listOf("start"))
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("POLE-0047", substring = true).assertExists()
        composeRule.onNodeWithText("Có sự cố").assertDoesNotExist()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    fun a_verified_inspection_displays_the_server_report_note_as_read_only() {
        val note = "Đã kiểm tra ba cột, đề nghị thay bóng tại cột LB-001."
        val detail =
            inspectionDetail(listOf(fault("FAULT-1", "POLE-0047"))).copy(
                woStatus = "verified",
                allowedActions = emptyList(),
                reportNote = note,
            )
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail, reportNote = "Nội dung nháp cũ"))

        composeRule.onNodeWithText(note).performScrollTo().assertExists()
        composeRule.onNodeWithText("Ghi chú kiểm tra").assertExists()
        composeRule.onNodeWithText("Nội dung nháp cũ").assertDoesNotExist()
        composeRule.onNodeWithText("Nộp báo cáo kiểm tra").assertDoesNotExist()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    fun an_inspection_waiting_to_sync_displays_the_saved_local_report_note() {
        val note = "Đã bổ sung ghi chú theo yêu cầu Quản lý, đang chờ gửi."
        val detail =
            inspectionDetail(listOf(fault("FAULT-1", "POLE-0047"))).copy(
                woStatus = "in_progress",
                reportNote = "Báo cáo trước đó trên máy chủ",
            )
        val completion = LocalWorkOrderCompletionEntity(detail.workOrderId, note, null, null, "C-2", "pending")
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail, localCompletion = completion))

        composeRule.onNodeWithText(note).performScrollTo().assertExists()
        composeRule.onNodeWithText("Ghi chú kiểm tra").assertExists()
        composeRule.onNodeWithText("Báo cáo trước đó trên máy chủ").assertDoesNotExist()
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    fun an_inspection_past_its_schedule_keeps_outcome_choices_enabled() {
        val yesterday = LocalDate.now().minusDays(1).toString()
        val detail = inspectionDetail(listOf(fault("FAULT-1", "POLE-0047"))).copy(scheduledDate = yesterday)
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = detail,
                    faultOutcomes = mapOf("FAULT-1" to "fault_present"),
                ),
        )
        composeRule.onNodeWithText("Có sự cố").assertIsEnabled()
    }

    @Test
    fun gps_pole_shows_identification_and_keeps_old_coordinates() {
        val item =
            PoleListItem(
                "P-1", 2, 10.0, 106.0, "normal", segmentId = "S1", note = "Cạnh cầu",
                fixtureType = "led_road_lamp", lampWatt = 100, lampCount = 2, fixtureCount = 1, nearSensitivePoi = true,
            )
        setContent(
            WorkOrderDetailUiState.Success(
                detail = poleGpsDetail(poleIds = listOf("P-1")),
                poleReferences = listOf(PoleReference("P-1", 2, 10.0, 106.0, item)),
            ),
        )
        composeRule.onNodeWithText("Cột số 2, S1, Đèn LED, 100W × 2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Gần trường/cầu", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("GPS cũ", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("10.000000, 106.000000", useUnmergedTree = true).assertExists()
    }

    @Test
    fun pole_with_no_cached_position_shows_chua_co() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1")),
                    poleReferences = listOf(PoleReference("P-1", null, null, null)),
                ),
        )
        composeRule.onNodeWithText("GPS cũ", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Chưa có", useUnmergedTree = true).assertExists()
    }

    @Test
    fun a_pdf_that_failed_to_download_says_so_and_retries_on_tap() {
        var retriedId: String? = null
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(),
                    poleAttachments =
                        listOf(PoleGpsAttachment("A-1", "qr.pdf", 10L, AttachmentStatus.FAILED, null)),
                ),
            onRetryAttachment = { retriedId = it },
        )
        composeRule.onNodeWithText("Tải lỗi. Chạm để thử lại.", substring = true).performClick()
        assertEquals("A-1", retriedId)
    }

    @Test
    fun a_started_survey_offers_a_shortcut_to_the_survey_tab() {
        var opened: String? = null
        val detail = repairDetail(woStatus = "in_progress").copy(taskKind = "survey", faults = emptyList())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail), onOpenSurvey = { opened = it })
        composeRule.onNodeWithText("Mở danh sách cột").performClick()
        assertEquals("WO-1042", opened)
    }

    @Test
    fun a_survey_not_yet_started_explains_how_to_start_without_a_shortcut() {
        val detail =
            repairDetail(woStatus = "assigned", allowedActions = listOf("start"))
                .copy(taskKind = "survey", faults = emptyList())
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))
        composeRule.onNodeWithText("Bấm Bắt đầu", substring = true).assertExists()
        composeRule.onNodeWithText("Mở danh sách cột").assertDoesNotExist()
    }

    @Test
    fun a_survey_in_progress_shows_route_progress_and_resumes() {
        var opened: String? = null
        val detail = repairDetail(woStatus = "in_progress").copy(taskKind = "survey", faults = emptyList())
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = detail),
            onOpenSurvey = { opened = it },
            surveyProgress =
                SurveyProgress(
                    total = 12,
                    done = 9,
                    onCount = 5,
                    offCount = 2,
                    unsureCount = 1,
                    skippedCount = 1,
                ),
        )
        composeRule.onNodeWithText("Xong 9/12 cột").assertExists()
        composeRule.onNodeWithTag("survey_route_progress").assertExists()
        composeRule.onNodeWithTag("overview_on").assertExists()
        composeRule.onNodeWithText("Bỏ qua 1 cột").assertExists()
        composeRule.onNodeWithText("Tiếp tục khảo sát").performScrollTo().performClick()
        assertEquals("WO-1042", opened)
    }

    @Test
    fun a_survey_not_yet_started_shows_how_many_poles_the_route_has() {
        val detail =
            repairDetail(woStatus = "assigned", allowedActions = listOf("start"))
                .copy(taskKind = "survey", faults = emptyList())
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = detail),
            surveyProgress =
                SurveyProgress(
                    total = 12,
                    done = 0,
                    onCount = 0,
                    offCount = 0,
                    unsureCount = 0,
                    skippedCount = 0,
                ),
        )
        composeRule.onNodeWithText("Tuyến có 12 cột", substring = true).assertExists()
        composeRule.onNodeWithTag("survey_route_progress").assertDoesNotExist()
    }

    @Test
    fun a_started_survey_with_nothing_captured_keeps_the_open_list_button() {
        val detail = repairDetail(woStatus = "in_progress").copy(taskKind = "survey", faults = emptyList())
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = detail),
            surveyProgress =
                SurveyProgress(
                    total = 12,
                    done = 0,
                    onCount = 0,
                    offCount = 0,
                    unsureCount = 0,
                    skippedCount = 0,
                ),
        )
        composeRule.onNodeWithText("Xong 0/12 cột").assertExists()
        composeRule.onNodeWithText("Mở danh sách cột").assertExists()
        composeRule.onNodeWithText("Tiếp tục khảo sát").assertDoesNotExist()
    }

    @Test
    fun tapping_a_pdf_row_that_is_ready_opens_the_viewer() {
        var openedId: String? = null
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(),
                    poleAttachments =
                        listOf(
                            PoleGpsAttachment("A-1", "qr.pdf", 10L, AttachmentStatus.READY, "/f/qr.pdf"),
                        ),
                ),
            onOpenPdf = { openedId = it },
        )
        composeRule.onNodeWithText("Tệp đính kèm").performScrollTo().performClick()
        composeRule.onNodeWithText("qr.pdf").performClick()
        assertEquals("A-1", openedId)
    }

    @Test
    fun tapping_measure_on_a_pole_row_opens_the_measure_screen_for_that_pole() {
        var measuredId: String? = null
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1")),
                    poleReferences = listOf(PoleReference("P-1", 4, 10.0, 106.0)),
                ),
            onMeasurePole = { measuredId = it },
        )
        composeRule.onNodeWithText("Đo GPS").performScrollTo().performClick()
        assertEquals("P-1", measuredId)
    }

    @Test
    fun view_map_on_a_pole_row_opens_that_pole_on_the_map_not_the_measure_screen() {
        var mappedId: String? = null
        var measuredId: String? = null
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1")),
                    poleReferences = listOf(PoleReference("P-1", 4, 10.0, 106.0)),
                ),
            onOpenMap = { poleId, _, _, _ -> mappedId = poleId },
            onMeasurePole = { measuredId = it },
        )
        composeRule
            .onNode(hasText("Xem bản đồ") and hasAnyAncestor(hasTestTag(poleGpsRowTag("P-1"))))
            .performScrollTo()
            .performClick()
        assertEquals("P-1", mappedId)
        assertEquals(null, measuredId)
    }

    @Test
    fun submit_button_is_enabled_with_only_1_of_2_poles_measured() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1", "P-2")),
                    reportNote = "Đã đo 1 trong 2 cột đèn hôm nay",
                    poleReferences = listOf(PoleReference("P-1", 1, 10.0, 106.0), PoleReference("P-2", 2, 11.0, 107.0)),
                    poleMeasurements =
                        listOf(
                            com.luxmap.feature.workorder.polegps.data.PoleMeasurement(
                                "P-1",
                                10.0,
                                106.0,
                                3.0,
                                java.time.Instant.ofEpochSecond(1),
                                com.luxmap.feature.workorder.polegps.data.MeasurementSource.DEVICE,
                                photoFilePath = realPhoto("p1"),
                            ),
                        ),
                ),
        )
        composeRule.onNodeWithText("Nộp báo cáo").assertIsEnabled()
    }

    @Test
    fun a_measured_pole_shows_its_lamp_label_only_when_it_accepts_one() {
        fun measured(id: String) =
            PoleMeasurement(
                poleId = id,
                lat = 10.0,
                lng = 106.0,
                accuracyM = 3.0,
                capturedAt = Instant.ofEpochSecond(1),
                source = MeasurementSource.DEVICE,
                photoFilePath = "/data/local/tmp/$id.jpg",
                observedLampState = com.luxmap.feature.workorder.polegps.data.ObservedLampState.OFF,
            )
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1", "P-2")),
                    poleReferences =
                        listOf(
                            PoleReference("P-1", 1, null, null, acceptsLampState = true),
                            PoleReference("P-2", 2, 10.0, 106.0),
                        ),
                    poleMeasurements = listOf(measured("P-1"), measured("P-2")),
                ),
        )
        composeRule.onAllNodesWithText("Đèn: Đèn tắt", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun submit_stays_locked_while_a_measured_pole_has_no_photo() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1")),
                    reportNote = "Đã đo 1 cột đèn hôm nay",
                    poleReferences = listOf(PoleReference("P-1", 1, 10.0, 106.0)),
                    poleMeasurements =
                        listOf(
                            PoleMeasurement(
                                poleId = "P-1",
                                lat = 10.0,
                                lng = 106.0,
                                accuracyM = 3.0,
                                capturedAt = Instant.ofEpochSecond(1),
                                source = MeasurementSource.DEVICE,
                            ),
                        ),
                ),
        )
        composeRule.onNodeWithText("Nộp báo cáo").assertIsNotEnabled()
    }

    private fun corridorState(corridor: CorridorCheck) =
        WorkOrderDetailUiState.Success(
            detail = poleGpsDetail(poleIds = listOf("P-1")),
            reportNote = "Đã đo cột đèn hôm nay",
            poleReferences = listOf(PoleReference("P-1", 1, 10.0, 106.0)),
            poleMeasurements =
                listOf(
                    PoleMeasurement(
                        poleId = "P-1",
                        lat = 10.0,
                        lng = 106.0,
                        accuracyM = 3.0,
                        capturedAt = Instant.ofEpochSecond(1),
                        source = MeasurementSource.DEVICE,
                        photoFilePath = realPhoto("p1"),
                        corridor = corridor,
                    ),
                ),
        )

    @Test
    fun pole_row_shows_the_corridor_line_and_no_gps_accuracy() {
        setContent(uiState = corridorState(CorridorCheck.Inside(12.3)))
        composeRule.onNodeWithText("Cách tuyến 12.3 m, giới hạn 25 m").assertExists()
        composeRule.onNodeWithText("Sai số GPS", substring = true).assertDoesNotExist()
    }

    @Test
    fun pole_row_marks_a_position_outside_the_corridor() {
        setContent(uiState = corridorState(CorridorCheck.Outside(31.0)))
        composeRule.onNodeWithText("Ngoài hành lang tuyến", substring = true).assertExists()
    }

    @Test
    fun pole_row_shows_no_corridor_line_when_it_cannot_be_checked() {
        setContent(uiState = corridorState(CorridorCheck.Unknown))
        composeRule.onNodeWithText("Cách tuyến", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Ngoài hành lang tuyến", substring = true).assertDoesNotExist()
    }

    @Test
    fun submit_sheet_counts_the_poles_outside_the_corridor() {
        setContent(uiState = corridorState(CorridorCheck.Outside(31.0)))
        composeRule.onNodeWithText("Nộp báo cáo").performClick()
        composeRule.onNodeWithText("Nộp báo cáo?").assertExists()
        composeRule.onNode(inSheet and hasText("Ngoài hành lang 25 m") and hasText("1 cột")).assertExists()
    }

    private val gpsTakenAt = Instant.parse("2026-12-01T19:00:00Z")

    private val onOverview = hasAnyAncestor(hasTestTag(POLE_GPS_REPORT_OVERVIEW_TAG))

    private fun gpsPole(
        poleId: String,
        lat: Double = 10.5,
        source: MeasurementSource = MeasurementSource.DEVICE,
        photo: String? = realPhoto(poleId),
        corridor: CorridorCheck = CorridorCheck.Inside(4.0),
    ) = PoleMeasurement(poleId, lat, 106.0, 4.0, gpsTakenAt, source, photoFilePath = photo, corridor = corridor)

    private fun reworkState(isOnline: Boolean = true): WorkOrderDetailUiState.Success {
        val order = listOf("P-3", "P-4", "P-5", "P-6", "P-1", "P-2")
        return WorkOrderDetailUiState.Success(
            detail =
                poleGpsDetail(poleIds = order).copy(
                    reviewNote = "Đo lại 2 cột đầu tuyến",
                    poleLocations =
                        listOf("P-3", "P-4", "P-5").map { WorkOrderPoleLocation(it, 10.0, 106.0, 4.0, gpsTakenAt) },
                ),
            isOnline = isOnline,
            reportNote = "Đã đo lại 2 cột theo yêu cầu",
            serverObservationPoleIds = setOf("P-3", "P-4", "P-5"),
            poleReferences = order.mapIndexed { index, id -> PoleReference(id, index + 1, 10.0, 106.0) },
            poleMeasurements =
                listOf(
                    gpsPole("P-1"),
                    gpsPole("P-2", corridor = CorridorCheck.Outside(31.4)),
                    gpsPole("P-3", lat = 10.0, source = MeasurementSource.SERVER, photo = null),
                    gpsPole("P-4", lat = 10.0, photo = null),
                    gpsPole("P-5", lat = 10.0, photo = null),
                ),
        )
    }

    @Test
    fun a_reworked_gps_order_counts_new_kept_and_absent_poles_the_same_on_the_order_and_the_sheet() {
        setContent(uiState = reworkState(), compact = true)

        composeRule.onNode(onOverview and hasText("Cập nhật vị trí") and hasText("2 cột")).performScrollTo()
            .assertIsDisplayed()
        composeRule.onNode(onOverview and hasText("Giữ từ lần trước") and hasText("3 cột")).assertExists()
        composeRule.onNode(onOverview and hasText("Chưa đưa vào báo cáo") and hasText("1 cột")).assertExists()
        composeRule.onNode(onOverview and hasText("1 cột chưa đo sẽ vắng trong lần nộp này.")).assertExists()
        composeRule.onNode(onOverview and hasText("P-2, cách tuyến 31.4 m")).assertExists()
        composeRule.onNodeWithText("5/6 cột trong báo cáo").assertExists()

        composeRule.onNodeWithText("Nộp báo cáo").performClick()

        composeRule.onNode(inSheet and hasText("Cập nhật vị trí") and hasText("2 cột")).assertExists()
        composeRule.onNode(inSheet and hasText("Giữ từ lần trước") and hasText("3 cột")).assertExists()
        composeRule.onNode(inSheet and hasText("Chưa đưa vào báo cáo") and hasText("1 cột")).assertExists()
        composeRule.onNode(inSheet and hasText("Ngoài hành lang 25 m") and hasText("1 cột")).assertExists()
        composeRule.onNode(inSheet and hasText("1 cột chưa đo sẽ vắng trong lần nộp này.")).performScrollTo()
            .assertIsDisplayed()
        composeRule.onNode(inSheet and hasText("P-2, cách tuyến 31.4 m")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun a_first_gps_report_splits_moved_and_kept_poles_and_hides_the_retained_row() {
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = poleGpsDetail(poleIds = listOf("P-1", "P-2")).copy(gpsOptionalPoleIds = listOf("P-2")),
                    reportNote = "Đã đo xong 2 cột",
                    serverObservationPoleIds = emptySet(),
                    poleReferences = listOf(PoleReference("P-1", 1, 10.0, 106.0), PoleReference("P-2", 2, 10.0, 106.0)),
                    poleMeasurements =
                        listOf(
                            gpsPole("P-1"),
                            gpsPole("P-2").copy(keepPosition = true, observedLampState = ObservedLampState.ON),
                        ),
                ),
            compact = true,
        )

        composeRule.onNode(onOverview and hasText("Cập nhật vị trí") and hasText("1 cột")).performScrollTo()
            .assertIsDisplayed()
        composeRule.onNode(onOverview and hasText("Giữ vị trí cũ") and hasText("1 cột")).assertExists()
        composeRule.onNode(onOverview and hasText("Giữ từ lần trước")).assertDoesNotExist()

        composeRule.onNodeWithText("Nộp báo cáo").performClick()

        composeRule.onNode(inSheet and hasText("Cập nhật vị trí") and hasText("1 cột")).assertExists()
        composeRule.onNode(inSheet and hasText("Giữ vị trí cũ") and hasText("1 cột")).assertExists()
        composeRule.onNode(inSheet and hasText("Giữ từ lần trước")).assertDoesNotExist()
    }

    @Test
    fun an_outside_pole_in_the_submit_sheet_leads_back_to_its_row() {
        setContent(uiState = reworkState(), compact = true)
        composeRule.onNodeWithTag(poleGpsRowTag("P-2")).assertIsNotDisplayed()

        composeRule.onNodeWithText("Nộp báo cáo").performClick()
        composeRule.onNode(inSheet and hasContentDescription("Xem cột P-2")).performScrollTo().performClick()

        composeRule.onNodeWithText("Nộp báo cáo?").assertDoesNotExist()
        composeRule.onNodeWithTag(poleGpsRowTag("P-2")).assertIsDisplayed()
    }

    @Test
    fun an_outside_pole_in_the_order_overview_scrolls_to_its_row() {
        setContent(uiState = reworkState(), compact = true)
        val show = composeRule.onNode(onOverview and hasContentDescription("Xem cột P-2")).performScrollTo()
        composeRule.onNodeWithTag(poleGpsRowTag("P-2")).assertIsNotDisplayed()

        show.performClick()

        composeRule.onNodeWithTag(poleGpsRowTag("P-2")).assertIsDisplayed()
    }

    @Test
    fun missing_and_unverified_photos_are_named_apart_and_keep_submit_locked() {
        val base = reworkState(isOnline = false)
        setContent(
            uiState =
                base.copy(
                    serverObservationPoleIds = null,
                    poleMeasurements =
                        base.poleMeasurements.map {
                            if (it.poleId == "P-1") it.copy(photoFilePath = "/gone/p1.jpg") else it
                        },
                ),
            compact = true,
        )

        composeRule.onNode(onOverview and hasText("Thiếu ảnh: P-1")).performScrollTo().assertIsDisplayed()
        composeRule.onNode(onOverview and hasText("Chưa xác minh ảnh: P-3, P-4, P-5", substring = true))
            .assertExists()
        composeRule.onNodeWithText("Còn 1 cột thiếu ảnh").assertExists()
        composeRule.onNodeWithText("Nộp báo cáo").assertIsNotEnabled()
    }

    @Test
    fun the_submit_sheet_tells_an_offline_engineer_the_report_waits_for_signal() {
        setContent(uiState = reworkState(isOnline = false))
        composeRule.onNodeWithText("Nộp báo cáo").performClick()
        composeRule.onNode(inSheet and hasText("Báo cáo được lưu trên máy và tự gửi khi có mạng.", substring = true))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun the_submit_sheet_has_no_offline_note_when_online() {
        setContent(uiState = reworkState(isOnline = true))
        composeRule.onNodeWithText("Nộp báo cáo").performClick()
        composeRule.onNodeWithText("Nộp báo cáo?").assertExists()
        composeRule.onNode(inSheet and hasText("tự gửi khi có mạng", substring = true)).assertDoesNotExist()
    }

    @Test
    fun swiping_down_on_the_order_asks_to_refresh() {
        var pulls = 0
        setContent(
            uiState = WorkOrderDetailUiState.Success(detail = repairDetail()),
            onPullRefresh = { pulls++ },
        )

        composeRule.onNodeWithTag(WORK_ORDER_DETAIL_PULL_REFRESH_TAG).performTouchInput { swipeDown() }

        composeRule.runOnIdle { assertEquals(1, pulls) }
    }

    @Test
    fun the_summary_names_the_road_and_the_fault_shows_the_pole_code() {
        val detail = repairDetail().copy(faults = listOf(fault("FAULT-1", "POLE-0047")))
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = detail,
                    poleLabels =
                        OrderPoleLabels(
                            poleCodes = mapOf("POLE-0047" to "TB-047"),
                            segmentLabels = listOf("DX-12"),
                        ),
                ),
        )

        composeRule.onNodeWithText("Tuyến").assertExists()
        composeRule.onNodeWithText("DX-12").assertExists()
        composeRule.onNodeWithText("TB-047", substring = true).assertExists()
        composeRule.onNodeWithText("POLE-0047", substring = true).assertDoesNotExist()
    }

    @Test
    fun without_road_or_pole_labels_the_summary_has_no_road_row_and_keeps_the_internal_id() {
        val detail = repairDetail().copy(faults = listOf(fault("FAULT-1", "POLE-0047")))
        setContent(uiState = WorkOrderDetailUiState.Success(detail = detail))

        composeRule.onNodeWithText("Tuyến").assertDoesNotExist()
        composeRule.onNodeWithText("POLE-0047", substring = true).assertExists()
    }

    @Test
    fun an_order_being_completed_lists_what_is_left_before_submitting() {
        val detail = repairDetail(allowedActions = listOf("complete")).copy(taskKind = "inspection")
        setContent(
            uiState =
                WorkOrderDetailUiState.Success(
                    detail = detail,
                    reportNote = "Ngắn",
                    faultOutcomes = mapOf("FAULT-1" to "fault_present"),
                ),
        )
        composeRule.onNodeWithContentDescription("Cần xong để nộp, đã xong 1 trên 2").assertExists()
        composeRule.onNodeWithText("Ghi chú kiểm tra tối thiểu 10 ký tự").performScrollTo().assertExists()
    }

    @Test
    fun an_order_that_cannot_be_completed_has_no_submit_checklist() {
        setContent(uiState = WorkOrderDetailUiState.Success(detail = repairDetail(woStatus = "assigned")))
        composeRule.onNodeWithTag("submit_checklist").assertDoesNotExist()
    }
}
