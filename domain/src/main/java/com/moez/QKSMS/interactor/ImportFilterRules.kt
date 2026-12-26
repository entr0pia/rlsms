package com.moez.QKSMS.interactor

import com.moez.QKSMS.blocking.FilterRuleSerializer
import com.moez.QKSMS.repository.FilterRuleRepository
import io.reactivex.Flowable
import io.reactivex.Single
import javax.inject.Inject

class ImportFilterRules @Inject constructor(
    private val filterRuleRepo: FilterRuleRepository,
    private val filterRuleSerializer: FilterRuleSerializer,
    private val evaluateSmsFilter: EvaluateSmsFilter
) : Interactor<ImportFilterRules.Params>() {

    data class Params(
        val json: String,
        val overwrite: Boolean = false
    )

    override fun buildObservable(params: Params): Flowable<*> {
        return import(params.json, params.overwrite).toFlowable()
    }

    fun import(json: String, overwrite: Boolean = false): Single<FilterRuleRepository.MergeResult> {
        return Single.fromCallable {
            val parsedRules = filterRuleSerializer.deserialize(json)
                .filter { rule -> rule.isValidRule() }

            val result = if (overwrite) {
                val saved = filterRuleRepo.replaceAllRules(parsedRules)
                FilterRuleRepository.MergeResult(
                    importedCount = saved.size,
                    skippedCount = 0,
                    totalCount = saved.size
                )
            } else {
                filterRuleRepo.mergeRules(parsedRules)
            }

            evaluateSmsFilter.invalidateCache()
            result
        }
    }
}
