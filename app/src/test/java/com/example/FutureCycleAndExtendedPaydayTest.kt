package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.CustomizationPrefs
import com.example.data.UserProfile
import com.example.domain.AdaptiveHomeEngine
import com.example.domain.PayCycleEngine
import com.example.domain.SalaryAutoCreditEngine
import com.example.domain.Translations
import com.example.ui.DashboardState
import com.example.ui.QuickOnboarding30sSheet
import com.example.ui.dashboard.AdaptiveHeroCard
import com.example.ui.theme.MasroufiTheme
import com.masroufi.core.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies:
 * 1. Future cycle calculation when `today < cycleStart` (e.g., today = 2026-12-27 viewing 2026-12-28 → 2027-01-27):
 *    - `isFutureCycle == true`, `totalDays == 31`, `daysRemaining == 31`, `daysElapsed == 0`
 *    - Daily allowance divides over total cycle days (`10 849 DH / 31 = 349.97 DH/j`, NOT `10 849 DH/j`)
 *    - Hero card renders "31 j à venir" and "Budget quotidien prévu" (never "0 j restants")
 * 2. Extended payday anchors (`29`, `30`, `31` / Fin de mois) clamp cleanly across Feb 28/29 & 30-day months
 *    with zero gaps and zero overlaps between consecutive cycles.
 * 3. Quick Onboarding payday selector supports 1..31 including `J29` and `Fin de mois (31)`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FutureCycleAndExtendedPaydayTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `future cycle Dec 28 to Jan 27 viewed on Dec 27 computes 31 upcoming days and divides daily budget by 31`() {
        val todayIso = "2026-12-27"
        val currentWin = PayCycleEngine.computeCycleWindow(payCycleDay = 28, monthOffset = 0, nowIso = todayIso)
        assertEquals("2026-11-28", currentWin.startIso)
        assertEquals("2026-12-27", currentWin.endIso)
        assertTrue(currentWin.isCurrentCycle)
        assertFalse(currentWin.isFutureCycle)
        assertEquals(1, currentWin.daysRemaining)

        // Consult next cycle (2026-12-28 -> 2027-01-27) while today is still 2026-12-27
        val futureWin = PayCycleEngine.computeCycleWindow(payCycleDay = 28, monthOffset = +1, nowIso = todayIso)
        assertEquals("2026-12-28", futureWin.startIso)
        assertEquals("2027-01-27", futureWin.endIso)
        assertEquals(31, futureWin.totalDays)
        assertFalse(futureWin.isCurrentCycle)
        assertTrue(futureWin.isFutureCycle)
        assertFalse(futureWin.isPastCycle)
        assertEquals(0, futureWin.daysElapsed)
        assertEquals(31, futureWin.daysRemaining)

        // Daily budget divides 10 849 DH by 31 days -> 349.97 DH/day (34_997 centimes), NOT 10 849 DH/day
        val safePool = Money.fromDh(10_849)
        val dailyBudget = safePool.divideBy(futureWin.daysRemaining.toLong())
        assertEquals(Money.fromCentimes(34_997L), dailyBudget)

        // Past cycle still reports 0 daysRemaining and isPastCycle == true
        val pastWin = PayCycleEngine.computeCycleWindow(payCycleDay = 28, monthOffset = -1, nowIso = todayIso)
        assertFalse(pastWin.isCurrentCycle)
        assertFalse(pastWin.isFutureCycle)
        assertTrue(pastWin.isPastCycle)
        assertEquals(pastWin.totalDays, pastWin.daysElapsed)
        assertEquals(0, pastWin.daysRemaining)
    }

    @Test
    fun `extended payday 29 and 31 clamp to month end with zero gaps or overlaps across leap and non-leap years`() {
        // Payday 29 in non-leap 2026: Jan 29 -> Feb 27 (30d), Feb 28 -> Mar 28 (29d), Mar 29 -> Apr 28 (31d)
        val jan29 = PayCycleEngine.computeWindow("2026-01", payCycleDay = 29, nowIso = "2026-02-10")
        val feb29 = PayCycleEngine.computeWindow("2026-02", payCycleDay = 29, nowIso = "2026-02-10")
        val mar29 = PayCycleEngine.computeWindow("2026-03", payCycleDay = 29, nowIso = "2026-02-10")

        assertEquals("2026-01-29", jan29.startIso)
        assertEquals("2026-02-27", jan29.endIso)
        assertEquals("2026-02-28", feb29.startIso)
        assertEquals("2026-03-28", feb29.endIso)
        assertEquals("2026-03-29", mar29.startIso)
        assertEquals("2026-04-28", mar29.endIso)
        // Contiguity invariant: start(next) == end(prev) + 1 day
        assertEquals(PayCycleEngine.parseEpochDays(jan29.endIso) + 1L, PayCycleEngine.parseEpochDays(feb29.startIso))
        assertEquals(PayCycleEngine.parseEpochDays(feb29.endIso) + 1L, PayCycleEngine.parseEpochDays(mar29.startIso))

        // Payday 29 in leap 2024: Jan 29 -> Feb 28 (31d), Feb 29 -> Mar 28 (29d)
        val leapJan = PayCycleEngine.computeWindow("2024-01", payCycleDay = 29, nowIso = "2024-02-29")
        val leapFeb = PayCycleEngine.computeWindow("2024-02", payCycleDay = 29, nowIso = "2024-02-29")
        assertEquals("2024-02-28", leapJan.endIso)
        assertEquals("2024-02-29", leapFeb.startIso)
        assertEquals("2024-02", PayCycleEngine.currentCycleKey(29, "2024-02-29"))

        // Payday 31 (Fin de mois) in 2026: Jan 31 -> Feb 27, Feb 28 -> Mar 30, Mar 31 -> Apr 29, Apr 30 -> May 30
        val eomJan = PayCycleEngine.computeWindow("2026-01", payCycleDay = 31, nowIso = "2026-02-28")
        val eomFeb = PayCycleEngine.computeWindow("2026-02", payCycleDay = 31, nowIso = "2026-02-28")
        val eomMar = PayCycleEngine.computeWindow("2026-03", payCycleDay = 31, nowIso = "2026-02-28")
        val eomApr = PayCycleEngine.computeWindow("2026-04", payCycleDay = 31, nowIso = "2026-02-28")

        assertEquals("2026-01-31", eomJan.startIso)
        assertEquals("2026-02-27", eomJan.endIso)
        assertEquals("2026-02-28", eomFeb.startIso)
        assertEquals("2026-03-30", eomFeb.endIso)
        assertEquals("2026-03-31", eomMar.startIso)
        assertEquals("2026-04-29", eomMar.endIso)
        assertEquals("2026-04-30", eomApr.startIso)
        assertEquals("2026-05-30", eomApr.endIso)
        assertEquals("2026-02", PayCycleEngine.currentCycleKey(31, "2026-02-28"))
        assertTrue(eomFeb.isCurrentCycle)
        assertTrue(eomMar.isFutureCycle)
    }

    @Test
    fun `AdaptiveHeroCard renders 31 j a venir and 350 DH per day for future cycle instead of 0 j restants`() {
        val todayIso = "2026-12-27"
        val futureWin = PayCycleEngine.computeCycleWindow(payCycleDay = 28, monthOffset = +1, nowIso = todayIso)
        val totalBudget = Money.fromDh(10_849)
        val safeToday = totalBudget.divideBy(futureWin.daysRemaining.toLong()) // 349.97 -> "350"

        val state = DashboardState(
            profile = UserProfile(language = "fr", isDarkTheme = true, baseBudget = totalBudget, payCycleDay = 28),
            activeWindow = futureWin,
            totalAvailableBudget = totalBudget,
            cycleExpenses = Money.ZERO,
            remainingBudget = totalBudget,
            daysRemaining = futureWin.daysRemaining,
            safePool = totalBudget,
            safeToSpendToday = safeToday
        )
        val snapshot = AdaptiveHomeEngine.evaluate(state = state, todayIso = todayIso)
        assertTrue(snapshot.isFutureCycle)
        assertFalse(snapshot.isPaydayWindow)

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                AdaptiveHeroCard(
                    state = state,
                    snapshot = snapshot,
                    strings = Translations.forLang("fr"),
                    onToggleHideAmounts = {}
                )
            }
        }

        composeRule.onNodeWithText("Budget quotidien prévu").assertIsDisplayed()
        composeRule.onNodeWithText("350").assertIsDisplayed()
        composeRule.onNodeWithText("31 j à venir").assertIsDisplayed()
        composeRule.onNodeWithText("0 j restants", substring = true).assertDoesNotExist()
    }

    @Test
    fun `QuickOnboardingSheet supports selecting day 29 and Fin de mois 31`() {
        var savedDay = -1
        val initialState = DashboardState(
            profile = UserProfile(language = "fr", isDarkTheme = true, baseBudget = Money.fromDh(8000), payCycleDay = 28),
            customPrefs = CustomizationPrefs(salaryCreditDay = 28)
        )
        assertEquals(28, SalaryAutoCreditEngine.effectiveSalaryPayDay(initialState.profile, initialState.customPrefs))

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                QuickOnboarding30sSheet(
                    state = initialState,
                    onDismiss = {},
                    onCompleteOnboarding = { _, day, _ -> savedDay = day }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_payday_chip_29").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_payday_clamping_hint").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("onboarding_payday_chip_31").performScrollTo().performClick()
        composeRule.onNodeWithTag("onboarding_save_btn").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(31, savedDay)
    }
}
