package com.moez.QKSMS.interactor

import com.moez.QKSMS.manager.NotificationManager
import com.moez.QKSMS.model.BlockedMessage
import com.moez.QKSMS.model.Message
import com.moez.QKSMS.repository.BlockedMessageRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.MessageRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.mockito.Mockito.inOrder
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class RestoreBlockedMessageTest {

    @Test
    fun `restore inserts received sms before deleting blocked record and cancelling notification`() {
        val blockedRepo = mock(BlockedMessageRepository::class.java)
        val messageRepo = mock(MessageRepository::class.java)
        val conversationRepo = mock(ConversationRepository::class.java)
        val notificationManager = mock(NotificationManager::class.java)

        val blocked = BlockedMessage(
            id = 42L,
            subId = 2,
            address = "10690001",
            body = "您的验证码是 654321",
            date = 1700000000000L,
            matchedRuleId = 7L,
            matchedRuleSummary = "发送者 开头为 1069"
        )
        val inserted = Message().apply { threadId = 99L }

        `when`(blockedRepo.getBlockedMessage(42L)).thenReturn(blocked)
        `when`(messageRepo.insertReceivedSms(2, "10690001", "您的验证码是 654321", 1700000000000L))
            .thenReturn(inserted)

        val interactor = RestoreBlockedMessage(blockedRepo, messageRepo, conversationRepo, notificationManager)
        val result = interactor.buildObservable(RestoreBlockedMessage.Params(42L)).blockingFirst()

        assertEquals(listOf(42L), result)

        val order = inOrder(messageRepo, blockedRepo, notificationManager, conversationRepo)
        order.verify(messageRepo).insertReceivedSms(2, "10690001", "您的验证码是 654321", 1700000000000L)
        order.verify(blockedRepo).deleteBlockedMessages(42L)
        order.verify(notificationManager).cancelBlockedNotification(42L)
        order.verify(conversationRepo).updateConversations(99L)
    }

    @Test
    fun `restore keeps blocked record and notification when insertReceivedSms fails`() {
        val blockedRepo = mock(BlockedMessageRepository::class.java)
        val messageRepo = mock(MessageRepository::class.java)
        val conversationRepo = mock(ConversationRepository::class.java)
        val notificationManager = mock(NotificationManager::class.java)

        val blocked = BlockedMessage(
            id = 5L,
            subId = 1,
            address = "10086",
            body = "test",
            date = 1700000000000L
        )
        `when`(blockedRepo.getBlockedMessage(5L)).thenReturn(blocked)
        `when`(messageRepo.insertReceivedSms(1, "10086", "test", 1700000000000L))
            .thenThrow(RuntimeException("Telephony write failed"))

        val interactor = RestoreBlockedMessage(blockedRepo, messageRepo, conversationRepo, notificationManager)
        try {
            interactor.buildObservable(RestoreBlockedMessage.Params(5L)).blockingFirst()
            fail("Expected exception to propagate")
        } catch (_: RuntimeException) {
            // expected
        }

        verify(blockedRepo, never()).deleteBlockedMessages(5L)
        verify(notificationManager, never()).cancelBlockedNotification(5L)
        verify(conversationRepo, never()).updateConversations()
    }

    @Test
    fun `restore skips missing blocked message ids safely`() {
        val blockedRepo = mock(BlockedMessageRepository::class.java)
        val messageRepo = mock(MessageRepository::class.java)
        val conversationRepo = mock(ConversationRepository::class.java)
        val notificationManager = mock(NotificationManager::class.java)

        `when`(blockedRepo.getBlockedMessage(999L)).thenReturn(null)

        val interactor = RestoreBlockedMessage(blockedRepo, messageRepo, conversationRepo, notificationManager)
        val result = interactor.buildObservable(RestoreBlockedMessage.Params(listOf(999L))).blockingFirst()

        assertEquals(emptyList<Long>(), result)
        verify(blockedRepo, never()).deleteBlockedMessages(999L)
        verify(notificationManager, never()).cancelBlockedNotification(999L)
    }
}
