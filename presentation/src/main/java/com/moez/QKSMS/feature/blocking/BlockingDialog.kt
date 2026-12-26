package com.moez.QKSMS.feature.blocking

import android.app.Activity
import android.content.Context
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.extensions.makeToast
import com.moez.QKSMS.interactor.MarkUnblocked
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.FilterRuleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

class BlockingDialog @Inject constructor(
    private val context: Context,
    private val conversationRepo: ConversationRepository,
    private val filterRuleRepo: FilterRuleRepository,
    private val markUnblocked: MarkUnblocked
) {

    fun show(activity: Activity, conversationIds: List<Long>, block: Boolean) = GlobalScope.launch(Dispatchers.IO) {
        val addresses = conversationIds.toLongArray()
                .let { conversationRepo.getConversations(*it) }
                .flatMap { conversation -> conversation.recipients }
                .map { it.address }
                .distinct()

        if (addresses.isEmpty()) {
            return@launch
        }

        if (block) {
            addresses.forEach { address -> filterRuleRepo.blockSender(address) }
            withContext(Dispatchers.Main) {
                val message = if (addresses.size == 1) {
                    context.getString(R.string.blocking_rule_added_toast)
                } else {
                    context.getString(R.string.blocking_rules_added_toast, addresses.size)
                }
                context.makeToast(message)
            }
        } else {
            markUnblocked.execute(conversationIds)
            withContext(Dispatchers.Main) {
                context.makeToast(R.string.blocking_legacy_unblocked_toast)
            }
        }
    }

}
