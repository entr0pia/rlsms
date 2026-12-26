package com.moez.QKSMS.feature.blocking

import com.moez.QKSMS.common.base.QkViewContract
import com.moez.QKSMS.model.BlockedMessage
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterRule
import io.reactivex.Observable

interface BlockingView : QkViewContract<BlockingState> {

    val tabSelectedIntent: Observable<Int>
    val fabClicksIntent: Observable<Unit>
    val optionsItemIntent: Observable<Int>
    val blockedMessageClicksIntent: Observable<BlockedMessage>
    val blockedSelectionChangesIntent: Observable<List<Long>>
    val restoreBlockedIntent: Observable<List<Long>>
    val deleteBlockedIntent: Observable<List<Long>>
    val clearAllBlockedConfirmedIntent: Observable<Unit>
    val ruleClicksIntent: Observable<FilterRule>
    val ruleToggleIntent: Observable<Pair<FilterRule, Boolean>>
    val ruleConvertActionIntent: Observable<FilterRule>
    val ruleDeleteIntent: Observable<FilterRule>
    val ruleUndoDeleteIntent: Observable<FilterRule>
    val legacyHeaderClicksIntent: Observable<Unit>
    val legacyUnblockAllConfirmedIntent: Observable<Unit>
    val legacyUnblockSingleIntent: Observable<Long>

    fun showBlockedMessageDetail(message: BlockedMessage, resolvedRuleSummary: String? = null)
    fun showClearAllConfirmDialog(count: Int)
    fun showDeleteBlockedConfirmDialog(ids: List<Long>)
    fun showLegacyUnblockConfirmDialog(count: Int)
    fun showRuleUndoDeleteSnackbar(rule: FilterRule)
    fun showToast(messageRes: Int)
    fun clearBlockedSelection()
    fun openRuleEditor(ruleId: Long?, action: FilterAction)
    fun openSandbox()
    fun openSettings()
    fun launchImport()
    fun launchExport()
    fun switchToTab(index: Int)

}
