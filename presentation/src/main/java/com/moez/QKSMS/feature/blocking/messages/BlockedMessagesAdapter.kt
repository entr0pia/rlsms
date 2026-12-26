package com.moez.QKSMS.feature.blocking.messages

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import com.moez.QKSMS.R
import com.moez.QKSMS.common.base.QkAdapter
import com.moez.QKSMS.common.base.QkViewHolder
import com.moez.QKSMS.common.util.DateFormatter
import com.moez.QKSMS.model.BlockedMessage
import com.moez.QKSMS.model.Recipient
import io.reactivex.subjects.PublishSubject
import kotlinx.android.synthetic.main.blocked_message_list_item.view.*
import javax.inject.Inject

class BlockedMessagesAdapter @Inject constructor(
    private val context: Context,
    private val dateFormatter: DateFormatter
) : QkAdapter<BlockedMessage>() {

    val clicks: PublishSubject<BlockedMessage> = PublishSubject.create()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.blocked_message_list_item, parent, false)
        return QkViewHolder(view).apply {
            view.setOnClickListener {
                val message = data.getOrNull(adapterPosition) ?: return@setOnClickListener
                if (toggleSelection(message.id, false)) {
                    view.isActivated = isSelected(message.id)
                } else {
                    clicks.onNext(message)
                }
            }
            view.setOnLongClickListener {
                val message = data.getOrNull(adapterPosition) ?: return@setOnLongClickListener true
                toggleSelection(message.id)
                view.isActivated = isSelected(message.id)
                true
            }
        }
    }

    override fun onBindViewHolder(holder: QkViewHolder, position: Int) {
        val message = getItem(position)
        val view = holder.containerView

        view.isActivated = isSelected(message.id)
        view.avatar.setRecipient(Recipient(address = message.address))
        view.title.text = message.address
        view.date.text = dateFormatter.getConversationTimestamp(message.date)
        view.body.text = message.body
    }

    override fun areItemsTheSame(old: BlockedMessage, new: BlockedMessage): Boolean {
        return old.id == new.id
    }

    override fun areContentsTheSame(old: BlockedMessage, new: BlockedMessage): Boolean {
        return old.id == new.id &&
                old.address == new.address &&
                old.body == new.body &&
                old.date == new.date &&
                old.seen == new.seen &&
                old.matchedRuleSummary == new.matchedRuleSummary
    }

}
