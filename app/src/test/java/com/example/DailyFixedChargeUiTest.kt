package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.EnvelopeConfig
import com.example.data.FinancialItem
import com.example.domain.DailyFixedChargeCalculator
import com.example.domain.EnvelopeStatus
import com.example.domain.FixedChargeFrequency
import com.example.domain.PayCycleWindow
import com.example.ui.DailyFixedChargesQuickRow
import com.example.ui.EnvelopeFixedChargesSummaryBlock
import com.example.ui.FixedChargeFrequencySection
import com.example.ui.TodayDailyChargeItem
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
 * Isolated Robolectric Compose UI test suite for Daily Fixed Charges:
 * - Material 3 Expressive FixedChargeFrequencySection with live cycle preview
 * - EnvelopeFixedChargesSummaryBlock (committed fixed charges + real available balance)
 * - DailyFixedChargesQuickRow (1-tap logging & logged badge)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyFixedChargeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `fixed charge frequency editor updates live cycle preview and custom days interactively`() {
        // Cycle 2026-04-28 .. 2026-05-27 has exactly 22 weekdays
        val activeWindow = PayCycleWindow(
            startIso = "2026-04-28",
            endIso = "2026-05-27",
            cycleKey = "2026-04",
            totalDays = 30,
            daysElapsed = 5,
            daysRemaining = 25,
            isCurrentCycle = true
        )
        val envelopes = listOf(
            EnvelopeConfig(id = "e1", key = "transport", nameFr = "Transport", nameEn = "Transport", percentage = 20.0),
            EnvelopeConfig(id = "e2", key = "charges", nameFr = "Charges", nameEn = "Bills", percentage = 30.0)
        )

        var selectedEnv by mutableStateOf("charges")
        var frequency by mutableStateOf(FixedChargeFrequency.MONTHLY)
        var unitAmountText by mutableStateOf("")
        var tripsPerDay by mutableIntStateOf(1)
        var activeDaysMask by mutableIntStateOf(DailyFixedChargeCalculator.MASK_WEEKDAYS)

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    FixedChargeFrequencySection(
                        lang = "fr",
                        currencySymbol = "DH",
                        isDark = true,
                        activeWindow = activeWindow,
                        envelopes = envelopes,
                        selectedEnvelopeKey = selectedEnv,
                        onSelectEnvelopeKey = { selectedEnv = it },
                        frequency = frequency,
                        onSelectFrequency = { next ->
                            frequency = next
                            when (next) {
                                FixedChargeFrequency.DAILY_WEEKDAYS ->
                                    activeDaysMask = DailyFixedChargeCalculator.MASK_WEEKDAYS
                                FixedChargeFrequency.DAILY_ALL ->
                                    activeDaysMask = DailyFixedChargeCalculator.MASK_ALL_DAYS
                                else -> Unit
                            }
                        },
                        unitAmountText = unitAmountText,
                        onUnitAmountChange = { unitAmountText = it },
                        tripsPerDay = tripsPerDay,
                        onSelectTripsPerDay = { tripsPerDay = it },
                        activeDaysMask = activeDaysMask,
                        onToggleDayBit = { dayIndex ->
                            val base = DailyFixedChargeCalculator.effectiveMask(frequency, activeDaysMask)
                            activeDaysMask = DailyFixedChargeCalculator.toggleDayBit(base, dayIndex)
                            frequency = FixedChargeFrequency.CUSTOM_DAYS
                        }
                    )
                }
            }
        }

        // Select Transport envelope + Jours ouvrés
        composeRule.onNodeWithTag("bill_env_chip_transport").performScrollTo().performClick()
        composeRule.onNodeWithTag("freq_chip_DAILY_WEEKDAYS").performScrollTo().performClick()

        // Enter 15 DH unit price + select Aller-retour (2x)
        composeRule.onNodeWithTag("input_daily_unit_amount").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("input_daily_unit_amount").performTextInput("15")
        composeRule.onNodeWithTag("chip_trips_2x").performScrollTo().performClick()

        composeRule.waitForIdle()

        assertEquals("transport", selectedEnv)
        assertEquals(FixedChargeFrequency.DAILY_WEEKDAYS, frequency)
        assertEquals(2, tripsPerDay)

        // Verify live preview shows 30 DH / jour · 22 jours dans ce cycle → 660 DH / mois
        composeRule.onNodeWithTag("daily_charge_live_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("30 DH / jour · 22 jours dans ce cycle → 660 DH / mois", substring = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Toggling Saturday (index 5) transitions to CUSTOM_DAYS and increases active days to 26 (4 Saturdays in cycle)
        composeRule.onNodeWithTag("chip_day_5").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(FixedChargeFrequency.CUSTOM_DAYS, frequency)
        assertEquals(DailyFixedChargeCalculator.MASK_SIX_DAYS, activeDaysMask)
    }

    @Test
    fun `envelope summary block displays pre-committed charges real vs planned and real available balance`() {
        val envStatus = EnvelopeStatus(
            config = EnvelopeConfig(id = "e1", key = "transport", nameFr = "Transport", nameEn = "Transport", percentage = 20.0),
            baseAllocated = Money.fromDh(1000),
            rolloverAmount = Money.ZERO,
            totalAvailable = Money.fromDh(1000),
            spent = Money.fromDh(30),
            previousSpent = Money.ZERO,
            remaining = Money.fromDh(970),
            usagePercent = 66,
            isOver90Percent = false,
            committedFixedCharges = Money.fromDh(660),
            loggedFixedCharges = Money.fromDh(30),
            remainingCommittedCharges = Money.fromDh(630),
            realAvailableRemaining = Money.fromDh(340)
        )

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                EnvelopeFixedChargesSummaryBlock(
                    envStatus = envStatus,
                    currencySymbol = "DH",
                    lang = "fr",
                    isDark = true,
                    hideAmounts = false
                )
            }
        }

        composeRule.onNodeWithTag("envelope_fixed_charges_summary_transport").assertIsDisplayed()
        composeRule.onNodeWithText("Charges fixes pré-engagées").assertIsDisplayed()
        composeRule.onNodeWithText("660 DH").assertIsDisplayed()
        composeRule.onNodeWithText("Reste réel disponible").assertIsDisplayed()
        composeRule.onNodeWithText("340 DH").assertIsDisplayed()
    }

    @Test
    fun `daily fixed charges quick row triggers 1-tap callback and shows logged state`() {
        val taxiBill = FinancialItem(
            id = "bill_taxi",
            itemType = "bill",
            name = "Taxi",
            subtitle = "transport",
            amount = Money.fromDh(660),
            frequency = FixedChargeFrequency.DAILY_WEEKDAYS,
            unitAmountCentimes = 1_500L,
            tripsPerDay = 2,
            activeDaysMask = DailyFixedChargeCalculator.MASK_WEEKDAYS
        )
        var loggedId: String? = null
        var isLogged by mutableStateOf(false)

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                DailyFixedChargesQuickRow(
                    items = listOf(
                        TodayDailyChargeItem(
                            bill = taxiBill,
                            dailyCost = Money.fromDh(30),
                            envelopeKey = "transport",
                            isLoggedToday = isLogged,
                            loggedInCycle = if (isLogged) Money.fromDh(30) else Money.ZERO,
                            plannedInCycle = Money.fromDh(660),
                            loggedDaysCount = if (isLogged) 1 else 0,
                            plannedDaysCount = 22
                        )
                    ),
                    currencySymbol = "DH",
                    lang = "fr",
                    isDark = true,
                    hideAmounts = false,
                    onLogCharge = { item ->
                        loggedId = item.bill.id
                        isLogged = true
                    },
                    containerTestTag = "accueil_daily_charges_strip",
                    chipTagPrefix = "accueil_daily_charge_chip"
                )
            }
        }

        composeRule.onNodeWithTag("accueil_daily_charges_strip").assertIsDisplayed()
        composeRule.onNodeWithText("Taxi A/R — 30 DH").assertIsDisplayed()
        composeRule.onNodeWithTag("accueil_daily_charge_chip_bill_taxi").performClick()
        composeRule.waitForIdle()

        assertEquals("bill_taxi", loggedId)
        assertTrue(isLogged)
        composeRule.onNodeWithText("Fait · 1/22 j").assertIsDisplayed()
    }
}
