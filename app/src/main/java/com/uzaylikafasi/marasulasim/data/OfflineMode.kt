package com.uzaylikafasi.marasulasim.data

/**
 * 2.0: çevrimdışı mod seçimi (Düğme/Otomatik/Kapalı) kalktı. Her istek önce ağa gider; yanıt [SOFT_TIMEOUT_MS] içinde
 * gelmezse kayıtlı kopya, o da yoksa çevrimdışı tahmin hemen gösterilir ve canlı yanıt gelince yerine geçer.
 * Ağ tamamen düşerse aynı sıra son yanıt olur. Anahtar ve hız sınırı hataları tahminle gizlenmez.
 */
object OfflinePolicy {
    const val SOFT_TIMEOUT_MS = 3_000L

    /** Hata sonrası yedeğe düşülür mü: bağlantı/servis kesintisinde evet, anahtar/hız sınırı/bilinmeyen hatada hayır. */
    fun fallbackOn(kind: FailureKind?) = kind?.offlineEligible == true
}

/**
 * Bağlantı kopunca durak varışları için en iyi yedek: son canlı yanıttan geçen süreyi düşmek. 4 dk önce "10 dk"
 * görülen otobüs şimdi ~6 dk'dır; tarifeden tahminden çok daha yakındır. [maxAgeSeconds]'tan eski yanıt kullanılmaz,
 * geçmiş olduğu kesin otobüsler (1 dk'dan fazla) atılır. Uygun değilse null.
 */
object LastLive {
    const val MAX_AGE_SECONDS = 15 * 60L
    private val stopPath = Regex("""^/v1/stops/\d+$""")

    fun applies(path: String) = stopPath.matches(path)

    fun countDown(raw: String, now: java.time.Instant, maxAgeSeconds: Long = MAX_AGE_SECONDS): String? = runCatching {
        val o = org.json.JSONObject(raw)
        val fetched = fetchedInstant(o.getJSONObject("meta").getString("fetched_at"))
        val elapsed = java.time.Duration.between(fetched, now).seconds
        if (elapsed < 0 || elapsed > maxAgeSeconds) return null
        val buses = o.getJSONObject("data").getJSONArray("buses")
        val kept = org.json.JSONArray()
        for (i in 0 until buses.length()) {
            val bus = buses.getJSONObject(i)
            val seconds = bus.optInt("timeToStop", -1).takeIf { !bus.isNull("timeToStop") && it >= 0 }
                ?: secondsOf(Arrival("", "", bus.optString("remaining_time"), ""))
            if (seconds == null) { kept.put(bus); continue }
            val left = seconds - elapsed.toInt()
            if (left < -60) continue
            bus.remove("sourceTime")
            bus.put("timeToStop", left.coerceAtLeast(0)).put("remaining_time", formatDuration(left.coerceAtLeast(0)))
            kept.put(bus)
        }
        o.getJSONObject("data").put("buses", kept)
        o.toString()
    }.getOrNull()
}
