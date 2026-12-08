package com.uzaylikafasi.marasulasim.ui

import com.uzaylikafasi.marasulasim.data.Line

/** Hat adından gidilen yer: "K. SANAYİ - BİNEVLER (Gidiş)" → "BİNEVLER". */
fun destinationOf(line: Line): String =
    line.name.replace(Regex("\\s*\\(.*?\\)\\s*"), " ").substringAfterLast(" - ").trim().ifBlank { line.directionName }
