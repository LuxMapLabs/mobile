package com.luxmap.core.ui.icons

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.luxmap.R
import com.luxmap.core.theme.SyncStatus

/**
 * Lucide icon set (v1.30.0, 2dp rounded stroke) imported as Android VectorDrawables
 * to stay visually consistent with luxmap-web without adding a third-party icon library.
 */
object LuxIcons {
    val ArrowRight: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_arrow_right)

    val Bell: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_bell)

    val CalendarDays: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_calendar_days)

    val Camera: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_camera)

    val Check: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_check)

    val ChevronLeft: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_chevron_left)

    val ChevronRight: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_chevron_right)

    val CircleAlert: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_circle_alert)

    val CircleCheck: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_circle_check)

    val CircleHelp: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_circle_help)

    val Clock: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_clock)

    val CloudCheck: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_cloud_check)

    val Ellipsis: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_ellipsis)

    val History: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_history)

    val Images: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_images)

    val Info: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_info)

    val Lightbulb: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_lightbulb)

    val LightbulbOff: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_lightbulb_off)

    val LocateFixed: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_locate_fixed)

    val Lock: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_lock)

    val Map: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_map)

    val MapPin: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_map_pin)

    val Maximize2: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_maximize_2)

    val Navigation: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_navigation)

    val Pencil: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_pencil)

    val Play: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_play)

    val RefreshCw: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_refresh_cw)

    val Save: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_save)

    val Send: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_send)

    val TriangleAlert: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_triangle_alert)

    val UserRound: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_user_round)

    val Video: ImageVector
        @Composable get() = ImageVector.vectorResource(R.drawable.ic_lucide_video)
}

@Composable
fun SyncStatus.luxIcon(): ImageVector =
    when (this) {
        SyncStatus.QUEUED_OFFLINE, SyncStatus.QUEUED_ONLINE -> LuxIcons.Clock
        SyncStatus.SYNCING -> LuxIcons.RefreshCw
        SyncStatus.FAILED -> LuxIcons.CircleAlert
        SyncStatus.CONFLICT -> LuxIcons.TriangleAlert
        SyncStatus.DONE -> LuxIcons.CloudCheck
    }
