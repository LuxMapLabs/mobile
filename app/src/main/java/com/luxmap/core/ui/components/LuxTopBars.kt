package com.luxmap.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luxmap.core.theme.Dimens
import com.luxmap.core.theme.LuxMapTheme
import com.luxmap.core.theme.LuxSpacing
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.ui.icons.LuxIcons

private val TopBarExtensionHeight = 28.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun luxTopBarColors(): TopAppBarColors {
    val brand = LuxTheme.brand
    return TopAppBarDefaults.topAppBarColors(
        containerColor = brand.hero,
        scrolledContainerColor = brand.hero,
        titleContentColor = brand.onHero,
        navigationIconContentColor = brand.onHero,
        actionIconContentColor = brand.onHero,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LuxChildTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleMaxLines: Int = 2,
    actions: @Composable RowScope.() -> Unit = {},
    closeInsteadOfBack: Boolean = false,
    navigationEnabled: Boolean = true,
) {
    LightStatusBarIcons()
    TopAppBar(
        modifier = modifier,
        title = {
            TitleBlock(
                title = title,
                subtitle = subtitle,
                subtitleColor = LuxTheme.brand.onHeroVariant,
                titleMaxLines = titleMaxLines,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack, enabled = navigationEnabled) {
                if (closeInsteadOfBack) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Đóng")
                } else {
                    Icon(imageVector = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                }
            }
        },
        actions = actions,
        colors = luxTopBarColors(),
    )
}

@Composable
internal fun LuxTopBarExtension(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(TopBarExtensionHeight)
                    .background(LuxTheme.brand.hero),
        )
        Box(modifier = Modifier.padding(horizontal = LuxSpacing.screen)) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LuxRootTopBar(
    title: String,
    unreadNotificationCount: Int,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    LightStatusBarIcons()
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        },
        actions = {
            actions()
            NotificationAction(unreadCount = unreadNotificationCount, onClick = onOpenNotifications)
        },
        colors = luxTopBarColors(),
    )
}

@Composable
fun LuxTopBarTextAction(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = LuxTheme.brand.onHero)
    }
}

@Composable
private fun TitleBlock(
    title: String,
    subtitle: String?,
    subtitleColor: Color,
    modifier: Modifier = Modifier,
    titleMaxLines: Int = 2,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
            )
        }
    }
}

@Composable
internal fun NotificationAction(
    unreadCount: Int,
    onClick: () -> Unit,
) {
    val description = if (unreadCount > 0) "Thông báo, $unreadCount chưa đọc" else "Thông báo"
    Box {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = LuxIcons.Bell,
                contentDescription = description,
                modifier = Modifier.size(24.dp),
            )
        }
        if (unreadCount > 0) {
            Badge(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 1.dp)
                        .testTag("notification_badge")
                        .sizeIn(minWidth = 16.dp, minHeight = 16.dp)
                        .clearAndSetSemantics {},
            ) {
                Text(
                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, lineHeight = 12.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

@LuxPreviews
@Composable
private fun LuxTopBarsPreview() {
    LuxMapTheme {
        Column {
            LuxRootTopBar(title = "Lịch làm việc", unreadNotificationCount = 3, onOpenNotifications = {}) {
                LuxTopBarTextAction(text = "Hôm nay", onClick = {})
            }
            LuxChildTopBar(title = "Lệnh sửa chữa", subtitle = "WO-1042", onBack = {}, titleMaxLines = 1)
            LuxSummaryCard(
                overline = "Sửa chữa",
                overlineEnd = "WO-1042",
                title = "Sửa đèn tuyến nhánh Đông",
                overlapsTopBar = true,
            )
        }
    }
}
