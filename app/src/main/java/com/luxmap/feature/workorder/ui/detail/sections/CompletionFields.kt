package com.luxmap.feature.workorder.ui.detail.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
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
    maxLength: Int? = null,
    minLength: Int = MIN_REPORT_NOTE_LENGTH,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val trimmedLength = value.trim().length
    val tooLong = maxLength != null && trimmedLength > maxLength
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            CompletionFieldHeader(title = title, required = true)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            enabled = !locked,
            isError = tooLong,
            minLines = 3,
            maxLines = 6,
            supportingText = {
                val hint =
                    when {
                        minLength <= 1 && maxLength != null -> "$trimmedLength/$maxLength ký tự"
                        maxLength != null ->
                            "$trimmedLength/$minLength ký tự tối thiểu (tối đa $maxLength)"
                        else -> "$trimmedLength/$minLength ký tự tối thiểu"
                    }
                Text(hint)
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
