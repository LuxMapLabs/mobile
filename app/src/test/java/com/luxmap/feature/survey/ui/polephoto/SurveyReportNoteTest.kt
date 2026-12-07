package com.luxmap.feature.survey.ui.polephoto

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class SurveyReportNoteTest {
    private fun row(
        poleId: String,
        observation: Observation? = null,
        skipReason: String? = null,
        filePath: String? = null,
        fileCapturedAt: Instant? = null,
        locationFromDevice: Boolean = false,
        observedAfterAi: Boolean = false,
        aiStatus: String? = "available",
        cvState: String? = null,
        confirmed: Observation? = null,
    ) = PoleListRowState(
        poleId = poleId,
        position = null,
        fixtureStatus = "unknown",
        serverPhotoId = null,
        syncStatus = null,
        observation = observation,
        skipReason = skipReason,
        filePath = filePath,
        fileCapturedAt = fileCapturedAt,
        locationFromDevice = locationFromDevice,
        observedAfterAi = observedAfterAi,
        aiStatus = aiStatus,
        cvState = cvState,
        isAiComparisonAcknowledged = confirmed != null,
        chosenStatus = confirmed,
    )

    @Test
    fun `a waived lux reason reaches the manager through the existing report note`() {
        val pole =
            row("P1", Observation.ON).copy(
                lux = PoleLuxInfo(12.0, false, waiverReason = "Mất kết nối máy đo"),
            )
        org.junit.Assert.assertTrue(
            surveyReportNote(listOf(pole), ZoneOffset.UTC).contains("P1 (Mất kết nối máy đo)"),
        )
    }

    @Test
    fun `a plain survey lists only the counts`() {
        val note =
            surveyReportNote(
                listOf(
                    row("P1", Observation.ON, filePath = "/a/1.jpg"),
                    row("P2", Observation.OFF, filePath = "/a/2.jpg"),
                ),
                ZoneOffset.UTC,
            )

        assertEquals("Đã khảo sát 2/2 cột: sáng 1, tắt 1, không rõ 0.", note)
    }

    @Test
    fun `skipped poles keep their reasons`() {
        val note = surveyReportNote(listOf(row("P1", Observation.ON), row("P2", skipReason = "Bị che")), ZoneOffset.UTC)

        assertEquals(
            "Đã khảo sát 1/2 cột: sáng 1, tắt 0, không rõ 0. Bỏ qua 1 cột: P2 (Bị che).",
            note,
        )
    }

    @Test
    fun `counts use the settled status and the changed poles still show both labels`() {
        val note =
            surveyReportNote(
                listOf(
                    row("P1", Observation.OFF, filePath = "/a/1.jpg", cvState = "on", confirmed = Observation.ON),
                    row("P2", Observation.UNSURE, filePath = "/a/2.jpg", confirmed = Observation.OFF),
                    row("P3", Observation.ON, filePath = "/a/3.jpg", cvState = "off", confirmed = Observation.ON),
                ),
                ZoneOffset.UTC,
            )

        assertEquals(
            "Đã khảo sát 3/3 cột: sáng 2, tắt 1, không rõ 0. " +
                "Chốt lại ở bước kiểm tra 2 cột: P1 (Tắt → Sáng), P2 (Không rõ → Tắt).",
            note,
        )
    }

    @Test
    fun `poles the AI had not read when sending are named`() {
        val note =
            surveyReportNote(
                listOf(
                    row("P1", Observation.ON, filePath = "/a/1.jpg", aiStatus = null),
                    row("P2", Observation.OFF, filePath = "/a/2.jpg", cvState = "off"),
                    row("P3", Observation.UNSURE, filePath = "/a/3.jpg", aiStatus = null, confirmed = Observation.ON),
                ),
                ZoneOffset.UTC,
            )

        assertEquals(
            "Đã khảo sát 3/3 cột: sáng 2, tắt 1, không rõ 0. " +
                "Chốt lại ở bước kiểm tra 1 cột: P3 (Không rõ → Sáng). Chưa đối chiếu AI 1 cột: P1.",
            note,
        )
    }

    @Test
    fun `gallery files are listed with when they were taken and whether they had a location`() {
        val takenAt = Instant.parse("2026-11-28T13:15:00Z")
        val note =
            surveyReportNote(
                listOf(
                    row("P1", Observation.ON, filePath = "/a/gallery-1.jpg", fileCapturedAt = takenAt),
                    row(
                        "P2",
                        Observation.OFF,
                        filePath = "/a/gallery-2.jpg",
                        fileCapturedAt = takenAt,
                        locationFromDevice = true,
                    ),
                    row(
                        "P3",
                        Observation.ON,
                        filePath = "/a/gallery-3.mp4",
                        locationFromDevice = true,
                    ),
                    row("P4", Observation.ON, filePath = "/a/4.jpg"),
                ),
                ZoneOffset.UTC,
            )

        assertEquals(
            "Đã khảo sát 4/4 cột: sáng 3, tắt 1, không rõ 0. Dùng file từ thư viện 3 cột: " +
                "P1 (chụp 28/11/2026 13:15); P2 (chụp 28/11/2026 13:15, không có vị trí); " +
                "P3 (không có thời điểm chụp, không có vị trí).",
            note,
        )
    }

    @Test
    fun `poles relabelled after seeing the AI are named`() {
        val note =
            surveyReportNote(
                listOf(row("P1", Observation.ON, observedAfterAi = true), row("P2", Observation.OFF)),
                ZoneOffset.UTC,
            )

        assertEquals(
            "Đã khảo sát 2/2 cột: sáng 1, tắt 1, không rõ 0. Chọn lại sau khi xem kết quả AI 1 cột: P1.",
            note,
        )
    }

    @Test
    fun `skipped labels are excluded from every count in a mixed survey`() {
        val note =
            surveyReportNote(
                listOf(
                    row("P1", Observation.ON),
                    row("P2", Observation.OFF),
                    row("P3", Observation.UNSURE),
                    row("P4", Observation.ON, skipReason = "Bị che"),
                    row("P5", Observation.OFF, skipReason = "Không tiếp cận được"),
                    row("P6", Observation.UNSURE, skipReason = "Không tìm thấy cột"),
                    row("P7", skipReason = "Cột đã bị dỡ bỏ"),
                ),
                ZoneOffset.UTC,
            )

        assertEquals(
            "Đã khảo sát 3/7 cột: sáng 1, tắt 1, không rõ 1. " +
                "Bỏ qua 4 cột: P4 (Bị che); P5 (Không tiếp cận được); " +
                "P6 (Không tìm thấy cột); P7 (Cột đã bị dỡ bỏ).",
            note,
        )
    }

    @Test
    fun `a skipped pole is not listed as gallery or unsure`() {
        val note =
            surveyReportNote(
                listOf(
                    row(
                        "P1",
                        Observation.UNSURE,
                        skipReason = "Bị che",
                        filePath = "/a/gallery-1.jpg",
                        observedAfterAi = true,
                    ),
                ),
                ZoneOffset.UTC,
            )

        assertEquals("Đã khảo sát 0/1 cột: sáng 0, tắt 0, không rõ 0. Bỏ qua 1 cột: P1 (Bị che).", note)
    }
}
