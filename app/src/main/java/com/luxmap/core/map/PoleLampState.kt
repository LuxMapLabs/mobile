package com.luxmap.core.map

enum class PoleLampState(val wire: String) {
    ON("on"),
    OFF("off"),
    NORMAL("normal"),
    DIM("dim"),
    OUT("out"),
    UNKNOWN("unknown"),
}
