package dev.orbit.launcher.util

import java.text.Collator
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turkish text helpers. App labels are sorted and grouped with a tr-TR [Collator] so that
 * Ç, Ğ, İ, I, Ö, Ş and Ü land in their correct positions, and uppercasing follows the
 * Turkish i/ı rules.
 */
object TurkishText {
    val LOCALE: Locale = Locale.forLanguageTag("tr-TR")

    /** Turkish alphabet plus Q/W/X (foreign app names) and "#" for digits/symbols. */
    val ALPHABET: List<String> = listOf(
        "A", "B", "C", "Ç", "D", "E", "F", "G", "Ğ", "H", "I", "İ", "J", "K", "L", "M",
        "N", "O", "Ö", "P", "Q", "R", "S", "Ş", "T", "U", "Ü", "V", "W", "X", "Y", "Z", "#",
    )

    const val FALLBACK_LETTER = "#"

    // Default strength keeps the tr-TR rules that order C < Ç, G < Ğ, I < İ, O < Ö, S < Ş, U < Ü.
    private val collator: Collator = Collator.getInstance(LOCALE)

    fun comparator(): Comparator<String> = Comparator { a, b -> collator.compare(a, b) }

    /** Uppercase the first character with Turkish casing rules; non letters fall into "#". */
    fun groupingLetter(label: String): String {
        val first = label.trim().firstOrNull() ?: return FALLBACK_LETTER
        if (!first.isLetter()) return FALLBACK_LETTER
        return first.uppercase(LOCALE)
    }

    /**
     * Case-insensitive contains that understands Turkish: strict first, folded as a fallback.
     *
     * Strict matches tr-TR rules (İ/i and I/ı stay distinct), so typing "ış" finds "Işık" and
     * not "İstanbul". The folded pass lets a plain keyboard find "Instagram" from "insta" and
     * "Şişli" from "sisli". List filtering prefers strict hits so precision never drops; the
     * folded pass is only used when nothing matched strictly (see [matchesFolded]).
     */
    fun matches(label: String, query: String): Boolean =
        matchesStrict(label, query) || matchesFolded(label, query)

    /** Turkish-aware, case-insensitive contains with the exact tr-TR casing rules. */
    fun matchesStrict(label: String, query: String): Boolean {
        if (query.isBlank()) return true
        val probe = query.trim()
        if (probe.isEmpty()) return true
        return label.lowercase(LOCALE).contains(probe.lowercase(LOCALE))
    }

    /** Case-insensitive contains that ignores Turkish diacritics on both sides. */
    fun matchesFolded(label: String, query: String): Boolean {
        if (query.isBlank()) return true
        val probe = query.trim()
        if (probe.isEmpty()) return true
        return fold(label).contains(fold(probe))
    }

    /** Lowercase and strip the Turkish diacritics that keyboards often omit. */
    private fun fold(text: String): String {
        val lowered = text.lowercase(Locale.ROOT).replace("\u0307", "")
        return buildString(lowered.length) {
            for (ch in lowered) {
                append(
                    when (ch) {
                        'ı' -> 'i'
                        'ç' -> 'c'
                        'ğ' -> 'g'
                        'ö' -> 'o'
                        'ş' -> 's'
                        'ü' -> 'u'
                        'â' -> 'a'
                        'î' -> 'i'
                        'û' -> 'u'
                        else -> ch
                    },
                )
            }
        }
    }

    val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", LOCALE)
    val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM EEEE", LOCALE)

    fun formatTime(time: LocalDateTime): String = time.format(TIME_FORMAT)
    fun formatDate(time: LocalDateTime): String = time.format(DATE_FORMAT)
}
