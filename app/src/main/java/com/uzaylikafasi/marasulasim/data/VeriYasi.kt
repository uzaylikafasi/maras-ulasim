package com.uzaylikafasi.marasulasim.data

import com.uzaylikafasi.marasulasim.ArrivalAlert
import com.uzaylikafasi.marasulasim.BuildConfig
import java.time.Instant

/** VERI_YASI anahtarının kararları: verinin yaşı her yerde görünsün, eski sayı canlı sanılmasın. */
object VeriYasi {
    /** Takip 30 saniyede bir yoklar; bu kadar süredir yoklanmayan kart eskidir. */
    const val TRACKING_OLD_MS = 120_000L

    /** Durak 30 sn arayla yenilenir; sunucu önbelleği ve ağ gecikmesi üstüne binince yanıt 50-60 sn'lik olabilir, bu hâlâ olağan. */
    const val SCREEN_OLD_SECONDS = 90L

    /** Yanıt alınırken canlıydı ama ekranda bekledi (ör. uygulama arka plandaydı). */
    fun waitedOnScreen(result: ApiResult, now: Instant, on: Boolean = BuildConfig.VERI_YASI) =
        on && !result.offline && !result.stale && result.isOld(now, SCREEN_OLD_SECONDS)

    /** Widget ve sabit bildirimdeki saat: verinin kaynaktan alındığı an. Kapalıyken kaydın yazıldığı an. */
    fun clockOf(e: StopArrivals.Entry, on: Boolean = BuildConfig.VERI_YASI): Long = if (on) minOf(e.dataAt, e.fetchedAt) else e.fetchedAt

    /** Widget çizildikten sonra dakikalarca değişmez, "canlı" diyemez. */
    fun widgetLabel(estimate: Boolean, on: Boolean = BuildConfig.VERI_YASI) = if (estimate) "tahmin" else if (on) "son veri" else "canlı"

    /** Dar widget'ta saatin yeri yok: adın önüne yazılır. */
    fun narrowName(name: String, clock: String, on: Boolean = BuildConfig.VERI_YASI) = if (on) "$clock · $name" else name

    fun trackingStatus(item: ArrivalAlert, now: Long, on: Boolean = BuildConfig.VERI_YASI) =
        if (on && item.active && item.checkedAt > 0 && now - item.checkedAt > TRACKING_OLD_MS) "${item.status} · veri eski" else item.status

    /** Açık ayrıntıda gösterilen otobüs; [old] ise süre son yanıttan değil, son bilinen değerdir. */
    data class Open(val arrival: Arrival, val old: Boolean)

    /**
     * Açık otobüs ayrıntısı durak yenilendikçe aynı otobüsün yeni süresini gösterir. [last] son görülen hâli: otobüs listeden
     * düştüyse ya da yenileme başarısızsa ([failed]) o kalır ama canlı sayılmaz.
     */
    fun latest(last: Arrival, result: ApiResult?, failed: Boolean = false, on: Boolean = BuildConfig.VERI_YASI): Open {
        if (!on || last.plate.isBlank()) return Open(last, false)
        if (result == null) return Open(last, failed)
        return runCatching { parseArrivals(result.objectData.requiredArray("buses")) }.getOrNull()
            ?.firstOrNull { it.plate == last.plate && it.lineId == last.lineId }?.let { Open(it, false) } ?: Open(last, true)
    }
}
