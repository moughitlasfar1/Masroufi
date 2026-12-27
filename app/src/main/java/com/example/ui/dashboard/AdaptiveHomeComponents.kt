package com.example.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FinancialItem
import com.example.data.TransactionItem
import com.example.domain.AdaptiveHomeModule
import com.example.domain.AdaptiveHomeSnapshot
import com.example.domain.AppStrings
import com.example.domain.ForecastHorizon
import com.example.domain.HomeMood
import com.example.domain.ModuleOverrideMode
import com.example.domain.PayCycleEngine
import com.example.domain.UrgentHomeAction
import com.example.ui.DashboardState
import com.example.ui.safeFraction
import com.example.ui.safeRoundToInt
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCrimson
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.ExpressiveAnimatedProgressBar
import com.example.ui.theme.ExpressiveGlassCard
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MasroufiTokens
import com.example.ui.theme.categoryVisualStyle
import com.example.ui.theme.semanticExpenseColor
import com.example.ui.theme.semanticIncomeColor
import com.example.ui.theme.semanticTransferColor
import com.example.ui.theme.semanticWarningColor
import com.example.ui.theme.subtleBorderColor
import com.example.ui.theme.tabular
import com.masroufi.core.Money

/**
 * Slot 1: Mood-adaptive Hero Card with embedded 3-column tonal footer strip (Revenu | Dépenses | Reste cycle).
 */
@Composable
fun AdaptiveHeroCard(
    state: DashboardState,
    snapshot: AdaptiveHomeSnapshot,
    strings: AppStrings,
    onToggleHideAmounts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val lang = state.profile.language
    val haptics = LocalHapticFeedback.current
    var expanded by remember { mutableStateOf(false) }

    fun fmt(value: Money): String = PayCycleEngine.formatAmountOrMask(value, hide)

    val moodGradient = when (snapshot.mood) {
        HomeMood.DEFICIT -> listOf(Color(0xFF4A1822), Color(0xFF28151D), Color(0xFF131922))
        HomeMood.CAUTION -> listOf(Color(0xFF472F10), Color(0xFF261E16), Color(0xFF131922))
        HomeMood.HEALTHY -> listOf(Color(0xFF0E3A2D), Color(0xFF102723), Color(0xFF131922))
    }
    val moodAccent = when (snapshot.mood) {
        HomeMood.DEFICIT -> AccentCrimson
        HomeMood.CAUTION -> AccentAmber
        HomeMood.HEALTHY -> AccentEmerald
    }
    val moodBadgeText = when (snapshot.mood) {
        HomeMood.DEFICIT -> when (lang) {
            "ar", "darija" -> "وضع اليقظة"
            "en" -> "Watch mode"
            else -> "Mode vigilance"
        }
        HomeMood.CAUTION -> when (lang) {
            "ar", "darija" -> "انتباه مطلوب"
            "en" -> "Attention needed"
            else -> "Attention requise"
        }
        HomeMood.HEALTHY -> when (lang) {
            "ar", "darija" -> "وتيرة سليمة"
            "en" -> "Healthy pace"
            else -> "Rythme sain"
        }
    }

    val isFutureCycle = snapshot.isFutureCycle || state.activeWindow.isFutureCycle
    val isPastCycle = state.activeWindow.isPastCycle
    val futureDaysLabel = when (lang) {
        "ar", "darija" -> "${state.activeWindow.totalDays} يوم قادم"
        "en" -> "${state.activeWindow.totalDays}d upcoming"
        else -> "${state.activeWindow.totalDays} j à venir"
    }
    val pastCycleLabel = when (lang) {
        "ar", "darija" -> "الدورة منتهية"
        "en" -> "Cycle ended"
        else -> "Cycle terminé"
    }

    val primaryCaption = when {
        snapshot.mood == HomeMood.DEFICIT -> when (lang) {
            "ar", "darija" -> "العجز المتوقع لنهاية الدورة"
            "en" -> "Projected end-of-cycle deficit"
            else -> "Déficit projeté en fin de cycle"
        }
        isFutureCycle -> when (lang) {
            "ar", "darija" -> "الميزانية اليومية المتوقعة"
            "en" -> "Planned daily budget"
            else -> "Budget quotidien prévu"
        }
        snapshot.mood == HomeMood.HEALTHY && snapshot.isPaydayWindow -> when (lang) {
            "ar", "darija" -> "ميزانية الدورة الجديدة"
            "en" -> "New cycle budget"
            else -> "Budget du cycle"
        }
        else -> strings.safeToSpendTitle
    }

    val primaryValueText = when {
        snapshot.mood == HomeMood.DEFICIT -> {
            val deficitAbs = if (snapshot.projectedEndBalance.isNegative) {
                snapshot.projectedEndBalance.abs()
            } else {
                state.remainingBudget.abs()
            }
            if (hide) "••••" else "-${PayCycleEngine.formatDh(deficitAbs)}"
        }
        !isFutureCycle && snapshot.mood == HomeMood.HEALTHY && snapshot.isPaydayWindow -> fmt(state.totalAvailableBudget)
        else -> fmt(state.safeToSpendToday)
    }

    val primaryUnitText = when {
        snapshot.mood == HomeMood.DEFICIT -> cur
        !isFutureCycle && snapshot.mood == HomeMood.HEALTHY && snapshot.isPaydayWindow -> cur
        else -> strings.dhPerDay.replace("DH", cur)
    }

    val contextLine = when (snapshot.mood) {
        HomeMood.DEFICIT -> when {
            isFutureCycle -> futureDaysLabel
            isPastCycle -> pastCycleLabel
            else -> when (lang) {
                "ar", "darija" -> "باقي ${state.daysRemaining} يوم قبل الراتب"
                "en" -> "${state.daysRemaining}d before payday"
                else -> "${state.daysRemaining} j avant la paie"
            }
        }
        HomeMood.CAUTION -> buildString {
            val parts = mutableListOf<String>()
            if (snapshot.overdueBillsCount > 0) {
                parts.add(
                    when (lang) {
                        "ar", "darija" -> "${snapshot.overdueBillsCount} فاتورة متأخرة"
                        "en" -> "${snapshot.overdueBillsCount} overdue bill(s)"
                        else -> "${snapshot.overdueBillsCount} facture(s) en retard"
                    }
                )
            }
            if (snapshot.highUsageEnvelopeCount > 0) {
                parts.add(
                    when (lang) {
                        "ar", "darija" -> "${snapshot.highUsageEnvelopeCount} ظرف ≥ 80%"
                        "en" -> "${snapshot.highUsageEnvelopeCount} envelope(s) ≥ 80%"
                        else -> "${snapshot.highUsageEnvelopeCount} enveloppe(s) ≥ 80 %"
                    }
                )
            }
            parts.add(
                when {
                    isFutureCycle -> futureDaysLabel
                    isPastCycle -> pastCycleLabel
                    else -> when (lang) {
                        "ar", "darija" -> "باقي ${state.daysRemaining} يوم"
                        "en" -> "${state.daysRemaining}d left"
                        else -> "${state.daysRemaining} j restants"
                    }
                }
            )
            append(parts.joinToString(" · "))
        }
        HomeMood.HEALTHY -> when {
            isFutureCycle -> futureDaysLabel
            isPastCycle -> pastCycleLabel
            snapshot.isPaydayWindow -> when (lang) {
                "ar", "darija" -> "${fmt(state.safeToSpendToday)} $cur/يوم · باقي ${state.daysRemaining} يوم"
                "en" -> "${fmt(state.safeToSpendToday)} $cur/day · ${state.daysRemaining}d left"
                else -> "${fmt(state.safeToSpendToday)} $cur/j · ${state.daysRemaining} j restants"
            }
            else -> when (lang) {
                "ar", "darija" -> "باقي ${state.daysRemaining} يوم في الدورة"
                "en" -> "${state.daysRemaining}d left in cycle"
                else -> "${state.daysRemaining} j restants sur le cycle"
            }
        }
    }

    val heroShape = MasroufiTokens.Shapes.heroCard

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(Brush.linearGradient(colors = moodGradient))
            .border(1.dp, Color.White.copy(alpha = 0.08f), heroShape)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                expanded = !expanded
            }
            .padding(20.dp)
            .testTag("hero_card_container")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top mood badge + expand chevron
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = moodAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, moodAccent.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("hero_mood_badge_${snapshot.mood.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(moodAccent)
                        )
                        Text(
                            text = moodBadgeText,
                            style = MaterialTheme.typography.labelSmall.tabular,
                            fontWeight = FontWeight.Bold,
                            color = moodAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .testTag("hero_chevron_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = primaryCaption,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Primary caption + rolling tabular numeral + concise context line
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = primaryCaption,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("hero_safe_to_spend_today_badge")
                ) {
                    AnimatedContent(
                        targetState = primaryValueText,
                        transitionSpec = {
                            (slideInVertically { it / 2 } + fadeIn()).togetherWith(
                                slideOutVertically { -it / 2 } + fadeOut()
                            )
                        },
                        label = "adaptive_hero_number"
                    ) { target ->
                        Text(
                            text = target,
                            style = MaterialTheme.typography.displayLarge.tabular,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = primaryUnitText,
                        style = MaterialTheme.typography.titleMedium.tabular,
                        color = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.padding(bottom = 7.dp),
                        maxLines = 1
                    )
                }
                Text(
                    text = contextLine,
                    style = MaterialTheme.typography.bodySmall.tabular,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("hero_context_line")
                )
            }

            // Clean 3-column tonal footer strip inside the Hero (Revenu | Dépenses | Reste cycle)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.24f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hero_footer_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroFooterMetric(
                        label = when (lang) {
                            "ar", "darija" -> "المدخول"
                            "en" -> "Income"
                            else -> "Revenu"
                        },
                        value = "${fmt(state.totalAvailableBudget)} $cur",
                        valueColor = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    HeroFooterMetric(
                        label = strings.expenses,
                        value = "${fmt(state.cycleExpenses)} $cur",
                        valueColor = AccentCrimson,
                        modifier = Modifier.weight(1f)
                    )
                    HeroFooterMetric(
                        label = when (lang) {
                            "ar", "darija" -> "باقي الدورة"
                            "en" -> "Cycle left"
                            else -> "Reste cycle"
                        },
                        value = if (state.remainingBudget.isNegative && !hide) {
                            "-${PayCycleEngine.formatDh(state.remainingBudget.abs())} $cur"
                        } else {
                            "${fmt(state.remainingBudget)} $cur"
                        },
                        valueColor = if (state.remainingBudget.isNegative) AccentCrimson else AccentEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Optional expandable "Why this number" breakdown
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hero_why_this_number_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    AdaptiveHeroBreakdownRow(
                        label = when (lang) {
                            "ar", "darija" -> "الفواتير الملتزم بها"
                            "en" -> "Committed bills"
                            else -> "Factures engagées"
                        },
                        value = "-${fmt(state.unpaidBillsTotal)} $cur"
                    )
                    AdaptiveHeroBreakdownRow(
                        label = when (lang) {
                            "ar", "darija" -> "الرصيد الصافي ÷ الأيام (${state.daysRemaining})"
                            "en" -> "Safe pool ÷ Days (${state.daysRemaining})"
                            else -> "Marge nette ÷ Jours (${state.daysRemaining})"
                        },
                        value = "${fmt(state.safePool)} $cur ÷ ${state.daysRemaining.coerceAtLeast(1)}j"
                    )
                    if (state.accounts.isNotEmpty()) {
                        AdaptiveHeroBreakdownRow(
                            label = when (lang) {
                                "ar", "darija" -> "السيولة في الحسابات"
                                "en" -> "Cash in accounts"
                                else -> "Solde des comptes"
                            },
                            value = "${fmt(state.netWorthSnapshot.totalLiquidAssets)} $cur"
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (lang) {
                                "ar", "darija" -> "${state.noSpendStreakDays} يوم بدون صرف"
                                "en" -> "${state.noSpendStreakDays}d no-spend streak"
                                else -> "${state.noSpendStreakDays} j sans dépense"
                            },
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = Color.White.copy(alpha = 0.80f),
                            modifier = Modifier.testTag("hero_no_spend_streak_badge")
                        )
                        TextButton(
                            onClick = onToggleHideAmounts,
                            modifier = Modifier.testTag("hero_privacy_eye_button")
                        ) {
                            Text(
                                text = strings.privacyLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroFooterMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.tabular,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdaptiveHeroBreakdownRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.78f),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.tabular,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}

/**
 * Slot 2: Auto-Collapsing Action Queue. Renders ONLY when urgent actions exist; animates out completely when empty.
 */
@Composable
fun AdaptiveActionQueueSection(
    actions: List<UrgentHomeAction>,
    currencySymbol: String,
    hideAmounts: Boolean,
    lang: String,
    isDarkTheme: Boolean,
    onOpenBankDetections: () -> Unit,
    onPayBill: (FinancialItem) -> Unit,
    onDeleteDuplicate: (TransactionItem) -> Unit,
    onDismissDuplicate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cur = currencySymbol.ifBlank { "DH" }
    fun fmt(m: Money): String = PayCycleEngine.formatAmountOrMask(m, hideAmounts)

    AnimatedVisibility(
        visible = actions.isNotEmpty(),
        enter = fadeIn(ExpressiveMotion.adaptiveSpring()) + expandVertically(ExpressiveMotion.adaptiveSpring()),
        exit = fadeOut(ExpressiveMotion.adaptiveSpring()) + shrinkVertically(ExpressiveMotion.adaptiveSpring()),
        modifier = modifier
    ) {
        ExpressiveGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adaptive_action_queue_card"),
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = semanticWarningColor(isDarkTheme),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when (lang) {
                            "ar", "darija" -> "إجراءات مطلوبة"
                            "en" -> "Actions needed"
                            else -> "Actions à traiter"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = AccentAmber.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${actions.size}",
                        style = MaterialTheme.typography.labelSmall.tabular,
                        fontWeight = FontWeight.Bold,
                        color = semanticWarningColor(isDarkTheme),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { action ->
                    when (action) {
                        is UrgentHomeAction.PendingBankSms -> {
                            ActionQueueRow(
                                icon = Icons.Default.Sms,
                                accentColor = AccentAmber,
                                title = when (lang) {
                                    "ar", "darija" -> "${action.count} عملية بنكية بانتظار التأكيد"
                                    "en" -> "${action.count} bank SMS to confirm"
                                    else -> "${action.count} SMS bancaire(s) à valider"
                                },
                                subtitle = if (action.firstMerchant.isNotBlank()) {
                                    "${action.firstMerchant} · ${fmt(action.firstAmount)} $cur"
                                } else {
                                    when (lang) {
                                        "ar", "darija" -> "تأكيد بلمسة واحدة"
                                        "en" -> "Tap to confirm"
                                        else -> "Validation rapide"
                                    }
                                },
                                ctaLabel = when (lang) {
                                    "ar", "darija" -> "تأكيد"
                                    "en" -> "Confirm"
                                    else -> "Valider"
                                },
                                ctaColor = AccentEmerald,
                                rowTestTag = "action_queue_bank_sms",
                                onAction = onOpenBankDetections
                            )
                        }

                        is UrgentHomeAction.OverdueBill -> {
                            ActionQueueRow(
                                icon = Icons.Default.ReceiptLong,
                                accentColor = AccentCrimson,
                                title = action.bill.name,
                                subtitle = "${fmt(action.bill.amount)} $cur · " + when (lang) {
                                    "ar", "darija" -> if (action.daysOverdue > 0) "متأخرة ${action.daysOverdue} يوم" else "مستحقة اليوم"
                                    "en" -> if (action.daysOverdue > 0) "${action.daysOverdue}d overdue" else "Due today"
                                    else -> if (action.daysOverdue > 0) "En retard de ${action.daysOverdue} j" else "Échéance aujourd'hui"
                                },
                                ctaLabel = when (lang) {
                                    "ar", "darija" -> "خُلّصات ✓"
                                    "en" -> "Paid ✓"
                                    else -> "Payée ✓"
                                },
                                ctaColor = AccentEmerald,
                                rowTestTag = "action_queue_overdue_bill_${action.bill.id}",
                                onAction = { onPayBill(action.bill) }
                            )
                        }

                        is UrgentHomeAction.SuspectedDuplicate -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, subtleBorderColor(isDarkTheme)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("action_queue_duplicate_${action.latestTx.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(AccentAmber.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            tint = semanticWarningColor(isDarkTheme),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when (lang) {
                                                "ar", "darija" -> "عملية مكررة محتملة"
                                                "en" -> "Possible duplicate"
                                                else -> "Doublon possible"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${action.latestTx.desc.ifBlank { action.latestTx.category }} · ${fmt(action.latestTx.amount)} $cur",
                                            style = MaterialTheme.typography.bodySmall.tabular,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDismissDuplicate(action.latestTx.id) },
                                        modifier = Modifier.testTag("btn_dismiss_duplicate_${action.latestTx.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Ignorer",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onDeleteDuplicate(action.latestTx) },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = AccentCrimson.copy(alpha = 0.16f),
                                            contentColor = semanticExpenseColor(isDarkTheme)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 40.dp)
                                            .testTag("btn_delete_duplicate_${action.latestTx.id}")
                                    ) {
                                        Text(
                                            text = when (lang) {
                                                "ar", "darija" -> "حذف"
                                                "en" -> "Remove"
                                                else -> "Supprimer"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionQueueRow(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    ctaLabel: String,
    ctaColor: Color,
    rowTestTag: String,
    onAction: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.red < 0.5f
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, subtleBorderColor(isDark)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(rowTestTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(17.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.tabular,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ctaColor,
                    contentColor = Color(0xFF04261A)
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .defaultMinSize(minHeight = 40.dp)
                    .testTag("${rowTestTag}_cta")
            ) {
                Text(
                    text = ctaLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Animated entrance wrapper (scale 0.96 -> 1.0, fade-in, <250ms spring damping 0.8f stiffness 400f).
 */
@Composable
fun AdaptiveModuleEntranceWrapper(
    moduleKey: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scale = remember(moduleKey) { Animatable(0.96f) }
    val alpha = remember(moduleKey) { Animatable(0f) }
    LaunchedEffect(moduleKey) {
        scale.animateTo(1f, animationSpec = ExpressiveMotion.adaptiveSpring())
    }
    LaunchedEffect(moduleKey) {
        alpha.animateTo(1f, animationSpec = ExpressiveMotion.adaptiveSpring())
    }
    Box(
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
        }
    ) {
        content()
    }
}

/**
 * Slot 3: Dynamic Top-3 Module Cards rendered from [AdaptiveHomeEngine].
 */
@Composable
fun AdaptiveTreasuryForecastCard(
    state: DashboardState,
    snapshot: AdaptiveHomeSnapshot,
    onSetForecastHorizon: (ForecastHorizon) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = state.profile.language
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val isDark = state.profile.isDarkTheme
    fun fmt(m: Money): String = PayCycleEngine.formatAmountOrMask(m, hide)

    val forecastEnd = snapshot.projectedEndBalance
    val isNegative = forecastEnd.isNegative
    val statusColor = if (isNegative) semanticExpenseColor(isDark) else semanticIncomeColor(isDark)

    ExpressiveGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adaptive_module_TREASURY_FORECAST"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.TrendingUp,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = adaptiveModuleTitle(AdaptiveHomeModule.TREASURY_FORECAST, lang),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (isNegative && !hide) {
                    "-${PayCycleEngine.formatDh(forecastEnd.abs())} $cur"
                } else {
                    "+${fmt(forecastEnd)} $cur"
                },
                style = MaterialTheme.typography.titleMedium.tabular,
                fontWeight = FontWeight.ExtraBold,
                color = statusColor,
                maxLines = 1
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = when (lang) {
                "ar", "darija" -> "متوسط الصرف اليومي ${fmt(state.dailyAverageSpend)} $cur · المتبقي ${state.daysRemaining} يوم"
                "en" -> "Daily pace ${fmt(state.dailyAverageSpend)} $cur · ${state.daysRemaining}d remaining"
                else -> "Rythme moyen ${fmt(state.dailyAverageSpend)} $cur/j · ${state.daysRemaining} j restants"
            },
            style = MaterialTheme.typography.bodySmall.tabular,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val horizons = listOf(
                ForecastHorizon.ACTIVE_PAY_CYCLE to when (lang) {
                    "ar", "darija" -> "الدورة"
                    "en" -> "Cycle"
                    else -> "Cycle"
                },
                ForecastHorizon.ROLLING_30_DAYS to when (lang) {
                    "ar", "darija" -> "30 يوم"
                    "en" -> "30d"
                    else -> "30 j"
                }
            )
            horizons.forEach { (h, label) ->
                val sel = state.forecastHorizon == h
                Surface(
                    shape = CircleShape,
                    color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, subtleBorderColor(isDark)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onSetForecastHorizon(h) }
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("forecast_horizon_${h.name}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.tabular,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdaptiveQuickOneTapCard(
    state: DashboardState,
    strings: AppStrings,
    onQuickPresetTap: (FinancialItem) -> Unit,
    onAddPresetModal: (FinancialItem?) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = state.profile.language
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val isDark = state.profile.isDarkTheme

    ExpressiveGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adaptive_module_QUICK_ONE_TAP"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = AccentEmerald,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = strings.quickPresetsTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = { onAddPresetModal(null) },
                modifier = Modifier.testTag("btn_add_preset_inline")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = when (lang) {
                        "ar", "darija" -> "إضافة"
                        "en" -> "New"
                        else -> "Nouveau"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (state.presets.isEmpty()) {
            Text(
                text = when (lang) {
                    "ar", "darija" -> "أضف اختصاراتك اليومية (قهوة، طاكسي، خبز) للتسجيل بلمسة واحدة."
                    "en" -> "Add daily shortcuts (coffee, taxi, bread) for instant 1-tap logging."
                    else -> "Ajoutez vos dépenses fréquentes (café, taxi, pain) pour les enregistrer en 1 tap."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.presets.forEach { preset ->
                    val amtLabel = if (hide) "••" else "${PayCycleEngine.formatDh(preset.amount)} $cur"
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, subtleBorderColor(isDark)),
                        modifier = Modifier
                            .widthIn(min = 104.dp, max = 168.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onQuickPresetTap(preset) }
                            .testTag("quick_preset_chip_${preset.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = amtLabel,
                                style = MaterialTheme.typography.labelMedium.tabular,
                                fontWeight = FontWeight.ExtraBold,
                                color = semanticIncomeColor(isDark),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdaptiveEnvelopesPulseCard(
    state: DashboardState,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val lang = state.profile.language
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val isDark = state.profile.isDarkTheme
    fun fmt(m: Money): String = PayCycleEngine.formatAmountOrMask(m, hide)

    val topEnvelopes = remember(state.envelopes) {
        state.envelopes
            .filter { it.totalAvailable.isPositive || it.spent.isPositive }
            .sortedByDescending { env ->
                if (env.totalAvailable.isPositive) {
                    env.spent.centimes.toDouble() / env.totalAvailable.centimes.toDouble()
                } else 0.0
            }
            .take(3)
    }

    ExpressiveGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adaptive_module_ENVELOPES_PULSE"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PieChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = adaptiveModuleTitle(AdaptiveHomeModule.ENVELOPES_PULSE, lang),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "${state.envelopes.size} ${strings.envelopesTitle.lowercase()}",
                style = MaterialTheme.typography.labelSmall.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (topEnvelopes.isEmpty()) {
            Text(
                text = strings.envelopesSub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                topEnvelopes.forEach { env ->
                    val ratio = if (env.totalAvailable.isPositive) {
                        (env.spent.centimes.toDouble() / env.totalAvailable.centimes.toDouble()).toFloat()
                    } else 0f
                    val pct = (ratio * 100f).safeRoundToInt()
                    val barColor = when {
                        pct >= 100 -> semanticExpenseColor(isDark)
                        pct >= 80 -> semanticWarningColor(isDark)
                        else -> semanticIncomeColor(isDark)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = env.config.localizedName(lang),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${fmt(env.spent)} / ${fmt(env.totalAvailable)} $cur ($pct%)",
                                style = MaterialTheme.typography.labelSmall.tabular,
                                fontWeight = FontWeight.Bold,
                                color = barColor,
                                maxLines = 1
                            )
                        }
                        ExpressiveAnimatedProgressBar(
                            progress = ratio.safeFraction(0f, 1f),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            height = 6.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdaptiveDaretSellefCard(
    state: DashboardState,
    snapshot: AdaptiveHomeSnapshot,
    strings: AppStrings,
    onPayDaret: (FinancialItem) -> Unit,
    onSettleDebt: (FinancialItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = state.profile.language
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val isDark = state.profile.isDarkTheme
    fun fmt(m: Money): String = PayCycleEngine.formatAmountOrMask(m, hide)

    val activeDaret = state.darets.firstOrNull { !PayCycleEngine.isDaretPotCollected(it) }
    val activeDebt = state.debts.firstOrNull { (it.amount - it.secondaryAmount).isPositive }

    ExpressiveGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adaptive_module_DARET_SELLEF"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = null,
                    tint = AccentAmber,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = adaptiveModuleTitle(AdaptiveHomeModule.DARET_SELLEF, lang),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            snapshot.activeDaretSellefDueDays?.let { d ->
                Text(
                    text = if (d <= 0) {
                        when (lang) {
                            "ar", "darija" -> "اليوم"
                            "en" -> "Due now"
                            else -> "Échéance proche"
                        }
                    } else {
                        "J-$d"
                    },
                    style = MaterialTheme.typography.labelSmall.tabular,
                    fontWeight = FontWeight.Bold,
                    color = semanticWarningColor(isDark)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeDaret != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeDaret.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${fmt(activeDaret.amount)} $cur · Tour ${activeDaret.dayOrTurn}/${activeDaret.resolvedDaretMembers()}",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                FilledTonalButton(
                    onClick = { onPayDaret(activeDaret) },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                ) {
                    Text(strings.daretPayRound, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        } else if (activeDebt != null) {
            val remaining = (activeDebt.amount - activeDebt.secondaryAmount).coerceAtLeast(Money.ZERO)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeDebt.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${fmt(remaining)} $cur",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                FilledTonalButton(
                    onClick = { onSettleDebt(activeDebt) },
                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                ) {
                    Text(strings.recordRepayment, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Text(
                text = when (lang) {
                    "ar", "darija" -> "لا توجد إستحقاقات قريبة حالياً."
                    "en" -> "No upcoming Daret or Sellef due dates."
                    else -> "Aucune échéance Daret ou Sellef proche."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AdaptiveDailyRecapCard(
    state: DashboardState,
    snapshot: AdaptiveHomeSnapshot,
    modifier: Modifier = Modifier
) {
    val lang = state.profile.language
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val isDark = state.profile.isDarkTheme
    fun fmt(m: Money): String = PayCycleEngine.formatAmountOrMask(m, hide)

    ExpressiveGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("adaptive_module_DAILY_RECAP"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WbTwilight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = adaptiveModuleTitle(AdaptiveHomeModule.DAILY_RECAP, lang),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "${snapshot.todayTxCount} op.",
                style = MaterialTheme.typography.labelSmall.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (lang) {
                        "ar", "darija" -> "مصروف اليوم"
                        "en" -> "Spent today"
                        else -> "Dépensé aujourd'hui"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (snapshot.todayExpenseTotal.isPositive) {
                        "-${fmt(snapshot.todayExpenseTotal)} $cur"
                    } else {
                        "0 $cur"
                    },
                    style = MaterialTheme.typography.titleMedium.tabular,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (snapshot.todayExpenseTotal.isPositive) semanticExpenseColor(isDark) else semanticIncomeColor(isDark)
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, subtleBorderColor(isDark))
            ) {
                Text(
                    text = when (lang) {
                        "ar", "darija" -> "${state.noSpendStreakDays} يوم بلا صرف"
                        "en" -> "${state.noSpendStreakDays}d streak"
                        else -> "${state.noSpendStreakDays} j sans dépense"
                    },
                    style = MaterialTheme.typography.labelSmall.tabular,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Slot 4: Compact Recent Activity (last 3 operations directly inline + "Voir tout →" link).
 */
@Composable
fun CompactRecentActivityCard(
    transactions: List<TransactionItem>,
    state: DashboardState,
    strings: AppStrings,
    onEditTransaction: (TransactionItem) -> Unit,
    onSeeAllTransactions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = state.profile.language
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val isDark = state.profile.isDarkTheme
    val todayIso = remember { PayCycleEngine.todayIso() }

    ExpressiveGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_compact_recent_activity_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.recentTransactionsTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(
                onClick = onSeeAllTransactions,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("home_see_all_activity_btn")
            ) {
                Text(
                    text = when (lang) {
                        "ar", "darija" -> "عرض الكل"
                        "en" -> "See all"
                        else -> "Voir tout"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        if (transactions.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (lang) {
                    "ar", "darija" -> "لا توجد عمليات مسجلة بعد في هذه الدورة."
                    "en" -> "No operations recorded yet in this cycle."
                    else -> "Aucune opération enregistrée sur ce cycle."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Spacer(modifier = Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                transactions.take(3).forEach { tx ->
                    val style = categoryVisualStyle(tx.envelopeKey.ifBlank { tx.category }, isDark)
                    val accName = state.accounts.find { it.account.id == tx.accountId }?.account?.name ?: "Cash"
                    val amountColor = when (tx.type) {
                        "income" -> semanticIncomeColor(isDark)
                        "transfer" -> semanticTransferColor(isDark)
                        else -> semanticExpenseColor(isDark)
                    }
                    val sign = when (tx.type) {
                        "income" -> "+"
                        "transfer" -> "⇄ "
                        else -> "-"
                    }
                    val amountText = if (hide) "•••• $cur" else "$sign${PayCycleEngine.formatDh(tx.amount)} $cur"

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, subtleBorderColor(isDark)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onEditTransaction(tx) }
                            .testTag("home_recent_tx_${tx.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(style.container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = style.icon,
                                    contentDescription = null,
                                    tint = style.foreground,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.desc.ifBlank { tx.category },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$accName · ${PayCycleEngine.formatFriendlyDate(tx.isoDate, lang, todayIso)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = amountText,
                                style = MaterialTheme.typography.labelLarge.tabular,
                                fontWeight = FontWeight.ExtraBold,
                                color = amountColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * TopAppBar Pin Sheet: clean 3-state selector (Pin / Auto / Hide) for each adaptive Home module.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptivePinModulesSheet(
    overrides: Map<AdaptiveHomeModule, ModuleOverrideMode>,
    lang: String,
    onSetOverride: (AdaptiveHomeModule, ModuleOverrideMode) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.surface.red < 0.5f
    val haptics = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("adaptive_pin_modules_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (lang) {
                            "ar", "darija" -> "تخصيص بطاقات الرئيسية"
                            "en" -> "Customize Home modules"
                            else -> "Modules de l'Accueil"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (lang) {
                            "ar", "darija" -> "تظهر أهم 3 بطاقات تلقائياً حسب وقتك وميزانيتك"
                            "en" -> "Top 3 modules adapt locally to your day and cycle"
                            else -> "Les 3 modules les plus utiles s'adaptent localement"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AdaptiveHomeModule.entries.forEach { module ->
                val activeMode = overrides[module] ?: ModuleOverrideMode.AUTO
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, subtleBorderColor(isDark)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = adaptiveModuleTitle(module, lang),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val modes = listOf(
                                Triple(
                                    ModuleOverrideMode.PINNED,
                                    Icons.Default.PushPin,
                                    when (lang) {
                                        "ar", "darija" -> "تثبيت"
                                        "en" -> "Pin"
                                        else -> "Épingler"
                                    }
                                ),
                                Triple(
                                    ModuleOverrideMode.AUTO,
                                    Icons.Default.AutoAwesome,
                                    "Auto"
                                ),
                                Triple(
                                    ModuleOverrideMode.HIDDEN,
                                    Icons.Default.VisibilityOff,
                                    when (lang) {
                                        "ar", "darija" -> "إخفاء"
                                        "en" -> "Hide"
                                        else -> "Masquer"
                                    }
                                )
                            )
                            modes.forEach { (mode, icon, label) ->
                                val selected = activeMode == mode
                                val selBg = when (mode) {
                                    ModuleOverrideMode.PINNED -> AccentEmerald.copy(alpha = 0.18f)
                                    ModuleOverrideMode.AUTO -> MaterialTheme.colorScheme.primaryContainer
                                    ModuleOverrideMode.HIDDEN -> AccentCrimson.copy(alpha = 0.16f)
                                }
                                val selFg = when (mode) {
                                    ModuleOverrideMode.PINNED -> semanticIncomeColor(isDark)
                                    ModuleOverrideMode.AUTO -> MaterialTheme.colorScheme.onPrimaryContainer
                                    ModuleOverrideMode.HIDDEN -> semanticExpenseColor(isDark)
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) selBg else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, subtleBorderColor(isDark)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSetOverride(module, mode)
                                        }
                                        .testTag("pin_mode_${module.name}_${mode.name}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) selFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                            color = if (selected) selFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onResetAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_reset_adaptive_overrides")
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when (lang) {
                        "ar", "darija" -> "إعادة الكل إلى تلقائي"
                        "en" -> "Reset all to Auto"
                        else -> "Tout remettre en Auto"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_close_adaptive_pin_sheet")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when (lang) {
                        "ar", "darija" -> "تم"
                        "en" -> "Done"
                        else -> "Terminer"
                    },
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

fun adaptiveModuleTitle(module: AdaptiveHomeModule, lang: String): String = when (module) {
    AdaptiveHomeModule.TREASURY_FORECAST -> when (lang) {
        "ar", "darija" -> "توقع الخزينة"
        "en" -> "Treasury forecast"
        else -> "Prévision trésorerie"
    }
    AdaptiveHomeModule.QUICK_ONE_TAP -> when (lang) {
        "ar", "darija" -> "إضافة سريعة 1-Tap"
        "en" -> "Quick 1-Tap"
        else -> "Achats 1-Tap"
    }
    AdaptiveHomeModule.ENVELOPES_PULSE -> when (lang) {
        "ar", "darija" -> "نبض الأظرفة"
        "en" -> "Envelopes pulse"
        else -> "Suivi des enveloppes"
    }
    AdaptiveHomeModule.DARET_SELLEF -> when (lang) {
        "ar", "darija" -> "دارت والسلف"
        "en" -> "Daret & Sellef"
        else -> "Daret & Sellef"
    }
    AdaptiveHomeModule.DAILY_RECAP -> when (lang) {
        "ar", "darija" -> "ملخص اليوم"
        "en" -> "Daily recap"
        else -> "Bilan du jour"
    }
}
