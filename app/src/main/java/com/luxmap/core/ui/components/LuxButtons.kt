package com.luxmap.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.Red50
import com.luxmap.core.theme.Red700
import com.luxmap.core.theme.Slate300
import com.luxmap.core.theme.Slate700
import com.luxmap.core.theme.Spacing

private val ButtonIconSize = 20.dp
private val ButtonSpinnerSize = 18.dp
private val ButtonSpinnerStroke = 2.dp

@Composable
fun LuxSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    val isDark = isSystemInDarkTheme()
    val container = MaterialTheme.colorScheme.surfaceVariant
    val content = if (isDark) MaterialTheme.colorScheme.onSurface else Slate700
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled && !isLoading,
        modifier = modifier.heightIn(min = Dimens.minTouchTarget),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = if (isLoading) container else LuxTheme.colors.disabledContainer,
                disabledContentColor = if (isLoading) content else LuxTheme.colors.disabledContent,
            ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        ButtonContent(
            text = if (isLoading && !loadingText.isNullOrBlank()) loadingText else text,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isLoading = isLoading,
            spinnerColor = content,
        )
    }
}

@Composable
fun LuxOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    contentColor: Color? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
) {
    val isDark = isSystemInDarkTheme()
    val resolvedContent = contentColor ?: if (isDark) MaterialTheme.colorScheme.onSurface else Slate700
    val borderColor =
        if (enabled) {
            if (isDark) MaterialTheme.colorScheme.outline else Slate300
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    OutlinedButton(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled && !isLoading,
        modifier = modifier.heightIn(min = Dimens.minTouchTarget),
        shape = MaterialTheme.shapes.medium,
        contentPadding = contentPadding,
        border = BorderStroke(1.dp, borderColor),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = resolvedContent,
                disabledContentColor = if (isLoading) resolvedContent else LuxTheme.colors.disabledContent,
            ),
    ) {
        ButtonContent(
            text = if (isLoading && !loadingText.isNullOrBlank()) loadingText else text,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isLoading = isLoading,
            spinnerColor = resolvedContent,
        )
    }
}

@Composable
fun LuxTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    contentColor: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = Dimens.minTouchTarget),
        shape = MaterialTheme.shapes.medium,
        colors =
            ButtonDefaults.textButtonColors(
                contentColor = contentColor,
                disabledContentColor = LuxTheme.colors.disabledContent,
            ),
    ) {
        ButtonContent(
            text = text,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isLoading = false,
            spinnerColor = contentColor,
        )
    }
}

@Composable
fun LuxDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    soft: Boolean = false,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
    leadingIcon: ImageVector? = null,
) {
    val label = if (isLoading && !loadingText.isNullOrBlank()) loadingText else text
    when {
        filled -> {
            val container = MaterialTheme.colorScheme.error
            val content = MaterialTheme.colorScheme.onError
            Button(
                onClick = { if (!isLoading) onClick() },
                enabled = enabled && !isLoading,
                modifier = modifier.heightIn(min = Dimens.minTouchTarget),
                shape = MaterialTheme.shapes.medium,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = container,
                        contentColor = content,
                        disabledContainerColor = if (isLoading) container else LuxTheme.colors.disabledContainer,
                        disabledContentColor = if (isLoading) content else LuxTheme.colors.disabledContent,
                    ),
            ) {
                ButtonContent(
                    text = label,
                    leadingIcon = leadingIcon,
                    trailingIcon = null,
                    isLoading = isLoading,
                    spinnerColor = content,
                )
            }
        }
        soft -> {
            val isDark = isSystemInDarkTheme()
            val container = if (isDark) MaterialTheme.colorScheme.errorContainer else Red50
            val content = if (isDark) MaterialTheme.colorScheme.onErrorContainer else Red700
            Button(
                onClick = { if (!isLoading) onClick() },
                enabled = enabled && !isLoading,
                modifier = modifier.heightIn(min = Dimens.minTouchTarget),
                shape = MaterialTheme.shapes.medium,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = container,
                        contentColor = content,
                        disabledContainerColor = if (isLoading) container else LuxTheme.colors.disabledContainer,
                        disabledContentColor = if (isLoading) content else LuxTheme.colors.disabledContent,
                    ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            ) {
                ButtonContent(
                    text = label,
                    leadingIcon = leadingIcon,
                    trailingIcon = null,
                    isLoading = isLoading,
                    spinnerColor = content,
                )
            }
        }
        else -> {
            val content = MaterialTheme.colorScheme.error
            OutlinedButton(
                onClick = { if (!isLoading) onClick() },
                enabled = enabled && !isLoading,
                modifier = modifier.heightIn(min = Dimens.minTouchTarget),
                shape = MaterialTheme.shapes.medium,
                border =
                    BorderStroke(
                        1.dp,
                        if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                    ),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = content,
                        disabledContentColor = if (isLoading) content else LuxTheme.colors.disabledContent,
                    ),
            ) {
                ButtonContent(
                    text = label,
                    leadingIcon = leadingIcon,
                    trailingIcon = null,
                    isLoading = isLoading,
                    spinnerColor = content,
                )
            }
        }
    }
}

@Composable
fun LuxSuccessButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
    leadingIcon: ImageVector? = null,
) {
    val container = LuxTheme.colors.success
    val content = LuxTheme.colors.onSuccess
    Button(
        onClick = { if (!isLoading) onClick() },
        enabled = enabled && !isLoading,
        modifier = modifier.heightIn(min = Dimens.minTouchTarget),
        shape = MaterialTheme.shapes.medium,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = if (isLoading) container else LuxTheme.colors.disabledContainer,
                disabledContentColor = if (isLoading) content else LuxTheme.colors.disabledContent,
            ),
    ) {
        ButtonContent(
            text = if (isLoading && !loadingText.isNullOrBlank()) loadingText else text,
            leadingIcon = leadingIcon,
            trailingIcon = null,
            isLoading = isLoading,
            spinnerColor = content,
        )
    }
}

@Composable
private fun RowScope.ButtonContent(
    text: String,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
    isLoading: Boolean,
    spinnerColor: Color,
) {
    if (isLoading) {
        CircularProgressIndicator(
            modifier = Modifier.size(ButtonSpinnerSize),
            color = spinnerColor,
            strokeWidth = ButtonSpinnerStroke,
        )
        Spacer(Modifier.width(Spacing.sm))
    } else if (leadingIcon != null) {
        Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(ButtonIconSize))
        Spacer(Modifier.width(Spacing.sm))
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
    )
    if (!isLoading && trailingIcon != null) {
        Spacer(Modifier.width(Spacing.sm))
        Icon(imageVector = trailingIcon, contentDescription = null, modifier = Modifier.size(ButtonIconSize))
    }
}

@LuxPreviews
@Composable
private fun LuxButtonsPreview() {
    LuxMapTheme {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            LuxSecondaryButton(text = "Chỉ đường", onClick = {}, leadingIcon = Icons.Rounded.Navigation)
            LuxOutlineButton(text = "Chụp lại ảnh", onClick = {})
            LuxTextButton(text = "Xem thêm", onClick = {})
            LuxDestructiveButton(text = "Đăng xuất", onClick = {}, leadingIcon = Icons.AutoMirrored.Rounded.Logout)
            LuxDestructiveButton(text = "Yêu cầu hủy", onClick = {}, filled = false, soft = true)
            LuxSuccessButton(text = "Hoàn tất", onClick = {})
        }
    }
}
