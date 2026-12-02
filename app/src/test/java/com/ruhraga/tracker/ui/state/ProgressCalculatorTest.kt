package com.ruhraga.tracker.ui.state

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ProgressCalculatorTest {

    private fun cell(day: Int, status: DayMatrixStatus, ruh: Int, raga: Int) = MatrixDayCell(
        day = day,
        status = status,
        ruhPercent = ruh,
        ragaPercent = raga,
        completionPercent = (ruh + raga) / 2,
        summary = ""
    )

    @Test
    fun `empty or all REST cells produce zero summary`() {
        val emptySummary = ProgressCalculator.summarizeCells(emptyList())
        assertEquals(PeriodProgressSummary(0, 0, 0, 0), emptySummary)

        val restOnly = listOf(
            cell(1, DayMatrixStatus.REST, 0, 0),
            cell(2, DayMatrixStatus.REST, 0, 0)
        )
        assertEquals(PeriodProgressSummary(0, 0, 0, 0), ProgressCalculator.summarizeCells(restOnly))
    }

    @Test
    fun `THIS_MONTH averages active days including RUH_ONLY days with zero raga`() {
        val currentMonth = listOf(
            cell(18, DayMatrixStatus.PERFECT_DUAL, 70, 93),
            cell(19, DayMatrixStatus.RUH_ONLY, 100, 0),
            cell(20, DayMatrixStatus.PERFECT_DUAL, 100, 100),
            cell(21, DayMatrixStatus.RUH_ONLY, 42, 0),
            cell(22, DayMatrixStatus.PERFECT_DUAL, 100, 100),
            cell(23, DayMatrixStatus.RUH_ONLY, 76, 0),
            cell(24, DayMatrixStatus.PERFECT_DUAL, 90, 100),
            cell(25, DayMatrixStatus.RUH_ONLY, 56, 0),
            cell(26, DayMatrixStatus.RUH_ONLY, 70, 0),
            cell(27, DayMatrixStatus.RUH_ONLY, 24, 0),
            cell(28, DayMatrixStatus.REST, 0, 0)
        )

        val summary = ProgressCalculator.computePeriodSummary(
            period = AnalyticsPeriod.THIS_MONTH,
            currentMonthDays = currentMonth,
            today = LocalDate.of(2026, 11, 27)
        )

        assertEquals(10, summary.activeDaysCount)
        assertEquals(72, summary.ruhPercent)
        assertEquals(39, summary.ragaPercent)
        assertEquals(55, summary.consistencyPercent)
    }

    @Test
    fun `THIS_WEEK averages last 7 days including month boundary tail days`() {
        val prevTail = listOf(
            cell(29, DayMatrixStatus.PERFECT_DUAL, 100, 100),
            cell(30, DayMatrixStatus.RUH_ONLY, 80, 0)
        )
        val currentMonth = listOf(
            cell(1, DayMatrixStatus.RUH_ONLY, 60, 0),
            cell(2, DayMatrixStatus.REST, 0, 0),
            cell(3, DayMatrixStatus.PERFECT_DUAL, 80, 100),
            cell(4, DayMatrixStatus.RUH_ONLY, 40, 0),
            cell(5, DayMatrixStatus.RUH_ONLY, 40, 0),
            cell(6, DayMatrixStatus.PERFECT_DUAL, 100, 100) // outside 7-day window for Dec 5
        )

        val summary = ProgressCalculator.computePeriodSummary(
            period = AnalyticsPeriod.THIS_WEEK,
            currentMonthDays = currentMonth,
            previousMonthTailDays = prevTail,
            today = LocalDate.of(2026, 12, 5)
        )

        // Active days in [Nov 29, Nov 30, Dec 1, Dec 3, Dec 4, Dec 5] = 6 days (Dec 2 is REST)
        assertEquals(6, summary.activeDaysCount)
        assertEquals(66, summary.ruhPercent)
        assertEquals(33, summary.ragaPercent)
        assertEquals(49, summary.consistencyPercent)
    }

    @Test
    fun `ALL_LOG aggregates previous months and current month uniformly`() {
        val prevMonths = listOf(
            cell(10, DayMatrixStatus.PERFECT_DUAL, 100, 100),
            cell(11, DayMatrixStatus.PERFECT_DUAL, 80, 80)
        )
        val currentMonth = listOf(
            cell(27, DayMatrixStatus.RUH_ONLY, 30, 0),
            cell(28, DayMatrixStatus.REST, 0, 0)
        )

        val summary = ProgressCalculator.computePeriodSummary(
            period = AnalyticsPeriod.ALL_LOG,
            currentMonthDays = currentMonth,
            previousMonthsDays = prevMonths,
            today = LocalDate.of(2026, 11, 27)
        )

        assertEquals(3, summary.activeDaysCount)
        assertEquals(70, summary.ruhPercent)
        assertEquals(60, summary.ragaPercent)
        assertEquals(65, summary.consistencyPercent)
    }
}
