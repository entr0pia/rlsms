package com.moez.QKSMS.feature.blocking.sandbox

import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.bluelinelabs.conductor.RouterTransaction
import com.jakewharton.rxbinding2.view.clicks
import com.jakewharton.rxbinding2.widget.textChanges
import com.moez.QKSMS.R
import com.moez.QKSMS.common.QkChangeHandler
import com.moez.QKSMS.common.base.QkController
import com.moez.QKSMS.common.util.extensions.dpToPx
import com.moez.QKSMS.common.util.extensions.resolveThemeColor
import com.moez.QKSMS.feature.blocking.editor.FilterRuleEditorController
import com.moez.QKSMS.injection.appComponent
import com.moez.QKSMS.model.FilterAction
import com.moez.QKSMS.model.FilterResult
import io.reactivex.Observable
import kotlinx.android.synthetic.main.filter_sandbox_controller.*
import javax.inject.Inject

class FilterSandboxController :
    QkController<FilterSandboxView, FilterSandboxState, FilterSandboxPresenter>(),
    FilterSandboxView {

    @Inject override lateinit var presenter: FilterSandboxPresenter

    override val senderChangedIntent: Observable<String> by lazy {
        senderInput.textChanges().map { it.toString() }
    }
    override val bodyChangedIntent: Observable<String> by lazy {
        bodyInput.textChanges().map { it.toString() }
    }
    override val matchedRuleClicksIntent: Observable<Unit> by lazy {
        matchedRuleRow.clicks().map { Unit }
    }

    init {
        appComponent.inject(this)
        layoutRes = R.layout.filter_sandbox_controller
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        setTitle(R.string.blocking_sandbox_title)
        showBackButton(true)
    }

    override fun render(state: FilterSandboxState) {
        val ctx = view?.context ?: return
        val result = state.result ?: return
        val isBlocked = result is FilterResult.Block
        val bubbleColor = ctx.resolveThemeColor(R.attr.bubbleColor)
        val dividerColor = ctx.resolveThemeColor(android.R.attr.divider)
        val accentColor = if (isBlocked && state.themeColor != 0) state.themeColor else ContextCompat.getColor(ctx, android.R.color.holo_green_dark)

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 16.dpToPx(ctx).toFloat()
            setColor(bubbleColor)
            setStroke(1.dpToPx(ctx), if (isBlocked && state.themeColor != 0) state.themeColor else dividerColor)
        }
        resultCard.background = bg

        resultDecision.setText(if (isBlocked) R.string.blocking_sandbox_block else R.string.blocking_sandbox_allow)
        resultDecision.setTextColor(accentColor)

        resultReason.setText(when (result) {
            is FilterResult.Block -> R.string.blocking_sandbox_reason_block_rule
            is FilterResult.Allow -> when (result.reason) {
                FilterResult.AllowReason.ENGINE_DISABLED -> R.string.blocking_sandbox_reason_disabled
                FilterResult.AllowReason.CONTACT_WHITELIST -> R.string.blocking_sandbox_reason_contact
                FilterResult.AllowReason.ALLOW_RULE -> R.string.blocking_sandbox_reason_allow_rule
                FilterResult.AllowReason.NO_MATCH -> R.string.blocking_sandbox_reason_no_match
            }
        })

        val showRule = state.matchedRuleId != null && !state.matchedRuleSummary.isNullOrBlank()
        matchedRuleRow.isVisible = showRule
        if (showRule) {
            matchedRuleSummary.text = state.matchedRuleSummary
            if (state.themeColor != 0) {
                editRuleButton.setTextColor(state.themeColor)
            }
        }
    }

    override fun openRuleEditor(ruleId: Long, action: FilterAction) {
        router.pushController(RouterTransaction.with(FilterRuleEditorController(ruleId, action))
                .pushChangeHandler(QkChangeHandler())
                .popChangeHandler(QkChangeHandler()))
    }

}
