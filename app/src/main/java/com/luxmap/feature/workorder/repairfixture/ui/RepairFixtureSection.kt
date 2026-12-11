package com.luxmap.feature.workorder.repairfixture.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.feature.workorder.repairfixture.data.FixtureDeclaration
import com.luxmap.feature.workorder.repairfixture.data.FixtureField
import com.luxmap.feature.workorder.ui.detail.sections.CountedSectionHeader

@Composable
fun RepairFixtureSection(
    poleIds: List<String>,
    poleLabel: (String) -> String,
    declarations: List<FixtureDeclaration>,
    problemsOf: (FixtureDeclaration) -> Set<FixtureField>,
    locked: Boolean,
    onOpen: (String) -> Unit,
) {
    val byPole = declarations.associateBy { it.poleId }
    val done = poleIds.count { id -> byPole[id]?.let { problemsOf(it).isEmpty() } == true }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CountedSectionHeader(title = "Khai báo bộ đèn", count = "$done/${poleIds.size} cột")
        LuxCard(modifier = Modifier.fillMaxWidth()) {
            poleIds.forEachIndexed { index, poleId ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = Spacing.sm),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                FixturePoleRow(
                    label = poleLabel(poleId),
                    declaration = byPole[poleId],
                    incomplete = byPole[poleId]?.let { problemsOf(it).isNotEmpty() } == true,
                    locked = locked,
                    onClick = { onOpen(poleId) },
                )
            }
        }
    }
}

@Composable
private fun FixturePoleRow(
    label: String,
    declaration: FixtureDeclaration?,
    incomplete: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
) {
    val serverError = declaration?.serverErrorCode
    val warning =
        when {
            serverError != null -> fixtureServerErrorMessage(serverError)
            incomplete -> "Chưa đủ thông tin"
            else -> null
        }
    val ready = declaration != null && warning == null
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
                    warning != null -> Icons.Outlined.ErrorOutline
                    ready -> Icons.Outlined.TaskAlt
                    else -> Icons.Outlined.RadioButtonUnchecked
                },
            contentDescription = null,
            tint =
                when {
                    warning != null -> MaterialTheme.colorScheme.error
                    ready -> LuxTheme.colors.success
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            Text(
                text = declaration?.summary() ?: "Chưa khai báo",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (warning != null) {
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (!locked) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
