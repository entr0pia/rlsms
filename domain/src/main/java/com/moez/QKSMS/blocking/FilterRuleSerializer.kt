package com.moez.QKSMS.blocking

import com.moez.QKSMS.model.FilterRule

interface FilterRuleSerializer {
    fun serialize(rules: List<FilterRule>): String
    fun deserialize(json: String): List<FilterRule>
}
