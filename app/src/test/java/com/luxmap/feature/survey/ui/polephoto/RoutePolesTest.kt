package com.luxmap.feature.survey.ui.polephoto

import com.luxmap.feature.survey.data.PoleListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePolesTest {
    private fun pole(
        id: String,
        segment: String?,
        position: Int?,
        ref: String? = segment?.let { "REF-$it" },
    ) = PoleListItem(
        poleId = id,
        position = position,
        lat = 10.0,
        lng = 106.0,
        fixtureStatus = "normal",
        segmentId = segment,
        segmentExternalRef = ref,
    )

    private val twoRoutes =
        listOf(
            pole("P1", "SEG-001", 1),
            pole("P2", "SEG-001", 2),
            pole("P3", "SEG-001", null),
            pole("P4", "SEG-003", 1),
            pole("P5", "SEG-003", 2),
            pole("P6", null, null),
        )

    @Test
    fun poles_are_grouped_by_route_in_server_order() {
        val groups = groupBySegment(twoRoutes) { it }

        assertEquals(listOf("SEG-001", "SEG-003", null), groups.map { it.segmentId })
        assertEquals(listOf("REF-SEG-001", "REF-SEG-003", OFF_ROUTE_LABEL), groups.map { it.label })
        assertEquals(listOf("P1", "P2", "P3"), groups.first().items.map { it.poleId })
    }

    @Test
    fun a_route_without_a_code_or_name_falls_back_to_its_id() {
        val groups = groupBySegment(listOf(pole("P1", "SEG-009", 1, ref = null))) { it }

        assertEquals("SEG-009", groups.single().label)
    }

    @Test
    fun progress_counts_inside_the_pole_route() {
        assertEquals(RouteProgress(1, 2), routeProgressOf(twoRoutes, "P4")?.first)
        assertEquals(RouteProgress(3, 3), routeProgressOf(twoRoutes, "P3")?.first)
        assertEquals(RouteProgress(1, 1), routeProgressOf(twoRoutes, "P6")?.first)
        assertNull(routeProgressOf(twoRoutes, "missing"))
    }

    @Test
    fun a_single_route_counts_like_before() {
        val oneRoute = twoRoutes.filter { it.segmentId == "SEG-001" }

        assertEquals(RouteProgress(2, 3), routeProgressOf(oneRoute, "P2")?.first)
    }

    @Test
    fun the_title_names_one_route_or_counts_several() {
        assertEquals("REF-SEG-001", routeTitle(twoRoutes.take(2)))
        assertEquals("3 tuyến", routeTitle(twoRoutes))
        assertEquals("2 tuyến", routeTitle(twoRoutes.take(5)))
        assertNull(routeTitle(emptyList()))
    }

    @Test
    fun several_routes_are_detected_only_when_the_route_ids_differ() {
        assertTrue(isMultiSegment(twoRoutes))
        assertFalse(isMultiSegment(twoRoutes.take(3)))
        assertFalse(isMultiSegment(emptyList()))
    }

    @Test
    fun a_pole_reference_adds_the_route_only_when_given() {
        assertEquals("Cột 5 · LB-003", poleReference(5, "LB-003", null))
        assertEquals("Cột 5 · LB-003 · ĐT-741", poleReference(5, "LB-003", "ĐT-741"))
        assertEquals("LB-003", poleReference(null, "LB-003", null))
    }

    private fun row(item: PoleListItem) =
        PoleListRowState(
            item.poleId,
            item.position,
            "normal",
            null,
            null,
            identification = item,
        )

    @Test
    fun rows_name_their_route_and_the_overview_counts_routes_only_on_multi_route_surveys() {
        val multi = PoleListUiState.Success(poles = twoRoutes.take(5).map(::row))
        val single = PoleListUiState.Success(poles = twoRoutes.take(2).map(::row))

        assertEquals("REF-SEG-003", multi.routeLabelOf(multi.poles[3]))
        assertNull(single.routeLabelOf(single.poles[0]))
        assertEquals("Cả 2 tuyến · 5 cột", overviewTitle(multi))
        assertEquals("Toàn tuyến · 2 cột", overviewTitle(single))
    }
}
