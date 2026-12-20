package com.luxmap.feature.workorder.ui.detail

import androidx.compose.runtime.Composable
import com.luxmap.feature.workorder.data.EvidenceKind
import com.luxmap.feature.workorder.data.entity.LocalWorkOrderEvidenceEntity
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.problems
import com.luxmap.feature.workorder.repairfixture.data.toDeclaration
import com.luxmap.feature.workorder.repairfixture.ui.FixtureDeclarationScreen
import com.luxmap.feature.workorder.repairfixture.ui.RepairFixtureSection

@Composable
internal fun RepairFixtureBlock(
    state: WorkOrderDetailUiState.Success,
    onEdit: (String) -> Unit,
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
    val poleLabel: (String) -> String = { state.poleLabels.poleCodes[it] ?: it }
    RepairFixtureSection(
        poleIds = poleIds,
        poleLabel = poleLabel,
        declarations = declarations,
        problemsOf = { it.problems(state.fixtureContext(it.poleId)) },
        hasAfterPhoto = { state.fixtureContext(it).hasAfterPhoto },
        locked = !canComplete || state.isSubmitting,
        onOpen = onEdit,
    )
}

@Composable
internal fun RepairFixtureEditor(
    state: WorkOrderDetailUiState.Success,
    poleId: String,
    onSave: (FixtureDeclaration) -> Unit,
    onCapture: (EvidenceKind, String, FixtureDeclaration) -> Unit,
    onRemovePhoto: (String) -> Unit,
    onClose: () -> Unit,
) {
    val canComplete = "complete" in state.detail.allowedActions && !state.hasActiveLocalCompletion()
    if (!canComplete || poleId !in state.fixturePoleIds()) return
    FixtureDeclarationScreen(
        poleId = poleId,
        poleLabel = state.poleLabels.poleCodes[poleId] ?: poleId,
        initial = state.fixtureDeclarations.firstOrNull { it.poleId == poleId },
        pole = state.orderPoles.firstOrNull { it.poleId == poleId },
        today = state.today,
        contextFor = { state.fixtureContext(it.poleId) },
        labelPhotos = state.polePhotos(poleId, EvidenceKind.FIXTURE_LABEL),
        beforePhotos = state.polePhotos(poleId, EvidenceKind.BEFORE),
        afterPhotos = state.polePhotos(poleId, EvidenceKind.AFTER),
        onCapture = { kind, declaration -> onCapture(kind, poleId, declaration) },
        onRemovePhoto = onRemovePhoto,
        onSave = onSave,
        onDismiss = onClose,
    )
}

private fun WorkOrderDetailUiState.Success.polePhotos(
    poleId: String,
    kind: EvidenceKind,
): List<LocalWorkOrderEvidenceEntity> =
    localEvidence.filter { it.kind == kind.wireValue && it.poleId == poleId && it.uploadStatus != "superseded" }
