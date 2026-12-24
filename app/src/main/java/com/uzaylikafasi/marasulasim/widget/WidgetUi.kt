package com.uzaylikafasi.marasulasim.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.uzaylikafasi.marasulasim.MainActivity
import com.uzaylikafasi.marasulasim.R
import com.uzaylikafasi.marasulasim.data.Arrival
import com.uzaylikafasi.marasulasim.data.StopArrivals
import com.uzaylikafasi.marasulasim.data.VeriYasi
import com.uzaylikafasi.marasulasim.data.badgeColorFor
import com.uzaylikafasi.marasulasim.data.lineTextColorFor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Widget'ların ortak dili: uygulamanın 2.0 renkleri (gündüz/gece), aynı satır ve rozet biçimi. */
internal object W {
    val text = ColorProvider(day = Color(0xFF0E1726), night = Color(0xFFE8EDF4))
    val muted = ColorProvider(day = Color(0xFF5B6576), night = Color(0xFF93A0B4))
    val primary = ColorProvider(day = Color(0xFF0E6A7A), night = Color(0xFF5CC8D4))
    val live = ColorProvider(day = Color(0xFF0F9F5A), night = Color(0xFF3DDC84))
    val estimate = ColorProvider(day = Color(0xFF6D5BD0), night = Color(0xFFA99BFF))
    val warn = ColorProvider(day = Color(0xFFC81E1E), night = Color(0xFFFF8A80))

    val KEY_STOP = longPreferencesKey("stop_id")
    val KEY_NAME = stringPreferencesKey("stop_name")
    val KEY_CODE = stringPreferencesKey("stop_code")
    val PARAM_WIDGET = ActionParameters.Key<Int>("widget")

    /** Bu yaştan eski veri "eski" sayılır ve süre yerine saat gösterilir. */
    const val STALE_MS = 10 * 60_000L

    fun hex(v: String) = Color(android.graphics.Color.parseColor(v))
    fun badge(code: String) = ColorProvider(day = hex(badgeColorFor(code, false)), night = hex(badgeColorFor(code, true)))
    fun badgeText(code: String) = ColorProvider(day = hex(lineTextColorFor(badgeColorFor(code, false))), night = hex(lineTextColorFor(badgeColorFor(code, true))))
    fun clock(ms: Long): String = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(ms).atZone(ZoneId.of("Europe/Istanbul")))

    /** "3", "şimdi" ya da kaynağın yazısı. Dakika yuvarlanır. */
    fun minutes(seconds: Int?, fallback: String): Pair<String, Boolean> = when {
        seconds == null -> fallback to false
        seconds < 60 -> "şimdi" to false
        else -> "${(seconds + 30) / 60}" to true
    }

    fun openApp(context: Context, stopId: Long?) = actionStartActivity(Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply { stopId?.let { putExtra("open_stop_id", it) } })
}

@Composable
internal fun LineBadge(code: String, big: Boolean = false) {
    Box(GlanceModifier.background(W.badge(code)).cornerRadius(10.dp).padding(horizontal = 8.dp, vertical = if (big) 6.dp else 4.dp),
        contentAlignment = Alignment.Center) {
        Text(code, style = TextStyle(color = W.badgeText(code), fontSize = if (big) 15.sp else 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
internal fun Minutes(seconds: Int?, fallback: String, estimate: Boolean, big: Boolean = false) {
    val (value, isNumber) = W.minutes(seconds, fallback)
    val color = if (estimate) W.estimate else W.text
    Row(verticalAlignment = Alignment.Bottom) {
        Text((if (estimate && isNumber) "~" else "") + value, style = TextStyle(color = color, fontSize = if (big) 30.sp else if (isNumber) 20.sp else 14.sp,
            fontWeight = FontWeight.Bold), maxLines = 1)
        if (isNumber) Text(" dk", style = TextStyle(color = W.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium))
    }
}

/** Bir otobüs satırı: rozet, gittiği yer, sağda dakika. */
@Composable
internal fun ArrivalRow(arrival: Arrival, seconds: Int?, estimate: Boolean, modifier: GlanceModifier = GlanceModifier) {
    Row(modifier.fillMaxWidth().background(ImageProvider(R.drawable.widget_row_bg)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        LineBadge(arrival.code)
        Text(arrival.direction.ifBlank { arrival.name }.ifBlank { arrival.nextStop }, GlanceModifier.defaultWeight().padding(horizontal = 8.dp),
            style = TextStyle(color = W.text, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Minutes(seconds, arrival.remaining, estimate)
    }
}

/** Alt satır: verinin saati ve türü (canlı / tahmin / eski). */
@Composable
internal fun Freshness(entry: StopArrivals.Entry?, now: Long) {
    if (entry == null) return
    val old = entry.ageMs(now) > W.STALE_MS
    val (label, color) = when {
        old -> "veri eski" to W.warn
        entry.estimate -> "tahmin" to W.estimate
        else -> VeriYasi.widgetLabel(false) to if (com.uzaylikafasi.marasulasim.BuildConfig.VERI_YASI) W.muted else W.live
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(6.dp).background(color).cornerRadius(3.dp)) {}
        Text(" $label · ${W.clock(VeriYasi.clockOf(entry))}", style = TextStyle(color = W.muted, fontSize = 11.sp))
    }
}

@Composable
internal fun RefreshButton(widgetId: Int) {
    Image(ImageProvider(R.drawable.ic_widget_refresh), "Yenile",
        GlanceModifier.size(32.dp).padding(6.dp).cornerRadius(16.dp)
            .clickable(actionRunCallback<RefreshAction>(actionParametersOf(W.PARAM_WIDGET to widgetId))),
        colorFilter = ColorFilter.tint(W.muted))
}

@Composable
internal fun Message(title: String, body: String? = null) {
    Column {
        Text(title, style = TextStyle(color = W.text, fontSize = 14.sp, fontWeight = FontWeight.Medium))
        if (body != null) { Spacer(GlanceModifier.height(2.dp)); Text(body, style = TextStyle(color = W.muted, fontSize = 12.sp)) }
    }
}

@Composable
internal fun Gap(w: Int = 0, h: Int = 0) = Spacer(if (w > 0) GlanceModifier.width(w.dp) else GlanceModifier.height(h.dp))
