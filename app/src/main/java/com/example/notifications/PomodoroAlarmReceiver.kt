package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PomodoroAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        if (title.isBlank()) return

        UniCoreNotificationManager.playChimePreview(context)
        val notificationIdKey = when (action) {
            ACTION_CHALLENGE_CYCLE -> {
                val roundId = intent?.getLongExtra(EXTRA_ROUND_ID, 0L) ?: 0L
                "fun_cycle_$roundId"
            }
            else -> {
                val phaseTag = intent?.getStringExtra(EXTRA_PHASE_TAG).orEmpty().ifBlank { "focus" }
                "pomodoro_done_$phaseTag"
            }
        }

        UniCoreNotificationManager.showSystemNotification(
            context = context,
            notificationIdKey = notificationIdKey,
            title = title,
            body = body.ifBlank { title },
            soundEnabled = true,
            targetRoute = "CHALLENGES"
        )
    }

    companion object {
        const val ACTION_POMODORO_FINISHED = "com.example.notifications.ACTION_POMODORO_FINISHED"
        const val ACTION_CHALLENGE_CYCLE = "com.example.notifications.ACTION_CHALLENGE_CYCLE"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_PHASE_TAG = "extra_phase_tag"
        const val EXTRA_ROUND_ID = "extra_round_id"
    }
}
