package com.example.notiontasks.ui

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.*

data class ParsedDateResult(
    val mainDate: LocalDateTime?,
    val reminderDate: LocalDateTime? = null,
    val cleanedTitle: String = ""
)

/**
 * Tente de parser une chaîne de recherche pour en extraire une date et éventuellement un rappel.
 * Gère "mardi 22 à 14h, rappel à 13h"
 */
fun tryParseDate(
    query: String,
    morningTime: Int = 8,
    noonTime: Int = 12,
    eveningTime: Int = 18
): ParsedDateResult {
    val q = query.trim().lowercase()
    if (q.length < 2) return ParsedDateResult(null)

    // Détection robuste du séparateur de rappel
    val keywords = listOf("rappel", "reminder", "alerte", "notif", "rappelle[- ]le[- ]moi", "rappelle[- ]moi", "rappelle", "rappeler", "remind", "préviens", "prévenir")
    var splitIndex = -1
    var matchLength = 0
    
    for (kw in keywords) {
        val regex = Regex(",?\\s*\\b$kw\\b[:\\s]*")
        val match = regex.find(q)
        if (match != null) {
            if (splitIndex == -1 || match.range.first < splitIndex) {
                splitIndex = match.range.first
                matchLength = match.value.length
            }
        }
    }

    val mainPart: String
    val reminderPart: String?
    if (splitIndex != -1) {
        mainPart = q.substring(0, splitIndex)
        reminderPart = q.substring(splitIndex + matchLength)
    } else {
        mainPart = q
        reminderPart = null
    }

    var mainDate = parseSingleDate(mainPart, morningTime = morningTime, noonTime = noonTime, eveningTime = eveningTime)
    var reminderDate: LocalDateTime? = null

    if (reminderPart != null) {
        reminderDate = parseSingleDate(reminderPart, baseDate = mainDate, morningTime = morningTime, noonTime = noonTime, eveningTime = eveningTime)
        if (mainDate != null) {
            if (reminderDate == null) {
                reminderDate = mainDate
                mainDate = null
            } else {
                if (mainDate.isEqual(reminderDate)) {
                    mainDate = null
                }
            }
        }
    }

    // --- LOGIQUE DE NETTOYAGE DU TITRE ---
    var cleaned = query
    
    for (kw in keywords) {
        val regex = Regex(",?\\s*\\b$kw\\b[:\\s]*", RegexOption.IGNORE_CASE)
        cleaned = cleaned.replace(regex, " ")
    }

    val timeRegex = Regex("""\b(?:[àa]\s+|vers\s+)?\d{1,2}\s*[h:]\s*\d{0,2}\b""", RegexOption.IGNORE_CASE)
    val dateRegex = Regex("""\b(?:le\s+)?\d{1,2}\s+(?:janvier|février|mars|avril|mai|juin|juillet|août|septembre|octobre|novembre|décembre|janv|févr|avr|juil|oct|nov|déc)\b""", RegexOption.IGNORE_CASE)
    val dayNumRegex = Regex("""\b(?:le\s+)?(?:lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|lun|mar|mer|jeu|ven|sam|dim)\s+\d{1,2}\b""", RegexOption.IGNORE_CASE)
    val relativeRegex = Regex("""\b(?:[àa]\s+|le\s+|ce\s+|cette\s+|au\s+|pour\s+|dans\s+)?(aujourd'hui|aujourdhui|demain|demin|dmain|après-demain|apres-demain|hier|prochain|matin|midi|soir|déjeuner|dejeuner|après-midi|apres-midi|aprem|weekend|week-end)\b""", RegexOption.IGNORE_CASE)
    val daysRegex = Regex("""\b(?:le\s+|ce\s+)?(lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|lun|mar|mer|jeu|ven|sam|dim)\b""", RegexOption.IGNORE_CASE)

    cleaned = cleaned.replace(timeRegex, " ")
    cleaned = cleaned.replace(dateRegex, " ")
    cleaned = cleaned.replace(dayNumRegex, " ")
    cleaned = cleaned.replace(relativeRegex, " ")
    cleaned = cleaned.replace(daysRegex, " ")

    // Suppression des prépositions et verbes de rappel restants
    val reminderActionRegex = Regex("""\b(?:rappelle[- ](?:le[- ])?moi|rappelle|rappeler|préviens[- ]moi|prévenir)\s+(?:d'|de\s+|que\s+)?|(?<=\s|^)d'\b""", RegexOption.IGNORE_CASE)
    cleaned = cleaned.replace(reminderActionRegex, " ")

    val orphanPrepositions = Regex("""\b([àa]|au|le|la|les|du|vers|pour|dans|en)\s*($|[,\.])""", RegexOption.IGNORE_CASE)
    cleaned = cleaned.replace(orphanPrepositions, "$2")

    cleaned = cleaned.replace(Regex("""\s+"""), " ")
        .replace(Regex("""^[,\s.-]+"""), "")
        .replace(Regex("""[,\s.-]+$"""), "")
        .trim()

    val finalTitle = if (cleaned.isBlank()) query else cleaned

    return ParsedDateResult(mainDate, reminderDate, finalTitle)
}

private fun parseSingleDate(
    text: String,
    baseDate: LocalDateTime? = null,
    morningTime: Int = 8,
    noonTime: Int = 12,
    eveningTime: Int = 18
): LocalDateTime? {
    val q = text.trim().lowercase()
    if (q.isEmpty()) return null

    val literalNow = LocalDate.now().atStartOfDay()
    val now = baseDate ?: literalNow

    var result: LocalDateTime? = null

    // --- 1. Jours de la semaine ---
    val daysList = listOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
    val daysFrList = listOf("dimanche", "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi")
    val daysShortList = listOf("dim", "lun", "mar", "mer", "jeu", "ven", "sam")
    val isProchain = q.contains("prochain")
    val tokens = q.split(Regex("[\\s,']+"))
    var foundDay: DayOfWeek? = null
    for (token in tokens) {
        val clean = token.removePrefix("le").removePrefix("ce").removePrefix("cette")
        var idx = daysFrList.indexOf(clean)
        if (idx == -1) idx = daysShortList.indexOf(clean)
        if (idx == -1 && clean.length >= 3) idx = daysFrList.indexOfFirst { it.startsWith(clean) }
        if (idx != -1) { foundDay = daysList[idx]; break }
    }
    
    if (foundDay != null) {
        var res = literalNow.with(TemporalAdjusters.nextOrSame(foundDay))
        if (isProchain || res.toLocalDate() == LocalDate.now()) {
            res = res.plusWeeks(1)
        }
        result = res
    }

    // --- 2. Mots-clés relatifs ---
    if (q.contains("aujourd'hui") || q.contains("aujourdhui")) {
        result = literalNow
    } else if (q.contains("après-demain") || q.contains("apres-demain")) {
        result = literalNow.plusDays(2)
    } else if (q.contains("demain") || q.contains("demin") || q.contains("dmain")) {
        result = literalNow.plusDays(1)
    } else if (q.contains("hier")) {
        result = literalNow.minusDays(1)
    } else if (q.contains("weekend") || q.contains("week-end")) {
        result = literalNow.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
    }

    // --- 3. Matin, Midi, Soir (Modification de l'Heure seule) ---
    val morningMatch = q.contains("matin")
    val noonMatch = q.contains("midi") || q.contains("déjeuner") || q.contains("dejeuner")
    val afternoonMatch = q.contains("après-midi") || q.contains("apres-midi") || q.contains("aprem")
    val eveningMatch = q.contains("soir")

    if (morningMatch || noonMatch || afternoonMatch || eveningMatch) {
        val base = result ?: now
        val hour = when {
            morningMatch -> morningTime
            noonMatch -> noonTime
            afternoonMatch -> 15
            else -> eveningTime
        }
        result = base.withHour(hour).withMinute(0).withSecond(0).withNano(0)
    }

    val daysFr = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche|lun|mar|mer|jeu|ven|sam|dim"
    
    // --- 4. Format : "mardi 22" ou "22 mardi" ---
    if (result == null || (result.hour == 0 && result.minute == 0 && result.toLocalDate() == LocalDate.now())) {
        val dayNumRegex = Regex("""($daysFr)\s+(\d{1,2})|(\d{1,2})\s+($daysFr)""")
        val match = dayNumRegex.find(q)
        if (match != null) {
            val numStr = match.groupValues[2].ifEmpty { match.groupValues[3] }
            val dayOfMonth = numStr.toIntOrNull()
            if (dayOfMonth != null && dayOfMonth in 1..31) {
                result = (result ?: literalNow).withDayOfMonth(dayOfMonth)
            }
        }
    }

    // --- 5. Format texte : "12 avril" ---
    if (result == null || (result.hour == 0 && result.minute == 0 && result.toLocalDate() == LocalDate.now())) {
        val monthsFr = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
        val monthsShort = listOf("janv", "févr", "mars", "avr", "mai", "juin", "juil", "août", "sept", "oct", "nov", "déc")
        
        val textRegex = Regex("""(?:le\s+)?(\d{1,2})\s+([a-z\u00c0-\u00ff]{2,})""")
        val textMatch = textRegex.find(q)
        if (textMatch != null) {
            val day = textMatch.groupValues[1].toIntOrNull() ?: -1
            val monthStr = textMatch.groupValues[2]
            val monthIndex = monthsFr.indexOfFirst { it.startsWith(monthStr) }.takeIf { it != -1 }
                ?: monthsShort.indexOfFirst { it.startsWith(monthStr) }.takeIf { it != -1 }

            if (monthIndex != null && day in 1..31) {
                result = (result ?: literalNow).withMonth(monthIndex + 1).withDayOfMonth(day)
            }
        }
    }

    // --- 6. Heure (Format numérique : 13h30, 14:00) ---
    val timeRegex = Regex("""(?:[àa]\s+)?(\d{1,2})\s*[h:]\s*(\d{2})?\b""")
    val timeMatches = timeRegex.findAll(q).toList()
    if (timeMatches.isNotEmpty()) {
        val lastMatch = timeMatches.last()
        val res = result ?: now
        val hour = lastMatch.groupValues[1].toIntOrNull() ?: 0
        val minute = lastMatch.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        result = res.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    }

    return result
}
