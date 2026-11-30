package id.koperasipk.app.feature.admin.barang

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.ConfirmDialog
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiBottomSheet
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.RupiahTextField
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.data.AdminBarangDto
import id.koperasipk.app.feature.admin.ui.AdminPaginationFooter
import id.koperasipk.app.feature.admin.ui.AdminSearchField
import id.koperasipk.app.feature.admin.ui.AdminSurfaceCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdminBarangScreen(
    viewModel: AdminBarangViewModel,
    onNavigatePkm: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AdminBarangEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    val deleteTarget = state.deleteTarget
    ConfirmDialog(
        visible = deleteTarget != null,
        title = "Hapus Barang?",
        message = "Apakah Anda yakin ingin menghapus \"${deleteTarget?.namaBarang.orEmpty()}\"? Tindakan ini tidak dapat dibatalkan.",
        confirmLabel = "Hapus",
        isDestructive = true,
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminBarangEvent.ConfirmDelete) },
        onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissDelete) },
    )

    val writeOffForm = state.writeOffForm
    ConfirmDialog(
        visible = state.confirmWriteOffPending && writeOffForm != null,
        title = "Konfirmasi Tarik Barang?",
        message = "Tarik ${writeOffForm?.jumlah.orEmpty()} pcs ${writeOffForm?.barang?.namaBarang.orEmpty()} dari ${if (writeOffForm?.lokasi == "gudang") "Gudang" else "Rak Toko"}?",
        confirmLabel = "Ya, Tarik & Catat Kerugian",
        isDestructive = true,
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminBarangEvent.ConfirmWriteOff) },
        onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissConfirmWriteOff) },
    )

    val selectedRefillCount = remember(state.refillItems) {
        state.refillItems.count { it.isSelected && it.jumlahAmbil > 0 }
    }
    ConfirmDialog(
        visible = state.confirmRefillPending,
        title = "Eksekusi Refill Massal?",
        message = "Memindahkan stok gudang ke rak toko untuk $selectedRefillCount barang terpilih. Lanjutkan?",
        confirmLabel = "Ya, Eksekusi Refill",
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminBarangEvent.ConfirmRefill) },
        onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissConfirmRefill) },
    )

    state.barangForm?.let { form ->
        BarangCrudBottomSheet(
            form = form,
            isSubmitting = state.isSubmitting,
            onUpdate = { viewModel.onEvent(AdminBarangEvent.UpdateBarangForm(it)) },
            onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissBarangForm) },
            onSubmit = { viewModel.onEvent(AdminBarangEvent.SubmitBarangForm) },
        )
    }

    state.restockForm?.let { form ->
        RestockBottomSheet(
            form = form,
            isSubmitting = state.isSubmitting,
            onUpdate = { viewModel.onEvent(AdminBarangEvent.UpdateRestockForm(it)) },
            onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissRestock) },
            onSubmit = { viewModel.onEvent(AdminBarangEvent.SubmitRestock) },
        )
    }

    state.mutasiForm?.let { form ->
        MutasiBottomSheet(
            form = form,
            isSubmitting = state.isSubmitting,
            onUpdate = { viewModel.onEvent(AdminBarangEvent.UpdateMutasiForm(it)) },
            onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissMutasi) },
            onSubmit = { viewModel.onEvent(AdminBarangEvent.SubmitMutasi) },
        )
    }

    if (writeOffForm != null && !state.confirmWriteOffPending) {
        WriteOffBottomSheet(
            form = writeOffForm,
            isSubmitting = state.isSubmitting,
            onUpdate = { viewModel.onEvent(AdminBarangEvent.UpdateWriteOffForm(it)) },
            onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissWriteOff) },
            onRequestConfirm = { viewModel.onEvent(AdminBarangEvent.RequestConfirmWriteOff) },
        )
    }

    if (state.showRefillDialog && !state.confirmRefillPending) {
        RefillWorkOrderBottomSheet(
            state = state,
            onToggle = { viewModel.onEvent(AdminBarangEvent.ToggleRefillItem(it)) },
            onUpdateQty = { id, qty -> viewModel.onEvent(AdminBarangEvent.UpdateRefillQty(id, qty)) },
            onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissRefillDialog) },
            onRequestConfirm = { viewModel.onEvent(AdminBarangEvent.RequestConfirmRefill) },
        )
    }

    if (state.showHistoryDialog) {
        RiwayatRestockBottomSheet(
            state = state,
            onDismiss = { viewModel.onEvent(AdminBarangEvent.DismissHistory) },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            KoperasiTopBar(
                title = "Katalog Barang",
                actions = {
                    IconButton(onClick = { viewModel.onEvent(AdminBarangEvent.OpenRefillDialog) }) {
                        Icon(
                            Icons.Rounded.Warehouse,
                            contentDescription = "Refill Rak Toko",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { viewModel.onEvent(AdminBarangEvent.OpenHistory) }) {
                        Icon(
                            Icons.Rounded.History,
                            contentDescription = "Riwayat Kulakan",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.onEvent(AdminBarangEvent.OpenAddOrEdit(null)) },
                containerColor = BrandNavy,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Tambah Barang", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { innerPadding ->
        val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        when {
            state.isLoading && state.allItems.isEmpty() -> LoadingState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                message = "Memuat katalog barang...",
            )

            state.errorMessage != null && state.allItems.isEmpty() -> ErrorState(
                message = state.errorMessage.orEmpty(),
                onRetry = { viewModel.onEvent(AdminBarangEvent.Load) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            else -> {
                val filterAllLabel = "Semua (${state.allItems.size})"
                val filterRefillLabel = "Butuh Refill (${state.deficitItems.size})"
                val filterExpiredLabel = "Kadaluarsa (${state.expiredCount})"
                val filterNearExpiryLabel = "≤30 Hari (${state.nearExpiryCount})"
                val filterOptions = listOf(
                    filterAllLabel,
                    filterRefillLabel,
                    filterExpiredLabel,
                    filterNearExpiryLabel,
                )
                val selectedFilterLabel = when (state.filterTab) {
                    BarangFilterTab.ALL -> filterAllLabel
                    BarangFilterTab.REFILL -> filterRefillLabel
                    BarangFilterTab.EXPIRED -> filterExpiredLabel
                    BarangFilterTab.NEAR_EXPIRY -> filterNearExpiryLabel
                }

                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(AdminBarangEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 92.dp + navBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            BarangCompactSummaryCard(state = state)
                        }

                        item {
                            AdminSearchField(
                                query = state.searchQuery,
                                onQueryChange = { viewModel.onEvent(AdminBarangEvent.SearchChanged(it)) },
                                placeholder = "Cari nama barang...",
                            )
                        }

                        item {
                            FilterChipBar(
                                options = filterOptions,
                                selected = selectedFilterLabel,
                                onSelect = { selected ->
                                    val nextTab = when {
                                        selected.startsWith("Butuh Refill") -> BarangFilterTab.REFILL
                                        selected.startsWith("Kadaluarsa") -> BarangFilterTab.EXPIRED
                                        selected.startsWith("≤30 Hari") -> BarangFilterTab.NEAR_EXPIRY
                                        else -> BarangFilterTab.ALL
                                    }
                                    viewModel.onEvent(AdminBarangEvent.FilterChanged(nextTab))
                                },
                            )
                        }

                        if (state.pagedItems.isEmpty()) {
                            item {
                                EmptyState(
                                    title = "Tidak ada barang",
                                    description = if (state.searchQuery.isNotBlank() || state.filterTab != BarangFilterTab.ALL) {
                                        "Tidak ada barang yang cocok dengan filter atau kata kunci saat ini."
                                    } else {
                                        "Belum ada barang terdaftar di katalog."
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                )
                            }
                        } else {
                            items(state.pagedItems, key = { it.barangId }) { item ->
                                BarangItemCard(
                                    item = item,
                                    onEdit = { viewModel.onEvent(AdminBarangEvent.OpenAddOrEdit(item)) },
                                    onDelete = { viewModel.onEvent(AdminBarangEvent.RequestDelete(item)) },
                                    onRestock = { viewModel.onEvent(AdminBarangEvent.OpenRestock(item)) },
                                    onMutasi = { viewModel.onEvent(AdminBarangEvent.OpenMutasi(item)) },
                                    onWriteOff = { viewModel.onEvent(AdminBarangEvent.OpenWriteOff(item)) },
                                )
                            }

                            if (state.totalPages > 1) {
                                item {
                                    AdminPaginationFooter(
                                        currentPage = state.currentPage,
                                        totalPages = state.totalPages,
                                        totalItems = state.filteredItems.size,
                                        onPrevPage = { viewModel.onEvent(AdminBarangEvent.PageChanged(state.currentPage - 1)) },
                                        onNextPage = { viewModel.onEvent(AdminBarangEvent.PageChanged(state.currentPage + 1)) },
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

@Composable
private fun BarangCompactSummaryCard(
    state: AdminBarangUiState,
) {
    AdminSurfaceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "TOTAL MODAL STOK",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    )
                    Text(
                        text = CurrencyFormatter.format(state.totalModalStok),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusBadge(
                    text = "${state.allItems.size} SKU",
                    variant = BadgeVariant.DEFAULT,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Perlu Refill Rak",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${state.deficitItems.size} SKU",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (state.deficitItems.isNotEmpty()) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurface,
                    )
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(32.dp)
                        .padding(horizontal = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Risiko Kadaluarsa",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${state.expiryRiskCount} SKU",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (state.expiredCount > 0) {
                            MaterialTheme.colorScheme.error
                        } else if (state.nearExpiryCount > 0) {
                            Color(0xFFD97706)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BarangItemCard(
    item: AdminBarangDto,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRestock: () -> Unit,
    onMutasi: () -> Unit,
    onWriteOff: () -> Unit,
) {
    val marginPerPcs = item.keuntungan ?: (item.hargaJual - item.hargaModal)
    val needsRefill = item.isTokoUnderPkm && item.effectiveStokGudang > 0
    val isGudangOos = item.isTokoUnderPkm && item.effectiveStokGudang <= 0
    val thumbnail = remember(item.gambar) { BarangImageHelper.decodeDataUriToImageBitmap(item.gambar) }

    AdminSurfaceCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center,
                ) {
                    if (thumbnail != null) {
                        Image(
                            bitmap = thumbnail,
                            contentDescription = item.namaBarang,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.namaBarang,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (item.isAnyExpired || item.isAnyNearExpiry || needsRefill || isGudangOos) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                item.isAnyExpired -> StatusBadge(text = "KADALUARSA", variant = BadgeVariant.DANGER)
                                item.isAnyNearExpiry -> StatusBadge(text = "≤30 Hari", variant = BadgeVariant.WARNING)
                            }
                            when {
                                needsRefill -> StatusBadge(text = "Perlu Refill", variant = BadgeVariant.WARNING)
                                isGudangOos -> StatusBadge(text = "Gudang OOS", variant = BadgeVariant.DEFAULT)
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Rak Toko",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${item.effectiveStokToko} / ${item.effectivePkm}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = when {
                                item.isTokoExpired -> MaterialTheme.colorScheme.error
                                item.isTokoUnderPkm -> Color(0xFFD97706)
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(28.dp)
                            .padding(horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Gudang",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${item.effectiveStokGudang} pcs",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (item.isGudangExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(28.dp)
                            .padding(horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    )

                    Column(
                        modifier = Modifier.weight(0.9f),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Total",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${item.stok} pcs",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = BrandNavy,
                        )
                    }
                }
            }

            val hasExpiryInfo = !item.tglKadaluarsaToko.isNullOrBlank() ||
                !item.tglKadaluarsaGudang.isNullOrBlank() ||
                item.isAnyExpired ||
                item.isAnyNearExpiry
            if (hasExpiryInfo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!item.tglKadaluarsaToko.isNullOrBlank()) {
                        Text(
                            text = "Exp Rak: ${formatExpiryLabel(item.tglKadaluarsaToko)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isTokoExpired) {
                                MaterialTheme.colorScheme.error
                            } else if (item.isTokoNearExpiry) {
                                Color(0xFFD97706)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (item.isTokoExpired || item.isTokoNearExpiry) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (!item.tglKadaluarsaGudang.isNullOrBlank()) {
                        Text(
                            text = "Exp Gudang: ${formatExpiryLabel(item.tglKadaluarsaGudang)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isGudangExpired) {
                                MaterialTheme.colorScheme.error
                            } else if (item.isGudangNearExpiry) {
                                Color(0xFFD97706)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (item.isGudangExpired || item.isGudangNearExpiry) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Harga Jual",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(item.hargaJual),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Harga Modal",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(item.hargaModal),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = "Margin/pcs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(marginPerPcs),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = if (marginPerPcs >= 0) BrandEmeraldDark else MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (item.isAnyExpired || item.isAnyNearExpiry) {
                        OutlinedButton(
                            onClick = onWriteOff,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.EventBusy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tarik Exp", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onMutasi,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mutasi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Button(
                        onClick = onRestock,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restock", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (item.isAnyExpired || item.isAnyNearExpiry) {
                        OutlinedButton(
                            onClick = onMutasi,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mutasi", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hapus", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun formatExpiryLabel(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.length >= 10) {
        val dateOnly = trimmed.substring(0, 10)
        DateFormatter.formatShortDate(dateOnly).ifBlank { dateOnly }
    } else {
        trimmed
    }
}

@Composable
private fun BarangCrudBottomSheet(
    form: BarangFormState,
    isSubmitting: Boolean,
    onUpdate: (BarangFormState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentForm by rememberUpdatedState(form)
    val currentOnUpdate by rememberUpdatedState(onUpdate)

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    fun processImageUri(uri: Uri) {
        scope.launch {
            isProcessingPhoto = true
            photoError = null
            val encoded = withContext(Dispatchers.IO) {
                BarangImageHelper.encodeUriToDataUri(context, uri)
            }
            isProcessingPhoto = false
            if (encoded != null) {
                currentOnUpdate(currentForm.copy(gambar = encoded))
            } else {
                photoError = "Gagal memproses foto barang"
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            processImageUri(uri)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            processImageUri(uri)
        }
    }

    val previewBitmap = remember(form.gambar) {
        BarangImageHelper.decodeDataUriToImageBitmap(form.gambar)
    }

    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting && !isProcessingPhoto) onDismiss() },
        title = if (form.isEditing) "Edit Barang" else "Tambah Barang Baru",
        subtitle = "Lengkapi foto produk, harga modal/jual, dan stok toko maupun gudang.",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting && !isProcessingPhoto,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onSubmit,
                    enabled = !isSubmitting && !isProcessingPhoto,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (form.isEditing) "Update Barang" else "Simpan Barang")
                }
            }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        isProcessingPhoto -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        previewBitmap != null -> Image(
                            bitmap = previewBitmap,
                            contentDescription = "Preview foto barang",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Foto Barang",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (previewBitmap != null) {
                            "Foto siap disimpan ke katalog"
                        } else {
                            "Ambil foto produk langsung lewat kamera"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoError = null
                                try {
                                    val outputUri = BarangImageHelper.createCameraOutputUri(context)
                                    pendingCameraUri = outputUri
                                    cameraLauncher.launch(outputUri)
                                } catch (_: ActivityNotFoundException) {
                                    photoError = "Aplikasi kamera tidak tersedia di perangkat ini"
                                }
                            },
                            enabled = !isSubmitting && !isProcessingPhoto,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (previewBitmap != null) "Foto Ulang" else "Kamera", maxLines = 1)
                        }

                        TextButton(
                            onClick = {
                                photoError = null
                                galleryLauncher.launch("image/*")
                            },
                            enabled = !isSubmitting && !isProcessingPhoto,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Galeri", maxLines = 1)
                        }
                    }

                    if (!form.gambar.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                photoError = null
                                onUpdate(form.copy(gambar = if (form.isEditing) "" else null))
                            },
                            enabled = !isSubmitting && !isProcessingPhoto,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text("Hapus Foto", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    photoError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = form.namaBarang,
            onValueChange = { onUpdate(form.copy(namaBarang = it)) },
            label = { Text("Nama Barang") },
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RupiahTextField(
                value = form.hargaModalDigits,
                onValueChange = { onUpdate(form.copy(hargaModalDigits = it)) },
                label = "Harga Modal",
                enabled = !isSubmitting,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1f),
            )
            RupiahTextField(
                value = form.hargaJualDigits,
                onValueChange = { onUpdate(form.copy(hargaJualDigits = it)) },
                label = "Harga Jual",
                enabled = !isSubmitting,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = form.stokToko,
                onValueChange = { onUpdate(form.copy(stokToko = it.filter(Char::isDigit))) },
                label = { Text("Stok Rak") },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = form.stokGudang,
                onValueChange = { onUpdate(form.copy(stokGudang = it.filter(Char::isDigit))) },
                label = { Text("Stok Gudang") },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = form.pkm,
                onValueChange = { onUpdate(form.copy(pkm = it.filter(Char::isDigit))) },
                label = { Text("PKM") },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(0.9f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = form.tglKadaluarsaToko,
                onValueChange = { onUpdate(form.copy(tglKadaluarsaToko = it)) },
                label = { Text("Exp Rak (YYYY-MM-DD)") },
                placeholder = { Text("Opsional") },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = form.tglKadaluarsaGudang,
                onValueChange = { onUpdate(form.copy(tglKadaluarsaGudang = it)) },
                label = { Text("Exp Gudang (YYYY-MM-DD)") },
                placeholder = { Text("Opsional") },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RestockBottomSheet(
    form: RestockFormState,
    isSubmitting: Boolean,
    onUpdate: (RestockFormState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = "Restock Barang",
        subtitle = form.namaBarang,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onSubmit,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
                ) {
                    Text(if (isSubmitting) "Menyimpan..." else "Simpan Restock")
                }
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = form.jumlahTambah,
                onValueChange = { onUpdate(form.copy(jumlahTambah = it.filter(Char::isDigit))) },
                label = { Text("Jumlah Tambah (pcs)") },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            RupiahTextField(
                value = form.hargaBeliDigits,
                onValueChange = { onUpdate(form.copy(hargaBeliDigits = it)) },
                label = "Harga Beli / pcs",
                enabled = !isSubmitting,
                imeAction = ImeAction.Next,
                modifier = Modifier.weight(1f),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Alokasi Stok Masuk",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.alokasi == "gudang",
                    onClick = { onUpdate(form.copy(alokasi = "gudang")) },
                    label = { Text("Masuk Gudang") },
                )
                FilterChip(
                    selected = form.alokasi == "toko",
                    onClick = { onUpdate(form.copy(alokasi = "toko")) },
                    label = { Text("Langsung ke Rak Toko") },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Sumber Dana",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.sumberDana == "kas_koperasi",
                    onClick = { onUpdate(form.copy(sumberDana = "kas_koperasi")) },
                    label = { Text("Kas Koperasi") },
                )
                FilterChip(
                    selected = form.sumberDana == "dana_luar",
                    onClick = { onUpdate(form.copy(sumberDana = "dana_luar")) },
                    label = { Text("Dana Luar / Modal") },
                )
            }
        }

        OutlinedTextField(
            value = form.tanggalKadaluarsa,
            onValueChange = { onUpdate(form.copy(tanggalKadaluarsa = it)) },
            label = { Text("Tanggal Kadaluarsa Batch Baru (YYYY-MM-DD)") },
            placeholder = { Text("Opsional") },
            singleLine = true,
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.catatan,
            onValueChange = { onUpdate(form.copy(catatan = it)) },
            label = { Text("Catatan Kulakan") },
            placeholder = { Text("Misal: Pembelian supplier utama") },
            singleLine = true,
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MutasiBottomSheet(
    form: MutasiFormState,
    isSubmitting: Boolean,
    onUpdate: (MutasiFormState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = "Mutasi Stok Rak ↔ Gudang",
        subtitle = "${form.barang.namaBarang} • Rak ${form.barang.effectiveStokToko} | Gudang ${form.barang.effectiveStokGudang}",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onSubmit,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
                ) {
                    Text(if (isSubmitting) "Memproses..." else "Proses Mutasi")
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Arah Mutasi",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.tipe == "gudang_ke_toko",
                    onClick = { onUpdate(form.copy(tipe = "gudang_ke_toko")) },
                    label = { Text("Gudang → Rak") },
                )
                FilterChip(
                    selected = form.tipe == "toko_ke_gudang",
                    onClick = { onUpdate(form.copy(tipe = "toko_ke_gudang")) },
                    label = { Text("Rak → Gudang") },
                )
            }
        }

        OutlinedTextField(
            value = form.jumlah,
            onValueChange = { onUpdate(form.copy(jumlah = it.filter(Char::isDigit))) },
            label = { Text("Jumlah Pindah (pcs)") },
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.catatan,
            onValueChange = { onUpdate(form.copy(catatan = it)) },
            label = { Text("Catatan") },
            placeholder = { Text("Opsional") },
            singleLine = true,
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WriteOffBottomSheet(
    form: WriteOffFormState,
    isSubmitting: Boolean,
    onUpdate: (WriteOffFormState) -> Unit,
    onDismiss: () -> Unit,
    onRequestConfirm: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = "Tarik Barang Kadaluarsa",
        subtitle = form.barang.namaBarang,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onRequestConfirm,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("Tarik & Catat Rugi")
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Lokasi Penarikan",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.lokasi == "toko",
                    onClick = { onUpdate(form.copy(lokasi = "toko")) },
                    label = { Text("Rak Toko (${form.barang.effectiveStokToko})") },
                )
                FilterChip(
                    selected = form.lokasi == "gudang",
                    onClick = { onUpdate(form.copy(lokasi = "gudang")) },
                    label = { Text("Gudang (${form.barang.effectiveStokGudang})") },
                )
            }
        }

        OutlinedTextField(
            value = form.jumlah,
            onValueChange = { onUpdate(form.copy(jumlah = it.filter(Char::isDigit))) },
            label = { Text("Jumlah Ditarik (pcs)") },
            singleLine = true,
            enabled = !isSubmitting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = form.alasan,
            onValueChange = { onUpdate(form.copy(alasan = it)) },
            label = { Text("Alasan Penarikan") },
            singleLine = true,
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RefillWorkOrderBottomSheet(
    state: AdminBarangUiState,
    onToggle: (Int) -> Unit,
    onUpdateQty: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
    onRequestConfirm: () -> Unit,
) {
    val selectedCount = state.refillItems.count { it.isSelected && it.jumlahAmbil > 0 }
    KoperasiBottomSheet(
        onDismissRequest = onDismiss,
        title = "Work Order Refill Rak",
        subtitle = "Pindahkan stok gudang ke rak toko yang di bawah PKM.",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("Tutup")
                }
                Button(
                    onClick = onRequestConfirm,
                    enabled = selectedCount > 0 && !state.isSubmitting,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
                ) {
                    Text("Eksekusi ($selectedCount)")
                }
            }
        },
    ) {
        if (state.refillItems.isEmpty()) {
            EmptyState(
                title = "Semua rak penuh",
                description = "Tidak ada barang yang kekurangan stok rak dengan ketersediaan stok di gudang.",
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.refillItems.forEach { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(item.barangId) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            if (item.isSelected) BrandNavy.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Checkbox(
                                checked = item.isSelected,
                                onCheckedChange = { onToggle(item.barangId) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.namaBarang,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Rak ${item.stokToko}/${item.pkm} • Gudang ${item.stokGudang}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedTextField(
                                value = item.jumlahAmbil.toString(),
                                onValueChange = { raw ->
                                    val parsed = raw.filter(Char::isDigit).toIntOrNull() ?: 0
                                    onUpdateQty(item.barangId, parsed)
                                },
                                label = { Text("Qty") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(84.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiwayatRestockBottomSheet(
    state: AdminBarangUiState,
    onDismiss: () -> Unit,
) {
    KoperasiBottomSheet(
        onDismissRequest = onDismiss,
        title = "Riwayat Kulakan / Restock",
        subtitle = "Total Pengeluaran: ${CurrencyFormatter.format(state.totalHistoryPengeluaran)}",
        footer = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandNavy),
            ) {
                Text("Tutup")
            }
        },
    ) {
        when {
            state.isLoadingHistory -> LoadingState(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                message = "Memuat riwayat kulakan...",
            )

            state.historyItems.isEmpty() -> EmptyState(
                title = "Belum ada riwayat kulakan",
                description = "Riwayat pembelian dan restock barang akan muncul di sini.",
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            )

            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.historyItems.take(30).forEach { entry ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.namaBarang,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = CurrencyFormatter.format(entry.totalBiaya),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.Bold,
                                    color = BrandNavy,
                                )
                            }
                            Text(
                                text = "+${entry.jumlahTambah} pcs × ${CurrencyFormatter.format(entry.hargaBeliSatuan)} • ${if (entry.sumberDana == "dana_luar") "Dana Luar" else "Kas Koperasi"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${DateFormatter.formatDateTime(entry.tanggal)} • oleh ${entry.namaAdmin}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!entry.catatan.isNullOrBlank()) {
                                Text(
                                    text = entry.catatan,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
