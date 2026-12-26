package com.moez.QKSMS.feature.blocking.sandbox

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterResult

data class FilterSandboxState(
    val themeColor: Int = 0,
    val sender: String = "",
    val body: String = "",
    val result: FilterResult? = null,
    val matchedRuleId: Long? = null,
    val matchedRuleAction: FilterAction? = null,
    val matchedRuleSummary: String? = null
)
