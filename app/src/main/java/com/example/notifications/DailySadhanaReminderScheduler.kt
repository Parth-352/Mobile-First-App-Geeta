package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CuratedShlokaCatalog
import java.util.Calendar

object DailySadhanaReminderScheduler {

    private const val TAG = "DailySadhanaReminder"
    const val CHANNEL_ID = "daily_sadhana_channel"
    const val NOTIFICATION_ID = 10818
    const val REQUEST_CODE = 10801
    const val EXTRA_OPEN_DAILY_SHLOKA = "extra_open_daily_shloka"

    fun ensureChannelCreated(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.reminder_channel_desc)
            }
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
            true
        }
    }

    /**
     * Uses Play-Policy-compliant AlarmManager.setInexactRepeating (no SCHEDULE_EXACT_ALARM).
     */
    fun scheduleDailyReminder(context: Context, hour: Int, minute: Int) {
        ensureChannelCreated(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildReceiverPendingIntent(context)

        val triggerAt = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        try {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                triggerAt.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
            Log.d(TAG, "Scheduled daily Sadhana reminder at $hour:${minute.toString().padStart(2, '0')}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule daily reminder", e)
        }
    }

    fun cancelDailyReminder(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildReceiverPendingIntent(context))
    }

    fun postDailySadhanaNotification(context: Context, isTestPreview: Boolean = false): Boolean {
        ensureChannelCreated(context)
        if (!hasNotificationPermission(context)) return false

        val dayIndex = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val shloka = CuratedShlokaCatalog.curatedShlokas[
            dayIndex % CuratedShlokaCatalog.curatedShlokas.size
        ]
        val firstLine = shloka.sanskritDevanagari.lineSequence().firstOrNull().orEmpty()

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_DAILY_SHLOKA, shloka.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isTestPreview) {
            "गीता साधना • आजचा श्लोक (${shloka.chapter}.${shloka.verse})"
        } else {
            "आजचा गीता बोध • अध्याय ${shloka.chapter}.${shloka.verse}"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("$firstLine — मृदू आवाजात ऐका")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$firstLine\n${shloka.themeTagMarathi} — संस्कृत श्लोक, मराठी अर्थ आणि बोधकथा ऐकण्यासाठी टॅप करा.")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission not granted", e)
            false
        }
    }

    private fun buildReceiverPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailySadhanaReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class DailySadhanaReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        DailySadhanaReminderScheduler.postDailySadhanaNotification(context, isTestPreview = false)
    }
}
