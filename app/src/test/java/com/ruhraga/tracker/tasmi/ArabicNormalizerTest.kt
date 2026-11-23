package com.ruhraga.tracker.tasmi

import org.junit.Assert.assertEquals
import org.junit.Test

class ArabicNormalizerTest {

    @Test
    fun normalize_stripsUthmaniHarakatDaggerAlifTatweelAndWaqf() {
        val uthmani = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ ۝"
        assertEquals("بسم الله الرحمن الرحيم", ArabicNormalizer.normalize(uthmani))
    }

    @Test
    fun normalize_unifiesAlifHamzaTaaMarbutaAndAlifMaksura() {
        val raw = "أَنعَمْتَ إِنَّا آلْآنَ هُدًى رَحْمَةً يُؤْمِنُونَ"
        assertEquals("انعمت انا الان هدي رحمه يومنون", ArabicNormalizer.normalize(raw))
    }

    @Test
    fun toArabicIndicDigits_convertsNumbersProperly() {
        assertEquals("٠", ArabicNormalizer.toArabicIndicDigits(0))
        assertEquals("١", ArabicNormalizer.toArabicIndicDigits(1))
        assertEquals("١٢٣", ArabicNormalizer.toArabicIndicDigits(123))
        assertEquals("٦٠٤", ArabicNormalizer.toArabicIndicDigits(604))
    }
}
