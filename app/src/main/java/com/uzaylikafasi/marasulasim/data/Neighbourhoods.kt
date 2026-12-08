package com.uzaylikafasi.marasulasim.data

/** Mahalle araması: durakların mahallesi uygulamayla gelir (all-stops.json, kaynak OpenStreetMap; tools/mahalleler.py). */
data class Neighbourhood(val name: String, val stops: List<Stop>)

/** Türkçe harfleri sadeleştirir, boşluk ve noktalamayı atar: "Bahçeli Evler" ve "bahcelievler" aynı anahtar olur. */
fun foldTr(text: String): String = buildString {
    for (c in text) when (c) {
        'İ', 'I', 'ı', 'i' -> append('i')
        'Ç', 'ç' -> append('c'); 'Ğ', 'ğ' -> append('g'); 'Ö', 'ö' -> append('o')
        'Ş', 'ş' -> append('s'); 'Ü', 'ü' -> append('u')
        else -> if (c.isLetterOrDigit()) append(c.lowercaseChar())
    }
}

private val SUFFIX = Regex("(mahallesi|mahalle|mah)$")

/** Aynı mahallenin farklı yazımlarını birleştirir; en çok kullanılan yazım ad olur. */
fun groupNeighbourhoods(stops: List<Pair<Stop, String>>): List<Neighbourhood> =
    stops.groupBy { foldTr(it.second) }.values.map { group ->
        Neighbourhood(group.groupingBy { it.second }.eachCount().maxBy { it.value }.key, group.map { it.first })
    }

/** Sorguyla eşleşen mahalleler: adı sorguyla başlayanlar önce. "Şazibey mah" de bulur. En az 3 harf. */
fun matchNeighbourhoods(query: String, all: List<Neighbourhood>, limit: Int = 4): List<Neighbourhood> {
    val q = foldTr(query).replace(SUFFIX, "")
    if (q.length < 3) return emptyList()
    return all.mapNotNull { n ->
        val key = foldTr(n.name)
        when { key.startsWith(q) -> 0 to n; q in key -> 1 to n; else -> null }
    }.sortedWith(compareBy({ it.first }, { -it.second.stops.size })).take(limit).map { it.second }
}

/** Son aramalar: en yeni başta, aynı arama bir kez, en çok 8. */
fun pushHistory(history: List<String>, query: String, max: Int = 8): List<String> {
    val q = query.trim().take(60)
    if (q.length < 2) return history
    return (listOf(q) + history.filterNot { it.equals(q, ignoreCase = true) }).take(max)
}
