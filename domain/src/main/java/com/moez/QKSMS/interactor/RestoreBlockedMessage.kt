package com.moez.QKSMS.interactor

import com.moez.QKSMS.manager.NotificationManager
import com.moez.QKSMS.repository.BlockedMessageRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.MessageRepository
import io.reactivex.Flowable
import timber.log.Timber
import javax.inject.Inject

class RestoreBlockedMessage @Inject constructor(
    private val blockedMessageRepo: BlockedMessageRepository,
    private val messageRepo: MessageRepository,
    private val conversationRepo: ConversationRepository,
    private val notificationManager: NotificationManager
) : Interactor<RestoreBlockedMessage.Params>() {

    data class Params(val blockedMessageIds: List<Long>) {
        constructor(blockedMessageId: Long) : this(listOf(blockedMessageId))
    }

    override fun buildObservable(params: Params): Flowable<*> = Flowable.fromCallable {
        val restoredIds = mutableListOf<Long>()
        val affectedThreadIds = mutableSetOf<Long>()

        for (id in params.blockedMessageIds) {
            val blocked = blockedMessageRepo.getBlockedMessage(id) ?: continue
            val inserted = messageRepo.insertReceivedSms(
                blocked.subId,
                blocked.address,
                blocked.body,
                blocked.date
            )
            affectedThreadIds += inserted.threadId
            blockedMessageRepo.deleteBlockedMessages(blocked.id)
            notificationManager.cancelBlockedNotification(blocked.id)
            restoredIds += blocked.id
        }

        if (affectedThreadIds.isNotEmpty()) {
            conversationRepo.updateConversations(*affectedThreadIds.toLongArray())
        }

        Timber.d("Restored ${restoredIds.size} blocked messages")
        restoredIds
    }
}
