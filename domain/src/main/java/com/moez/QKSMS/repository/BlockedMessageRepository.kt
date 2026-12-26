package com.moez.QKSMS.repository

import com.moez.QKSMS.model.BlockedMessage
import io.reactivex.Observable

interface BlockedMessageRepository {

    fun observeBlockedMessages(): Observable<List<BlockedMessage>>

    fun getBlockedMessage(id: Long): BlockedMessage?

    fun getBlockedMessagesSnapshot(): List<BlockedMessage>

    fun insertBlockedMessage(
        subId: Int,
        address: String,
        body: String,
        date: Long,
        matchedRuleId: Long?,
        matchedRuleSummary: String?
    ): BlockedMessage

    fun markSeen(vararg ids: Long)

    fun markAllSeen()

    fun deleteBlockedMessages(vararg ids: Long)

    fun clearAll()

    fun getOldBlockedMessageCount(maxAgeDays: Int): Int

    fun deleteOldBlockedMessages(maxAgeDays: Int): List<Long>
}
