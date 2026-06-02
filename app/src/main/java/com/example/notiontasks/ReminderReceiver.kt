package com.example.notiontasks

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Rappel de tâche"
        val message = intent.getStringExtra("message") ?: "Vous avez une tâche à faire !"
        val id = intent.getIntExtra("id", 0)
        
        NotificationHelper.showNotification(context, title, message, id)
    }
}
