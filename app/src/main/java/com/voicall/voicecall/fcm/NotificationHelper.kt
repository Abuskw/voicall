package com.voicall.voicecall.fcm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.voicall.voicecall.IncomingCallActivity
import com.voicall.voicecall.MainActivity
import com.voicall.voicecall.R
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.app.Person

object NotificationHelper {
    private const val CHANNEL_INCOMING = "voicall_incoming_calls"
    private const val CHANNEL_BASIC = "voicall_basic"

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    fun showIncomingCall(
        context: Context,
        callId: String,
        callerName: String,
        callerPhotoUrl: String? = null,
    ): Notification {
        createChannels(context)

        // Accept → opens IncomingCallActivity with call details
        val acceptIntent = Intent(context, IncomingCallActivity::class.java).apply {
            putExtra("callId", callId)
            putExtra("callerName", callerName)
            putExtra("callerPhotoUrl", callerPhotoUrl)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val acceptPending = PendingIntent.getActivity(
            context, 0, acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Decline dismisses the notification and signals the backend.
        val declineIntent = Intent(context, DeclinedReceiver::class.java).apply {
            putExtra("callId", callId)
        }
        val declinePending = PendingIntent.getBroadcast(
            context, 1, declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Tapping the notification body opens the app
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context, 2, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Full-screen intent — opens IncomingCallActivity even when screen is locked
        val fullScreenPending = PendingIntent.getActivity(
            context, 3, acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Incoming voice call")
            .setContentText(callerName)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(openPending)


        // CallStyle wrapper (API 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callStyle = NotificationCompat.CallStyle.forIncomingCall(
                Person.Builder().setName(callerName).build(),
                declinePending,   // ← decline FIRST
                acceptPending,    // ← answer SECOND
            )
            builder.setStyle(callStyle)
        }

        val notification = builder.build()
        try {
            NotificationManagerCompat.from(context)
                .notify(callId.hashCode(), notification)
        } catch (e: Exception) {
            Log.e("NOTIF", "Failed to show incoming call", e)
        }
        return notification
    }

    fun cancel(context: Context, callId: String) {
        NotificationManagerCompat.from(context).cancel(callId.hashCode())
    }
    fun buildIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        callerPhotoUrl: String? = null,
    ): android.app.Notification {
        createChannels(context)

        val acceptIntent = Intent(context, com.voicall.voicecall.IncomingCallActivity::class.java).apply {
            putExtra("callId", callId)
            putExtra("callerName", callerName)
            putExtra("callerPhotoUrl", callerPhotoUrl)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val acceptPending = PendingIntent.getActivity(
            context, 0, acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val declineIntent = Intent(context, com.voicall.voicecall.fcm.DeclinedReceiver::class.java).apply {
            putExtra("callId", callId)
        }
        val declinePending = PendingIntent.getBroadcast(
            context, 1, declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openIntent = Intent(context, com.voicall.voicecall.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context, 2, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val fullScreenPending = PendingIntent.getActivity(
            context, 3, acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Incoming voice call")
            .setContentText(callerName)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(openPending)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    androidx.core.app.Person.Builder().setName(callerName).build(),
                    declinePending,
                    acceptPending,
                )
            )
        }

        return builder.build()
    }
    fun showBasic(context: Context, title: String, body: String) {
        createChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_BASIC)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            NotificationManagerCompat.from(context)
                .notify(System.currentTimeMillis().toInt(), notification)
        } catch (_: SecurityException) { }
    }

    private fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val incoming = NotificationChannel(
                CHANNEL_INCOMING,
                "Incoming calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Ringing and vibration for incoming voice calls"
                setSound(
                    android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_RINGTONE,
                    ),
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .build(),
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000, 500)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            mgr.createNotificationChannel(incoming)

            val basic = NotificationChannel(
                CHANNEL_BASIC,
                "Voicall messages",
                NotificationManager.IMPORTANCE_HIGH,
            )
            mgr.createNotificationChannel(basic)
        }
    }
}