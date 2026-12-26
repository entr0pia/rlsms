package com.moez.QKSMS.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.moez.QKSMS.R
import com.moez.QKSMS.common.util.BlockedNotificationHelper
import com.moez.QKSMS.common.util.extensions.makeToast
import com.moez.QKSMS.interactor.RestoreBlockedMessage
import dagger.android.AndroidInjection
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject

class RestoreBlockedSmsReceiver : BroadcastReceiver() {

    @Inject lateinit var restoreBlockedMessage: RestoreBlockedMessage

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)

        val blockedMessageId = intent.getLongExtra(BlockedNotificationHelper.EXTRA_BLOCKED_MESSAGE_ID, -1L)
        if (blockedMessageId <= 0L) return

        val pendingResult = goAsync()
        restoreBlockedMessage.buildObservable(RestoreBlockedMessage.Params(listOf(blockedMessageId)))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .doFinally { pendingResult.finish() }
                .subscribe({
                    context.makeToast(R.string.blocking_restored_toast)
                }, { error ->
                    Timber.w(error, "Failed to restore blocked message %d", blockedMessageId)
                })
    }

}
