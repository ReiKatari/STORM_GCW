package com.stormgcw.emulator.model

import java.util.Locale

object ArcadeTitleResolver {
    private val SHORTNAME_TO_TITLE: Map<String, String> = mapOf(
        "fzeroax" to "F-Zero AX",
        "fzeroaxm" to "F-Zero AX Monster Ride",
        "gekitou" to "Gekitou Pro Yakyuu",
        "gpkart" to "Mario Kart Arcade GP",
        "mkartag2" to "Mario Kart Arcade GP 2",
        "mkartagp" to "Mario Kart Arcade GP",
        "vs2002" to "Virtua Striker 2002",
        "vs4" to "Virtua Striker 4",
        "vs42006" to "Virtua Striker 4 Ver. 2006",
    )

    fun resolveOrNull(fileNameOrStem: String): String? {
        val stem = fileNameOrStem.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
        if (stem.isBlank()) return null
        val low = stem.lowercase(Locale.ROOT)
        SHORTNAME_TO_TITLE[low]?.let { return it }
        val beforeTag = low.substringBefore('(').substringBefore('[').trim()
        if (beforeTag.isNotEmpty()) {
            SHORTNAME_TO_TITLE[beforeTag]?.let { return it }
        }
        return null
    }
}
