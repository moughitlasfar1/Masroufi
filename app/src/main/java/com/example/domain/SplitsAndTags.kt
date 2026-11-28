package com.example.domain

import com.masroufi.core.Money
import java.util.Locale

/**
 * A single category/envelope allocation line belonging to a parent expense or income transaction.
 * Transfers are strictly excluded from splits.
 * All amounts use exact `Long` centimes via [Money] — zero `Float`/`Double`.
 */
data class TransactionSplitItem(
    val id: String = "",
    val transactionId: String = "",
    val userId: String = "",
    val envelopeKey: String = "autre",
    val category: String = "autre",
    val amount: Money = Money.ZERO,
    val note: String = "",
    val sortOrder: Int = 0,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

/**
 * User-defined custom tag attachable to any transaction (many-to-many).
 */
data class TagItem(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val normalizedName: String = "",
    val colorHex: String = TagNormalizer.DEFAULT_COLOR_HEX,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

/**
 * Join link between a transaction and a tag for backup/restore and repository mapping.
 */
data class TransactionTagLink(
    val transactionId: String,
    val tagId: String,
    val userId: String = ""
)

/**
 * Unicode-safe normalization for custom tags across French, Arabic, Darija, and English.
 *
 * Guarantees:
 * - Strips one or more leading `#` characters (including spaces before/after `#`).
 * - Trims leading/trailing whitespace and collapses internal whitespace sequences into a single space.
 * - Produces a deterministic lowercase [normalizeKey] for case-insensitive uniqueness while keeping
 *   clean display casing in [normalizeDisplayName].
 * - Builds FTS4-ready `tagsText` without `#` prefixes so queries match cleanly with or without `#`.
 */
object TagNormalizer {

    const val MAX_TAG_LENGTH = 40
    const val DEFAULT_COLOR_HEX = "#3B82F6"

    val TAG_COLOR_PALETTE: List<String> = listOf(
        "#3B82F6", // Majorelle Blue
        "#10B981", // Emerald
        "#F59E0B", // Amber
        "#EF4444", // Coral Red
        "#8B5CF6", // Violet
        "#EC4899", // Rose
        "#06B6D4", // Cyan
        "#64748B"  // Slate
    )

    private val LEADING_HASH_AND_SPACE = Regex("^[\\s#]+")
    private val MULTI_WHITESPACE = Regex("\\s+")
    private val COLOR_HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

    /**
     * Strips leading `#` symbols, trims, and collapses internal whitespace into single spaces.
     */
    fun normalizeDisplayName(raw: String): String {
        val withoutLeadingHashes = raw.replace(LEADING_HASH_AND_SPACE, "")
        return withoutLeadingHashes
            .trim()
            .replace(MULTI_WHITESPACE, " ")
            .take(MAX_TAG_LENGTH)
    }

    /**
     * Normalized uniqueness key (Unicode-safe lowercase after stripping `#` and collapsing spaces).
     */
    fun normalizeKey(raw: String): String {
        return normalizeDisplayName(raw).lowercase(Locale.ROOT)
    }

    fun isValidTagName(raw: String): Boolean = normalizeKey(raw).isNotEmpty()

    fun sanitizeColorHex(raw: String?): String {
        val candidate = raw?.trim().orEmpty()
        return if (COLOR_HEX_REGEX.matches(candidate)) candidate.uppercase(Locale.ROOT) else DEFAULT_COLOR_HEX
    }

    /**
     * Builds the space-separated FTS4 `tagsText` column value stored on `transactions`
     * so `transactions_fts` indexes every attached tag cleanly without `#` symbols.
     */
    fun buildFtsTagsText(tags: Collection<TagItem>): String {
        if (tags.isEmpty()) return ""
        val tokens = LinkedHashSet<String>()
        for (tag in tags.sortedBy { it.normalizedName.ifBlank { normalizeKey(it.name) } }) {
            val clean = normalizeDisplayName(tag.name)
            if (clean.isNotEmpty()) {
                tokens.add(clean)
            }
            val norm = normalizeKey(tag.normalizedName.ifBlank { tag.name })
            if (norm.isNotEmpty()) {
                tokens.add(norm)
            }
        }
        return tokens.joinToString(" ").take(500)
    }

    /**
     * Builds FTS4 `tagsText` directly from raw tag name strings.
     */
    fun buildFtsTagsTextFromNames(names: Collection<String>): String {
        if (names.isEmpty()) return ""
        val tokens = LinkedHashSet<String>()
        for (raw in names) {
            val clean = normalizeDisplayName(raw)
            if (clean.isNotEmpty()) {
                tokens.add(clean)
                tokens.add(clean.lowercase(Locale.ROOT))
            }
        }
        return tokens.joinToString(" ").take(500)
    }
}

/**
 * Exact `Long`-centimes validation outcome for split transactions.
 */
sealed class SplitValidationResult {
    data object Valid : SplitValidationResult()
    data object TransfersNotAllowed : SplitValidationResult()
    data object CannotConvertSplitToTransferWithoutClearing : SplitValidationResult()
    data object MinimumTwoSplitsRequired : SplitValidationResult()
    data object NonPositiveSplitAmount : SplitValidationResult()
    data class SumMismatch(
        val parentCentimes: Long,
        val splitsSumCentimes: Long,
        val deltaCentimes: Long
    ) : SplitValidationResult()

    val isValid: Boolean get() = this is Valid
}

/**
 * Enforces exact `Long`-centimes split invariants (zero `Double`/`Float`).
 *
 * Invariants:
 * 1. Transfers (`transfer`, `transfer_out`, `transfer_in`) can NEVER have splits.
 * 2. Converting an existing split transaction to a transfer type is blocked unless
 *    `explicitlyClearSplitsForTransfer = true`.
 * 3. When splits are present, there must be at least 2 rows, every row must have
 *    `amountCentimes > 0L`, and `SUM(splits.amountCentimes) == parentAmountCentimes`.
 */
object SplitTransactionValidator {

    val TRANSFER_TYPES: Set<String> = setOf("transfer", "transfer_out", "transfer_in")

    fun isTransferType(txType: String): Boolean = txType.trim().lowercase(Locale.ROOT) in TRANSFER_TYPES

    fun validateCentimes(
        txType: String,
        parentAmountCentimes: Long,
        splitAmountsCentimes: List<Long>,
        existingHadSplits: Boolean = false,
        explicitlyClearSplitsForTransfer: Boolean = false
    ): SplitValidationResult {
        val isTransfer = isTransferType(txType)
        if (isTransfer) {
            if (splitAmountsCentimes.isNotEmpty()) {
                return SplitValidationResult.TransfersNotAllowed
            }
            if (existingHadSplits && !explicitlyClearSplitsForTransfer) {
                return SplitValidationResult.CannotConvertSplitToTransferWithoutClearing
            }
            return SplitValidationResult.Valid
        }

        if (splitAmountsCentimes.isEmpty()) {
            return SplitValidationResult.Valid
        }

        if (splitAmountsCentimes.size < 2) {
            return SplitValidationResult.MinimumTwoSplitsRequired
        }

        var sum = 0L
        for (amt in splitAmountsCentimes) {
            if (amt <= 0L) {
                return SplitValidationResult.NonPositiveSplitAmount
            }
            sum += amt
        }

        if (sum != parentAmountCentimes) {
            return SplitValidationResult.SumMismatch(
                parentCentimes = parentAmountCentimes,
                splitsSumCentimes = sum,
                deltaCentimes = parentAmountCentimes - sum
            )
        }

        return SplitValidationResult.Valid
    }

    fun validate(
        txType: String,
        parentAmount: Money,
        splits: List<TransactionSplitItem>,
        existingHadSplits: Boolean = false,
        explicitlyClearSplitsForTransfer: Boolean = false
    ): SplitValidationResult = validateCentimes(
        txType = txType,
        parentAmountCentimes = parentAmount.centimes,
        splitAmountsCentimes = splits.map { it.amount.centimes },
        existingHadSplits = existingHadSplits,
        explicitlyClearSplitsForTransfer = explicitlyClearSplitsForTransfer
    )

    fun remainingCentimes(parentAmount: Money, splits: List<TransactionSplitItem>): Long {
        val allocated = splits.fold(0L) { acc, item -> acc + item.amount.centimes }
        return parentAmount.centimes - allocated
    }

    fun requireValidCentimes(
        txType: String,
        parentAmountCentimes: Long,
        splitAmountsCentimes: List<Long>,
        existingHadSplits: Boolean = false,
        explicitlyClearSplitsForTransfer: Boolean = false
    ) {
        when (
            val result = validateCentimes(
                txType = txType,
                parentAmountCentimes = parentAmountCentimes,
                splitAmountsCentimes = splitAmountsCentimes,
                existingHadSplits = existingHadSplits,
                explicitlyClearSplitsForTransfer = explicitlyClearSplitsForTransfer
            )
        ) {
            is SplitValidationResult.Valid -> Unit
            is SplitValidationResult.TransfersNotAllowed -> throw IllegalArgumentException(
                "Les transferts entre comptes ne peuvent pas être ventilés par catégorie."
            )
            is SplitValidationResult.CannotConvertSplitToTransferWithoutClearing -> throw IllegalArgumentException(
                "Effacez explicitement la ventilation avant de convertir cette opération en transfert."
            )
            is SplitValidationResult.MinimumTwoSplitsRequired -> throw IllegalArgumentException(
                "Une opération ventilée nécessite au moins 2 catégories."
            )
            is SplitValidationResult.NonPositiveSplitAmount -> throw IllegalArgumentException(
                "Chaque part ventilée doit avoir un montant strictement positif."
            )
            is SplitValidationResult.SumMismatch -> throw IllegalArgumentException(
                "La somme des parts (${result.splitsSumCentimes} centimes) doit égaler le montant total (${result.parentCentimes} centimes)."
            )
        }
    }
}
