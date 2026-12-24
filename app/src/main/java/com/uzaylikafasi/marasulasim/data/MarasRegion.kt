package com.uzaylikafasi.marasulasim.data

import com.uzaylikafasi.marasulasim.BuildConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformLatest
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.tan

/**
 * Telefona kaydedilen Kahramanmaraş haritası: [ServiceArea] kutusu, yakınlaştırma 0-[MAX_ZOOM].
 *
 * OpenFreeMap koşulları (https://openfreemap.org/tos/, 19 Aralık 2026): indirme başına en çok 3.000 karo ve 50 MB,
 * MapLibre'nin kendi indiricisi ve uygulamayı tanıtan User-Agent. "Kullanıcı başlatır" sözü birden çok parçalı büyük
 * indirmeler için yazılmış; tek parçanın kendiliğinden inmesi açıkça yazmıyor (kapatmak için CEVRIMDISI_OTOMATIK). 13'e kadar 1.853 karo; 14 ile 7.123 karo olur ve sınırı aşar. Daha yakında 13'ün karosu büyütülür.
 */
object MarasRegion {
    const val TILE_HOST = "https://tiles.openfreemap.org"
    const val MAX_ZOOM = 13
    const val MAX_TILES = 3_000
    const val MAX_BYTES = 50_000_000L
    /** Örnek karo ve yazı tipi boylarından kestirim; ayarlarda "yaklaşık" diye yazılır. */
    const val EXPECTED_MB = 25
    /** Haritanın ilk görünümü. */
    val START = Coordinate(37.577, 36.877)

    fun tileCount(maxZoom: Int = MAX_ZOOM): Int = (0..maxZoom).sumOf { z ->
        val n = 1 shl z
        fun x(lon: Double) = ((lon + 180) / 360 * n).toInt()
        fun y(lat: Double) = Math.toRadians(lat).let { ((1 - ln(tan(it) + 1 / cos(it)) / PI) / 2 * n).toInt() }
        (x(ServiceArea.MAX_LONGITUDE) - x(ServiceArea.MIN_LONGITUDE) + 1) * (y(ServiceArea.MIN_LATITUDE) - y(ServiceArea.MAX_LATITUDE) + 1)
    }

    /** Sunucunun karo tanımındaki adres; beklenen biçimde değilse hata. */
    fun tileTemplate(tileJson: String): String = JSONObject(tileJson).getJSONArray("tiles").getString(0).also {
        require(it.startsWith("$TILE_HOST/") && listOf("{z}", "{x}", "{y}").all(it::contains)) { "Karo adresi tanınmadı." }
    }

    /** Bu kadar tur üst üste eksik biten indirme bırakılır; sunucu boşuna yoklanmaz. */
    const val MAX_SHORT_RUNS = 5

    /** Sunucu artık başka bir karo sürümü mü veriyor? Tanınmayan yanıtta hata (eski kayıt korunur). */
    fun newTiles(saved: String?, fresh: String): Boolean = tileTemplate(fresh).let { saved == null || it != tileTemplate(saved) }

    /**
     * Stilin karo kaynağını indirilen sürümün adresine sabitler. Karo adresi sunucuda her hafta değişir; sabitlenmezse
     * yeni sürüm görülünce kayıtlı karolar bulunamaz. Künye (OpenStreetMap, OpenMapTiles, OpenFreeMap) korunur.
     */
    fun pinnedStyle(style: String, tileJson: String): String {
        val tiles = JSONObject(tileJson)
        val source = JSONObject().put("type", "vector").put("tiles", JSONArray().put(tileTemplate(tileJson)))
            .put("minzoom", tiles.optInt("minzoom", 0)).put("maxzoom", tiles.optInt("maxzoom", 14)).put("attribution", tiles.optString("attribution"))
        return JSONObject(style).apply { getJSONObject("sources").put("openmaptiles", source) }.toString()
    }

    /** İnternet kesilince kamera il dışında kaldıysa ilk görünüme döner; içerideyse yerinde kalır (null). */
    fun cameraWhenOffline(target: Coordinate?): Coordinate? = if (target != null && ServiceArea.contains(target)) null else START
}

enum class RegionPhase { NONE, WAITING, DOWNLOADING, READY, FAILED }
data class RegionState(val phase: RegionPhase = RegionPhase.NONE, val done: Long = 0, val total: Long = 0, val bytes: Long = 0, val finishedAt: Long = 0)

/** Ayarlardaki tek satır: durum ve boyut. */
fun regionLine(s: RegionState): String {
    val mb = "%.0f MB".format(Locale.ROOT, s.bytes / 1_000_000.0)
    return when (s.phase) {
        RegionPhase.NONE -> "Yüklü değil · yaklaşık ${MarasRegion.EXPECTED_MB} MB, yalnız Wi-Fi'da iner"
        RegionPhase.WAITING -> "Bekliyor; Wi-Fi'da kendiliğinden sürer" + if (s.bytes > 0) " · $mb indi" else ""
        RegionPhase.DOWNLOADING -> "İniyor" + (if (s.total > 1) " · %${(s.done * 100 / s.total).coerceIn(0, 99)}" else "") + " · $mb"
        RegionPhase.READY -> "Telefonda · $mb · " + DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("tr"))
            .format(Instant.ofEpochMilli(s.finishedAt).atZone(ZoneId.of("Europe/Istanbul"))) + " haritası"
        RegionPhase.FAILED -> "İndirilemedi; yeniden deneyebilirsin"
    }
}

/**
 * Haritanın "internet yok" durumu. İlk değer hemen, sonraki değişimler ancak bir süre sabit kalınca geçer: kısa kopmalarda
 * kapak ve kamera sınırı gidip gelmez. [on] kapalıyken harita hiç çevrimdışı sayılmaz.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun mapOffline(noInternet: Flow<Boolean>, on: Boolean = BuildConfig.CEVRIMDISI_MARAS, toOfflineMs: Long = 4_000, toOnlineMs: Long = 2_000): Flow<Boolean> =
    if (!on) flowOf(false) else flow {
        var shown: Boolean? = null
        noInternet.distinctUntilChanged().transformLatest { off ->
            if (shown != null && shown != off) delay(if (off) toOfflineMs else toOnlineMs)
            emit(off)
        }.collect { if (it != shown) { shown = it; emit(it) } }
    }
