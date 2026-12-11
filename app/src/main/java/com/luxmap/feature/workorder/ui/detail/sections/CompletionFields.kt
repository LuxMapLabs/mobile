package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.Spacing
import com.luxmap.core.ui.components.LuxSectionHeader

internal const val MIN_REPORT_NOTE_LENGTH = 10

@Composable
internal fun CountedSectionHeader(
    title: String,
    count: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LuxSectionHeader(title = title, modifier = Modifier.weight(1f))
        Text(
            text = count,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CompletionFieldHeader(
    title: String,
    required: Boolean,
) {
    val errorColor = MaterialTheme.colorScheme.error
    val label =
        buildAnnotatedString {
            append(title)
            if (required) {
                withStyle(SpanStyle(color = errorColor)) { append(" *") }
            }
        }
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier.fillMaxWidth().semantics {
                heading()
                contentDescription = if (required) "$title, bắt buộc" else title
            },
    )
}

@Composable
internal fun ReportNoteField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    locked: Boolean,
) {
    val focusManager = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CompletionFieldHeader(title = title, required = true)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            enabled = !locked,
            minLines = 3,
            maxLines = 6,
            supportingText = {
                Text("${value.trim().length}/$MIN_REPORT_NOTE_LENGTH ký tự tối thiểu")
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun MaterialsUsedField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    locked: Boolean,
    materialsNote: String?,
) {
    val focusManager = LocalFocusManager.current
    val plan = materialsNote?.trim()?.takeIf { it.isNotEmpty() }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CompletionFieldHeader(title = title, required = false)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            enabled = !locked,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (plan != null && !locked) {
            Text(
                text = "Quản lý chuẩn bị: $plan",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (value.isBlank()) {
                TextButton(
                    onClick = { onValueChange(plan) },
                    modifier = Modifier.heightIn(min = Dimens.minTouchTarget).testTag("copy_materials_note"),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text("Chép danh sách này")
                }
            }
        }
    }
}
