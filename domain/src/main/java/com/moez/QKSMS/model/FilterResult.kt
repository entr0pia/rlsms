package com.moez.QKSMS.model

sealed class FilterResult {
    data class Allow(
        val reason: AllowReason,
        val matchedRule: FilterRule? = null
    ) : FilterResult()

    data class Block(
        val matchedRule: FilterRule,
        val ruleSummary: String
    ) : FilterResult()

    enum class AllowReason {
        ENGINE_DISABLED,
        CONTACT_WHITELIST,
        ALLOW_RULE,
        NO_MATCH
    }
}
