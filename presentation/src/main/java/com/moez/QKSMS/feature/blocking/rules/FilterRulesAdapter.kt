package com.moez.QKSMS.feature.blocking.rules

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkAdapter
import com.moez.QKSMS.common.base.QkViewHolder
import com.moez.QKSMS.common.util.extensions.dpToPx
import com.moez.QKSMS.feature.blocking.FilterModeLabels
import com.moez.QKSMS.model.FilterRule
import io.reactivex.subjects.PublishSubject
import kotlinx.android.synthetic.main.filter_rule_list_item.view.*
import javax.inject.Inject

class FilterRulesAdapter @Inject constructor(
    private val context: Context
) : QkAdapter<FilterRule>() {

    val ruleClicks: PublishSubject<FilterRule> = PublishSubject.create()
    val ruleLongClicks: PublishSubject<Pair<FilterRule, View>> = PublishSubject.create()
    val ruleToggleClicks: PublishSubject<Pair<FilterRule, Boolean>> = PublishSubject.create()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.filter_rule_list_item, parent, false)
        return QkViewHolder(view).apply {
            view.setOnClickListener {
                val rule = data.getOrNull(adapterPosition) ?: return@setOnClickListener
                ruleClicks.onNext(rule)
            }
            view.setOnLongClickListener {
                val rule = data.getOrNull(adapterPosition) ?: return@setOnLongClickListener true
                ruleLongClicks.onNext(rule to view)
                true
            }
            view.enabledSwitch.setOnClickListener {
                val rule = data.getOrNull(adapterPosition) ?: return@setOnClickListener
                ruleToggleClicks.onNext(rule to view.enabledSwitch.isChecked)
            }
        }
    }

    override fun onBindViewHolder(holder: QkViewHolder, position: Int) {
        val rule = getItem(position)
        val view = holder.containerView

        val hasSender = rule.hasSenderCondition() && rule.getSenderModeEnum() != null
        val hasBody = rule.hasBodyCondition() && rule.getBodyModeEnum() != null

        view.senderBlock.isVisible = hasSender
        if (hasSender) {
            view.senderLabel.text = FilterModeLabels.formatConditionLabel(
                    context,
                    isSender = true,
                    mode = rule.getSenderModeEnum()!!,
                    caseSensitive = rule.senderCaseSensitive
            )
            view.senderPattern.text = rule.senderPattern.orEmpty().trim()
        }

        view.bodyBlock.isVisible = hasBody
        if (hasBody) {
            val lp = view.bodyBlock.layoutParams as LinearLayout.LayoutParams
            lp.topMargin = if (hasSender) 6.dpToPx(context) else 0
            view.bodyBlock.layoutParams = lp

            view.bodyLabel.text = FilterModeLabels.formatConditionLabel(
                    context,
                    isSender = false,
                    mode = rule.getBodyModeEnum()!!,
                    caseSensitive = rule.bodyCaseSensitive
            )
            view.bodyPattern.text = rule.bodyPattern.orEmpty().trim()
        }

        view.enabledSwitch.isChecked = rule.enabled
        view.contentContainer.alpha = if (rule.enabled) 1f else 0.45f
    }

    override fun areItemsTheSame(old: FilterRule, new: FilterRule): Boolean {
        return old.id == new.id
    }

    override fun areContentsTheSame(old: FilterRule, new: FilterRule): Boolean {
        return old.id == new.id &&
                old.action == new.action &&
                old.enabled == new.enabled &&
                old.senderMode == new.senderMode &&
                old.senderPattern == new.senderPattern &&
                old.senderCaseSensitive == new.senderCaseSensitive &&
                old.bodyMode == new.bodyMode &&
                old.bodyPattern == new.bodyPattern &&
                old.bodyCaseSensitive == new.bodyCaseSensitive
    }

}
