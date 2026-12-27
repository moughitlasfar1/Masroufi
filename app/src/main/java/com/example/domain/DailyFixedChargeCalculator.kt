package com.example.domain

import android.os.Build
import androidx.annotation.RequiresApi
import com.example.data.FinancialItem
import com.masroufi.core.Money
import java.time.LocalDate
import java.util.Locale

/**
 * Frequency model for fixed charges (`FinancialItem` with `itemType == "bill"`).
 *
 * Legacy bills default to [MONTHLY] with zero behavioral change.
 */
enum class FixedChargeFrequency(val storageKey: String) {
    MONTHLY("MONTHLY"),
    DAILY_WEEKDAYS("DAILY_WEEKDAYS"),
    DAILY_ALL("DAILY_ALL"),
    CUSTOM_DAYS("CUSTOM_DAYS");

    val isDaily: Boolean
        get() = this != MONTHLY

    companion object {
        fun fromStorage(raw: String?): FixedChargeFrequency {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.storageKey == normalized } ?: MONTHLY
        }
    }
}

/**
 * Pure, stateless calculator for daily fixed charges (e.g. commute taxi, bus, daily coffee).
 *
 * Strict invariants:
 * - All monetary values use exact `Long` centimes (zero `Double` or `Float` arithmetic).
 * - Day-of-week bitmask encodes Monday = bit 0 (`1 shl 0`) through Sunday = bit 6 (`1 shl 6`):
 *   - `0b0011111` (`31`) = Mon–Fri (`DAILY_WEEKDAYS`)
 *   - `0b0111111` (`63`) = Mon–Sat (6 days/week)
 *   - `0b1111111` (`127`) = Mon–Sun (`DAILY_ALL`)
 * - Pure Gregorian epoch-day math guarantees identical results on Android API 24–36+ and JVM tests.
 */
object DailyFixedChargeCalculator {

    const val BIT_MON: Int = 1 shl 0 // 1
    const val BIT_TUE: Int = 1 shl 1 // 2
    const val BIT_WED: Int = 1 shl 2 // 4
    const val BIT_THU: Int = 1 shl 3 // 8
    const val BIT_FRI: Int = 1 shl 4 // 16
    const val BIT_SAT: Int = 1 shl 5 // 32
    const val BIT_SUN: Int = 1 shl 6 // 64

    const val MASK_WEEKDAYS: Int = 0b0011111 // 31 (Mon..Fri)
    const val MASK_SIX_DAYS: Int = 0b0111111 // 63 (Mon..Sat)
    const val MASK_ALL_DAYS: Int = 0b1111111 // 127 (Mon..Sun)

    const val FALLBACK_DAYS_5_OF_7: Int = 22
    const val FALLBACK_DAYS_6_OF_7: Int = 26
    const val FALLBACK_DAYS_7_OF_7: Int = 30

    const val MAX_TRIPS_PER_DAY: Int = 20

    /**
     * Exact daily cost in centimes: `unitAmountCentimes * tripsPerDay`.
     * Clamps negative unit prices to 0 and trips to `1..MAX_TRIPS_PER_DAY`.
     */
    fun dailyCostCentimes(unitAmountCentimes: Long, tripsPerDay: Int = 1): Long {
        if (unitAmountCentimes <= 0L) return 0L
        val safeTrips = tripsPerDay.coerceIn(1, MAX_TRIPS_PER_DAY).toLong()
        return safeMultiplyCentimes(unitAmountCentimes, safeTrips)
    }

    /**
     * Resolves the effective 7-bit Mon–Sun mask for a given [FixedChargeFrequency].
     */
    fun effectiveMask(frequency: FixedChargeFrequency, customMask: Int = MASK_WEEKDAYS): Int {
        return when (frequency) {
            FixedChargeFrequency.MONTHLY -> 0
            FixedChargeFrequency.DAILY_WEEKDAYS -> MASK_WEEKDAYS
            FixedChargeFrequency.DAILY_ALL -> MASK_ALL_DAYS
            FixedChargeFrequency.CUSTOM_DAYS -> customMask and MASK_ALL_DAYS
        }
    }

    /**
     * Counts how many days in `[0..6]` (Mon..Sun) are active in [mask].
     */
    fun activeDaysPerWeek(mask: Int): Int {
        val masked = mask and MASK_ALL_DAYS
        return Integer.bitCount(masked)
    }

    /**
     * Checks whether day index `0..6` (0 = Monday .. 6 = Sunday) is active in [mask].
     */
    fun isDayBitSet(mask: Int, mondayZeroDayIndex: Int): Boolean {
        if (mondayZeroDayIndex !in 0..6) return false
        return (mask and (1 shl mondayZeroDayIndex)) != 0
    }

    /**
     * Toggles day index `0..6` (0 = Monday .. 6 = Sunday) in [mask].
     */
    fun toggleDayBit(mask: Int, mondayZeroDayIndex: Int): Int {
        if (mondayZeroDayIndex !in 0..6) return mask and MASK_ALL_DAYS
        return (mask xor (1 shl mondayZeroDayIndex)) and MASK_ALL_DAYS
    }

    /**
     * Counts exact active days in the current pay cycle containing [referenceDate].
     *
     * Pay-cycle definition:
     * - If `referenceDate.dayOfMonth >= clampedPayday`, cycle runs from `payday` of `referenceDate`'s month
     *   through `payday - 1` of the next month (e.g., `28 → 27`).
     * - If `referenceDate.dayOfMonth < clampedPayday`, cycle runs from `payday` of the previous month
     *   through `payday - 1` of `referenceDate`'s month.
     * - When `payday == 1`, cycle runs from the 1st to the last day of `referenceDate`'s month.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun activeDaysInCycle(
        payday: Int,
        mask: Int,
        referenceDate: LocalDate
    ): Int {
        return activeDaysInCycle(
            payday = payday,
            mask = mask,
            refYear = referenceDate.year,
            refMonth = referenceDate.monthValue,
            refDay = referenceDate.dayOfMonth
        )
    }

    /**
     * API 24-safe overload accepting an ISO date string (`YYYY-MM-DD`).
     */
    fun activeDaysInCycle(
        payday: Int,
        mask: Int,
        referenceIsoDate: String
    ): Int {
        val parts = parseIsoParts(referenceIsoDate) ?: return fallbackDaysForMask(mask)
        return activeDaysInCycle(
            payday = payday,
            mask = mask,
            refYear = parts.first,
            refMonth = parts.second,
            refDay = parts.third
        )
    }

    /**
     * Counts exact active days inside an already-computed [PayCycleWindow].
     */
    fun activeDaysInCycle(
        window: PayCycleWindow,
        mask: Int
    ): Int {
        val cleanMask = mask and MASK_ALL_DAYS
        if (cleanMask == 0) return 0
        val startEpoch = PayCycleEngine.parseEpochDays(window.startIso)
        val endEpoch = PayCycleEngine.parseEpochDays(window.endIso)
        if (endEpoch < startEpoch) return 0
        return countActiveDaysBetweenEpochDays(startEpoch, endEpoch, cleanMask)
    }

    /**
     * Pure Gregorian integer overload (API 24+ and JVM safe) computing exact active days
     * in the pay cycle containing `(refYear, refMonth, refDay)`.
     */
    fun activeDaysInCycle(
        payday: Int,
        mask: Int,
        refYear: Int,
        refMonth: Int,
        refDay: Int
    ): Int {
        val cleanMask = mask and MASK_ALL_DAYS
        if (cleanMask == 0) return 0
        val (startEpoch, endEpoch) = computeCycleEpochBounds(
            payday = payday,
            refYear = refYear,
            refMonth = refMonth,
            refDay = refDay
        )
        return countActiveDaysBetweenEpochDays(startEpoch, endEpoch, cleanMask)
    }

    /**
     * Exact monthly/cycle estimate in centimes: `dailyCostCentimes * activeDays`.
     */
    fun monthlyEstimatedCentimes(
        unitAmountCentimes: Long,
        tripsPerDay: Int,
        activeDays: Int
    ): Long {
        if (activeDays <= 0) return 0L
        val daily = dailyCostCentimes(unitAmountCentimes, tripsPerDay)
        return safeMultiplyCentimes(daily, activeDays.toLong())
    }

    /**
     * Synthetic fallback day count for quick display when cycle calendar detail is not required:
     * - 5 days/week → `22`
     * - 6 days/week → `26`
     * - 7 days/week → `30`
     * - Other custom masks (`1..4` days/week) → proportional `round(daysPerWeek * 30 / 7)` (integer exact: `(n * 30 + 3) / 7`).
     */
    fun fallbackDaysForMask(mask: Int): Int {
        return when (val count = activeDaysPerWeek(mask)) {
            0 -> 0
            5 -> FALLBACK_DAYS_5_OF_7
            6 -> FALLBACK_DAYS_6_OF_7
            7 -> FALLBACK_DAYS_7_OF_7
            else -> ((count * 30) + 3) / 7
        }
    }

    fun fallbackDaysForFrequency(
        frequency: FixedChargeFrequency,
        customMask: Int = MASK_WEEKDAYS
    ): Int {
        if (frequency == FixedChargeFrequency.MONTHLY) return 0
        return fallbackDaysForMask(effectiveMask(frequency, customMask))
    }

    /**
     * Synthetic monthly estimate in centimes using [fallbackDaysForMask].
     */
    fun fallbackMonthlyEstimatedCentimes(
        unitAmountCentimes: Long,
        tripsPerDay: Int,
        frequency: FixedChargeFrequency,
        customMask: Int = MASK_WEEKDAYS
    ): Long {
        val days = fallbackDaysForFrequency(frequency, customMask)
        return monthlyEstimatedCentimes(unitAmountCentimes, tripsPerDay, days)
    }

    /**
     * Computes the effective cycle amount (in `Long` centimes) for any bill [FinancialItem].
     * Monthly bills return `item.amount.centimes` unchanged.
     */
    fun effectiveCycleAmountCentimes(
        item: FinancialItem,
        window: PayCycleWindow
    ): Long {
        if (!item.isDailyFixedCharge) return item.amount.centimes.coerceAtLeast(0L)
        val unitCentimes = item.unitAmountCentimes ?: return item.amount.centimes.coerceAtLeast(0L)
        val mask = effectiveMask(item.frequency, item.activeDaysMask)
        val activeDays = activeDaysInCycle(window, mask)
        return monthlyEstimatedCentimes(unitCentimes, item.tripsPerDay, activeDays)
    }

    /**
     * Computes the effective cycle amount (in `Long` centimes) using `payday` and `referenceIsoDate`.
     */
    fun effectiveCycleAmountCentimes(
        item: FinancialItem,
        payday: Int,
        referenceIsoDate: String
    ): Long {
        if (!item.isDailyFixedCharge) return item.amount.centimes.coerceAtLeast(0L)
        val unitCentimes = item.unitAmountCentimes ?: return item.amount.centimes.coerceAtLeast(0L)
        val mask = effectiveMask(item.frequency, item.activeDaysMask)
        val activeDays = activeDaysInCycle(payday, mask, referenceIsoDate)
        return monthlyEstimatedCentimes(unitCentimes, item.tripsPerDay, activeDays)
    }

    /**
     * Returns `true` if a daily fixed charge applies on the given ISO date (`YYYY-MM-DD`).
     */
    fun isActiveOnDate(
        frequency: FixedChargeFrequency,
        activeDaysMask: Int,
        isoDate: String
    ): Boolean {
        if (!frequency.isDaily) return false
        val mask = effectiveMask(frequency, activeDaysMask)
        if (mask == 0) return false
        val epochDay = PayCycleEngine.parseEpochDays(isoDate)
        val monZeroDay = mondayZeroDayOfWeek(epochDay)
        return isDayBitSet(mask, monZeroDay)
    }

    /**
     * Deterministic idempotent occurrence key for 1-tap daily fixed charge logging.
     * Used by `TransactionItem.recurringOccurrenceKey` to track real vs planned without double-counting.
     */
    fun dailyOccurrenceKey(billId: String, isoDate: String): String =
        "daily_bill_${billId.trim()}_${isoDate.trim()}"

    fun dailyOccurrencePrefix(billId: String): String =
        "daily_bill_${billId.trim()}_"

    /**
     * Converts Unix epoch day (1970-01-01 = Thursday = 3) into Monday=0 .. Sunday=6.
     */
    internal fun mondayZeroDayOfWeek(epochDay: Long): Int {
        // 1970-01-01 was Thursday (index 3 when Mon=0..Sun=6)
        return Math.floorMod(epochDay + 3L, 7L).toInt()
    }

    private fun countActiveDaysBetweenEpochDays(
        startEpoch: Long,
        endEpoch: Long,
        cleanMask: Int
    ): Int {
        var count = 0
        var day = startEpoch
        while (day <= endEpoch) {
            val dow = mondayZeroDayOfWeek(day)
            if ((cleanMask and (1 shl dow)) != 0) {
                count++
            }
            day++
        }
        return count
    }

    internal fun computeCycleEpochBounds(
        payday: Int,
        refYear: Int,
        refMonth: Int,
        refDay: Int
    ): Pair<Long, Long> {
        val safePayday = payday.coerceIn(1, 31)
        val clampedRefDay = refDay.coerceIn(1, PayCycleEngine.daysInMonth(refYear, refMonth))
        if (safePayday == 1) {
            val start = ymdToEpochDays(refYear, refMonth, 1)
            val end = ymdToEpochDays(refYear, refMonth, PayCycleEngine.daysInMonth(refYear, refMonth))
            return start to end
        }
        val currentMonthPayday = safePayday.coerceAtMost(PayCycleEngine.daysInMonth(refYear, refMonth))
        val (startYear, startMonth) = if (clampedRefDay >= currentMonthPayday) {
            refYear to refMonth
        } else {
            shiftYearMonth(refYear, refMonth, -1)
        }
        val (nextYear, nextMonth) = shiftYearMonth(startYear, startMonth, +1)
        val startDay = safePayday.coerceAtMost(PayCycleEngine.daysInMonth(startYear, startMonth))
        val nextCycleStartDay = safePayday.coerceAtMost(PayCycleEngine.daysInMonth(nextYear, nextMonth))
        val startEpoch = ymdToEpochDays(startYear, startMonth, startDay)
        val nextStartEpoch = ymdToEpochDays(nextYear, nextMonth, nextCycleStartDay)
        val endEpoch = (nextStartEpoch - 1L).coerceAtLeast(startEpoch)
        return startEpoch to endEpoch
    }

    /**
     * Pure Gregorian civil-date to Unix epoch-day conversion (Howard Hinnant algorithm).
     * Exact across all leap years and safe on API 24+ without `java.time` desugaring.
     */
    internal fun ymdToEpochDays(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2L) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    private fun shiftYearMonth(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
        val total = year * 12 + (month - 1) + deltaMonths
        val targetYear = Math.floorDiv(total, 12)
        val targetMonth = Math.floorMod(total, 12) + 1
        return targetYear to targetMonth
    }

    private fun parseIsoParts(iso: String): Triple<Int, Int, Int>? {
        val parts = iso.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Triple(y, m, d)
    }

    private fun safeMultiplyCentimes(a: Long, b: Long): Long {
        if (a <= 0L || b <= 0L) return 0L
        val max = Money.MAX_STORABLE.centimes
        return if (a > max / b) max else a * b
    }
}
