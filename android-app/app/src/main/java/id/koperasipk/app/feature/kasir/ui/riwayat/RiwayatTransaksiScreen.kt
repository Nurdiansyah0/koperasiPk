package id.koperasipk.app.feature.kasir.ui.riwayat

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiBottomSheet
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.ui.AdminPaginationFooter
import id.koperasipk.app.core.designsystem.statusBadgeVariant
import id.koperasipk.app.feature.kasir.data.RiwayatTransaksiDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiwayatTransaksiScreen(
    viewModel: RiwayatTransaksiViewModel,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var showFilterSheet by remember { mutableStateOf(false) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is RiwayatTransaksiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    if (showDateRangeDialog) {
        val pickerState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val startMs = pickerState.selectedStartDateMillis
                        val endMs = pickerState.selectedEndDateMillis ?: startMs
                        if (startMs != null && endMs != null) {
                            viewModel.onEvent(
                                RiwayatTransaksiEvent.CustomDateRangeSelected(
                                    awal = DateFormatter.formatApiDate(startMs),
                                    akhir = DateFormatter.formatApiDate(endMs),
                                ),
                            )
                        }
                        showDateRangeDialog = false
                        showFilterSheet = false
                    },
                    enabled = pickerState.selectedStartDateMillis != null,
                ) {
                    Text("Terapkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) {
                    Text("Batal")
                }
            },
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        text = "Pilih Rentang Tanggal",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                    )
                },
                modifier = Modifier.height(480.dp),
            )
        }
    }

    if (showFilterSheet) {
        RiwayatFilterBottomSheet(
            selectedDatePreset = state.datePreset,
            selectedPaymentFilter = state.paymentFilter,
            tanggalAwal = state.tanggalAwal,
            tanggalAkhir = state.tanggalAkhir,
            onSelectDatePreset = { preset ->
                if (preset == DateFilterPreset.KUSTOM) {
                    showDateRangeDialog = true
                } else {
                    viewModel.onEvent(RiwayatTransaksiEvent.DatePresetSelected(preset))
                }
            },
            onOpenCalendar = { showDateRangeDialog = true },
            onSelectPayment = { viewModel.onEvent(RiwayatTransaksiEvent.PaymentFilterSelected(it)) },
            onReset = {
                viewModel.onEvent(RiwayatTransaksiEvent.ResetFilters)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false },
        )
    }

    state.selectedReceipt?.let { trx ->
        RiwayatReceiptBottomSheet(
            trx = trx,
            onDismiss = { viewModel.onEvent(RiwayatTransaksiEvent.SelectReceipt(null)) },
            onCopyId = {
                clipboardManager.setText(AnnotatedString("#${trx.resolvedId}"))
                scope.launch {
                    snackbarHostState.showSnackbar("ID Struk #${trx.resolvedId} disalin")
                }
            },
            onShare = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Struk Transaksi #${trx.resolvedId}")
                    putExtra(Intent.EXTRA_TEXT, buildShareReceiptText(trx))
                }
                context.startActivity(Intent.createChooser(intent, "Bagikan Struk"))
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            KoperasiTopBar(
                title = "Riwayat Transaksi",
                subtitle = if (state.totalCount > 0) "${state.totalCount} total transaksi" else null,
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading -> {
                LoadingState(
                    message = "Memuat riwayat transaksi kasir...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.items.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(RiwayatTransaksiEvent.Refresh) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                val groupedItems = remember(state.pagedItems) {
                    state.pagedItems.groupBy { DateFormatter.dateKey(it.createdAt) }
                }

                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(RiwayatTransaksiEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // 1. KPI Summary with Tunai / Non-Tunai Breakdown
                        item(key = "kpi_summary") {
                            RiwayatSummaryCard(
                                totalOmset = state.totalOmsetFiltered,
                                totalTunai = state.totalTunaiFiltered,
                                totalNonTunai = state.totalNonTunaiFiltered,
                                strukCount = state.filteredItems.size,
                            )
                        }

                        // 2. Compact Search + Filter Trigger
                        item(key = "compact_search_filter") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedTextField(
                                        value = state.searchQuery,
                                        onValueChange = { viewModel.onEvent(RiwayatTransaksiEvent.SearchChanged(it)) },
                                        placeholder = { Text("Cari No. ID atau Nama Anggota...") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                        trailingIcon = {
                                            if (state.searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { viewModel.onEvent(RiwayatTransaksiEvent.SearchChanged("")) }) {
                                                    Icon(Icons.Rounded.Clear, contentDescription = "Hapus")
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    )

                                    FilledTonalIconButton(
                                        onClick = { showFilterSheet = true },
                                        modifier = Modifier.size(52.dp),
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (state.activeFilterCount > 0) {
                                                    Badge { Text("${state.activeFilterCount}") }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Filter transaksi",
                                            )
                                        }
                                    }
                                }

                                if (state.activeFilterCount > 0) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (state.datePreset != DateFilterPreset.SEMUA) {
                                            val dateText = if (state.datePreset == DateFilterPreset.KUSTOM && state.tanggalAwal.isNotBlank()) {
                                                "${state.tanggalAwal} s/d ${state.tanggalAkhir}"
                                            } else {
                                                state.datePreset.label
                                            }
                                            InputChip(
                                                selected = true,
                                                onClick = { viewModel.onEvent(RiwayatTransaksiEvent.DatePresetSelected(DateFilterPreset.SEMUA)) },
                                                label = { Text(dateText) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Clear,
                                                        contentDescription = "Hapus filter tanggal",
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                            )
                                        }
                                        if (state.paymentFilter != PaymentFilter.SEMUA) {
                                            InputChip(
                                                selected = true,
                                                onClick = { viewModel.onEvent(RiwayatTransaksiEvent.PaymentFilterSelected(PaymentFilter.SEMUA)) },
                                                label = { Text(state.paymentFilter.label) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Clear,
                                                        contentDescription = "Hapus filter metode",
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Date-grouped Transactions
                        if (state.filteredItems.isEmpty()) {
                            item(key = "empty_riwayat") {
                                EmptyState(
                                    title = "Tidak Ada Transaksi Ditemukan",
                                    description = "Coba ubah filter tanggal atau kata kunci pencarian.",
                                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                    modifier = Modifier.height(220.dp),
                                )
                            }
                        } else {
                            groupedItems.forEach { (dateKey, groupItems) ->
                                val headerTitle = DateFormatter.formatGroupHeaderDate(groupItems.firstOrNull()?.createdAt)
                                val groupSubtotal = groupItems
                                    .filterNot { it.status.equals("batal", ignoreCase = true) }
                                    .sumOf { it.resolvedTotal }

                                item(key = "header_$dateKey") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp, bottom = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = headerTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                        Text(
                                            text = "${groupItems.size} struk • ${CurrencyFormatter.format(groupSubtotal)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                items(
                                    items = groupItems,
                                    key = { it.resolvedId },
                                ) { trx ->
                                    RiwayatTransactionItemCard(
                                        trx = trx,
                                        onClick = {
                                            viewModel.onEvent(RiwayatTransaksiEvent.SelectReceipt(trx))
                                        },
                                    )
                                }
                            }
                        }

                        if (state.isLoadingMore) {
                            item(key = "loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                }
                            }
                        }

                        if (state.effectiveTotalPages > 1) {
                            item(key = "riwayat_pagination") {
                                AdminPaginationFooter(
                                    currentPage = state.currentPage,
                                    totalPages = state.effectiveTotalPages,
                                    totalItems = if (state.lastPage > 1) state.totalCount.coerceAtLeast(state.items.size) else state.filteredItems.size,
                                    onPrevPage = {
                                        viewModel.onEvent(RiwayatTransaksiEvent.ChangePage(state.currentPage - 1))
                                    },
                                    onNextPage = {
                                        viewModel.onEvent(RiwayatTransaksiEvent.ChangePage(state.currentPage + 1))
                                    },
                                    modifier = Modifier.navigationBarsPadding(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiwayatSummaryCard(
    totalOmset: Double,
    totalTunai: Double,
    totalNonTunai: Double,
    strukCount: Int,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = BrandEmeraldDark,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Omset Terfilter",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.format(totalOmset),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = BrandEmeraldDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = "$strukCount",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        Text(
                            text = "Struk",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Payments,
                        contentDescription = null,
                        tint = BrandEmeraldDark,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Tunai: ${CurrencyFormatter.format(totalTunai)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = null,
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Non-Tunai: ${CurrencyFormatter.format(totalNonTunai)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RiwayatTransactionItemCard(
    trx: RiwayatTransaksiDto,
    onClick: () -> Unit,
) {
    val isCancelled = trx.status.equals("batal", ignoreCase = true)
    val style = remember(trx.metodePembayaran) { paymentVisualStyle(trx.metodePembayaran) }
    val itemCountText = if (trx.details.isNotEmpty()) " • ${trx.details.size} item" else ""

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = style.tint.copy(alpha = 0.12f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = style.tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "#${trx.resolvedId} • ${trx.namaAnggota ?: "Pelanggan Toko"}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${DateFormatter.formatTime(trx.createdAt)} • ${trx.metodePembayaran.uppercase()}$itemCountText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = CurrencyFormatter.format(trx.resolvedTotal),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isCancelled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                StatusBadge(
                    text = trx.status.uppercase(),
                    variant = statusBadgeVariant(trx.status),
                )
            }
        }
    }
}

private data class PaymentVisualStyle(
    val icon: ImageVector,
    val tint: Color,
)

private fun paymentVisualStyle(method: String): PaymentVisualStyle {
    return when (method.lowercase()) {
        "cash", "tunai", "potong_tarik_tunai" -> PaymentVisualStyle(Icons.Rounded.Payments, Color(0xFF059669))
        "qr", "qris" -> PaymentVisualStyle(Icons.Rounded.QrCode2, Color(0xFF2563EB))
        "transfer" -> PaymentVisualStyle(Icons.Rounded.AccountBalance, Color(0xFF4F46E5))
        "ewallet", "saldo" -> PaymentVisualStyle(Icons.Rounded.AccountBalanceWallet, Color(0xFF0D9488))
        "hutang" -> PaymentVisualStyle(Icons.Rounded.CreditCard, Color(0xFFD97706))
        else -> PaymentVisualStyle(Icons.AutoMirrored.Rounded.ReceiptLong, Color(0xFF64748B))
    }
}

@Composable
private fun RiwayatFilterBottomSheet(
    selectedDatePreset: DateFilterPreset,
    selectedPaymentFilter: PaymentFilter,
    tanggalAwal: String,
    tanggalAkhir: String,
    onSelectDatePreset: (DateFilterPreset) -> Unit,
    onOpenCalendar: () -> Unit,
    onSelectPayment: (PaymentFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dateLabels = remember { DateFilterPreset.entries.map { it.label } }
    val paymentLabels = remember { PaymentFilter.entries.map { it.label } }

    KoperasiBottomSheet(
        onDismissRequest = onDismiss,
        title = "Filter Riwayat Transaksi",
        subtitle = "Pilih rentang tanggal dan metode pembayaran",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Reset")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Terapkan")
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Rentang Tanggal",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FilterChipBar(
                    options = dateLabels,
                    selected = selectedDatePreset.label,
                    onSelect = { label ->
                        DateFilterPreset.entries.find { it.label == label }?.let(onSelectDatePreset)
                    },
                )
                OutlinedButton(
                    onClick = onOpenCalendar,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedDatePreset == DateFilterPreset.KUSTOM && tanggalAwal.isNotBlank()) {
                            "Kalender: $tanggalAwal s/d $tanggalAkhir"
                        } else {
                            "Pilih Rentang di Kalender"
                        },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Metode Pembayaran",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FilterChipBar(
                    options = paymentLabels,
                    selected = selectedPaymentFilter.label,
                    onSelect = { label ->
                        PaymentFilter.entries.find { it.label == label }?.let(onSelectPayment)
                    },
                )
            }
        }
    }
}

@Composable
private fun RiwayatReceiptBottomSheet(
    trx: RiwayatTransaksiDto,
    onDismiss: () -> Unit,
    onCopyId: () -> Unit,
    onShare: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = onDismiss,
        title = "Struk Transaksi #${trx.resolvedId}",
        subtitle = "${trx.namaAnggota ?: "Pelanggan Toko"} • ${DateFormatter.formatDateTime(trx.createdAt)}",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onCopyId,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salin ID")
                }
                Button(
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan Struk")
                }
            }
        },
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "STRUK PENJUALAN KASIR POS",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                    )
                    StatusBadge(
                        text = trx.status.uppercase(),
                        variant = statusBadgeVariant(trx.status),
                    )
                }
                HorizontalDivider()
                if (trx.details.isEmpty()) {
                    Text(
                        text = "Rincian barang transaksi ini tidak tersedia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    trx.details.forEach { detail ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = detail.namaBarang,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${detail.jumlah} x ${CurrencyFormatter.format(detail.hargaSatuan)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = CurrencyFormatter.format(detail.subtotal),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("TOTAL", fontWeight = FontWeight.Bold)
                    Text(
                        text = CurrencyFormatter.format(trx.resolvedTotal),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Metode: ${trx.metodePembayaran.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Kasir: @${trx.namaKasir ?: "kasir"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun buildShareReceiptText(trx: RiwayatTransaksiDto): String {
    return buildString {
        appendLine("STRUK KOPERASI PKPPK BATAM #${trx.resolvedId}")
        appendLine("Tanggal: ${DateFormatter.formatDateTime(trx.createdAt)}")
        appendLine("Pembeli: ${trx.namaAnggota ?: "Pelanggan Toko"}")
        appendLine("Metode: ${trx.metodePembayaran.uppercase()}")
        appendLine("---")
        trx.details.forEach { d ->
            appendLine("${d.namaBarang} (${d.jumlah}x ${CurrencyFormatter.format(d.hargaSatuan)}) = ${CurrencyFormatter.format(d.subtotal)}")
        }
        appendLine("---")
        appendLine("TOTAL: ${CurrencyFormatter.format(trx.resolvedTotal)}")
        appendLine("Status: ${trx.status.uppercase()}")
    }
}
