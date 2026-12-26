package com.moez.QKSMS.repository

import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterRule
import io.reactivex.Observable

interface FilterRuleRepository {

    data class MergeResult(
        val importedCount: Int,
        val skippedCount: Int,
        val totalCount: Int
    )

    fun observeRules(action: FilterAction? = null): Observable<List<FilterRule>>

    fun getAllRulesSnapshot(): List<FilterRule>

    fun getEnabledRulesSnapshot(): List<FilterRule>

    fun getRulesVersion(): Long

    fun getRule(id: Long): FilterRule?

    fun saveRule(rule: FilterRule): FilterRule

    fun saveRules(rules: List<FilterRule>): List<FilterRule>

    fun setRuleEnabled(id: Long, enabled: Boolean)

    fun deleteRules(vararg ids: Long)

    fun replaceAllRules(rules: List<FilterRule>): List<FilterRule>

    fun mergeRules(rules: List<FilterRule>): MergeResult

    fun blockSender(address: String): FilterRule

    fun comparePhoneNumbers(first: String, second: String): Boolean
}
