package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.MasroufiDatabase
import com.example.data.local.TransactionEntity
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 8A — Room v5 -> v6 Migration, FTS4 Sync Trigger & Schema Invariant Suite.
 *
 * Strictly non-UI (no ComposeTestRule).
 *
 * Proves:
 * 1. Exported `1.json` through `5.json` remain strictly untouched with original identity hashes,
 *    and exported `6.json` exists with version 6, `transactions.tagsText`, `transaction_splits`,
 *    `tags`, `transaction_tags`, and `transactions_fts` containing `tagsText`.
 * 2. `MIGRATION_5_6` passes Room's strict [MigrationTestHelper.runMigrationsAndValidate] schema
 *    verification against `6.json`.
 * 3. All 4 Room FTS4 triggers (`BEFORE_UPDATE`, `BEFORE_DELETE`, `AFTER_UPDATE`, `AFTER_INSERT`)
 *    are recreated and keep `transactions_fts` synchronized for `tagsText` on INSERT/UPDATE/DELETE,
 *    while pre-existing v5 transactions remain immediately searchable after `rebuild`.
 * 4. Unique index on `tags(userId, normalizedName)` is enforced at the SQLite level.
 * 5. Full chained migration `v1 -> v2 -> v3 -> v4 -> v5 -> v6` runs losslessly end-to-end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase8ARoomMigrationV5ToV6Test {

    companion object {
        private const val TEST_DB_V5_TO_V6 = "masroufi_phase8a_migration_v5_to_v6.db"
        private const val TEST_DB_V1_TO_V6 = "masroufi_phase8a_migration_v1_to_v6.db"
        private const val EXPECTED_V1_IDENTITY_HASH = "12cd7d38ab31023e13e7ae593835755f"
        private const val EXPECTED_V2_IDENTITY_HASH = "46d6a2ffc551b71dbbba24bc06d32273"
        private const val EXPECTED_V3_IDENTITY_HASH = "9f8ad30ea004fbd41ccae235dbfd8453"
        private const val EXPECTED_V4_IDENTITY_HASH = "5c045651a12025bfdcee03512f986bd8"
        private const val EXPECTED_V5_IDENTITY_HASH = "6151b56ad245398f36409ba5d91f2001"
    }

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MasroufiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun `schema assets 1_json through 5_json are untouched and 6_json exports splits tags and updated FTS4`() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val v1Json = assets.open("com.example.data.local.MasroufiDatabase/1.json").bufferedReader().use { it.readText() }
        val v2Json = assets.open("com.example.data.local.MasroufiDatabase/2.json").bufferedReader().use { it.readText() }
        val v3Json = assets.open("com.example.data.local.MasroufiDatabase/3.json").bufferedReader().use { it.readText() }
        val v4Json = assets.open("com.example.data.local.MasroufiDatabase/4.json").bufferedReader().use { it.readText() }
        val v5Json = assets.open("com.example.data.local.MasroufiDatabase/5.json").bufferedReader().use { it.readText() }
        val v6Json = assets.open("com.example.data.local.MasroufiDatabase/6.json").bufferedReader().use { it.readText() }

        val v1Db = JSONObject(v1Json).getJSONObject("database")
        val v2Db = JSONObject(v2Json).getJSONObject("database")
        val v3Db = JSONObject(v3Json).getJSONObject("database")
        val v4Db = JSONObject(v4Json).getJSONObject("database")
        val v5Db = JSONObject(v5Json).getJSONObject("database")
        val v6Db = JSONObject(v6Json).getJSONObject("database")

        assertEquals(1, v1Db.getInt("version"))
        assertEquals(EXPECTED_V1_IDENTITY_HASH, v1Db.getString("identityHash"))
        assertEquals(2, v2Db.getInt("version"))
        assertEquals(EXPECTED_V2_IDENTITY_HASH, v2Db.getString("identityHash"))
        assertEquals(3, v3Db.getInt("version"))
        assertEquals(EXPECTED_V3_IDENTITY_HASH, v3Db.getString("identityHash"))
        assertEquals(4, v4Db.getInt("version"))
        assertEquals(EXPECTED_V4_IDENTITY_HASH, v4Db.getString("identityHash"))
        assertEquals(5, v5Db.getInt("version"))
        assertEquals(EXPECTED_V5_IDENTITY_HASH, v5Db.getString("identityHash"))
        assertEquals(6, v6Db.getInt("version"))
        assertTrue(v6Db.getString("identityHash").isNotBlank())

        val v6Entities = v6Db.getJSONArray("entities")
        val tableNames = (0 until v6Entities.length()).map {
            v6Entities.getJSONObject(it).getString("tableName")
        }.toSet()
        assertTrue("Expected transaction_splits in 6.json", "transaction_splits" in tableNames)
        assertTrue("Expected tags in 6.json", "tags" in tableNames)
        assertTrue("Expected transaction_tags in 6.json", "transaction_tags" in tableNames)
        assertTrue("Expected transactions_fts in 6.json", "transactions_fts" in tableNames)

        val ftsEntity = (0 until v6Entities.length())
            .map { v6Entities.getJSONObject(it) }
            .first { it.getString("tableName") == "transactions_fts" }
        assertTrue(
            "Expected transactions_fts createSql to include tagsText",
            ftsEntity.getString("createSql").contains("`tagsText`")
        )
    }

    @Test
    fun `migrate v5 to v6 recreates all 4 FTS4 triggers rebuilds index and enforces unique tags`() {
        helper.createDatabase(TEST_DB_V5_TO_V6, 5).use { db ->
            db.execSQL(
                """
                INSERT INTO user_profiles (
                    userId, baseBudgetCentimes, payCycleDay, rolloverEnabled, language, isDarkTheme,
                    seeded, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('u_v6', 750000, 1, 1, 'fr', 0, 1, 1000, 1000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO accounts (
                    id, userId, name, kind, currency, initialBalanceCentimes, colorHex,
                    isArchived, sortOrder, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('acc_cash', 'u_v6', 'Cash', 'cash', 'MAD', 500000, '#10B981', 0, 0, 1000, 1000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO transactions (
                    id, userId, type, amountCentimes, category, envelopeKey, accountId, toAccountId,
                    transferGroupId, loanId, recurringOccurrenceKey, `desc`, isoDate, hourOfDay, createdAtEpochMs, updatedAtEpochMs
                ) VALUES
                    ('tx_pre_fr', 'u_v6', 'expense', 3200, 'Café', 'cafe', 'acc_cash', '', NULL, NULL, NULL, 'Café Atlas', '2026-08-01', 9, 2001, 2001),
                    ('tx_pre_ar', 'u_v6', 'expense', 25000, 'تسوق', 'alimentation', 'acc_cash', '', NULL, NULL, NULL, 'سوق الأحد', '2026-08-02', 11, 2002, 2002)
                """.trimIndent()
            )
            db.execSQL("INSERT INTO `transactions_fts`(`transactions_fts`) VALUES('rebuild')")
        }

        val migratedDb = helper.runMigrationsAndValidate(
            TEST_DB_V5_TO_V6,
            6,
            true,
            MasroufiDatabase.MIGRATION_5_6
        )

        migratedDb.use { db ->
            // Verify all 4 FTS4 triggers exist in sqlite_master
            val triggers = mutableSetOf<String>()
            db.query("SELECT name FROM sqlite_master WHERE type = 'trigger'").use { c ->
                while (c.moveToNext()) triggers += c.getString(0)
            }
            val expectedTriggers = setOf(
                "room_fts_content_sync_transactions_fts_BEFORE_UPDATE",
                "room_fts_content_sync_transactions_fts_BEFORE_DELETE",
                "room_fts_content_sync_transactions_fts_AFTER_UPDATE",
                "room_fts_content_sync_transactions_fts_AFTER_INSERT"
            )
            assertTrue("Missing FTS4 triggers: ${expectedTriggers - triggers}", triggers.containsAll(expectedTriggers))

            // Verify unique index on tags(userId, normalizedName)
            db.execSQL(
                """
                INSERT INTO tags (id, userId, name, normalizedName, colorHex, createdAtEpochMs, updatedAtEpochMs)
                VALUES ('t1', 'u_v6', 'Voyage', 'voyage', '#3B82F6', 1000, 1000)
                """.trimIndent()
            )
            try {
                db.execSQL(
                    """
                    INSERT INTO tags (id, userId, name, normalizedName, colorHex, createdAtEpochMs, updatedAtEpochMs)
                    VALUES ('t2', 'u_v6', 'VOYAGE', 'voyage', '#10B981', 1001, 1001)
                    """.trimIndent()
                )
                fail("Expected SQLiteConstraintException for duplicate (userId, normalizedName)")
            } catch (_: SQLiteConstraintException) {
                // Expected
            }
            db.execSQL("DELETE FROM tags WHERE id = 't1'")
        }

        // Open through Room DAO at v6 and verify FTS4 search on pre-existing rows + tagsText sync triggers
        val context = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.databaseBuilder(context, MasroufiDatabase::class.java, TEST_DB_V5_TO_V6)
            .addMigrations(
                MasroufiDatabase.MIGRATION_1_2,
                MasroufiDatabase.MIGRATION_2_3,
                MasroufiDatabase.MIGRATION_3_4,
                MasroufiDatabase.MIGRATION_4_5,
                MasroufiDatabase.MIGRATION_5_6,
                MasroufiDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val dao = roomDb.masroufiDao()

                // Pre-existing v5 rows remain immediately searchable via FTS4
                val preFr = dao.searchTransactionsWithFts("u_v6", "atlas*", null, null, null, null, null, null, null, null, false)
                assertEquals(listOf("tx_pre_fr"), preFr.map { it.id })
                val preAr = dao.searchTransactionsWithFts("u_v6", "الأحد*", null, null, null, null, null, null, null, null, false)
                assertEquals(listOf("tx_pre_ar"), preAr.map { it.id })

                // INSERT with tagsText triggers AFTER_INSERT
                dao.upsertTransaction(
                    TransactionEntity(
                        id = "tx_tagged",
                        userId = "u_v6",
                        type = "expense",
                        amountCentimes = 15_000L,
                        category = "Transport",
                        envelopeKey = "transport",
                        accountId = "acc_cash",
                        desc = "Billet TGV",
                        tagsText = "Marrakech voyage",
                        isoDate = "2026-08-03",
                        hourOfDay = 15,
                        createdAtEpochMs = 3000L,
                        updatedAtEpochMs = 3000L
                    )
                )
                assertEquals(
                    listOf("tx_tagged"),
                    dao.searchTransactionsWithFts("u_v6", "marrakech*", null, null, null, null, null, null, null, null, false).map { it.id }
                )

                // UPDATE tagsText triggers BEFORE_UPDATE + AFTER_UPDATE
                dao.upsertTransaction(
                    TransactionEntity(
                        id = "tx_tagged",
                        userId = "u_v6",
                        type = "expense",
                        amountCentimes = 15_000L,
                        category = "Transport",
                        envelopeKey = "transport",
                        accountId = "acc_cash",
                        desc = "Billet TGV",
                        tagsText = "Tanger pro",
                        isoDate = "2026-08-03",
                        hourOfDay = 15,
                        createdAtEpochMs = 3000L,
                        updatedAtEpochMs = 3001L
                    )
                )
                assertTrue(
                    dao.searchTransactionsWithFts("u_v6", "marrakech*", null, null, null, null, null, null, null, null, false).isEmpty()
                )
                assertEquals(
                    listOf("tx_tagged"),
                    dao.searchTransactionsWithFts("u_v6", "tanger*", null, null, null, null, null, null, null, null, false).map { it.id }
                )

                // DELETE triggers BEFORE_DELETE
                dao.deleteTransaction("u_v6", "tx_tagged")
                assertTrue(
                    dao.searchTransactionsWithFts("u_v6", "tanger*", null, null, null, null, null, null, null, null, false).isEmpty()
                )
            }
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `chained migration v1 to v6 preserves data losslessly and enables tagsText FTS4`() {
        helper.createDatabase(TEST_DB_V1_TO_V6, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO user_profiles (
                    userId, baseBudget, payCycleDay, rolloverEnabled, language, isDarkTheme,
                    seeded, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('u_chain6', 8800.75, 1, 1, 'fr', 0, 1, 1000, 1000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO transactions (
                    id, userId, type, amount, category, envelopeKey, accountId, toAccountId,
                    `desc`, isoDate, hourOfDay, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('tx_c6', 'u_chain6', 'expense', 240.50, 'Santé', 'sante', '', '', 'Pharmacie Principale', '2026-08-05', 10, 2000, 2000)
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(
            TEST_DB_V1_TO_V6,
            6,
            true,
            MasroufiDatabase.MIGRATION_1_2,
            MasroufiDatabase.MIGRATION_2_3,
            MasroufiDatabase.MIGRATION_3_4,
            MasroufiDatabase.MIGRATION_4_5,
            MasroufiDatabase.MIGRATION_5_6
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.databaseBuilder(context, MasroufiDatabase::class.java, TEST_DB_V1_TO_V6)
            .addMigrations(
                MasroufiDatabase.MIGRATION_1_2,
                MasroufiDatabase.MIGRATION_2_3,
                MasroufiDatabase.MIGRATION_3_4,
                MasroufiDatabase.MIGRATION_4_5,
                MasroufiDatabase.MIGRATION_5_6,
                MasroufiDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val dao = roomDb.masroufiDao()
                assertEquals(880_075L, dao.getProfile("u_chain6")!!.baseBudgetCentimes)
                val tx = dao.getTransactionById("u_chain6", "tx_c6")!!
                assertEquals(24_050L, tx.amountCentimes)
                assertEquals("", tx.tagsText)

                val hits = dao.searchTransactionsWithFts("u_chain6", "pharmacie*", null, null, null, null, null, null, null, null, false)
                assertEquals(listOf("tx_c6"), hits.map { it.id })
            }
        } finally {
            roomDb.close()
        }
    }
}
