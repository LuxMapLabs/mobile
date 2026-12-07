package com.luxmap.feature.map.ui

import androidx.compose.runtime.Composable
import com.luxmap.R
import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.BadgeColors
import com.luxmap.core.theme.FeederHealth
import com.luxmap.core.theme.LuxTheme
import com.luxmap.core.theme.badgeColors
import com.luxmap.feature.map.data.FeederPower

internal val MAP_STATUS_ORDER =
    listOf(AssetCondition.NORMAL, AssetCondition.DIM, AssetCondition.OUT, AssetCondition.UNKNOWN)

internal val MAP_LAMP_LEGEND =
    listOf(PoleLampState.NORMAL, PoleLampState.OFF, PoleLampState.DIM, PoleLampState.OUT, PoleLampState.UNKNOWN)

internal fun AssetCondition.filterLabel(): String =
    when (this) {
        AssetCondition.NORMAL -> "Bình thường"
        AssetCondition.DIM -> "Đèn mờ"
        AssetCondition.OUT -> "Hỏng"
        AssetCondition.UNKNOWN -> "Chưa quét"
    }

internal fun PoleLampState.label(): String =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> "Đang bật"
        PoleLampState.OFF -> "Đang tắt"
        PoleLampState.DIM -> "Đèn mờ"
        PoleLampState.OUT -> "Hỏng"
        PoleLampState.UNKNOWN -> "Chưa quét"
    }

@Composable
internal fun PoleLampState.badgeColors(): BadgeColors =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> AssetCondition.NORMAL.badgeColors()
        PoleLampState.OFF -> LuxTheme.status.lampOff
        PoleLampState.DIM -> AssetCondition.DIM.badgeColors()
        PoleLampState.OUT -> AssetCondition.OUT.badgeColors()
        PoleLampState.UNKNOWN -> AssetCondition.UNKNOWN.badgeColors()
    }

internal fun PoleLampState.markerIconResId(): Int =
    when (this) {
        PoleLampState.ON, PoleLampState.NORMAL -> R.drawable.ic_marker_normal
        PoleLampState.OFF -> R.drawable.ic_marker_off
        PoleLampState.DIM -> R.drawable.ic_marker_dim
        PoleLampState.OUT -> R.drawable.ic_marker_out
        PoleLampState.UNKNOWN -> R.drawable.ic_marker_unknown
    }

internal fun FeederHealth.label(): String =
    when (this) {
        FeederHealth.NORMAL -> "Bình thường"
        FeederHealth.WARNING -> "Cảnh báo"
        FeederHealth.INCIDENT, FeederHealth.OFFLINE -> "Sự cố"
        FeederHealth.REPAIRING -> "Đang sửa"
        FeederHealth.UNKNOWN -> "Chưa có IoT"
    }

@Composable
internal fun FeederHealth.badgeColors(): BadgeColors = LuxTheme.status.feeder.getValue(this)

internal fun FeederPower.lampLabel(): String =
    when (this) {
        FeederPower.ON -> "Đang bật"
        FeederPower.OFF -> "Đang tắt"
        FeederPower.UNKNOWN -> "Chưa rõ"
    }

internal fun mapErrorText(isNetworkError: Boolean): String =
    if (isNetworkError) {
        "Không tải được dữ liệu bản đồ. Kiểm tra kết nối rồi thử lại."
    } else {
        "Không tải được dữ liệu bản đồ. Vui lòng thử lại sau ít phút."
    }
