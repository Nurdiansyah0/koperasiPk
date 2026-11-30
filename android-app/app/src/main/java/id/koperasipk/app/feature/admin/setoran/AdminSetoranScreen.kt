 package id.koperasipk.app.feature.admin.setoran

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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.BrandSlate
import id.koperasipk.app.core.designsystem.ConfirmDialog
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.StatCard
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.data.SetoranKasirItemDto
import id.koperasipk.app.feature.admin.ui.AdminSurfaceCard

@Composable
fun AdminSetoranScreen(
    viewModel: AdminSetoranViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AdminSetoranEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    val confirm = state.pendingConfirm
    ConfirmDialog(
        visible = confirm != null,
        title = if (confirm?.action == "reject") "Tolak Setoran Kasir?" else "Setujui Setoran Kasir?",
        message = if (confirm?.action == "reject") {
            "Tolak setoran #${confirm.item.resolvedId} sebesar ${CurrencyFormatter.format(confirm.item.nominal)} dari ${confirm.item.resolvedKasirName}?"
        } else {
            "Konfirmasi penerimaan uang tunai ${CurrencyFormatter.format(confirm?.item?.nominal ?: 0.0)} dari ${confirm?.item?.resolvedKasirName.orEmpty()} ke brankas?"
        },
        confirmLabel = if (confirm?.action == "reject") "Tolak Setoran" else "Terima Setoran",
        isDestructive = confirm?.action == "reject",
        isLoading = state.processingId != null,
        onConfirm = { viewModel.onEvent(AdminSetoranEvent.ConfirmAction) },
        onDismiss = { viewModel.onEvent(AdminSetoranEvent.DismissConfirm) },
    )

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KoperasiTopBar(
                title = "Setoran Kasir",
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading && state.items.isEmpty() -> {
                LoadingState(
                    message = "Memuat data setoran...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.items.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(AdminSetoranEvent.Load) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(AdminSetoranEvent.Refresh) },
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
                        item(key = "summary_cards") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                StatCard(
                                    title = "Menunggu Validasi",
                                    value = CurrencyFormatter.format(state.pendingTotalNominal),
                                    subtitle = if (state.pendingItems.isEmpty()) {
                                        "0 setoran tertunda"
                                    } else {
                                        "${state.pendingItems.size} setoran perlu dicek"
                                    },
                                    icon = Icons.Rounded.HourglassTop,
                                    accentColor = Color(0xFFD97706),
                                    onClick = { viewModel.onEvent(AdminSetoranEvent.SelectTab(SetoranFilterTab.PENDING)) },
                                    modifier = Modifier.weight(1f),
                                )
                                StatCard(
                                    title = "Masuk Brankas",
                                    value = CurrencyFormatter.format(state.approvedTotalNominal),
                                    subtitle = "${state.approvedItems.size} disetujui • ${state.rejectedItems.size} ditolak",
                                    icon = Icons.Rounded.Payments,
                                    accentColor = BrandEmeraldDark,
                                    onClick = { viewModel.onEvent(AdminSetoranEvent.SelectTab(SetoranFilterTab.APPROVED)) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        item(key = "filter_tabs") {
                            SetoranSegmentedTabs(
                                selectedTab = state.selectedTab,
                                pendingCount = state.pendingItems.size,
                                approvedCount = state.approvedItems.size,
                                rejectedCount = state.rejectedItems.size,
                                onSelectTab = { viewModel.onEvent(AdminSetoranEvent.SelectTab(it)) },
                            )
                        }

                        when (state.selectedTab) {
                            SetoranFilterTab.PENDING -> {
                                if (state.pendingItems.isEmpty()) {
                                    item(key = "empty_pending") {
                                        EmptyState(
                                            title = "Tidak ada setoran tertunda",
                                            description = "Semua setoran kasir telah divalidasi ke brankas.",
                                            icon = Icons.Rounded.AccountBalanceWallet,
                                            modifier = Modifier.height(210.dp),
                                        )
                                    }
                                } else {
                                    items(
                                        items = state.pendingItems,
                                        key = { "pending_${it.resolvedId}" },
                                    ) { item ->
                                        val isItemProcessing = state.processingId == item.resolvedId
                                        PendingSetoranCard(
                                            item = item,
                                            isProcessing = isItemProcessing,
                                            processingAction = if (isItemProcessing) state.processingAction else null,
                                            buttonsEnabled = state.processingId == null,
                                            onApprove = {
                                                viewModel.onEvent(AdminSetoranEvent.RequestAction(item, "approve"))
                                            },
                                            onReject = {
                                                viewModel.onEvent(AdminSetoranEvent.RequestAction(item, "reject"))
                                            },
                                        )
                                    }
                                }
                            }

                            SetoranFilterTab.APPROVED,
                            SetoranFilterTab.REJECTED -> {
                                val isApprovedTab = state.selectedTab == SetoranFilterTab.APPROVED
                                if (state.pagedHistoryItems.isEmpty()) {
                                    item(key = "empty_history_${state.selectedTab.name}") {
                                        EmptyState(
                                            title = if (isApprovedTab) {
                                                "Belum ada setoran disetujui"
                                            } else {
                                                "Tidak ada setoran ditolak"
                                            },
                                            description = if (isApprovedTab) {
                                                "Setoran kasir yang telah Anda terima akan tercatat di sini."
                                            } else {
                                                "Belum ada pengajuan setoran kasir yang ditolak."
                                            },
                                            icon = if (isApprovedTab) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.RemoveCircleOutline
                                            },
                                            modifier = Modifier.height(210.dp),
                                        )
                                    }
                                } else {
                                    items(
                                        items = state.pagedHistoryItems,
                                        key = { "history_${it.resolvedId}" },
                                    ) { item ->
                                        HistorySetoranCard(item = item)
                                    }

                                    if (state.pagedHistoryItems.size < state.totalActiveHistoryCount) {
                                        item(key = "more_history") {
                                            val remaining = state.totalActiveHistoryCount - state.pagedHistoryItems.size
                                            OutlinedButton(
                                                onClick = { viewModel.onEvent(AdminSetoranEvent.LoadMoreHistory) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text("Muat Lebih Banyak ($remaining lagi)")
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
private fun SetoranSegmentedTabs(
    selectedTab: SetoranFilterTab,
    pendingCount: Int,
    approvedCount: Int,
    rejectedCount: Int,
    onSelectTab: (SetoranFilterTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = remember(pendingCount, approvedCount, rejectedCount) {
        listOf(
            Triple(SetoranFilterTab.PENDING, "Menunggu", pendingCount),
            Triple(SetoranFilterTab.APPROVED, "Disetujui", approvedCount),
            Triple(SetoranFilterTab.REJECTED, "Ditolak", rejectedCount),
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
                val isSelected = selectedTab == tab
                val badgeHighlight = tab == SetoranFilterTab.PENDING && count > 0 && !isSelected
                Surface(
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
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
                        Spacer(modifier = Modifier.width(5.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                badgeHighlight -> Color(0xFFD97706)
                                isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                            },
                        ) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    badgeHighlight -> Color.White
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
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
private fun PendingSetoranCard(
    item: SetoranKasirItemDto,
    isProcessing: Boolean,
    processingAction: String?,
    buttonsEnabled: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val initials = remember(item.resolvedKasirName) { extractInitials(item.resolvedKasirName) }
    val pendingAccent = Color(0xFFD97706)

    AdminSurfaceCard(
        borderColor = pendingAccent.copy(alpha = 0.40f),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            text = item.resolvedKasirName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "#STR-${item.resolvedId} • ${DateFormatter.formatDateTime(item.resolvedTanggal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(
                    text = "Menunggu",
                    variant = BadgeVariant.WARNING,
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Nominal Setoran Tunai",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = CurrencyFormatter.format(item.nominal),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReject,
                    enabled = buttonsEnabled,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (buttonsEnabled) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        },
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isProcessing && processingAction == "reject") "Menolak..." else "Tolak",
                        maxLines = 1,
                    )
                }

                Button(
                    onClick = onApprove,
                    enabled = buttonsEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandEmeraldDark,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.35f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isProcessing && processingAction == "approve") {
                            "Memproses..."
                        } else {
                            "Terima Setoran"
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistorySetoranCard(
    item: SetoranKasirItemDto,
) {
    val isApproved = item.status == "approved"
    val statusAccent = if (isApproved) BrandEmeraldDark else MaterialTheme.colorScheme.error

    AdminSurfaceCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusAccent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isApproved) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RemoveCircleOutline
                        },
                        contentDescription = null,
                        tint = statusAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.resolvedKasirName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "#STR-${item.resolvedId} • ${DateFormatter.formatDateTime(item.resolvedTanggal)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = CurrencyFormatter.format(item.nominal),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                        textDecoration = if (isApproved) TextDecoration.None else TextDecoration.LineThrough,
                    ),
                    color = if (isApproved) {
                        BrandEmeraldDark
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
                StatusBadge(
                    text = if (isApproved) "Disetujui" else "Ditolak",
                    variant = if (isApproved) BadgeVariant.SUCCESS else BadgeVariant.DANGER,
                )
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
