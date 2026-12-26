package com.moez.QKSMS.feature.blocking.messages

import android.view.LayoutInflater
import android.view.ViewGroup
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkAdapter
import com.moez.QKSMS.common.base.QkViewHolder
import io.reactivex.subjects.PublishSubject
import kotlinx.android.synthetic.main.legacy_blocked_conversation_item.view.*
import javax.inject.Inject

data class LegacyConversationItem(val id: Long, val title: String)

class LegacyBlockedConversationsAdapter @Inject constructor() : QkAdapter<LegacyConversationItem>() {

    val unblockClicks: PublishSubject<Long> = PublishSubject.create()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkViewHolder {
        val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.legacy_blocked_conversation_item, parent, false)
        return QkViewHolder(view).apply {
            view.legacyUnblockItem.setOnClickListener {
                val item = data.getOrNull(adapterPosition) ?: return@setOnClickListener
                unblockClicks.onNext(item.id)
            }
        }
    }

    override fun onBindViewHolder(holder: QkViewHolder, position: Int) {
        val item = getItem(position)
        holder.containerView.legacyTitle.text = item.title
    }

    override fun areItemsTheSame(old: LegacyConversationItem, new: LegacyConversationItem): Boolean {
        return old.id == new.id
    }

}
