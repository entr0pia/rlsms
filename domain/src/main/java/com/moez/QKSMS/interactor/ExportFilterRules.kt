package com.moez.QKSMS.interactor

import com.moez.QKSMS.blocking.FilterRuleSerializer
import com.moez.QKSMS.repository.FilterRuleRepository
import io.reactivex.Single
import javax.inject.Inject

class ExportFilterRules @Inject constructor(
    private val filterRuleRepo: FilterRuleRepository,
    private val filterRuleSerializer: FilterRuleSerializer
) {

    fun export(): Single<String> {
        return Single.fromCallable {
            val rules = filterRuleRepo.getAllRulesSnapshot()
            filterRuleSerializer.serialize(rules)
        }
    }
}
