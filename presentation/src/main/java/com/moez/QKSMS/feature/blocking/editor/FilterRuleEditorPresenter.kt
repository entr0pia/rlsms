package com.moez.QKSMS.feature.blocking.editor

import android.content.Context
import com.moez.QKSMS.R
import com.moez.QKSMS.blocking.PatternValidationError
import com.moez.QKSMS.common.base.QkPresenter
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.interactor.EvaluateSmsFilter
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.moez.QKSMS.model.FilterRule
import com.moez.QKSMS.repository.FilterRuleRepository
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import io.reactivex.Completable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.rxkotlin.withLatestFrom
import io.reactivex.schedulers.Schedulers
import javax.inject.Inject

class FilterRuleEditorPresenter @Inject constructor(
    private val context: Context,
    colors: Colors,
    private val filterRuleRepo: FilterRuleRepository,
    private val evaluateSmsFilter: EvaluateSmsFilter
) : QkPresenter<FilterRuleEditorView, FilterRuleEditorState>(FilterRuleEditorState()) {

    private var originalEnabled: Boolean = true
    private var originalCreatedAt: Long = 0L
    private var initialized: Boolean = false

    init {
        disposables += colors.themeObservable()
                .subscribe { theme -> newState { copy(themeColor = theme.theme) } }
    }

    fun initialize(ruleId: Long?, initialAction: FilterAction) {
        if (initialized) return
        initialized = true

        val existing = ruleId?.takeIf { it > 0L }?.let { filterRuleRepo.getRule(it) }
        if (existing != null) {
            originalEnabled = existing.enabled
            originalCreatedAt = existing.createdAt
            val startTab = if (existing.hasSenderCondition()) EditorTab.SENDER else EditorTab.BODY
            newState {
                copy(
                        ruleId = existing.id,
                        action = existing.getActionEnum(),
                        activeTab = startTab,
                        senderMode = existing.getSenderModeEnum() ?: FilterMode.CONTAINS,
                        senderPattern = existing.senderPattern.orEmpty(),
                        senderCaseSensitive = existing.senderCaseSensitive,
                        bodyMode = existing.getBodyModeEnum() ?: FilterMode.CONTAINS,
                        bodyPattern = existing.bodyPattern.orEmpty(),
                        bodyCaseSensitive = existing.bodyCaseSensitive,
                        errorMessage = null
                )
            }
        } else {
            newState { copy(ruleId = null, action = initialAction, activeTab = EditorTab.SENDER) }
        }
    }

    override fun bindIntents(view: FilterRuleEditorView) {
        super.bindIntents(view)

        view.tabClicksIntent
                .withLatestFrom(state) { tab, current -> tab to current }
                .autoDisposable(view.scope())
                .subscribe { (tab, current) ->
                    if (tab != current.activeTab) {
                        newState { copy(activeTab = tab, errorMessage = null) }
                        val text = if (tab == EditorTab.SENDER) current.senderPattern else current.bodyPattern
                        view.setPatternText(text)
                    }
                }

        view.patternChangedIntent
                .withLatestFrom(state) { text, current -> text to current.activeTab }
                .autoDisposable(view.scope())
                .subscribe { (text, tab) ->
                    newState {
                        if (tab == EditorTab.SENDER) {
                            copy(senderPattern = text, errorMessage = null)
                        } else {
                            copy(bodyPattern = text, errorMessage = null)
                        }
                    }
                }

        view.modeClicksIntent
                .withLatestFrom(state) { _, current ->
                    if (current.activeTab == EditorTab.SENDER) current.senderMode else current.bodyMode
                }
                .autoDisposable(view.scope())
                .subscribe { mode -> view.showModePicker(mode) }

        view.modeSelectedIntent
                .withLatestFrom(state) { mode, current -> mode to current.activeTab }
                .autoDisposable(view.scope())
                .subscribe { (mode, tab) ->
                    newState {
                        if (tab == EditorTab.SENDER) {
                            copy(senderMode = mode, errorMessage = null)
                        } else {
                            copy(bodyMode = mode, errorMessage = null)
                        }
                    }
                }

        view.caseToggleIntent
                .autoDisposable(view.scope())
                .subscribe {
                    newState {
                        if (activeTab == EditorTab.SENDER) {
                            copy(senderCaseSensitive = !senderCaseSensitive)
                        } else {
                            copy(bodyCaseSensitive = !bodyCaseSensitive)
                        }
                    }
                }

        view.contactPickedIntent
                .autoDisposable(view.scope())
                .subscribe { number ->
                    val trimmed = number.trim()
                    newState {
                        copy(
                                activeTab = EditorTab.SENDER,
                                senderPattern = trimmed,
                                senderMode = if (senderPattern.isBlank()) FilterMode.EQUALS else senderMode,
                                errorMessage = null
                        )
                    }
                    view.setPatternText(trimmed)
                }

        view.optionsItemIntent
                .withLatestFrom(state) { itemId, current -> itemId to current }
                .autoDisposable(view.scope())
                .subscribe { (itemId, current) ->
                    when (itemId) {
                        R.id.save -> saveRule(current, view)
                        R.id.toggleAction -> {
                            val toggled = if (current.action == FilterAction.BLOCK) FilterAction.ALLOW else FilterAction.BLOCK
                            newState { copy(action = toggled) }
                        }
                        R.id.deleteRule -> {
                            val id = current.ruleId ?: return@subscribe
                            Completable.fromAction { filterRuleRepo.deleteRules(id) }
                                    .subscribeOn(Schedulers.io())
                                    .observeOn(AndroidSchedulers.mainThread())
                                    .subscribe { view.showDeletedAndClose() }
                        }
                    }
                }
    }

    private fun saveRule(current: FilterRuleEditorState, view: FilterRuleEditorView) {
        val sp = current.senderPattern.trim()
        val bp = current.bodyPattern.trim()

        if (sp.isEmpty() && bp.isEmpty()) {
            newState { copy(errorMessage = context.getString(R.string.blocking_rule_empty_error)) }
            return
        }

        if (sp.isNotEmpty()) {
            val err = evaluateSmsFilter.validatePatternError(current.senderMode, sp)
            if (err != null) {
                val localized = localizeValidationError(err)
                newState {
                    copy(
                            activeTab = EditorTab.SENDER,
                            errorMessage = context.getString(R.string.blocking_rule_invalid_sender_regex, localized)
                    )
                }
                view.setPatternText(sp)
                return
            }
        }

        if (bp.isNotEmpty()) {
            val err = evaluateSmsFilter.validatePatternError(current.bodyMode, bp)
            if (err != null) {
                val localized = localizeValidationError(err)
                newState {
                    copy(
                            activeTab = EditorTab.BODY,
                            errorMessage = context.getString(R.string.blocking_rule_invalid_body_regex, localized)
                    )
                }
                view.setPatternText(bp)
                return
            }
        }

        val rule = FilterRule(
                id = current.ruleId ?: 0L,
                action = current.action.value,
                enabled = originalEnabled,
                senderMode = if (sp.isNotEmpty()) current.senderMode.value else null,
                senderPattern = sp.ifEmpty { null },
                senderCaseSensitive = current.senderCaseSensitive,
                bodyMode = if (bp.isNotEmpty()) current.bodyMode.value else null,
                bodyPattern = bp.ifEmpty { null },
                bodyCaseSensitive = current.bodyCaseSensitive,
                createdAt = if (originalCreatedAt > 0L) originalCreatedAt else System.currentTimeMillis()
        )

        Completable.fromAction { filterRuleRepo.saveRule(rule) }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { view.showSavedAndClose() }
    }

    private fun localizeValidationError(error: PatternValidationError): String = when (error) {
        is PatternValidationError.Empty -> context.getString(R.string.blocking_rule_pattern_empty)
        is PatternValidationError.TooLong -> context.getString(R.string.blocking_rule_pattern_too_long, error.maxLength)
        is PatternValidationError.InvalidRegex -> error.detail?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.blocking_rule_pattern_invalid_regex)
    }

}
