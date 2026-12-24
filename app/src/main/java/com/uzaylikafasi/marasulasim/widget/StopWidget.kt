package com.uzaylikafasi.marasulasim.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.uzaylikafasi.marasulasim.R
import com.uzaylikafasi.marasulasim.TransportApplication
import com.uzaylikafasi.marasulasim.data.VeriYasi

/**
 * Durak widget'ı: seçilen durağa yaklaşan otobüsler. Boyuta göre: dar (sıradaki otobüs), orta (3 otobüs), büyük (6 otobüs).
 * "Sıradaki otobüs" widget'ı aynı içeriğin küçük varsayılanlı kaydıdır.
 */
class StopWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TransportApplication
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val prefs = currentState<Preferences>()
            val stopId = prefs[W.KEY_STOP]
            Content(context, widgetId, stopId, prefs[W.KEY_NAME].orEmpty(), prefs[W.KEY_CODE].orEmpty(), stopId?.let { app.arrivals.peek(it) })
        }
    }

    @Composable
    private fun Content(context: Context, widgetId: Int, stopId: Long?, name: String, code: String, entry: com.uzaylikafasi.marasulasim.data.StopArrivals.Entry?) {
        val size = LocalSize.current
        val now = System.currentTimeMillis()
        val root = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg)).padding(12.dp)
        if (stopId == null) {
            Column(root.clickable(actionStartActivity(WidgetConfigActivity.intent(context, widgetId))), verticalAlignment = Alignment.CenterVertically) {
                Message("Durak seç", "Dokun ve bir durak seç.")
            }
            return
        }
        val stale = entry != null && entry.ageMs(now) > W.STALE_MS
        val upcoming = entry?.upcoming(now).orEmpty()
        Column(root.clickable(W.openApp(context, stopId))) {
            if (size.height < MEDIUM.height) {
                // Dar: tek satırda sıradaki otobüs
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val first = upcoming.firstOrNull()
                    if (first != null && !stale) {
                        LineBadge(first.first.code, big = true)
                        Column(GlanceModifier.defaultWeight().padding(horizontal = 8.dp)) {
                            Text(VeriYasi.narrowName(name, W.clock(VeriYasi.clockOf(entry!!))), style = TextStyle(color = W.muted, fontSize = 11.sp), maxLines = 1)
                            Minutes(first.second, first.first.remaining, entry.estimate)
                        }
                    } else Column(GlanceModifier.defaultWeight()) {
                        Text(name, style = TextStyle(color = W.text, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        Text(if (entry == null) "Yükleniyor" else if (stale) "Veri eski · ${W.clock(VeriYasi.clockOf(entry))}" else "Yaklaşan otobüs yok",
                            style = TextStyle(color = W.muted, fontSize = 12.sp), maxLines = 1)
                    }
                    RefreshButton(widgetId)
                }
                return@Column
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(name, style = TextStyle(color = W.text, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (code.isNotBlank()) Text("Durak $code  ", style = TextStyle(color = W.muted, fontSize = 11.sp))
                        Freshness(entry, now)
                    }
                }
                RefreshButton(widgetId)
            }
            Gap(h = 8)
            val rows = if (size.height >= LARGE.height) 6 else if (size.height >= 150.dp) 4 else 3
            when {
                entry == null -> Message("Yükleniyor")
                stale -> Message("Veri eski", "Son veri ${W.clock(VeriYasi.clockOf(entry))}. Yenilemek için dokun.")
                upcoming.isEmpty() -> Message("Şu an yaklaşan otobüs yok")
                else -> upcoming.take(rows).forEachIndexed { i, (a, s) ->
                    if (i > 0) Gap(h = 4)
                    ArrivalRow(a, s, entry.estimate)
                }
            }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 40.dp)
        val MEDIUM = DpSize(200.dp, 110.dp)
        val LARGE = DpSize(200.dp, 240.dp)
    }
}

class StopWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StopWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetRefresh.schedule(context) }
}

/** Ayrı kayıt, aynı içerik: seçicide "Sıradaki otobüs" olarak 2×1 boyutunda çıkar. */
class NextBusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StopWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetRefresh.schedule(context) }
}
