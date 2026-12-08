package com.uzaylikafasi.marasulasim.data

import kotlin.math.roundToInt

/**
 * Kaynağın varış süresi düzeltmesi. Kaynak süreyi mesafeden sabit bir hızla hesaplıyor; otobüs durakta ve trafikte
 * beklediği için gerçek varış neredeyse her zaman daha geç. 8 Aralık 2026 ölçümü (docs/eta-arastirma.md): 8 merkez
 * durak, 108 otobüs, 260 varış, 8264 tahmin. Ham kaynakta ortalama mutlak hata 130 sn (hep erken), bu tabloyla 70 sn.
 * Tablo, kaynak süresi aralığına göre gerçek/kaynak oranının %40'lık dilimi: ortalamadan biraz erken tarafta kalır ki
 * otobüs kaçırılmasın.
 */
object Eta {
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

    fun corrected(source: Int): Int = (source * factor(source)).roundToInt()
}

/** Ekranda gösterilecek kalan süre: canlı (ya da son canlı veriden geri sayılan) süre düzeltilir, tarife tahmini olduğu gibi kalır. */
fun displaySeconds(a: Arrival, offline: Boolean): Int? = secondsOf(a)?.let { if (offline) it else Eta.corrected(it) }
