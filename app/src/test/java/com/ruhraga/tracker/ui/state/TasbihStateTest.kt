package com.ruhraga.tracker.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasbihStateTest {

    @Test
    fun `isPhaseCompletionTap triggers only on final tap of each phase`() {
        assertFalse(TasbihState(subhanallah = 0).isPhaseCompletionTap())
        assertFalse(TasbihState(subhanallah = 31).isPhaseCompletionTap())
        assertTrue(TasbihState(subhanallah = 32).isPhaseCompletionTap())

        assertFalse(TasbihState(subhanallah = 33, alhamdulillah = 31).isPhaseCompletionTap())
        assertTrue(TasbihState(subhanallah = 33, alhamdulillah = 32).isPhaseCompletionTap())

        assertFalse(TasbihState(subhanallah = 33, alhamdulillah = 33, allahuAkbar = 31).isPhaseCompletionTap())
        assertTrue(TasbihState(subhanallah = 33, alhamdulillah = 33, allahuAkbar = 32).isPhaseCompletionTap())

        // Tapping after full 33/33/33 resets cycle instead of phase completion
        assertFalse(TasbihState(subhanallah = 33, alhamdulillah = 33, allahuAkbar = 33).isPhaseCompletionTap())
    }

    @Test
    fun `nextState advances phases and resets after completing all three`() {
        val afterSubhanallah = TasbihState(subhanallah = 32).nextState()
        assertEquals(33, afterSubhanallah.subhanallah)
        assertEquals(1, afterSubhanallah.activePhaseIndex)

        val afterAll = TasbihState(subhanallah = 33, alhamdulillah = 33, allahuAkbar = 33).nextState()
        assertEquals(TasbihState(0, 0, 0), afterAll)
    }
}
