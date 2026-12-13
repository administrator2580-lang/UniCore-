package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ClassAndLiveReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val reminderKey = intent?.getStringExtra(EXTRA_REMINDER_KEY).orEmpty()
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        val route = intent?.getStringExtra(EXTRA_ROUTE).orEmpty()
        val entityId = intent?.getStringExtra(EXTRA_ENTITY_ID).orEmpty()
        val soundEnabled = intent?.getBooleanExtra(EXTRA_SOUND_ENABLED, true) ?: true

        if (reminderKey.isBlank() || title.isBlank()) return

        UniCoreNotificationManager.showSystemNotification(
            context = context,
            notificationIdKey = reminderKey,
            title = title,
            body = body.ifBlank { title },
            soundEnabled = soundEnabled,
            targetRoute = route.ifBlank { "CAMPUS_SCHEDULE" },
            targetEntityId = entityId,
            isUrgent = true
        )
    }

    companion object {
        const val EXTRA_REMINDER_KEY = "extra_reminder_key"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_ROUTE = "extra_route"
        const val EXTRA_ENTITY_ID = "extra_entity_id"
        const val EXTRA_SOUND_ENABLED = "extra_sound_enabled"
    }
}
