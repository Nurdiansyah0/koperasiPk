package id.koperasipk.app.feature.kasir.ui.riwayatkasir

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import id.koperasipk.app.core.designsystem.BadgeVariant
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
import id.koperasipk.app.feature.kasir.data.SerahTerimaDto
import id.koperasipk.app.feature.kasir.data.SetoranKasirDto
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun RiwayatKasirScreen(
    viewModel: RiwayatKasirViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(state.filter) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is RiwayatKasirEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    state.selectedReceipt?.let { trx ->
        ReceiptBottomSheet(
            trx = trx,
            onDismiss = { viewModel.onEvent(RiwayatKasirEvent.SelectReceipt(null)) },
            onCopyId = {
                clipboardManager.setText(AnnotatedString("#${trx.resolvedId}"))
                scope.launch { snackbarHostState.showSnackbar("ID Struk #${trx.resolvedId} disalin") }
            },
            onShare = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Struk Transaksi #${trx.resolvedId}")
                    putExtra(Intent.EXTRA_TEXT, buildShareText(trx))
                }
                context.startActivity(Intent.createChooser(intent, "Bagikan Struk"))
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            KoperasiTopBar(
                title = "Riwayat Kasir",
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading -> {
                LoadingState(
                    message = "Memuat riwayat aktivitas kasir...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.activities.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(RiwayatKasirEvent.Load) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                val filterLabels = remember { RiwayatKasirFilter.entries.map { it.label } }
                val grouped = state.groupedByDate

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = { viewModel.onEvent(RiwayatKasirEvent.SearchChanged(it)) },
                            placeholder = { Text("Cari produk, anggota, atau ID...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (state.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onEvent(RiwayatKasirEvent.SearchChanged("")) }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "Hapus")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        FilterChipBar(
                            options = filterLabels,
                            selected = state.filter.label,
                            onSelect = { label ->
                                RiwayatKasirFilter.entries.find { it.label == label }?.let {
                                    viewModel.onEvent(RiwayatKasirEvent.FilterSelected(it))
                                }
                            },
                        )
                    }

                    KoperasiPullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = { viewModel.onEvent(RiwayatKasirEvent.Refresh) },
                        modifier = Modifier.weight(1f),
                    ) {
                        if (state.filteredActivities.isEmpty()) {
                            EmptyState(
                                title = "Belum ada riwayat aktivitas",
                                description = "Aktivitas penjualan, setoran, dan serah terima Anda akan tampil di sini.",
                                icon = Icons.Rounded.History,
                                actionLabel = "Muat Ulang",
                                onAction = { viewModel.onEvent(RiwayatKasirEvent.Refresh) },
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                grouped.forEach { (dateKey, dayItems) ->
                                    val headerTitle = DateFormatter.formatGroupHeaderDate(dayItems.firstOrNull()?.createdAt)
                                    item(key = "header_$dateKey") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = headerTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = "${dayItems.size} aktivitas",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }

                                    items(
                                        items = dayItems,
                                        key = { it.uniqueKey },
                                    ) { item ->
                                        when (item) {
                                            is KasirActivityItem.Penjualan -> PenjualanActivityCard(
                                                trx = item.trx,
                                                onClick = { viewModel.onEvent(RiwayatKasirEvent.SelectReceipt(item.trx)) },
                                            )
                                            is KasirActivityItem.Setoran -> SetoranActivityCard(setoran = item.setoran)
                                            is KasirActivityItem.SerahTerima -> SerahTerimaActivityCard(shift = item.shift)
                                        }
                                    }
                                }
                                if (state.totalPages > 1) {
                                    item(key = "riwayat_kasir_pagination") {
                                        AdminPaginationFooter(
                                            currentPage = state.currentPage,
                                            totalPages = state.totalPages,
                                            totalItems = state.filteredActivities.size,
                                            onPrevPage = {
                                                viewModel.onEvent(RiwayatKasirEvent.PageChanged(state.currentPage - 1))
                                            },
                                            onNextPage = {
                                                viewModel.onEvent(RiwayatKasirEvent.PageChanged(state.currentPage + 1))
                                            },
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
private fun PenjualanActivityCard(
    trx: RiwayatTransaksiDto,
    onClick: () -> Unit,
) {
    val isCancelled = trx.status.equals("batal", ignoreCase = true)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrandEmeraldDark.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.ShoppingBag,
                            contentDescription = null,
                            tint = BrandEmeraldDark,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Penjualan • ${trx.namaAnggota ?: "Pelanggan Toko"}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "#${trx.resolvedId} • ${DateFormatter.formatTime(trx.createdAt)} WIB • ${trx.metodePembayaran.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = CurrencyFormatter.format(trx.resolvedTotal),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isCancelled) MaterialTheme.colorScheme.error else BrandEmeraldDark,
                    )
                    if (isCancelled) {
                        StatusBadge(text = "BATAL", variant = BadgeVariant.DANGER)
                    }
                }
            }

            if (trx.details.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    trx.details.take(3).forEach { d ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${d.jumlah}x ${d.namaBarang}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = CurrencyFormatter.format(d.subtotal),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (trx.details.size > 3) {
                        Text(
                            text = "+${trx.details.size - 3} produk lainnya (ketuk untuk struk)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetoranActivityCard(setoran: SetoranKasirDto) {
    val statusLabel = when (setoran.status.lowercase()) {
        "pending" -> "Menunggu"
        "approved" -> "Disetujui"
        "rejected" -> "Ditolak"
        else -> setoran.status
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF2563EB).copy(alpha = 0.12f),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = null,
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Setoran Kas ke Admin",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "#${setoran.resolvedId} • ${DateFormatter.formatTime(setoran.createdAt)} WIB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = CurrencyFormatter.format(setoran.nominal),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                StatusBadge(
                    text = statusLabel,
                    variant = statusBadgeVariant(setoran.status),
                )
            }
        }
    }
}

@Composable
private fun SerahTerimaActivityCard(shift: SerahTerimaDto) {
    val opname = shift.hasilOpname
    val minusItems = remember(opname) {
        opname?.items.orEmpty().filter { it.selisih < 0 }
    }
    val selisihKas = opname?.selisihKas ?: 0.0
    val hasMinus = selisihKas < 0 || minusItems.isNotEmpty()
    val statusLabel = when (shift.status.lowercase()) {
        "pending" -> "Menunggu"
        "approved" -> "Disetujui"
        "rejected" -> "Ditolak"
        else -> shift.status
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasMinus) Color(0xFFD97706).copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFD97706).copy(alpha = 0.14f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Serah Terima #ST-${shift.resolvedId}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${shift.kasirFromName} → ${shift.kasirToName} • ${DateFormatter.formatTime(shift.createdAt)} WIB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusBadge(
                    text = statusLabel,
                    variant = statusBadgeVariant(shift.status),
                )
            }

            if (opname != null) {
                Text(
                    text = "Uang Fisik: ${CurrencyFormatter.format(opname.uangFisik)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (hasMinus) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Temuan Minus",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF92400E),
                            )
                        }
                        if (selisihKas < 0) {
                            Text(
                                text = "• Selisih Kas: -${CurrencyFormatter.format(abs(selisihKas))}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = Color(0xFF92400E),
                            )
                        }
                        minusItems.take(4).forEach { itMinus ->
                            Text(
                                text = "• ${itMinus.namaBarang}: ${itMinus.selisih} (${CurrencyFormatter.format(abs(itMinus.selisihNominal))})",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = Color(0xFF92400E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (minusItems.size > 4) {
                            Text(
                                text = "+${minusItems.size - 4} barang minus lainnya",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB45309),
                            )
                        }
                    }
                }
            } else if (opname != null) {
                Text(
                    text = "Cycle count & kas laci cocok (tanpa minus)",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandEmeraldDark,
                )
            }
        }
    }
}

@Composable
private fun ReceiptBottomSheet(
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
            }
        }
    }
}

private fun buildShareText(trx: RiwayatTransaksiDto): String = buildString {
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
}
