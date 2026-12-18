package com.luxmap.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.PrimaryButtonHeight
import com.luxmap.core.theme.Spacing

private val PrimaryButtonIconSize = 20.dp
private val LoadingIndicatorSize = 18.dp
private val LoadingIndicatorStrokeWidth = 2.dp

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val container = MaterialTheme.colorScheme.primary
    val content = MaterialTheme.colorScheme.onPrimary
    val displayLabel = if (isLoading && !loadingText.isNullOrBlank()) loadingText else text
    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled && !isLoading,
        modifier =
            modifier
                .heightIn(min = PrimaryButtonHeight)
                .semantics { if (isLoading) stateDescription = "Đang xử lý" },
        shape = MaterialTheme.shapes.medium,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = if (isLoading) container else LuxTheme.colors.disabledContainer,
                disabledContentColor = if (isLoading) content else LuxTheme.colors.disabledContent,
            ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(LoadingIndicatorSize),
                color = content,
                strokeWidth = LoadingIndicatorStrokeWidth,
            )
            Spacer(Modifier.width(Spacing.sm))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(PrimaryButtonIconSize),
            )
            Spacer(Modifier.width(Spacing.sm))
        }
        Text(text = displayLabel, style = MaterialTheme.typography.labelLarge)
        if (!isLoading && trailingIcon != null) {
            Spacer(Modifier.width(Spacing.sm))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(PrimaryButtonIconSize),
            )
        }
    }
}

@LuxPreviews
@Composable
private fun PrimaryButtonPreview() {
    LuxMapTheme {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PrimaryButton(text = "Bắt đầu khảo sát", onClick = {})
            PrimaryButton(text = "Gửi khảo sát", loadingText = "Đang gửi khảo sát…", onClick = {}, isLoading = true)
            PrimaryButton(text = "Hoàn thành sửa chữa", onClick = {}, enabled = false)
        }
    }
}
