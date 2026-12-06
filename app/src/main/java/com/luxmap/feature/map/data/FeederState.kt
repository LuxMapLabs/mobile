package com.luxmap.feature.map.data

import com.luxmap.core.map.PoleLampState
import com.luxmap.core.theme.AssetCondition
import com.luxmap.core.theme.FeederHealth

fun poleLampState(
    fixture: AssetCondition,
    power: FeederPower,
): PoleLampState =
    when (fixture) {
        AssetCondition.NORMAL ->
            when (power) {
                FeederPower.ON -> PoleLampState.ON
                FeederPower.OFF -> PoleLampState.OFF
                FeederPower.UNKNOWN -> PoleLampState.NORMAL
            }
        AssetCondition.DIM -> PoleLampState.DIM
        AssetCondition.OUT -> PoleLampState.OUT
        AssetCondition.UNKNOWN -> PoleLampState.UNKNOWN
    }

fun String?.toFeederPower(): FeederPower =
    when (this) {
        "on" -> FeederPower.ON
        "off" -> FeederPower.OFF
        else -> FeederPower.UNKNOWN
    }

fun String?.toFeederHealth(): FeederHealth? =
    when (this) {
        "normal" -> FeederHealth.NORMAL
        "warning" -> FeederHealth.WARNING
        "incident" -> FeederHealth.INCIDENT
        "offline" -> FeederHealth.OFFLINE
        "repairing" -> FeederHealth.REPAIRING
        "unknown" -> FeederHealth.UNKNOWN
        else -> null
    }
