package id.koperasipk.app.feature.admin.selisih

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.BrandSlate
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.KoperasiBottomSheet
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.data.RekapSelisihKasirDto
import id.koperasipk.app.feature.admin.data.RiwayatSelisihShiftDto
import id.koperasipk.app.feature.admin.ui.AdminPaginationFooter
import id.koperasipk.app.feature.admin.ui.AdminSearchField
import id.koperasipk.app.feature.admin.ui.AdminSurfaceCard

@Composable
fun AdminSelisihScreen(
    viewModel: AdminSelisihViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AdminSelisihEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    state.selectedShiftDetail?.let { shift ->
        ShiftDiscrepantItemsBottomSheet(
            shift = shift,
            onDismiss = { viewModel.onEvent(AdminSelisihEvent.DismissShiftDetail) },
        )
    }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KoperasiTopBar(
                title = "Laporan Selisih Kasir",
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading && state.rekapList.isEmpty() && state.riwayatList.isEmpty() -> {
                LoadingState(
                    message = "Memuat laporan selisih kasir...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.rekapList.isEmpty() && state.riwayatList.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(AdminSelisihEvent.Load) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(AdminSelisihEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 16.dp,
                            bottom = 20.dp + navBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "selisih_summary_card") {
                            SelisihCompactSummaryCard(
                                totalKerugian = state.totalKerugianAkumulasi,
                                totalMinusBarang = state.totalMinusBarang,
                                totalMinusKas = state.totalMinusKas,
                                totalShiftBermasalah = state.totalShiftBermasalah,
                                totalKasirCount = state.rekapList.size,
                            )
                        }

                        item(key = "selisih_controls") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SelisihSegmentedTabs(
                                    activeTab = state.activeTab,
                                    rekapCount = state.rekapList.size,
                                    riwayatCount = state.riwayatList.size,
                                    onTabChanged = { viewModel.onEvent(AdminSelisihEvent.TabChanged(it)) },
                                )
                                AdminSearchField(
                                    query = state.searchQuery,
                                    onQueryChange = { viewModel.onEvent(AdminSelisihEvent.SearchChanged(it)) },
                                    placeholder = if (state.activeTab == SelisihTab.REKAP) {
                                        "Cari nama atau ID kasir..."
                                    } else {
                                        "Cari nama kasir atau Shift ID..."
                                    },
                                )
                            }
                        }

                        if (state.activeTab == SelisihTab.REKAP) {
                            if (state.pagedRekap.isEmpty()) {
                                item(key = "empty_rekap") {
                                    EmptyState(
                                        title = "Tidak ada data rekap kasir",
                                        description = if (state.searchQuery.isNotBlank()) {
                                            "Tidak ditemukan kasir yang cocok dengan \"${state.searchQuery}\"."
                                        } else {
                                            "Rekap akumulasi selisih per petugas kasir akan tampil di sini."
                                        },
                                        icon = Icons.Rounded.Scale,
                                        modifier = Modifier.height(200.dp),
                                    )
                                }
                            } else {
                                items(state.pagedRekap, key = { "rekap_${it.kasirId}" }) { item ->
                                    RekapKasirCard(
                                        item = item,
                                        onClick = {
                                            viewModel.onEvent(AdminSelisihEvent.DrillDownKasir(item.kasirName))
                                        },
                                    )
                                }
                            }
                        } else {
                            if (state.pagedRiwayat.isEmpty()) {
                                item(key = "empty_riwayat_selisih") {
                                    EmptyState(
                                        title = "Tidak ada log selisih shift",
                                        description = if (state.searchQuery.isNotBlank()) {
                                            "Tidak ada riwayat serah terima untuk \"${state.searchQuery}\"."
                                        } else {
                                            "Belum ada catatan serah terima shift yang terekam."
                                        },
                                        icon = Icons.Rounded.Scale,
                                        modifier = Modifier.height(200.dp),
                                    )
                                }
                            } else {
                                items(state.pagedRiwayat, key = { "shift_${it.serahId}" }) { shift ->
                                    AuditShiftCard(
                                        shift = shift,
                                        onOpenDiscrepantItems = {
                                            viewModel.onEvent(AdminSelisihEvent.OpenShiftDetail(shift))
                                        },
                                    )
                                }
                            }
                        }

                        if (state.totalPages > 1) {
                            item(key = "pagination_selisih") {
                                AdminPaginationFooter(
                                    currentPage = state.currentPage,
                                    totalPages = state.totalPages,
                                    totalItems = state.activeTotalCount,
                                    onPrevPage = { viewModel.onEvent(AdminSelisihEvent.PageChanged(state.currentPage - 1)) },
                                    onNextPage = { viewModel.onEvent(AdminSelisihEvent.PageChanged(state.currentPage + 1)) },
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
private fun SelisihCompactSummaryCard(
    totalKerugian: Double,
    totalMinusBarang: Double,
    totalMinusKas: Double,
    totalShiftBermasalah: Int,
    totalKasirCount: Int,
    modifier: Modifier = Modifier,
) {
    val hasLoss = totalKerugian > 0.0
    val accentColor = if (hasLoss) MaterialTheme.colorScheme.error else BrandEmeraldDark

    AdminSurfaceCard(
        modifier = modifier,
        borderColor = if (hasLoss) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.40f)
        },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOTAL KERUGIAN AKUMULASI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CurrencyFormatter.format(totalKerugian),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (hasLoss) MaterialTheme.colorScheme.error else BrandEmeraldDark,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$totalKasirCount kasir tercatat • $totalShiftBermasalah shift berselisih",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                StatusBadge(
                    text = if (hasLoss) "Ada Selisih" else "Nihil Selisih",
                    variant = if (hasLoss) BadgeVariant.DANGER else BadgeVariant.SUCCESS,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFD97706).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Inventory2,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Minus Barang",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = CurrencyFormatter.format(totalMinusBarang),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    VerticalDivider(
                        modifier = Modifier
                            .height(28.dp)
                            .padding(horizontal = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1D4ED8).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountBalanceWallet,
                                contentDescription = null,
                                tint = Color(0xFF1D4ED8),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Minus Kas Laci",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = CurrencyFormatter.format(totalMinusKas),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelisihSegmentedTabs(
    activeTab: SelisihTab,
    rekapCount: Int,
    riwayatCount: Int,
    onTabChanged: (SelisihTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = remember(rekapCount, riwayatCount) {
        listOf(
            Triple(SelisihTab.REKAP, "Rekap Kasir", rekapCount),
            Triple(SelisihTab.RIWAYAT, "Audit Shift", riwayatCount),
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEach { (tab, label, count) ->
                val isSelected = activeTab == tab
                Surface(
                    onClick = { onTabChanged(tab) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                            },
                        ) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RekapKasirCard(
    item: RekapSelisihKasirDto,
    onClick: () -> Unit,
) {
    val hasLoss = item.totalAkumulasiKerugian > 0.0
    val initials = remember(item.kasirName) { extractInitials(item.kasirName) }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (hasLoss) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            },
        ),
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(BrandNavy, BrandSlate))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.kasirName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "ID #${item.kasirId} • ${item.totalShiftSelesai} shift (${item.totalShiftAdaSelisih} selisih)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = CurrencyFormatter.format(item.totalAkumulasiKerugian),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (hasLoss) MaterialTheme.colorScheme.error else BrandEmeraldDark,
                            maxLines = 1,
                        )
                        Text(
                            text = if (hasLoss) "Akumulasi minus" else "Nihil selisih",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasLoss) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                            } else {
                                BrandEmeraldDark
                            },
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Lihat log kasir",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BreakdownMiniPill(
                    label = "Minus Barang",
                    value = CurrencyFormatter.format(item.totalMinusBarangNominal),
                    isAlert = item.totalMinusBarangNominal > 0.0,
                    modifier = Modifier.weight(1f),
                )
                BreakdownMiniPill(
                    label = "Minus Kas",
                    value = CurrencyFormatter.format(item.totalMinusKasNominal),
                    isAlert = item.totalMinusKasNominal > 0.0,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BreakdownMiniPill(
    label: String,
    value: String,
    isAlert: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = if (isAlert) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AuditShiftCard(
    shift: RiwayatSelisihShiftDto,
    onOpenDiscrepantItems: () -> Unit,
) {
    val isLoss = shift.totalKerugianShift > 0.0

    AdminSurfaceCard(
        borderColor = if (isLoss) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        },
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Shift #${shift.serahId}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "• ${DateFormatter.formatDateTime(shift.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "@${shift.kasirFromName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "diserahkan ke",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "@${shift.kasirToName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                StatusBadge(
                    text = if (isLoss) {
                        "Minus ${CurrencyFormatter.format(shift.totalKerugianShift)}"
                    } else {
                        "Pas"
                    },
                    variant = if (isLoss) BadgeVariant.DANGER else BadgeVariant.SUCCESS,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        ShiftMetricCell(
                            label = "Kas Sistem",
                            value = CurrencyFormatter.format(shift.saldoKasSistem),
                            modifier = Modifier.weight(1f),
                        )
                        ShiftMetricCell(
                            label = "Uang Fisik",
                            value = CurrencyFormatter.format(shift.uangFisik),
                            modifier = Modifier.weight(1f),
                        )
                        ShiftMetricCell(
                            label = "Selisih Kas",
                            value = CurrencyFormatter.format(shift.selisihKas),
                            valueColor = when {
                                shift.selisihKas < 0.0 -> MaterialTheme.colorScheme.error
                                shift.selisihKas > 0.0 -> BrandEmeraldDark
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            alignEnd = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (shift.totalMinusBarangNominal > 0.0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Minus Fisik Barang (${shift.discrepantItems.size} SKU)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "-${CurrencyFormatter.format(shift.totalMinusBarangNominal)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            if (!shift.catatan.isNullOrBlank()) {
                val noteAccent = Color(0xFFB45309)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = noteAccent.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, noteAccent.copy(alpha = 0.25f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = noteAccent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = shift.catatan,
                            style = MaterialTheme.typography.labelSmall,
                            color = noteAccent,
                        )
                    }
                }
            }

            if (shift.discrepantItems.isNotEmpty()) {
                OutlinedButton(
                    onClick = onOpenDiscrepantItems,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rincian ${shift.discrepantItems.size} Barang Berselisih")
                }
            }
        }
    }
}

@Composable
private fun ShiftMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    alignEnd: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShiftDiscrepantItemsBottomSheet(
    shift: RiwayatSelisihShiftDto,
    onDismiss: () -> Unit,
) {
    val totalUnits = remember(shift.discrepantItems) {
        shift.discrepantItems.sumOf { kotlin.math.abs(it.selisih) }
    }
    val totalNominal = remember(shift.discrepantItems, shift.totalMinusBarangNominal) {
        if (shift.totalMinusBarangNominal > 0.0) {
            shift.totalMinusBarangNominal
        } else {
            shift.discrepantItems.sumOf { kotlin.math.abs(it.selisihNominal) }
        }
    }

    KoperasiBottomSheet(
        onDismissRequest = onDismiss,
        title = "Selisih Barang Shift #${shift.serahId}",
        subtitle = "@${shift.kasirFromName} → @${shift.kasirToName} • ${DateFormatter.formatDateTime(shift.createdAt)}",
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Total Selisih (${shift.discrepantItems.size} SKU • $totalUnits pcs)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(totalNominal),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Tutup")
                }
            }
        },
    ) {
        shift.discrepantItems.forEachIndexed { idx, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.namaBarang,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Harga jual @ ${CurrencyFormatter.format(item.hargaJual)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    StatusBadge(
                        text = "${item.selisih} pcs",
                        variant = BadgeVariant.DANGER,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.format(item.selisihNominal),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (idx < shift.discrepantItems.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

private fun extractInitials(name: String): String {
    return name
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "KS" }
}
