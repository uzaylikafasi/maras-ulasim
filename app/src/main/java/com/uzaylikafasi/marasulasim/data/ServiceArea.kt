package com.uzaylikafasi.marasulasim.data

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
}
