package com.uzaylikafasi.marasulasim.data

import android.content.Context
import org.json.JSONObject

/**
 * Uygulamayla gelen şehir durak listesi (all-stops.json, ~170 KB). Eskiden harita, durak kartı ve otobüs ekleme ekranı
 * ayrı ayrı ve kısmen ana iş parçacığında ayrıştırıyordu; şimdi bir kez, açılışta arka planda okunur.
 */
class StopCatalog private constructor(val stops: List<Stop>, val lines: Map<Long, List<String>>, private val mahalle: Map<Long, String> = emptyMap()) {
    val byId: Map<Long, Stop> by lazy { stops.associateBy { it.id } }
    val neighbourhoods: List<Neighbourhood> by lazy { groupNeighbourhoods(stops.mapNotNull { s -> mahalle[s.id]?.let { s to it } }) }

    companion object {
        @Volatile private var loaded: StopCatalog? = null

        fun get(context: Context): StopCatalog = loaded ?: synchronized(this) {
            loaded ?: load(context.applicationContext).also { loaded = it }
        }

        /** Açılışta çağrılır: harita ilk durakları istediğinde liste hazırdır. */
        fun preload(context: Context) { Thread({ runCatching { get(context) } }, "durak-katalogu").apply { isDaemon = true }.start() }

        private fun load(context: Context): StopCatalog = runCatching {
            val array = JSONObject(context.assets.open("all-stops.json").bufferedReader().use { it.readText() }).getJSONArray("stops")
            val stops = ArrayList<Stop>(array.length())
            val lines = HashMap<Long, List<String>>()
            val mahalle = HashMap<Long, String>()
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val id = o.getLong("id")
                stops += Stop(id, o.optString("code"), o.optString("name"), o.getDouble("lat"), o.getDouble("lng"))
                o.optString("mahalle").takeIf { it.isNotBlank() }?.let { mahalle[id] = it }
                o.optJSONArray("lines")?.let { a -> lines[id] = (0 until a.length()).map { a.getString(it) } }
            }
            StopCatalog(stops, lines, mahalle)
        }.getOrElse { StopCatalog(emptyList(), emptyMap()) }
    }
}
