package com.luxmap.feature.map.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.luxmap.core.ui.icons.LuxIcons

@Composable
fun LocateMeButton(
    isLocating: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locatingSemantics =
        if (isLocating) {
            Modifier.semantics { contentDescription = "Đang định vị vị trí hiện tại" }
        } else {
            Modifier
        }
    FloatingActionButton(
        onClick = onClick,
        modifier =
            modifier
                .size(56.dp)
                .then(locatingSemantics),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
    ) {
        if (isLocating) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Icon(imageVector = LuxIcons.LocateFixed, contentDescription = "Định vị vị trí hiện tại")
        }
    }
}

@Composable
fun RecenterMapButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
    ) {
        Icon(imageVector = LuxIcons.Maximize2, contentDescription = "Về toàn địa bàn")
    }
}
