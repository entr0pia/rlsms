package com.moez.QKSMS.feature.blocking.editor

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.text.InputType
import android.view.Gravity
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.isVisible
import com.jakewharton.rxbinding2.view.clicks
import com.jakewharton.rxbinding2.widget.textChanges
import com.moez.QKSMS.R
import com.moez.QKSMS.common.MenuItem as QkMenuItem
import com.moez.QKSMS.common.QkDialog
import com.moez.QKSMS.common.base.QkController
import com.moez.QKSMS.common.util.extensions.makeToast
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.common.util.extensions.setBackgroundTint
import com.moez.QKSMS.feature.blocking.FilterModeLabels
import com.moez.QKSMS.injection.appComponent
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterMode
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import kotlinx.android.synthetic.main.blocking_activity.*
import kotlinx.android.synthetic.main.filter_rule_editor_controller.*
import javax.inject.Inject

class FilterRuleEditorController :
    QkController<FilterRuleEditorView, FilterRuleEditorState, FilterRuleEditorPresenter>,
    FilterRuleEditorView {

    constructor() : super() {
        appComponent.inject(this)
        layoutRes = R.layout.filter_rule_editor_controller
    }

    constructor(ruleId: Long?, action: FilterAction) : this() {
        args.putLong(ARG_RULE_ID, ruleId ?: -1L)
        args.putInt(ARG_ACTION, action.value)
    }

    companion object {
        private const val ARG_RULE_ID = "ruleId"
        private const val ARG_ACTION = "action"
        private const val REQUEST_PICK_CONTACT = 7101
    }

    @Inject lateinit var context: Context
    @Inject lateinit var modeDialog: QkDialog
    @Inject override lateinit var presenter: FilterRuleEditorPresenter

    override val tabClicksIntent: Subject<EditorTab> = PublishSubject.create()
    override val patternChangedIntent: Subject<String> = PublishSubject.create()
    override val modeClicksIntent: Observable<Unit> by lazy { modeRow.clicks().map { Unit } }
    override val modeSelectedIntent: Subject<FilterMode> = PublishSubject.create()
    override val caseToggleIntent: Observable<Unit> by lazy { caseRow.clicks().map { Unit } }
    override val optionsItemIntent: Subject<Int> = PublishSubject.create()
    override val contactPickedIntent: Subject<String> = PublishSubject.create()

    private var suppressTextEvent = false
    private var appliedTab: EditorTab? = null
    private var lastState: FilterRuleEditorState = FilterRuleEditorState()
    private val viewDisposables = CompositeDisposable()

    override fun onViewCreated() {
        super.onViewCreated()
        val ruleId = args.getLong(ARG_RULE_ID, -1L).takeIf { it > 0L }
        val action = FilterAction.fromValue(args.getInt(ARG_ACTION, FilterAction.BLOCK.value))
        presenter.initialize(ruleId, action)

        tabSender.setOnClickListener { tabClicksIntent.onNext(EditorTab.SENDER) }
        tabBody.setOnClickListener { tabClicksIntent.onNext(EditorTab.BODY) }
        pickContactButton.setOnClickListener { launchContactPicker() }

        patternInput.textChanges()
                .skipInitialValue()
                .subscribe { text ->
                    if (!suppressTextEvent) {
                        patternChangedIntent.onNext(text.toString())
                    }
                }
                .let(viewDisposables::add)

        modeDialog.setTitle(R.string.blocking_rule_mode_title)
        modeDialog.adapter.data = FilterModeLabels.allModes.map { mode ->
            QkMenuItem(FilterModeLabels.label(context, mode), mode.value)
        }
        modeDialog.adapter.menuItemClicks.subscribe { value ->
            FilterMode.fromValue(value)?.let(modeSelectedIntent::onNext)
        }.let(viewDisposables::add)
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        showBackButton(true)
        setHasOptionsMenu(true)
        updateHeader(lastState)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        inflater.inflate(R.menu.filter_rule_editor, menu)
        updateMenu(lastState)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        optionsItemIntent.onNext(item.itemId)
        return true
    }

    override fun render(state: FilterRuleEditorState) {
        val ctx = view?.context ?: return
        val tabChanged = appliedTab != state.activeTab
        lastState = state

        updateHeader(state)
        updateMenu(state)

        val secondary = ctx.resolveThemeColor(android.R.attr.textColorSecondary)
        val theme = if (state.themeColor != 0) state.themeColor else secondary
        val isSender = state.activeTab == EditorTab.SENDER

        tabSenderText.setTextColor(if (isSender) theme else secondary)
        tabSenderIndicator.isVisible = isSender
        tabSenderIndicator.setBackgroundColor(theme)
        tabSenderDot.isVisible = state.senderPattern.isNotBlank()
        tabSenderDot.setBackgroundTint(theme)

        tabBodyText.setTextColor(if (!isSender) theme else secondary)
        tabBodyIndicator.isVisible = !isSender
        tabBodyIndicator.setBackgroundColor(theme)
        tabBodyDot.isVisible = state.bodyPattern.isNotBlank()
        tabBodyDot.setBackgroundTint(theme)

        val currentPattern = if (isSender) state.senderPattern else state.bodyPattern
        if (tabChanged) {
            appliedTab = state.activeTab
            val paddingLeft = patternInput.paddingLeft
            val paddingTop = patternInput.paddingTop
            val paddingRight = patternInput.paddingRight
            val paddingBottom = patternInput.paddingBottom
            suppressTextEvent = true
            try {
                if (isSender) {
                    patternInput.setBackgroundResource(R.drawable.rounded_rectangle_24dp)
                    patternInput.setHint(R.string.blocking_rule_sender_hint)
                    patternInput.inputType = InputType.TYPE_CLASS_TEXT
                    patternInput.minLines = 1
                    patternInput.maxLines = 2
                    patternInput.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                } else {
                    patternInput.setBackgroundResource(R.drawable.rounded_rectangle_22dp)
                    patternInput.setHint(R.string.blocking_rule_body_hint)
                    patternInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    patternInput.minLines = 3
                    patternInput.maxLines = 6
                    patternInput.gravity = Gravity.TOP or Gravity.START
                }
                patternInput.setBackgroundTint(ctx.resolveThemeColor(R.attr.bubbleColor))
                patternInput.setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom)
                patternInput.setText(currentPattern)
                patternInput.setSelection(currentPattern.length)
            } finally {
                suppressTextEvent = false
            }
        } else if (patternInput.text.toString() != currentPattern) {
            setPatternText(currentPattern)
        }

        val currentMode = if (isSender) state.senderMode else state.bodyMode
        modeSummary.text = FilterModeLabels.label(context, currentMode)

        val currentCase = if (isSender) state.senderCaseSensitive else state.bodyCaseSensitive
        caseSwitch.isChecked = currentCase

        errorText.text = state.errorMessage
        errorText.isVisible = !state.errorMessage.isNullOrBlank()
        pickContactButton.isVisible = isSender
    }

    private fun updateHeader(state: FilterRuleEditorState) {
        val isEdit = state.ruleId != null
        val isBlock = state.action == FilterAction.BLOCK
        setTitle(when {
            !isEdit && isBlock -> R.string.blocking_rule_editor_new_block
            isEdit && isBlock -> R.string.blocking_rule_editor_edit_block
            !isEdit && !isBlock -> R.string.blocking_rule_editor_new_allow
            else -> R.string.blocking_rule_editor_edit_allow
        })
    }

    private fun updateMenu(state: FilterRuleEditorState) {
        val menu = themedActivity?.toolbar?.menu ?: return
        menu.findItem(R.id.toggleAction)?.title = context.getString(
                if (state.action == FilterAction.BLOCK) R.string.blocking_rule_convert_to_allow
                else R.string.blocking_rule_convert_to_block
        )
        menu.findItem(R.id.deleteRule)?.isVisible = state.ruleId != null
        if (state.themeColor != 0) {
            menu.findItem(R.id.save)?.icon?.setTint(state.themeColor)
        }
    }

    private fun launchContactPicker() {
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        startActivityForResult(intent, REQUEST_PICK_CONTACT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_PICK_CONTACT && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            val cursor = activity?.contentResolver?.query(
                    uri,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null,
                    null,
                    null
            )
            cursor?.use {
                if (it.moveToFirst()) {
                    val number = it.getString(0)
                    if (!number.isNullOrBlank()) {
                        contactPickedIntent.onNext(number)
                    }
                }
            }
        }
    }

    override fun showModePicker(current: FilterMode) {
        val act = activity ?: return
        modeDialog.adapter.selectedItem = current.value
        modeDialog.show(act)
    }

    override fun setPatternText(text: String) {
        suppressTextEvent = true
        try {
            patternInput?.setText(text)
            patternInput?.setSelection(text.length)
        } finally {
            suppressTextEvent = false
        }
    }

    override fun showSavedAndClose() {
        context.makeToast(R.string.blocking_rule_saved_toast)
        router.popCurrentController()
    }

    override fun showDeletedAndClose() {
        context.makeToast(R.string.blocking_rule_deleted_toast)
        router.popCurrentController()
    }

    override fun onDestroyView(view: View) {
        appliedTab = null
        viewDisposables.clear()
        super.onDestroyView(view)
    }

}
