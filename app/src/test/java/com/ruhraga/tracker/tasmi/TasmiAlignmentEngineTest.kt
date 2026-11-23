package com.ruhraga.tracker.tasmi

import com.ruhraga.tracker.ui.state.MushafWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasmiAlignmentEngineTest {

    private fun word(
        id: Int,
        uthmani: String,
        ayah: Int = 1,
        pos: Int = id,
        surah: Int = 1
    ): MushafWord =
        MushafWord(
            id = id,
            pageNumber = 1,
            lineNumber = 2,
            surahId = surah,
            ayahNumber = ayah,
            wordPosition = pos,
            textUthmani = uthmani,
            textClean = ArabicNormalizer.normalize(uthmani),
            isAyahEnd = false
        )

    private fun alFatihahWords(): List<MushafWord> = listOf(
        word(1, "بِسْمِ", 1, 1),
        word(2, "ٱللَّهِ", 1, 2),
        word(3, "ٱلرَّحْمَـٰنِ", 1, 3),
        word(4, "ٱلرَّحِيمِ", 1, 4),
        word(5, "ٱلْحَمْدُ", 2, 1),
        word(6, "لِلَّهِ", 2, 2),
        word(7, "رَبِّ", 2, 3),
        word(8, "ٱلْعَـٰلَمِينَ", 2, 4),
        word(9, "ٱلرَّحْمَـٰنِ", 3, 1),
        word(10, "ٱلرَّحِيمِ", 3, 2),
        word(11, "مَـٰلِكِ", 4, 1),
        word(12, "يَوْمِ", 4, 2),
        word(13, "ٱلدِّينِ", 4, 3),
        word(14, "إِيَّاكَ", 5, 1),
        word(15, "نَعْبُدُ", 5, 2),
        word(16, "وَإِيَّاكَ", 5, 3),
        word(17, "نَسْتَعِينُ", 5, 4),
        word(18, "ٱهْدِنَا", 6, 1),
        word(19, "ٱلصِّرَٰطَ", 6, 2),
        word(20, "ٱلْمُسْتَقِيمَ", 6, 3),
        word(21, "صِرَٰطَ", 7, 1),
        word(22, "ٱلَّذِينَ", 7, 2),
        word(23, "أَنْعَمْتَ", 7, 3),
        word(24, "عَلَيْهِمْ", 7, 4),
        word(25, "غَيْرِ", 7, 5),
        word(26, "ٱلْمَغْضُوبِ", 7, 6),
        word(27, "عَلَيْهِمْ", 7, 7),
        word(28, "وَلَا", 7, 8),
        word(29, "ٱلضَّآلِّينَ", 7, 9)
    )

    @Test
    fun processTranscript_matchesFullAlFatihahWithImlaiDifferences() {
        val engine = TasmiAlignmentEngine(alFatihahWords())
        val imlaiRecitation =
            "بسم الله الرحمن الرحيم الحمد لله رب العالمين الرحمن الرحيم " +
                "مالك يوم الدين اياك نعبد واياك نستعين اهدنا الصراط المستقيم " +
                "صراط الذين انعمت عليهم غير المغضوب عليهم ولا الضالين"

        val result = engine.processTranscript(imlaiRecitation, isFinal = true)
        assertEquals(29, result.matchedCount)
        assertTrue(result.newlyMissedWordIds.isEmpty())
        assertFalse(result.mismatchDetected)
        assertTrue(result.pageCompleted)
    }

    @Test
    fun processTranscript_detectsSkippedWordOnFinalSegment() {
        val words = listOf(
            word(1, "ٱلْحَمْدُ"),
            word(2, "لِلَّهِ"),
            word(3, "رَبِّ"),
            word(4, "ٱلْعَـٰلَمِينَ")
        )
        val engine = TasmiAlignmentEngine(words)
        val result = engine.processTranscript("الحمد رب العالمين", isFinal = true)

        assertEquals(listOf(1, 3, 4), result.newlyRevealedWordIds)
        assertEquals(listOf(2), result.newlyMissedWordIds)
        assertEquals(4, result.nextCursorIndex)
        assertFalse(result.mismatchDetected)
    }

    @Test
    fun processTranscript_supportsTwoToOneSpokenMergeAndOneToTwoSplit() {
        val words = listOf(
            word(1, "يَـٰٓأَيُّهَا"),
            word(2, "ٱلَّذِينَ"),
            word(3, "ءَامَنُوا۟"),
            word(4, "أَلَّا")
        )
        val engine = TasmiAlignmentEngine(words)
        val r1 = engine.processTranscript("يا أيها الذين آمنوا", isFinal = true)
        assertEquals(listOf(1, 2, 3), r1.newlyRevealedWordIds)

        val engine2 = TasmiAlignmentEngine(listOf(word(10, "أَن"), word(11, "لَّا")))
        val r2 = engine2.processTranscript("ألا", isFinal = true)
        assertEquals(listOf(10, 11), r2.newlyRevealedWordIds)
    }

    @Test
    fun processTranscript_partialFollowedByFinalCommitsWithoutDoubleAdvancing() {
        val words = listOf(
            word(1, "بِسْمِ"),
            word(2, "ٱللَّهِ"),
            word(3, "ٱلرَّحْمَـٰنِ"),
            word(4, "ٱلرَّحِيمِ")
        )
        val engine = TasmiAlignmentEngine(words)

        val partial = engine.processTranscript("بسم الله", isFinal = false)
        assertEquals(listOf(1, 2), partial.newlyRevealedWordIds)
        assertEquals(2, partial.nextCursorIndex)
        assertTrue(partial.newlyMissedWordIds.isEmpty())

        val finalRes = engine.processTranscript("بسم الله الرحمن الرحيم", isFinal = true)
        assertEquals(listOf(1, 2, 3, 4), finalRes.newlyRevealedWordIds)
        assertEquals(4, finalRes.nextCursorIndex)
        assertTrue(finalRes.pageCompleted)
    }

    @Test
    fun processTranscript_unrelatedArabicMarksMismatchWithoutAdvancingCursor() {
        val words = listOf(
            word(1, "قُلْ"),
            word(2, "هُوَ"),
            word(3, "ٱللَّهُ"),
            word(4, "أَحَدٌ")
        )
        val engine = TasmiAlignmentEngine(words)
        val result = engine.processTranscript("سبحانك اللهم وبحمدك", isFinal = true)

        assertTrue(result.newlyRevealedWordIds.isEmpty())
        assertEquals(0, result.nextCursorIndex)
        assertTrue(result.mismatchDetected)
        assertFalse(result.pageCompleted)
    }

    private fun page604Words(): List<MushafWord> = listOf(
        // Al-Ikhlas (112)
        word(1, "قُلْ", ayah = 1, pos = 1, surah = 112),
        word(2, "هُوَ", ayah = 1, pos = 2, surah = 112),
        word(3, "ٱللَّهُ", ayah = 1, pos = 3, surah = 112),
        word(4, "أَحَدٌ", ayah = 1, pos = 4, surah = 112),
        // Al-Falaq (113)
        word(10, "قُلْ", ayah = 1, pos = 1, surah = 113),
        word(11, "أَعُوذُ", ayah = 1, pos = 2, surah = 113),
        word(12, "بِرَبِّ", ayah = 1, pos = 3, surah = 113),
        word(13, "ٱلْفَلَقِ", ayah = 1, pos = 4, surah = 113),
        // An-Nas (114)
        word(20, "قُلْ", ayah = 1, pos = 1, surah = 114),
        word(21, "أَعُوذُ", ayah = 1, pos = 2, surah = 114),
        word(22, "بِرَبِّ", ayah = 1, pos = 3, surah = 114),
        word(23, "ٱلنَّاسِ", ayah = 1, pos = 4, surah = 114)
    )

    @Test
    fun jumpToSurahStart_targetsAnNasOnMultiSurahPage604() {
        val engine = TasmiAlignmentEngine(page604Words())
        assertTrue(engine.jumpToSurahStart(114))
        assertEquals(20, engine.currentTargetWordId())

        val res = engine.processTranscript("قل أعوذ برب الناس", isFinal = true)
        assertEquals(listOf(20, 21, 22, 23), res.newlyRevealedWordIds)
        assertTrue(res.newlyMissedWordIds.isEmpty())
        assertTrue(res.pageCompleted)
    }

    @Test
    fun processTranscript_standaloneTaawudzBeforeAnNasDoesNotMismatchOrSkipQul() {
        val engine = TasmiAlignmentEngine(page604Words())
        assertTrue(engine.jumpToSurahStart(114))

        val res = engine.processTranscript("أعوذ بالله من الشيطان الرجيم", isFinal = true)
        assertEquals(TasmiIntroType.TAAWUDZ, res.introRecited)
        assertFalse(res.mismatchDetected)
        assertTrue(res.newlyRevealedWordIds.isEmpty())
        assertTrue(res.newlyMissedWordIds.isEmpty())
        assertEquals(20, engine.currentTargetWordId())
    }

    @Test
    fun processTranscript_standaloneBasmalahBeforeAnNasDoesNotMismatch() {
        val engine = TasmiAlignmentEngine(page604Words())
        assertTrue(engine.jumpToSurahStart(114))

        val res = engine.processTranscript("بسم الله الرحمن الرحيم", isFinal = true)
        assertEquals(TasmiIntroType.BASMALAH, res.introRecited)
        assertFalse(res.mismatchDetected)
        assertTrue(res.newlyRevealedWordIds.isEmpty())
        assertTrue(res.newlyMissedWordIds.isEmpty())
        assertEquals(20, engine.currentTargetWordId())
    }

    @Test
    fun processTranscript_taawudzBasmalahAndAnNasInOneBreathRevealsAyahCleanly() {
        val engine = TasmiAlignmentEngine(page604Words())
        assertTrue(engine.jumpToSurahStart(114))

        val res = engine.processTranscript(
            "أعوذ بالله من الشيطان الرجيم بسم الله الرحمن الرحيم قل أعوذ برب الناس",
            isFinal = true
        )
        assertEquals(listOf(20, 21, 22, 23), res.newlyRevealedWordIds)
        assertTrue(res.newlyMissedWordIds.isEmpty())
        assertFalse(res.mismatchDetected)
        assertTrue(res.pageCompleted)
    }

    @Test
    fun processTranscript_basmalahOnAlFatihahAyah1IsRevealedNotStripped() {
        val engine = TasmiAlignmentEngine(alFatihahWords())
        val res = engine.processTranscript("بسم الله الرحمن الرحيم", isFinal = true)
        assertEquals(listOf(1, 2, 3, 4), res.newlyRevealedWordIds)
        assertEquals(null, res.introRecited)
    }
}
