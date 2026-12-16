package com.luxmap.feature.survey.ui.polephoto

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import com.luxmap.core.location.LocationFix
import com.luxmap.core.ui.components.LuxBanner
import com.luxmap.core.ui.components.LuxBannerTone
import com.luxmap.core.ui.components.LuxConfirmDialog

internal data class LocationIssueText(val title: String, val message: String)

internal fun locationIssueText(issue: LocationFix): LocationIssueText =
    when (issue) {
        LocationFix.NoPermission ->
            LocationIssueText(
                title = "Chưa có quyền vị trí",
                message = "Cho phép LuxMap dùng vị trí chính xác rồi thử lại.",
            )
        LocationFix.LocationOff ->
            LocationIssueText(
                title = "Định vị đang tắt",
                message = "Bật định vị trên máy rồi thử lại.",
            )
        LocationFix.NoSignal, is LocationFix.Found ->
            LocationIssueText(
                title = "Chưa bắt được GPS",
                message = "Ra chỗ thoáng, tránh mái che rồi thử lại. Máy có thể cần nửa phút để bắt sóng.",
            )
    }

@Composable
internal fun LocatingNotice() {
    LuxBanner(message = "Đang tìm GPS… Đứng yên ở chỗ thoáng.", tone = LuxBannerTone.INFO)
}

@Composable
internal fun LocationIssueDialog(
    issue: LocationFix,
    discardLabel: String,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
) {
    val context = LocalContext.current
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val activity = context as? Activity
            when {
                results[Manifest.permission.ACCESS_FINE_LOCATION] == true -> onRetry()
                activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                    ) ->
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", context.packageName, null)),
                    )
            }
        }
    val text = locationIssueText(issue)
    val needsPermission = issue == LocationFix.NoPermission
    LuxConfirmDialog(
        title = text.title,
        message = text.message,
        confirmLabel = if (needsPermission) "Cấp quyền" else "Thử lại",
        onConfirm = {
            if (needsPermission) {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            } else {
                onRetry()
            }
        },
        onDismiss = onDiscard,
        dismissLabel = discardLabel,
    )
}
