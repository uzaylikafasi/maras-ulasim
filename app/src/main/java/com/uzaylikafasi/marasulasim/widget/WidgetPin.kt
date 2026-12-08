package com.uzaylikafasi.marasulasim.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.uzaylikafasi.marasulasim.data.Stop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Durak kartındaki "Ana ekrana ekle": başlatıcı destekliyorsa durak seçili widget'ı doğrudan ekler. */
object WidgetPin {
    fun supported(context: Context): Boolean = Build.VERSION.SDK_INT >= 26 &&
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    fun request(context: Context, stop: Stop): Boolean {
        if (!supported(context)) return false
        val callback = PendingIntent.getBroadcast(context, stop.id.toInt(),
            Intent(context, PinResultReceiver::class.java).putExtra("stop_id", stop.id).putExtra("stop_name", stop.name).putExtra("stop_code", stop.code),
            // Başlatıcı widget kimliğini bu intent'e ekler; bu yüzden değiştirilebilir olmalı.
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0))
        return AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, StopWidgetReceiver::class.java), null, callback)
    }
}

class PinResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val stopId = intent.getLongExtra("stop_id", -1)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || stopId < 0) return
        val stop = Stop(stopId, intent.getStringExtra("stop_code").orEmpty(), intent.getStringExtra("stop_name").orEmpty(), null, null)
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { withTimeout(9_000) { WidgetConfigActivity.assign(context.applicationContext, widgetId, stop) } } catch (_: Exception) {} finally { pending.finish() }
        }
    }
}
