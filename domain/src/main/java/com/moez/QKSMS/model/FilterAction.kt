package com.moez.QKSMS.model

enum class FilterAction(val value: Int) {
    BLOCK(0),
    ALLOW(1);

    companion object {
        fun fromValue(value: Int): FilterAction {
            return values().firstOrNull { it.value == value } ?: BLOCK
        }
    }
}
