package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Spacing

data class LuxKeyValue(
    val label: String,
    val value: String,
    val note: String? = null,
    val noteColor: Color? = null,
    val wide: Boolean = false,
)

private val MinCellWidth = 96.dp
private val CellGap = Spacing.md

internal fun keyValueColumns(
    fontScale: Float,
    maxWidth: Dp,
): Int {
    var columns =
        when {
            fontScale >= 1.8f -> 1
            fontScale >= 1.3f -> 2
            else -> 3
        }
    while (columns > 1 && (maxWidth - CellGap * (columns - 1)) / columns < MinCellWidth) columns--
    return columns
}

internal fun keyValueRows(
    items: List<LuxKeyValue>,
    columns: Int,
): List<List<LuxKeyValue>> {
    val rows = mutableListOf<List<LuxKeyValue>>()
    var current = mutableListOf<LuxKeyValue>()
    for (item in items) {
        if (item.wide) {
            if (current.isNotEmpty()) rows += current
            rows += listOf(item)
            current = mutableListOf()
        } else {
            current += item
            if (current.size == columns) {
                rows += current
                current = mutableListOf()
            }
        }
    }
    if (current.isNotEmpty()) rows += current
    return rows
}

@Composable
fun LuxKeyValueGrid(
    items: List<LuxKeyValue>,
    modifier: Modifier = Modifier,
    wrapValues: Boolean = false,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns =
            keyValueColumns(LocalDensity.current.fontScale, maxWidth)
                .coerceAtMost(items.count { !it.wide }.coerceAtLeast(1))
        val singleColumn = columns == 1 || wrapValues
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            keyValueRows(items, columns).forEach { row ->
                if (row.size == 1 && row.single().wide) {
                    KeyValueCell(item = row.single(), wrap = true, modifier = Modifier.fillMaxWidth())
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                        row.forEach { item ->
                            KeyValueCell(item = item, wrap = singleColumn, modifier = Modifier.weight(1f))
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyValueCell(
    item: LuxKeyValue,
    wrap: Boolean,
    modifier: Modifier = Modifier,
) {
    val maxLines = if (wrap) Int.MAX_VALUE else 1
    val overflow = if (wrap) TextOverflow.Clip else TextOverflow.Ellipsis
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = item.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = overflow,
        )
        Text(
            text = item.value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = overflow,
            modifier = Modifier.padding(top = Spacing.xxs),
        )
        if (item.note != null) {
            Text(
                text = item.note,
                style = MaterialTheme.typography.bodySmall,
                color = item.noteColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = maxLines,
                overflow = overflow,
            )
        }
    }
}

@LuxPreviews
@Composable
private fun LuxKeyValueGridPreview() {
    LuxMapTheme {
        LuxSummaryCard(
            overline = "Kiểm tra",
            overlineEnd = "WO-0023",
            title = "Kiểm tra đèn tắt cột cot-lan111",
            modifier = Modifier.padding(Spacing.lg),
        ) {
            LuxKeyValueGrid(
                items =
                    listOf(
                        LuxKeyValue("Tuyến", "LB-SEG, Phước Long", wide = true),
                        LuxKeyValue("Hạn xử lý", "16/12/2026", "Hạn hôm nay", LuxTheme.colors.dueToday),
                        LuxKeyValue("Lịch kiểm tra", "13/12/2026", "Đã qua lịch", LuxTheme.colors.dueOverdue),
                        LuxKeyValue("Mã lệnh", "WO-0023"),
                    ),
            )
        }
    }
}
