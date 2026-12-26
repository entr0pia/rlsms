package com.moez.QKSMS.feature.blocking.sandbox

import android.content.Context
import com.moez.QKSMS.common.base.QkPresenter
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.feature.blocking.FilterModeLabels
import com.moez.QKSMS.interactor.EvaluateSmsFilter
import com.moez.QKSMS.model.FilterResult
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.rxkotlin.Observables
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.rxkotlin.withLatestFrom
import io.reactivex.schedulers.Schedulers
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class FilterSandboxPresenter @Inject constructor(
    private val context: Context,
    colors: Colors,
    private val evaluateSmsFilter: EvaluateSmsFilter
) : QkPresenter<FilterSandboxView, FilterSandboxState>(FilterSandboxState()) {

    init {
        disposables += colors.themeObservable()
                .subscribe { theme -> newState { copy(themeColor = theme.theme) } }
    }

    override fun bindIntents(view: FilterSandboxView) {
        super.bindIntents(view)

        val inputs: Observable<Pair<String, String>> = Observables.combineLatest(
                view.senderChangedIntent.startWith(""),
                view.bodyChangedIntent.startWith("")
        )

        inputs
                .doOnNext { (sender, body) -> newState { copy(sender = sender, body = body) } }
                .debounce(150, TimeUnit.MILLISECONDS)
                .observeOn(Schedulers.io())
                .map { (sender, body) -> evaluateSmsFilter.evaluate(sender, body) }
                .observeOn(AndroidSchedulers.mainThread())
                .autoDisposable(view.scope())
                .subscribe { result ->
                    when (result) {
                        is FilterResult.Block -> {
                            newState {
                                copy(
                                        result = result,
                                        matchedRuleId = result.matchedRule.id,
                                        matchedRuleAction = result.matchedRule.getActionEnum(),
                                        matchedRuleSummary = FilterModeLabels.formatRuleSummary(context, result.matchedRule)
                                )
                            }
                        }

                        is FilterResult.Allow -> {
                            val rule = result.matchedRule
                            newState {
                                copy(
                                        result = result,
                                        matchedRuleId = rule?.id,
                                        matchedRuleAction = rule?.getActionEnum(),
                                        matchedRuleSummary = rule?.let { FilterModeLabels.formatRuleSummary(context, it) }
                                )
                            }
                        }
                    }
                }

        view.matchedRuleClicksIntent
                .withLatestFrom(state) { _, current -> current }
                .autoDisposable(view.scope())
                .subscribe { current ->
                    val ruleId = current.matchedRuleId ?: return@subscribe
                    val action = current.matchedRuleAction ?: return@subscribe
                    view.openRuleEditor(ruleId, action)
                }
    }

}
