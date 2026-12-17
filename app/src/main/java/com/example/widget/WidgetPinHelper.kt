package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

sealed class WidgetPinOutcome {
    data object Requested : WidgetPinOutcome()
    data object UnsupportedLauncher : WidgetPinOutcome()
}

object WidgetPinHelper {
    fun requestPinWidget(context: Context): WidgetPinOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return WidgetPinOutcome.UnsupportedLauncher
        }
        val manager = AppWidgetManager.getInstance(context) ?: return WidgetPinOutcome.UnsupportedLauncher
        if (!manager.isRequestPinAppWidgetSupported) {
            return WidgetPinOutcome.UnsupportedLauncher
        }
        val provider = ComponentName(context, AdaptiveDuaWidgetReceiver::class.java)
        val callbackIntent = Intent(context, AdaptiveDuaWidgetReceiver::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        }
        val successCallback = PendingIntent.getBroadcast(
            context,
            0,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val accepted = manager.requestPinAppWidget(provider, null, successCallback)
        return if (accepted) WidgetPinOutcome.Requested else WidgetPinOutcome.UnsupportedLauncher
    }

    fun getActiveWidgetCount(context: Context): Int {
        val manager = AppWidgetManager.getInstance(context) ?: return 0
        val provider = ComponentName(context, AdaptiveDuaWidgetReceiver::class.java)
        return manager.getAppWidgetIds(provider).size
    }
}
