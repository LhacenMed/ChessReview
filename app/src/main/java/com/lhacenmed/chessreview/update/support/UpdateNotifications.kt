package com.lhacenmed.chessreview.update.support

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lhacenmed.chessreview.R

/**
 * The update's notification channels - Chess Review's `SonaNotificationChannel`, the two of it the updater posts to.
 * Each is created once, as the app starts (see [UpdateNotifications.createChannels]).
 *
 * The ids are Chess Review's own: a user's choices for a channel are kept against its id, so changing one would reset them.
 */
enum class UpdateNotificationChannel(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    val importance: Int,
) {
    /** A new version is out - the one channel that is meant to be noticed. */
    UPDATE_ALERTS(
        id = "update_notification_channel",
        nameRes = R.string.notification_channel_update_alerts,
        descriptionRes = R.string.notification_channel_update_alerts_description,
        importance = NotificationManagerCompat.IMPORTANCE_DEFAULT,
    ),

    /** An update's APK downloading, then ready to install. */
    UPDATE_DOWNLOAD(
        id = "app_update",
        nameRes = R.string.notification_channel_update_download,
        descriptionRes = R.string.notification_channel_update_download_description,
        importance = NotificationManagerCompat.IMPORTANCE_LOW,
    ),
}

/** The update's notification ids - Chess Review's, clear of the capture service's. */
object UpdateNotificationId {
    const val UPDATE_DOWNLOAD = 4200
    const val UPDATE_DOWNLOAD_RESULT = 4201
    const val UPDATE_AVAILABLE = 9999
}

/**
 * How the updater posts a notification - Chess Review's `SonaNotifications`: every channel made up front, every
 * notification started from the same builder, opening the app on its Updates page, and posted only where
 * Android would show it.
 */
object UpdateNotifications {
    /** The extra that opens the app on its Updates page. */
    const val EXTRA_ENTRY = "com.lhacenmed.chessreview.extra.APP_ENTRY"
    const val ENTRY_UPDATES = "UPDATES"

    /** Creates every [UpdateNotificationChannel], or renames one. Called as the app starts, before anything can post. */
    fun createChannels(context: Context) {
        val channels = UpdateNotificationChannel.entries.map { channel ->
            NotificationChannelCompat.Builder(channel.id, channel.importance)
                .setName(context.getString(channel.nameRes))
                .setDescription(context.getString(channel.descriptionRes))
                // A badge on the launcher is for what asks to be noticed, not for work in progress.
                .setShowBadge(channel.importance >= NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .build()
        }
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(channels)
    }

    /** Every update notification's icon in the status bar. */
    @DrawableRes
    val icon: Int = R.drawable.ic_update

    /** A notification on [channel], opening the app on its Updates page. */
    fun builder(context: Context, channel: UpdateNotificationChannel): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(icon)
            .setContentIntent(updatesPendingIntent(context))

    /**
     * What opens the app on its Updates page - the launcher's own intent, told apart by an extra, so the
     * launcher's icon pressed after it never stacks a second copy of the app.
     */
    fun updatesPendingIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            updatesIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** The intent [updatesPendingIntent] sends - the app, opened on its Updates page. */
    fun updatesIntent(context: Context): Intent =
        checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_ENTRY, ENTRY_UPDATES)

    /** Whether [intent] opens the app on its Updates page. */
    fun opensUpdates(intent: Intent?): Boolean = intent?.getStringExtra(EXTRA_ENTRY) == ENTRY_UPDATES

    /**
     * Posts [notification] as [id], replacing whatever that id showed - unless notifications are turned
     * off for the app, or not yet allowed, when there is nothing to post to.
     */
    @SuppressLint("MissingPermission") // What areNotificationsEnabled() answers, the permission included.
    fun post(context: Context, id: Int, notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) manager.notify(id, notification)
    }

    /** Takes the notification [id] out of the shade. */
    fun cancel(context: Context, id: Int) {
        NotificationManagerCompat.from(context).cancel(id)
    }
}

/**
 * Promotes this service to the foreground, showing [notification] as [id] - a data-sync service.
 * `startForegroundService()` requires this within seconds of every start.
 */
fun Service.startForegroundCompat(id: Int, notification: Notification) {
    startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
}
