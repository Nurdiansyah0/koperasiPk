package id.koperasipk.app.feature.admin.shu

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.ConfirmDialog
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.RupiahTextField
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.data.KonversiShuDto
import id.koperasipk.app.feature.admin.data.PendingShuReconciliationDto
import id.koperasipk.app.feature.admin.data.ShuAnggotaDto
import id.koperasipk.app.feature.admin.data.ShuDistribusiItemDto
import id.koperasipk.app.feature.admin.data.ShuDistribusiSummaryDto
import id.koperasipk.app.feature.admin.data.ShuManagementSummaryDto
import id.koperasipk.app.feature.admin.ui.AdminPaginationFooter
import id.koperasipk.app.feature.admin.ui.AdminSearchField
import id.koperasipk.app.feature.admin.ui.AdminSurfaceCard
import kotlin.math.roundToLong

@Composable
fun AdminShuScreen(
    viewModel: AdminShuViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AdminShuEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    ConfirmDialog(
        visible = state.showConfirmMassal,
        title = "Eksekusi Distribusi Massal SHU?",
        message = "Distribusikan ${state.massPercentage}% jatah SHU (${CurrencyFormatter.format(state.summary.totalShu * state.massPercentage / 100.0)}) ke Saldo E-Wallet seluruh anggota?",
        confirmLabel = "Ya, Distribusikan",
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminShuEvent.ConfirmMassal) },
        onDismiss = { viewModel.onEvent(AdminShuEvent.DismissMassalConfirm) },
    )

    val debtTarget = state.pendingDebtOffset
    ConfirmDialog(
        visible = debtTarget != null,
        title = "Potong SHU untuk Hutang?",
        message = "Potong SHU sebesar ${CurrencyFormatter.format(minOf(debtTarget?.shu ?: 0.0, debtTarget?.hutang ?: 0.0))} untuk mengurangi hutang ${debtTarget?.namaLengkap.orEmpty()}?",
        confirmLabel = "Potong SHU",
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminShuEvent.ConfirmDebtOffset) },
        onDismiss = { viewModel.onEvent(AdminShuEvent.DismissDebtOffset) },
    )

    val reconcileTarget = state.pendingReconcileTarget
    ConfirmDialog(
        visible = reconcileTarget != null,
        title = "Rekonsiliasi Transaksi Pending?",
        message = buildString {
            if (reconcileTarget != null) {
                append("Lunasi pesanan #${reconcileTarget.transaksiId} milik ${reconcileTarget.namaAnggota} ")
                append("sebesar ${CurrencyFormatter.format(reconcileTarget.totalHarga)} dari Surplus SHU ")
                append("(mengubah pembayaran dari ${reconcileTarget.metodePembayaran.uppercase()} menjadi Saldo/SHU)? ")
                append("Kolateral hutang ${CurrencyFormatter.format(reconcileTarget.hutang)} tetap utuh.")
            }
        },
        confirmLabel = "Rekonsiliasi Selesai",
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(AdminShuEvent.ConfirmReconcilePending) },
        onDismiss = { viewModel.onEvent(AdminShuEvent.DismissReconcilePending) },
    )

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabItems = remember(
        state.pendingReconcilable.size,
        state.indebtedMembers.size,
    ) {
        listOf(
            ShuTab.MASSAL to "Massal",
            ShuTab.REKONSILIASI to "Rekonsiliasi Pending (${state.pendingReconcilable.size})",
            ShuTab.KOMPENSASI to "Potong Hutang (${state.indebtedMembers.size})",
            ShuTab.INDIVIDUAL to "Individual",
            ShuTab.RIWAYAT to "Riwayat",
            ShuTab.DISTRIBUSI to "Rekap Tahunan",
        )
    }
    val tabLabels = remember(tabItems) { tabItems.map { it.second } }
    val selectedTabLabel = remember(state.activeTab, tabItems) {
        tabItems.firstOrNull { it.first == state.activeTab }?.second ?: tabLabels.first()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KoperasiTopBar(
                title = "Manajemen SHU",
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading && state.anggotaList.isEmpty() -> {
                LoadingState(
                    message = "Memuat data manajemen SHU...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.anggotaList.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(AdminShuEvent.Load) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(AdminShuEvent.Refresh) },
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
                        item(key = "shu_summary_card") {
                            ShuCompactSummaryCard(summary = state.summary)
                        }

                        item(key = "shu_tabs") {
                            FilterChipBar(
                                options = tabLabels,
                                selected = selectedTabLabel,
                                onSelect = { chosen ->
                                    tabItems.firstOrNull { it.second == chosen }?.first?.let { tab ->
                                        viewModel.onEvent(AdminShuEvent.TabChanged(tab))
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 0.dp),
                            )
                        }

                        when (state.activeTab) {
                            ShuTab.MASSAL -> {
                                item(key = "tab_massal") {
                                    MassalShuCard(
                                        totalShu = state.summary.totalShu,
                                        totalAnggota = state.anggotaList.count { it.shu > 0.0 },
                                        massPercentage = state.massPercentage,
                                        isSubmitting = state.isSubmitting,
                                        onSelectPercentage = { viewModel.onEvent(AdminShuEvent.MassPercentageChanged(it)) },
                                        onRequestConfirm = { viewModel.onEvent(AdminShuEvent.RequestMassalConfirm) },
                                    )
                                }
                            }

                            ShuTab.REKONSILIASI -> {
                                item(key = "rekonsiliasi_info") {
                                    AdminSurfaceCard {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = "Rekonsiliasi Pending via Surplus SHU",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = "Menyelesaikan pesanan pending (Cash/QRIS/Transfer yang belum dibayar) menggunakan kelebihan SHU di atas hutang anggota. Total hutang (kolateral) dijaga 100% utuh.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (state.pendingReconcilable.isEmpty()) {
                                    item(key = "empty_rekonsiliasi") {
                                        EmptyState(
                                            title = "Tidak ada pesanan pending",
                                            description = "Seluruh pesanan belanja anggota (Cash/QRIS/Transfer) telah diselesaikan.",
                                            icon = Icons.Rounded.FactCheck,
                                            modifier = Modifier.height(200.dp),
                                        )
                                    }
                                } else {
                                    items(
                                        items = state.pendingReconcilable,
                                        key = { "reconcile_${it.transaksiId}" },
                                    ) { pendingItem ->
                                        PendingShuReconciliationCard(
                                            item = pendingItem,
                                            isSubmitting = state.isSubmitting,
                                            onReconcileClick = {
                                                viewModel.onEvent(AdminShuEvent.RequestReconcilePending(pendingItem))
                                            },
                                        )
                                    }
                                }
                            }

                            ShuTab.KOMPENSASI -> {
                                if (state.indebtedMembers.isEmpty()) {
                                    item(key = "empty_kompensasi") {
                                        EmptyState(
                                            title = "Tidak ada kompensasi tertunda",
                                            description = "Anggota yang memiliki hutang saat ini tidak memiliki saldo SHU aktif, atau seluruh anggota sudah bebas hutang.",
                                            icon = Icons.Rounded.CreditCard,
                                            modifier = Modifier.height(200.dp),
                                        )
                                    }
                                } else {
                                    items(state.indebtedMembers, key = { "debt_${it.anggotaId}" }) { member ->
                                        DebtOffsetMemberCard(
                                            member = member,
                                            enabled = !state.isSubmitting,
                                            onOffsetClick = { viewModel.onEvent(AdminShuEvent.RequestDebtOffset(member)) },
                                        )
                                    }
                                }
                            }

                            ShuTab.INDIVIDUAL -> {
                                item(key = "tab_individual_form") {
                                    IndividualKonversiHeaderCard(
                                        selectedMember = state.selectedIndividualMember,
                                        nominalDigits = state.individualNominalDigits,
                                        searchQuery = state.searchIndividual,
                                        eligibleCount = state.eligibleIndividualMembers.size,
                                        isSubmitting = state.isSubmitting,
                                        onClearSelection = { viewModel.onEvent(AdminShuEvent.IndividualMemberSelected(null)) },
                                        onNominalChanged = { viewModel.onEvent(AdminShuEvent.IndividualNominalChanged(it)) },
                                        onSearchChanged = { viewModel.onEvent(AdminShuEvent.IndividualSearchChanged(it)) },
                                        onSubmit = { viewModel.onEvent(AdminShuEvent.SubmitIndividual) },
                                    )
                                }

                                if (state.selectedIndividualMember == null) {
                                    if (state.eligibleIndividualMembers.isEmpty()) {
                                        item(key = "empty_individual") {
                                            EmptyState(
                                                title = "Tidak ditemukan anggota bersaldo SHU",
                                                description = if (state.searchIndividual.isNotBlank()) {
                                                    "Tidak ada anggota dengan saldo SHU yang cocok dengan \"${state.searchIndividual}\"."
                                                } else {
                                                    "Belum ada anggota yang memiliki saldo SHU di atas Rp 0."
                                                },
                                                icon = Icons.Rounded.CardGiftcard,
                                                modifier = Modifier.height(180.dp),
                                            )
                                        }
                                    } else {
                                        items(
                                            items = state.eligibleIndividualMembers.take(25),
                                            key = { "ind_${it.anggotaId}" },
                                        ) { member ->
                                            AdminSurfaceCard {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            viewModel.onEvent(AdminShuEvent.IndividualMemberSelected(member.anggotaId))
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = member.namaLengkap,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = "ID #${member.anggotaId} • Saldo: ${CurrencyFormatter.format(member.saldo)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                            text = CurrencyFormatter.format(member.shu),
                                                            style = MaterialTheme.typography.titleSmall.copy(
                                                                fontWeight = FontWeight.ExtraBold,
                                                                fontFeatureSettings = "tnum",
                                                            ),
                                                            color = BrandEmeraldDark,
                                                        )
                                                        Text(
                                                            text = "Pilih",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            ShuTab.RIWAYAT -> {
                                if (state.pagedRiwayatItems.isEmpty()) {
                                    item(key = "empty_riwayat_shu") {
                                        EmptyState(
                                            title = "Belum ada log mutasi SHU",
                                            description = "Riwayat distribusi massal, pelunasan hutang, dan konversi mandiri akan tampil di sini.",
                                            icon = Icons.Rounded.History,
                                            modifier = Modifier.height(190.dp),
                                        )
                                    }
                                } else {
                                    items(state.pagedRiwayatItems, key = { "konv_${it.konversiId}" }) { log ->
                                        RiwayatKonversiCard(item = log)
                                    }
                                    if (state.totalRiwayatPages > 1) {
                                        item(key = "pagination_riwayat_shu") {
                                            AdminPaginationFooter(
                                                currentPage = state.riwayatPage,
                                                totalPages = state.totalRiwayatPages,
                                                totalItems = state.riwayatKonversi.size,
                                                onPrevPage = { viewModel.onEvent(AdminShuEvent.RiwayatPageChanged(state.riwayatPage - 1)) },
                                                onNextPage = { viewModel.onEvent(AdminShuEvent.RiwayatPageChanged(state.riwayatPage + 1)) },
                                            )
                                        }
                                    }
                                }
                            }

                            ShuTab.DISTRIBUSI -> {
                                item(key = "distribusi_filter") {
                                    DistribusiFilterAndSummaryCard(
                                        tahunFilter = state.distribusiTahunFilter,
                                        summary = state.distribusiSummary,
                                        onTahunChange = {
                                            viewModel.onEvent(AdminShuEvent.DistribusiTahunChanged(it.filter(Char::isDigit).take(4)))
                                        },
                                        onApply = { viewModel.onEvent(AdminShuEvent.ApplyDistribusiFilter) },
                                        onClear = { viewModel.onEvent(AdminShuEvent.ClearDistribusiFilter) },
                                    )
                                }
                                if (state.pagedDistribusiItems.isEmpty()) {
                                    item(key = "empty_distribusi") {
                                        EmptyState(
                                            title = "Belum ada catatan distribusi SHU",
                                            description = if (state.distribusiTahunFilter.isNotBlank()) {
                                                "Tidak ada catatan pembagian SHU pada tahun ${state.distribusiTahunFilter}."
                                            } else {
                                                "Catatan pembagian SHU 60/10/30 dari transaksi selesai akan tampil di sini."
                                            },
                                            icon = Icons.Rounded.CardGiftcard,
                                            modifier = Modifier.height(190.dp),
                                        )
                                    }
                                } else {
                                    items(state.pagedDistribusiItems, key = { "dist_${it.shuId}" }) { dist ->
                                        DistribusiItemCard(item = dist)
                                    }
                                    if (state.totalDistribusiPages > 1) {
                                        item(key = "pagination_distribusi") {
                                            AdminPaginationFooter(
                                                currentPage = state.distribusiPage,
                                                totalPages = state.totalDistribusiPages,
                                                totalItems = state.distribusiItems.size,
                                                onPrevPage = { viewModel.onEvent(AdminShuEvent.DistribusiPageChanged(state.distribusiPage - 1)) },
                                                onNextPage = { viewModel.onEvent(AdminShuEvent.DistribusiPageChanged(state.distribusiPage + 1)) },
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
}

@Composable
private fun ShuCompactSummaryCard(
    summary: ShuManagementSummaryDto,
    modifier: Modifier = Modifier,
) {
    AdminSurfaceCard(modifier = modifier) {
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
                        text = "TOTAL HAK SHU ANGGOTA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = CurrencyFormatter.format(summary.totalShu),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = BrandEmeraldDark,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${summary.totalAnggota} anggota terdaftar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BrandEmeraldDark.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CardGiftcard,
                        contentDescription = null,
                        tint = BrandEmeraldDark,
                        modifier = Modifier.size(20.dp),
                    )
                }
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
                                text = "Saldo E-Wallet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = CurrencyFormatter.format(summary.totalSaldo),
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
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Total Piutang",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Text(
                                text = CurrencyFormatter.format(summary.totalHutang),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (summary.totalHutang > 0.0) {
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
            }
        }
    }
}

@Composable
private fun MassalShuCard(
    totalShu: Double,
    totalAnggota: Int,
    massPercentage: Int,
    isSubmitting: Boolean,
    onSelectPercentage: (Int) -> Unit,
    onRequestConfirm: () -> Unit,
) {
    val estimatedAmount = totalShu * massPercentage / 100.0

    AdminSurfaceCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Distribusi Massal SHU ke Saldo Belanja",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Pindahkan persentase saldo SHU aktif milik $totalAnggota anggota langsung ke Saldo E-Wallet belanja secara serentak.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(25, 50, 75, 100).forEach { pct ->
                    val selected = massPercentage == pct
                    Surface(
                        onClick = { onSelectPercentage(pct) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            },
                        ),
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = BrandEmeraldDark.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, BrandEmeraldDark.copy(alpha = 0.25f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Estimasi Dipindahkan ($massPercentage%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(estimatedAmount),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = BrandEmeraldDark,
                    )
                }
            }

            Button(
                onClick = onRequestConfirm,
                enabled = !isSubmitting && totalShu > 0.0,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isSubmitting) {
                        "Memproses Distribusi..."
                    } else {
                        "Distribusikan $massPercentage% ke Saldo E-Wallet"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PendingShuReconciliationCard(
    item: PendingShuReconciliationDto,
    isSubmitting: Boolean,
    onReconcileClick: () -> Unit,
) {
    val canReconcile = item.canReconcile
    val borderAccent = if (canReconcile) {
        BrandEmeraldDark.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val estimasiShuBaru = item.totalKeuntungan * 0.60

    AdminSurfaceCard(borderColor = borderAccent) {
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
                    Text(
                        text = item.namaAnggota,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "#TRX-${item.transaksiId} • Awal: ${item.metodePembayaran.uppercase()} • ${DateFormatter.formatDateTime(item.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = CurrencyFormatter.format(item.totalHarga),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (item.itemsSummary.isNotBlank()) {
                Text(
                    text = item.itemsSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        MetricColumn(
                            label = "Total SHU",
                            value = CurrencyFormatter.format(item.saldoShu),
                            modifier = Modifier.weight(1f),
                        )
                        MetricColumn(
                            label = "Kolateral Hutang",
                            value = CurrencyFormatter.format(item.hutang),
                            valueColor = if (item.hutang > 0.0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        MetricColumn(
                            label = "Surplus Bebas",
                            value = CurrencyFormatter.format(item.surplusShu),
                            valueColor = if (canReconcile) {
                                BrandEmeraldDark
                            } else {
                                Color(0xFFD97706)
                            },
                            alignEnd = true,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(
                            text = if (canReconcile) {
                                "Siap Rekonsiliasi"
                            } else {
                                "Kurang ${CurrencyFormatter.format(item.kekuranganShu)}"
                            },
                            variant = if (canReconcile) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                        )
                        if (estimasiShuBaru > 0.0) {
                            Text(
                                text = "+SHU Trx: ${CurrencyFormatter.format(estimasiShuBaru)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = BrandEmeraldDark,
                            )
                        }
                    }
                }
            }

            if (canReconcile) {
                Button(
                    onClick = onReconcileClick,
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandEmeraldDark,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FactCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Rekonsiliasi Selesai (${CurrencyFormatter.format(item.totalHarga)})",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Surplus SHU Belum Cukup (Kolateral Dijaga)")
                }
            }
        }
    }
}

@Composable
private fun DebtOffsetMemberCard(
    member: ShuAnggotaDto,
    enabled: Boolean,
    onOffsetClick: () -> Unit,
) {
    val maxPotong = minOf(member.shu, member.hutang)
    val sisaHutang = (member.hutang - maxPotong).coerceAtLeast(0.0)

    AdminSurfaceCard(
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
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
                    Text(
                        text = member.namaLengkap,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "ID #${member.anggotaId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(
                    text = if (sisaHutang <= 0.0) "Bisa Lunas Penuh" else "Kompensasi Sebagian",
                    variant = if (sisaHutang <= 0.0) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricColumn(
                        label = "Hutang Saat Ini",
                        value = CurrencyFormatter.format(member.hutang),
                        valueColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    MetricColumn(
                        label = "Saldo SHU",
                        value = CurrencyFormatter.format(member.shu),
                        valueColor = BrandEmeraldDark,
                        modifier = Modifier.weight(1f),
                    )
                    MetricColumn(
                        label = "Sisa Hutang",
                        value = CurrencyFormatter.format(sisaHutang),
                        alignEnd = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Button(
                onClick = onOffsetClick,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Potong SHU ${CurrencyFormatter.format(maxPotong)}",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun IndividualKonversiHeaderCard(
    selectedMember: ShuAnggotaDto?,
    nominalDigits: String,
    searchQuery: String,
    eligibleCount: Int,
    isSubmitting: Boolean,
    onClearSelection: () -> Unit,
    onNominalChanged: (String) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AdminSurfaceCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Konversi Mandiri SHU ke Saldo E-Wallet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                if (selectedMember == null) {
                    Text(
                        text = "Cari dan ketuk salah satu dari $eligibleCount anggota bersaldo SHU di bawah untuk memindahkan SHU ke Saldo E-Wallet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AdminSearchField(
                        query = searchQuery,
                        onQueryChange = onSearchChanged,
                        placeholder = "Cari nama atau ID anggota...",
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = BrandEmeraldDark.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, BrandEmeraldDark.copy(alpha = 0.30f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedMember.namaLengkap,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "SHU Tersedia: ${CurrencyFormatter.format(selectedMember.shu)} • Saldo: ${CurrencyFormatter.format(selectedMember.saldo)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandEmeraldDark,
                                )
                            }
                            IconButton(
                                onClick = onClearSelection,
                                enabled = !isSubmitting,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Ganti anggota",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(25 to "25%", 50 to "50%", 100 to "100% Maks").forEach { (pct, label) ->
                            val presetVal = ((selectedMember.shu * pct) / 100.0).roundToLong().toString()
                            FilterChip(
                                selected = nominalDigits == presetVal && presetVal != "0",
                                onClick = { onNominalChanged(presetVal) },
                                label = { Text(label) },
                            )
                        }
                    }

                    RupiahTextField(
                        value = nominalDigits,
                        onValueChange = onNominalChanged,
                        label = "Nominal Konversi ke Saldo",
                        enabled = !isSubmitting,
                    )

                    Button(
                        onClick = onSubmit,
                        enabled = !isSubmitting && (nominalDigits.toDoubleOrNull() ?: 0.0) > 0.0,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (isSubmitting) "Memproses..." else "Pindahkan ke Saldo Belanja",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RiwayatKonversiCard(item: KonversiShuDto) {
    val (badgeLabel, badgeVariant) = remember(item.tipeKonversi) {
        when (item.tipeKonversi.lowercase()) {
            "distribusi_hari_raya", "massal_ke_saldo", "massal" -> "Distribusi Massal" to BadgeVariant.SUCCESS
            "rekonsiliasi_pending" -> "Rekonsiliasi Pending" to BadgeVariant.SUCCESS
            "pelunasan_hutang" -> "Pelunasan Hutang" to BadgeVariant.WARNING
            "topup_shu", "topup" -> "Topup SHU" to BadgeVariant.PURPLE
            "ke_saldo_belanja", "individual" -> "Konversi Saldo" to BadgeVariant.INFO
            else -> item.tipeKonversi.replace('_', ' ').replaceFirstChar { it.uppercase() } to BadgeVariant.DEFAULT
        }
    }

    AdminSurfaceCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.namaAnggota,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = CurrencyFormatter.format(item.nominal),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusBadge(text = badgeLabel, variant = badgeVariant)
                Text(
                    text = "${item.adminName} • ${DateFormatter.formatDateTime(item.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!item.keterangan.isNullOrBlank()) {
                Text(
                    text = item.keterangan,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DistribusiFilterAndSummaryCard(
    tahunFilter: String,
    summary: ShuDistribusiSummaryDto?,
    onTahunChange: (String) -> Unit,
    onApply: () -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = tahunFilter,
                onValueChange = onTahunChange,
                label = { Text("Filter Tahun (mis. 2026)") },
                trailingIcon = {
                    if (tahunFilter.isNotEmpty()) {
                        IconButton(onClick = onClear) {
                            Icon(Icons.Rounded.Close, contentDescription = "Reset tahun")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onApply,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Terapkan")
            }
        }

        summary?.let { ds ->
            AdminSurfaceCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Rekap Alokasi SHU (${ds.totalDistribusi} transaksi selesai)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            MetricColumn(
                                label = "60% Anggota",
                                value = CurrencyFormatter.format(ds.totalShu60),
                                valueColor = BrandEmeraldDark,
                                modifier = Modifier.weight(1f),
                            )
                            MetricColumn(
                                label = "10% Pengurus",
                                value = CurrencyFormatter.format(ds.totalShu10),
                                modifier = Modifier.weight(1f),
                            )
                            MetricColumn(
                                label = "30% Cadangan",
                                value = CurrencyFormatter.format(ds.totalShu30),
                                alignEnd = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DistribusiItemCard(item: ShuDistribusiItemDto) {
    AdminSurfaceCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.namaAnggota,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Tahun Buku ${item.tahun}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = CurrencyFormatter.format(item.totalShu),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = BrandEmeraldDark,
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricColumn(
                        label = "60% Anggota",
                        value = CurrencyFormatter.format(item.shu60Percent),
                        valueColor = BrandEmeraldDark,
                        modifier = Modifier.weight(1f),
                    )
                    MetricColumn(
                        label = "10% Pengurus",
                        value = CurrencyFormatter.format(item.shu10Percent),
                        modifier = Modifier.weight(1f),
                    )
                    MetricColumn(
                        label = "30% Cadangan",
                        value = CurrencyFormatter.format(item.shu30Percent),
                        alignEnd = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(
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
