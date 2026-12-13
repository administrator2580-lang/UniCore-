package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.unicore.core.notifications.ScheduleReminderPlanner

object UniCoreNotificationManager {

    const val CHANNEL_ID = "unicore_academic_alerts_v2"
    const val CHANNEL_SILENT_ID = "unicore_academic_alerts_silent_v2"
    private const val ONE_DAY_MILLIS = 24L * 60L * 60L * 1000L

    fun customSoundUri(context: Context): Uri {
        return Uri.parse("android.resource://${context.packageName}/${R.raw.unicore_chime}")
    }

    fun ensureChannel(context: Context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.notification_channel_name),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = context.getString(R.string.notification_channel_desc)
                        setSound(customSoundUri(context), audioAttrs)
                        enableVibration(true)
                    }
                    manager.createNotificationChannel(channel)
                }
                if (manager.getNotificationChannel(CHANNEL_SILENT_ID) == null) {
                    val silentChannel = NotificationChannel(
                        CHANNEL_SILENT_ID,
                        "${context.getString(R.string.notification_channel_name)} (Silent)",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.notification_channel_desc)
                        setSound(null, null)
                    }
                    manager.createNotificationChannel(silentChannel)
                }
            }
        }
    }

    const val EXTRA_TARGET_ROUTE = "extra_target_route"
    const val EXTRA_TARGET_ENTITY_ID = "extra_target_entity_id"

    fun playChimePreview(context: Context) {
        runCatching {
            val mp = android.media.MediaPlayer.create(context.applicationContext, R.raw.unicore_chime)
            if (mp != null) {
                mp.setOnCompletionListener { player ->
                    runCatching { player.release() }
                }
                mp.setOnErrorListener { player, _, _ ->
                    runCatching { player.release() }
                    true
                }
                mp.start()
            } else {
                val ringtone = RingtoneManager.getRingtone(context, customSoundUri(context))
                ringtone?.play()
            }
        }.onFailure {
            runCatching {
                val ringtone = RingtoneManager.getRingtone(context, customSoundUri(context))
                ringtone?.play()
            }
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

    @SuppressLint("MissingPermission")
    fun showSystemNotification(
        context: Context,
        notificationIdKey: String,
        title: String,
        body: String,
        soundEnabled: Boolean = true,
        targetRoute: String = "",
        targetEntityId: String = "",
        isUrgent: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (targetRoute.isNotBlank()) {
                putExtra(EXTRA_TARGET_ROUTE, targetRoute)
            }
            if (targetEntityId.isNotBlank()) {
                putExtra(EXTRA_TARGET_ENTITY_ID, targetEntityId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationIdKey.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val targetChannel = if (soundEnabled) CHANNEL_ID else CHANNEL_SILENT_ID
        val priority = when {
            isUrgent && soundEnabled -> NotificationCompat.PRIORITY_MAX
            soundEnabled -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }
        val builder = NotificationCompat.Builder(context, targetChannel)
            .setSmallIcon(R.drawable.ic_stat_unicore)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (isUrgent) {
            builder.setCategory(NotificationCompat.CATEGORY_EVENT)
        }

        if (soundEnabled) {
            builder.setSound(customSoundUri(context))
        } else {
            builder.setSilent(true)
        }

        try {
            NotificationManagerCompat.from(context)
                .notify(notificationIdKey.hashCode(), builder.build())
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore safely
        } catch (_: Throwable) {
            // Prevent notification failures from crashing the app
        }
    }

    fun scheduleAssignmentReminder24h(
        context: Context,
        assignmentId: String,
        title: String,
        body: String,
        dueAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (dueAtMillis <= nowMillis) return
        val triggerAtMillis = (dueAtMillis - ONE_DAY_MILLIS).coerceAtLeast(nowMillis + 3_000L)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val intent = Intent(context, AssignmentReminderReceiver::class.java).apply {
            putExtra(AssignmentReminderReceiver.EXTRA_ASSIGNMENT_ID, assignmentId)
            putExtra(AssignmentReminderReceiver.EXTRA_TITLE, title)
            putExtra(AssignmentReminderReceiver.EXTRA_BODY, body)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ("due_24h_$assignmentId").hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancelAssignmentReminder24h(context: Context, assignmentId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AssignmentReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            ("due_24h_$assignmentId").hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager.cancel(pi) }
    }

    fun schedulePomodoroEndAlarm(
        context: Context,
        endAtMillis: Long,
        isFocusPhase: Boolean,
        title: String,
        body: String
    ) {
        if (endAtMillis <= System.currentTimeMillis()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PomodoroAlarmReceiver::class.java).apply {
            action = PomodoroAlarmReceiver.ACTION_POMODORO_FINISHED
            putExtra(PomodoroAlarmReceiver.EXTRA_TITLE, title)
            putExtra(PomodoroAlarmReceiver.EXTRA_BODY, body)
            putExtra(PomodoroAlarmReceiver.EXTRA_PHASE_TAG, if (isFocusPhase) "focus" else "break")
        }
        val pi = PendingIntent.getBroadcast(
            context,
            "unicore_pomodoro_alarm".hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMillis, pi)
        }
    }

    fun cancelPomodoroEndAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PomodoroAlarmReceiver::class.java).apply {
            action = PomodoroAlarmReceiver.ACTION_POMODORO_FINISHED
        }
        val pi = PendingIntent.getBroadcast(
            context,
            "unicore_pomodoro_alarm".hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager.cancel(pi) }
    }

    fun scheduleChallengeCycleAlarm(
        context: Context,
        nextCycleAtMillis: Long,
        nextRoundId: Long,
        title: String,
        body: String
    ) {
        if (nextCycleAtMillis <= System.currentTimeMillis()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PomodoroAlarmReceiver::class.java).apply {
            action = PomodoroAlarmReceiver.ACTION_CHALLENGE_CYCLE
            putExtra(PomodoroAlarmReceiver.EXTRA_TITLE, title)
            putExtra(PomodoroAlarmReceiver.EXTRA_BODY, body)
            putExtra(PomodoroAlarmReceiver.EXTRA_ROUND_ID, nextRoundId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            "unicore_challenge_cycle_alarm".hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextCycleAtMillis, pi)
        }
    }

    fun scheduleClassOrLiveReminder(
        context: Context,
        reminder: ScheduleReminderPlanner.PlannedLocalReminder,
        soundEnabled: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val safeRoute = when (reminder.targetRoute) {
            "LIVE_LECTURES" -> "LIVE_LECTURES"
            else -> "CAMPUS_SCHEDULE"
        }
        val intent = Intent(context, ClassAndLiveReminderReceiver::class.java).apply {
            putExtra(ClassAndLiveReminderReceiver.EXTRA_REMINDER_KEY, reminder.reminderKey)
            putExtra(ClassAndLiveReminderReceiver.EXTRA_TITLE, reminder.title)
            putExtra(ClassAndLiveReminderReceiver.EXTRA_BODY, reminder.subtitle)
            putExtra(ClassAndLiveReminderReceiver.EXTRA_ROUTE, safeRoute)
            putExtra(ClassAndLiveReminderReceiver.EXTRA_ENTITY_ID, reminder.targetEntityId)
            putExtra(ClassAndLiveReminderReceiver.EXTRA_SOUND_ENABLED, soundEnabled)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reminder.reminderKey.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pi)
        }
    }

    fun cancelClassOrLiveReminder(context: Context, reminderKey: String) {
        if (reminderKey.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ClassAndLiveReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            reminderKey.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    /**
     * Atomically cancels obsolete/cancelled/wrong-section local alarms and schedules active ones.
     * Returns the resulting active set of scheduled reminder keys.
     */
    fun syncClassAndLiveReminders(
        context: Context,
        previousKeys: Set<String>,
        planned: List<ScheduleReminderPlanner.PlannedLocalReminder>,
        soundEnabled: Boolean
    ): Set<String> {
        val activeKeys = planned.mapTo(LinkedHashSet()) { it.reminderKey }
        (previousKeys - activeKeys).forEach { staleKey ->
            cancelClassOrLiveReminder(context, staleKey)
        }
        planned.forEach { reminder ->
            scheduleClassOrLiveReminder(context, reminder, soundEnabled)
        }
        return activeKeys
    }
}
