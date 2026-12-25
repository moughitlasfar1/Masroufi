package com.example.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DefaultCategoryResolver
import com.example.data.EnvelopeConfig
import com.example.data.TransactionItem
import com.example.domain.AppStrings
import com.example.domain.PayCycleEngine
import com.example.ui.dashboard.AdvancedTransactionFilterSheet
import com.example.ui.dashboard.insightsStringsFor
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.ExpressiveGlassCard
import com.example.ui.theme.ExpressiveGlassSurface
import com.example.ui.theme.distinctEnvelopeColor
import com.example.ui.theme.semanticExpenseColor
import com.example.ui.theme.semanticIncomeColor
import com.example.ui.theme.semanticTransferColor
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.example.ui.theme.subtleBorderColor
import com.example.ui.theme.tabular
import com.masroufi.core.Money
import com.masroufi.core.sumMoney
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    state: DashboardState,
    strings: AppStrings,
    onUpdateFilter: ((FilterState) -> FilterState) -> Unit,
    onEditTransaction: (TransactionItem) -> Unit,
    onDeleteTransaction: (TransactionItem) -> Unit,
    onDuplicateTransaction: (TransactionItem) -> Unit = {},
    onShareJson: (String) -> Unit = {},
    onCopyJson: (String) -> Unit = {},
    onShareCsv: () -> Unit = {},
    onOpenRestoreModal: () -> Unit = {},
    onExportJsonFile: (String) -> Unit = {},
    onExportCsvFile: () -> Unit = {},
    onImportJsonFile: () -> Unit = {},
    onClearClipboard: () -> Unit = {},
    hasRollbackSnapshot: Boolean = false,
    onRollbackRestore: () -> Unit = {},
    onAddFirstTransaction: () -> Unit = {},
    onOpenStatementImport: () -> Unit = {}
) {
    val context = LocalContext.current
    val cur = state.customPrefs.currencySymbol.ifBlank { "DH" }
    val hide = state.hideAmounts
    val lang = state.profile.language

    val uiPrefs = remember(context) {
        context.getSharedPreferences("masroufi_ui_prefs", Context.MODE_PRIVATE)
    }
    var swipeHintDismissed by remember {
        mutableStateOf(uiPrefs.getBoolean("swipe_hint_dismissed", false))
    }
    fun dismissSwipeHint() {
        if (!swipeHintDismissed) {
            swipeHintDismissed = true
            uiPrefs.edit().putBoolean("swipe_hint_dismissed", true).apply()
        }
    }

    val hasActiveFilter = state.filterState.hasAnyActiveFilter
    val activeAdvancedCount = state.filterState.activeAdvancedFilterCount
    val insightsUi = remember(lang) { insightsStringsFor(lang) }
    var searchExpanded by remember { mutableStateOf(hasActiveFilter) }
    var showAdvancedFilterSheet by remember { mutableStateOf(false) }
    // Tesler's Law single-open accordion: day groups start collapsed with live count + net badges,
    // and auto-expand automatically when a search or filter is active.
    var expandedDayGroupKey by rememberSaveable { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current

    val todayIso = remember { PayCycleEngine.todayIso() }
    val groupedByDay = remember(state.filteredHistory) {
        state.filteredHistory
            .groupBy { it.isoDate.ifBlank { todayIso } }
            .entries
            .sortedByDescending { it.key }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("history_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "history_top_header") {
                val isDark = state.profile.isDarkTheme
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.historyTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("history_title_text")
                            )
                            Text(
                                text = PayCycleEngine.formatCycleRangeFriendly(
                                    state.activeWindow.startIso,
                                    state.activeWindow.endIso,
                                    lang
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val importBtnLabel = remember(lang) {
                                com.masroufi.importer.domain.ImporterStrings.forLang(lang).importStatementBtn
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, subtleBorderColor(isDark)),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { onOpenStatementImport() }
                                    .testTag("history_import_statement_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FileUpload,
                                        contentDescription = importBtnLabel,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = importBtnLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (searchExpanded || hasActiveFilter) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (searchExpanded || hasActiveFilter) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    } else {
                                        subtleBorderColor(isDark)
                                    }
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(CircleShape)
                                    .clickable { searchExpanded = !searchExpanded }
                                    .testTag("history_search_toggle_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FilterList,
                                        contentDescription = strings.searchHint,
                                        tint = if (searchExpanded || hasActiveFilter) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "${state.filteredHistory.size} op.",
                                        style = MaterialTheme.typography.labelSmall.tabular,
                                        color = if (searchExpanded || hasActiveFilter) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Always-visible high-contrast search bar (Level-2 surface with crisp foreground & icon)
                    OutlinedTextField(
                        value = state.filterState.searchQuery,
                        onValueChange = { q -> onUpdateFilter { it.copy(searchQuery = q) } },
                        placeholder = {
                            Text(
                                text = strings.searchHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = strings.searchHint,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (state.filterState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onUpdateFilter { it.copy(searchQuery = "") } }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = strings.closeDesc,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = subtleBorderColor(isDark),
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_search_input")
                    )

                    AnimatedVisibility(visible = searchExpanded) {
                        ExpressiveGlassSurface(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_thumb_filter_bar")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = state.filterState.selectedCategoryKey == "all",
                                    onClick = { onUpdateFilter { it.copy(selectedCategoryKey = "all") } },
                                    label = { Text(strings.filterAll, fontSize = 12.sp) }
                                )
                                state.envelopes.forEach { env ->
                                    FilterChip(
                                        selected = state.filterState.selectedCategoryKey == env.config.key,
                                        onClick = { onUpdateFilter { it.copy(selectedCategoryKey = env.config.key) } },
                                        label = {
                                            Text(env.config.localizedName(state.profile.language), fontSize = 12.sp)
                                        }
                                    )
                                }
                                FilterChip(
                                    selected = state.filterState.selectedAccountId == "all",
                                    onClick = { onUpdateFilter { it.copy(selectedAccountId = "all") } },
                                    label = { Text(strings.allAccountsLabel, fontSize = 12.sp) }
                                )
                                state.accounts.forEach { acc ->
                                    FilterChip(
                                        selected = state.filterState.selectedAccountId == acc.account.id,
                                        onClick = { onUpdateFilter { it.copy(selectedAccountId = acc.account.id) } },
                                        label = { Text(acc.account.name.take(14), fontSize = 12.sp) }
                                    )
                                }
                            }

                            if (state.tags.isNotEmpty()) {
                                val splitTagUi = remember(lang) { splitAndTagStringsFor(lang) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("history_tag_filter_row"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = state.filterState.selectedTagId == null,
                                        onClick = { onUpdateFilter { it.copy(selectedTagId = null) } },
                                        label = { Text(splitTagUi.tagFilterAll, fontSize = 12.sp) }
                                    )
                                    state.tags.forEach { tag ->
                                        val isSel = state.filterState.selectedTagId == tag.id
                                        FilterChip(
                                            selected = isSel,
                                            onClick = {
                                                onUpdateFilter { curF ->
                                                    curF.copy(selectedTagId = if (isSel) null else tag.id)
                                                }
                                            },
                                            label = { Text("#${tag.name}", fontSize = 12.sp) },
                                            modifier = Modifier.testTag("history_tag_filter_${tag.normalizedName}")
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = activeAdvancedCount > 0,
                                    onClick = { showAdvancedFilterSheet = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = insightsUi.filtersBtnLabel,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (activeAdvancedCount > 0) {
                                                "${insightsUi.filtersBtnLabel} ($activeAdvancedCount)"
                                            } else {
                                                insightsUi.filtersBtnLabel
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    modifier = Modifier.testTag("history_advanced_filters_btn")
                                )
                                if (hasActiveFilter) {
                                    FilterChip(
                                        selected = false,
                                        onClick = { onUpdateFilter { FilterState() } },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = insightsUi.clearFiltersLabel,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = insightsUi.clearFiltersLabel,
                                                fontSize = 12.sp
                                            )
                                        },
                                        modifier = Modifier.testTag("history_clear_filters_btn")
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            if (state.filteredHistory.isNotEmpty() && !swipeHintDismissed) {
                item(key = "swipe_hint_pill") {
                    ExpressiveGlassSurface(
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = { dismissSwipeHint() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_swipe_hint")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Swipe,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when (lang) {
                                    "ar" -> "اسحب يميناً للتكرار · يساراً للحذف · اضغط للتعديل"
                                    "darija" -> "جر لليمين باش تكرر · لليسار باش تمسح · ورك باش تبدل"
                                    "en" -> "Swipe right to duplicate · left to delete · tap to edit"
                                    else -> "Glissez à droite pour dupliquer · à gauche pour supprimer"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = strings.closeDesc,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            } else if (state.filteredHistory.isEmpty() && state.upcomingTransactions.isEmpty()) {
                item(key = "empty_history_state") {
                    ExpressiveGlassCard(
                        cornerRadius = 26.dp,
                        accentRimColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_empty_state_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.emptyHomeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.emptyHomeSub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onAddFirstTransaction,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.testTag("empty_history_add_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.btnAddAction, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (state.upcomingTransactions.isNotEmpty()) {
                val upcomingExpenses = state.upcomingTransactions.filter { it.type == "expense" }.sumMoney { it.amount }
                val isDark = state.profile.isDarkTheme
                val expColor = semanticExpenseColor(isDark)
                val isUpcomingExpanded = hasActiveFilter || expandedDayGroupKey == "__upcoming__"
                item(key = "upcoming_header") {
                    val chevronRot by animateFloatAsState(
                        targetValue = if (isUpcomingExpanded) 180f else 0f,
                        label = "upcoming_chevron"
                    )
                    ExpressiveGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        accentBorderColor = if (isUpcomingExpanded) AccentAmber else AccentAmber.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expandedDayGroupKey = if (expandedDayGroupKey == "__upcoming__") null else "__upcoming__"
                            }
                            .testTag("history_upcoming_header")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.upcomingGroupTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AccentAmber
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = AccentAmber.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${state.upcomingTransactions.size} op.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentAmber,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (hide) "•••• $cur" else "-${PayCycleEngine.formatDh(upcomingExpenses)} $cur",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = expColor,
                                    modifier = Modifier.testTag("history_upcoming_total")
                                )
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = strings.upcomingGroupTitle,
                                    tint = AccentAmber,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .rotate(chevronRot)
                                )
                            }
                        }
                    }
                }
                if (isUpcomingExpanded) {
                    items(state.upcomingTransactions, key = { "upcoming_${it.id}" }) { tx ->
                        val accountName = state.accounts.find { it.account.id == tx.accountId }?.account?.name ?: "Cash"
                        SwipeableTransactionRow(
                            tx = tx,
                            accountName = accountName,
                            currencySymbol = cur,
                            hideAmounts = hide,
                            lang = lang,
                            todayIso = todayIso,
                            envelopes = state.envelopes.map { it.config },
                            isDarkTheme = state.profile.isDarkTheme,
                            deleteLabel = strings.deleteBtn,
                            duplicateLabel = when (lang) {
                                "ar" -> "تكرار"
                                "darija" -> "عاودها"
                                "en" -> "Duplicate"
                                else -> "Dupliquer"
                            },
                            onEditTransaction = { onEditTransaction(tx) },
                            onDuplicateTransaction = {
                                dismissSwipeHint()
                                onDuplicateTransaction(tx)
                            },
                            onDeleteTransaction = {
                                dismissSwipeHint()
                                onDeleteTransaction(tx)
                            }
                        )
                    }
                }
            }

            groupedByDay.forEach { (dayIso, dayTxs) ->
                val dayExpenses = dayTxs.filter { it.type == "expense" }.sumMoney { it.amount }
                val dayIncomes = dayTxs.filter { it.type == "income" }.sumMoney { it.amount }
                val dayNet = dayIncomes - dayExpenses
                val isDark = state.profile.isDarkTheme
                val incColor = semanticIncomeColor(isDark)
                val expColor = semanticExpenseColor(isDark)
                val totalLabel = if (hide) {
                    "•••• $cur"
                } else if (dayExpenses.isPositive && dayIncomes == Money.ZERO) {
                    "-${PayCycleEngine.formatDh(dayExpenses)} $cur"
                } else if (!dayNet.isNegative) {
                    "+${PayCycleEngine.formatDh(dayNet)} $cur"
                } else {
                    "-${PayCycleEngine.formatDh(dayNet.abs())} $cur"
                }
                val totalColor = if (dayNet.isPositive && dayExpenses == Money.ZERO) incColor else expColor
                val isSmallDayGroup = dayTxs.size <= 3
                val isDayExpanded = isSmallDayGroup || hasActiveFilter || expandedDayGroupKey == dayIso

                item(key = "day_header_$dayIso") {
                    if (isSmallDayGroup) {
                        // Clean flat date header directly above 1–3 operations (no collapsed accordion clutter)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                                .testTag("history_day_header_$dayIso"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = PayCycleEngine.formatFriendlyDate(dayIso, lang, todayIso),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = totalLabel,
                                style = MaterialTheme.typography.labelLarge.tabular,
                                fontWeight = FontWeight.ExtraBold,
                                color = totalColor,
                                maxLines = 1,
                                modifier = Modifier.testTag("history_day_total_$dayIso")
                            )
                        }
                    } else {
                        val chevronRot by animateFloatAsState(
                            targetValue = if (isDayExpanded) 180f else 0f,
                            label = "day_chevron_$dayIso"
                        )
                        ExpressiveGlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            containerColor = if (isDayExpanded) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    expandedDayGroupKey = if (expandedDayGroupKey == dayIso) null else dayIso
                                }
                                .testTag("history_day_header_$dayIso")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = PayCycleEngine.formatFriendlyDate(dayIso, lang, todayIso),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = "${dayTxs.size} op.",
                                            style = MaterialTheme.typography.labelSmall.tabular,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = totalLabel,
                                        style = MaterialTheme.typography.labelLarge.tabular,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = totalColor,
                                        modifier = Modifier.testTag("history_day_total_$dayIso")
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ExpandMore,
                                        contentDescription = PayCycleEngine.formatFriendlyDate(dayIso, lang, todayIso),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .rotate(chevronRot)
                                    )
                                }
                            }
                        }
                    }
                }

                if (isDayExpanded) {
                    items(dayTxs, key = { it.id }) { tx ->
                        val accountName = state.accounts.find { it.account.id == tx.accountId }?.account?.name ?: "Cash"
                        SwipeableTransactionRow(
                            tx = tx,
                            accountName = accountName,
                            currencySymbol = cur,
                            hideAmounts = hide,
                            lang = lang,
                            todayIso = todayIso,
                            envelopes = state.envelopes.map { it.config },
                            isDarkTheme = state.profile.isDarkTheme,
                            deleteLabel = strings.deleteBtn,
                            duplicateLabel = when (lang) {
                                "ar" -> "تكرار"
                                "darija" -> "عاودها"
                                "en" -> "Duplicate"
                                else -> "Dupliquer"
                            },
                            onEditTransaction = { onEditTransaction(tx) },
                            onDuplicateTransaction = {
                                dismissSwipeHint()
                                onDuplicateTransaction(tx)
                            },
                            onDeleteTransaction = {
                                dismissSwipeHint()
                                onDeleteTransaction(tx)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAdvancedFilterSheet) {
        AdvancedTransactionFilterSheet(
            state = state,
            onApplyFilter = onUpdateFilter,
            onResetAll = { onUpdateFilter { FilterState() } },
            onDismiss = { showAdvancedFilterSheet = false }
        )
    }
}

@Composable
internal fun SwipeableTransactionRow(
    tx: TransactionItem,
    accountName: String,
    currencySymbol: String,
    hideAmounts: Boolean,
    lang: String = "fr",
    todayIso: String = PayCycleEngine.todayIso(),
    envelopes: List<EnvelopeConfig> = emptyList(),
    isDarkTheme: Boolean = false,
    deleteLabel: String,
    duplicateLabel: String = "Dupliquer",
    onEditTransaction: () -> Unit,
    onDuplicateTransaction: () -> Unit = {},
    onDeleteTransaction: () -> Unit
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val thresholdPx = with(density) { 88.dp.toPx() }
    val maxDragPx = with(density) { 140.dp.toPx() }
    var rawOffsetX by remember(tx.id) { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(targetValue = rawOffsetX, label = "txSwipeOffset")

    val resolvedCategoryDisplay = remember(tx.category, tx.envelopeKey, lang, envelopes) {
        tx.localizedCategory(lang, envelopes)
    }
    val friendlyDate = remember(tx.isoDate, lang, todayIso) {
        PayCycleEngine.formatFriendlyDate(tx.isoDate, lang, todayIso)
    }
    val amountColor = when (tx.type) {
        "income" -> semanticIncomeColor(isDarkTheme)
        "transfer", "transfer_out", "transfer_in" -> semanticTransferColor(isDarkTheme)
        else -> semanticExpenseColor(isDarkTheme)
    }
    val catAccent = distinctEnvelopeColor(tx.envelopeKey.ifBlank { tx.category }, isDarkTheme)
    val prefix = when (tx.type) {
        "income" -> "+"
        "transfer", "transfer_out", "transfer_in" -> "⇄ "
        else -> "-"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
    ) {
        val isSwipingRight = animatedOffsetX > 8f
        val isSwipingLeft = animatedOffsetX < -8f
        if (isSwipingRight || isSwipingLeft) {
            val bgColor = if (isSwipingRight) AccentEmerald.copy(alpha = 0.24f) else AccentCoral.copy(alpha = 0.24f)
            val contentColor = if (isSwipingRight) AccentEmerald else AccentCoral
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = if (isSwipingRight) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isSwipingRight) Icons.Default.ContentCopy else Icons.Default.DeleteOutline,
                        contentDescription = if (isSwipingRight) duplicateLabel else deleteLabel,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isSwipingRight) duplicateLabel else deleteLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 1.dp,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                .clip(RoundedCornerShape(20.dp))
                .pointerInput(tx.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            rawOffsetX = (rawOffsetX + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                        },
                        onDragEnd = {
                            when {
                                rawOffsetX >= thresholdPx -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    rawOffsetX = 0f
                                    onDuplicateTransaction()
                                }
                                rawOffsetX <= -thresholdPx -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    rawOffsetX = 0f
                                    onDeleteTransaction()
                                }
                                else -> {
                                    rawOffsetX = 0f
                                }
                            }
                        },
                        onDragCancel = {
                            rawOffsetX = 0f
                        }
                    )
                }
                .clickable { onEditTransaction() }
                .testTag("tx_row_${tx.id}")
        ) {
            val descDisplay = tx.desc.ifBlank { resolvedCategoryDisplay }.let { rawDesc ->
                DefaultCategoryResolver.resolveTransactionCategoryDisplay(
                    rawDesc,
                    tx.envelopeKey,
                    envelopes,
                    lang
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val catVisual = com.example.ui.theme.categoryVisualStyle(
                        "${tx.envelopeKey} ${tx.category} $resolvedCategoryDisplay",
                        isDarkTheme
                    )
                    val badgeBg = when (tx.type) {
                        "income", "transfer", "transfer_out", "transfer_in" -> amountColor.copy(alpha = 0.14f)
                        else -> catVisual.container
                    }
                    val badgeFg = when (tx.type) {
                        "income", "transfer", "transfer_out", "transfer_in" -> amountColor
                        else -> catVisual.foreground
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = catVisual.icon,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = descDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$resolvedCategoryDisplay · $accountName · $friendlyDate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tx.isSplit || tx.tags.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            TransactionSplitAndTagsBadgesRow(tx = tx, lang = lang)
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = if (hideAmounts) "•••• $currencySymbol" else "$prefix${PayCycleEngine.formatDh(tx.amount)} $currencySymbol",
                    style = MaterialTheme.typography.labelLarge,
                    color = amountColor,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
