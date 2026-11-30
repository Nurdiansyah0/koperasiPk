package id.koperasipk.app.feature.kasir.ui.setoran

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.ConfirmDialog
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.RupiahTextField
import id.koperasipk.app.core.designsystem.SectionHeader
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.core.designsystem.statusBadgeVariant
import kotlin.math.roundToLong

private val QUICK_SETORAN_AMOUNTS = listOf(
    100_000L to "100 rb",
    250_000L to "250 rb",
    500_000L to "500 rb",
    1_000_000L to "1 jt",
)

@Composable
fun SetoranKasirScreen(
    viewModel: SetoranKasirViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val view = LocalView.current
    val darkTheme = isSystemInDarkTheme()
    DisposableEffect(view, darkTheme) {
        val window = if (!view.isInEditMode) view.context.findActivity()?.window else null
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.isAppearanceLightStatusBars = !darkTheme
        onDispose {}
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SetoranKasirEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    val confirmNominal = state.confirmSubmitNominal
    ConfirmDialog(
        visible = confirmNominal != null,
        title = "Ajukan Setoran Kas?",
        message = if (confirmNominal != null) {
            "Setoran kas fisik sebesar ${CurrencyFormatter.format(confirmNominal)} akan diajukan ke Admin untuk divalidasi."
        } else {
            ""
        },
        confirmLabel = "Ya, Ajukan",
        isDestructive = false,
        isLoading = state.isSubmitting,
        onConfirm = { viewModel.onEvent(SetoranKasirEvent.ConfirmSubmitSetoran) },
        onDismiss = { viewModel.onEvent(SetoranKasirEvent.DismissSubmitConfirm) },
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    KoperasiTopBar(title = "Setoran Kasir", onBack = onBack)
                    LoadingState(
                        message = "Memuat riwayat setoran...",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            state.errorMessage != null && state.riwayat.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    KoperasiTopBar(title = "Setoran Kasir", onBack = onBack)
                    ErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = { viewModel.onEvent(SetoranKasirEvent.Load) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            else -> {
                val filterLabels = remember { SetoranStatusFilter.entries.map { it.label } }
                val displayedRiwayat = state.filteredRiwayat
                val groupedRiwayat = remember(displayedRiwayat) {
                    displayedRiwayat.groupBy { DateFormatter.dateKey(it.createdAt) }
                }

                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(SetoranKasirEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding(),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "immersive_setoran_card") {
                            SetoranCombinedTopCard(
                                state = state,
                                onBack = onBack,
                                onNominalChange = { viewModel.onEvent(SetoranKasirEvent.NominalChanged(it)) },
                                onSubmitConfirm = { viewModel.onEvent(SetoranKasirEvent.RequestSubmitConfirm) },
                            )
                        }

                        if (state.riwayat.isNotEmpty()) {
                            item(key = "setoran_summary") {
                                SetoranSummaryBanner(
                                    pendingCount = state.pendingCount,
                                    totalPendingNominal = state.totalPendingNominal,
                                    totalApprovedNominal = state.totalApprovedNominal,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }

                        item(key = "riwayat_header") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SectionHeader(
                                    title = "Riwayat Setoran Saya",
                                    subtitle = "${displayedRiwayat.size} pengajuan",
                                )
                                FilterChipBar(
                                    options = filterLabels,
                                    selected = state.statusFilter.label,
                                    onSelect = { label ->
                                        SetoranStatusFilter.entries.find { it.label == label }?.let {
                                            viewModel.onEvent(SetoranKasirEvent.FilterSelected(it))
                                        }
                                    },
                                )
                            }
                        }

                        if (displayedRiwayat.isEmpty()) {
                            item(key = "empty_setoran") {
                                EmptyState(
                                    title = "Belum ada riwayat setoran",
                                    description = if (state.riwayat.isEmpty()) {
                                        "Setoran kas yang Anda ajukan akan muncul di sini."
                                    } else {
                                        "Tidak ada setoran dengan status ${state.statusFilter.label}."
                                    },
                                    icon = Icons.Rounded.AccountBalance,
                                    modifier = Modifier
                                        .height(200.dp)
                                        .padding(horizontal = 16.dp),
                                )
                            }
                        } else {
                            groupedRiwayat.forEach { (dateKey, groupItems) ->
                                val headerTitle = DateFormatter.formatGroupHeaderDate(groupItems.firstOrNull()?.createdAt)
                                val approvedSubtotal = groupItems
                                    .filter { it.status.equals("approved", ignoreCase = true) }
                                    .sumOf { it.nominal }

                                item(key = "header_$dateKey") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = headerTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = "${groupItems.size} setoran • ${CurrencyFormatter.format(approvedSubtotal)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                items(
                                    items = groupItems,
                                    key = { it.resolvedId },
                                ) { item ->
                                    val statusLabel = when (item.status.lowercase()) {
                                        "pending" -> "Menunggu"
                                        "approved" -> "Disetujui"
                                        "rejected" -> "Ditolak"
                                        else -> item.status
                                    }
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column {
                                                Text(
                                                    text = CurrencyFormatter.format(item.nominal),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.Bold,
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = DateFormatter.formatDateTime(item.createdAt),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            StatusBadge(
                                                text = statusLabel,
                                                variant = statusBadgeVariant(item.status),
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
private fun SetoranCombinedTopCard(
    state: SetoranKasirUiState,
    onBack: () -> Unit,
    onNominalChange: (String) -> Unit,
    onSubmitConfirm: () -> Unit,
) {
    val saldoKasLaci = state.saldoKasLaci
    val formattedSaldo = CurrencyFormatter.format(saldoKasLaci ?: 0.0)
    val prefixText = remember(formattedSaldo) {
        when {
            formattedSaldo.startsWith("-Rp ") -> "-Rp"
            formattedSaldo.startsWith("Rp ") -> "Rp"
            else -> ""
        }
    }
    val amountText = remember(formattedSaldo) {
        val prefix = when {
            formattedSaldo.startsWith("-Rp ") -> "-Rp "
            formattedSaldo.startsWith("Rp ") -> "Rp "
            else -> ""
        }
        if (prefix.isNotEmpty()) formattedSaldo.removePrefix(prefix) else formattedSaldo
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "Setoran Kasir",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Saldo Kas Laci",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (saldoKasLaci != null && prefixText.isNotEmpty()) {
                        Text(
                            text = prefixText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Text(
                        text = if (saldoKasLaci == null) "-" else amountText,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = BrandEmeraldDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val remaining = state.estimatedRemainingCash
                if (remaining != null && state.parsedNominal > 0.0) {
                    Text(
                        text = "Estimasi sisa setelah setor: ${CurrencyFormatter.format(remaining)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (remaining < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            RupiahTextField(
                value = state.nominalText,
                onValueChange = onNominalChange,
                label = "Nominal Setoran",
                placeholder = "500000",
                errorMessage = state.nominalError,
                enabled = !state.isSubmitting,
                onImeAction = onSubmitConfirm,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_SETORAN_AMOUNTS.forEach { (amount, label) ->
                    FilterChip(
                        selected = state.nominalText == amount.toString(),
                        onClick = { onNominalChange(amount.toString()) },
                        label = { Text(label) },
                        enabled = !state.isSubmitting,
                    )
                }
                if ((saldoKasLaci ?: 0.0) > 0.0) {
                    val allDigits = (saldoKasLaci ?: 0.0).roundToLong().toString()
                    FilterChip(
                        selected = state.nominalText == allDigits,
                        onClick = { onNominalChange(allDigits) },
                        label = { Text("Setor Semua") },
                        enabled = !state.isSubmitting,
                    )
                }
            }

            Button(
                onClick = onSubmitConfirm,
                enabled = !state.isSubmitting,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (state.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Ajukan Setoran", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SetoranSummaryBanner(
    pendingCount: Int,
    totalPendingNominal: Double,
    totalApprovedNominal: Double,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Menunggu ACC ($pendingCount)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = CurrencyFormatter.format(totalPendingNominal),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD97706),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            VerticalDivider(
                modifier = Modifier.height(34.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = "Total Disetujui",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = CurrencyFormatter.format(totalApprovedNominal),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = BrandEmeraldDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}
