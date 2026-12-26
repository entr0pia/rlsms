package com.moez.QKSMS.feature.blocking

import android.content.Context
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkPresenter
import com.moez.QKSMS.common.util.Colors
import com.moez.QKSMS.extensions.asObservable
import com.moez.QKSMS.feature.blocking.messages.LegacyConversationItem
import com.moez.QKSMS.interactor.MarkUnblocked
import com.moez.QKSMS.interactor.RestoreBlockedMessage
import com.moez.QKSMS.manager.NotificationManager
import com.moez.QKSMS.model.BlockedMessage
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.repository.BlockedMessageRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.FilterRuleRepository
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import io.reactivex.Completable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.rxkotlin.withLatestFrom
import io.reactivex.schedulers.Schedulers
import javax.inject.Inject

class BlockingPresenter @Inject constructor(
    private val context: Context,
    colors: Colors,
    private val blockedMessageRepo: BlockedMessageRepository,
    private val filterRuleRepo: FilterRuleRepository,
    private val conversationRepo: ConversationRepository,
    private val restoreBlockedMessage: RestoreBlockedMessage,
    private val markUnblocked: MarkUnblocked,
    private val notificationManager: NotificationManager
) : QkPresenter<BlockingView, BlockingState>(BlockingState()) {

    init {
        disposables += colors.themeObservable()
                .subscribe { theme ->
                    newState { copy(themeColor = theme.theme, themeTextColor = theme.textPrimary) }
                }

        disposables += blockedMessageRepo.observeBlockedMessages()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { messages -> newState { copy(blockedMessages = messages) } }

        disposables += filterRuleRepo.observeRules(FilterAction.BLOCK)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { rules -> newState { copy(blacklistRules = rules) } }

        disposables += filterRuleRepo.observeRules(FilterAction.ALLOW)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { rules -> newState { copy(whitelistRules = rules) } }

        disposables += conversationRepo.getBlockedConversationsAsync()
                .asObservable()
                .map { conversations ->
                    conversations.map { LegacyConversationItem(it.id, it.getTitle()) }
                }
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { legacy -> newState { copy(legacyConversations = legacy) } }
    }

    override fun bindIntents(view: BlockingView) {
        super.bindIntents(view)

        view.tabSelectedIntent
                .autoDisposable(view.scope())
                .subscribe { tab ->
                    newState { copy(activeTab = tab) }
                    if (tab != 0) {
                        view.clearBlockedSelection()
                    }
                }

        view.fabClicksIntent
                .withLatestFrom(state) { _, current -> current.activeTab }
                .autoDisposable(view.scope())
                .subscribe { tab ->
                    val action = if (tab == 2) FilterAction.ALLOW else FilterAction.BLOCK
                    view.openRuleEditor(null, action)
                }

        view.optionsItemIntent
                .withLatestFrom(state) { itemId, current -> itemId to current }
                .autoDisposable(view.scope())
                .subscribe { (itemId, current) ->
                    when (itemId) {
                        R.id.sandbox -> view.openSandbox()
                        R.id.settings -> view.openSettings()
                        R.id.importRules -> view.launchImport()
                        R.id.exportRules -> view.launchExport()
                        R.id.clearAll -> {
                            if (current.blockedMessages.isNotEmpty()) {
                                view.showClearAllConfirmDialog(current.blockedMessages.size)
                            }
                        }
                        R.id.restore -> {
                            val ids = current.selectedBlockedIds.toList()
                            if (ids.isNotEmpty()) {
                                restoreBlocked(ids, view)
                                view.clearBlockedSelection()
                            }
                        }
                        R.id.delete -> {
                            val ids = current.selectedBlockedIds.toList()
                            if (ids.isNotEmpty()) {
                                view.showDeleteBlockedConfirmDialog(ids)
                            }
                        }
                    }
                }

        view.blockedMessageClicksIntent
                .autoDisposable(view.scope())
                .subscribe { message ->
                    markSeenAsync(message.id)
                    view.showBlockedMessageDetail(message, resolveRuleSummary(message))
                }

        view.blockedSelectionChangesIntent
                .autoDisposable(view.scope())
                .subscribe { selection ->
                    newState { copy(selectedBlockedIds = selection.toList()) }
                }

        view.restoreBlockedIntent
                .autoDisposable(view.scope())
                .subscribe { ids ->
                    if (ids.isNotEmpty()) {
                        restoreBlocked(ids, view)
                        view.clearBlockedSelection()
                    }
                }

        view.deleteBlockedIntent
                .autoDisposable(view.scope())
                .subscribe { ids ->
                    if (ids.isNotEmpty()) {
                        deleteBlocked(ids, view)
                        view.clearBlockedSelection()
                    }
                }

        view.clearAllBlockedConfirmedIntent
                .withLatestFrom(state) { _, current -> current.blockedMessages.map { it.id } }
                .autoDisposable(view.scope())
                .subscribe { ids ->
                    Completable.fromAction {
                        blockedMessageRepo.clearAll()
                        ids.forEach { notificationManager.cancelBlockedNotification(it) }
                    }
                            .subscribeOn(Schedulers.io())
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe { view.showToast(R.string.blocking_cleared_toast) }
                }

        view.ruleClicksIntent
                .autoDisposable(view.scope())
                .subscribe { rule ->
                    view.openRuleEditor(rule.id, rule.getActionEnum())
                }

        view.ruleToggleIntent
                .autoDisposable(view.scope())
                .subscribe { (rule, enabled) ->
                    Completable.fromAction { filterRuleRepo.setRuleEnabled(rule.id, enabled) }
                            .subscribeOn(Schedulers.io())
                            .subscribe()
                }

        view.ruleConvertActionIntent
                .autoDisposable(view.scope())
                .subscribe { rule ->
                    val target = if (rule.getActionEnum() == FilterAction.BLOCK) FilterAction.ALLOW else FilterAction.BLOCK
                    val updated = rule.copy(action = target.value)
                    Completable.fromAction { filterRuleRepo.saveRule(updated) }
                            .subscribeOn(Schedulers.io())
                            .subscribe()
                }

        view.ruleDeleteIntent
                .autoDisposable(view.scope())
                .subscribe { rule ->
                    val snapshot = rule.copy()
                    Completable.fromAction { filterRuleRepo.deleteRules(rule.id) }
                            .subscribeOn(Schedulers.io())
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe { view.showRuleUndoDeleteSnackbar(snapshot) }
                }

        view.ruleUndoDeleteIntent
                .autoDisposable(view.scope())
                .subscribe { rule ->
                    Completable.fromAction { filterRuleRepo.saveRule(rule.copy(id = 0)) }
                            .subscribeOn(Schedulers.io())
                            .subscribe()
                }

        view.legacyHeaderClicksIntent
                .autoDisposable(view.scope())
                .subscribe { newState { copy(legacyExpanded = !legacyExpanded) } }

        view.legacyUnblockAllConfirmedIntent
                .withLatestFrom(state) { _, current -> current.legacyConversations.map { it.id } }
                .autoDisposable(view.scope())
                .subscribe { ids ->
                    if (ids.isNotEmpty()) {
                        markUnblocked.execute(ids) {
                            AndroidSchedulers.mainThread().scheduleDirect {
                                view.showToast(R.string.blocking_legacy_unblocked_toast)
                            }
                        }
                    }
                }

        view.legacyUnblockSingleIntent
                .autoDisposable(view.scope())
                .subscribe { id ->
                    markUnblocked.execute(listOf(id)) {
                        AndroidSchedulers.mainThread().scheduleDirect {
                            view.showToast(R.string.blocking_legacy_unblocked_toast)
                        }
                    }
                }
    }

    fun openBlockedMessageById(view: BlockingView, blockedMessageId: Long) {
        if (blockedMessageId <= 0L) return
        view.switchToTab(0)
        Completable.fromAction { blockedMessageRepo.markSeen(blockedMessageId) }
                .subscribeOn(Schedulers.io())
                .subscribe()
        val message = blockedMessageRepo.getBlockedMessage(blockedMessageId) ?: return
        view.showBlockedMessageDetail(message, resolveRuleSummary(message))
    }

    private fun resolveRuleSummary(message: BlockedMessage): String? {
        val ruleId = message.matchedRuleId?.takeIf { it > 0L } ?: return null
        val rule = filterRuleRepo.getRule(ruleId) ?: return null
        return FilterModeLabels.formatRuleSummary(context, rule)
    }

    private fun restoreBlocked(ids: List<Long>, view: BlockingView) {
        restoreBlockedMessage.execute(RestoreBlockedMessage.Params(ids)) {
            AndroidSchedulers.mainThread().scheduleDirect {
                view.showToast(R.string.blocking_restored_toast)
            }
        }
    }

    private fun deleteBlocked(ids: List<Long>, view: BlockingView) {
        Completable.fromAction {
            blockedMessageRepo.deleteBlockedMessages(*ids.toLongArray())
            ids.forEach { notificationManager.cancelBlockedNotification(it) }
        }
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe { view.showToast(R.string.blocking_deleted_toast) }
    }

    private fun markSeenAsync(id: Long) {
        Completable.fromAction { blockedMessageRepo.markSeen(id) }
                .subscribeOn(Schedulers.io())
                .subscribe()
    }

}
