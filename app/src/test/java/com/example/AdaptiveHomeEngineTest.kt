package com.example

import com.example.data.EnvelopeConfig
import com.example.data.FinancialItem
import com.example.data.TransactionItem
import com.example.data.UserProfile
import com.example.domain.AdaptiveHomeEngine
import com.example.domain.AdaptiveHomeModule
import com.example.domain.EnvelopeStatus
import com.example.domain.HomeMood
import com.example.domain.ModuleOverrideMode
import com.example.domain.PayCycleWindow
import com.example.domain.UrgentHomeAction
import com.example.ui.DashboardState
import com.masroufi.core.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveHomeEngineTest {

    private fun baseState(
        remainingBudget: Money = Money.fromDh(3000),
        totalAvailable: Money = Money.fromDh(6000),
        cycleExpenses: Money = Money.fromDh(3000),
        daysRemaining: Int = 15,
        startIso: String = "2026-05-01",
        endIso: String = "2026-05-31",
        envelopes: List<EnvelopeStatus> = defaultEnvelopes(spentDh = 500, limitDh = 2000),
        bills: List<FinancialItem> = emptyList(),
        presets: List<FinancialItem> = listOf(
            FinancialItem(id = "p1", itemType = "preset", name = "Café", amount = Money.fromDh(15))
        ),
        darets: List<FinancialItem> = emptyList(),
        debts: List<FinancialItem> = emptyList(),
        transactions: List<TransactionItem> = emptyList()
    ): DashboardState {
        return DashboardState(
            profile = UserProfile(language = "fr", isDarkTheme = true, baseBudget = totalAvailable),
            activeWindow = PayCycleWindow(
                startIso = startIso,
                endIso = endIso,
                cycleKey = "2026-05",
                totalDays = 31,
                daysElapsed = (31 - daysRemaining).coerceAtLeast(1),
                daysRemaining = daysRemaining,
                isCurrentCycle = true
            ),
            totalAvailableBudget = totalAvailable,
            cycleExpenses = cycleExpenses,
            remainingBudget = remainingBudget,
            daysRemaining = daysRemaining,
            safePool = remainingBudget.coerceAtLeast(Money.ZERO),
            safeToSpendToday = if (daysRemaining > 0 && remainingBudget.isPositive) {
                Money.fromCentimes(remainingBudget.centimes / daysRemaining)
            } else {
                Money.ZERO
            },
            envelopes = envelopes,
            bills = bills,
            presets = presets,
            darets = darets,
            debts = debts,
            cycleTransactions = transactions,
            allTransactions = transactions,
            filteredHistory = transactions
        )
    }

    private fun defaultEnvelopes(spentDh: Long, limitDh: Long): List<EnvelopeStatus> {
        val cfg = EnvelopeConfig(
            id = "e1",
            key = "alimentation",
            nameFr = "Alimentation",
            nameEn = "Groceries",
            percentage = 40.0
        )
        val spent = Money.fromDh(spentDh)
        val limit = Money.fromDh(limitDh)
        val pct = if (limitDh > 0) ((spentDh * 100) / limitDh).toInt() else 0
        return listOf(
            EnvelopeStatus(
                config = cfg,
                baseAllocated = limit,
                rolloverAmount = Money.ZERO,
                totalAvailable = limit,
                spent = spent,
                remaining = limit - spent,
                usagePercent = pct,
                isOver90Percent = pct >= 90
            )
        )
    }

    @Test
    fun `mood is DEFICIT when remaining budget is negative`() {
        val state = baseState(remainingBudget = Money.fromDh(-420))
        val snap = AdaptiveHomeEngine.evaluate(state, todayIso = "2026-05-15")
        assertEquals(HomeMood.DEFICIT, snap.mood)
    }

    @Test
    fun `mood is CAUTION when an envelope reaches 80 percent or a bill is overdue`() {
        val highEnvState = baseState(envelopes = defaultEnvelopes(spentDh = 1700, limitDh = 2000))
        val snapEnv = AdaptiveHomeEngine.evaluate(highEnvState, todayIso = "2026-05-15")
        assertEquals(HomeMood.CAUTION, snapEnv.mood)
        assertEquals(1, snapEnv.highUsageEnvelopeCount)

        val overdueBill = FinancialItem(
            id = "bill_inwi",
            itemType = "bill",
            name = "Inwi Fibre",
            amount = Money.fromDh(249),
            dayOrTurn = 10,
            dateOrCycle = ""
        )
        val billState = baseState(bills = listOf(overdueBill))
        val snapBill = AdaptiveHomeEngine.evaluate(billState, todayIso = "2026-05-15")
        assertEquals(HomeMood.CAUTION, snapBill.mood)
        assertEquals(1, snapBill.overdueBillsCount)
        assertTrue(snapBill.urgentActions.any { it is UrgentHomeAction.OverdueBill && it.bill.id == "bill_inwi" })
    }

    @Test
    fun `mood is HEALTHY with payday window awareness on cycle days 1 to 3`() {
        val state = baseState(startIso = "2026-05-01", endIso = "2026-05-31", daysRemaining = 29)
        val paydaySnap = AdaptiveHomeEngine.evaluate(state, todayIso = "2026-05-02")
        assertEquals(HomeMood.HEALTHY, paydaySnap.mood)
        assertTrue(paydaySnap.isPaydayWindow)

        val midCycleSnap = AdaptiveHomeEngine.evaluate(state, todayIso = "2026-05-15")
        assertEquals(HomeMood.HEALTHY, midCycleSnap.mood)
        assertFalse(midCycleSnap.isPaydayWindow)
    }

    @Test
    fun `action queue aggregates pending sms, overdue bills, and suspected duplicates and collapses when empty`() {
        val cleanSnap = AdaptiveHomeEngine.evaluate(baseState(), todayIso = "2026-05-15")
        assertTrue(cleanSnap.urgentActions.isEmpty())

        val t1 = TransactionItem(
            id = "tx1",
            type = "expense",
            amount = Money.fromDh(35),
            category = "Café",
            desc = "Café Maure",
            isoDate = "2026-05-15",
            createdAtEpochMs = 1_700_000_000_000L
        )
        val t2 = t1.copy(id = "tx2", createdAtEpochMs = 1_700_000_060_000L) // 1 min later
        val bill = FinancialItem(
            id = "b1",
            itemType = "bill",
            name = "Inwi",
            amount = Money.fromDh(199),
            dayOrTurn = 5
        )
        val snap = AdaptiveHomeEngine.evaluate(
            state = baseState(bills = listOf(bill), transactions = listOf(t2, t1)),
            pendingBankSmsCount = 2,
            pendingBankSmsFirstMerchant = "Marjane",
            pendingBankSmsFirstAmount = Money.fromDh(215),
            todayIso = "2026-05-15"
        )
        assertTrue(snap.urgentActions.any { it is UrgentHomeAction.PendingBankSms && it.count == 2 })
        assertTrue(snap.urgentActions.any { it is UrgentHomeAction.OverdueBill && it.bill.id == "b1" })
        assertTrue(snap.urgentActions.any { it is UrgentHomeAction.SuspectedDuplicate && it.latestTx.id == "tx2" })
    }

    @Test
    fun `time of day and cycle phase dynamically shift top 3 scored modules`() {
        // Morning / daytime + frequent 1-Tap usage boosts QUICK_ONE_TAP
        val daytimeSnap = AdaptiveHomeEngine.evaluate(
            state = baseState(daysRemaining = 24),
            nowHourOfDay = 10,
            todayIso = "2026-05-07",
            oneTapUsageCount7d = 8
        )
        assertTrue(daytimeSnap.topModules.size <= AdaptiveHomeEngine.MAX_TOP_MODULES)
        assertEquals(AdaptiveHomeModule.QUICK_ONE_TAP, daytimeSnap.topModules.first().module)

        // Evening (>= 20h) boosts DAILY_RECAP strongly
        val eveningSnap = AdaptiveHomeEngine.evaluate(
            state = baseState(daysRemaining = 14),
            nowHourOfDay = 21,
            todayIso = "2026-05-17",
            oneTapUsageCount7d = 0
        )
        val recapScoreEvening = eveningSnap.allScoredModules.first { it.module == AdaptiveHomeModule.DAILY_RECAP }.finalScore
        val recapScoreMorning = daytimeSnap.allScoredModules.first { it.module == AdaptiveHomeModule.DAILY_RECAP }.finalScore
        assertTrue(recapScoreEvening > recapScoreMorning)
        assertTrue(eveningSnap.topModules.any { it.module == AdaptiveHomeModule.DAILY_RECAP })

        // Final 5 days of cycle strongly boosts TREASURY_FORECAST
        val endOfCycleSnap = AdaptiveHomeEngine.evaluate(
            state = baseState(daysRemaining = 3),
            nowHourOfDay = 16,
            todayIso = "2026-05-28"
        )
        assertEquals(AdaptiveHomeModule.TREASURY_FORECAST, endOfCycleSnap.topModules.first().module)
    }

    @Test
    fun `daret and sellef scores 0 when empty and surfaces when approaching due date`() {
        val emptySnap = AdaptiveHomeEngine.evaluate(baseState(), todayIso = "2026-05-15")
        val daretZero = emptySnap.allScoredModules.first { it.module == AdaptiveHomeModule.DARET_SELLEF }
        assertEquals(0, daretZero.baseScore)
        assertNull(emptySnap.activeDaretSellefDueDays)
        assertFalse(emptySnap.topModules.any { it.module == AdaptiveHomeModule.DARET_SELLEF })

        val approachingDaret = FinancialItem(
            id = "d1",
            itemType = "daret",
            name = "Daret Famille",
            amount = Money.fromDh(1000),
            dayOrTurn = 2,
            extraInt = 1,
            dateOrCycle = "2026-05-17" // 2 days away
        )
        val activeSnap = AdaptiveHomeEngine.evaluate(
            state = baseState(darets = listOf(approachingDaret)),
            todayIso = "2026-05-15"
        )
        val daretActive = activeSnap.allScoredModules.first { it.module == AdaptiveHomeModule.DARET_SELLEF }
        assertTrue(daretActive.baseScore >= 70)
        assertEquals(2, activeSnap.activeDaretSellefDueDays)
        assertTrue(activeSnap.topModules.any { it.module == AdaptiveHomeModule.DARET_SELLEF })
    }

    @Test
    fun `pin override adds 100 bonus and hide override completely removes module`() {
        val snap = AdaptiveHomeEngine.evaluate(
            state = baseState(daysRemaining = 3),
            nowHourOfDay = 12,
            todayIso = "2026-05-28",
            overrides = mapOf(
                AdaptiveHomeModule.DAILY_RECAP to ModuleOverrideMode.PINNED,
                AdaptiveHomeModule.TREASURY_FORECAST to ModuleOverrideMode.HIDDEN
            )
        )
        assertEquals(AdaptiveHomeModule.DAILY_RECAP, snap.topModules.first().module)
        assertTrue(snap.topModules.first().finalScore >= AdaptiveHomeEngine.PIN_SCORE_BONUS)
        assertFalse(snap.topModules.any { it.module == AdaptiveHomeModule.TREASURY_FORECAST })
        assertTrue(snap.topModules.size <= 3)
    }
}
