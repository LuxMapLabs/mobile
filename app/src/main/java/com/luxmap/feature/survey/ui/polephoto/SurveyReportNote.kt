package com.luxmap.feature.survey.ui.polephoto

import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val FILE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

// Sent as the completion report: the backend has no per-pole field for these, so the Manager
// reads them here.
internal fun surveyReportNote(
    poles: List<PoleListRowState>,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val skipped = poles.filter { it.skipReason != null }
    val answered = poles.filter { it.skipReason == null }
    val counts = answered.mapNotNull { it.settledStatus }.groupingBy { it }.eachCount()
    val sections =
        mutableListOf(
            "Đã khảo sát ${poles.size - skipped.size}/${poles.size} cột: " +
                countedObservations { counts[it] ?: 0 }
                    .joinToString(", ") { "${it.label.lowercase()} ${counts[it] ?: 0}" } + ".",
        )
    if (skipped.isNotEmpty()) {
        sections +=
            "Bỏ qua ${skipped.size} cột: " +
            skipped.joinToString("; ") { "${it.poleId} (${it.skipReason})" } + "."
    }
    val settled = answered.filter { it.confirmedStatus != null && it.confirmedStatus != it.observation }
    if (settled.isNotEmpty()) {
        sections +=
            "Chốt lại ở bước kiểm tra ${settled.size} cột: " +
            settled.joinToString(", ") { "${it.poleId} (${it.observation?.label} → ${it.confirmedStatus?.label})" } +
            "."
    }
    val awaitingAi = answered.filter { it.reviewGroup() == SurveyReviewGroup.AWAITING_AI }
    if (awaitingAi.isNotEmpty()) {
        sections += "Chưa đối chiếu AI ${awaitingAi.size} cột: ${awaitingAi.joinToString(", ") { it.poleId }}."
    }
    val fromGallery = answered.filter { row -> row.filePath?.let(::mediaCaptureSource) == "gallery" }
    if (fromGallery.isNotEmpty()) {
        sections +=
            "Dùng file từ thư viện ${fromGallery.size} cột: " +
            fromGallery.joinToString("; ") { "${it.poleId} (${galleryDetail(it, zone)})" } + "."
    }
    val afterAi = answered.filter { it.observedAfterAi }
    if (afterAi.isNotEmpty()) {
        sections += "Chọn lại sau khi xem kết quả AI ${afterAi.size} cột: ${afterAi.joinToString(", ") { it.poleId }}."
    }
    val waived = answered.filter { it.lux?.waiverReason != null }
    if (waived.isNotEmpty()) {
        sections += "Gửi thiếu số đo lux: " +
            waived.joinToString("; ") { "${it.poleId} (${it.lux?.waiverReason})" } + "."
    }
    return sections.joinToString(" ")
}

private fun galleryDetail(
    row: PoleListRowState,
    zone: ZoneId,
): String {
    val taken =
        row.fileCapturedAt?.let { "chụp ${FILE_TIME_FORMAT.format(it.atZone(zone))}" }
            ?: "không có thời điểm chụp"
    return if (row.locationFromDevice) "$taken, không có vị trí" else taken
}
