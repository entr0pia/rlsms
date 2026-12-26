package com.moez.QKSMS.feature.blocking.messages

import android.app.Activity
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.DateFormatter
import com.moez.QKSMS.model.BlockedMessage
import kotlinx.android.synthetic.main.blocked_message_detail_dialog.view.*

object BlockedMessageDetailDialog {

    fun show(
        activity: Activity,
        message: BlockedMessage,
        dateFormatter: DateFormatter,
        resolvedRuleSummary: String? = null,
        onRestore: (BlockedMessage) -> Unit,
        onDelete: (BlockedMessage) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        val view = LayoutInflater.from(activity).inflate(R.layout.blocked_message_detail_dialog, null)
        view.detailTitle.text = message.address
        view.detailTime.text = dateFormatter.getDetailedTimestamp(message.date)
        view.detailRule.text = resolvedRuleSummary?.takeIf { it.isNotBlank() }
                ?: message.matchedRuleSummary?.takeIf { it.isNotBlank() }
                ?: activity.getString(R.string.blocking_detail_manual)
        view.detailBody.text = message.body

        val dialog = AlertDialog.Builder(activity)
                .setView(view)
                .create()

        view.detailDeleteButton.setOnClickListener {
            dialog.dismiss()
            onDelete(message)
        }
        view.detailRestoreButton.setOnClickListener {
            dialog.dismiss()
            onRestore(message)
        }

        dialog.show()
    }

}
