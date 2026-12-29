package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.data.FinancialItem
import com.example.data.UserProfile
import com.example.domain.Translations
import com.example.ui.BudgetAndDaretScreen
import com.example.ui.DashboardState
import com.example.ui.SellefCustomRepaymentBottomSheet
import com.example.ui.SellefRepaymentMath
import com.example.ui.theme.MasroufiTheme
import com.masroufi.core.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SellefCustomRepaymentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleBorrowedDebt(
        id: String = "debt_1",
        totalDh: Long = 2800L,
        paidDh: Long = 0L
    ): FinancialItem = FinancialItem(
        id = id,
        itemType = "debt",
        name = "Youssef",
        subtitle = "Prêt dépannage",
        amount = Money.fromDh(totalDh),
        secondaryAmount = Money.fromDh(paidDh),
        dateOrCycle = "borrowed"
    )

    @Test
    fun `formatDebtStatusText removes literal cur placeholder across all 4 languages without duplicate currency`() {
        val rem = Money.fromDh(2800)
        val total = Money.fromDh(2800)

        val frBorrowed = SellefRepaymentMath.formatDebtStatusText(
            isLent = false,
            remaining = rem,
            total = total,
            currencySymbol = "DH",
            strings = Translations.forLang("fr"),
            hideAmounts = false
        )
        assertEquals("Reste à rembourser 2 800 DH (sur 2 800 DH)", frBorrowed)
        assertFalse(frBorrowed.contains("{cur}"))
        assertFalse(frBorrowed.contains("DH DH"))

        val frLent = SellefRepaymentMath.formatDebtStatusText(
            isLent = true,
            remaining = Money.fromDh(1200),
            total = Money.fromDh(2800),
            currencySymbol = "DH",
            strings = Translations.forLang("fr"),
            hideAmounts = false
        )
        assertEquals("Reste à recevoir 1 200 DH (sur 2 800 DH)", frLent)
        assertFalse(frLent.contains("{cur}"))

        listOf("fr", "en", "ar", "darija").forEach { lang ->
            listOf(true, false).forEach { isLent ->
                val text = SellefRepaymentMath.formatDebtStatusText(
                    isLent = isLent,
                    remaining = rem,
                    total = total,
                    currencySymbol = "MAD",
                    strings = Translations.forLang(lang),
                    hideAmounts = false
                )
                assertFalse("Literal {cur} leaked for lang=$lang", text.contains("{cur}"))
                assertFalse("Literal {rem} leaked for lang=$lang", text.contains("{rem}"))
                assertFalse("Literal {total} leaked for lang=$lang", text.contains("{total}"))
                assertTrue("Currency symbol missing for lang=$lang", text.contains("MAD"))
            }
        }
    }

    @Test
    fun `SellefRepaymentMath enforces exact Long centimes bounds, 50 DH slider snapping, and quick chips`() {
        val rem = 280_000L // 2 800 DH

        // Parsing
        assertEquals(0L, SellefRepaymentMath.parseInputToCentimes(""))
        assertEquals(35_000L, SellefRepaymentMath.parseInputToCentimes("350"))
        assertEquals(35_050L, SellefRepaymentMath.parseInputToCentimes("350,50"))
        assertEquals(35_050L, SellefRepaymentMath.parseInputToCentimes("350.5"))
        assertNull(SellefRepaymentMath.parseInputToCentimes("-100"))

        // Quick chips (25%, 50%, 100%)
        assertEquals(70_000L, SellefRepaymentMath.quickChipCentimes(25, rem))
        assertEquals(140_000L, SellefRepaymentMath.quickChipCentimes(50, rem))
        assertEquals(280_000L, SellefRepaymentMath.quickChipCentimes(100, rem))

        // Slider snapping (50 DH = 5 000 centimes)
        assertEquals(5_000L, SellefRepaymentMath.resolveSliderStepCentimes(rem))
        assertEquals(0L, SellefRepaymentMath.snapSliderValueToCentimes(0f, rem))
        assertEquals(70_000L, SellefRepaymentMath.snapSliderValueToCentimes(71_200f, rem))
        assertEquals(75_000L, SellefRepaymentMath.snapSliderValueToCentimes(73_000f, rem))
        assertEquals(rem, SellefRepaymentMath.snapSliderValueToCentimes(rem.toFloat(), rem))

        // Non-multiple of 50 DH still snaps cleanly to full remaining at top bound
        val nonMultipleRem = 282_500L // 2 825 DH
        assertEquals(nonMultipleRem, SellefRepaymentMath.snapSliderValueToCentimes(281_000f, nonMultipleRem))

        // Validation bounds
        assertFalse(SellefRepaymentMath.isPaymentValid(null, rem))
        assertFalse(SellefRepaymentMath.isPaymentValid(0L, rem))
        assertFalse(SellefRepaymentMath.isPaymentValid(-100L, rem))
        assertFalse(SellefRepaymentMath.isPaymentValid(rem + 1L, rem))
        assertTrue(SellefRepaymentMath.isPaymentValid(1L, rem))
        assertTrue(SellefRepaymentMath.isPaymentValid(rem, rem))
    }

    @Test
    fun `Plan Sellef section renders clean currency without placeholder and opens custom repayment sheet`() {
        val debt = sampleBorrowedDebt()
        val state = DashboardState(
            profile = UserProfile(language = "fr", isDarkTheme = true, baseBudget = Money.fromDh(6000)),
            debts = listOf(debt)
        )
        var partialPaid: Money? = null
        var settledDebtId: String? = null

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                BudgetAndDaretScreen(
                    state = state,
                    strings = Translations.forLang("fr"),
                    moreFeaturesEnabled = true,
                    onOpenCustomizeEnvelopes = {},
                    onPayDaretRound = {},
                    onOpenNewDaret = {},
                    onSettleDebt = { settledDebtId = it.id },
                    onOpenNewDebt = {},
                    onContributeGoal = {},
                    onOpenNewGoal = {},
                    onOpenNewBill = {},
                    onPayBill = {},
                    onDeleteItem = {},
                    onPartialRepayDebt = { _, amt -> partialPaid = amt }
                )
            }
        }

        // Expand Sellef accordion in Plan and scroll LazyColumn so expanded debt card is fully visible
        composeRule.onNodeWithTag("budget_screen").performScrollToNode(hasTestTag("accordion_plan_sellef"))
        composeRule.onNodeWithTag("accordion_plan_sellef").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("budget_screen").performTouchInput { swipeUp() }
        composeRule.waitForIdle()

        // Verify fixed status string (no literal {cur})
        composeRule.onNodeWithText("Reste à rembourser 2 800 DH (sur 2 800 DH)").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("{cur}", substring = true).fetchSemanticsNodes().isEmpty()
        )

        // Quick buttons +50, +100, +200, Autre, and Régler are present
        composeRule.onNodeWithTag("btn_sellef_partial_debt_1_50").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sellef_partial_debt_1_100").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sellef_partial_debt_1_200").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sellef_custom_debt_1").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Sheet opens with confirm disabled at 0 DH
        composeRule.onNodeWithTag("sellef_custom_repay_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sellef_repay_confirm_button").performScrollTo().assertIsNotEnabled()

        // Entering an amount above remaining (3000 > 2800) shows error and disables confirm
        composeRule.onNodeWithTag("sellef_repay_amount_input").performScrollTo().performTextInput("3000")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sellef_repay_error_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("sellef_repay_confirm_button").performScrollTo().assertIsNotEnabled()

        // Tapping 25% chip updates preview and enables confirm for 700 DH
        composeRule.onNodeWithTag("sellef_repay_chip_25").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reste après ce paiement : 2 100 DH").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Confirmer le paiement (700 DH)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sellef_repay_confirm_button").performScrollTo().assertIsEnabled()

        // Entering exact custom centimes (350.50) and confirming invokes onPartialRepayDebt
        composeRule.onNodeWithTag("sellef_repay_amount_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("sellef_repay_amount_input").performScrollTo().performTextInput("350.50")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sellef_repay_confirm_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(Money.fromCentimes(35_050L), partialPaid)
        assertNull(settledDebtId)
    }

    @Test
    fun `SellefCustomRepaymentBottomSheet Tout regler chip settles full remaining balance`() {
        val debt = sampleBorrowedDebt(totalDh = 2800L, paidDh = 800L) // 2 000 DH remaining
        var confirmedMoney: Money? = null

        composeRule.setContent {
            MasroufiTheme(darkTheme = true) {
                SellefCustomRepaymentBottomSheet(
                    debt = debt,
                    currencySymbol = "DH",
                    lang = "fr",
                    strings = Translations.forLang("fr"),
                    isDarkTheme = true,
                    initialAmount = Money.ZERO,
                    onDismiss = {},
                    onConfirmPayment = { confirmedMoney = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sellef_repay_chip_50").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reste après ce paiement : 1 000 DH").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("sellef_repay_chip_100").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reste après ce paiement : 0 DH").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sellef_repay_settled_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Confirmer le paiement (2 000 DH)").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("sellef_repay_confirm_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(Money.fromDh(2000), confirmedMoney)
    }
}
