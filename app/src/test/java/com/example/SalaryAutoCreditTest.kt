package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccountItem
import com.example.data.CustomizationPrefs
import com.example.data.FinancialItem
import com.example.data.TransactionItem
import com.example.data.UserProfile
import com.example.data.local.MasroufiDatabase
import com.example.data.local.RoomMasroufiRepository
import com.example.domain.BankMessageParser
import com.example.domain.CashFlowForecastEngine
import com.example.domain.ForecastHorizon
import com.example.domain.NetWorthCalculator
import com.example.domain.PayCycleEngine
import com.example.domain.RecurrenceDirection
import com.example.domain.RecurrencePostingMode
import com.example.domain.SalaryAutoCreditEngine
import com.example.domain.salarySettingsStringsFor
import com.masroufi.core.Money
import com.masroufi.importer.domain.StatementPipeline
import com.masroufi.importer.domain.StatementRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies the zero-schema-change Salary Auto-Credit accounting fix:
 * 1. Direct exact-Long-centimes bank account credit on payday (strictly once per cycle).
 * 2. End-of-month payday clamping (28/29/30/31 across non-leap Feb, leap Feb, Apr, Mar).
 * 3. Zero double-counting across PayCycleEngine, CashFlowForecastEngine, and NetWorthCalculator.
 * 4. Editing salary, payday, target account, or toggle updates future runs cleanly without re-posting current cycle.
 * 5. Bank notification & CSV/PDF statement import deduplication (±3 days, exact centimes, same account).
 * 6. Zero-schema-change CustomizationPrefs pipe serialization & 4-language localization.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalaryAutoCreditTest {

    private lateinit var db: MasroufiDatabase
    private lateinit var repo: RoomMasroufiRepository
    private val uid = "salary_test_user"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            MasroufiDatabase::class.java
        ).allowMainThreadQueries().build()
        repo = RoomMasroufiRepository(db.masroufiDao()) { uid }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `payday credits exact centimes to target bank account strictly once per pay cycle`() = runBlocking {
        val initialBank = Money.fromCentimes(120_025L) // 1,200.25 DH
        val salary = Money.fromCentimes(855_075L)      // 8,550.75 DH

        repo.upsertAccount(
            AccountItem(id = "acc_cash", userId = uid, name = "Espèces", kind = "cash", initialBalance = Money.fromDh(500)),
            uid
        )
        repo.upsertAccount(
            AccountItem(id = "acc_bank", userId = uid, name = "CIH Bank", kind = "bank", initialBalance = initialBank),
            uid
        )

        val accounts = repo.observeAccounts(uid).first()
        val resolvedAcc = SalaryAutoCreditEngine.resolveDefaultSalaryAccountId(accounts)
        assertEquals("acc_bank", resolvedAcc)

        val rule = SalaryAutoCreditEngine.buildUpdatedSalaryRule(
            userId = uid,
            salaryAmount = salary,
            anchorDayOfMonth = 28,
            accountId = resolvedAcc,
            enabled = true,
            lang = "fr",
            todayIso = "2026-04-10"
        )
        assertEquals(SalaryAutoCreditEngine.SALARY_RULE_ID, rule.id)
        assertEquals(RecurrenceDirection.INCOME, rule.direction)
        assertEquals(RecurrencePostingMode.AUTO_POST, rule.postingMode)
        assertEquals("2026-04-28", rule.nextDueIsoDate)
        repo.upsertRecurringRule(rule, uid)

        // Day before payday: nothing posted, bank balance unchanged
        assertEquals(0, repo.processDueAutoPostRules("2026-04-27", uid))
        val balancesBefore = NetWorthCalculator.computeAccountBalances(
            accounts = repo.observeAccounts(uid).first(),
            transactions = repo.observeTransactions(uid).first()
        )
        assertEquals(initialBank, balancesBefore.first { it.account.id == "acc_bank" }.currentBalance)

        // Payday arrives: exactly 1 income transaction posted in exact Long centimes
        assertEquals(1, repo.processDueAutoPostRules("2026-04-28", uid))
        val txsAfter = repo.observeTransactions(uid).first()
        assertEquals(1, txsAfter.size)
        val salaryTx = txsAfter.first()
        assertEquals("income", salaryTx.type)
        assertEquals(855_075L, salaryTx.amount.centimes)
        assertEquals("acc_bank", salaryTx.accountId)
        assertEquals("2026-04-28", salaryTx.isoDate)
        assertEquals("rec_auto_salary:2026-04-28", salaryTx.recurringOccurrenceKey)
        assertTrue(SalaryAutoCreditEngine.isAutoSalaryTransaction(salaryTx))

        val balancesAfter = NetWorthCalculator.computeAccountBalances(
            accounts = repo.observeAccounts(uid).first(),
            transactions = txsAfter
        )
        assertEquals(
            Money.fromCentimes(975_100L), // 120_025 + 855_075 = 9,751.00 DH
            balancesAfter.first { it.account.id == "acc_bank" }.currentBalance
        )

        // Re-running on payday or later in same cycle is strictly idempotent
        assertEquals(0, repo.processDueAutoPostRules("2026-04-28", uid))
        assertEquals(0, repo.processDueAutoPostRules("2026-04-30", uid))
        assertEquals(1, repo.observeTransactions(uid).first().size)
    }

    @Test
    fun `month end payday 31 clamps cleanly across non-leap Feb, leap Feb, Apr 30, and Mar 31`() = runBlocking {
        val salary = Money.fromCentimes(700_050L) // 7,000.50 DH
        repo.upsertAccount(
            AccountItem(id = "acc_bank", userId = uid, name = "Attijari", kind = "bank", initialBalance = Money.ZERO),
            uid
        )

        // Verify pure clamping helper across leap and non-leap years
        assertEquals("2026-02-28", SalaryAutoCreditEngine.clampedPaydayInMonth("2026-02-10", 31))
        assertEquals("2028-02-29", SalaryAutoCreditEngine.clampedPaydayInMonth("2028-02-10", 31))
        assertEquals("2026-04-30", SalaryAutoCreditEngine.clampedPaydayInMonth("2026-04-15", 31))
        assertEquals("2026-03-31", SalaryAutoCreditEngine.clampedPaydayInMonth("2026-03-01", 31))

        val rule = SalaryAutoCreditEngine.buildUpdatedSalaryRule(
            userId = uid,
            salaryAmount = salary,
            anchorDayOfMonth = 31,
            accountId = "acc_bank",
            enabled = true,
            lang = "fr",
            todayIso = "2026-01-15"
        )
        assertEquals("2026-01-31", rule.nextDueIsoDate)
        repo.upsertRecurringRule(rule, uid)

        assertEquals(1, repo.processDueAutoPostRules("2026-01-31", uid))
        assertEquals("2026-02-28", repo.getRecurringRules(uid).first().nextDueIsoDate)

        assertEquals(1, repo.processDueAutoPostRules("2026-02-28", uid))
        assertEquals("2026-03-31", repo.getRecurringRules(uid).first().nextDueIsoDate)

        assertEquals(1, repo.processDueAutoPostRules("2026-03-31", uid))
        assertEquals("2026-04-30", repo.getRecurringRules(uid).first().nextDueIsoDate)

        assertEquals(1, repo.processDueAutoPostRules("2026-04-30", uid))
        assertEquals("2026-05-31", repo.getRecurringRules(uid).first().nextDueIsoDate)

        val txs = repo.observeTransactions(uid).first().sortedBy { it.isoDate }
        assertEquals(
            listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30"),
            txs.map { it.isoDate }
        )

        val bankBalance = NetWorthCalculator.computeAccountBalances(
            accounts = repo.observeAccounts(uid).first(),
            transactions = txs
        ).first().currentBalance
        assertEquals(Money.fromCentimes(4L * 700_050L), bankBalance)
    }

    @Test
    fun `zero double counting across PayCycleEngine available budget and CashFlowForecastEngine`() = runBlocking {
        val salary = Money.fromCentimes(855_075L)
        val freelance = Money.fromCentimes(100_000L) // 1,000.00 DH non-salary income
        val initialBank = Money.fromCentimes(200_000L)

        repo.upsertAccount(
            AccountItem(id = "acc_bank", userId = uid, name = "CIH", kind = "bank", initialBalance = initialBank),
            uid
        )
        val rule = SalaryAutoCreditEngine.buildUpdatedSalaryRule(
            userId = uid,
            salaryAmount = salary,
            anchorDayOfMonth = 28,
            accountId = "acc_bank",
            enabled = true,
            lang = "en",
            todayIso = "2026-04-28"
        )
        repo.upsertRecurringRule(rule, uid)
        assertEquals(1, repo.processDueAutoPostRules("2026-04-28", uid))

        // Add an extra non-salary freelance income in the same pay cycle
        repo.upsertTransaction(
            TransactionItem(
                id = "tx_freelance_1",
                userId = uid,
                type = "income",
                amount = freelance,
                category = "Freelance",
                envelopeKey = "autre",
                accountId = "acc_bank",
                desc = "Mission design",
                isoDate = "2026-04-29"
            ),
            uid
        )

        val allTxs = repo.observeTransactions(uid).first()
        val window = PayCycleEngine.computeCycleWindow(payCycleDay = 28, monthOffset = 0, nowIso = "2026-04-29")
        val cycleTxs = allTxs.filter { PayCycleEngine.isInWindow(it.isoDate, window) && it.isoDate <= "2026-04-29" }

        // 1. PayCycleEngine excludes auto-posted salary from extra incomes, keeping only freelance
        assertEquals(freelance, PayCycleEngine.computeCycleExtraIncomes(cycleTxs))
        assertEquals(
            salary + freelance, // 9,550.75 DH (NOT 18,101.50 DH!)
            PayCycleEngine.computeCycleAvailableBudget(
                baseBudget = salary,
                pastOrTodayCycleTxs = cycleTxs,
                totalRollover = Money.ZERO
            )
        )

        // 2. Account balance includes initial + salary + freelance
        val accountsWithBalances = NetWorthCalculator.computeAccountBalances(
            accounts = repo.observeAccounts(uid).first(),
            transactions = allTxs
        )
        assertEquals(
            initialBank + salary + freelance,
            accountsWithBalances.first().currentBalance
        )

        // 3. CashFlowForecastEngine never double-projects April salary even if payday anchor changes to 30
        val editedRuleSameMonth = repo.getRecurringRules(uid).first().copy(
            anchorDayOfMonth = 30,
            nextDueIsoDate = "2026-04-30"
        )
        val netWorth = NetWorthCalculator.compute(
            accounts = repo.observeAccounts(uid).first(),
            transactions = allTxs,
            loans = emptyList()
        )
        val forecast = CashFlowForecastEngine.compute(
            netWorthSnapshot = netWorth,
            payCycleDay = 28,
            todayIso = "2026-04-29",
            horizon = ForecastHorizon.ACTIVE_PAY_CYCLE,
            recurringRules = listOf(editedRuleSameMonth),
            loans = emptyList(),
            legacyFinancialItems = emptyList(),
            transactions = allTxs
        )
        assertTrue(
            "Forecast must not re-project a salary already posted in April",
            forecast.upcomingItems.none { it.ruleId == SalaryAutoCreditEngine.SALARY_RULE_ID && it.isoDate.startsWith("2026-04") }
        )
        assertEquals(initialBank + salary + freelance, forecast.startingLiquidBalance)
    }

    @Test
    fun `editing salary, payday, target account, or disabling toggle updates future runs without re-posting current cycle`() = runBlocking {
        val initialSalary = Money.fromCentimes(800_000L)
        val raisedSalary = Money.fromCentimes(920_050L)

        repo.upsertAccount(
            AccountItem(id = "acc_bank", userId = uid, name = "CIH", kind = "bank", initialBalance = Money.ZERO),
            uid
        )
        repo.upsertAccount(
            AccountItem(id = "acc_bank_2", userId = uid, name = "CFG Bank", kind = "bank", initialBalance = Money.ZERO),
            uid
        )

        val initialRule = SalaryAutoCreditEngine.buildUpdatedSalaryRule(
            userId = uid,
            salaryAmount = initialSalary,
            anchorDayOfMonth = 28,
            accountId = "acc_bank",
            enabled = true,
            lang = "fr",
            todayIso = "2026-04-28"
        )
        repo.upsertRecurringRule(initialRule, uid)
        assertEquals(1, repo.processDueAutoPostRules("2026-04-28", uid))

        // On 2026-04-29 (1 day after receiving April salary), user gets a raise, moves payday to 30, and changes target account to acc_bank_2
        val updatedRule = SalaryAutoCreditEngine.buildUpdatedSalaryRule(
            userId = uid,
            salaryAmount = raisedSalary,
            anchorDayOfMonth = 30,
            accountId = "acc_bank_2",
            enabled = true,
            lang = "fr",
            todayIso = "2026-04-29",
            existingRule = repo.getRecurringRules(uid).first(),
            existingTransactions = repo.observeTransactions(uid).first(),
            activeWindow = PayCycleEngine.computeCycleWindow(payCycleDay = 28, monthOffset = 0, nowIso = "2026-04-29")
        )
        assertEquals("2026-05-30", updatedRule.nextDueIsoDate)
        assertEquals("acc_bank_2", updatedRule.accountId)
        assertEquals(920_050L, updatedRule.amount.centimes)
        repo.upsertRecurringRule(updatedRule, uid)

        // April 30 must NOT re-post April's salary
        assertEquals(0, repo.processDueAutoPostRules("2026-04-30", uid))
        assertEquals(1, repo.observeTransactions(uid).first().size)

        // May 30 posts the new raised salary directly into acc_bank_2
        assertEquals(1, repo.processDueAutoPostRules("2026-05-30", uid))
        val txsAfterMay = repo.observeTransactions(uid).first()
        assertEquals(2, txsAfterMay.size)
        val mayTx = txsAfterMay.first { it.isoDate == "2026-05-30" }
        assertEquals("acc_bank_2", mayTx.accountId)
        assertEquals(920_050L, mayTx.amount.centimes)

        // Disabling auto-credit pauses the backing rule so June 30 posts nothing
        val pausedRule = SalaryAutoCreditEngine.buildUpdatedSalaryRule(
            userId = uid,
            salaryAmount = raisedSalary,
            anchorDayOfMonth = 30,
            accountId = "acc_bank_2",
            enabled = false,
            lang = "fr",
            todayIso = "2026-06-05",
            existingRule = repo.getRecurringRules(uid).first(),
            existingTransactions = txsAfterMay
        )
        assertTrue(pausedRule.isPaused)
        repo.upsertRecurringRule(pausedRule, uid)
        assertEquals(0, repo.processDueAutoPostRules("2026-06-30", uid))
        assertEquals(2, repo.observeTransactions(uid).first().size)
    }

    @Test
    fun `bank notification and statement import deduplicate against auto-posted salary within plus-minus 3 days`() {
        val salary = Money.fromCentimes(855_075L)
        val autoSalaryTx = TransactionItem(
            id = "tx_rec_salary_april",
            userId = uid,
            type = "income",
            amount = salary,
            category = "Salaire mensuel",
            envelopeKey = "salaire",
            accountId = "acc_bank",
            desc = "Salaire mensuel",
            isoDate = "2026-04-30",
            recurringOccurrenceKey = "rec_auto_salary:2026-04-30"
        )
        val existingTxs = listOf(autoSalaryTx)

        // 1. Bank notification dedup (±3 days, exact centimes, same account)
        assertNotNull(
            BankMessageParser.findRecentManualMatch(
                amount = salary,
                direction = "income",
                isoDate = "2026-04-28", // -2 days
                allTransactions = existingTxs,
                accountId = "acc_bank"
            )
        )
        assertNotNull(
            BankMessageParser.findRecentManualMatch(
                amount = salary,
                direction = "income",
                isoDate = "2026-05-03", // +3 days boundary
                allTransactions = existingTxs,
                accountId = "acc_bank"
            )
        )
        // Outside ±3 day window -> not a duplicate
        assertNull(
            BankMessageParser.findRecentManualMatch(
                amount = salary,
                direction = "income",
                isoDate = "2026-05-04", // +4 days
                allTransactions = existingTxs,
                accountId = "acc_bank"
            )
        )
        // Different exact centimes -> not a duplicate
        assertNull(
            BankMessageParser.findRecentManualMatch(
                amount = Money.fromCentimes(855_074L),
                direction = "income",
                isoDate = "2026-04-30",
                allTransactions = existingTxs,
                accountId = "acc_bank"
            )
        )
        // Different target account -> not a duplicate
        assertNull(
            BankMessageParser.findRecentManualMatch(
                amount = salary,
                direction = "income",
                isoDate = "2026-04-30",
                allTransactions = existingTxs,
                accountId = "acc_cash"
            )
        )
        // Expense direction -> not a duplicate
        assertNull(
            BankMessageParser.findRecentManualMatch(
                amount = salary,
                direction = "expense",
                isoDate = "2026-04-30",
                allTransactions = existingTxs,
                accountId = "acc_bank"
            )
        )

        // 2. Statement import pipeline flags matching bank salary row (±3 days) as probable duplicate & unticked
        val accounts = listOf(
            AccountItem(id = "acc_bank", userId = uid, name = "CIH", kind = "bank", initialBalance = Money.ZERO),
            AccountItem(id = "acc_cash", userId = uid, name = "Cash", kind = "cash", initialBalance = Money.ZERO)
        )
        val candidates = StatementPipeline.buildCandidates(
            rows = listOf(
                StatementRow(
                    isoDate = "2026-04-29", // 1 day earlier than auto-posted 2026-04-30
                    rawLabel = "VIREMENT SALAIRE EMPLOYEUR",
                    creditMad = salary
                ),
                StatementRow(
                    isoDate = "2026-04-29",
                    rawLabel = "REMBOURSEMENT MUTUELLE",
                    creditMad = Money.fromCentimes(42_500L)
                )
            ),
            existingTransactions = existingTxs,
            envelopes = emptyList(),
            accounts = accounts,
            targetBankAccountId = "acc_bank",
            lang = "fr"
        )
        assertEquals(2, candidates.size)
        val salaryCandidate = candidates.first { it.amountMad == salary }
        val refundCandidate = candidates.first { it.amountMad == Money.fromCentimes(42_500L) }
        assertTrue(salaryCandidate.isProbableDuplicate)
        assertFalse(salaryCandidate.isSelected)
        assertFalse(refundCandidate.isProbableDuplicate)
        assertTrue(refundCandidate.isSelected)
    }

    @Test
    fun `CustomizationPrefs pipe serialization and 4-language salary settings strings remain backward-compatible`() {
        val prefs = CustomizationPrefs(
            salaryAutoCreditEnabled = false,
            salaryAccountId = "acc_bank_custom",
            salaryCreditDay = 31
        )
        val encoded = prefs.encodeSubtitlePipe()
        val decoded = CustomizationPrefs.fromFinancialItem(
            FinancialItem(
                id = "custom_prefs",
                itemType = "custom_prefs",
                name = "Masroufi",
                subtitle = encoded,
                dayOrTurn = 127
            )
        )
        assertFalse(decoded.salaryAutoCreditEnabled)
        assertEquals("acc_bank_custom", decoded.salaryAccountId)
        assertEquals(31, decoded.salaryCreditDay)

        // Legacy 8-segment pipe without salary fields defaults cleanly to enabled + fallback account + profile payCycleDay
        val legacyDecoded = CustomizationPrefs.fromFinancialItem(
            FinancialItem(
                id = "custom_prefs",
                itemType = "custom_prefs",
                name = "Masroufi",
                subtitle = "majorelle|DH|accounts,presets,insights,bills,week_summary,monthly_review|system|10.85|9.95|7|forecast,upcoming_recurring,accounts,presets,insights,bills,week_summary,monthly_review,recent_transactions",
                dayOrTurn = 127
            )
        )
        assertTrue(legacyDecoded.salaryAutoCreditEnabled)
        assertEquals("", legacyDecoded.salaryAccountId)
        assertEquals(0, legacyDecoded.salaryCreditDay)
        assertEquals(
            26,
            SalaryAutoCreditEngine.effectiveSalaryPayDay(
                UserProfile(baseBudget = Money.fromDh(7000), payCycleDay = 26),
                legacyDecoded
            )
        )

        // Verify all 4 supported languages produce non-blank localized strings
        listOf("fr", "ar", "darija", "en").forEach { lang ->
            val s = salarySettingsStringsFor(lang)
            assertTrue(s.payDayInputLabel.isNotBlank())
            assertTrue(s.payDayEndOfMonthChip.isNotBlank())
            assertTrue(s.payDayShortChip(28).contains("28"))
            assertTrue(s.autoCreditToggleTitle.isNotBlank())
            assertTrue(s.salaryAccountLabel.isNotBlank())
            assertTrue(s.autoCreditSummaryActive("CIH", 28, "8 550 DH").contains("CIH"))
            assertTrue(SalaryAutoCreditEngine.localizedSalaryTitle(lang).isNotBlank())
        }
    }
}
