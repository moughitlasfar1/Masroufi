package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.AccountItem
import com.example.data.EnvelopeConfig
import com.example.data.TransactionItem
import com.example.domain.AccountWithBalance
import com.example.domain.EnvelopeStatus
import com.example.domain.TagItem
import com.example.domain.TransactionSplitItem
import com.example.domain.Translations
import com.example.ui.DashboardState
import com.example.ui.InlineTagSelectorSection
import com.example.ui.SplitTransactionEditorSheet
import com.example.ui.TagManagerBottomSheet
import com.example.ui.TransactionEditorSheet
import com.example.ui.TransactionSplitAndTagsBadgesRow
import com.example.ui.splitAndTagStringsFor
import com.masroufi.core.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 8A — Compose UI Test Suite for Split Transactions & Custom Tags.
 *
 * Strictly isolated from non-UI tests to avoid Robolectric Compose idle contention.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase8ASplitsAndTagsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleEnvelopes() = listOf(
        EnvelopeConfig(id = "e1", key = "alimentation", nameFr = "Alimentation", nameAr = "بقالة", nameDarija = "تقدية", nameEn = "Groceries", percentage = 40.0),
        EnvelopeConfig(id = "e2", key = "transport", nameFr = "Transport", nameAr = "نقل", nameDarija = "طونسبور", nameEn = "Transport", percentage = 30.0),
        EnvelopeConfig(id = "e3", key = "sante", nameFr = "Santé", nameAr = "صحة", nameDarija = "صحة", nameEn = "Health", percentage = 30.0)
    )

    private fun sampleDashboardState(): DashboardState {
        val envs = sampleEnvelopes().map {
            EnvelopeStatus(
                config = it,
                baseAllocated = Money.fromDh(1000),
                rolloverAmount = Money.ZERO,
                totalAvailable = Money.fromDh(1000),
                spent = Money.ZERO,
                remaining = Money.fromDh(1000),
                usagePercent = 0,
                isOver90Percent = false
            )
        }
        val accs = listOf(
            AccountWithBalance(
                account = AccountItem(id = "acc_cash", name = "Cash", kind = "cash", initialBalance = Money.fromDh(1000)),
                currentBalance = Money.fromDh(1000),
                totalIn = Money.ZERO,
                totalOut = Money.ZERO
            ),
            AccountWithBalance(
                account = AccountItem(id = "acc_bank", name = "CIH", kind = "bank", initialBalance = Money.fromDh(5000)),
                currentBalance = Money.fromDh(5000),
                totalIn = Money.ZERO,
                totalOut = Money.ZERO
            )
        )
        return DashboardState(
            envelopes = envs,
            accounts = accs,
            tags = listOf(
                TagItem(id = "t1", name = "Voyage", normalizedName = "voyage", colorHex = "#3B82F6"),
                TagItem(id = "t2", name = "Ramadan", normalizedName = "ramadan", colorHex = "#10B981")
            )
        )
    }

    @Test
    fun `SplitAndTagStrings provides non-blank translations for all 4 languages`() {
        listOf("fr", "ar", "darija", "en").forEach { lang ->
            val s = splitAndTagStringsFor(lang)
            assertTrue(s.splitSectionTitle.isNotBlank())
            assertTrue(s.splitSheetTitle.isNotBlank())
            assertTrue(s.splitExactBalance.isNotBlank())
            assertTrue(s.tagManagerTitle.isNotBlank())
            assertTrue(s.splitBadgeFormat(2).isNotBlank())
        }
    }

    @Test
    fun `SplitTransactionEditorSheet enables save strictly on exact centimes balance`() {
        var appliedSplits: List<TransactionSplitItem>? = null
        composeRule.setContent {
            MaterialTheme {
                SplitTransactionEditorSheet(
                    parentType = "expense",
                    parentTotalAmount = Money.fromCentimes(20_000L), // 200 DH
                    envelopes = sampleEnvelopes(),
                    initialSplits = emptyList(),
                    defaultEnvelopeKey = "alimentation",
                    currencySymbol = "DH",
                    lang = "en",
                    hideAmounts = false,
                    onApplySplits = { appliedSplits = it },
                    onClearSplits = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Default 50/50 split (100 + 100 = 200) is balanced -> Save button enabled
        composeRule.onNodeWithTag("split_balance_status_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("split_save_btn").performScrollTo().assertIsEnabled()

        // Change first row from 100 to 120 -> sum is 220 != 200 -> Save button disabled
        composeRule.onNodeWithTag("split_amount_input_0").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("split_amount_input_0").performTextInput("120")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("split_save_btn").performScrollTo().assertIsNotEnabled()

        // Fix second row to 80 -> 120 + 80 = 200 -> Save button enabled and applies exact centimes
        composeRule.onNodeWithTag("split_amount_input_1").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("split_amount_input_1").performTextInput("80")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("split_save_btn").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(2, appliedSplits?.size)
        assertEquals(12_000L, appliedSplits?.get(0)?.amount?.centimes)
        assertEquals(8_000L, appliedSplits?.get(1)?.amount?.centimes)
    }

    @Test
    fun `TransactionEditorSheet shows split section for expense and hides it for transfer`() {
        val state = sampleDashboardState()
        val strings = Translations.forLang("fr")

        composeRule.setContent {
            MaterialTheme {
                TransactionEditorSheet(
                    existingTx = null,
                    initialType = "expense",
                    state = state,
                    strings = strings,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tx_split_section_card").performScrollTo().assertIsDisplayed()

        // Switch to transfer -> split section must disappear
        composeRule.onNodeWithTag("tx_type_tab_transfer").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tx_split_section_card").assertDoesNotExist()

        // Switch to income -> split section must reappear
        composeRule.onNodeWithTag("tx_type_tab_income").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tx_split_section_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `InlineTagSelectorSection TagManagerBottomSheet and badges row render and create tags`() {
        val tags = listOf(
            TagItem(id = "t1", name = "Voyage", normalizedName = "voyage", colorHex = "#3B82F6"),
            TagItem(id = "t2", name = "Ramadan", normalizedName = "ramadan", colorHex = "#10B981")
        )
        var createdName: String? = null
        val tx = TransactionItem(
            id = "tx_badge_1",
            type = "expense",
            amount = Money.fromCentimes(10_000L),
            splits = listOf(
                TransactionSplitItem(id = "s1", envelopeKey = "alimentation", category = "Alimentation", amount = Money.fromCentimes(6_000L)),
                TransactionSplitItem(id = "s2", envelopeKey = "transport", category = "Transport", amount = Money.fromCentimes(4_000L))
            ),
            tags = tags
        )

        composeRule.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    InlineTagSelectorSection(
                        selectedTags = listOf(tags.first()),
                        availableTags = tags,
                        lang = "fr",
                        onAddTag = {},
                        onRemoveTag = {},
                        onCreateTag = { createdName = it }
                    )
                    TransactionSplitAndTagsBadgesRow(tx = tx, lang = "fr")
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selected_tag_chip_voyage").assertIsDisplayed()
        composeRule.onNodeWithTag("inline_tag_suggestion_ramadan").assertIsDisplayed()
        composeRule.onNodeWithTag("tx_split_badge_tx_badge_1").assertIsDisplayed()
        composeRule.onNodeWithTag("tx_tag_pill_tx_badge_1_voyage").assertIsDisplayed()

        // Typing a new tag with leading '#' shows normalized '+ Créer #Sport' chip
        composeRule.onNodeWithTag("inline_tag_input").performTextInput("##Sport")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inline_tag_create_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("Sport", createdName)
    }

    @Test
    fun `TagManagerBottomSheet lists existing tags and opens create dialog`() {
        val tags = listOf(
            TagItem(id = "t1", name = "Voyage", normalizedName = "voyage", colorHex = "#3B82F6")
        )
        var createdTag: Pair<String, String>? = null

        composeRule.setContent {
            MaterialTheme {
                TagManagerBottomSheet(
                    tags = tags,
                    allTransactions = emptyList(),
                    lang = "en",
                    onCreateTag = { name, color -> createdTag = name to color },
                    onRenameOrUpdateTag = { _, _, _ -> },
                    onDeleteTag = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_manager_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("tag_manager_row_voyage").assertIsDisplayed()

        composeRule.onNodeWithTag("tag_manager_new_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_name_input").performTextInput("#Maison")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tag_dialog_save_btn").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("Maison", createdTag?.first)
    }
}
