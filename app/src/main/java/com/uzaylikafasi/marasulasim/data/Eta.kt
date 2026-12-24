package com.uzaylikafasi.marasulasim.data

import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Varış süresi: kaynağın süresi + duraklarda ve kırmızı ışıklarda bekleme. Kaynak süreyi mesafeden sabit bir hızla
 * hesaplıyor, beklemeleri saymıyor; bu yüzden gerçek varış neredeyse her zaman daha geç.
 *
 * Bekleme payı 8 Aralık 2026 ölçümünden gelir (docs/eta-arastirma.md): 8 merkez durak, 108 otobüs, 260 varış, 8264
 * tahmin. Ham kaynakta ortalama mutlak hata 130 sn (hep erken), bu tabloyla 70 sn. Ölçülen fark durak ve ışık
 * beklemesinin toplamıdır: üstüne ayrıca durak ya da ışık başına saniye EKLENMEZ, yoksa aynı bekleme iki kez sayılır.
 * Tablo, kaynak süresi aralığına göre gerçek/kaynak oranının %40'lık dilimi: ortalamadan biraz erken tarafta kalır ki
 * otobüs kaçırılmasın.
 */
object Eta {
    /** Bu süre ve altındaki otobüs "geliyor" sayılır: pay eklenmez. */
    const val ARRIVING_SECONDS = 60
    /** Eklenen bekleme payının üst sınırı. */
    const val MAX_WAIT_SECONDS = 600
    /** İki yenileme arasında bundan küçük geri sıçramalar (süre yeniden artıyor) gösterilmez. */
    const val JITTER_SECONDS = 45

    /** (kaynak süresi sn, oran); aralarında doğrusal ara değer. */
    private val table = listOf(90 to 1.43, 150 to 1.55, 210 to 1.57, 270 to 1.53, 360 to 1.45, 510 to 1.34, 750 to 1.32, 1050 to 1.04)

    fun factor(source: Int): Double {
        val (x0, k0) = table.first()
        if (source <= x0) return 1 + (k0 - 1) * source.coerceAtLeast(0) / x0 // durağa çok yakın otobüs: oran 1'e iner
        table.zipWithNext().forEach { (a, b) ->
            if (source <= b.first) return a.second + (b.second - a.second) * (source - a.first) / (b.first - a.first)
        }
        return table.last().second
    }

    /**
     * Gösterilecek kalan süre. [nextStopIsTarget]: otobüs önceki durağı geçmiş, sıradaki durağı bakılan durak; arada
     * bekleyeceği durak kalmadığı için pay eklenmez.
     */
    fun arrival(source: Int, nextStopIsTarget: Boolean = false): Int {
        val s = source.coerceAtLeast(0)
        if (nextStopIsTarget || s <= ARRIVING_SECONDS) return s
        return s + (s * (factor(s) - 1)).roundToInt().coerceIn(0, MAX_WAIT_SECONDS)
    }

    /** Küçük yukarı sıçramada önceki gösterilen süre korunur; düşüş ve büyük artış (gerçek gecikme) hemen yansır. */
    fun steady(previous: Int?, fresh: Int): Int =
        if (previous != null && fresh > previous && fresh - previous <= JITTER_SECONDS) previous else fresh
}

/**
 * Canlı durak yanıtına [Eta] hesabını TEK yerde uygular: ekran, takip kartı, uyarılar, widget'lar, sabit bildirim ve
 * bağlantı kopunca geri sayım aynı sayıyı görür. `timeToStop` gösterilecek süre olur, kaynağın süresi `sourceTime`da
 * kalır ("en erken" için). Çevrimdışı model yanıtları buradan geçmez: öğrenilen sefer süresi beklemeleri zaten içerir.
 */
class StopEta(private val clock: () -> Long = System::currentTimeMillis) {
    private class Shown(val seconds: Int, val nextStopIsTarget: Boolean, val at: Long)
    private val shown = ConcurrentHashMap<String, Shown>()

    fun apply(stopId: Long, raw: String): String = runCatching {
        val root = JSONObject(raw)
        val buses = root.getJSONObject("data").getJSONArray("buses")
        val now = clock()
        shown.values.removeAll { now - it.at > MEMORY_MILLIS }
        for (i in 0 until buses.length()) {
            val bus = buses.getJSONObject(i)
            val source = secondsOf(Arrival("", "", bus.optString("remaining_time"), "",
                seconds = bus.optInt("timeToStop", -1).takeIf { !bus.isNull("timeToStop") && it >= 0 })) ?: continue
            val plate = bus.optString("plate")
            val key = if (plate.isBlank()) null else "$stopId|${bus.optString("lineId")}|$plate"
            val previous = key?.let { shown[it] }
            // Kaynak sıradaki durağı bir an geri alırsa süre yeniden uzamasın. Süre belirgin uzadıysa otobüs durağı
            // geçmiş, yeni turu gösteriliyor demektir: bekleme payı yeniden eklenir.
            val last = bus.optLong("nextStopId") == stopId ||
                (previous?.nextStopIsTarget == true && source <= previous.seconds + Eta.JITTER_SECONDS)
            val seconds = Eta.steady(previous?.seconds, Eta.arrival(source, last))
            if (key != null) shown[key] = Shown(seconds, last, now)
            bus.put("sourceTime", source).put("timeToStop", seconds).put("remaining_time", formatDuration(seconds))
        }
        root.toString()
    }.getOrDefault(raw)

    private companion object { const val MEMORY_MILLIS = 90_000L }
}
