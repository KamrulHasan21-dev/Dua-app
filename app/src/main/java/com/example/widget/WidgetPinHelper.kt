package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetReceiver

enum class WidgetSizePreset(
    val labelBn: String,
    val receiverClass: Class<out GlanceAppWidgetReceiver>,
) {
    SMALL_2X2("ছোট (২×২)", AdaptiveDuaWidgetReceiverSmall::class.java),
    MEDIUM_4X2("মাঝারি (৪×২)", AdaptiveDuaWidgetReceiver::class.java),
    LARGE_4X4("বড় (৪×৪)", AdaptiveDuaWidgetReceiverLarge::class.java),
}

sealed class WidgetPinOutcome {
    data object Requested : WidgetPinOutcome()
    data object UnsupportedLauncher : WidgetPinOutcome()
}

object WidgetPinHelper {
    val ALL_RECEIVER_CLASSES: List<Class<out GlanceAppWidgetReceiver>> = listOf(
        AdaptiveDuaWidgetReceiverSmall::class.java,
        AdaptiveDuaWidgetReceiver::class.java,
        AdaptiveDuaWidgetReceiverLarge::class.java,
    )

    fun requestPinWidget(
        context: Context,
        sizePreset: WidgetSizePreset = WidgetSizePreset.MEDIUM_4X2,
    ): WidgetPinOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return WidgetPinOutcome.UnsupportedLauncher
        }
        val manager = AppWidgetManager.getInstance(context) ?: return WidgetPinOutcome.UnsupportedLauncher
        if (!manager.isRequestPinAppWidgetSupported) {
            return WidgetPinOutcome.UnsupportedLauncher
        }
        val receiverClass = sizePreset.receiverClass
        val provider = ComponentName(context, receiverClass)
        val callbackIntent = Intent(context, receiverClass).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        }
        val successCallback = PendingIntent.getBroadcast(
            context,
            sizePreset.ordinal,
            callbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val accepted = manager.requestPinAppWidget(provider, null, successCallback)
        return if (accepted) WidgetPinOutcome.Requested else WidgetPinOutcome.UnsupportedLauncher
    }

    fun getActiveWidgetCount(context: Context): Int {
        val manager = AppWidgetManager.getInstance(context) ?: return 0
        return ALL_RECEIVER_CLASSES.sumOf { receiverClass ->
            val provider = ComponentName(context, receiverClass)
            manager.getAppWidgetIds(provider).size
        }
    }
}
