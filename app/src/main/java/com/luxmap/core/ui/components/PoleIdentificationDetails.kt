package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.luxmap.core.common.openInMaps
import com.luxmap.core.common.poleDistanceLabel
import com.luxmap.core.common.poleLampLabel
import com.luxmap.core.common.polePositionLabel
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.icons.LuxIcons

// Shared presentation for both field lists; callbacks keep navigation owned by the screens.
@Composable
fun PoleIdentificationDetails(
    poleId: String,
    position: Int?,
    segmentId: String?,
    note: String?,
    fixtureType: String?,
    lampWatt: Int?,
    lampCount: Int?,
    fixtureCount: Int?,
    nearSensitivePoi: Boolean?,
    lat: Double?,
    lng: Double?,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
    phoneLat: Double? = null,
    phoneLng: Double? = null,
    showLocation: Boolean = true,
    segmentLabel: String? = null,
    displayCode: String = poleId,
    showSummary: Boolean = true,
    showInfoButton: Boolean = true,
) {
    var expanded by rememberSaveable(poleId) { mutableStateOf(false) }
    val context = LocalContext.current
    val positionLabel = polePositionLabel(position, segmentLabel ?: segmentId)
    val lampLabel = poleLampLabel(fixtureType, lampWatt, lampCount, fixtureCount)
    Row(if (showSummary) modifier.fillMaxWidth() else modifier) {
        if (showSummary) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                positionLabel?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                note?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                lampLabel?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (showLocation) {
                    poleDistanceLabel(phoneLat, phoneLng, lat, lng)?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (nearSensitivePoi == true) StatusBadge(text = "Gần trường/cầu", colors = LuxTheme.status.kind)
            }
        }
        if (showInfoButton) {
            IconButton(onClick = { expanded = true }) {
                Icon(
                    LuxIcons.Info,
                    contentDescription = "Thông tin cột $displayCode",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (expanded) {
        LuxBottomSheet(title = displayCode, onDismiss = { expanded = false }) {
            val facts =
                listOfNotNull(
                    positionLabel?.let { LuxKeyValue(label = "Vị trí", value = it, wide = true) },
                    lampLabel?.let { LuxKeyValue(label = "Bóng đèn", value = it, wide = true) },
                    note?.takeIf { it.isNotBlank() }?.let { LuxKeyValue(label = "Ghi chú", value = it, wide = true) },
                )
            if (facts.isNotEmpty()) LuxKeyValueGrid(items = facts)
            if (nearSensitivePoi == true) StatusBadge(text = "Gần trường/cầu", colors = LuxTheme.status.kind)
            val canOpenMap = showLocation
            val canNavigate = showLocation && lat != null && lng != null
            val openMap = {
                expanded = false
                onOpenMap()
            }
            val navigate = { if (lat != null && lng != null) openInMaps(context, lat, lng) }
            when {
                canOpenMap && canNavigate ->
                    LuxActionPair(
                        secondary = { LuxSecondaryButton(text = "Xem bản đồ", onClick = openMap, modifier = it) },
                        primary = { LuxSecondaryButton(text = "Đường đi", onClick = navigate, modifier = it) },
                    )
                canOpenMap ->
                    LuxSecondaryButton(text = "Xem bản đồ", onClick = openMap, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
