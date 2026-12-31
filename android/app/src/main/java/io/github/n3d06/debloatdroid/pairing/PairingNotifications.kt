package io.github.n3d06.debloatdroid.pairing

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import io.github.n3d06.debloatdroid.R
import io.github.n3d06.debloatdroid.ui.MainActivity

internal class PairingNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Titles that the screen reader could see while the user types a reply. */
    val ownTexts: List<String>
        get() = listOf(
            context.getString(R.string.pairing_auto_title),
            context.getString(R.string.pairing_manual_title),
        )

    init {
        val channel = NotificationChannel(
            CHANNEL, context.getString(R.string.pairing_channel), NotificationManager.IMPORTANCE_HIGH,
        )
        channel.setSound(null, null)
        manager.createNotificationChannel(channel)
    }

    /** Does nothing visible, but does not throw, when notifications are not allowed. */
    fun show(id: Int, notification: Notification) = manager.notify(id, notification)

    fun cancelResult() = manager.cancel(RESULT_ID)

    fun waiting(autoRead: Boolean, @StringRes problem: Int?, alert: Boolean): Notification {
        val title = if (autoRead) R.string.pairing_auto_title else R.string.pairing_manual_title
        val text = if (autoRead) R.string.pairing_auto_text else R.string.pairing_manual_text
        val input = RemoteInput.Builder(PairingService.KEY_CODE)
            .setLabel(context.getString(R.string.pairing_reply_hint))
            .build()
        // Mutable so the system can add the typed text; the intent is explicit.
        val reply = NotificationCompat.Action.Builder(
            R.drawable.ic_stat_pairing,
            context.getString(R.string.pairing_reply),
            servicePendingIntent(PairingService.ACTION_CODE, PendingIntent.FLAG_MUTABLE),
        ).addRemoteInput(input).setAllowGeneratedReplies(false).build()
        return ongoing(title, listOfNotNull(problem, text).joinToString(" ") { context.getString(it) })
            .setOnlyAlertOnce(!alert)
            .addAction(reply)
            .addAction(cancelAction())
            .build()
    }

    fun pairing(): Notification =
        ongoing(R.string.pairing_working_title, context.getString(R.string.pairing_working_text))
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .addAction(cancelAction())
            .build()

    fun result(success: Boolean): Notification {
        val title = if (success) R.string.pairing_success_title else R.string.pairing_failed_title
        val text = if (success) R.string.pairing_success_text else R.string.pairing_failed_text
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return base(title, context.getString(text)).setContentIntent(open).setAutoCancel(true).build()
    }

    private fun ongoing(@StringRes title: Int, text: String) = base(title, text)
        .setOngoing(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

    private fun base(@StringRes title: Int, text: String) = NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_pairing)
        .setContentTitle(context.getString(title))
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setPriority(NotificationCompat.PRIORITY_HIGH)

    private fun cancelAction() = NotificationCompat.Action.Builder(
        R.drawable.ic_stat_pairing,
        context.getString(R.string.pairing_cancel),
        servicePendingIntent(PairingService.ACTION_STOP, PendingIntent.FLAG_IMMUTABLE),
    ).build()

    private fun servicePendingIntent(action: String, mutability: Int): PendingIntent =
        PendingIntent.getService(
            context, 0,
            Intent(context, PairingService::class.java).setAction(action),
            mutability or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    companion object {
        const val ONGOING_ID = 1
        const val RESULT_ID = 2
        private const val CHANNEL = "pairing"
    }
}
