package com.uzaylikafasi.marasulasim.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Haritanın gezilebildiği alan: Kahramanmaraş. Gömülü durak ve güzergâhların tamamı (kuzeyde Afşin-Elbistan dahil,
 * enlem 37,26-38,49, boylam 36,48-37,56) yaklaşık 0,1 derece payla içinde; ServiceAreaTest veriye karşı denetler.
 */
object ServiceArea {
    const val MIN_LATITUDE = 37.15
    const val MAX_LATITUDE = 38.60
    const val MIN_LONGITUDE = 36.35
    const val MAX_LONGITUDE = 37.70
    /** Dikey telefonda alanın yüksekliği kadarını gösteren yakınlaştırma; daha fazla uzaklaşılamaz. */
    const val MIN_ZOOM = 8.3

    fun contains(at: Coordinate) = at.latitude in MIN_LATITUDE..MAX_LATITUDE && at.longitude in MIN_LONGITUDE..MAX_LONGITUDE

    /**
     * Alanın dışını örten GeoJSON çokgeni: dış halka bütün dünya (saat yönünün tersine), delik yukarıdaki kutu (saat
     * yönünde). Uygulamada il sınırı verisi yok; bu yüzden delik ilin gerçek sınırı değil, bu kutu.
     */
    fun outsideMask(): String {
        fun point(longitude: Double, latitude: Double) = JSONArray().put(longitude).put(latitude)
        fun ring(vararg points: JSONArray) = JSONArray().apply { points.forEach { put(it) }; put(points.first()) }
        val world = ring(point(-180.0, -85.0), point(180.0, -85.0), point(180.0, 85.0), point(-180.0, 85.0))
        val hole = ring(point(MIN_LONGITUDE, MIN_LATITUDE), point(MIN_LONGITUDE, MAX_LATITUDE),
            point(MAX_LONGITUDE, MAX_LATITUDE), point(MAX_LONGITUDE, MIN_LATITUDE))
        return JSONObject().put("type", "Feature").put("properties", JSONObject())
            .put("geometry", JSONObject().put("type", "Polygon").put("coordinates", JSONArray().put(world).put(hole))).toString()
    }
}
