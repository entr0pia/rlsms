package com.moez.QKSMS.feature.blocking

import android.content.Context
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.viewpager.widget.ViewPager
import com.bluelinelabs.conductor.RouterTransaction
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.rxbinding2.view.clicks
import com.moez.QKSMS.R
import com.moez.QKSMS.common.QkChangeHandler
import com.moez.QKSMS.common.base.QkController
import com.moez.QKSMS.common.util.DateFormatter
import com.moez.QKSMS.common.util.extensions.makeToast
import com.moez.QKSMS.common.util.extensions.resolveThemeAttribute
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.common.util.extensions.setTint
import com.moez.QKSMS.feature.blocking.editor.FilterRuleEditorController
import com.moez.QKSMS.feature.blocking.messages.BlockedMessageDetailDialog
import com.moez.QKSMS.feature.blocking.messages.BlockedMessagesAdapter
import com.moez.QKSMS.feature.blocking.messages.LegacyBlockedConversationsAdapter
import com.moez.QKSMS.feature.blocking.rules.FilterRulesAdapter
import com.moez.QKSMS.feature.blocking.sandbox.FilterSandboxController
import com.moez.QKSMS.feature.blocking.settings.BlockingSettingsController
import com.moez.QKSMS.injection.appComponent
import com.moez.QKSMS.model.BlockedMessage
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterRule
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.blocking_activity.*
import kotlinx.android.synthetic.main.blocking_controller.*
import kotlinx.android.synthetic.main.blocking_messages_tab.view.*
import kotlinx.android.synthetic.main.blocking_rules_tab.view.*
import javax.inject.Inject

class BlockingController : QkController<BlockingView, BlockingState, BlockingPresenter>, BlockingView {

    constructor() : super() {
        appComponent.inject(this)
        retainViewMode = RetainViewMode.RETAIN_DETACH
        layoutRes = R.layout.blocking_controller
    }

    constructor(initialBlockedMessageId: Long) : this() {
        args.putLong(ARG_INITIAL_BLOCKED_ID, initialBlockedMessageId)
    }

    companion object {
        private const val ARG_INITIAL_BLOCKED_ID = "initialBlockedMessageId"
    }

    @Inject lateinit var context: Context
    @Inject lateinit var dateFormatter: DateFormatter
    @Inject lateinit var backupHelper: FilterRuleBackupHelper
    @Inject lateinit var blockedMessagesAdapter: BlockedMessagesAdapter
    @Inject lateinit var blacklistAdapter: FilterRulesAdapter
    @Inject lateinit var whitelistAdapter: FilterRulesAdapter
    @Inject lateinit var legacyAdapter: LegacyBlockedConversationsAdapter
    @Inject override lateinit var presenter: BlockingPresenter

    override val tabSelectedIntent: Subject<Int> = PublishSubject.create()
    override val fabClicksIntent: Subject<Unit> = PublishSubject.create()
    override val optionsItemIntent: Subject<Int> = PublishSubject.create()
    override val blockedMessageClicksIntent: Observable<BlockedMessage> by lazy { blockedMessagesAdapter.clicks }
    override val blockedSelectionChangesIntent: Observable<List<Long>> by lazy { blockedMessagesAdapter.selectionChanges }
    override val restoreBlockedIntent: Subject<List<Long>> = PublishSubject.create()
    override val deleteBlockedIntent: Subject<List<Long>> = PublishSubject.create()
    override val clearAllBlockedConfirmedIntent: Subject<Unit> = PublishSubject.create()
    override val ruleClicksIntent: Observable<FilterRule> by lazy {
        Observable.merge(blacklistAdapter.ruleClicks, whitelistAdapter.ruleClicks)
    }
    override val ruleToggleIntent: Observable<Pair<FilterRule, Boolean>> by lazy {
        Observable.merge(blacklistAdapter.ruleToggleClicks, whitelistAdapter.ruleToggleClicks)
    }
    override val ruleConvertActionIntent: Subject<FilterRule> = PublishSubject.create()
    override val ruleDeleteIntent: Subject<FilterRule> = PublishSubject.create()
    override val ruleUndoDeleteIntent: Subject<FilterRule> = PublishSubject.create()
    override val legacyHeaderClicksIntent: Subject<Unit> = PublishSubject.create()
    override val legacyUnblockAllConfirmedIntent: Subject<Unit> = PublishSubject.create()
    override val legacyUnblockSingleIntent: Observable<Long> by lazy { legacyAdapter.unblockClicks }

    private var blockedTabView: View? = null
    private var blacklistTabView: View? = null
    private var whitelistTabView: View? = null
    private var lastState: BlockingState = BlockingState()
    private val ioDisposables = CompositeDisposable()
    private val viewDisposables = CompositeDisposable()
    private var importLauncher: ActivityResultLauncher<Array<String>>? = null
    private var exportLauncher: ActivityResultLauncher<String>? = null
    private var pendingInitialBlockedId: Long = -1L

    override fun onContextAvailable(context: Context) {
        super.onContextAvailable(context)
        val act = themedActivity ?: return
        importLauncher?.unregister()
        exportLauncher?.unregister()
        importLauncher = act.activityResultRegistry.register(
                "blocking_home_import",
                ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            val currentActivity = activity ?: return@register
            if (uri != null) {
                backupHelper.showImportModeDialog(currentActivity, uri, ioDisposables) { msg ->
                    view?.let { Snackbar.make(it, msg, Snackbar.LENGTH_SHORT).show() }
                }
            }
        }
        exportLauncher = act.activityResultRegistry.register(
                "blocking_home_export",
                ActivityResultContracts.CreateDocument()
        ) { uri: Uri? ->
            if (uri != null) {
                backupHelper.performExport(uri, ioDisposables) { msg ->
                    view?.let { Snackbar.make(it, msg, Snackbar.LENGTH_SHORT).show() }
                }
            }
        }
    }

    override fun onViewCreated() {
        super.onViewCreated()
        pendingInitialBlockedId = args.getLong(ARG_INITIAL_BLOCKED_ID, -1L)
        args.putLong(ARG_INITIAL_BLOCKED_ID, -1L)

        val themedContext = containerView?.context ?: activity ?: context
        val inflater = LayoutInflater.from(themedContext)
        val blockedView = inflater.inflate(R.layout.blocking_messages_tab, viewPager, false).also { blockedTabView = it }
        val blacklistView = inflater.inflate(R.layout.blocking_rules_tab, viewPager, false).also { blacklistTabView = it }
        val whitelistView = inflater.inflate(R.layout.blocking_rules_tab, viewPager, false).also { whitelistTabView = it }

        blockedMessagesAdapter.emptyView = blockedView.messagesEmpty
        blockedView.messagesList.adapter = blockedMessagesAdapter
        blockedView.legacyList.adapter = legacyAdapter
        blockedView.legacyBannerHeader.setOnClickListener { legacyHeaderClicksIntent.onNext(Unit) }
        blockedView.legacyUnblockAll.setOnClickListener {
            if (lastState.legacyConversations.isNotEmpty()) {
                showLegacyUnblockConfirmDialog(lastState.legacyConversations.size)
            }
        }

        blacklistView.rulesEmpty.setText(R.string.blocking_blacklist_empty)
        blacklistAdapter.emptyView = blacklistView.rulesEmpty
        blacklistView.rulesList.adapter = blacklistAdapter

        whitelistView.rulesEmpty.setText(R.string.blocking_whitelist_empty)
        whitelistAdapter.emptyView = whitelistView.rulesEmpty
        whitelistView.rulesList.adapter = whitelistAdapter

        blacklistAdapter.ruleLongClicks.subscribe { (rule, anchor) -> showRulePopupMenu(rule, anchor) }
                .let(viewDisposables::add)
        whitelistAdapter.ruleLongClicks.subscribe { (rule, anchor) -> showRulePopupMenu(rule, anchor) }
                .let(viewDisposables::add)

        viewPager.adapter = BlockingPagerAdapter(themedContext, listOf(blockedView, blacklistView, whitelistView))
        viewPager.offscreenPageLimit = 2
        tabLayout.setupWithViewPager(viewPager)
        viewPager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
            override fun onPageSelected(position: Int) {
                tabSelectedIntent.onNext(position)
            }
        })

        fab.clicks().subscribe { fabClicksIntent.onNext(Unit) }.let(viewDisposables::add)
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        setTitle(R.string.blocking_title)
        showBackButton(true)
        setHasOptionsMenu(true)
        updateToolbarMenu(lastState)

        if (pendingInitialBlockedId > 0L) {
            val id = pendingInitialBlockedId
            pendingInitialBlockedId = -1L
            presenter.openBlockedMessageById(this, id)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        inflater.inflate(R.menu.blocking_home, menu)
        updateToolbarMenu(lastState)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        optionsItemIntent.onNext(item.itemId)
        return true
    }

    override fun handleBack(): Boolean {
        if (lastState.selectedBlockedIds.isNotEmpty()) {
            clearBlockedSelection()
            return true
        }
        return super.handleBack()
    }

    override fun render(state: BlockingState) {
        lastState = state

        if (state.themeColor != 0) {
            val textSecondary = (view?.context ?: activity)?.resolveThemeColor(android.R.attr.textColorSecondary)
                    ?: state.themeColor
            tabLayout.setTabTextColors(textSecondary, state.themeColor)
            tabLayout.setSelectedTabIndicatorColor(state.themeColor)
            fab.setBackgroundTint(state.themeColor)
            fab.setTint(state.themeTextColor)
            blockedTabView?.legacyUnblockAll?.setTextColor(state.themeColor)
        }

        blockedMessagesAdapter.data = state.blockedMessages
        blacklistAdapter.data = state.blacklistRules
        whitelistAdapter.data = state.whitelistRules
        legacyAdapter.data = state.legacyConversations

        blockedTabView?.let { bv ->
            bv.legacyBanner.isVisible = state.legacyConversations.isNotEmpty()
            bv.legacyBannerTitle.text = context.getString(
                    R.string.blocking_legacy_banner_title,
                    state.legacyConversations.size
            )
            bv.legacyList.isVisible = state.legacyExpanded && state.legacyConversations.isNotEmpty()
            bv.legacyExpandIcon.rotation = if (state.legacyExpanded) 180f else 0f
        }

        val showFab = state.activeTab == 1 || state.activeTab == 2
        if (showFab && !fab.isVisible) {
            fab.visibility = View.VISIBLE
            fab.scaleX = 0.8f
            fab.scaleY = 0.8f
            fab.alpha = 0f
            fab.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).start()
        } else if (!showFab && fab.isVisible) {
            fab.animate().scaleX(0.8f).scaleY(0.8f).alpha(0f).setDuration(120)
                    .withEndAction { fab?.visibility = View.GONE }.start()
        }

        val selectedCount = state.selectedBlockedIds.size
        setTitle(when (selectedCount) {
            0 -> context.getString(R.string.blocking_title)
            else -> context.getString(R.string.main_title_selected, selectedCount)
        })
        updateToolbarMenu(state)
    }

    private fun updateToolbarMenu(state: BlockingState) {
        val menu = themedActivity?.toolbar?.menu ?: return
        val selecting = state.selectedBlockedIds.isNotEmpty() && state.activeTab == 0
        val textSecondary = (view?.context ?: activity)?.resolveThemeColor(android.R.attr.textColorSecondary) ?: 0

        menu.findItem(R.id.restore)?.apply {
            isVisible = selecting
            if (textSecondary != 0) icon?.setTint(textSecondary)
        }
        menu.findItem(R.id.delete)?.apply {
            isVisible = selecting
            if (textSecondary != 0) icon?.setTint(textSecondary)
        }
        menu.findItem(R.id.sandbox)?.apply {
            isVisible = !selecting
            if (textSecondary != 0) icon?.setTint(textSecondary)
        }
        menu.findItem(R.id.settings)?.isVisible = !selecting
        menu.findItem(R.id.importRules)?.isVisible = !selecting
        menu.findItem(R.id.exportRules)?.isVisible = !selecting
        menu.findItem(R.id.clearAll)?.isVisible =
                !selecting && state.activeTab == 0 && state.blockedMessages.isNotEmpty()
    }

    private fun showRulePopupMenu(rule: FilterRule, anchor: View) {
        val popupThemeRes = anchor.context.resolveThemeAttribute(R.attr.blockingPopupTheme, R.style.BlockingPopupTheme)
        val wrapper = ContextThemeWrapper(anchor.context, popupThemeRes)
        val popup = PopupMenu(wrapper, anchor)
        popup.menu.add(0, 1, 0, R.string.blocking_action_edit)
        val convertLabel = if (rule.getActionEnum() == FilterAction.BLOCK) {
            R.string.blocking_rule_convert_to_allow
        } else {
            R.string.blocking_rule_convert_to_block
        }
        popup.menu.add(0, 2, 1, convertLabel)
        popup.menu.add(0, 3, 2, R.string.blocking_rule_delete)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> openRuleEditor(rule.id, rule.getActionEnum())
                2 -> ruleConvertActionIntent.onNext(rule)
                3 -> ruleDeleteIntent.onNext(rule)
            }
            true
        }
        popup.show()
    }

    fun openBlockedMessageById(blockedMessageId: Long) {
        if (isAttached) {
            presenter.openBlockedMessageById(this, blockedMessageId)
        } else {
            pendingInitialBlockedId = blockedMessageId
        }
    }

    override fun showBlockedMessageDetail(message: BlockedMessage, resolvedRuleSummary: String?) {
        val act = activity ?: return
        BlockedMessageDetailDialog.show(
                activity = act,
                message = message,
                dateFormatter = dateFormatter,
                resolvedRuleSummary = resolvedRuleSummary,
                onRestore = { restoreBlockedIntent.onNext(listOf(it.id)) },
                onDelete = { deleteBlockedIntent.onNext(listOf(it.id)) }
        )
    }

    override fun showClearAllConfirmDialog(count: Int) {
        val act = activity ?: return
        AlertDialog.Builder(act)
                .setTitle(R.string.blocking_clear_all_title)
                .setMessage(act.getString(R.string.blocking_clear_all_message, count))
                .setNegativeButton(R.string.button_cancel, null)
                .setPositiveButton(R.string.button_delete) { _, _ -> clearAllBlockedConfirmedIntent.onNext(Unit) }
                .show()
    }

    override fun showDeleteBlockedConfirmDialog(ids: List<Long>) {
        val act = activity ?: return
        val count = ids.size
        AlertDialog.Builder(act)
                .setTitle(R.string.blocking_delete_blocked_message_title)
                .setMessage(act.resources.getQuantityString(R.plurals.blocking_delete_blocked_message_body, count, count))
                .setNegativeButton(R.string.button_cancel, null)
                .setPositiveButton(R.string.button_delete) { _, _ -> deleteBlockedIntent.onNext(ids) }
                .show()
    }

    override fun showLegacyUnblockConfirmDialog(count: Int) {
        val act = activity ?: return
        AlertDialog.Builder(act)
                .setTitle(R.string.blocking_legacy_unblock_confirm_title)
                .setMessage(act.getString(R.string.blocking_legacy_unblock_confirm_message, count))
                .setNegativeButton(R.string.button_cancel, null)
                .setPositiveButton(R.string.info_unblock) { _, _ -> legacyUnblockAllConfirmedIntent.onNext(Unit) }
                .show()
    }

    override fun showRuleUndoDeleteSnackbar(rule: FilterRule) {
        val root = view ?: return
        Snackbar.make(root, R.string.blocking_rule_deleted_toast, Snackbar.LENGTH_LONG).apply {
            setAction(R.string.blocking_action_undo) { ruleUndoDeleteIntent.onNext(rule) }
            if (lastState.themeColor != 0) {
                setActionTextColor(lastState.themeColor)
            }
            show()
        }
    }

    override fun showToast(messageRes: Int) {
        context.makeToast(messageRes)
    }

    override fun clearBlockedSelection() {
        blockedMessagesAdapter.clearSelection()
    }

    override fun openRuleEditor(ruleId: Long?, action: FilterAction) {
        router.pushController(RouterTransaction.with(FilterRuleEditorController(ruleId, action))
                .pushChangeHandler(QkChangeHandler())
                .popChangeHandler(QkChangeHandler()))
    }

    override fun openSandbox() {
        router.pushController(RouterTransaction.with(FilterSandboxController())
                .pushChangeHandler(QkChangeHandler())
                .popChangeHandler(QkChangeHandler()))
    }

    override fun openSettings() {
        router.pushController(RouterTransaction.with(BlockingSettingsController())
                .pushChangeHandler(QkChangeHandler())
                .popChangeHandler(QkChangeHandler()))
    }

    override fun launchImport() {
        importLauncher?.launch(FilterRuleBackupHelper.IMPORT_MIME_TYPES)
    }

    override fun launchExport() {
        exportLauncher?.launch(FilterRuleBackupHelper.DEFAULT_EXPORT_FILENAME)
    }

    override fun switchToTab(index: Int) {
        viewPager?.currentItem = index
    }

    override fun onDestroyView(view: View) {
        viewDisposables.clear()
        blockedTabView = null
        blacklistTabView = null
        whitelistTabView = null
        super.onDestroyView(view)
    }

    override fun onDestroy() {
        importLauncher?.unregister()
        exportLauncher?.unregister()
        ioDisposables.clear()
        super.onDestroy()
    }

}
