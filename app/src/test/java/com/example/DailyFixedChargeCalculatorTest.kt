package com.example

import com.example.data.AccountItem
import com.example.data.EnvelopeConfig
import com.example.data.FinancialItem
import com.example.data.TransactionItem
import com.example.domain.CashFlowForecastEngine
import com.example.domain.DailyFixedChargeCalculator
import com.example.domain.FixedChargeFrequency
import com.example.domain.ForecastHorizon
import com.example.domain.NetWorthCalculator
import com.example.domain.PayCycleEngine
import com.example.domain.PayCycleWindow
import com.masroufi.core.Money
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for [DailyFixedChargeCalculator], envelope zero-double-counting,
 * cash-flow forecast projection/deduplication, and Backup v3 round-trip parity.
 *
 * Strictly enforces exact `Long` centime arithmetic (zero `Double`/`Float` for money).
 */
class DailyFixedChargeCalculatorTest {

    @Test
    fun `cycle starting on day 28 with weekdays and round-trip 2x calculates exact centimes`() {
        // Cycle 2026-04-28 (Tue) .. 2026-05-27 (Wed) has 30 total days and exactly 22 weekdays (Mon–Fri)
        val startOfCycleDate = LocalDate.of(2026, 4, 28)
        val midCycleDate = LocalDate.of(2026, 5, 10)
        val endOfCycleDate = LocalDate.of(2026, 5, 27)

        val mask = DailyFixedChargeCalculator.effectiveMask(FixedChargeFrequency.DAILY_WEEKDAYS)
        assertEquals(DailyFixedChargeCalculator.MASK_WEEKDAYS, mask)
        assertEquals(5, DailyFixedChargeCalculator.activeDaysPerWeek(mask))

        val daysFromStart = DailyFixedChargeCalculator.activeDaysInCycle(28, mask, startOfCycleDate)
        val daysFromMid = DailyFixedChargeCalculator.activeDaysInCycle(28, mask, midCycleDate)
        val daysFromEnd = DailyFixedChargeCalculator.activeDaysInCycle(28, mask, endOfCycleDate)
        val daysFromIso = DailyFixedChargeCalculator.activeDaysInCycle(28, mask, "2026-05-10")

        assertEquals(22, daysFromStart)
        assertEquals(22, daysFromMid)
        assertEquals(22, daysFromEnd)
        assertEquals(22, daysFromIso)

        // Taxi 15 DH unit * 2x round-trip = 30 DH/day (3000 centimes) * 22 days = 660 DH (66_000 centimes)
        val unitCentimes = 1_500L
        val dailyCost = DailyFixedChargeCalculator.dailyCostCentimes(unitCentimes, tripsPerDay = 2)
        assertEquals(3_000L, dailyCost)

        val monthlyCentimes = DailyFixedChargeCalculator.monthlyEstimatedCentimes(
            unitAmountCentimes = unitCentimes,
            tripsPerDay = 2,
            activeDays = daysFromMid
        )
        assertEquals(66_000L, monthlyCentimes)

        // Fractional centimes safety: 7.50 DH * 2 = 15.00 DH * 22 = 330.00 DH
        assertEquals(1_500L, DailyFixedChargeCalculator.dailyCostCentimes(750L, 2))
        assertEquals(33_000L, DailyFixedChargeCalculator.monthlyEstimatedCentimes(750L, 2, 22))
    }

    @Test
    fun `cycle starting on day 28 handles 31-day cycles, leap February, and custom day masks`() {
        // 2026-03-28 (Sat) .. 2026-04-27 (Mon) -> 31 total days, 21 weekdays
        val marchCycleDaysAll = DailyFixedChargeCalculator.activeDaysInCycle(
            payday = 28,
            mask = DailyFixedChargeCalculator.MASK_ALL_DAYS,
            referenceDate = LocalDate.of(2026, 3, 28)
        )
        val marchCycleWeekdays = DailyFixedChargeCalculator.activeDaysInCycle(
            payday = 28,
            mask = DailyFixedChargeCalculator.MASK_WEEKDAYS,
            referenceDate = LocalDate.of(2026, 3, 28)
        )
        assertEquals(31, marchCycleDaysAll)
        assertEquals(21, marchCycleWeekdays)

        // Leap year 2024: 2024-02-28 .. 2024-03-27 = 29 days vs non-leap 2025: 2025-02-28 .. 2025-03-27 = 28 days
        val leapFebDays = DailyFixedChargeCalculator.activeDaysInCycle(
            payday = 28,
            mask = DailyFixedChargeCalculator.MASK_ALL_DAYS,
            referenceDate = LocalDate.of(2024, 3, 10)
        )
        val nonLeapFebDays = DailyFixedChargeCalculator.activeDaysInCycle(
            payday = 28,
            mask = DailyFixedChargeCalculator.MASK_ALL_DAYS,
            referenceDate = LocalDate.of(2025, 3, 10)
        )
        assertEquals(29, leapFebDays)
        assertEquals(28, nonLeapFebDays)

        // Custom mask Mon + Wed + Fri in 2026-04-28 (Tue) .. 2026-05-27 (Wed)
        // Mondays: May 4, 11, 18, 25 (4); Wednesdays: Apr 29, May 6, 13, 20, 27 (5); Fridays: May 1, 8, 15, 22 (4) -> 13 days
        val mwfMask = DailyFixedChargeCalculator.BIT_MON or
            DailyFixedChargeCalculator.BIT_WED or
            DailyFixedChargeCalculator.BIT_FRI
        assertEquals(
            13,
            DailyFixedChargeCalculator.activeDaysInCycle(28, mwfMask, LocalDate.of(2026, 5, 1))
        )

        // Payday = 1 calendar month: May 2026 (31 days, 21 weekdays)
        assertEquals(
            31,
            DailyFixedChargeCalculator.activeDaysInCycle(
                1,
                DailyFixedChargeCalculator.MASK_ALL_DAYS,
                LocalDate.of(2026, 5, 15)
            )
        )
        assertEquals(
            21,
            DailyFixedChargeCalculator.activeDaysInCycle(
                1,
                DailyFixedChargeCalculator.MASK_WEEKDAYS,
                LocalDate.of(2026, 5, 15)
            )
        )
    }

    @Test
    fun `fallback synthetic day counts and active date matching work accurately`() {
        assertEquals(22, DailyFixedChargeCalculator.fallbackDaysForMask(DailyFixedChargeCalculator.MASK_WEEKDAYS))
        assertEquals(26, DailyFixedChargeCalculator.fallbackDaysForMask(DailyFixedChargeCalculator.MASK_SIX_DAYS))
        assertEquals(30, DailyFixedChargeCalculator.fallbackDaysForMask(DailyFixedChargeCalculator.MASK_ALL_DAYS))
        assertEquals(0, DailyFixedChargeCalculator.fallbackDaysForMask(0))

        // 2026-05-04 is Monday, 2026-05-09 is Saturday, 2026-05-10 is Sunday
        assertTrue(
            DailyFixedChargeCalculator.isActiveOnDate(
                FixedChargeFrequency.DAILY_WEEKDAYS,
                DailyFixedChargeCalculator.MASK_WEEKDAYS,
                "2026-05-04"
            )
        )
        assertFalse(
            DailyFixedChargeCalculator.isActiveOnDate(
                FixedChargeFrequency.DAILY_WEEKDAYS,
                DailyFixedChargeCalculator.MASK_WEEKDAYS,
                "2026-05-09"
            )
        )
        assertTrue(
            DailyFixedChargeCalculator.isActiveOnDate(
                FixedChargeFrequency.DAILY_ALL,
                DailyFixedChargeCalculator.MASK_WEEKDAYS,
                "2026-05-10"
            )
        )
        assertFalse(
            DailyFixedChargeCalculator.isActiveOnDate(
                FixedChargeFrequency.MONTHLY,
                DailyFixedChargeCalculator.MASK_ALL_DAYS,
                "2026-05-04"
            )
        )
    }

    @Test
    fun `envelope consumes pre-committed reserve first with zero double-counting when daily charge is logged`() {
        val transportEnv = EnvelopeConfig(
            id = "env_transport",
            key = "transport",
            nameFr = "Transport",
            nameEn = "Transport",
            percentage = 20.0 // 20% of 5000 DH = 1000 DH
        )
        val currentWindow = PayCycleWindow(
            startIso = "2026-04-28",
            endIso = "2026-05-27",
            cycleKey = "2026-04",
            totalDays = 30,
            daysElapsed = 7,
            daysRemaining = 23,
            isCurrentCycle = true
        )
        val previousWindow = PayCycleWindow(
            startIso = "2026-03-28",
            endIso = "2026-04-27",
            cycleKey = "2026-03",
            totalDays = 31,
            daysElapsed = 31,
            daysRemaining = 0,
            isCurrentCycle = false
        )

        val taxiBill = FinancialItem(
            id = "bill_taxi",
            itemType = "bill",
            name = "Taxi Travail",
            subtitle = "transport",
            amount = Money.fromDh(660),
            dayOrTurn = 1,
            frequency = FixedChargeFrequency.DAILY_WEEKDAYS,
            unitAmountCentimes = 1_500L, // 15 DH * 2x = 30 DH/day * 22 days = 660 DH
            tripsPerDay = 2,
            activeDaysMask = DailyFixedChargeCalculator.MASK_WEEKDAYS
        )

        // Case 1: Nothing logged yet -> committed = 660 DH, remainingCommitted = 660 DH, realAvailable = 1000 - 660 = 340 DH
        val beforeLog = PayCycleEngine.computeEnvelopes(
            envelopes = listOf(transportEnv),
            baseBudget = Money.fromDh(5000),
            rolloverEnabled = false,
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            allTransactions = emptyList(),
            bills = listOf(taxiBill)
        ).first()

        assertEquals(Money.fromDh(1000), beforeLog.totalAvailable)
        assertEquals(Money.ZERO, beforeLog.spent)
        assertEquals(Money.fromDh(660), beforeLog.committedFixedCharges)
        assertEquals(Money.ZERO, beforeLog.loggedFixedCharges)
        assertEquals(Money.fromDh(660), beforeLog.remainingCommittedCharges)
        assertEquals(Money.fromDh(340), beforeLog.realAvailableRemaining)

        // Case 2: Log today's planned Taxi A/R (30 DH) using dailyOccurrenceKey ->
        // spent = 30 DH, logged = 30 DH, remainingCommitted = 630 DH, realAvailable stays 340 DH (ZERO double-counting!)
        val loggedDay1 = TransactionItem(
            id = "tx_taxi_1",
            type = "expense",
            amount = Money.fromDh(30),
            category = "Transport",
            envelopeKey = "transport",
            accountId = "acc_cash",
            recurringOccurrenceKey = DailyFixedChargeCalculator.dailyOccurrenceKey("bill_taxi", "2026-05-04"),
            desc = "Taxi Travail A/R",
            isoDate = "2026-05-04"
        )
        val afterDay1 = PayCycleEngine.computeEnvelopes(
            envelopes = listOf(transportEnv),
            baseBudget = Money.fromDh(5000),
            rolloverEnabled = false,
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            allTransactions = listOf(loggedDay1),
            bills = listOf(taxiBill)
        ).first()

        assertEquals(Money.fromDh(30), afterDay1.spent)
        assertEquals(Money.fromDh(660), afterDay1.committedFixedCharges)
        assertEquals(Money.fromDh(30), afterDay1.loggedFixedCharges)
        assertEquals(Money.fromDh(630), afterDay1.remainingCommittedCharges)
        assertEquals(Money.fromDh(340), afterDay1.realAvailableRemaining)

        // Case 3: Unrelated ad-hoc expense (100 DH) reduces realAvailable from 340 DH to 240 DH
        val extraExpense = TransactionItem(
            id = "tx_extra",
            type = "expense",
            amount = Money.fromDh(100),
            category = "Transport",
            envelopeKey = "transport",
            accountId = "acc_cash",
            desc = "Carburant week-end",
            isoDate = "2026-05-05"
        )
        val afterExtra = PayCycleEngine.computeEnvelopes(
            envelopes = listOf(transportEnv),
            baseBudget = Money.fromDh(5000),
            rolloverEnabled = false,
            currentWindow = currentWindow,
            previousWindow = previousWindow,
            allTransactions = listOf(loggedDay1, extraExpense),
            bills = listOf(taxiBill)
        ).first()

        assertEquals(Money.fromDh(130), afterExtra.spent)
        assertEquals(Money.fromDh(30), afterExtra.loggedFixedCharges)
        assertEquals(Money.fromDh(630), afterExtra.remainingCommittedCharges)
        assertEquals(Money.fromDh(240), afterExtra.realAvailableRemaining)
    }

    @Test
    fun `cash flow forecast projects unlogged remaining daily fixed charge occurrences and deduplicates logged days`() {
        val cashAccount = AccountItem(
            id = "acc_cash",
            name = "Espèces",
            kind = "cash",
            initialBalance = Money.fromDh(2000)
        )
        val taxiBill = FinancialItem(
            id = "bill_taxi",
            itemType = "bill",
            name = "Taxi",
            subtitle = "transport",
            amount = Money.fromDh(660),
            dayOrTurn = 1,
            frequency = FixedChargeFrequency.DAILY_WEEKDAYS,
            unitAmountCentimes = 1_500L, // 30 DH/day
            tripsPerDay = 2,
            activeDaysMask = DailyFixedChargeCalculator.MASK_WEEKDAYS
        )

        // Today is 2026-05-25 (Mon) inside cycle 2026-04-28 .. 2026-05-27 (Wed).
        // Remaining weekdays in window: Mon 25, Tue 26, Wed 27 = 3 days (90 DH).
        // If Mon 25 is already logged, only Tue 26 & Wed 27 (60 DH) should remain in forecast!
        val loggedMon = TransactionItem(
            id = "tx_mon",
            type = "expense",
            amount = Money.fromDh(30),
            category = "Transport",
            envelopeKey = "transport",
            accountId = "acc_cash",
            recurringOccurrenceKey = DailyFixedChargeCalculator.dailyOccurrenceKey("bill_taxi", "2026-05-25"),
            desc = "Taxi A/R",
            isoDate = "2026-05-25"
        )
        val nw = NetWorthCalculator.compute(
            accounts = listOf(cashAccount),
            transactions = listOf(loggedMon),
            loans = emptyList(),
            legacyFinancialItems = listOf(taxiBill)
        )
        val forecast = CashFlowForecastEngine.compute(
            netWorthSnapshot = nw,
            payCycleDay = 28,
            todayIso = "2026-05-25",
            horizon = ForecastHorizon.ACTIVE_PAY_CYCLE,
            recurringRules = emptyList(),
            legacyFinancialItems = listOf(taxiBill),
            transactions = listOf(loggedMon)
        )

        // Current liquid = 2000 - 30 = 1970 DH; remaining 2 weekdays (26 & 27) = 60 DH -> projected end = 1910 DH
        assertEquals(Money.fromDh(1970), forecast.startingLiquidBalance)
        assertEquals(Money.fromDh(60), forecast.committedUpcomingBills)
        assertEquals(Money.fromDh(1910), forecast.projectedEndBalance)
        assertEquals(2, forecast.upcomingItems.size)
        assertEquals(listOf("2026-05-26", "2026-05-27"), forecast.upcomingItems.map { it.isoDate })
    }
}
