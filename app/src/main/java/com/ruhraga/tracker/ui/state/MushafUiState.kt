package com.ruhraga.tracker.ui.state

enum class MushafMode(val label: String) {
    QIROAH("Qiroah"),
    TASMI("Tasmi'")
}

enum class TasmiHideStyle(val label: String) {
    HIDE_ALL("Sembunyikan Semua"),
    FIRST_WORD("Tampil Awal Ayat")
}

enum class TasmiWordState {
    HIDDEN,
    REVEALED,
    PEEKED,
    MISTAKE
}

data class SurahInfo(
    val id: Int,
    val nameArabic: String,
    val nameSimple: String,
    val nameTranslated: String,
    val revelationPlace: String,
    val ayahCount: Int,
    val startPage: Int,
    val endPage: Int,
    val bismillahPre: Boolean
)

data class JuzInfo(
    val juzNumber: Int,
    val startPage: Int,
    val startSurahName: String
)

data class MushafWord(
    val id: Int,
    val pageNumber: Int,
    val lineNumber: Int,
    val surahId: Int,
    val ayahNumber: Int,
    val wordPosition: Int,
    val textUthmani: String,
    val textClean: String,
    val isAyahEnd: Boolean
)

sealed interface MushafLineItem {
    data class SurahHeaderLine(val surah: SurahInfo) : MushafLineItem
    data class BasmalahLine(val surahId: Int) : MushafLineItem
    data class TextLine(
        val lineNumber: Int,
        val words: List<MushafWord>,
        val isCentered: Boolean
    ) : MushafLineItem
}

data class MushafPageData(
    val pageNumber: Int,
    val juzNumber: Int,
    val hizbNumber: Int,
    val primarySurah: SurahInfo,
    val lines: List<MushafLineItem>,
    val allWords: List<MushafWord>
)

data class TasmiSessionSummary(
    val pageNumber: Int,
    val surahName: String,
    val totalWords: Int,
    val revealedWords: Int,
    val peekedWords: Int,
    val mistakeWords: List<MushafWord>
)
