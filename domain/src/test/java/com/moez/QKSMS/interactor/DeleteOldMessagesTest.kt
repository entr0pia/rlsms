package com.moez.QKSMS.interactor

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.f2prateek.rx.preferences2.RxSharedPreferences
import com.moez.QKSMS.manager.NotificationManager
import com.moez.QKSMS.repository.BlockedMessageRepository
import com.moez.QKSMS.repository.ConversationRepository
import com.moez.QKSMS.repository.MessageRepository
import com.moez.QKSMS.util.Preferences
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyZeroInteractions
import org.mockito.Mockito.`when`

class DeleteOldMessagesTest {

    private fun createPreferences(autoDeleteDays: Int): Preferences {
        val context = mock(Context::class.java)
        val pm = mock(PackageManager::class.java)
        val packageInfo = PackageInfo().apply { versionCode = 1 }
        `when`(context.packageName).thenReturn("com.entr0pia.RLSMS")
        `when`(context.packageManager).thenReturn(pm)
        `when`(pm.getPackageInfo(anyString(), anyInt())).thenReturn(packageInfo)

        val sharedPrefs = mock(SharedPreferences::class.java)
        `when`(sharedPrefs.getBoolean(anyString(), org.mockito.ArgumentMatchers.anyBoolean())).thenAnswer { it.arguments[1] }
        `when`(sharedPrefs.getInt(anyString(), anyInt())).thenAnswer { invocation ->
            val key = invocation.arguments[0] as String
            if (key == "autoDelete") autoDeleteDays else invocation.arguments[1]
        }
        `when`(sharedPrefs.getString(anyString(), org.mockito.ArgumentMatchers.nullable(String::class.java)))
            .thenAnswer { it.arguments[1] }
        `when`(sharedPrefs.contains(anyString())).thenAnswer { invocation ->
            invocation.arguments[0] == "autoDelete"
        }

        val rxPrefs = RxSharedPreferences.create(sharedPrefs)
        return Preferences(context, rxPrefs, sharedPrefs)
    }

    @Test
    fun `auto delete disabled performs no cleanup and cancels no notifications`() {
        val conversationRepo = mock(ConversationRepository::class.java)
        val messageRepo = mock(MessageRepository::class.java)
        val blockedRepo = mock(BlockedMessageRepository::class.java)
        val notificationManager = mock(NotificationManager::class.java)
        val prefs = createPreferences(autoDeleteDays = 0)

        val interactor = DeleteOldMessages(conversationRepo, messageRepo, blockedRepo, notificationManager, prefs)
        interactor.buildObservable(null).blockingSubscribe()

        verifyZeroInteractions(messageRepo, conversationRepo, blockedRepo, notificationManager)
    }

    @Test
    fun `auto delete removes expired blocked messages and cancels their notifications`() {
        val conversationRepo = mock(ConversationRepository::class.java)
        val messageRepo = mock(MessageRepository::class.java)
        val blockedRepo = mock(BlockedMessageRepository::class.java)
        val notificationManager = mock(NotificationManager::class.java)
        val prefs = createPreferences(autoDeleteDays = 30)

        `when`(messageRepo.getOldMessageCounts(30)).thenReturn(mapOf(10L to 2, 20L to 1))
        `when`(blockedRepo.deleteOldBlockedMessages(30)).thenReturn(listOf(101L, 102L))

        val interactor = DeleteOldMessages(conversationRepo, messageRepo, blockedRepo, notificationManager, prefs)
        interactor.buildObservable(null).blockingSubscribe()

        verify(messageRepo).deleteOldMessages(30)
        verify(conversationRepo).updateConversations(10L, 20L)
        verify(blockedRepo).deleteOldBlockedMessages(30)
        verify(notificationManager).cancelBlockedNotification(101L)
        verify(notificationManager).cancelBlockedNotification(102L)
    }

    @Test
    fun `explicit positive param overrides autoDelete preference`() {
        val conversationRepo = mock(ConversationRepository::class.java)
        val messageRepo = mock(MessageRepository::class.java)
        val blockedRepo = mock(BlockedMessageRepository::class.java)
        val notificationManager = mock(NotificationManager::class.java)
        val prefs = createPreferences(autoDeleteDays = 0)

        `when`(messageRepo.getOldMessageCounts(7)).thenReturn(emptyMap())
        `when`(blockedRepo.deleteOldBlockedMessages(7)).thenReturn(emptyList())

        val interactor = DeleteOldMessages(conversationRepo, messageRepo, blockedRepo, notificationManager, prefs)
        interactor.buildObservable(7).blockingSubscribe()

        verify(messageRepo).deleteOldMessages(7)
        verify(blockedRepo).deleteOldBlockedMessages(7)
        verify(notificationManager, never()).cancelBlockedNotification(org.mockito.ArgumentMatchers.anyLong())
    }
}
