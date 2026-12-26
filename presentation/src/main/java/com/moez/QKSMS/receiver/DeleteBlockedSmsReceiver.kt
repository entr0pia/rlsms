package com.moez.QKSMS.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moez.QKSMS.common.util.BlockedNotificationHelper
import com.moez.QKSMS.manager.NotificationManager
import com.moez.QKSMS.repository.BlockedMessageRepository
import dagger.android.AndroidInjection
import io.reactivex.Completable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

class DeleteBlockedSmsReceiver : BroadcastReceiver() {

    @Inject lateinit var blockedMessageRepo: BlockedMessageRepository
    @Inject lateinit var notificationManager: NotificationManager

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)

        val blockedMessageId = intent.getLongExtra(BlockedNotificationHelper.EXTRA_BLOCKED_MESSAGE_ID, -1L)
        if (blockedMessageId <= 0L) return

        val pendingResult = goAsync()
        Completable.fromAction {
            blockedMessageRepo.deleteBlockedMessages(blockedMessageId)
            notificationManager.cancelBlockedNotification(blockedMessageId)
        }
                .subscribeOn(Schedulers.io())
                .doFinally { pendingResult.finish() }
                .subscribe({}, { error ->
                    Timber.w(error, "Failed to delete blocked message %d", blockedMessageId)
                })
    }

}
