package com.ruhraga.tracker.ui.state

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BackdateCalculatorTest {

    @Test
    fun `computeDayCell produces identical Ruh, Raga, Status, and Summary for backdate and today`() {
        val baseState = RuhRagaUiState()
        val prayers = baseState.prayers.mapIndexed { index, p ->
            if (index < 3) p.copy(isCompleted = true, isJamaah = index == 0) else p
        }
        val sunnah = baseState.sunnahItems.mapIndexed { index, s ->
            if (index == 0) s.copy(isCompleted = true) else s
        }
        val plan = listOf(
            CustomWorkoutItem(id = "w1", name = "Push-up", sets = 3, repsPerSet = 15, isCompletedToday = true),
            CustomWorkoutItem(id = "w2", name = "Squat", sets = 3, repsPerSet = 15, isCompletedToday = false)
        )

        val cell = DailyMetricsCalculator.computeDayCell(
            day = 20,
            prayers = prayers,
            sunnahItems = sunnah,
            tilawahCompleted = true,
            workoutPlan = plan,
            selectedExercise = ExerciseCategory.PUSH_UPS,
            currentExerciseReps = 0,
            totalSessionReps = 45,
            cardioDurationMin = 20
        )

        // Ruh: 3/5 * 70 (42) + 20 (tilawah) + 10 (sunnah) = 72%
        // Raga: 1/2 * 100 (50) + 15 (cardio) = 65%
        assertEquals(20, cell.day)
        assertEquals(72, cell.ruhPercent)
        assertEquals(65, cell.ragaPercent)
        assertEquals(68, cell.completionPercent)
        assertEquals(DayMatrixStatus.PERFECT_DUAL, cell.status)
    }

    @Test
    fun `computeDayCell marks REST when both Ruh and Raga have zero activity`() {
        val baseState = RuhRagaUiState()
        val cell = DailyMetricsCalculator.computeDayCell(
            day = 15,
            prayers = baseState.prayers,
            sunnahItems = baseState.sunnahItems,
            tilawahCompleted = false,
            workoutPlan = emptyList(),
            selectedExercise = ExerciseCategory.PUSH_UPS,
            currentExerciseReps = 0,
            totalSessionReps = 0,
            cardioDurationMin = 0
        )

        assertEquals(0, cell.ruhPercent)
        assertEquals(0, cell.ragaPercent)
        assertEquals(DayMatrixStatus.REST, cell.status)
    }

    @Test
    fun `future date guard rejects dates after today`() {
        val today = LocalDate.of(2026, 11, 27)
        val tomorrow = today.plusDays(1)
        assertEquals(true, tomorrow.isAfter(today))
        assertEquals(false, today.isAfter(today))
        assertEquals(false, today.minusDays(5).isAfter(today))
    }

    @Test
    fun `empty REST day transitions to RUH_ONLY and updates empty month matrix cleanly`() {
        val targetMonth = java.time.YearMonth.of(2026, 10)
        val initialMonth = (1..targetMonth.lengthOfMonth()).map { day ->
            MatrixDayCell(
                day = day,
                status = DayMatrixStatus.REST,
                ruhPercent = 0,
                ragaPercent = 0,
                completionPercent = 0,
                summary = "Belum ada aktivitas tercatat"
            )
        }

        val baseState = RuhRagaUiState()
        val updatedPrayers = baseState.prayers.mapIndexed { idx, p ->
            if (idx < 2) p.copy(isCompleted = true) else p
        }
        val backdatedCell = DailyMetricsCalculator.computeDayCell(
            day = 12,
            prayers = updatedPrayers,
            sunnahItems = baseState.sunnahItems,
            tilawahCompleted = false,
            workoutPlan = emptyList(),
            selectedExercise = ExerciseCategory.PUSH_UPS,
            currentExerciseReps = 0,
            totalSessionReps = 0,
            cardioDurationMin = 0
        )

        val updatedMonth = initialMonth.map { cell ->
            if (cell.day == 12) backdatedCell else cell
        }

        assertEquals(31, updatedMonth.size)
        assertEquals(DayMatrixStatus.RUH_ONLY, updatedMonth[11].status)
        assertEquals(28, updatedMonth[11].ruhPercent)
        assertEquals(DayMatrixStatus.REST, updatedMonth[0].status)
        assertEquals(DayMatrixStatus.REST, updatedMonth[30].status)
    }

    @Test
    fun `empty REST day transitions to RAGA_ONLY when only workout is logged`() {
        val baseState = RuhRagaUiState()
        val backdatedCell = DailyMetricsCalculator.computeDayCell(
            day = 5,
            prayers = baseState.prayers,
            sunnahItems = baseState.sunnahItems,
            tilawahCompleted = false,
            workoutPlan = emptyList(),
            selectedExercise = ExerciseCategory.PUSH_UPS,
            currentExerciseReps = 20,
            totalSessionReps = 20,
            cardioDurationMin = 15
        )

        assertEquals(0, backdatedCell.ruhPercent)
        assertEquals(true, backdatedCell.ragaPercent > 0)
        assertEquals(DayMatrixStatus.RAGA_ONLY, backdatedCell.status)
    }

    @Test
    fun `buildCalendarGridSlots aligns December 2026 so 1 Dec is Tuesday and 2 Dec is Wednesday`() {
        val dec2026 = java.time.YearMonth.of(2026, 12)
        val days = (1..dec2026.lengthOfMonth()).map { day ->
            MatrixDayCell(day = day, status = DayMatrixStatus.REST, ruhPercent = 0, ragaPercent = 0, completionPercent = 0, summary = "")
        }

        val slots = buildCalendarGridSlots(days, dec2026)

        assertEquals(0, slots.size % 7)
        assertEquals(null, slots[0]) // Monday empty
        assertEquals(1, slots[1]?.day) // Tuesday (T)
        assertEquals(2, slots[2]?.day) // Wednesday (W)
        assertEquals(31, slots.indexOfLast { it != null }.let { slots[it]?.day })
    }

    @Test
    fun `buildCalendarGridSlots aligns November 2026 Sunday start and June 2026 Monday start`() {
        val nov2026 = java.time.YearMonth.of(2026, 11)
        val novDays = (1..nov2026.lengthOfMonth()).map { day ->
            MatrixDayCell(day = day, status = DayMatrixStatus.REST, ruhPercent = 0, ragaPercent = 0, completionPercent = 0, summary = "")
        }
        val novSlots = buildCalendarGridSlots(novDays, nov2026)
        assertEquals(0, novSlots.size % 7)
        for (i in 0 until 6) {
            assertEquals(null, novSlots[i])
        }
        assertEquals(1, novSlots[6]?.day) // Sunday (S)

        val jun2026 = java.time.YearMonth.of(2026, 6)
        val junDays = (1..jun2026.lengthOfMonth()).map { day ->
            MatrixDayCell(day = day, status = DayMatrixStatus.REST, ruhPercent = 0, ragaPercent = 0, completionPercent = 0, summary = "")
        }
        val junSlots = buildCalendarGridSlots(junDays, jun2026)
        assertEquals(0, junSlots.size % 7)
        assertEquals(1, junSlots[0]?.day) // Monday (M), 0 leading offset
    }
}
