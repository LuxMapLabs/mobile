package com.luxmap.feature.workorder.repairfixture.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.repairfixture.data.FixtureChangeAction
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import com.luxmap.feature.workorder.ui.detail.sections.CountedSectionHeader

@Composable
fun RepairFixtureSection(
    poleIds: List<String>,
    poleLabel: (String) -> String,
    declarations: List<FixtureDeclaration>,
    problemsOf: (FixtureDeclaration) -> Set<FixtureField>,
    hasAfterPhoto: (String) -> Boolean,
    locked: Boolean,
    onOpen: (String) -> Unit,
) {
    val byPole = declarations.associateBy { it.poleId }
    val done =
        poleIds.count { id ->
            byPole[id]?.let { problemsOf(it).isEmpty() && it.serverErrorCode == null } == true
        }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CountedSectionHeader(title = "Cột cần sửa", count = "$done/${poleIds.size} cột")
        LuxCard(modifier = Modifier.fillMaxWidth()) {
            poleIds.forEachIndexed { index, poleId ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = Spacing.sm),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                val declaration = byPole[poleId]
                FixturePoleRow(
                    label = poleLabel(poleId),
                    declaration = declaration,
                    problems = declaration?.let(problemsOf),
                    hasAfterPhoto = hasAfterPhoto(poleId),
                    locked = locked,
                    onClick = { onOpen(poleId) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixturePoleRow(
    label: String,
    declaration: FixtureDeclaration?,
    problems: Set<FixtureField>?,
    hasAfterPhoto: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
) {
    val serverError = declaration?.serverErrorCode?.let(::fixtureServerErrorMessage)
    val declared = problems != null && (problems - FixtureField.AFTER_PHOTO).isEmpty()
    val needsAfterPhoto = declaration?.action != FixtureChangeAction.NOT_FIXED
    val ready = serverError == null && problems?.isEmpty() == true
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .clickable(enabled = !locked, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(
            imageVector =
                when {
                    serverError != null -> LuxIcons.CircleAlert
                    ready -> LuxIcons.CircleCheck
                    else -> LuxIcons.Clock
                },
            contentDescription = null,
            tint =
                when {
                    serverError != null -> MaterialTheme.colorScheme.error
                    ready -> LuxTheme.colors.success
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            declaration?.let {
                Text(
                    text = it.summary(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                PoleStep(
                    done = declared,
                    text =
                        when {
                            declared -> "Đã khai báo"
                            declaration == null -> "Chưa khai báo"
                            else -> "Khai báo còn thiếu"
                        },
                )
                if (needsAfterPhoto) {
                    PoleStep(done = hasAfterPhoto, text = if (hasAfterPhoto) "Có ảnh sau" else "Chưa có ảnh sau")
                }
            }
            if (serverError != null) {
                Text(
                    text = serverError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (!locked) {
            Icon(
                imageVector = LuxIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PoleStep(
    done: Boolean,
    text: String,
) {
    val color = if (done) LuxTheme.colors.success else LuxTheme.colors.warning
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Icon(
            imageVector = if (done) LuxIcons.CircleCheck else LuxIcons.CircleAlert,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
