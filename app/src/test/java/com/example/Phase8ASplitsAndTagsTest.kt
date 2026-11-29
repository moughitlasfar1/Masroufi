package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccountItem
import com.example.data.BackupV3Codec
import com.example.data.EnvelopeConfig
import com.example.data.LOCAL_DEVICE_USER_ID
import com.example.data.TransactionItem
import com.example.data.UserProfile
import com.example.data.local.MasroufiDatabase
import com.example.data.local.NoOpRemoteMirror
import com.example.data.local.RoomMasroufiRepository
import com.example.domain.FinancialInsightsEngine
import com.example.domain.FtsQuerySanitizer
import com.example.domain.NetWorthCalculator
import com.example.domain.PayCycleEngine
import com.example.domain.SplitTransactionValidator
import com.example.domain.SplitValidationResult
import com.example.domain.TagItem
import com.example.domain.TagNormalizer
import com.example.domain.TransactionSearchCriteria
import com.example.domain.TransactionSplitItem
import com.example.ui.DashboardState
import com.masroufi.core.Money
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 8A — Split Transactions & Custom Tags Unit, Repository, Engine, Backup v3 & Adoption Suite.
 *
 * Strictly non-UI (no ComposeTestRule).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase8ASplitsAndTagsTest {

    private lateinit var db: MasroufiDatabase
    private lateinit var repo: RoomMasroufiRepository
    private val userId = "u_phase8a"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MasroufiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = RoomMasroufiRepository(
            dao = db.masroufiDao(),
            remoteMirror = NoOpRemoteMirror,
            userIdProvider = { userId }
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `SplitTransactionValidator enforces exact Long centimes sum and non-transfer invariants`() {
        // Exact sum valid for expense & income
        assertTrue(
            SplitTransactionValidator.validateCentimes(
                txType = "expense",
                parentAmountCentimes = 20_050L,
                splitAmountsCentimes = listOf(12_025L, 8_025L)
            ).isValid
        )
        assertTrue(
            SplitTransactionValidator.validateCentimes(
                txType = "income",
                parentAmountCentimes = 500_000L,
                splitAmountsCentimes = listOf(400_000L, 100_000L)
            ).isValid
        )

        // Divergence by even 1 centime is rejected
        val mismatch = SplitTransactionValidator.validateCentimes(
            txType = "expense",
            parentAmountCentimes = 20_050L,
            splitAmountsCentimes = listOf(12_025L, 8_024L)
        )
        assertTrue(mismatch is SplitValidationResult.SumMismatch)
        assertEquals(1L, (mismatch as SplitValidationResult.SumMismatch).deltaCentimes)

        // Single split rejected
        assertEquals(
            SplitValidationResult.MinimumTwoSplitsRequired,
            SplitTransactionValidator.validateCentimes("expense", 10_000L, listOf(10_000L))
        )

        // Zero or negative split rejected
        assertEquals(
            SplitValidationResult.NonPositiveSplitAmount,
            SplitTransactionValidator.validateCentimes("expense", 10_000L, listOf(10_000L, 0L))
        )

        // Transfers strictly rejected when splits present
        listOf("transfer", "transfer_out", "transfer_in").forEach { transferType ->
            assertEquals(
                SplitValidationResult.TransfersNotAllowed,
                SplitTransactionValidator.validateCentimes(transferType, 10_000L, listOf(5_000L, 5_000L))
            )
        }

        // Converting existing split tx to transfer blocked without explicit clearing flag
        assertEquals(
            SplitValidationResult.CannotConvertSplitToTransferWithoutClearing,
            SplitTransactionValidator.validateCentimes(
                txType = "transfer",
                parentAmountCentimes = 10_000L,
                splitAmountsCentimes = emptyList(),
                existingHadSplits = true,
                explicitlyClearSplitsForTransfer = false
            )
        )
        assertTrue(
            SplitTransactionValidator.validateCentimes(
                txType = "transfer",
                parentAmountCentimes = 10_000L,
                splitAmountsCentimes = emptyList(),
                existingHadSplits = true,
                explicitlyClearSplitsForTransfer = true
            ).isValid
        )
    }

    @Test
    fun `TagNormalizer strips leading hashes collapses whitespace and handles FR AR Darija EN`() {
        assertEquals("Café Matin", TagNormalizer.normalizeDisplayName("  ###  Café   Matin  "))
        assertEquals("café matin", TagNormalizer.normalizeKey("### Café   Matin"))

        assertEquals("سفر الدار البيضاء", TagNormalizer.normalizeDisplayName("##سفر   الدار   البيضاء"))
        assertEquals("سفر الدار البيضاء", TagNormalizer.normalizeKey("##سفر   الدار   البيضاء"))

        assertEquals("الدار", TagNormalizer.normalizeDisplayName("#الدار"))
        assertEquals("Work-Trip", TagNormalizer.normalizeDisplayName("  #Work-Trip "))
        assertEquals("work-trip", TagNormalizer.normalizeKey("  #Work-Trip "))

        assertFalse(TagNormalizer.isValidTagName("  ###  "))

        // FtsQuerySanitizer strips leading # so searching '#voyage' matches FTS4 'voyage'
        assertEquals("voyage*", FtsQuerySanitizer.buildFtsMatchExpression("#voyage"))
        assertEquals("سفر*", FtsQuerySanitizer.buildFtsMatchExpression("##سفر"))
    }

    @Test
    fun `split transactions allocate exact centimes per envelope with zero double-counting in PayCycle Insights and NetWorth`() {
        val envelopes = listOf(
            EnvelopeConfig(id = "e1", key = "alimentation", nameFr = "Alimentation", nameAr = "بقالة", nameDarija = "تقدية", nameEn = "Groceries", percentage = 40.0),
            EnvelopeConfig(id = "e2", key = "sante", nameFr = "Santé", nameAr = "صحة", nameDarija = "صحة", nameEn = "Health", percentage = 20.0),
            EnvelopeConfig(id = "e3", key = "transport", nameFr = "Transport", nameAr = "نقل", nameDarija = "طونسبور", nameEn = "Transport", percentage = 20.0)
        )
        val accounts = listOf(
            AccountItem(id = "acc_cash", name = "Cash", kind = "cash", initialBalance = Money.fromCentimes(100_000L))
        )
        val splitTx = TransactionItem(
            id = "tx_marjane",
            userId = userId,
            type = "expense",
            amount = Money.fromCentimes(35_050L), // 350.50 DH total
            category = "Alimentation",
            envelopeKey = "alimentation",
            accountId = "acc_cash",
            desc = "Marjane",
            isoDate = "2026-08-10",
            splits = listOf(
                TransactionSplitItem(
                    id = "sp_1",
                    transactionId = "tx_marjane",
                    envelopeKey = "alimentation",
                    category = "Alimentation",
                    amount = Money.fromCentimes(25_025L),
                    sortOrder = 0
                ),
                TransactionSplitItem(
                    id = "sp_2",
                    transactionId = "tx_marjane",
                    envelopeKey = "sante",
                    category = "Santé",
                    amount = Money.fromCentimes(10_025L),
                    sortOrder = 1
                )
            )
        )
        val normalTx = TransactionItem(
            id = "tx_taxi",
            userId = userId,
            type = "expense",
            amount = Money.fromCentimes(5_000L),
            category = "Transport",
            envelopeKey = "transport",
            accountId = "acc_cash",
            desc = "Petit Taxi",
            isoDate = "2026-08-11"
        )
        val txs = listOf(splitTx, normalTx)

        val currentWin = PayCycleEngine.computeCycleWindow(payCycleDay = 1, monthOffset = 0, nowIso = "2026-08-15")
        val prevWin = PayCycleEngine.computeCycleWindow(payCycleDay = 1, monthOffset = -1, nowIso = "2026-08-15")

        // 1. PayCycleEngine.computeEnvelopes: Alimentation = 250.25 DH, Santé = 100.25 DH, Transport = 50.00 DH
        val envStatuses = PayCycleEngine.computeEnvelopes(
            envelopes = envelopes,
            baseBudget = Money.fromCentimes(500_000L),
            rolloverEnabled = false,
            currentWindow = currentWin,
            previousWindow = prevWin,
            allTransactions = txs
        ).associateBy { it.config.key }
        assertEquals(25_025L, envStatuses["alimentation"]!!.spent.centimes)
        assertEquals(10_025L, envStatuses["sante"]!!.spent.centimes)
        assertEquals(5_000L, envStatuses["transport"]!!.spent.centimes)
        // Total across envelopes equals exact parent sum (zero double-counting!)
        assertEquals(40_050L, envStatuses.values.sumOf { it.spent.centimes })

        // 2. NetWorthCalculator uses parent transaction amount ONCE
        val nw = NetWorthCalculator.compute(accounts, txs, emptyList(), emptyList())
        assertEquals(59_950L, nw.totalLiquidAssets.centimes) // 100_000 - 35_050 - 5_000

        // 3. FinancialInsightsEngine splits category totals accurately with zero double-counting
        val prevTx = TransactionItem(
            id = "tx_prev_alim",
            userId = userId,
            type = "expense",
            amount = Money.fromCentimes(20_000L),
            category = "Alimentation",
            envelopeKey = "alimentation",
            accountId = "acc_cash",
            desc = "Carrefour",
            isoDate = "2026-07-10"
        )
        val insights = FinancialInsightsEngine.compute(
            transactions = txs + prevTx,
            envelopes = envelopes,
            payCycleDay = 1,
            todayIso = "2026-08-15"
        )
        assertEquals(40_050L, insights.currentCycleExpenseTotal.centimes)
        val alimTrend = insights.categoryTrends.first { it.envelopeKey == "alimentation" }
        val santeTrend = insights.categoryTrends.first { it.envelopeKey == "sante" }
        assertEquals(25_025L, alimTrend.currentCycleSpent.centimes)
        assertEquals(10_025L, santeTrend.currentCycleSpent.centimes)
    }

    @Test
    fun `repository persists splits tags FTS4 search tag rename delete and blocks invalid split mutations`() = runBlocking {
        val travelTag = repo.upsertTag(TagItem(name = "  #Voyage  Casa ", colorHex = "#3B82F6"), userId = userId)
        assertEquals("Voyage Casa", travelTag.name)
        assertEquals("voyage casa", travelTag.normalizedName)

        // Case-insensitive duplicate returns existing tag
        val sameTag = repo.upsertTag(TagItem(name = "VOYAGE CASA", colorHex = "#10B981"), userId = userId)
        assertEquals(travelTag.id, sameTag.id)

        val workTag = repo.upsertTag(TagItem(name = "#Travail", colorHex = "#10B981"), userId = userId)

        val splitTx = TransactionItem(
            id = "tx_split_1",
            userId = userId,
            type = "expense",
            amount = Money.fromCentimes(30_000L),
            category = "Alimentation",
            envelopeKey = "alimentation",
            accountId = "acc_cash",
            desc = "Courses Marjane",
            isoDate = "2026-08-12"
        )
        val splits = listOf(
            TransactionSplitItem(
                id = "sp_a",
                transactionId = "tx_split_1",
                envelopeKey = "alimentation",
                category = "Alimentation",
                amount = Money.fromCentimes(20_000L),
                note = "Épicerie",
                sortOrder = 0
            ),
            TransactionSplitItem(
                id = "sp_b",
                transactionId = "tx_split_1",
                envelopeKey = "maison",
                category = "Maison",
                amount = Money.fromCentimes(10_000L),
                note = "Produits ménagers",
                sortOrder = 1
            )
        )

        repo.upsertTransactionWithSplitsAndTags(
            tx = splitTx,
            splits = splits,
            tags = listOf(travelTag, workTag),
            userId = userId
        )

        // Hydrated observation contains both splits and tags
        val observed = repo.observeTransactions(userId).first()
        assertEquals(1, observed.size)
        assertEquals(2, observed.first().splits.size)
        assertEquals(2, observed.first().tags.size)

        // Search by split envelope key 'maison' finds the split transaction even though parent envelopeKey is 'alimentation'
        val maisonHits = repo.searchTransactions(
            criteria = TransactionSearchCriteria(envelopeKey = "maison"),
            userId = userId
        )
        assertEquals(listOf("tx_split_1"), maisonHits.map { it.id })

        // Search by '#voyage' via FTS4 matches tagsText
        val ftsTagHits = repo.searchTransactions(
            criteria = TransactionSearchCriteria(query = "#voyage"),
            userId = userId
        )
        assertEquals(listOf("tx_split_1"), ftsTagHits.map { it.id })

        // Filter by tagId
        val byTagId = repo.searchTransactions(
            criteria = TransactionSearchCriteria(tagId = workTag.id),
            userId = userId
        )
        assertEquals(listOf("tx_split_1"), byTagId.map { it.id })

        // Safeguard #3: editing parent amount without updating splits fails atomically
        try {
            repo.upsertTransactionWithSplitsAndTags(
                tx = splitTx.copy(amount = Money.fromCentimes(35_000L)),
                splits = splits,
                tags = listOf(travelTag),
                userId = userId
            )
            fail("Expected IllegalArgumentException when parent amount diverges from splits sum")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        // Safeguard #3: converting split tx to transfer without explicitlyClearSplitsForTransfer = true fails
        try {
            repo.upsertTransactionWithSplitsAndTags(
                tx = splitTx.copy(type = "transfer", toAccountId = "acc_bank"),
                splits = emptyList(),
                tags = listOf(travelTag),
                explicitlyClearSplitsForTransfer = false,
                userId = userId
            )
            fail("Expected IllegalArgumentException when converting split tx to transfer without explicit clear")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        // Global tag rename re-syncs tagsText & FTS4 immediately
        repo.renameOrUpdateTag(tagId = travelTag.id, newName = "#Vacances Été", newColorHex = "#F59E0B", userId = userId)
        assertTrue(
            repo.searchTransactions(TransactionSearchCriteria(query = "voyage"), userId).isEmpty()
        )
        assertEquals(
            listOf("tx_split_1"),
            repo.searchTransactions(TransactionSearchCriteria(query = "#vacances"), userId).map { it.id }
        )

        // Global tag delete detaches links & re-syncs FTS4 immediately
        repo.deleteTag(tagId = travelTag.id, userId = userId)
        assertTrue(
            repo.searchTransactions(TransactionSearchCriteria(query = "vacances"), userId).isEmpty()
        )
        assertEquals(
            listOf("tx_split_1"),
            repo.searchTransactions(TransactionSearchCriteria(query = "travail"), userId).map { it.id }
        )
    }

    @Test
    fun `Backup v3 round-trips splits and tags and atomic legacy restore leaves zero orphans`() = runBlocking {
        val tagA = TagItem(id = "tag_1", userId = userId, name = "Ramadan", normalizedName = "ramadan", colorHex = "#10B981")
        val splitTx = TransactionItem(
            id = "tx_b3_1",
            userId = userId,
            type = "expense",
            amount = Money.fromCentimes(40_000L),
            category = "Alimentation",
            envelopeKey = "alimentation",
            accountId = "acc_cash",
            desc = "Courses",
            isoDate = "2026-08-15",
            splits = listOf(
                TransactionSplitItem(id = "sp_b1", transactionId = "tx_b3_1", envelopeKey = "alimentation", category = "Alimentation", amount = Money.fromCentimes(25_000L), sortOrder = 0),
                TransactionSplitItem(id = "sp_b2", transactionId = "tx_b3_1", envelopeKey = "cadeaux", category = "Cadeaux", amount = Money.fromCentimes(15_000L), sortOrder = 1)
            ),
            tags = listOf(tagA)
        )
        val state = DashboardState(
            profile = UserProfile(baseBudget = Money.fromCentimes(700_000L), payCycleDay = 1, language = "fr"),
            allTransactions = listOf(splitTx),
            tags = listOf(tagA)
        )

        val encoded = BackupV3Codec.encodeV3Backup(state = state)
        val decoded = BackupV3Codec.decodeV3Backup(
            obj = JSONObject(encoded),
            currentUserId = userId,
            fallbackProfile = state.profile
        )

        assertEquals(1, decoded.tags.size)
        assertEquals("ramadan", decoded.tags.first().normalizedName)
        assertEquals(2, decoded.transactionSplits.size)
        assertEquals(1, decoded.transactionTags.size)
        assertEquals(2, decoded.transactions.first().splits.size)
        assertEquals(1, decoded.transactions.first().tags.size)

        // Restore into Room atomically
        repo.restoreFullBackupAtomically(
            profile = decoded.profile,
            customPrefsItem = null,
            accounts = listOf(AccountItem(id = "acc_cash", name = "Cash", kind = "cash", initialBalance = Money.ZERO)),
            envelopes = emptyList(),
            financialItems = emptyList(),
            transactions = decoded.transactions,
            savedCredits = emptyList(),
            loans = emptyList(),
            loanRepayments = emptyList(),
            recurringRules = emptyList(),
            transactionSplits = decoded.transactionSplits,
            tags = decoded.tags,
            transactionTags = decoded.transactionTags,
            userId = userId
        )
        assertEquals(2, db.masroufiDao().getSplitsForUser(userId).size)
        assertEquals(1, db.masroufiDao().getTags(userId).size)
        assertEquals(1, db.masroufiDao().getTransactionTagsForUser(userId).size)

        // Backward-compatibility: strip splits/tags from JSON (simulating pre-8A Backup v3)
        val legacyObj = JSONObject(encoded).apply {
            remove("tags")
            remove("transactionSplits")
            remove("transactionTags")
            val rc = getJSONObject("metadata").getJSONObject("recordCounts")
            rc.remove("tags")
            rc.remove("transactionSplits")
            rc.remove("transactionTags")
        }
        val legacyDecoded = BackupV3Codec.decodeV3Backup(
            obj = legacyObj,
            currentUserId = userId,
            fallbackProfile = state.profile
        )
        assertTrue(legacyDecoded.tags.isEmpty())
        assertTrue(legacyDecoded.transactionSplits.isEmpty())
        assertTrue(legacyDecoded.transactionTags.isEmpty())

        // Restoring pre-8A backup atomically clears ALL existing splits & tags (zero orphans!)
        repo.restoreFullBackupAtomically(
            profile = legacyDecoded.profile,
            customPrefsItem = null,
            accounts = listOf(AccountItem(id = "acc_cash", name = "Cash", kind = "cash", initialBalance = Money.ZERO)),
            envelopes = emptyList(),
            financialItems = emptyList(),
            transactions = legacyDecoded.transactions,
            savedCredits = emptyList(),
            loans = emptyList(),
            loanRepayments = emptyList(),
            recurringRules = emptyList(),
            transactionSplits = legacyDecoded.transactionSplits,
            tags = legacyDecoded.tags,
            transactionTags = legacyDecoded.transactionTags,
            userId = userId
        )
        assertTrue(db.masroufiDao().getSplitsForUser(userId).isEmpty())
        assertTrue(db.masroufiDao().getTags(userId).isEmpty())
        assertTrue(db.masroufiDao().getTransactionTagsForUser(userId).isEmpty())
    }

    @Test
    fun `Local-to-Google adoptLocalDataIntoUser preserves splits and merges colliding normalized tags safely`() = runBlocking {
        val localUid = LOCAL_DEVICE_USER_ID
        val googleUid = "google_uid_42"

        // Target Google user already has a '#voyage' tag
        val googleTag = repo.upsertTag(TagItem(name = "Voyage", colorHex = "#3B82F6"), userId = googleUid)

        // Local device user also has a '#VOYAGE' tag (collision!) plus a unique '#Ramadan' tag and a split tx
        val localVoyage = repo.upsertTag(TagItem(name = "VOYAGE", colorHex = "#EF4444"), userId = localUid)
        val localRamadan = repo.upsertTag(TagItem(name = "Ramadan", colorHex = "#10B981"), userId = localUid)

        val localTx = TransactionItem(
            id = "tx_local_adopt",
            userId = localUid,
            type = "expense",
            amount = Money.fromCentimes(25_000L),
            category = "Transport",
            envelopeKey = "transport",
            accountId = "acc_cash",
            desc = "Train & Snack",
            isoDate = "2026-08-20"
        )
        val localSplits = listOf(
            TransactionSplitItem(id = "sp_loc_1", transactionId = localTx.id, envelopeKey = "transport", category = "Transport", amount = Money.fromCentimes(20_000L), sortOrder = 0),
            TransactionSplitItem(id = "sp_loc_2", transactionId = localTx.id, envelopeKey = "cafe", category = "Café", amount = Money.fromCentimes(5_000L), sortOrder = 1)
        )
        repo.upsertTransactionWithSplitsAndTags(localTx, localSplits, listOf(localVoyage, localRamadan), userId = localUid)

        // Adopt local data into Google user — must NOT throw SQLiteConstraintException
        repo.adoptLocalDataIntoUser(sourceUserId = localUid, targetUserId = googleUid)

        val adoptedTxs = repo.observeTransactions(googleUid).first()
        assertEquals(1, adoptedTxs.size)
        val adoptedTx = adoptedTxs.first()
        assertEquals(2, adoptedTx.splits.size)
        assertEquals(25_000L, adoptedTx.splits.sumOf { it.amount.centimes })
        assertEquals(2, adoptedTx.tags.size)
        // Colliding 'voyage' tag merged cleanly onto googleTag.id
        assertTrue(adoptedTx.tags.any { it.id == googleTag.id && it.normalizedName == "voyage" })
        assertTrue(adoptedTx.tags.any { it.normalizedName == "ramadan" })

        // Local user tables are now empty
        assertTrue(db.masroufiDao().getSplitsForUser(localUid).isEmpty())
        assertTrue(db.masroufiDao().getTags(localUid).isEmpty())
        assertTrue(db.masroufiDao().getTransactionTagsForUser(localUid).isEmpty())

        // FTS4 search works for adopted Google user
        val ftsRes = repo.searchTransactions(TransactionSearchCriteria(query = "#ramadan"), googleUid)
        assertEquals(listOf("tx_local_adopt"), ftsRes.map { it.id })
    }
}
