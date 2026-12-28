package com.uzaylikafasi.marasulasim.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.uzaylikafasi.marasulasim.R
import com.uzaylikafasi.marasulasim.TransportApplication
import com.uzaylikafasi.marasulasim.data.VeriYasi
import kotlinx.coroutines.flow.first

/** Favori duraklar: her durak için sıradaki iki otobüs. Durak listesi uygulamadaki favorilerden gelir. */
class FavoriteStopsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TransportApplication
        val stops = app.store.settings.first().stops.take(MAX)
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            val now = System.currentTimeMillis()
            val size = LocalSize.current
            val shown = stops.take(if (size.height < 150.dp) 2 else if (size.height < 230.dp) 3 else MAX)
            Column(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg)).padding(12.dp)) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Favori duraklar", GlanceModifier.defaultWeight(), style = TextStyle(color = W.text, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                    // Satırlarda saat yok: gösterilen en eski verinin saati başlıkta
                    if (com.uzaylikafasi.marasulasim.BuildConfig.VERI_YASI) shown.mapNotNull { app.arrivals.peek(it.id) }.minOfOrNull { VeriYasi.clockOf(it) }
                        ?.let { Text(W.clock(it), style = TextStyle(color = W.muted, fontSize = 11.sp)) }
                    RefreshButton(widgetId)
                }
                Gap(h = 6)
                if (shown.isEmpty()) Column(GlanceModifier.clickable(W.openApp(context, null))) {
                    Message("Favori durak yok", "Uygulamada bir durağı yıldızla.")
                }
                shown.forEachIndexed { i, stop ->
                    if (i > 0) Gap(h = 4)
                    val entry = app.arrivals.peek(stop.id)
                    val stale = entry != null && entry.ageMs(now) > W.STALE_MS
                    val next = entry?.upcoming(now).orEmpty().take(2)
                    Row(GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.widget_row_bg)).padding(horizontal = 10.dp, vertical = 7.dp)
                        .clickable(W.openApp(context, stop.id)), verticalAlignment = Alignment.CenterVertically) {
                        Text(stop.name, GlanceModifier.defaultWeight(), style = TextStyle(color = W.text, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        when {
                            entry == null -> Text("…", style = TextStyle(color = W.muted, fontSize = 13.sp))
                            stale -> Text(W.clock(VeriYasi.clockOf(entry)), style = TextStyle(color = W.warn, fontSize = 12.sp))
                            next.isEmpty() -> Text("otobüs yok", style = TextStyle(color = W.muted, fontSize = 12.sp))
                            else -> next.forEach { (a, s) ->
                                Gap(w = 6); LineBadge(a.code); Gap(w = 4); Minutes(s, a.remaining, entry.estimate)
                            }
                        }
                    }
                }
            }
        }
    }

    companion object { const val MAX = 4 }
}
