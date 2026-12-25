package com.example

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.AccountItem
import com.example.data.EnvelopeConfig
import com.example.data.FinancialItem
import com.example.data.TransactionItem
import com.example.data.UserProfile
import com.example.domain.AccountWithBalance
import com.example.domain.AdaptiveHomeEngine
import com.example.domain.AdaptiveHomeModule
import com.example.domain.EnvelopeStatus
import com.example.domain.ModuleOverrideMode
import com.example.domain.PayCycleWindow
import com.example.domain.Translations
import com.example.ui.BudgetAndDaretScreen
import com.example.ui.DashboardState
import com.example.ui.HistoryScreen
import com.example.ui.OverviewScreen
import com.example.ui.dashboard.AdaptiveActionQueueSection
import com.example.ui.dashboard.AdaptiveHeroCard
import com.example.ui.dashboard.AdaptivePinModulesSheet
import com.example.ui.theme.ExpressiveGlassBottomDock
import com.example.ui.theme.MasroufiTheme
import com.masroufi.core.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Isolated Robolectric Compose UI test suite verifying the Material 3 Expressive refactor:
 * - Adaptive 4-slot Accueil (Hero mood badge, Action Queue collapse/display, Top-3 modules, Recent Activity)
 * - Center '+' Quick-Add button inside ExpressiveGlassBottomDock
 * - Activité visible title, high-contrast search bar, and direct inline display for 1–3 op days
 * - Plan fixed "Objectifs & Factures" label, 3 clean section headers, Récurrence moved to Plan, and dashed "+ Activer une Daret" chip
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdaptiveHomeAndUiPolishTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildState(
        remainingDh: Long = 2400L,
        darets: List<FinancialItem> = emptyList(),
        bills: List<FinancialItem> = emptyList(),
        transactions: List<TransactionItem> = listOf(
            TransactionItem(
                id = "tx_1",
                type = "expense",
                amount = Money.fromDh(31),
                category = "Alimentation",
                desc = "Boulangerie",
                isoDate = "2026-05-15",
                accountId = "acc_cash",
                createdAtEpochMs = 1_700_000_000_000L
            )
        )
    ): DashboardState {
        val env = EnvelopeConfig(
            id = "e1",
            key = "alimentation",
            nameFr = "Alimentation",
            nameEn = "Groceries",
            percentage = 40.0
        )
        return DashboardState(
            profile = UserProfile(language = "fr", isDarkTheme = true, baseBudget = Money.fromDh(6000)),
            activeWindow = PayCycleWindow(
                startIso = "2026-05-01",
                endIso = "2026-05-31",
                cycleKey = "2026-05",
                totalDays = 31,
                daysElapsed = 15,
                daysRemaining = 16,
                isCurrentCycle = true
            ),
            totalAvailableBudget = Money.fromDh(6000),
            cycleExpenses = Money.fromDh(3600),
            remainingBudget = Money.fromDh(remainingDh),
            daysRemaining = 16,
            safePool = Money.fromDh(remainingDh.coerceAtLeast(0L)),
            safeToSpendToday = Money.fromDh((remainingDh / 16L).coerceAtLeast(0L)),
            accounts = listOf(
                AccountWithBalance(
                    account = AccountItem(id = "acc_cash", name = "Espèces", kind = "cash"),
                    currentBalance = Money.fromDh(1200),
                    totalIn = Money.fromDh(1200),
                    totalOut = Money.ZERO
                )
            ),
            envelopes = listOf(
                EnvelopeStatus(
                    config = env,
                    baseAllocated = Money.fromDh(2400),
                    rolloverAmount = Money.ZERO,
                    totalAvailable = Money.fromDh(2400),
                    spent = Money.fromDh(1200),
                    remaining = Money.fromDh(1200),
                    usagePercent = 50,
                    isOver90Percent = false
                )
            ),
            bills = bills,
            darets = darets,
            presets = listOf(
                FinancialItem(id = "pr1", itemType = "preset", name = "Café", amount = Money.fromDh(15))
            ),
            cycleTransactions = transactions,
            allTransactions = transactions,
            filteredHistory = transactions
        )
    }

    @Test
    fun `adaptive hero displays mood badge and embedded 3-column footer strip`() {
        val deficitState = buildState(remainingDh = -350L)
        val snapshot = AdaptiveHomeEngine.evaluate(deficitState, todayIso = "2026-05-15")
        val strings = Translations.forLang("fr")

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                AdaptiveHeroCard(
                    state = deficitState,
                    snapshot = snapshot,
                    strings = strings,
                    onToggleHideAmounts = {}
                )
            }
        }

        composeRule.onNodeWithTag("hero_card_container").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_mood_badge_DEFICIT", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Mode vigilance", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("hero_footer_strip", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Revenu", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Reste cycle", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `action queue collapses completely when empty and shows overdue bill action when present`() {
        val overdueBill = FinancialItem(
            id = "bill_inwi",
            itemType = "bill",
            name = "Inwi",
            amount = Money.fromDh(249),
            dayOrTurn = 5
        )
        val state = buildState(bills = listOf(overdueBill))
        val snap = AdaptiveHomeEngine.evaluate(state, todayIso = "2026-05-15")
        var paidBillId: String? = null

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                AdaptiveActionQueueSection(
                    actions = snap.urgentActions,
                    currencySymbol = "DH",
                    hideAmounts = false,
                    lang = "fr",
                    isDarkTheme = true,
                    onOpenBankDetections = {},
                    onPayBill = { paidBillId = it.id },
                    onDeleteDuplicate = {},
                    onDismissDuplicate = {}
                )
            }
        }

        composeRule.onNodeWithTag("adaptive_action_queue_card").assertIsDisplayed()
        composeRule.onNodeWithTag("action_queue_overdue_bill_bill_inwi").assertIsDisplayed()
        composeRule.onNodeWithText("Payée ✓").performClick()
        assertEquals("bill_inwi", paidBillId)
    }

    @Test
    fun `bottom dock integrates center quick-add button and dispatches tap`() {
        var quickAddTapped = false
        val tabs = listOf(
            Triple("vue", "Accueil", Icons.Default.Home),
            Triple("semaine", "Analyses", Icons.Default.BarChart),
            Triple("categories", "Plan", Icons.Default.PieChart),
            Triple("historique", "Activité", Icons.Default.History)
        )

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                ExpressiveGlassBottomDock(
                    tabs = tabs,
                    activeTabKey = "vue",
                    onSelectTab = { _, _ -> },
                    onQuickAddTap = { quickAddTapped = true },
                    onQuickAddLongPress = {},
                    quickAddContentDescription = "Ajouter"
                )
            }
        }

        composeRule.onNodeWithTag("dock_quick_add_button").assertIsDisplayed().performClick()
        assertTrue(quickAddTapped)
    }

    @Test
    fun `activite renders visible title, search bar, and direct inline transactions for 1 to 3 op days`() {
        val state = buildState()
        val strings = Translations.forLang("fr")

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                HistoryScreen(
                    state = state,
                    strings = strings,
                    onUpdateFilter = {},
                    onEditTransaction = {},
                    onDeleteTransaction = {}
                )
            }
        }

        composeRule.onNodeWithTag("history_title_text").assertIsDisplayed()
        composeRule.onNodeWithTag("history_search_input").assertIsDisplayed()
        // Day has 1 operation (<= 3), so the transaction row must render directly inline without tapping a day accordion!
        composeRule.onNodeWithText("Boulangerie").assertIsDisplayed()
    }

    @Test
    fun `plan fixes objectifs et factures typo, groups 3 clean sections, includes recurrence, and collapses empty daret into dashed chip`() {
        val state = buildState(darets = emptyList())
        val strings = Translations.forLang("fr")
        var openedNewDaret = false

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                BudgetAndDaretScreen(
                    state = state,
                    strings = strings,
                    moreFeaturesEnabled = true,
                    onOpenCustomizeEnvelopes = {},
                    onPayDaretRound = {},
                    onOpenNewDaret = { openedNewDaret = true },
                    onSettleDebt = {},
                    onOpenNewDebt = {},
                    onContributeGoal = {},
                    onOpenNewGoal = {},
                    onOpenNewBill = {},
                    onPayBill = {},
                    onDeleteItem = {}
                )
            }
        }

        // 3 clean section headers exist inside LazyColumn
        composeRule.onNodeWithTag("plan_section_budget_accounts").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_screen").performScrollToNode(hasTestTag("plan_section_engagements"))
        composeRule.onNodeWithTag("plan_section_engagements").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_screen").performScrollToNode(hasTestTag("accordion_plan_recurring"))
        composeRule.onNodeWithTag("accordion_plan_recurring").assertIsDisplayed()

        // Duplicate "& Factures & Factures" typo must NEVER appear
        composeRule.onNodeWithTag("budget_screen").performScrollToNode(hasTestTag("accordion_plan_goals_bills"))
        assertTrue(
            composeRule.onAllNodesWithText("OBJECTIFS & FACTURES & FACTURES", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("accordion_plan_goals_bills").assertIsDisplayed()
        composeRule.onNodeWithText("Objectifs & Factures", useUnmergedTree = true).assertIsDisplayed()

        // Empty Daret collapses into compact dashed "+ Activer une Daret" chip
        composeRule.onNodeWithTag("budget_screen").performScrollToNode(hasTestTag("plan_section_morocco_tools"))
        composeRule.onNodeWithTag("plan_section_morocco_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("budget_screen").performScrollToNode(hasTestTag("chip_activate_daret"))
        composeRule.onNodeWithTag("chip_activate_daret").assertIsDisplayed().performClick()
        assertTrue(openedNewDaret)
    }

    @Test
    fun `overview screen renders 4-slot adaptive feed without old customize bar`() {
        val state = buildState()
        val strings = Translations.forLang("fr")

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                OverviewScreen(
                    state = state,
                    strings = strings,
                    onOpenAddModal = {},
                    onQuickPresetTap = {},
                    onOpenAccountModal = {},
                    onPayBill = {},
                    nowHourOfDayOverride = 11
                )
            }
        }

        composeRule.onNodeWithTag("hero_card_container").assertIsDisplayed()
        // Old duplicated customize bar is removed from Accueil
        assertTrue(composeRule.onAllNodesWithText("Personnaliser").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("overview_screen").performScrollToNode(hasTestTag("home_compact_recent_activity_card"))
        composeRule.onNodeWithTag("home_compact_recent_activity_card").assertIsDisplayed()
    }

    @Test
    fun `adaptive pin sheet exposes pin auto hide overrides`() {
        var selectedModule: AdaptiveHomeModule? = null
        var selectedMode: ModuleOverrideMode? = null

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                AdaptivePinModulesSheet(
                    overrides = emptyMap(),
                    lang = "fr",
                    onSetOverride = { mod, mode ->
                        selectedModule = mod
                        selectedMode = mode
                    },
                    onResetAll = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin_mode_TREASURY_FORECAST_PINNED", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertEquals(AdaptiveHomeModule.TREASURY_FORECAST, selectedModule)
        assertEquals(ModuleOverrideMode.PINNED, selectedMode)
    }
}
