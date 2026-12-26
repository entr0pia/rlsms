package com.moez.QKSMS.model

enum class FilterMode(val value: Int) {
    CONTAINS(0),
    PREFIX(1),
    SUFFIX(2),
    EQUALS(3),
    WILDCARD(4),
    REGEX(5);

    companion object {
        fun fromValue(value: Int): FilterMode? {
            return values().firstOrNull { it.value == value }
        }
    }
}
