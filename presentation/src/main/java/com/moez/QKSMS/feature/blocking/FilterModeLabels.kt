package com.moez.QKSMS.feature.blocking

import android.content.Context
import com.moez.QKSMS.R
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule

object FilterModeLabels {

    val allModes = listOf(
        FilterMode.CONTAINS,
        FilterMode.PREFIX,
        FilterMode.SUFFIX,
        FilterMode.EQUALS,
        FilterMode.WILDCARD,
        FilterMode.REGEX
    )

    fun label(context: Context, mode: FilterMode): String = context.getString(
        when (mode) {
            FilterMode.CONTAINS -> R.string.blocking_mode_contains
            FilterMode.PREFIX -> R.string.blocking_mode_prefix
            FilterMode.SUFFIX -> R.string.blocking_mode_suffix
            FilterMode.EQUALS -> R.string.blocking_mode_equals
            FilterMode.WILDCARD -> R.string.blocking_mode_wildcard
            FilterMode.REGEX -> R.string.blocking_mode_regex
        }
    )

    fun formatConditionLabel(context: Context, isSender: Boolean, mode: FilterMode, caseSensitive: Boolean): String {
        val field = context.getString(if (isSender) R.string.blocking_rule_field_sender else R.string.blocking_rule_field_body)
        val modeLabel = label(context, mode)
        return if (caseSensitive) {
            "$field · $modeLabel · ${context.getString(R.string.blocking_rule_case_sensitive)}"
        } else {
            "$field · $modeLabel"
        }
    }

    fun formatRuleSummary(context: Context, rule: FilterRule): String {
        val parts = mutableListOf<String>()
        val senderMode = rule.getSenderModeEnum()
        if (rule.hasSenderCondition() && senderMode != null) {
            val field = context.getString(R.string.blocking_rule_field_sender)
            val mode = label(context, senderMode)
            parts.add("$field $mode ${rule.senderPattern.orEmpty().trim()}")
        }
        val bodyMode = rule.getBodyModeEnum()
        if (rule.hasBodyCondition() && bodyMode != null) {
            val field = context.getString(R.string.blocking_rule_field_body)
            val mode = label(context, bodyMode)
            parts.add("$field $mode ${rule.bodyPattern.orEmpty().trim()}")
        }
        return parts.joinToString(" ${context.getString(R.string.blocking_rule_and)} ")
    }

}
