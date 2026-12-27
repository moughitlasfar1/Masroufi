package com.example

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.BackupV3Codec
import com.example.data.FinancialItem
import com.example.data.UserProfile
import com.example.data.local.FinancialItemEntity
import com.example.data.local.MasroufiDatabase
import com.example.data.local.MasroufiEntityMappers.toDomain
import com.example.domain.DailyFixedChargeCalculator
import com.example.domain.FixedChargeFrequency
import com.example.ui.DashboardState
import com.masroufi.core.Money
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Room v6 -> v7 Migration & Schema Invariant Suite (Daily Fixed Charges).
 *
 * Strictly non-UI (no ComposeTestRule).
 *
 * Proves:
 * 1. Exported `1.json` through `6.json` remain strictly untouched with their original identity hashes,
 *    and exported `7.json` exists with version 7 and the 4 new daily fixed-charge columns on `financial_items`.
 * 2. `MIGRATION_6_7` passes Room's strict [MigrationTestHelper.runMigrationsAndValidate] schema
 *    verification against `7.json`.
 * 3. Pre-existing v6 monthly bills migrate losslessly with `frequency = 'MONTHLY'`,
 *    `unitAmountCentimes = NULL`, `tripsPerDay = 1`, `activeDaysMask = 31`.
 * 4. New daily fixed charges (unit price in `Long` centimes, 2x trips, custom day bitmask) persist
 *    and map cleanly through `MasroufiDao` and `toDomain()`.
 * 5. Full chained migration `v1 -> v7` runs losslessly end-to-end.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigrationV6ToV7Test {

    companion object {
        private const val TEST_DB_V6_TO_V7 = "masroufi_migration_v6_to_v7.db"
        private const val TEST_DB_V1_TO_V7 = "masroufi_migration_v1_to_v7.db"
        private const val EXPECTED_V1_IDENTITY_HASH = "12cd7d38ab31023e13e7ae593835755f"
        private const val EXPECTED_V2_IDENTITY_HASH = "46d6a2ffc551b71dbbba24bc06d32273"
        private const val EXPECTED_V3_IDENTITY_HASH = "9f8ad30ea004fbd41ccae235dbfd8453"
        private const val EXPECTED_V4_IDENTITY_HASH = "5c045651a12025bfdcee03512f986bd8"
        private const val EXPECTED_V5_IDENTITY_HASH = "6151b56ad245398f36409ba5d91f2001"
        private const val EXPECTED_V6_IDENTITY_HASH = "a85c307dd0152ddd83c51d580e6ab06c"
    }

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MasroufiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun `schema assets 1_json through 6_json are untouched and 7_json exports daily fixed charge columns`() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val hashes = listOf(
            1 to EXPECTED_V1_IDENTITY_HASH,
            2 to EXPECTED_V2_IDENTITY_HASH,
            3 to EXPECTED_V3_IDENTITY_HASH,
            4 to EXPECTED_V4_IDENTITY_HASH,
            5 to EXPECTED_V5_IDENTITY_HASH,
            6 to EXPECTED_V6_IDENTITY_HASH
        )
        hashes.forEach { (version, expectedHash) ->
            val raw = assets.open("com.example.data.local.MasroufiDatabase/$version.json")
                .bufferedReader().use { it.readText() }
            val dbObj = JSONObject(raw).getJSONObject("database")
            assertEquals(version, dbObj.getInt("version"))
            assertEquals("Schema $version.json must remain untouched", expectedHash, dbObj.getString("identityHash"))
        }

        val v7Raw = assets.open("com.example.data.local.MasroufiDatabase/7.json")
            .bufferedReader().use { it.readText() }
        val v7Db = JSONObject(v7Raw).getJSONObject("database")
        assertEquals(7, v7Db.getInt("version"))
        assertTrue(v7Db.getString("identityHash").isNotBlank())

        val v7Entities = v7Db.getJSONArray("entities")
        val financialItemsEntity = (0 until v7Entities.length())
            .map { v7Entities.getJSONObject(it) }
            .first { it.getString("tableName") == "financial_items" }
        val fields = financialItemsEntity.getJSONArray("fields")
        val columnNames = (0 until fields.length()).map {
            fields.getJSONObject(it).getString("columnName")
        }.toSet()

        assertTrue("Expected frequency column in 7.json", "frequency" in columnNames)
        assertTrue("Expected unitAmountCentimes column in 7.json", "unitAmountCentimes" in columnNames)
        assertTrue("Expected tripsPerDay column in 7.json", "tripsPerDay" in columnNames)
        assertTrue("Expected activeDaysMask column in 7.json", "activeDaysMask" in columnNames)
    }

    @Test
    fun `migrate v6 to v7 preserves existing monthly bills with backward-compatible defaults and supports daily bills`() {
        helper.createDatabase(TEST_DB_V6_TO_V7, 6).use { db ->
            db.execSQL(
                """
                INSERT INTO user_profiles (
                    userId, baseBudgetCentimes, payCycleDay, rolloverEnabled, language, isDarkTheme,
                    seeded, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('u_v7', 750000, 28, 1, 'fr', 1, 1, 1000, 1000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO financial_items (
                    id, userId, itemType, name, subtitle, amountCentimes, secondaryAmountCentimes,
                    dayOrTurn, extraInt, daretMembers, dateOrCycle, createdAtEpochMs, updatedAtEpochMs
                ) VALUES (
                    'bill_legacy_inwi', 'u_v7', 'bill', 'Inwi Fibre', 'internet', 24900, 0,
                    15, 0, NULL, '', 2000, 2000
                )
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(
            TEST_DB_V6_TO_V7,
            7,
            true,
            MasroufiDatabase.MIGRATION_6_7
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.databaseBuilder(context, MasroufiDatabase::class.java, TEST_DB_V6_TO_V7)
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

                // 1. Existing v6 monthly bill preserves exact values & defaults
                val legacyEntity = dao.getFinancialItems("u_v7").first { it.id == "bill_legacy_inwi" }
                assertEquals("MONTHLY", legacyEntity.frequency)
                assertNull(legacyEntity.unitAmountCentimes)
                assertEquals(1, legacyEntity.tripsPerDay)
                assertEquals(31, legacyEntity.activeDaysMask)

                val legacyDomain = legacyEntity.toDomain()
                assertEquals(FixedChargeFrequency.MONTHLY, legacyDomain.frequency)
                assertEquals(24_900L, legacyDomain.amount.centimes)

                // 2. Insert a new daily fixed charge and verify exact round-trip
                dao.upsertFinancialItem(
                    FinancialItemEntity(
                        id = "bill_daily_taxi",
                        userId = "u_v7",
                        itemType = "bill",
                        name = "Taxi Travail",
                        subtitle = "transport",
                        amountCentimes = 66_000L,
                        secondaryAmountCentimes = 0L,
                        dayOrTurn = 1,
                        extraInt = 0,
                        daretMembers = null,
                        dateOrCycle = "",
                        frequency = "DAILY_WEEKDAYS",
                        unitAmountCentimes = 1_500L,
                        tripsPerDay = 2,
                        activeDaysMask = DailyFixedChargeCalculator.MASK_WEEKDAYS,
                        createdAtEpochMs = 3000L,
                        updatedAtEpochMs = 3000L
                    )
                )

                val dailyDomain = dao.getFinancialItems("u_v7")
                    .first { it.id == "bill_daily_taxi" }
                    .toDomain()
                assertEquals(FixedChargeFrequency.DAILY_WEEKDAYS, dailyDomain.frequency)
                assertEquals(1_500L, dailyDomain.unitAmountCentimes)
                assertEquals(2, dailyDomain.tripsPerDay)
                assertEquals(DailyFixedChargeCalculator.MASK_WEEKDAYS, dailyDomain.activeDaysMask)
                assertEquals(66_000L, dailyDomain.amount.centimes)
                assertEquals(3_000L, dailyDomain.resolvedDailyCost().centimes)
            }
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `chained migration v1 to v7 runs losslessly end to end`() {
        helper.createDatabase(TEST_DB_V1_TO_V7, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO user_profiles (
                    userId, baseBudget, payCycleDay, rolloverEnabled, language, isDarkTheme,
                    seeded, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('u_chain7', 9500.50, 28, 1, 'fr', 1, 1, 1000, 1000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO financial_items (
                    id, userId, itemType, name, subtitle, amount, secondaryAmount,
                    dayOrTurn, extraInt, dateOrCycle, createdAtEpochMs, updatedAtEpochMs
                ) VALUES ('bill_c7', 'u_chain7', 'bill', 'Loyer', 'logement', 3200.00, 0.0, 5, 0, '', 2000, 2000)
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(
            TEST_DB_V1_TO_V7,
            7,
            true,
            MasroufiDatabase.MIGRATION_1_2,
            MasroufiDatabase.MIGRATION_2_3,
            MasroufiDatabase.MIGRATION_3_4,
            MasroufiDatabase.MIGRATION_4_5,
            MasroufiDatabase.MIGRATION_5_6,
            MasroufiDatabase.MIGRATION_6_7
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.databaseBuilder(context, MasroufiDatabase::class.java, TEST_DB_V1_TO_V7)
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
                assertEquals(950_050L, dao.getProfile("u_chain7")!!.baseBudgetCentimes)
                val bill = dao.getFinancialItems("u_chain7").first { it.id == "bill_c7" }.toDomain()
                assertEquals(320_000L, bill.amount.centimes)
                assertEquals(FixedChargeFrequency.MONTHLY, bill.frequency)
                assertNull(bill.unitAmountCentimes)
                assertEquals(1, bill.tripsPerDay)
                assertEquals(DailyFixedChargeCalculator.MASK_WEEKDAYS, bill.activeDaysMask)
            }
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `backup v3 codec round-trips daily fixed charge metadata and defaults legacy monthly bills`() {
        val dailyBill = FinancialItem(
            id = "bill_taxi_bkp",
            itemType = "bill",
            name = "Taxi A/R",
            subtitle = "transport",
            amount = Money.fromDh(660),
            dayOrTurn = 1,
            frequency = FixedChargeFrequency.CUSTOM_DAYS,
            unitAmountCentimes = 1_500L,
            tripsPerDay = 2,
            activeDaysMask = DailyFixedChargeCalculator.BIT_MON or
                DailyFixedChargeCalculator.BIT_WED or
                DailyFixedChargeCalculator.BIT_FRI
        )
        val legacyMonthlyBill = FinancialItem(
            id = "bill_inwi",
            itemType = "bill",
            name = "Inwi Fibre",
            subtitle = "internet",
            amount = Money.fromDh(249),
            dayOrTurn = 15
        )
        val state = DashboardState(
            profile = UserProfile(userId = "u_bkp", baseBudget = Money.fromDh(6000), payCycleDay = 28),
            bills = listOf(dailyBill, legacyMonthlyBill)
        )

        val encoded = BackupV3Codec.encodeV3Backup(state = state, exportedAtIso = "2026-05-10")
        val decoded = BackupV3Codec.decodeV3Backup(
            obj = JSONObject(encoded),
            currentUserId = "u_bkp",
            fallbackProfile = state.profile
        )

        val restoredById = decoded.financialItems.associateBy { it.id }
        val restoredDaily = restoredById["bill_taxi_bkp"]!!
        assertEquals(FixedChargeFrequency.CUSTOM_DAYS, restoredDaily.frequency)
        assertEquals(1_500L, restoredDaily.unitAmountCentimes)
        assertEquals(2, restoredDaily.tripsPerDay)
        assertEquals(
            DailyFixedChargeCalculator.BIT_MON or
                DailyFixedChargeCalculator.BIT_WED or
                DailyFixedChargeCalculator.BIT_FRI,
            restoredDaily.activeDaysMask
        )
        assertEquals("transport", restoredDaily.subtitle)

        val restoredMonthly = restoredById["bill_inwi"]!!
        assertEquals(FixedChargeFrequency.MONTHLY, restoredMonthly.frequency)
        assertNull(restoredMonthly.unitAmountCentimes)
        assertEquals(1, restoredMonthly.tripsPerDay)
        assertEquals(DailyFixedChargeCalculator.MASK_WEEKDAYS, restoredMonthly.activeDaysMask)
    }
}
