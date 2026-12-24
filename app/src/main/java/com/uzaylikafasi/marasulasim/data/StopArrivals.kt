package com.uzaylikafasi.marasulasim.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Durak varışlarının ortak kaynağı: widget'lar, sabitlenmiş durak bildirimi ve uygulama aynı durak için aynı anda
 * tek istek atar ([ttlMs] içinde tekrar sorulursa ağa gidilmez). Son yanıt diske yazılır; ağ yokken widget onu
 * "veri eski" diye gösterebilir.
 */
class StopArrivals(
    private val fetch: suspend (Long) -> ApiResult,
    private val dir: File?,
    private val ttlMs: Long = 20_000,
    private val shared: Boolean = com.uzaylikafasi.marasulasim.BuildConfig.ORTAK_BEKLEME_PAYI,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Entry(val stopId: Long, val arrivals: List<Arrival>, val fetchedAt: Long, val estimate: Boolean,
                     val shared: Boolean = com.uzaylikafasi.marasulasim.BuildConfig.ORTAK_BEKLEME_PAYI,
                     /** Verinin kaynaktan alındığı an; geri sayımla gelen yanıtta [fetchedAt]ten eskidir. */
                     val dataAt: Long = fetchedAt) {
        /** [now] anında kalan saniye: kaynak süresinden, yanıt alındığından beri geçen süre düşülür. */
        fun remaining(a: Arrival, now: Long): Int? = shownSeconds(a, live = !estimate, shared = shared)?.let { it - ((now - fetchedAt) / 1000).toInt() }
        /** Sıradaki otobüsler, geçmiş olanlar atılmış, en yakın önce. */
        fun upcoming(now: Long): List<Pair<Arrival, Int?>> = arrivals.map { it to remaining(it, now) }
            .filter { (_, s) -> s == null || s > -30 }.sortedBy { (_, s) -> s ?: Int.MAX_VALUE }
        fun ageMs(now: Long) = now - fetchedAt
    }

    private val entries = ConcurrentHashMap<Long, Entry>()
    private val locks = ConcurrentHashMap<Long, Mutex>()

    fun peek(stopId: Long): Entry? = entries[stopId] ?: readDisk(stopId)?.also { entries[stopId] = it }

    /** Taze kayıt varsa onu, yoksa ağdan yenisini verir. Aynı durağa eş zamanlı çağrılar tek isteği paylaşır. */
    suspend fun get(stopId: Long, force: Boolean = false): Entry = locks.getOrPut(stopId) { Mutex() }.withLock {
        val now = clock()
        entries[stopId]?.takeIf { !force && now - it.fetchedAt < ttlMs }?.let { return@withLock it }
        val result = fetch(stopId)
        val arrivals = parseArrivals(result.objectData.requiredArray("buses"))
        val at = clock()
        val dataAt = result.fetchedAt?.let { runCatching { fetchedInstant(it).toEpochMilli() }.getOrNull() } ?: at
        val entry = Entry(stopId, arrivals, at, result.offline || result.stale, shared, dataAt)
        entries[stopId] = entry
        if (!entry.estimate) writeDisk(entry)
        entry
    }

    private fun file(id: Long) = dir?.let { File(it, "$id.json") }
    private fun writeDisk(e: Entry) = runCatching {
        val f = file(e.stopId) ?: return@runCatching
        f.parentFile?.mkdirs()
        val list = JSONArray()
        e.arrivals.forEach { a ->
            list.put(JSONObject().put("busCode", a.code).put("plate", a.plate).put("remaining_time", a.remaining).put("nextStopName", a.nextStop)
                .put("busName", a.name).put("directionName", a.direction).put("lineId", a.lineId).put("nextStopId", a.nextStopId)
                .apply { a.seconds?.let { put("timeToStop", it) }; a.sourceSeconds?.let { put("sourceTime", it) } })
        }
        val tmp = File(f.path + ".tmp")
        tmp.writeText(JSONObject().put("fetchedAt", e.fetchedAt).put("dataAt", e.dataAt).put("buses", list).toString())
        tmp.renameTo(f)
    }
    private fun readDisk(id: Long): Entry? = runCatching {
        val o = JSONObject(file(id)?.takeIf { it.exists() }?.readText() ?: return null)
        Entry(id, parseArrivals(o.getJSONArray("buses")), o.getLong("fetchedAt"), estimate = false, shared = shared, dataAt = o.optLong("dataAt", o.getLong("fetchedAt")))
    }.getOrNull()
}
