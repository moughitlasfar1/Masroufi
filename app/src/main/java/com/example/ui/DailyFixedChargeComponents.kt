package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EnvelopeConfig
import com.example.domain.DailyFixedChargeCalculator
import com.example.domain.EnvelopeStatus
import com.example.domain.FixedChargeFrequency
import com.example.domain.PayCycleEngine
import com.example.domain.PayCycleWindow
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.tabular
import com.masroufi.core.Money
import com.masroufi.core.MoneyParser

/**
 * 4-language localized strings (French Sentence case default, Arabic, Darija, English)
 * for Daily Fixed Charges UI components.
 */
data class DailyFixedChargeStrings(
    val newFixedChargeTitle: String,
    val editFixedChargeTitle: String,
    val linkedEnvelopeLabel: String,
    val frequencyLabel: String,
    val freqMonthly: String,
    val freqWeekdays: String,
    val freqAllDays: String,
    val freqCustom: String,
    val unitPriceLabel: String,
    val tripsLabel: String,
    val oneWayLabel: String,
    val roundTripLabel: String,
    val activeDaysLabel: String,
    val dayLetters: List<String>, // Mon..Sun (7 entries)
    val perDayUnit: String,
    val daysInCycleSuffix: String,
    val perMonthUnit: String,
    val standardBasePrefix: String,
    val selectAtLeastOneDayHint: String,
    val committedFixedLabel: String,
    val realAvailableLabel: String,
    val realVsPlannedPrefix: String,
    val todayDailyChargesTitle: String,
    val loggedTodayBadge: String,
    val logTodayAction: String
) {
    companion object {
        fun forLang(lang: String): DailyFixedChargeStrings = when (lang) {
            "ar" -> DailyFixedChargeStrings(
                newFixedChargeTitle = "مصاريف ثابتة جديدة",
                editFixedChargeTitle = "تعديل المصاريف الثابتة",
                linkedEnvelopeLabel = "الظرف المرتبط",
                frequencyLabel = "التكرار",
                freqMonthly = "شهرية",
                freqWeekdays = "أيام العمل",
                freqAllDays = "كل الأيام",
                freqCustom = "مخصصة",
                unitPriceLabel = "سعر الوحدة",
                tripsLabel = "الوتيرة اليومية",
                oneWayLabel = "ذهاب فقط (1x)",
                roundTripLabel = "ذهاب وإياب (2x)",
                activeDaysLabel = "الأيام النشطة",
                dayLetters = listOf("ن", "ث", "ر", "خ", "ج", "س", "ح"),
                perDayUnit = "اليوم",
                daysInCycleSuffix = "يوماً في هذه الدورة",
                perMonthUnit = "الشهر",
                standardBasePrefix = "المرجع الشهري",
                selectAtLeastOneDayHint = "اختر يوماً واحداً على الأقل.",
                committedFixedLabel = "مصاريف ثابتة محجوزة",
                realAvailableLabel = "الرصيد الحقيقي المتاح",
                realVsPlannedPrefix = "الفعلي",
                todayDailyChargesTitle = "مصاريف اليوم المتوقعة",
                loggedTodayBadge = "مسجّل",
                logTodayAction = "تسجيل اليوم"
            )
            "darija" -> DailyFixedChargeStrings(
                newFixedChargeTitle = "مصاريف قارة جديدة",
                editFixedChargeTitle = "تعديل المصاريف القارة",
                linkedEnvelopeLabel = "الظرف المرتبط",
                frequencyLabel = "التكرار",
                freqMonthly = "شهرية",
                freqWeekdays = "أيام الخدمة",
                freqAllDays = "كل نهار",
                freqCustom = "مخصصة",
                unitPriceLabel = "ثمن الوحدة",
                tripsLabel = "شحال ف النهار",
                oneWayLabel = "مشية وحدة (1x)",
                roundTripLabel = "مشية وجية (2x)",
                activeDaysLabel = "الأيام اللي خدام فيها",
                dayLetters = listOf("ن", "ث", "ر", "خ", "ج", "س", "ح"),
                perDayUnit = "النهار",
                daysInCycleSuffix = "يوم ف هاد الدورة",
                perMonthUnit = "الشهر",
                standardBasePrefix = "المتوسط الشهري",
                selectAtLeastOneDayHint = "ختار نهار واحد على الأقل.",
                committedFixedLabel = "مصاريف قارة محجوزة",
                realAvailableLabel = "الباقي الحقيقي المتاح",
                realVsPlannedPrefix = "المسجل",
                todayDailyChargesTitle = "مصاريف اليوم المبرمجة",
                loggedTodayBadge = "تسجّل",
                logTodayAction = "سجّل اليوم"
            )
            "en" -> DailyFixedChargeStrings(
                newFixedChargeTitle = "New fixed charge",
                editFixedChargeTitle = "Edit fixed charge",
                linkedEnvelopeLabel = "Linked envelope",
                frequencyLabel = "Frequency",
                freqMonthly = "Monthly",
                freqWeekdays = "Weekdays",
                freqAllDays = "Every day",
                freqCustom = "Custom",
                unitPriceLabel = "Unit price",
                tripsLabel = "Daily trips",
                oneWayLabel = "One-way (1x)",
                roundTripLabel = "Round-trip (2x)",
                activeDaysLabel = "Active days",
                dayLetters = listOf("M", "T", "W", "T", "F", "S", "S"),
                perDayUnit = "day",
                daysInCycleSuffix = "days in this cycle",
                perMonthUnit = "month",
                standardBasePrefix = "Standard base",
                selectAtLeastOneDayHint = "Select at least one active day.",
                committedFixedLabel = "Pre-committed fixed charges",
                realAvailableLabel = "Real available balance",
                realVsPlannedPrefix = "Logged",
                todayDailyChargesTitle = "Today's daily charges",
                loggedTodayBadge = "Logged",
                logTodayAction = "Log today"
            )
            else -> DailyFixedChargeStrings(
                newFixedChargeTitle = "Nouvelle charge fixe",
                editFixedChargeTitle = "Modifier la charge fixe",
                linkedEnvelopeLabel = "Enveloppe associée",
                frequencyLabel = "Fréquence",
                freqMonthly = "Mensuelle",
                freqWeekdays = "Jours ouvrés",
                freqAllDays = "Tous les jours",
                freqCustom = "Personnalisée",
                unitPriceLabel = "Prix unitaire",
                tripsLabel = "Trajets par jour",
                oneWayLabel = "Aller simple (1x)",
                roundTripLabel = "Aller-retour (2x)",
                activeDaysLabel = "Jours actifs",
                dayLetters = listOf("L", "M", "M", "J", "V", "S", "D"),
                perDayUnit = "jour",
                daysInCycleSuffix = "jours dans ce cycle",
                perMonthUnit = "mois",
                standardBasePrefix = "Base standard",
                selectAtLeastOneDayHint = "Sélectionnez au moins un jour actif.",
                committedFixedLabel = "Charges fixes pré-engagées",
                realAvailableLabel = "Reste réel disponible",
                realVsPlannedPrefix = "Réel",
                todayDailyChargesTitle = "Charges journalières du jour",
                loggedTodayBadge = "Fait",
                logTodayAction = "Logger"
            )
        }
    }
}

private fun subtleContainerBorder(isDark: Boolean): BorderStroke = BorderStroke(
    width = 1.dp,
    color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)
)

/**
 * Material 3 Expressive editor section for fixed charges (`Plan → Engagements → Objectifs & Factures`).
 * Supports Monthly, Weekdays (5/7), Every day (7/7), and Custom day bitmask with live cycle preview
 * computed exclusively in exact `Long` centimes.
 */
@Composable
fun FixedChargeFrequencySection(
    lang: String,
    currencySymbol: String,
    isDark: Boolean,
    activeWindow: PayCycleWindow,
    envelopes: List<EnvelopeConfig>,
    selectedEnvelopeKey: String,
    onSelectEnvelopeKey: (String) -> Unit,
    frequency: FixedChargeFrequency,
    onSelectFrequency: (FixedChargeFrequency) -> Unit,
    unitAmountText: String,
    onUnitAmountChange: (String) -> Unit,
    tripsPerDay: Int,
    onSelectTripsPerDay: (Int) -> Unit,
    activeDaysMask: Int,
    onToggleDayBit: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = remember(lang) { DailyFixedChargeStrings.forLang(lang) }
    val haptics = LocalHapticFeedback.current
    val effectiveMask = DailyFixedChargeCalculator.effectiveMask(frequency, activeDaysMask)
    val unitCentimes = MoneyParser.parseMoroccanAmountToCentimes(unitAmountText) ?: 0L
    val dailyCostCentimes = DailyFixedChargeCalculator.dailyCostCentimes(unitCentimes, tripsPerDay)
    val activeDaysInCycle = DailyFixedChargeCalculator.activeDaysInCycle(activeWindow, effectiveMask)
    val monthlyEstimatedCentimes = DailyFixedChargeCalculator.monthlyEstimatedCentimes(
        unitAmountCentimes = unitCentimes,
        tripsPerDay = tripsPerDay,
        activeDays = activeDaysInCycle
    )
    val fallbackDays = DailyFixedChargeCalculator.fallbackDaysForFrequency(frequency, activeDaysMask)
    val fallbackCentimes = DailyFixedChargeCalculator.monthlyEstimatedCentimes(
        unitAmountCentimes = unitCentimes,
        tripsPerDay = tripsPerDay,
        activeDays = fallbackDays
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Linked Envelope Selector
        if (envelopes.isNotEmpty()) {
            Text(
                text = s.linkedEnvelopeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                envelopes.forEach { env ->
                    val isSelected = selectedEnvelopeKey == env.key
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectEnvelopeKey(env.key)
                        },
                        label = {
                            Text(
                                text = env.localizedName(lang),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("bill_env_chip_${env.key}")
                    )
                }
            }
        }

        // 2. Frequency Chips Row
        Text(
            text = s.frequencyLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                FixedChargeFrequency.MONTHLY to s.freqMonthly,
                FixedChargeFrequency.DAILY_WEEKDAYS to s.freqWeekdays,
                FixedChargeFrequency.DAILY_ALL to s.freqAllDays,
                FixedChargeFrequency.CUSTOM_DAYS to s.freqCustom
            ).forEach { (freq, label) ->
                val isSelected = frequency == freq
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFrequency(freq)
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    label = { Text(text = label, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("freq_chip_${freq.storageKey}")
                )
            }
        }

        // 3. Daily Fixed Charge Inputs & Live Preview
        AnimatedVisibility(
            visible = frequency.isDaily,
            enter = expandVertically(animationSpec = ExpressiveMotion.snappySpring()) + fadeIn(),
            exit = shrinkVertically(animationSpec = ExpressiveMotion.snappySpring()) + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 3a. Unit Price (DH)
                OutlinedTextField(
                    value = unitAmountText,
                    onValueChange = onUnitAmountChange,
                    label = { Text("${s.unitPriceLabel} ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.tabular,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_daily_unit_amount")
                )

                // 3b. Trips per day: One-way (1x) / Round-trip (2x)
                Text(
                    text = s.tripsLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        1 to s.oneWayLabel,
                        2 to s.roundTripLabel
                    ).forEach { (trips, label) ->
                        val isSelected = tripsPerDay == trips
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTripsPerDay(trips)
                            },
                            leadingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.tabular,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("chip_trips_${trips}x")
                        )
                    }
                }

                // 3c. Day-of-week selector (L M M J V S D) — 48.dp touch targets
                Text(
                    text = s.activeDaysLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    s.dayLetters.forEachIndexed { dayIndex, letter ->
                        val isChecked = DailyFixedChargeCalculator.isDayBitSet(effectiveMask, dayIndex)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleDayBit(dayIndex)
                                }
                                .testTag("chip_day_$dayIndex"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isChecked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                border = if (isChecked) null else subtleContainerBorder(isDark),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = letter,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isChecked) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (effectiveMask == 0) {
                    Text(
                        text = s.selectAtLeastOneDayHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCoral,
                        modifier = Modifier.testTag("daily_charge_no_days_error")
                    )
                }

                // 3d. Real-time tonal preview block (#1B2330 dark / #EEF2F7 light, tnum)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = subtleContainerBorder(isDark),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_charge_live_preview")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val dailyFmt = PayCycleEngine.formatDh(Money.fromCentimes(dailyCostCentimes))
                        val monthlyFmt = PayCycleEngine.formatDh(Money.fromCentimes(monthlyEstimatedCentimes))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Repeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "$dailyFmt $currencySymbol / ${s.perDayUnit} · $activeDaysInCycle ${s.daysInCycleSuffix} → $monthlyFmt $currencySymbol / ${s.perMonthUnit}",
                                style = MaterialTheme.typography.labelLarge.tabular,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (fallbackDays > 0 && dailyCostCentimes > 0L) {
                            val fallbackFmt = PayCycleEngine.formatDh(Money.fromCentimes(fallbackCentimes))
                            Text(
                                text = "${s.standardBasePrefix} : $fallbackDays j → $fallbackFmt $currencySymbol",
                                style = MaterialTheme.typography.labelSmall.tabular,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Synthesis block rendered inside an Envelope card (`Plan → Budget & Comptes → Enveloppes`)
 * when fixed charges (monthly or daily) are pre-committed to that envelope.
 *
 * Uses strict 3-level tonal inner surface (`#1B2330` dark / `#EEF2F7` light) with tabular numerals
 * and zero double-counting (`realAvailableRemaining = totalAvailable - spent - remainingCommitted`).
 */
@Composable
fun EnvelopeFixedChargesSummaryBlock(
    envStatus: EnvelopeStatus,
    currencySymbol: String,
    lang: String,
    isDark: Boolean,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier
) {
    if (!envStatus.committedFixedCharges.isPositive) return
    val s = remember(lang) { DailyFixedChargeStrings.forLang(lang) }
    val fmt: (Money) -> String = { amount ->
        if (hideAmounts) "••••" else PayCycleEngine.formatDh(amount)
    }
    val realAvail = envStatus.realAvailableRemaining
    val realAvailColor = when {
        realAvail.isNegative -> AccentCoral
        envStatus.config.hasCap && envStatus.totalAvailable.isPositive &&
            realAvail.centimes * 100L <= envStatus.totalAvailable.centimes * 20L -> AccentAmber
        else -> AccentEmerald
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = subtleContainerBorder(isDark),
        modifier = modifier
            .fillMaxWidth()
            .testTag("envelope_fixed_charges_summary_${envStatus.config.key}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.committedFixedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${fmt(envStatus.committedFixedCharges)} $currencySymbol",
                    style = MaterialTheme.typography.labelMedium.tabular,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (envStatus.loggedFixedCharges.isPositive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${s.realVsPlannedPrefix} / prévu",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${fmt(envStatus.loggedFixedCharges)} / ${fmt(envStatus.committedFixedCharges)} $currencySymbol",
                        style = MaterialTheme.typography.labelSmall.tabular,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (envStatus.config.hasCap) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.realAvailableLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${fmt(realAvail)} $currencySymbol",
                        style = MaterialTheme.typography.labelLarge.tabular,
                        fontWeight = FontWeight.ExtraBold,
                        color = realAvailColor
                    )
                }
            }
        }
    }
}

/**
 * Compact 1-tap horizontal strip for today's planned daily fixed charges.
 * Shared across Accueil (auto-collapsing daily strip) and Quick-Add (`TransactionEditorSheet`).
 */
@Composable
fun DailyFixedChargesQuickRow(
    items: List<TodayDailyChargeItem>,
    currencySymbol: String,
    lang: String,
    isDark: Boolean,
    hideAmounts: Boolean,
    onLogCharge: (TodayDailyChargeItem) -> Unit,
    containerTestTag: String,
    chipTagPrefix: String,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val s = remember(lang) { DailyFixedChargeStrings.forLang(lang) }
    val haptics = LocalHapticFeedback.current
    val fmt: (Money) -> String = { amount ->
        if (hideAmounts) "••••" else PayCycleEngine.formatDh(amount)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = subtleContainerBorder(isDark),
        modifier = modifier
            .fillMaxWidth()
            .testTag(containerTestTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = AccentEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = s.todayDailyChargesTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEach { item ->
                    val labelName = if (item.bill.tripsPerDay >= 2 &&
                        !item.bill.name.contains("A/R", ignoreCase = true) &&
                        !item.bill.name.contains("2x", ignoreCase = true)
                    ) {
                        "${item.bill.name} A/R"
                    } else {
                        item.bill.name
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (item.isLoggedToday) {
                            AccentEmerald.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        border = subtleContainerBorder(isDark),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !item.isLoggedToday) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLogCharge(item)
                            }
                            .testTag("${chipTagPrefix}_${item.bill.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (item.isLoggedToday) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = s.loggedTodayBadge,
                                    tint = AccentEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = "$labelName — ${fmt(item.dailyCost)} $currencySymbol",
                                    style = MaterialTheme.typography.labelMedium.tabular,
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.isLoggedToday) AccentEmerald else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (item.isLoggedToday) {
                                        "${s.loggedTodayBadge} · ${item.loggedDaysCount}/${item.plannedDaysCount} j"
                                    } else {
                                        "${s.realVsPlannedPrefix} ${item.loggedDaysCount}/${item.plannedDaysCount} j"
                                    },
                                    style = MaterialTheme.typography.labelSmall.tabular,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
