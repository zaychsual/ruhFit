package com.ruhraga.tracker.tasmi

/**
 * Normalizes Uthmani Quranic Arabic text for Tasmi' matching and provides
 * Arabic-Indic numeral formatting for Mushaf verse end markers.
 */
object ArabicNormalizer {

    private val HARAKAT_AND_SIGNS_REGEX = Regex(
        "[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u06DD\u08D3-\u08FF]"
    )
    private val NON_ARABIC_LETTER_OR_SPACE_REGEX = Regex("[^\u0621-\u064A\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        var cleaned = HARAKAT_AND_SIGNS_REGEX.replace(input, "")
        cleaned = cleaned
            .replace('\u0622', '\u0627') // آ -> ا
            .replace('\u0623', '\u0627') // أ -> ا
            .replace('\u0625', '\u0627') // إ -> ا
            .replace('\u0671', '\u0627') // ٱ -> ا
            .replace('\u0629', '\u0647') // ة -> ه
            .replace('\u0649', '\u064A') // ى -> ي
            .replace('\u0624', '\u0648') // ؤ -> و
            .replace('\u0626', '\u064A') // ئ -> ي
        cleaned = NON_ARABIC_LETTER_OR_SPACE_REGEX.replace(cleaned, "")
        return WHITESPACE_REGEX.replace(cleaned, " ").trim()
    }

    /**
     * Produces a consonantal skeleton tolerant of Uthmani vs standard Imla'i alif differences
     * (e.g. العلمين vs العالمين, الصرط vs الصراط, الصلوه vs الصلاه).
     */
    fun rasmSkeleton(normalizedWord: String): String {
        if (normalizedWord.isEmpty()) return ""
        val canonical = if (normalizedWord.length >= 4 && normalizedWord.endsWith("\u0648\u0647")) {
            normalizedWord.dropLast(2) + "\u0627\u0647"
        } else {
            normalizedWord
        }
        if (canonical.length < 4) return canonical
        val sb = StringBuilder(canonical.length)
        for (i in canonical.indices) {
            val ch = canonical[i]
            if (i == 0 || ch != '\u0627') {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun tokenize(input: String): List<String> {
        val norm = normalize(input)
        if (norm.isEmpty()) return emptyList()
        return norm.split(' ').filter { it.isNotEmpty() }
    }

    fun toArabicIndicDigits(number: Int): String {
        if (number == 0) return "٠"
        val digits = number.toString()
        val sb = StringBuilder(digits.length)
        for (ch in digits) {
            if (ch in '0'..'9') {
                sb.append(('٠'.code + (ch - '0')).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }
}
