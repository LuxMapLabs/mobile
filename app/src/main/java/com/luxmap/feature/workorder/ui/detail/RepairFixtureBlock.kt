package com.luxmap.feature.workorder.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.problems
import com.luxmap.feature.workorder.repairfixture.data.toDeclaration
import com.luxmap.feature.workorder.repairfixture.ui.FixtureDeclarationSheet
import com.luxmap.feature.workorder.repairfixture.ui.RepairFixtureSection

@Composable
internal fun RepairFixtureBlock(
    state: WorkOrderDetailUiState.Success,
    onSave: (FixtureDeclaration) -> Unit,
    onCaptureLabel: (String, FixtureDeclaration) -> Unit,
    onRemoveLabel: (String) -> Unit,
) {
    val poleIds = state.fixturePoleIds()
    if (poleIds.isEmpty()) return
    val canComplete = "complete" in state.detail.allowedActions && !state.hasActiveLocalCompletion()
    val declarations =
        if (canComplete || state.fixtureDeclarations.isNotEmpty()) {
            state.fixtureDeclarations
        } else {
            state.detail.fixtureChanges.mapNotNull { it.toDeclaration() }
        }
    if (!canComplete && declarations.isEmpty()) return
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val poleLabel: (String) -> String = { state.poleLabels.poleCodes[it] ?: it }
    RepairFixtureSection(
        poleIds = poleIds,
        poleLabel = poleLabel,
        declarations = declarations,
        problemsOf = { it.problems(state.fixtureContext(it.poleId)) },
        locked = !canComplete || state.isSubmitting,
        onOpen = { editing = it },
    )
    val poleId = editing ?: return
    FixtureDeclarationSheet(
        poleId = poleId,
        poleLabel = poleLabel(poleId),
        initial = state.fixtureDeclarations.firstOrNull { it.poleId == poleId },
        pole = state.orderPoles.firstOrNull { it.poleId == poleId },
        today = state.today,
        contextFor = { state.fixtureContext(it.poleId) },
        labelPhotos =
            state.localEvidence.filter {
                it.kind == "fixture_label" && it.poleId == poleId && it.uploadStatus != "superseded"
            },
        onCaptureLabel = { onCaptureLabel(poleId, it) },
        onRemoveLabel = onRemoveLabel,
        onSave = onSave,
        onDismiss = { editing = null },
    )
}
