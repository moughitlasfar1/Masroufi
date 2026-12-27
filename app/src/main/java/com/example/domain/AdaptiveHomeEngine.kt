package com.example.domain

import com.example.data.FinancialItem
import com.example.data.TransactionItem
import com.example.ui.DashboardState
import com.masroufi.core.Money
import com.masroufi.core.sumMoney

/**
 * High-level financial state driving the Adaptive Hero Card gradient, badge, and primary metric.
 */
enum class HomeMood {
    DEFICIT,
    CAUTION,
    HEALTHY
}

/**
 * Candidate adaptive widgets scored dynamically from 0..100 by [AdaptiveHomeEngine].
 */
enum class AdaptiveHomeModule {
    TREASURY_FORECAST,
    QUICK_ONE_TAP,
    ENVELOPES_PULSE,
    DARET_SELLEF,
    DAILY_RECAP
}

/**
 * User-controlled Pin / Auto / Hide override for each [AdaptiveHomeModule].
 */
enum class ModuleOverrideMode {
    PINNED,
    AUTO,
    HIDDEN
}

/**
 * Urgent items surfaced in Slot 2 (Auto-Collapsing Action Queue).
 */
sealed interface UrgentHomeAction {
    val actionKey: String

    data class PendingBankSms(
        val count: Int,
        val firstMerchant: String,
        val firstAmount: Money
    ) : UrgentHomeAction {
        override val actionKey: String = "action_bank_sms"
    }

    data class OverdueBill(
        val bill: FinancialItem,
        val daysOverdue: Int
    ) : UrgentHomeAction {
        override val actionKey: String = "action_overdue_bill_${bill.id}"
    }

    data class SuspectedDuplicate(
        val latestTx: TransactionItem,
        val previousTx: TransactionItem
    ) : UrgentHomeAction {
        override val actionKey: String = "action_duplicate_${latestTx.id}"
    }
}

data class ScoredHomeModule(
    val module: AdaptiveHomeModule,
    val baseScore: Int,
    val finalScore: Int,
    val overrideMode: ModuleOverrideMode
)

data class AdaptiveHomeSnapshot(
    val mood: HomeMood,
    val isPaydayWindow: Boolean,
    val cycleDayIndex: Int,
    val projectedEndBalance: Money,
    val overdueBillsCount: Int,
    val highUsageEnvelopeCount: Int,
    val urgentActions: List<UrgentHomeAction>,
    val topModules: List<ScoredHomeModule>,
    val allScoredModules: List<ScoredHomeModule>,
    val recentTransactions: List<TransactionItem>,
    val todayExpenseTotal: Money,
    val todayIncomeTotal: Money,
    val todayTxCount: Int,
    val activeDaretSellefDueDays: Int?,
    val isFutureCycle: Boolean = false
)

/**
 * 100% on-device deterministic engine that evaluates existing Room-backed [DashboardState],
 * time-of-day, cycle phase, 7-day 1-Tap frequency, and local Pin/Auto/Hide overrides to
 * drive Masroufi's 4-slot adaptive Home screen.
 */
object AdaptiveHomeEngine {

    const val PIN_SCORE_BONUS = 100
    const val MAX_TOP_MODULES = 3

    fun evaluate(
        state: DashboardState,
        pendingBankSmsCount: Int = 0,
        pendingBankSmsFirstMerchant: String = "",
        pendingBankSmsFirstAmount: Money = Money.ZERO,
        nowHourOfDay: Int = 12,
        todayIso: String = PayCycleEngine.todayIso(),
        oneTapUsageCount7d: Int = 0,
        overrides: Map<AdaptiveHomeModule, ModuleOverrideMode> = emptyMap(),
        dismissedDuplicateIds: Set<String> = emptySet()
    ): AdaptiveHomeSnapshot {
        val safeHour = nowHourOfDay.coerceIn(0, 23)
        val todayEpoch = PayCycleEngine.parseEpochDays(todayIso)
        val startEpoch = PayCycleEngine.parseEpochDays(state.activeWindow.startIso)
        val isFutureCycle = state.activeWindow.isFutureCycle ||
            (!state.activeWindow.isCurrentCycle && state.activeWindow.startIso.isNotBlank() && todayIso < state.activeWindow.startIso)
        val rawCycleDayIndex = (todayEpoch - startEpoch).toInt()
        val cycleDayIndex = rawCycleDayIndex.coerceAtLeast(0)
        val isPaydayWindow = !isFutureCycle && state.activeWindow.isCurrentCycle && rawCycleDayIndex in 0..2

        val projectedEndBalance = computeProjectedEndBalance(state)
        val overdueBills = detectOverdueBills(state, todayIso)
        val highUsageEnvelopeCount = state.envelopes.count { env ->
            env.totalAvailable.isPositive &&
                (env.spent.centimes * 100L >= env.totalAvailable.centimes * 80L)
        }

        val mood = when {
            projectedEndBalance.isNegative || state.remainingBudget.isNegative -> HomeMood.DEFICIT
            overdueBills.isNotEmpty() || highUsageEnvelopeCount > 0 -> HomeMood.CAUTION
            else -> HomeMood.HEALTHY
        }

        val duplicates = detectSuspectedDuplicates(
            transactions = state.cycleTransactions,
            todayEpoch = todayEpoch,
            dismissedIds = dismissedDuplicateIds
        )

        val urgentActions = buildList {
            if (pendingBankSmsCount > 0) {
                add(
                    UrgentHomeAction.PendingBankSms(
                        count = pendingBankSmsCount,
                        firstMerchant = pendingBankSmsFirstMerchant,
                        firstAmount = pendingBankSmsFirstAmount
                    )
                )
            }
            overdueBills.take(3).forEach { (bill, daysOverdue) ->
                add(UrgentHomeAction.OverdueBill(bill = bill, daysOverdue = daysOverdue))
            }
            duplicates.firstOrNull()?.let { (latest, prev) ->
                add(UrgentHomeAction.SuspectedDuplicate(latestTx = latest, previousTx = prev))
            }
        }

        val todayTxs = state.cycleTransactions.filter { it.isoDate == todayIso }
        val todayExpenseTotal = todayTxs.filter { it.type == "expense" }.sumMoney { it.amount }
        val todayIncomeTotal = todayTxs.filter { it.type == "income" }.sumMoney { it.amount }

        val activeDaretSellefDueDays = findNearestDaretOrSellefDueDays(state, todayIso)

        val scored = AdaptiveHomeModule.entries.map { module ->
            val mode = overrides[module] ?: ModuleOverrideMode.AUTO
            val base = scoreModuleBase(
                module = module,
                state = state,
                mood = mood,
                safeHour = safeHour,
                cycleDayIndex = cycleDayIndex,
                oneTapUsageCount7d = oneTapUsageCount7d,
                highUsageEnvelopeCount = highUsageEnvelopeCount,
                todayTxCount = todayTxs.size,
                activeDaretSellefDueDays = activeDaretSellefDueDays
            )
            val finalScore = when (mode) {
                ModuleOverrideMode.HIDDEN -> -1
                ModuleOverrideMode.PINNED -> base.coerceAtLeast(1) + PIN_SCORE_BONUS
                ModuleOverrideMode.AUTO -> base
            }
            ScoredHomeModule(
                module = module,
                baseScore = base,
                finalScore = finalScore,
                overrideMode = mode
            )
        }

        val topModules = scored
            .filter { item ->
                when (item.overrideMode) {
                    ModuleOverrideMode.HIDDEN -> false
                    ModuleOverrideMode.PINNED -> true
                    ModuleOverrideMode.AUTO -> item.baseScore > 0
                }
            }
            .sortedWith(
                compareByDescending<ScoredHomeModule> { it.finalScore }
                    .thenBy { it.module.ordinal }
            )
            .take(MAX_TOP_MODULES)

        val recent = state.cycleTransactions
            .sortedWith(
                compareByDescending<TransactionItem> { it.isoDate }
                    .thenByDescending { it.createdAtEpochMs }
            )
            .take(3)

        return AdaptiveHomeSnapshot(
            mood = mood,
            isPaydayWindow = isPaydayWindow,
            cycleDayIndex = cycleDayIndex,
            projectedEndBalance = projectedEndBalance,
            overdueBillsCount = overdueBills.size,
            highUsageEnvelopeCount = highUsageEnvelopeCount,
            urgentActions = urgentActions,
            topModules = topModules,
            allScoredModules = scored,
            recentTransactions = recent,
            todayExpenseTotal = todayExpenseTotal,
            todayIncomeTotal = todayIncomeTotal,
            todayTxCount = todayTxs.size,
            activeDaretSellefDueDays = activeDaretSellefDueDays,
            isFutureCycle = isFutureCycle
        )
    }

    private fun computeProjectedEndBalance(state: DashboardState): Money {
        val projectedSpend = state.spendProjection.projectedTotal
        return if (projectedSpend.isPositive) {
            state.totalAvailableBudget - projectedSpend
        } else {
            state.remainingBudget
        }
    }

    private fun scoreModuleBase(
        module: AdaptiveHomeModule,
        state: DashboardState,
        mood: HomeMood,
        safeHour: Int,
        cycleDayIndex: Int,
        oneTapUsageCount7d: Int,
        highUsageEnvelopeCount: Int,
        todayTxCount: Int,
        activeDaretSellefDueDays: Int?
    ): Int {
        return when (module) {
            AdaptiveHomeModule.TREASURY_FORECAST -> {
                var score = 45
                if (mood == HomeMood.DEFICIT || (state.activeWindow.isCurrentCycle && state.daysRemaining <= 5)) {
                    score += 45
                } else if (mood == HomeMood.CAUTION) {
                    score += 18
                }
                score.coerceIn(0, 100)
            }

            AdaptiveHomeModule.QUICK_ONE_TAP -> {
                var score = 35
                if (safeHour in 7..15) {
                    score += 32
                }
                val freqBoost = (oneTapUsageCount7d.coerceIn(0, 6) * 5)
                score += freqBoost
                if (state.presets.isEmpty()) {
                    score -= 10
                }
                score.coerceIn(0, 100)
            }

            AdaptiveHomeModule.ENVELOPES_PULSE -> {
                var score = 38
                if (cycleDayIndex in 0..6) {
                    score += 32
                }
                if (highUsageEnvelopeCount > 0) {
                    score += 24
                }
                score.coerceIn(0, 100)
            }

            AdaptiveHomeModule.DARET_SELLEF -> {
                val dueDays = activeDaretSellefDueDays ?: return 0
                when {
                    dueDays <= 0 -> 92
                    dueDays <= 2 -> 86
                    dueDays <= 7 -> 78
                    else -> 0
                }
            }

            AdaptiveHomeModule.DAILY_RECAP -> {
                var score = 26
                if (safeHour >= 20) {
                    score += if (todayTxCount > 0) 52 else 40
                } else if (todayTxCount > 0) {
                    score += 12
                }
                score.coerceIn(0, 100)
            }
        }
    }

    private fun detectOverdueBills(
        state: DashboardState,
        todayIso: String
    ): List<Pair<FinancialItem, Int>> {
        val todayDay = todayIso.takeLast(2).toIntOrNull() ?: 1
        val unpaidBills = state.bills.filter {
            !it.isDailyFixedCharge && !PayCycleEngine.isBillPaidInCycle(it, state.activeWindow.cycleKey)
        }
        val result = mutableListOf<Pair<FinancialItem, Int>>()

        val reminderBillIds = state.smartReminders
            .filter { it.kind == "bill" }
            .map { it.item.id }
            .toSet()

        unpaidBills.forEach { bill ->
            if (bill.dayOrTurn in 1..31 && todayDay > bill.dayOrTurn) {
                result.add(bill to (todayDay - bill.dayOrTurn))
            } else if (bill.dayOrTurn in 1..31 && todayDay == bill.dayOrTurn) {
                result.add(bill to 0)
            } else if (bill.id in reminderBillIds) {
                result.add(bill to 0)
            }
        }

        return result.sortedByDescending { it.second }
    }

    private fun detectSuspectedDuplicates(
        transactions: List<TransactionItem>,
        todayEpoch: Long,
        dismissedIds: Set<String>
    ): List<Pair<TransactionItem, TransactionItem>> {
        val recentExpenses = transactions
            .filter { tx ->
                tx.type == "expense" &&
                    tx.amount.isPositive &&
                    tx.id !in dismissedIds &&
                    (todayEpoch - PayCycleEngine.parseEpochDays(tx.isoDate)) in 0L..3L
            }
            .sortedByDescending { it.createdAtEpochMs }

        val matches = mutableListOf<Pair<TransactionItem, TransactionItem>>()
        for (i in recentExpenses.indices) {
            val a = recentExpenses[i]
            val keyA = (a.desc.ifBlank { a.category }).trim().lowercase()
            if (keyA.isBlank()) continue
            val aEpoch = PayCycleEngine.parseEpochDays(a.isoDate)
            for (j in (i + 1) until recentExpenses.size) {
                val b = recentExpenses[j]
                val keyB = (b.desc.ifBlank { b.category }).trim().lowercase()
                val bEpoch = PayCycleEngine.parseEpochDays(b.isoDate)
                if (a.amount == b.amount && keyA == keyB && kotlin.math.abs(aEpoch - bEpoch) <= 1L) {
                    matches.add(a to b)
                    break
                }
            }
        }
        return matches
    }

    private fun findNearestDaretOrSellefDueDays(
        state: DashboardState,
        todayIso: String
    ): Int? {
        val todayEpoch = PayCycleEngine.parseEpochDays(todayIso)
        val candidates = mutableListOf<Int>()

        // 1. Existing SmartReminders for Daret or Sellef/Debt indicate an active approaching commitment
        if (state.smartReminders.any { it.kind == "daret" || it.kind == "debt" }) {
            candidates.add(0)
        }

        // 2. Active Daret payout dates within [-3..7] days
        state.darets
            .filter { !PayCycleEngine.isDaretPotCollected(it) }
            .forEach { daret ->
                val payoutIso = PayCycleEngine.daretPayoutDateOnly(daret)
                if (payoutIso.length == 10 && payoutIso[4] == '-') {
                    val delta = (PayCycleEngine.parseEpochDays(payoutIso) - todayEpoch).toInt()
                    if (delta in -3..7) {
                        candidates.add(delta)
                    }
                }
            }

        // 3. Active Sellef/debts with an explicit ISO due date within [-7..7] days
        state.debts
            .filter { (it.amount - it.secondaryAmount).isPositive }
            .forEach { debt ->
                val dueIso = debt.dateOrCycle.trim()
                if (dueIso.length == 10 && dueIso[4] == '-') {
                    val delta = (PayCycleEngine.parseEpochDays(dueIso) - todayEpoch).toInt()
                    if (delta in -7..7) {
                        candidates.add(delta)
                    }
                }
            }

        return candidates.minOrNull()
    }
}
