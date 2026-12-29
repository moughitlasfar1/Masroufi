package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FinancialItem
import com.example.domain.AppStrings
import com.example.domain.PayCycleEngine
import com.example.ui.theme.semanticExpenseColor
import com.example.ui.theme.semanticIncomeColor
import com.example.ui.theme.subtleBorderColor
import com.example.ui.theme.tabular
import com.masroufi.core.Money
import com.masroufi.core.MoneyParser
import kotlin.math.roundToLong

/**
 * Pure exact-Long-centimes math helpers for custom Sellef (debt) repayments.
 */
object SellefRepaymentMath {

    /** Default slider snap increment: 50 DH = 5 000 centimes. */
    const val DEFAULT_SLIDER_STEP_CENTIMES: Long = 5_000L

    /**
     * Parses user-entered numeric text into exact non-negative Long centimes.
     * Returns `0L` for blank input, or `null` if malformed or negative.
     */
    fun parseInputToCentimes(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L
        val parsed = MoneyParser.parseMoroccanAmountToCentimes(trimmed) ?: return null
        if (parsed < 0L) return null
        return parsed
    }

    /**
     * Chooses a practical rounding step in centimes for the Material 3 Slider:
     * - >= 50 DH remaining -> 50 DH step (5 000 centimes)
     * - 10..49.99 DH remaining -> 5 DH step (500 centimes)
     * - 1..9.99 DH remaining -> 1 DH step (100 centimes)
     * - < 1 DH remaining -> 1 centime step
     */
    fun resolveSliderStepCentimes(remainingCentimes: Long): Long = when {
        remainingCentimes >= DEFAULT_SLIDER_STEP_CENTIMES -> DEFAULT_SLIDER_STEP_CENTIMES
        remainingCentimes >= 1_000L -> 500L
        remainingCentimes >= 100L -> 100L
        else -> 1L
    }

    /**
     * Maps the Material 3 Slider thumb position (`0f..remainingCentimes.toFloat()`) to exact
     * snapped `Long` centimes in `[0L, remainingCentimes]`, guaranteeing exact `0L` and
     * exact `remainingCentimes` at the bounds.
     */
    fun snapSliderValueToCentimes(
        sliderValue: Float,
        remainingCentimes: Long,
        stepCentimes: Long = resolveSliderStepCentimes(remainingCentimes)
    ): Long {
        if (remainingCentimes <= 0L) return 0L
        if (!sliderValue.isFinite() || sliderValue <= 0f) return 0L
        val maxFloat = remainingCentimes.toFloat()
        if (sliderValue >= maxFloat) return remainingCentimes

        val safeStep = stepCentimes.coerceAtLeast(1L)
        val rawCentimes = sliderValue.roundToLong().coerceIn(0L, remainingCentimes)
        if (rawCentimes == 0L || rawCentimes == remainingCentimes) return rawCentimes

        // Snap cleanly to full remaining balance when within half a step of the top bound
        if (remainingCentimes - rawCentimes <= safeStep / 2L) {
            return remainingCentimes
        }

        val snapped = ((rawCentimes + (safeStep / 2L)) / safeStep) * safeStep
        return snapped.coerceIn(0L, remainingCentimes)
    }

    /**
     * Exact integer-centimes calculation for quick repayment percentage chips (25%, 50%, 100%).
     */
    fun quickChipCentimes(percent: Int, remainingCentimes: Long): Long {
        if (remainingCentimes <= 0L) return 0L
        return when {
            percent <= 0 -> 0L
            percent >= 100 -> remainingCentimes
            else -> ((remainingCentimes * percent.toLong()) + 50L) / 100L
        }.coerceIn(0L, remainingCentimes)
    }

    /**
     * Formats exact Long centimes for pre-filling/updating the numeric `OutlinedTextField`.
     */
    fun formatCentimesForInput(centimes: Long): String {
        if (centimes <= 0L) return ""
        val whole = centimes / 100L
        val frac = centimes % 100L
        return if (frac == 0L) {
            whole.toString()
        } else {
            "$whole.${frac.toString().padStart(2, '0')}"
        }
    }

    /**
     * Computes remaining balance after a candidate payment, clamped at `0L`.
     */
    fun remainingAfterCentimes(remainingCentimes: Long, paymentCentimes: Long): Long {
        return (remainingCentimes - paymentCentimes).coerceAtLeast(0L)
    }

    /**
     * Returns `true` strictly when the candidate payment is `> 0` and `<= remainingCentimes`.
     */
    fun isPaymentValid(paymentCentimes: Long?, remainingCentimes: Long): Boolean {
        return paymentCentimes != null && paymentCentimes > 0L && paymentCentimes <= remainingCentimes
    }

    /**
     * Formats the debt remaining status line safely without ever leaving a literal `{cur}` token.
     */
    fun formatDebtStatusText(
        isLent: Boolean,
        remaining: Money,
        total: Money,
        currencySymbol: String,
        strings: AppStrings,
        hideAmounts: Boolean
    ): String {
        val remStr = PayCycleEngine.formatAmountOrMask(remaining, hideAmounts)
        val totalStr = PayCycleEngine.formatAmountOrMask(total, hideAmounts)
        val template = if (isLent) strings.debtRemainingToReceiveFmt else strings.debtRemainingToPayFmt
        return template
            .replace("{rem}", remStr)
            .replace("{cur}", currencySymbol)
            .replace("{total}", "$totalStr $currencySymbol")
    }
}

private data class SellefRepaymentSheetStrings(
    val title: String,
    val amountInputLabel: String,
    val amountPlaceholder: String,
    val overLimitError: (String) -> String,
    val invalidInputError: String,
    val quickAllChip: String,
    val remainingAfterLabel: String,
    val settledBadge: String,
    val confirmButton: (String) -> String,
    val stepHint: (String) -> String
)

private fun sellefSheetStringsFor(lang: String): SellefRepaymentSheetStrings = when (lang) {
    "en" -> SellefRepaymentSheetStrings(
        title = "Custom repayment",
        amountInputLabel = "Amount to pay",
        amountPlaceholder = "0",
        overLimitError = { max -> "Cannot exceed remaining balance ($max)" },
        invalidInputError = "Enter a valid amount",
        quickAllChip = "Settle all",
        remainingAfterLabel = "Remaining after this payment :",
        settledBadge = "Settled",
        confirmButton = { amt -> "Confirm payment ($amt)" },
        stepHint = { step -> "Slider step: $step" }
    )
    "ar" -> SellefRepaymentSheetStrings(
        title = "تسديد مبلغ مخصص",
        amountInputLabel = "المبلغ المراد تسديده",
        amountPlaceholder = "0",
        overLimitError = { max -> "لا يمكن تجاوز المتبقي ($max)" },
        invalidInputError = "أدخل مبلغاً صحيحاً",
        quickAllChip = "تسديد الكل",
        remainingAfterLabel = "المتبقي بعد هذا الدفع :",
        settledBadge = "مسددة بالكامل",
        confirmButton = { amt -> "تأكيد الدفع ($amt)" },
        stepHint = { step -> "خطوة الشريط: $step" }
    )
    "darija" -> SellefRepaymentSheetStrings(
        title = "رد مبلغ مخصص",
        amountInputLabel = "المبلغ اللي بغيتي ترد",
        amountPlaceholder = "0",
        overLimitError = { max -> "ما تقدرش تفوت الباقي ($max)" },
        invalidInputError = "دخل مبلغ صحيح",
        quickAllChip = "خلص كلشي",
        remainingAfterLabel = "الباقي من بعد هاد الخلاص :",
        settledBadge = "تخلصات كاملة",
        confirmButton = { amt -> "أكد الخلاص ($amt)" },
        stepHint = { step -> "الخطوة: $step" }
    )
    else -> SellefRepaymentSheetStrings(
        title = "Remboursement personnalisé",
        amountInputLabel = "Montant du paiement",
        amountPlaceholder = "0",
        overLimitError = { max -> "Le montant ne peut pas dépasser le reste dû ($max)" },
        invalidInputError = "Saisissez un montant valide",
        quickAllChip = "Tout régler",
        remainingAfterLabel = "Reste après ce paiement :",
        settledBadge = "Dette soldée",
        confirmButton = { amt -> "Confirmer le paiement ($amt)" },
        stepHint = { step -> "Pas du curseur : $step" }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellefCustomRepaymentBottomSheet(
    debt: FinancialItem,
    currencySymbol: String,
    lang: String,
    strings: AppStrings,
    isDarkTheme: Boolean,
    initialAmount: Money = Money.ZERO,
    onDismiss: () -> Unit,
    onConfirmPayment: (Money) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    val uiStrings = remember(lang) { sellefSheetStringsFor(lang) }

    val remainingMoney = (debt.amount - debt.secondaryAmount).coerceAtLeast(Money.ZERO)
    val remainingCentimes = remainingMoney.centimes
    val isLent = debt.dateOrCycle != "borrowed"
    val stepCentimes = remember(remainingCentimes) {
        SellefRepaymentMath.resolveSliderStepCentimes(remainingCentimes)
    }

    val clampedInitialCentimes = initialAmount.centimes.coerceIn(0L, remainingCentimes)
    var amountText by remember(debt.id, clampedInitialCentimes) {
        mutableStateOf(SellefRepaymentMath.formatCentimesForInput(clampedInitialCentimes))
    }

    val parsedCentimes: Long? = SellefRepaymentMath.parseInputToCentimes(amountText)
    val isOverRemaining = parsedCentimes != null && parsedCentimes > remainingCentimes
    val isMalformed = parsedCentimes == null
    val isValid = SellefRepaymentMath.isPaymentValid(parsedCentimes, remainingCentimes)

    val effectiveCentimesForSlider = (parsedCentimes ?: 0L).coerceIn(0L, remainingCentimes)
    val effectiveCentimesForPreview = if (isValid && parsedCentimes != null) parsedCentimes else 0L
    val remainingAfterMoney = Money.fromCentimes(
        SellefRepaymentMath.remainingAfterCentimes(remainingCentimes, effectiveCentimesForPreview)
    )
    val confirmMoney = Money.fromCentimes(if (isValid && parsedCentimes != null) parsedCentimes else 0L)

    val chip25Centimes = remember(remainingCentimes) {
        SellefRepaymentMath.quickChipCentimes(25, remainingCentimes)
    }
    val chip50Centimes = remember(remainingCentimes) {
        SellefRepaymentMath.quickChipCentimes(50, remainingCentimes)
    }
    val chip100Centimes = remainingCentimes

    val accentColor = if (isLent) semanticIncomeColor(isDarkTheme) else MaterialTheme.colorScheme.primary
    val errorColor = semanticExpenseColor(isDarkTheme)
    val subtleBorder = subtleBorderColor(isDarkTheme)

    fun formatMoneyWithCurrency(money: Money): String =
        "${PayCycleEngine.formatDh(money)} $currencySymbol"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("sellef_custom_repay_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, subtleBorder),
                    modifier = Modifier.size(44.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Handshake,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = uiStrings.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${debt.name} · ${if (isLent) strings.debtsLent else strings.debtsBorrowed} · ${formatMoneyWithCurrency(remainingMoney)}",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Numeric OutlinedTextField backed by Long centimes
            OutlinedTextField(
                value = amountText,
                onValueChange = { incoming ->
                    val filtered = incoming.filter { it.isDigit() || it == '.' || it == ',' || it == ' ' }
                    amountText = filtered
                },
                label = { Text(uiStrings.amountInputLabel) },
                placeholder = { Text(uiStrings.amountPlaceholder, style = MaterialTheme.typography.bodyLarge.tabular) },
                suffix = {
                    Text(
                        text = currencySymbol,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                isError = isOverRemaining || isMalformed,
                supportingText = when {
                    isOverRemaining -> {
                        {
                            Text(
                                text = uiStrings.overLimitError(formatMoneyWithCurrency(remainingMoney)),
                                style = MaterialTheme.typography.bodySmall.tabular,
                                color = errorColor,
                                modifier = Modifier.testTag("sellef_repay_error_text")
                            )
                        }
                    }
                    isMalformed -> {
                        {
                            Text(
                                text = uiStrings.invalidInputError,
                                style = MaterialTheme.typography.bodySmall,
                                color = errorColor,
                                modifier = Modifier.testTag("sellef_repay_error_text")
                            )
                        }
                    }
                    else -> null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.titleLarge.tabular.copy(fontWeight = FontWeight.Bold),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = subtleBorder,
                    errorBorderColor = errorColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sellef_repay_amount_input")
            )

            // Synchronized Material 3 Slider
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, subtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Slider(
                        value = effectiveCentimesForSlider.toFloat(),
                        onValueChange = { rawFloat ->
                            val snappedCentimes = SellefRepaymentMath.snapSliderValueToCentimes(
                                sliderValue = rawFloat,
                                remainingCentimes = remainingCentimes,
                                stepCentimes = stepCentimes
                            )
                            amountText = SellefRepaymentMath.formatCentimesForInput(snappedCentimes)
                        },
                        valueRange = 0f..remainingCentimes.coerceAtLeast(1L).toFloat(),
                        enabled = remainingCentimes > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = accentColor,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sellef_repay_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "0 $currencySymbol",
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = uiStrings.stepHint(formatMoneyWithCurrency(Money.fromCentimes(stepCentimes))),
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoneyWithCurrency(remainingMoney),
                            style = MaterialTheme.typography.labelSmall.tabular,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Quick percentage chips: 25%, 50%, Tout régler
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val quickChips = listOf(
                    Triple("25%", chip25Centimes, "sellef_repay_chip_25"),
                    Triple("50%", chip50Centimes, "sellef_repay_chip_50"),
                    Triple(uiStrings.quickAllChip, chip100Centimes, "sellef_repay_chip_100")
                )
                quickChips.forEach { (label, targetCentimes, tag) ->
                    val isSelected = parsedCentimes != null && parsedCentimes == targetCentimes && targetCentimes > 0L
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            amountText = SellefRepaymentMath.formatCentimesForInput(targetCentimes)
                        },
                        enabled = targetCentimes > 0L,
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.tabular,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = targetCentimes > 0L,
                            selected = isSelected,
                            borderColor = subtleBorder,
                            selectedBorderColor = subtleBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag(tag)
                    )
                }
            }

            // Clear preview tile: "Reste après ce paiement : X DH"
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, subtleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sellef_repay_preview_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${uiStrings.remainingAfterLabel} ${formatMoneyWithCurrency(remainingAfterMoney)}",
                            style = MaterialTheme.typography.bodyMedium.tabular,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("sellef_repay_remaining_preview")
                        )
                    }
                    if (isValid && remainingAfterMoney == Money.ZERO) {
                        Surface(
                            shape = CircleShape,
                            color = semanticIncomeColor(isDarkTheme).copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = uiStrings.settledBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = semanticIncomeColor(isDarkTheme),
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("sellef_repay_settled_badge")
                            )
                        }
                    }
                }
            }

            // Confirm CTA button
            Button(
                onClick = {
                    val finalCentimes = parsedCentimes ?: return@Button
                    if (!SellefRepaymentMath.isPaymentValid(finalCentimes, remainingCentimes)) return@Button
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirmPayment(Money.fromCentimes(finalCentimes))
                },
                enabled = isValid,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sellef_repay_confirm_button")
            ) {
                Text(
                    text = uiStrings.confirmButton(formatMoneyWithCurrency(confirmMoney)),
                    style = MaterialTheme.typography.titleSmall.tabular,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
