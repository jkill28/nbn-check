package com.example.nbnfiberchecker.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.nbnfiberchecker.MainActivity
import com.example.nbnfiberchecker.R
import com.example.nbnfiberchecker.data.AddressChange

object NbnNotificationHelper {
    const val CHANNEL_ID = "nbn_upgrade_updates"
    private const val CHANNEL_NAME = "NBN Fibre Upgrade Alerts"
    private const val CHANNEL_DESCRIPTION = "Notifications when a tracked NBN address changes upgrade status or target date"
    private const val GROUP_KEY = "com.example.nbnfiberchecker.UPGRADE_UPDATES"
    private const val SUMMARY_NOTIFICATION_ID = 1000
    private const val TEST_NOTIFICATION_ID = 9999

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESCRIPTION
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    private fun createContentIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    fun showChangeNotifications(context: Context, changes: List<AddressChange>) {
        if (changes.isEmpty()) return
        createNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val manager = NotificationManagerCompat.from(context)
        val contentIntent = createContentIntent(context)

        if (changes.size == 1) {
            val change = changes.first()
            val title = when {
                change.statusChanged && change.dateChanged -> "NBN Status & Date Updated"
                change.statusChanged -> "NBN Upgrade Status Changed"
                else -> "NBN Target Date Changed"
            }
            val body = "${change.formattedAddress}\n${change.formatSummary()}"

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_fiber)
                .setContentTitle(title)
                .setContentText(change.formatSummary())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()

            manager.notify(notificationIdFor(change.id), notification)
            return
        }

        changes.forEach { change ->
            val title = change.formattedAddress
            val summary = change.formatSummary()
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_fiber)
                .setContentTitle(title)
                .setContentText(summary)
                .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setGroup(GROUP_KEY)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()
            manager.notify(notificationIdFor(change.id), notification)
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("${changes.size} NBN Fibre Updates")
        changes.take(5).forEach { change ->
            inboxStyle.addLine("${change.formattedAddress}: ${change.formatSummary()}")
        }

        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fiber)
            .setContentTitle("${changes.size} NBN Fibre Updates")
            .setContentText("Status or target date changed for tracked addresses")
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        manager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
    }

    @SuppressLint("MissingPermission")
    fun showTestNotification(context: Context): Boolean {
        createNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_fiber)
            .setContentTitle("NBN Fibre Alerts Active")
            .setContentText("You'll be notified here when an address status or target date changes.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Daily background checks are ready. You'll be notified here whenever a tracked NBN address has a status change or target eligibility date change.")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(createContentIntent(context))
            .build()

        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        return true
    }

    private fun notificationIdFor(locId: String): Int {
        val hash = locId.hashCode() and 0x7FFFFFFF
        return 2000 + (hash % 100000)
    }
}
