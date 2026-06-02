package com.example.notiontasks.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class TaskWidgetOpaqueReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TaskWidgetOpaque()

    override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
        super.onReceive(context, intent)
        if (intent.action == android.content.Intent.ACTION_DATE_CHANGED || 
            intent.action == android.content.Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == android.content.Intent.ACTION_TIME_CHANGED) {
            val pendingResult = goAsync()
            MainScope().launch {
                try {
                    TaskWidgetOpaque().updateAll(context)
                    TaskWidgetTransparent().updateAll(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

class TaskWidgetTransparentReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TaskWidgetTransparent()

    override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
        super.onReceive(context, intent)
        if (intent.action == android.content.Intent.ACTION_DATE_CHANGED || 
            intent.action == android.content.Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == android.content.Intent.ACTION_TIME_CHANGED) {
            val pendingResult = goAsync()
            MainScope().launch {
                try {
                    TaskWidgetOpaque().updateAll(context)
                    TaskWidgetTransparent().updateAll(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
