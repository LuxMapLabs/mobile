package com.luxmap.feature.workorder.polegps.data

enum class ObservedLampState(val wire: String) {
    ON("on"),
    OFF("off"),
    ;

    companion object {
        fun fromWire(value: String?): ObservedLampState? = entries.firstOrNull { it.wire == value }
    }
}
