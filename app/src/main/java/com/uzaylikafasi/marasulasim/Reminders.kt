package com.uzaylikafasi.marasulasim

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import com.uzaylikafasi.marasulasim.data.*
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.app.NotificationCompat
import java.time.*
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class Reminder(val id: String = UUID.randomUUID().toString(), val title: String,
                    val hour: Int, val minute: Int, val days: Set<Int>) {
    fun json() = JSONObject().put("id", id).put("title", title).put("hour", hour).put("minute", minute)
        .put("days", JSONArray(days.sorted()))
}

fun nextOccurrence(hour: Int, minute: Int, days: Set<Int>, now: ZonedDateTime): ZonedDateTime {
    require(hour in 0..23 && minute in 0..59 && days.isNotEmpty() && days.all { it in 1..7 })
    return (0..7).map { now.toLocalDate().plusDays(it.toLong()).atTime(hour, minute).atZone(now.zone) }
        .first { it.dayOfWeek.value in days && it.isAfter(now) }
}

private const val PLAIN_TEXT = "Çıkmadan önce hat ve sefer bilgilerini kontrol et."

/** Favori hatların tarifedeki sıradaki kalkışı (ilk duraktan); en çok üç hat. Bilinen sefer yoksa null. */
fun nextTripsText(model: OfflineModel, favorites: List<Line>, now: ZonedDateTime): String? {
    val minute = now.hour * 60 + now.minute
    val day = dayTypeOf(now)
    val next = favorites.mapNotNull { favorite ->
        val line = model.line(favorite.id) ?: return@mapNotNull null
        model.departures(line, day).firstOrNull { it >= minute }?.let { favorite.code to it }
    }.sortedBy { it.second }.distinctBy { it.first }.take(3)
    if (next.isEmpty()) return null
    return next.joinToString(" · ", prefix = "İlk duraktan sıradaki sefer: ") { (code, time) -> "%s %02d:%02d".format(code, time / 60, time % 60) }
}

object Reminders {
    private const val CHANNEL = "trip-reminders"
    private fun preferences(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    fun list(context: Context): List<Reminder> = runCatching {
        JSONArray(preferences(context).getString("items", "[]")).objects().map { o ->
            val days = o.getJSONArray("days")
            Reminder(o.getString("id"), o.getString("title"), o.getInt("hour"), o.getInt("minute"),
                (0 until days.length()).map { days.getInt(it) }.toSet())
        }
    }.getOrDefault(emptyList())
    fun save(context: Context, reminder: Reminder) {
        require(reminder.title.isNotBlank() && reminder.title.length <= 80)
        nextOccurrence(reminder.hour, reminder.minute, reminder.days, ZonedDateTime.now())
        val values = list(context).filter { it.id != reminder.id } + reminder
        preferences(context).edit().putString("items", JSONArray(values.map { it.json() }).toString()).apply()
        schedule(context, reminder)
    }
    fun delete(context: Context, reminder: Reminder) {
        val values = list(context).filter { it.id != reminder.id }
        preferences(context).edit().putString("items", JSONArray(values.map { it.json() }).toString()).apply()
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, reminder.id))
    }
    private fun pending(context: Context, id: String): PendingIntent = PendingIntent.getBroadcast(context, 0,
        Intent(context, ReminderReceiver::class.java).setAction("trip.$id").putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun schedule(context: Context, reminder: Reminder) {
        val next = nextOccurrence(reminder.hour, reminder.minute, reminder.days, ZonedDateTime.now())
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending(context, reminder.id))
    }
    fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return // Bildirim kanalı Android 8'de geldi; eskide kanal yok
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Yolculuk hatırlatmaları", NotificationManager.IMPORTANCE_DEFAULT))
    }
    fun enabled(context: Context): Boolean = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 26 || context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE) &&
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    fun show(context: Context, reminder: Reminder, detail: String? = null) {
        if (!enabled(context)) return
        channel(context)
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_bus).setColor(0xFF007B83.toInt())
            .setContentTitle(reminder.title).setContentText(detail ?: PLAIN_TEXT)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail ?: PLAIN_TEXT))
            .setContentIntent(open).setAutoCancel(true).build()
        context.getSystemService(NotificationManager::class.java).notify(reminder.id.hashCode(), notification)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val item = Reminders.list(context).firstOrNull { it.id == intent.getStringExtra("id") } ?: return
        Reminders.schedule(context, item)
        val app = context.applicationContext as TransportApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Tarife okunamazsa hatırlatma yine düz metinle gelir.
                val detail = runCatching {
                    app.modelStore.model()?.let { nextTripsText(it, app.store.settings.first().lines, ZonedDateTime.now()) }
                }.getOrNull()
                Reminders.show(context, item, detail)
            } finally {
                pending.finish()
            }
        }
    }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) return
        Reminders.list(context).forEach { Reminders.schedule(context, it) }
    }
}
