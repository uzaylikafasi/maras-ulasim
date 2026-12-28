package com.uzaylikafasi.marasulasim

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.uzaylikafasi.marasulasim.data.Arrival
import com.uzaylikafasi.marasulasim.data.Stop
import com.uzaylikafasi.marasulasim.data.StopArrivals
import com.uzaylikafasi.marasulasim.data.VeriYasi
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val STOP_PIN_LIFETIME_MS = 90 * 60 * 1000L
const val STOP_PIN_POLL_MS = 30_000L

/** "H/1 · Binevler · 3 dk"; 60 sn altı "şimdi", saniye bilinmiyorsa kaynağın metni. */
fun stopPinLine(a: Arrival, seconds: Int?): String {
    val time = when {
        seconds == null -> a.remaining
        seconds < 60 -> "şimdi"
        else -> "${(seconds + 30) / 60} dk"
    }
    return listOf(a.code, a.direction.ifBlank { a.name }, time).filter { it.isNotBlank() }.joinToString(" · ")
}

fun stopPinLines(upcoming: List<Pair<Arrival, Int?>>): List<String> = upcoming.take(4).map { (a, s) -> stopPinLine(a, s) }

fun stopPinClock(ms: Long): String = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date(ms))

object StopPin {
    const val CHANNEL = "stop-pin"
    const val NOTIFICATION_ID = 1200
    const val ACTION_REFRESH = "com.uzaylikafasi.marasulasim.STOP_PIN_REFRESH"
    const val ACTION_STOP = "com.uzaylikafasi.marasulasim.STOP_PIN_STOP"
    private fun prefs(c: Context) = c.getSharedPreferences("stop-pin", Context.MODE_PRIVATE)

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        c.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Sabit durak", NotificationManager.IMPORTANCE_LOW))
    }

    private fun canNotify(c: Context) =
        (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(c).areNotificationsEnabled()

    /** Durağı bildirime sabitler, öncekinin yerini alır. Bildirim izni yoksa başlamaz ve false döner. */
    fun start(c: Context, stop: Stop): Boolean {
        if (!canNotify(c)) return false
        prefs(c).edit().putLong("id", stop.id).putString("name", stop.name).putString("code", stop.code)
            .putLong("startedAt", System.currentTimeMillis()).apply()
        channel(c)
        return runCatching {
            ContextCompat.startForegroundService(c, Intent(c, StopPinService::class.java))
        }.onFailure { clear(c) }.isSuccess
    }

    fun stop(c: Context) {
        clear(c)
        c.stopService(Intent(c, StopPinService::class.java))
        NotificationManagerCompat.from(c).cancel(NOTIFICATION_ID)
    }

    /** Sabit durak; 90 dakika geçmişse kayıt silinir ve null döner. */
    fun pinned(c: Context): Stop? {
        val p = prefs(c)
        val id = p.getLong("id", 0)
        val started = p.getLong("startedAt", 0)
        val now = System.currentTimeMillis()
        if (id == 0L || now < started || now - started >= STOP_PIN_LIFETIME_MS) {
            if (p.contains("id")) clear(c)
            return null
        }
        return Stop(id, p.getString("code", "") ?: "", p.getString("name", "") ?: "", null, null)
    }

    internal fun startedAt(c: Context) = prefs(c).getLong("startedAt", 0)
    internal fun clear(c: Context) { prefs(c).edit().clear().apply() }
}

/** Sabitlenmiş durağın varışlarını 30 sn'de bir yenileyen, en çok 90 dakikalık dataSync ön plan hizmeti. */
class StopPinService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == StopPin.ACTION_STOP) { finish(); return START_NOT_STICKY }
        StopPin.channel(this)
        val stop = StopPin.pinned(this)
        if (stop == null) { finish(); return START_NOT_STICKY }
        val first = build(stop, emptyList(), null, null, estimate = false, offline = false)
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(StopPin.NOTIFICATION_ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(StopPin.NOTIFICATION_ID, first)
        } catch (_: RuntimeException) { finish(); return START_NOT_STICKY }
        val force = intent?.action == StopPin.ACTION_REFRESH
        val previous = job
        job = scope.launch { previous?.cancelAndJoin(); poll(force) }
        return START_NOT_STICKY
    }

    private suspend fun poll(forceFirst: Boolean) {
        val arrivals = (application as TransportApplication).arrivals
        var force = forceFirst
        val manager = getSystemService(NotificationManager::class.java)
        while (currentCoroutineContext().isActive) {
            val stop = StopPin.pinned(this) ?: break
            var entry: StopArrivals.Entry? = null
            var offline = false
            try { entry = arrivals.get(stop.id, force) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { offline = true; entry = arrivals.peek(stop.id) }
            force = false
            val now = System.currentTimeMillis()
            if (StopPin.pinned(this) == null) break
            val lines = entry?.let { stopPinLines(it.upcoming(now)) }.orEmpty()
            manager.notify(StopPin.NOTIFICATION_ID, build(stop, lines, entry?.let { VeriYasi.clockOf(it) }, entry, entry?.estimate == true, offline, noData = entry == null))
            // Aynı durağı gösteren widget'lar da bu veriyle güncellenir (ayrı istek yok).
            runCatching { com.uzaylikafasi.marasulasim.widget.WidgetRefresh.showStop(this, stop.id) }
            val left = STOP_PIN_LIFETIME_MS - (now - StopPin.startedAt(this))
            delay(minOf(STOP_PIN_POLL_MS, maxOf(left, 1)))
        }
        withContext(NonCancellable) { finish() }
    }

    private fun build(stop: Stop, lines: List<String>, at: Long?, entry: StopArrivals.Entry?, estimate: Boolean, offline: Boolean, noData: Boolean = false): Notification {
        val body = when {
            lines.isNotEmpty() -> lines
            noData && offline -> listOf("Veri alınamadı")
            entry == null -> listOf("Yükleniyor")
            else -> listOf("Yaklaşan otobüs yok")
        }
        val sub = when {
            offline && at != null -> "Bağlantı yok · ${stopPinClock(at)} verisi"
            estimate -> "Tahmin · canlı veri yok"
            else -> null
        }
        val style = NotificationCompat.InboxStyle().also { s -> body.forEach { s.addLine(it) } }
        val b = NotificationCompat.Builder(this, StopPin.CHANNEL).setSmallIcon(R.drawable.ic_stat_bus)
            .setContentTitle(stop.name).setContentText(body.first()).setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 1200,
                Intent(this, MainActivity::class.java).putExtra("open_stop_id", stop.id).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setDeleteIntent(action(StopPin.ACTION_STOP, 1201))
            .addAction(0, "Yenile", action(StopPin.ACTION_REFRESH, 1202))
            .addAction(0, "Durdur", action(StopPin.ACTION_STOP, 1203))
        if (sub != null) b.setSubText(sub)
        if (at != null) b.setWhen(at).setShowWhen(true) else b.setShowWhen(false)
        return b.build()
    }

    private fun action(name: String, code: Int) = PendingIntent.getService(this, code,
        Intent(this, StopPinService::class.java).setAction(name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun finish() {
        StopPin.clear(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) { job?.cancel(); finish() }
    override fun onTimeout(startId: Int) { job?.cancel(); finish() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
