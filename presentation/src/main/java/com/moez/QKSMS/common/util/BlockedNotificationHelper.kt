package com.moez.QKSMS.common.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.moez.QKSMS.R
import com.moez.QKSMS.feature.blocking.BlockingActivity
import com.moez.QKSMS.manager.PermissionManager
import com.moez.QKSMS.receiver.DeleteBlockedSmsReceiver
import com.moez.QKSMS.receiver.RestoreBlockedSmsReceiver
import com.moez.QKSMS.repository.BlockedMessageRepository
import com.moez.QKSMS.util.Preferences
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BlockedNotificationHelper @Inject constructor(
    private val context: Context,
    private val colors: Colors,
    private val prefs: Preferences,
    private val permissions: PermissionManager,
    private val blockedMessageRepo: BlockedMessageRepository
) {

    companion object {
        const val BLOCKED_CHANNEL_ID = "notifications_blocked"
        const val BLOCKED_NOTIFICATION_OFFSET = 200000
        const val BLOCKED_SUMMARY_ID = 200000
        const val BLOCKED_NOTIFICATION_GROUP = "group_blocked_messages"
        const val EXTRA_BLOCKED_MESSAGE_ID = "blockedMessageId"
    }

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (notificationManager.getNotificationChannel(BLOCKED_CHANNEL_ID) != null) return

        val name = context.getString(R.string.blocking_notification_channel_name)
        val channel = NotificationChannel(BLOCKED_CHANNEL_ID, name, NotificationManager.IMPORTANCE_LOW).apply {
            description = context.getString(R.string.blocking_notification_channel_description)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun notifyBlocked(blockedMessageId: Long) {
        if (!prefs.blockedNotifications.get()) return
        if (!permissions.hasNotifications()) {
            Timber.w("Cannot post blocked notification without notification permission")
            return
        }

        val message = blockedMessageRepo.getBlockedMessage(blockedMessageId) ?: return
        createChannel()

        val notificationId = BLOCKED_NOTIFICATION_OFFSET + blockedMessageId.toInt()
        val contentIntent = Intent(context, BlockingActivity::class.java)
                .putExtra(EXTRA_BLOCKED_MESSAGE_ID, blockedMessageId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentPI = PendingIntent.getActivity(
                context,
                notificationId,
                contentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val restoreIntent = Intent(context, RestoreBlockedSmsReceiver::class.java)
                .putExtra(EXTRA_BLOCKED_MESSAGE_ID, blockedMessageId)
        val restorePI = PendingIntent.getBroadcast(
                context,
                notificationId,
                restoreIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = Intent(context, DeleteBlockedSmsReceiver::class.java)
                .putExtra(EXTRA_BLOCKED_MESSAGE_ID, blockedMessageId)
        val deletePI = PendingIntent.getBroadcast(
                context,
                notificationId,
                deleteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hiddenText = context.resources.getQuantityString(R.plurals.blocking_notification_hidden_content, 1, 1)
        val builder = NotificationCompat.Builder(context, BLOCKED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_blocked)
                .setColor(colors.theme().theme)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setSound(null)
                .setVibrate(longArrayOf())
                .setLights(0, 0, 0)
                .setSilent(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setWhen(message.date)
                .setGroup(BLOCKED_NOTIFICATION_GROUP)
                .setContentIntent(contentPI)
                .addAction(R.drawable.ic_restore_white_24dp, context.getString(R.string.blocking_action_restore), restorePI)
                .addAction(R.drawable.ic_delete_white_24dp, context.getString(R.string.button_delete), deletePI)

        when (prefs.notificationPreviews().get()) {
            Preferences.NOTIFICATION_PREVIEWS_ALL -> {
                builder.setContentTitle(context.getString(R.string.blocking_notification_title, message.address))
                        .setContentText(message.body)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            }

            Preferences.NOTIFICATION_PREVIEWS_NAME -> {
                builder.setContentTitle(context.getString(R.string.blocking_notification_title, message.address))
                        .setContentText(hiddenText)
            }

            Preferences.NOTIFICATION_PREVIEWS_NONE -> {
                builder.setContentTitle(context.getString(R.string.app_name))
                        .setContentText(hiddenText)
            }
        }

        notificationManager.notify(notificationId, builder.build())
        updateSummaryNotification()
    }

    fun cancelBlockedNotification(blockedMessageId: Long) {
        val notificationId = BLOCKED_NOTIFICATION_OFFSET + blockedMessageId.toInt()
        notificationManager.cancel(notificationId)
        updateSummaryNotification()
    }

    private fun updateSummaryNotification() {
        val activeBlockedCount = notificationManager.activeNotifications.count {
            it.id > BLOCKED_NOTIFICATION_OFFSET && it.notification.group == BLOCKED_NOTIFICATION_GROUP
        }

        if (activeBlockedCount <= 1) {
            notificationManager.cancel(BLOCKED_SUMMARY_ID)
            return
        }

        val summaryIntent = Intent(context, BlockingActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val summaryPI = PendingIntent.getActivity(
                context,
                BLOCKED_SUMMARY_ID,
                summaryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val summary = NotificationCompat.Builder(context, BLOCKED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_blocked)
                .setColor(colors.theme().theme)
                .setContentTitle(context.getString(R.string.blocking_notification_channel_name))
                .setContentText(context.getString(R.string.blocking_notification_summary_title, activeBlockedCount))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setSound(null)
                .setVibrate(longArrayOf())
                .setLights(0, 0, 0)
                .setSilent(true)
                .setAutoCancel(true)
                .setGroup(BLOCKED_NOTIFICATION_GROUP)
                .setGroupSummary(true)
                .setContentIntent(summaryPI)
                .build()

        notificationManager.notify(BLOCKED_SUMMARY_ID, summary)
    }

}
