package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NotificationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val title = intent?.getStringExtra(LumenNotificationHelper.EXTRA_TITLE)
            ?: "Recordatorio de Lumen"
        val body = intent?.getStringExtra(LumenNotificationHelper.EXTRA_BODY)
            ?: "Tu recordatorio programado está listo."
        LumenNotificationHelper.showNotification(context, title, body)
    }
}
