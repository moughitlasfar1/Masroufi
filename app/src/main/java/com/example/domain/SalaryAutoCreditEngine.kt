package com.example.domain

import com.example.data.AccountItem
import com.example.data.CustomizationPrefs
import com.example.data.TransactionItem
import com.example.data.UserProfile
import com.masroufi.core.Money
import kotlin.math.abs

/**
 * 4-language (`fr`, `ar`, `darija`, `en`) localized strings for Salary Auto-Credit settings.
 */
data class SalarySettingsStrings(
    val payDayInputLabel: String,
    val payDayEndOfMonthChip: String,
    val payDayShortChip: (day: Int) -> String,
    val payDayClampingHint: String,
    val autoCreditToggleTitle: String,
    val autoCreditToggleSubtitle: String,
    val salaryAccountLabel: String,
    val salaryAccountEmptyFallback: String,
    val autoCreditSummaryActive: (accountName: String, day: Int, formattedAmount: String) -> String,
    val autoCreditSummaryPaused: String
)

fun salarySettingsStringsFor(lang: String): SalarySettingsStrings = when (lang) {
    "ar" -> SalarySettingsStrings(
        payDayInputLabel = "يوم الراتب (1–31)",
        payDayEndOfMonthChip = "نهاية الشهر (31)",
        payDayShortChip = { d -> "اليوم $d" },
        payDayClampingHint = "الأيام 29–31 تُضبط تلقائياً لآخر يوم في الشهر (28/29 فبراير، 30 أبريل).",
        autoCreditToggleTitle = "إضافة الراتب تلقائياً للحساب يوم الراتب",
        autoCreditToggleSubtitle = "يسجل معاملة مدخول مرة واحدة فقط في كل دورة بدون تكرار.",
        salaryAccountLabel = "حساب استلام الراتب",
        salaryAccountEmptyFallback = "الحساب البنكي الرئيسي",
        autoCreditSummaryActive = { acc, day, amt -> "$amt ← $acc • اليوم $day" },
        autoCreditSummaryPaused = "الإضافة التلقائية للراتب متوقفة"
    )
    "darija" -> SalarySettingsStrings(
        payDayInputLabel = "نهار الخلصة (1–31)",
        payDayEndOfMonthChip = "آخر الشهر (31)",
        payDayShortChip = { d -> "نهار $d" },
        payDayClampingHint = "الأيام 29–31 كيتقادو أوتوماتيكياً مع آخر نهار فـ الشهر (28/29 فبراير، 30 أبريل).",
        autoCreditToggleTitle = "زيد الخلصة أوتوماتيكياً فـ الكونط نهار الخلصة",
        autoCreditToggleSubtitle = "كتدوز كمدخول مرة وحدة فـ كل شهر بلا ما تتعاود ولا تتضوبل.",
        salaryAccountLabel = "الكونط اللي كدوز فيه الخلصة",
        salaryAccountEmptyFallback = "الحساب البنكي الرئيسي",
        autoCreditSummaryActive = { acc, day, amt -> "$amt ← $acc • نهار $day" },
        autoCreditSummaryPaused = "الزيادة الأوتوماتيكية ديال الخلصة موقفة"
    )
    "en" -> SalarySettingsStrings(
        payDayInputLabel = "Payday (1–31)",
        payDayEndOfMonthChip = "Month end (31)",
        payDayShortChip = { d -> "Day $d" },
        payDayClampingHint = "Days 29–31 automatically clamp to the last day of shorter months (Feb 28/29, Apr 30).",
        autoCreditToggleTitle = "Auto-credit salary to account on payday",
        autoCreditToggleSubtitle = "Posts one exact income transaction per pay cycle with zero double-counting.",
        salaryAccountLabel = "Target Salary Account",
        salaryAccountEmptyFallback = "Primary bank account",
        autoCreditSummaryActive = { acc, day, amt -> "$amt → $acc • Day $day" },
        autoCreditSummaryPaused = "Salary auto-credit is paused"
    )
    else -> SalarySettingsStrings(
        payDayInputLabel = "Jour de paie (1–31)",
        payDayEndOfMonthChip = "Fin de mois (31)",
        payDayShortChip = { d -> "J$d" },
        payDayClampingHint = "Les jours 29–31 s'ajustent automatiquement au dernier jour du mois (28/29 fév., 30 avr.).",
        autoCreditToggleTitle = "Créditer automatiquement le salaire le jour de paie",
        autoCreditToggleSubtitle = "Enregistre un revenu exact une seule fois par cycle, sans double comptage.",
        salaryAccountLabel = "Compte de versement du salaire",
        salaryAccountEmptyFallback = "Compte bancaire principal",
        autoCreditSummaryActive = { acc, day, amt -> "$amt → $acc • Jour $day" },
        autoCreditSummaryPaused = "Crédit automatique du salaire désactivé"
    )
}

/**
 * Deterministic, zero-schema-change Salary Auto-Credit engine built on top of Phase 6
 * `RecurringRuleItem` (`AUTO_POST` + `RecurrenceScheduleEngine` month-end clamping + idempotent
 * `recurringOccurrenceKey`).
 *
 * Guarantees:
 * - Exact integer `Long` centimes everywhere (zero `Double`/`Float`).
 * - Strictly 1 salary `income` transaction per pay cycle/month into the user's target salary account.
 * - Zero double-counting across `PayCycleEngine` (available budget / safe-to-spend),
 *   `CashFlowForecastEngine`, and `NetWorthCalculator`.
 * - Deduplication safety (±3 days, exact `amountCentimes`, same `accountId`) against incoming
 *   bank SMS/notifications and CSV/PDF statement imports.
 */
object SalaryAutoCreditEngine {

    const val SALARY_RULE_ID = "rec_auto_salary"
    const val SALARY_CATEGORY_KEY = "salaire"
    const val SALARY_DEDUP_WINDOW_DAYS = 3

    fun localizedSalaryTitle(lang: String): String = when (lang) {
        "ar" -> "الراتب الشهري"
        "darija" -> "الخلصة الشهرية"
        "en" -> "Monthly Salary"
        else -> "Salaire mensuel"
    }

    /**
     * Identifies an `income` transaction posted by the backing `rec_auto_salary` rule.
     */
    fun isAutoSalaryTransaction(tx: TransactionItem): Boolean {
        if (tx.type != "income") return false
        val occKey = tx.recurringOccurrenceKey?.trim().orEmpty()
        if (occKey.startsWith("$SALARY_RULE_ID:")) return true
        return tx.id.startsWith("tx_rec_${SALARY_RULE_ID}_")
    }

    /**
     * Resolves the target salary account ID:
     * 1. Explicit [preferredAccountId] if it exists in [accounts] (or if [accounts] is empty and non-blank).
     * 2. Primary bank account (`acc_bank`) if present.
     * 3. First account with `kind == "bank"`.
     * 4. First available account.
     * 5. Fallback `"acc_bank"`.
     */
    fun resolveDefaultSalaryAccountId(
        accounts: List<AccountItem>,
        preferredAccountId: String = ""
    ): String {
        val cleanPref = preferredAccountId.trim()
        if (cleanPref.isNotBlank() && (accounts.isEmpty() || accounts.any { it.id == cleanPref })) {
            return cleanPref
        }
        accounts.firstOrNull { it.id == "acc_bank" }?.let { return it.id }
        accounts.firstOrNull { it.kind.equals("bank", ignoreCase = true) }?.let { return it.id }
        accounts.firstOrNull()?.let { return it.id }
        return "acc_bank"
    }

    /**
     * Effective salary payday anchor (1–31), using [CustomizationPrefs.salaryCreditDay] when
     * configured (enabling 28/29/30/31 end-of-month clamping while keeping `UserProfile.payCycleDay`
     * safely within `1..28` for Firestore rules and legacy v2 backup compatibility).
     */
    fun effectiveSalaryPayDay(profile: UserProfile, customPrefs: CustomizationPrefs): Int {
        return if (customPrefs.salaryCreditDay in 1..31) {
            customPrefs.salaryCreditDay
        } else {
            profile.payCycleDay.coerceIn(1, 31)
        }
    }

    /**
     * Computes the clamped ISO date (`YYYY-MM-DD`) for [anchorDayOfMonth] (1–31) within the
     * calendar month of [referenceIsoDate].
     */
    fun clampedPaydayInMonth(referenceIsoDate: String, anchorDayOfMonth: Int): String {
        val (year, month, _) = RecurrenceScheduleEngine.parseIsoParts(referenceIsoDate)
            ?: return PayCycleEngine.todayIso()
        val safeAnchor = anchorDayOfMonth.coerceIn(1, 31)
        val clampedDay = safeAnchor.coerceAtMost(PayCycleEngine.daysInMonth(year, month))
        return RecurrenceScheduleEngine.formatIso(year, month, clampedDay)
    }

    /**
     * Returns `true` if an auto-salary occurrence has already been posted for the same calendar
     * month (`YYYY-MM`) as [referenceIsoDate] OR inside [activeWindow] (when provided).
     */
    fun hasPostedSalaryForMonthOrCycle(
        referenceIsoDate: String,
        existingTransactions: List<TransactionItem>,
        existingRule: RecurringRuleItem? = null,
        activeWindow: PayCycleWindow? = null
    ): Boolean {
        val refMonthPrefix = referenceIsoDate.take(7)
        val txPosted = existingTransactions.any { tx ->
            if (!isAutoSalaryTransaction(tx)) return@any false
            val sameMonth = tx.isoDate.length >= 7 && tx.isoDate.take(7) == refMonthPrefix
            val sameCycle = activeWindow != null &&
                PayCycleEngine.isInWindow(referenceIsoDate, activeWindow) &&
                PayCycleEngine.isInWindow(tx.isoDate, activeWindow)
            sameMonth || sameCycle
        }
        if (txPosted) return true

        val lastKey = existingRule?.lastPostedOccurrenceKey?.trim().orEmpty()
        if (lastKey.startsWith("$SALARY_RULE_ID:")) {
            val lastIso = lastKey.substringAfter("$SALARY_RULE_ID:", "")
            if (PayCycleEngine.isValidIsoDate(lastIso)) {
                val sameMonth = lastIso.take(7) == refMonthPrefix
                val sameCycle = activeWindow != null &&
                    PayCycleEngine.isInWindow(referenceIsoDate, activeWindow) &&
                    PayCycleEngine.isInWindow(lastIso, activeWindow)
                if (sameMonth || sameCycle) return true
            }
        }
        return false
    }

    /**
     * Builds or updates the backing `rec_auto_salary` [RecurringRuleItem] whenever the user
     * saves or edits their monthly salary, payday (1–31), target account, or auto-credit toggle.
     *
     * Safeguards:
     * - Never duplicates a salary that has already been posted in the current month or pay cycle:
     *   if already posted, `nextDueIsoDate` advances cleanly to next month's clamped payday.
     * - Preserves `lastPostedOccurrenceKey`, `skippedOccurrenceKeys`, and `createdAtEpochMs`.
     * - Preserves an unposted catch-up `nextDueIsoDate <= todayIso` if the user only updated
     *   amount/account while keeping the same anchor day.
     */
    fun buildUpdatedSalaryRule(
        userId: String,
        salaryAmount: Money,
        anchorDayOfMonth: Int,
        accountId: String,
        enabled: Boolean,
        lang: String,
        todayIso: String = PayCycleEngine.todayIso(),
        existingRule: RecurringRuleItem? = null,
        existingTransactions: List<TransactionItem> = emptyList(),
        activeWindow: PayCycleWindow? = null,
        nowMs: Long = System.currentTimeMillis()
    ): RecurringRuleItem {
        val safeToday = if (PayCycleEngine.isValidIsoDate(todayIso)) todayIso else PayCycleEngine.todayIso()
        val safeAnchor = anchorDayOfMonth.coerceIn(1, 31)
        val cleanAccountId = accountId.trim().ifBlank { "acc_bank" }
        val salaryTitle = localizedSalaryTitle(lang)

        val thisMonthPayday = clampedPaydayInMonth(safeToday, safeAnchor)
        val nextMonthPayday = RecurrenceScheduleEngine.advanceDate(
            currentIso = thisMonthPayday,
            frequency = RecurrenceFrequency.MONTHLY,
            anchorDayOfMonth = safeAnchor
        )

        val alreadyPostedCurrent = hasPostedSalaryForMonthOrCycle(
            referenceIsoDate = safeToday,
            existingTransactions = existingTransactions,
            existingRule = existingRule,
            activeWindow = activeWindow
        )

        val resolvedNextDueIso = when {
            alreadyPostedCurrent -> nextMonthPayday
            existingRule != null &&
                existingRule.anchorDayOfMonth == safeAnchor &&
                PayCycleEngine.isValidIsoDate(existingRule.nextDueIsoDate) &&
                existingRule.nextDueIsoDate <= safeToday &&
                !hasPostedSalaryForMonthOrCycle(
                    referenceIsoDate = existingRule.nextDueIsoDate,
                    existingTransactions = existingTransactions,
                    existingRule = existingRule,
                    activeWindow = null
                ) -> existingRule.nextDueIsoDate
            thisMonthPayday >= safeToday -> thisMonthPayday
            else -> nextMonthPayday
        }

        val resolvedStartIso = existingRule?.startIsoDate
            ?.takeIf { PayCycleEngine.isValidIsoDate(it) && it <= resolvedNextDueIso }
            ?: resolvedNextDueIso

        return RecurringRuleItem(
            id = SALARY_RULE_ID,
            userId = userId,
            title = salaryTitle,
            direction = RecurrenceDirection.INCOME,
            amount = salaryAmount.coerceAtLeast(Money.ZERO),
            frequency = RecurrenceFrequency.MONTHLY,
            anchorDayOfMonth = safeAnchor,
            startIsoDate = resolvedStartIso,
            nextDueIsoDate = resolvedNextDueIso,
            endIsoDate = null,
            postingMode = RecurrencePostingMode.AUTO_POST,
            accountId = cleanAccountId,
            envelopeKey = SALARY_CATEGORY_KEY,
            category = salaryTitle,
            linkedLoanId = null,
            sourceFinancialItemId = null,
            isPaused = !enabled || !salaryAmount.isPositive,
            lastPostedOccurrenceKey = existingRule?.lastPostedOccurrenceKey,
            skippedOccurrenceKeys = existingRule?.skippedOccurrenceKeys ?: emptySet(),
            createdAtEpochMs = existingRule?.createdAtEpochMs?.takeIf { it > 0L } ?: nowMs,
            updatedAtEpochMs = nowMs
        )
    }

    /**
     * Checks whether an incoming bank salary notification or bank statement import row matches
     * an already auto-posted salary transaction:
     * - `direction == "income"`
     * - Exact `Long` centimes match (`tx.amount.centimes == amountCentimes`)
     * - Same `accountId` (when [accountId] is provided)
     * - Within ±[maxDaysWindow] days (default ±3 days) of the auto-posted transaction date.
     */
    fun findMatchingAutoPostedSalary(
        amountCentimes: Long,
        direction: String,
        isoDate: String,
        accountId: String?,
        allTransactions: List<TransactionItem>,
        maxDaysWindow: Int = SALARY_DEDUP_WINDOW_DAYS
    ): TransactionItem? {
        if (!direction.equals("income", ignoreCase = true)) return null
        if (amountCentimes <= 0L) return null
        if (!PayCycleEngine.isValidIsoDate(isoDate)) return null
        val targetEpochDay = PayCycleEngine.parseEpochDays(isoDate)
        val cleanAccountId = accountId?.trim()?.takeIf { it.isNotBlank() }

        return allTransactions.firstOrNull { tx ->
            if (!isAutoSalaryTransaction(tx)) return@firstOrNull false
            if (tx.amount.centimes != amountCentimes) return@firstOrNull false
            if (cleanAccountId != null && tx.accountId != cleanAccountId) return@firstOrNull false
            if (!PayCycleEngine.isValidIsoDate(tx.isoDate)) return@firstOrNull false
            val diffDays = abs(PayCycleEngine.parseEpochDays(tx.isoDate) - targetEpochDay)
            diffDays <= maxDaysWindow.toLong()
        }
    }
}
