package id.koperasipk.app.feature.anggota

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiBottomSheet
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.PullToRefreshList
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.core.designsystem.statusBadgeVariant

@Composable
fun RiwayatScreen(
    viewModel: RiwayatViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is RiwayatEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    state.selectedTransaction?.let { selected ->
        KoperasiBottomSheet(
            onDismissRequest = { viewModel.onEvent(RiwayatEvent.DismissReceipt) },
            title = "Struk Pembelian",
            subtitle = "No. Transaksi #${selected.transaksiId}",
            footer = {
                Button(
                    onClick = { viewModel.onEvent(RiwayatEvent.DismissReceipt) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Tutup Struk")
                }
            },
        ) {
            TransaksiReceiptContent(transaksi = selected)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            KoperasiTopBar(
                title = "Riwayat Transaksi",
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading && state.transactions.isEmpty() -> {
                LoadingState(
                    message = "Memuat riwayat transaksi...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.transactions.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(RiwayatEvent.Refresh) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.transactions.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    EmptyState(
                        title = "Belum ada histori transaksi",
                        description = "Riwayat pesanan belanja Anda akan tampil di sini.",
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        actionLabel = "Muat Ulang",
                        onAction = { viewModel.onEvent(RiwayatEvent.Refresh) },
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    FilterChipBar(
                        options = RiwayatUiState.filterOptions,
                        selected = state.selectedFilter,
                        onSelect = { viewModel.onEvent(RiwayatEvent.FilterSelected(it)) },
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    )

                    if (state.filteredTransactions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            EmptyState(
                                title = "Tidak ada transaksi",
                                description = "Tidak ditemukan transaksi untuk filter '${state.selectedFilter}'",
                                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                            )
                        }
                    } else {
                        val totalFiltered = remember(state.filteredTransactions) {
                            state.filteredTransactions.sumOf { it.totalHarga }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${state.filteredTransactions.size} transaksi",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Total ${CurrencyFormatter.formatPlain(totalFiltered)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        PullToRefreshList(
                            isRefreshing = state.isRefreshing,
                            onRefresh = { viewModel.onEvent(RiwayatEvent.Refresh) },
                            modifier = Modifier.weight(1f),
                        ) {
                            val grouped = state.filteredTransactions.groupBy { formatRiwayatMonthYear(it.createdAt) }
                            grouped.forEach { (monthLabel, monthTxs) ->
                                item(key = "riwayat_month_$monthLabel") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = monthLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                monthTxs.forEachIndexed { idx, tx ->
                                                    RiwayatMutationRow(
                                                        tx = tx,
                                                        onClick = { viewModel.onEvent(RiwayatEvent.SelectTransaction(tx)) },
                                                    )
                                                    if (idx < monthTxs.lastIndex) {
                                                        HorizontalDivider(
                                                            modifier = Modifier.padding(horizontal = 14.dp),
                                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (state.lastPage > 1) {
                                item(key = "pagination_controls") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Halaman ${state.currentPage} dari ${state.lastPage}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.onEvent(RiwayatEvent.LoadPage(state.currentPage - 1))
                                                },
                                                enabled = state.currentPage > 1 && !state.isRefreshing,
                                                shape = RoundedCornerShape(10.dp),
                                            ) {
                                                Text("Sebelumnya")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.onEvent(RiwayatEvent.LoadPage(state.currentPage + 1))
                                                },
                                                enabled = state.currentPage < state.lastPage && !state.isRefreshing,
                                                shape = RoundedCornerShape(10.dp),
                                            ) {
                                                Text("Selanjutnya")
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
    }
}

@Composable
private fun RiwayatMutationRow(
    tx: TransaksiAnggotaDto,
    onClick: () -> Unit,
) {
    val itemTitle = remember(tx.items, tx.transaksiId) {
        if (tx.items.isEmpty()) {
            "Transaksi #${tx.transaksiId}"
        } else {
            tx.items.joinToString(", ") { "${it.namaBarang} ${it.jumlah}x" }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = itemTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "#${tx.transaksiId} • ${DateFormatter.formatDateTime(tx.createdAt)} • ${tx.metodePembayaran.uppercase()}",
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
                text = CurrencyFormatter.formatPlain(tx.totalHarga),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            StatusBadge(
                text = tx.status.replaceFirstChar { it.uppercase() },
                variant = statusBadgeVariant(tx.status),
            )
        }
    }
}

private fun formatRiwayatMonthYear(isoDate: String?): String {
    if (isoDate.isNullOrBlank() || isoDate.length < 7) return "Lainnya"
    val year = isoDate.substring(0, 4)
    val monthNum = isoDate.substring(5, 7).toIntOrNull() ?: return "Lainnya"
    val bulanNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )
    val monthName = bulanNames.getOrNull(monthNum - 1) ?: return "Lainnya"
    return "$monthName $year"
}

@Composable
private fun TransaksiReceiptContent(transaksi: TransaksiAnggotaDto) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReceiptMetaRow("No. Transaksi", "#${transaksi.transaksiId}", mono = true)
                ReceiptMetaRow("Waktu", DateFormatter.formatDateTime(transaksi.createdAt))
                ReceiptMetaRow("Metode Pembayaran", transaksi.metodePembayaran.uppercase())
                if (!transaksi.namaKasir.isNullOrBlank()) {
                    ReceiptMetaRow("Kasir Melayani", "@${transaksi.namaKasir}")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Status",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusBadge(
                        text = transaksi.status.replaceFirstChar { it.uppercase() },
                        variant = statusBadgeVariant(transaksi.status),
                    )
                }
            }
        }

        if (transaksi.items.isNotEmpty()) {
            Text(
                text = "Rincian Barang",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                transaksi.items.forEach { detail ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = detail.namaBarang,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${detail.jumlah} x ${CurrencyFormatter.format(detail.hargaSatuan)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = CurrencyFormatter.format(detail.subtotal),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Total Transaksi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = CurrencyFormatter.format(transaksi.totalHarga),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ReceiptMetaRow(
    label: String,
    value: String,
    mono: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        )
    }
}
