package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.Spacing
import com.luxmap.core.theme.badgeColors
import com.luxmap.core.ui.components.LuxCard
import com.luxmap.core.ui.components.LuxKeyValue
import com.luxmap.core.ui.components.LuxKeyValueGrid
import com.luxmap.core.ui.components.LuxListItem
import com.luxmap.core.ui.components.LuxRowGroup
import com.luxmap.core.ui.components.StatusBadge
import com.luxmap.core.ui.icons.LuxIcons
import com.luxmap.feature.workorder.data.WorkOrderFaultDetail
import com.luxmap.feature.workorder.data.hasLocation
import com.luxmap.feature.workorder.ui.detail.faultDeviceDetails
import com.luxmap.feature.workorder.ui.detail.faultHeadline
import com.luxmap.feature.workorder.ui.detail.faultSupportingText
import com.luxmap.feature.workorder.ui.detail.inspectionOutcomeLabel

@Composable
internal fun FaultListCard(
    title: String,
    faults: List<WorkOrderFaultDetail>,
    onNavigateFault: (lat: Double, lng: Double) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPoleOnMap: ((poleId: String, lat: Double, lng: Double) -> Unit)? = null,
    showLocation: Boolean = true,
    poleCodes: Map<String, String> = emptyMap(),
    countLabel: String? = null,
    footer: @Composable (WorkOrderFaultDetail) -> Unit = {},
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CountedSectionHeader(title = title, count = countLabel ?: "${faults.size} sự cố")
        if (faults.isEmpty()) {
            LuxCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Không có sự cố nào trong lệnh này",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LuxRowGroup(items = faults, modifier = Modifier.fillMaxWidth()) { fault ->
                Column {
                    FaultItem(
                        fault = fault,
                        onNavigate = { onNavigateFault(fault.lat, fault.lng) },
                        onOpenPoleOnMap = onOpenPoleOnMap,
                        showLocation = showLocation,
                        poleCode = fault.poleId?.let { poleCodes[it] },
                    )
                    footer(fault)
                }
            }
        }
    }
}

@Composable
internal fun FaultFooter(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md)) {
        content()
    }
}

@Composable
private fun FaultItem(
    fault: WorkOrderFaultDetail,
    onNavigate: () -> Unit,
    onOpenPoleOnMap: ((poleId: String, lat: Double, lng: Double) -> Unit)? = null,
    showLocation: Boolean = true,
    poleCode: String? = null,
) {
    val canOpenMap = !fault.poleId.isNullOrBlank() || fault.hasLocation()
    val deviceDetails = faultDeviceDetails(fault)
    Column {
        LuxListItem(
            headline = faultHeadline(fault),
            supporting = faultSupportingText(fault, poleCode),
            supportingMaxLines = Int.MAX_VALUE,
            leadingIcon = faultTypeIcon(fault.faultType),
            onClick =
                if (canOpenMap && onOpenPoleOnMap != null) {
                    { onOpenPoleOnMap(fault.poleId.orEmpty(), fault.lat, fault.lng) }
                } else {
                    null
                },
            showChevron = false,
            trailing = {
                if (showLocation) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    ) {
                        if (fault.hasLocation()) {
                            IconButton(onClick = onNavigate, modifier = Modifier.size(Dimens.minTouchTarget)) {
                                Icon(
                                    imageVector = LuxIcons.Navigation,
                                    contentDescription = "Chỉ đường",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            Text(
                                text = "Chưa có tọa độ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (canOpenMap && onOpenPoleOnMap != null) {
                    FilledTonalIconButton(
                        onClick = { onOpenPoleOnMap(fault.poleId.orEmpty(), fault.lat, fault.lng) },
                        modifier = Modifier.size(Dimens.minTouchTarget),
                    ) {
                        Icon(
                            imageVector = LuxIcons.MapPin,
                            contentDescription = "Xem trên bản đồ",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
        )
        if (deviceDetails.isNotEmpty()) {
            LuxKeyValueGrid(
                items = deviceDetails.map { (label, value) -> LuxKeyValue(label, value) },
                wrapValues = true,
                modifier =
                    Modifier
                        .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.md)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.small)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            )
        }
    }
}

@Composable
private fun faultTypeIcon(faultType: String): ImageVector =
    when (faultType) {
        "lamp_out" -> LuxIcons.LightbulbOff
        "lamp_dim" -> LuxIcons.Lightbulb
        "segment_outage" -> LuxIcons.TriangleAlert
        "node_offline" -> LuxIcons.CircleAlert
        "runtime_decline" -> LuxIcons.Clock
        else -> LuxIcons.TriangleAlert
    }

@Composable
internal fun InspectionOutcomeBadge(outcome: String) {
    val (condition, icon) =
        when (outcome) {
            "fault_present" -> AssetCondition.OUT to LuxIcons.CircleAlert
            "fault_absent" -> AssetCondition.NORMAL to LuxIcons.CircleCheck
            else -> AssetCondition.UNKNOWN to LuxIcons.CircleHelp
        }
    StatusBadge(text = inspectionOutcomeLabel(outcome), colors = condition.badgeColors(), icon = icon)
}
