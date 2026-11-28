package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EnvelopeConfig
import com.example.data.TransactionItem
import com.example.domain.PayCycleEngine
import com.example.domain.SplitTransactionValidator
import com.example.domain.SplitValidationResult
import com.example.domain.TagItem
import com.example.domain.TagNormalizer
import com.example.domain.TransactionSplitItem
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentEmerald
import com.masroufi.core.Money
import com.masroufi.core.MoneyParser
import java.util.UUID

// ---------------------------------------------------------------------------
// 4-Language (fr / ar / darija / en) Strings for Splits & Custom Tags
// ---------------------------------------------------------------------------

data class SplitAndTagStrings(
    val splitSectionTitle: String,
    val splitAddBtn: String,
    val splitEditBtn: String,
    val splitRemoveBtn: String,
    val splitBadgeFormat: (Int) -> String,
    val splitSheetTitle: String,
    val splitTotalLabel: String,
    val splitRemainingFormat: (String) -> String,
    val splitOverByFormat: (String) -> String,
    val splitExactBalance: String,
    val splitAddLineBtn: String,
    val splitAssignRemainderBtn: String,
    val splitNotePlaceholder: String,
    val splitAmountLabel: String,
    val splitSaveBtn: String,
    val splitCancelBtn: String,
    val splitMinTwoHint: String,
    val splitPositiveHint: String,
    val splitMismatchBanner: String,
    val splitTransferConfirmTitle: String,
    val splitTransferConfirmBody: String,
    val splitTransferConfirmAction: String,
    val tagsSectionTitle: String,
    val tagInputPlaceholder: String,
    val tagCreateFormat: (String) -> String,
    val tagManagerTitle: String,
    val tagManagerSubtitle: String,
    val tagManagerEmpty: String,
    val tagNewBtn: String,
    val tagEditTitle: String,
    val tagCreateTitle: String,
    val tagNameLabel: String,
    val tagColorLabel: String,
    val tagDeleteTitle: String,
    val tagDeleteBodyFormat: (String, Int) -> String,
    val tagDeleteConfirmBtn: String,
    val tagUsageCountFormat: (Int) -> String,
    val tagFilterLabel: String,
    val tagFilterAll: String,
    val saveBtn: String,
    val cancelBtn: String
)

fun splitAndTagStringsFor(lang: String): SplitAndTagStrings = when (lang) {
    "ar" -> SplitAndTagStrings(
        splitSectionTitle = "تقسيم الفئات",
        splitAddBtn = "تقسيم",
        splitEditBtn = "تعديل التقسيم",
        splitRemoveBtn = "إزالة التقسيم",
        splitBadgeFormat = { n -> "مقسّم · $n" },
        splitSheetTitle = "تقسيم العملية حسب الفئات",
        splitTotalLabel = "المبلغ الإجمالي",
        splitRemainingFormat = { amt -> "المتبقي: $amt" },
        splitOverByFormat = { amt -> "فائض بـ $amt" },
        splitExactBalance = "متوازن تماماً ✓",
        splitAddLineBtn = "إضافة فئة",
        splitAssignRemainderBtn = "تخصيص المتبقي",
        splitNotePlaceholder = "ملاحظة اختيارية",
        splitAmountLabel = "المبلغ",
        splitSaveBtn = "حفظ التقسيم",
        splitCancelBtn = "إلغاء",
        splitMinTwoHint = "يلزم سطران على الأقل لتقسيم العملية.",
        splitPositiveHint = "يجب أن يكون كل مبلغ أكبر من 0.",
        splitMismatchBanner = "مجموع التقسيم لا يطابق المبلغ الإجمالي. عدّل التقسيم قبل الحفظ.",
        splitTransferConfirmTitle = "مسح تقسيم الفئات؟",
        splitTransferConfirmBody = "التحويلات بين الحسابات لا تدعم تقسيم الفئات. هل تريد مسح التقسيمات للتحويل؟",
        splitTransferConfirmAction = "مسح والتحويل",
        tagsSectionTitle = "الوسوم (#Tags)",
        tagInputPlaceholder = "أضف وسماً (مثلاً: سفر، رمضان...)",
        tagCreateFormat = { name -> "+ إنشاء #$name" },
        tagManagerTitle = "إدارة الوسوم (#Tags)",
        tagManagerSubtitle = "إنشاء، تعديل أو حذف الوسوم المخصصة",
        tagManagerEmpty = "لا توجد وسوم بعد. أضف أول وسم لتنظيم عملياتك والبحث عنها بسرعة.",
        tagNewBtn = "وسم جديد",
        tagEditTitle = "تعديل الوسم",
        tagCreateTitle = "وسم جديد",
        tagNameLabel = "اسم الوسم",
        tagColorLabel = "اللون",
        tagDeleteTitle = "حذف الوسم؟",
        tagDeleteBodyFormat = { name, count -> "سيتم إزالة #$name من $count عملية. لا يمكن التراجع." },
        tagDeleteConfirmBtn = "حذف",
        tagUsageCountFormat = { n -> "$n عملية" },
        tagFilterLabel = "الوسوم",
        tagFilterAll = "كل الوسوم",
        saveBtn = "حفظ",
        cancelBtn = "إلغاء"
    )
    "darija" -> SplitAndTagStrings(
        splitSectionTitle = "تقسيم المصروف (Split)",
        splitAddBtn = "قسّم",
        splitEditBtn = "عدّل التقسيم",
        splitRemoveBtn = "حيد التقسيم",
        splitBadgeFormat = { n -> "مقسّم · $n" },
        splitSheetTitle = "قسّم العملية على الفئات",
        splitTotalLabel = "المجموع الكلي",
        splitRemainingFormat = { amt -> "باقي: $amt" },
        splitOverByFormat = { amt -> "زايد بـ $amt" },
        splitExactBalance = "مقاد نيشان ✓",
        splitAddLineBtn = "زيد فئة",
        splitAssignRemainderBtn = "عمّر الباقي",
        splitNotePlaceholder = "ملاحظة (اختياري)",
        splitAmountLabel = "المبلغ",
        splitSaveBtn = "حفظ التقسيم",
        splitCancelBtn = "إلغاء",
        splitMinTwoHint = "خاص على الأقل 2 فئات باش تقسّم العملية.",
        splitPositiveHint = "كل فئة خاص يكون فيها مبلغ كبر من 0.",
        splitMismatchBanner = "مجموع التقسيمات ما كيساويش المجموع الكلي. عدّل التقسيم قبل الحفظ.",
        splitTransferConfirmTitle = "نمسح التقسيم؟",
        splitTransferConfirmBody = "التحويلات بين الحسابات ما فيهاش تقسيم الفئات. بغيتي تحيد التقسيم وتكمل التحويل؟",
        splitTransferConfirmAction = "حيد وحوّل",
        tagsSectionTitle = "الوسوم (#Tags)",
        tagInputPlaceholder = "زيد تاغ (مثلاً: سفر، رمضان...)",
        tagCreateFormat = { name -> "+ زيد #$name" },
        tagManagerTitle = "إدارة الوسوم (#Tags)",
        tagManagerSubtitle = "زيد، بدّل ولا مسح التاغات ديالك",
        tagManagerEmpty = "ما كاين حتى تاغ دابا. زيد أول تاغ باش تنظم العمليات وتلقاهم بالزربة.",
        tagNewBtn = "تاغ جديد",
        tagEditTitle = "عدّل التاغ",
        tagCreateTitle = "تاغ جديد",
        tagNameLabel = "سمية التاغ",
        tagColorLabel = "اللون",
        tagDeleteTitle = "تمسح التاغ؟",
        tagDeleteBodyFormat = { name, count -> "غادي يتحيد #$name من $count عملية." },
        tagDeleteConfirmBtn = "مسح",
        tagUsageCountFormat = { n -> "$n عملية" },
        tagFilterLabel = "الوسوم (#Tags)",
        tagFilterAll = "كل التاغات",
        saveBtn = "حفظ",
        cancelBtn = "إلغاء"
    )
    "en" -> SplitAndTagStrings(
        splitSectionTitle = "Category Split",
        splitAddBtn = "Split",
        splitEditBtn = "Edit split",
        splitRemoveBtn = "Remove split",
        splitBadgeFormat = { n -> "Split · $n" },
        splitSheetTitle = "Split Across Categories",
        splitTotalLabel = "Transaction total",
        splitRemainingFormat = { amt -> "Remaining: $amt" },
        splitOverByFormat = { amt -> "Over by $amt" },
        splitExactBalance = "Exact balance ✓",
        splitAddLineBtn = "Add category",
        splitAssignRemainderBtn = "Fill remainder",
        splitNotePlaceholder = "Optional note",
        splitAmountLabel = "Amount",
        splitSaveBtn = "Apply split",
        splitCancelBtn = "Cancel",
        splitMinTwoHint = "At least 2 split lines are required.",
        splitPositiveHint = "Every split line must be greater than 0.",
        splitMismatchBanner = "Split total does not match the transaction amount. Edit splits before saving.",
        splitTransferConfirmTitle = "Clear category splits?",
        splitTransferConfirmBody = "Transfers do not support category splits. Clear existing splits and switch to transfer?",
        splitTransferConfirmAction = "Clear & switch",
        tagsSectionTitle = "Tags",
        tagInputPlaceholder = "Add tag (e.g. travel, work...)",
        tagCreateFormat = { name -> "+ Create #$name" },
        tagManagerTitle = "Tag Manager",
        tagManagerSubtitle = "Create, rename, recolor & delete tags",
        tagManagerEmpty = "No custom tags yet. Create your first tag to organize and search transactions.",
        tagNewBtn = "New tag",
        tagEditTitle = "Edit tag",
        tagCreateTitle = "New tag",
        tagNameLabel = "Tag name",
        tagColorLabel = "Color",
        tagDeleteTitle = "Delete tag?",
        tagDeleteBodyFormat = { name, count -> "#$name will be detached from $count transaction(s)." },
        tagDeleteConfirmBtn = "Delete",
        tagUsageCountFormat = { n -> "$n tx" },
        tagFilterLabel = "Tags",
        tagFilterAll = "All tags",
        saveBtn = "Save",
        cancelBtn = "Cancel"
    )
    else -> SplitAndTagStrings(
        splitSectionTitle = "Ventilation par catégories",
        splitAddBtn = "Ventiler",
        splitEditBtn = "Modifier ventilation",
        splitRemoveBtn = "Retirer ventilation",
        splitBadgeFormat = { n -> "Ventilé · $n" },
        splitSheetTitle = "Ventiler sur plusieurs catégories",
        splitTotalLabel = "Montant total",
        splitRemainingFormat = { amt -> "Restant : $amt" },
        splitOverByFormat = { amt -> "Excédent : $amt" },
        splitExactBalance = "Équilibre exact ✓",
        splitAddLineBtn = "Ajouter une ligne",
        splitAssignRemainderBtn = "Compléter le reste",
        splitNotePlaceholder = "Note optionnelle",
        splitAmountLabel = "Montant",
        splitSaveBtn = "Valider la ventilation",
        splitCancelBtn = "Annuler",
        splitMinTwoHint = "Au moins 2 catégories sont requises pour ventiler.",
        splitPositiveHint = "Chaque part doit être strictement supérieure à 0.",
        splitMismatchBanner = "La somme des parts ne correspond pas au montant total. Ajustez la ventilation avant d'enregistrer.",
        splitTransferConfirmTitle = "Effacer la ventilation ?",
        splitTransferConfirmBody = "Les virements entre comptes ne peuvent pas être ventilés. Effacer les parts existantes pour passer en virement ?",
        splitTransferConfirmAction = "Effacer et basculer",
        tagsSectionTitle = "Tags (#)",
        tagInputPlaceholder = "Ajouter un tag (ex : voyage, boulot...)",
        tagCreateFormat = { name -> "+ Créer #$name" },
        tagManagerTitle = "Gestionnaire de Tags",
        tagManagerSubtitle = "Créer, renommer, colorer ou supprimer vos tags",
        tagManagerEmpty = "Aucun tag personnalisé pour le moment. Créez-en un pour filtrer et retrouver vos opérations.",
        tagNewBtn = "Nouveau tag",
        tagEditTitle = "Modifier le tag",
        tagCreateTitle = "Nouveau tag",
        tagNameLabel = "Nom du tag",
        tagColorLabel = "Couleur",
        tagDeleteTitle = "Supprimer ce tag ?",
        tagDeleteBodyFormat = { name, count -> "#$name sera retiré de $count opération(s)." },
        tagDeleteConfirmBtn = "Supprimer",
        tagUsageCountFormat = { n -> "$n op." },
        tagFilterLabel = "Tags",
        tagFilterAll = "Tous les tags",
        saveBtn = "Enregistrer",
        cancelBtn = "Annuler"
    )
}

internal fun parseTagColorOrFallback(colorHex: String, fallback: Color): Color {
    val clean = TagNormalizer.sanitizeColorHex(colorHex)
    return runCatching {
        Color(android.graphics.Color.parseColor(clean))
    }.getOrDefault(fallback)
}

private fun formatCentimesInput(centimes: Long): String {
    if (centimes <= 0L) return ""
    val m = Money.fromCentimes(centimes)
    return if (centimes % 100L == 0L) (centimes / 100L).toString() else m.toCanonicalDecimalString()
}

// ---------------------------------------------------------------------------
// 1. Split Transaction Editor Bottom Sheet (Exact Long Centimes)
// ---------------------------------------------------------------------------

private data class EditableSplitRow(
    val id: String,
    val envelopeKey: String,
    val categoryName: String,
    val amountText: String,
    val note: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitTransactionEditorSheet(
    parentType: String,
    parentTotalAmount: Money,
    envelopes: List<EnvelopeConfig>,
    initialSplits: List<TransactionSplitItem>,
    defaultEnvelopeKey: String,
    currencySymbol: String,
    lang: String,
    hideAmounts: Boolean,
    onApplySplits: (List<TransactionSplitItem>) -> Unit,
    onClearSplits: () -> Unit,
    onDismiss: () -> Unit
) {
    val ui = remember(lang) { splitAndTagStringsFor(lang) }
    val cur = currencySymbol.ifBlank { "DH" }

    val rows = remember(initialSplits, parentTotalAmount, defaultEnvelopeKey) {
        mutableStateListOf<EditableSplitRow>().apply {
            if (initialSplits.size >= 2) {
                initialSplits.sortedBy { it.sortOrder }.forEach { sp ->
                    val envName = envelopes.firstOrNull { it.key == sp.envelopeKey }?.localizedName(lang)
                        ?: sp.category.ifBlank { sp.envelopeKey }
                    add(
                        EditableSplitRow(
                            id = sp.id.ifBlank { "sp_${UUID.randomUUID()}" },
                            envelopeKey = sp.envelopeKey,
                            categoryName = envName,
                            amountText = formatCentimesInput(sp.amount.centimes),
                            note = sp.note
                        )
                    )
                }
            } else {
                val firstEnv = envelopes.firstOrNull { it.key == defaultEnvelopeKey }
                    ?: envelopes.firstOrNull()
                val secondEnv = envelopes.firstOrNull { it.key != firstEnv?.key }
                    ?: firstEnv
                val firstKey = firstEnv?.key ?: defaultEnvelopeKey.ifBlank { "autre" }
                val firstName = firstEnv?.localizedName(lang) ?: firstKey
                val secondKey = secondEnv?.key ?: "autre"
                val secondName = secondEnv?.localizedName(lang) ?: secondKey

                val halfCentimes = parentTotalAmount.centimes / 2L
                val remainderCentimes = parentTotalAmount.centimes - halfCentimes
                add(
                    EditableSplitRow(
                        id = "sp_${UUID.randomUUID()}",
                        envelopeKey = firstKey,
                        categoryName = firstName,
                        amountText = formatCentimesInput(halfCentimes),
                        note = ""
                    )
                )
                add(
                    EditableSplitRow(
                        id = "sp_${UUID.randomUUID()}",
                        envelopeKey = secondKey,
                        categoryName = secondName,
                        amountText = formatCentimesInput(remainderCentimes),
                        note = ""
                    )
                )
            }
        }
    }

    val parsedSplitItems = rows.mapIndexed { idx, row ->
        val parsedCentimes = MoneyParser.parseMoroccanAmountToCentimes(row.amountText) ?: 0L
        TransactionSplitItem(
            id = row.id,
            envelopeKey = row.envelopeKey,
            category = row.categoryName.ifBlank { row.envelopeKey },
            amount = Money.fromCentimes(parsedCentimes.coerceAtLeast(0L)),
            note = row.note.trim(),
            sortOrder = idx
        )
    }

    val remainingCentimes = SplitTransactionValidator.remainingCentimes(parentTotalAmount, parsedSplitItems)
    val validation = SplitTransactionValidator.validate(
        txType = parentType,
        parentAmount = parentTotalAmount,
        splits = parsedSplitItems
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("split_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        imageVector = Icons.Default.CallSplit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = ui.splitSheetTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (initialSplits.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onClearSplits()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("split_remove_all_btn")
                    ) {
                        Text(
                            text = ui.splitRemoveBtn,
                            color = AccentCoral,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Parent total & live exact-centimes remaining indicator
            val balanceColor = when {
                validation is SplitValidationResult.Valid -> AccentEmerald
                remainingCentimes < 0L -> AccentCoral
                else -> AccentAmber
            }
            val remainingStatusText = when {
                remainingCentimes == 0L && validation is SplitValidationResult.Valid -> ui.splitExactBalance
                remainingCentimes > 0L -> ui.splitRemainingFormat(
                    "${PayCycleEngine.formatAmountOrMask(Money.fromCentimes(remainingCentimes), hideAmounts)} $cur"
                )
                remainingCentimes < 0L -> ui.splitOverByFormat(
                    "${PayCycleEngine.formatAmountOrMask(Money.fromCentimes(-remainingCentimes), hideAmounts)} $cur"
                )
                validation is SplitValidationResult.MinimumTwoSplitsRequired -> ui.splitMinTwoHint
                validation is SplitValidationResult.NonPositiveSplitAmount -> ui.splitPositiveHint
                else -> ui.splitExactBalance
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = balanceColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, balanceColor.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("split_balance_status_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = ui.splitTotalLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${PayCycleEngine.formatAmountOrMask(parentTotalAmount, hideAmounts)} $cur",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Text(
                        text = remainingStatusText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = balanceColor,
                        modifier = Modifier.testTag("split_remaining_text")
                    )
                }
            }

            // Split rows
            rows.forEachIndexed { index, row ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_row_$index")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${index + 1} · ${row.categoryName}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (remainingCentimes > 0L) {
                                    TextButton(
                                        onClick = {
                                            val currentC = MoneyParser.parseMoroccanAmountToCentimes(row.amountText) ?: 0L
                                            val nextC = (currentC + remainingCentimes).coerceAtLeast(0L)
                                            rows[index] = row.copy(amountText = formatCentimesInput(nextC))
                                        },
                                        modifier = Modifier.testTag("split_fill_remainder_$index")
                                    ) {
                                        Text(
                                            text = ui.splitAssignRemainderBtn,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (rows.size > 2) {
                                    IconButton(
                                        onClick = { rows.removeAt(index) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("split_delete_row_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = ui.splitRemoveBtn,
                                            tint = AccentCoral
                                        )
                                    }
                                }
                            }
                        }

                        // Category horizontal chip selector
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            envelopes.forEach { env ->
                                val label = env.localizedName(lang)
                                FilterChip(
                                    selected = row.envelopeKey == env.key,
                                    onClick = {
                                        rows[index] = row.copy(
                                            envelopeKey = env.key,
                                            categoryName = label
                                        )
                                    },
                                    label = { Text(label.take(18), fontSize = 12.sp) },
                                    modifier = Modifier.testTag("split_row_${index}_cat_${env.key}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = row.amountText,
                                onValueChange = { txt ->
                                    rows[index] = row.copy(amountText = txt.take(14))
                                },
                                label = { Text("${ui.splitAmountLabel} ($cur)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("split_amount_input_$index")
                            )
                            OutlinedTextField(
                                value = row.note,
                                onValueChange = { txt ->
                                    rows[index] = row.copy(note = txt.take(80))
                                },
                                label = { Text(ui.splitNotePlaceholder) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .testTag("split_note_input_$index")
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val usedKeys = rows.map { it.envelopeKey }.toSet()
                    val nextEnv = envelopes.firstOrNull { it.key !in usedKeys } ?: envelopes.firstOrNull()
                    val nextKey = nextEnv?.key ?: "autre"
                    val nextName = nextEnv?.localizedName(lang) ?: nextKey
                    rows.add(
                        EditableSplitRow(
                            id = "sp_${UUID.randomUUID()}",
                            envelopeKey = nextKey,
                            categoryName = nextName,
                            amountText = if (remainingCentimes > 0L) formatCentimesInput(remainingCentimes) else "",
                            note = ""
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("split_add_line_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(ui.splitAddLineBtn, fontWeight = FontWeight.Bold)
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("split_cancel_btn")
                ) {
                    Text(ui.splitCancelBtn, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        if (validation is SplitValidationResult.Valid) {
                            onApplySplits(parsedSplitItems)
                            onDismiss()
                        }
                    },
                    enabled = validation is SplitValidationResult.Valid,
                    modifier = Modifier
                        .weight(1.4f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("split_save_btn")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(ui.splitSaveBtn, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Inline Tag Chips + Autocomplete Selector (Transaction Editor)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InlineTagSelectorSection(
    selectedTags: List<TagItem>,
    availableTags: List<TagItem>,
    lang: String,
    onAddTag: (TagItem) -> Unit,
    onRemoveTag: (TagItem) -> Unit,
    onCreateTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ui = remember(lang) { splitAndTagStringsFor(lang) }
    var query by remember { mutableStateOf("") }
    val normalizedQuery = TagNormalizer.normalizeKey(query)
    val displayQuery = TagNormalizer.normalizeDisplayName(query)
    val selectedKeys = remember(selectedTags) {
        selectedTags.map { it.normalizedName.ifBlank { TagNormalizer.normalizeKey(it.name) } }.toSet()
    }
    val matchingSuggestions = remember(availableTags, selectedKeys, normalizedQuery) {
        availableTags.filter { tag ->
            val key = tag.normalizedName.ifBlank { TagNormalizer.normalizeKey(tag.name) }
            key !in selectedKeys && (normalizedQuery.isEmpty() || key.contains(normalizedQuery))
        }.take(8)
    }
    val exactExistingMatch = remember(availableTags, normalizedQuery) {
        if (normalizedQuery.isEmpty()) null
        else availableTags.firstOrNull {
            it.normalizedName.ifBlank { TagNormalizer.normalizeKey(it.name) } == normalizedQuery
        }
    }
    val canCreateNew = displayQuery.isNotEmpty() &&
        normalizedQuery !in selectedKeys &&
        exactExistingMatch == null

    fun submitCurrentQuery() {
        if (exactExistingMatch != null && normalizedQuery !in selectedKeys) {
            onAddTag(exactExistingMatch)
            query = ""
        } else if (canCreateNew) {
            onCreateTag(displayQuery)
            query = ""
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inline_tag_selector_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Tag,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = ui.tagsSectionTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (selectedTags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selected_tags_flow"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                selectedTags.forEach { tag ->
                    val tagColor = parseTagColorOrFallback(tag.colorHex, MaterialTheme.colorScheme.primary)
                    InputChip(
                        selected = true,
                        onClick = { onRemoveTag(tag) },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(tagColor)
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = ui.tagDeleteConfirmBtn,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "#${tag.name}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        modifier = Modifier.testTag("selected_tag_chip_${tag.normalizedName}")
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(TagNormalizer.MAX_TAG_LENGTH + 4) },
            placeholder = { Text(ui.tagInputPlaceholder, fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submitCurrentQuery() }),
            trailingIcon = {
                if (canCreateNew || (exactExistingMatch != null && normalizedQuery !in selectedKeys)) {
                    IconButton(
                        onClick = { submitCurrentQuery() },
                        modifier = Modifier.testTag("inline_tag_add_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = ui.tagNewBtn,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inline_tag_input")
        )

        if (canCreateNew || matchingSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("inline_tag_suggestions_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canCreateNew) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            onCreateTag(displayQuery)
                            query = ""
                        },
                        label = {
                            Text(
                                text = ui.tagCreateFormat(displayQuery),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        },
                        modifier = Modifier.testTag("inline_tag_create_chip")
                    )
                }
                matchingSuggestions.forEach { tag ->
                    val tagColor = parseTagColorOrFallback(tag.colorHex, MaterialTheme.colorScheme.primary)
                    FilterChip(
                        selected = false,
                        onClick = {
                            onAddTag(tag)
                            query = ""
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(tagColor)
                            )
                        },
                        label = {
                            Text(
                                text = "#${tag.name}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        modifier = Modifier.testTag("inline_tag_suggestion_${tag.normalizedName}")
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Settings -> Tag Manager Bottom Sheet (Create, Rename, Recolor, Delete)
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManagerBottomSheet(
    tags: List<TagItem>,
    allTransactions: List<TransactionItem>,
    lang: String,
    onCreateTag: (name: String, colorHex: String) -> Unit,
    onRenameOrUpdateTag: (tagId: String, newName: String, newColorHex: String) -> Unit,
    onDeleteTag: (tagId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val ui = remember(lang) { splitAndTagStringsFor(lang) }
    val usageCountByTagId = remember(allTransactions) {
        val counts = mutableMapOf<String, Int>()
        allTransactions.forEach { tx ->
            tx.tags.forEach { t ->
                counts[t.id] = (counts[t.id] ?: 0) + 1
            }
        }
        counts
    }

    var editingTag by remember { mutableStateOf<TagItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDeleteTag by remember { mutableStateOf<TagItem?>(null) }

    if (showCreateDialog || editingTag != null) {
        val target = editingTag
        var nameInput by remember(target) { mutableStateOf(target?.name ?: "") }
        var selectedColor by remember(target) {
            mutableStateOf(target?.colorHex ?: TagNormalizer.DEFAULT_COLOR_HEX)
        }
        val cleanPreview = TagNormalizer.normalizeDisplayName(nameInput)

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingTag = null
            },
            modifier = Modifier.testTag("tag_editor_dialog"),
            title = {
                Text(
                    text = if (target == null) ui.tagCreateTitle else ui.tagEditTitle,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(TagNormalizer.MAX_TAG_LENGTH + 4) },
                        label = { Text(ui.tagNameLabel) },
                        supportingText = if (cleanPreview.isNotEmpty()) {
                            { Text("#$cleanPreview", fontWeight = FontWeight.Bold) }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tag_dialog_name_input")
                    )

                    Text(
                        text = ui.tagColorLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TagNormalizer.TAG_COLOR_PALETTE.forEach { hex ->
                            val swatchColor = parseTagColorOrFallback(hex, MaterialTheme.colorScheme.primary)
                            val isSelected = selectedColor.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = hex }
                                    .testTag("tag_color_swatch_$hex"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (cleanPreview.isNotEmpty()) {
                            if (target == null) {
                                onCreateTag(cleanPreview, selectedColor)
                            } else {
                                onRenameOrUpdateTag(target.id, cleanPreview, selectedColor)
                            }
                            showCreateDialog = false
                            editingTag = null
                        }
                    },
                    enabled = cleanPreview.isNotEmpty(),
                    modifier = Modifier.testTag("tag_dialog_save_btn")
                ) {
                    Text(ui.saveBtn, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateDialog = false
                        editingTag = null
                    },
                    modifier = Modifier.testTag("tag_dialog_cancel_btn")
                ) {
                    Text(ui.cancelBtn)
                }
            }
        )
    }

    pendingDeleteTag?.let { delTag ->
        val count = usageCountByTagId[delTag.id] ?: 0
        AlertDialog(
            onDismissRequest = { pendingDeleteTag = null },
            modifier = Modifier.testTag("tag_delete_confirm_dialog"),
            title = { Text(ui.tagDeleteTitle, fontWeight = FontWeight.ExtraBold) },
            text = { Text(ui.tagDeleteBodyFormat(delTag.name, count)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTag(delTag.id)
                        pendingDeleteTag = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("tag_delete_confirm_btn")
                ) {
                    Text(ui.tagDeleteConfirmBtn, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTag = null }) {
                    Text(ui.cancelBtn)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("tag_manager_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        imageVector = Icons.Default.Label,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = ui.tagManagerTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = ui.tagManagerSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("tag_manager_new_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(ui.tagNewBtn, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (tags.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_manager_empty_state")
                ) {
                    Text(
                        text = ui.tagManagerEmpty,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { tag ->
                        val tagColor = parseTagColorOrFallback(tag.colorHex, MaterialTheme.colorScheme.primary)
                        val count = usageCountByTagId[tag.id] ?: 0
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tag_manager_row_${tag.normalizedName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(tagColor)
                                    )
                                    Column {
                                        Text(
                                            text = "#${tag.name}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ui.tagUsageCountFormat(count),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { editingTag = tag },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("tag_manager_edit_${tag.normalizedName}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = ui.tagEditTitle,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteTag = tag },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("tag_manager_delete_${tag.normalizedName}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = ui.tagDeleteConfirmBtn,
                                            tint = AccentCoral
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

// ---------------------------------------------------------------------------
// 4. Compact Split + Tags Pill Row for History Transaction Rows
// ---------------------------------------------------------------------------

@Composable
fun TransactionSplitAndTagsBadgesRow(
    tx: TransactionItem,
    lang: String,
    modifier: Modifier = Modifier
) {
    if (!tx.isSplit && tx.tags.isEmpty()) return
    val ui = remember(lang) { splitAndTagStringsFor(lang) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (tx.isSplit) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("tx_split_badge_${tx.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CallSplit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = ui.splitBadgeFormat(tx.splits.size),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        val visibleTags = tx.tags.take(3)
        visibleTags.forEach { tag ->
            val tagColor = parseTagColorOrFallback(tag.colorHex, MaterialTheme.colorScheme.secondary)
            Surface(
                shape = CircleShape,
                color = tagColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tagColor.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("tx_tag_pill_${tx.id}_${tag.normalizedName}")
            ) {
                Text(
                    text = "#${tag.name}",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = tagColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        val overflowCount = tx.tags.size - visibleTags.size
        if (overflowCount > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = "+$overflowCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
