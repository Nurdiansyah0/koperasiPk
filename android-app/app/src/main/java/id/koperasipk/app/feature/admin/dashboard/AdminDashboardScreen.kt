package id.koperasipk.app.feature.admin.dashboard

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.R
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmerald
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.BrandSlate
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.QuickActionItem
import id.koperasipk.app.core.designsystem.QuickActionRow
import id.koperasipk.app.core.designsystem.SectionHeader
import id.koperasipk.app.core.designsystem.StatCard
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.admin.ui.AdminSurfaceCard
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun AdminDashboardScreen(
    viewModel: AdminDashboardViewModel,
    onNavigateBarang: () -> Unit,
    onNavigateLaporan: () -> Unit,
    onNavigateSetoran: () -> Unit,
    onNavigateShu: () -> Unit,
    onNavigateSelisih: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var isBalanceHidden by remember { mutableStateOf(false) }

    val isShowingHero = !state.isLoading && state.data != null
    val statusBarHeightPx = WindowInsets.statusBars.getTop(LocalDensity.current)
    val isHeroUnderStatusBar by remember(listState, isShowingHero, statusBarHeightPx) {
        derivedStateOf {
            if (!isShowingHero || listState.firstVisibleItemIndex > 0) {
                false
            } else {
                val heroItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
                heroItem == null || (heroItem.offset + heroItem.size) > statusBarHeightPx
            }
        }
    }
    val view = LocalView.current
    val darkTheme = isSystemInDarkTheme()
    val useLightIcons = isHeroUnderStatusBar || darkTheme

    DisposableEffect(view, darkTheme, useLightIcons) {
        val window = if (!view.isInEditMode) view.context.findActivity()?.window else null
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        insetsController?.isAppearanceLightStatusBars = !useLightIcons
        onDispose {
            insetsController?.isAppearanceLightStatusBars = !darkTheme
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is AdminDashboardEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        val data = state.data
        when {
            state.isLoading && data == null -> {
                LoadingState(
                    message = "Memuat metrik operasional koperasi...",
                    modifier = Modifier
                        .padding(innerPadding)
                        .statusBarsPadding(),
                )
            }
            state.errorMessage != null && data == null -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(AdminDashboardEvent.Load) },
                    modifier = Modifier
                        .padding(innerPadding)
                        .statusBarsPadding(),
                )
            }
            data != null -> {
                // totalHutangBeredar already includes pending credit orders — show pending as memo without double-counting.
                val totalEksposurPiutang = data.totalHutangBeredar
                val totalPenopangKoperasi = data.totalAsetBarang + data.totalSaldoAnggota + data.totalShuTersedia
                val realHutangRatio = if (totalEksposurPiutang > 0.0) {
                    if (totalPenopangKoperasi > 0.0) {
                        ((totalEksposurPiutang / totalPenopangKoperasi) * 100.0).roundToInt()
                    } else {
                        100
                    }
                } else {
                    0
                }
                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(AdminDashboardEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item(key = "immersive_hero_header") {
                            AdminHeroHeader(
                                omsetFormatted = CurrencyFormatter.format(data.totalPendapatanHariIni),
                                labaFormatted = CurrencyFormatter.formatPlain(data.totalKeuntunganHariIni),
                                transaksiHariIniCount = data.totalTransaksiHariIni,
                                isBalanceHidden = isBalanceHidden,
                                onToggleVisibility = { isBalanceHidden = !isBalanceHidden },
                                onOpenLaporan = onNavigateLaporan,
                            )
                        }

                        item(key = "quick_actions") {
                            val placeholderTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f)
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SectionHeader(
                                    title = "Pintasan Operasional",
                                )
                                QuickActionRow(
                                    distributeEvenly = false,
                                    actions = listOf(
                                        QuickActionItem(
                                            label = "Terima Setor",
                                            icon = Icons.Rounded.Payments,
                                            badgeCount = data.setoranPendingCount,
                                            onClick = onNavigateSetoran,
                                        ),
                                        QuickActionItem(
                                            label = "Audit Kasir",
                                            icon = Icons.Rounded.Scale,
                                            onClick = onNavigateSelisih,
                                        ),
                                        QuickActionItem(
                                            label = "Segera Hadir",
                                            icon = Icons.Rounded.HourglassEmpty,
                                            tint = placeholderTint,
                                            onClick = {
                                                coroutineScope.launch {
                                                    snackbarHostState.currentSnackbarData?.dismiss()
                                                    snackbarHostState.showSnackbar("Fitur sedang dalam pengembangan")
                                                }
                                            },
                                        ),
                                    ),
                                )
                            }
                        }

                        if (data.expiredCount > 0) {
                            item(key = "alert_expired") {
                                OperationalAlertBanner(
                                    title = "Waspada Kadaluarsa: ${data.expiredCount} Barang Lewat Tanggal",
                                    description = "Segera tarik / musnahkan (write-off) dari rak toko dan gudang.",
                                    icon = Icons.Rounded.ErrorOutline,
                                    accentColor = MaterialTheme.colorScheme.error,
                                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    onClick = onNavigateBarang,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }

                        if (data.nearExpiryCount > 0) {
                            item(key = "alert_near_expiry") {
                                val nearExpiryAccent = Color(0xFFEA580C)
                                OperationalAlertBanner(
                                    title = "Mendekati Kadaluarsa: ${data.nearExpiryCount} Barang (≤ 30 Hari)",
                                    description = "Prioritaskan rotasi FEFO di etalase toko.",
                                    icon = Icons.Rounded.WarningAmber,
                                    accentColor = nearExpiryAccent,
                                    containerColor = nearExpiryAccent.copy(alpha = 0.12f),
                                    onClick = onNavigateBarang,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }

                        item(key = "header_aset") {
                            SectionHeader(
                                title = "Aset",
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }

                        item(key = "grid_assets_2") {
                            val totalShuPool = data.totalShuTersedia + data.totalShuPengurus + data.totalShuKoperasi
                            StatCard(
                                title = "Total Dana SHU",
                                value = CurrencyFormatter.format(totalShuPool),
                                subtitle = "Anggota ${CurrencyFormatter.format(data.totalShuTersedia)} • Pengurus ${CurrencyFormatter.format(data.totalShuPengurus)} • Cadangan ${CurrencyFormatter.format(data.totalShuKoperasi)}",
                                icon = Icons.Rounded.CardGiftcard,
                                accentColor = Color(0xFFBE185D),
                                onClick = onNavigateShu,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                            )
                        }

                        item(key = "card_piutang") {
                            val ratioColor = when {
                                realHutangRatio > 80 -> MaterialTheme.colorScheme.error
                                realHutangRatio > 50 -> Color(0xFFD97706)
                                else -> BrandEmeraldDark
                            }
                            val piutangAmountColor = when {
                                realHutangRatio > 80 -> MaterialTheme.colorScheme.error
                                realHutangRatio > 50 -> Color(0xFFD97706)
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            val statusLabel = when {
                                realHutangRatio > 80 -> "Risiko tinggi — dorong pelunasan"
                                realHutangRatio > 50 -> "Perlu perhatian likuiditas"
                                else -> "Likuiditas sehat"
                            }
                            AdminSurfaceCard(
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "TOTAL PIUTANG & EKSPOSUR",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = CurrencyFormatter.format(totalEksposurPiutang),
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    fontFeatureSettings = "tnum",
                                                ),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = piutangAmountColor,
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (data.transaksiPendingCount > 0) {
                                                    "${data.transaksiPendingCount} order hutang pending (${CurrencyFormatter.format(data.transaksiPendingNominal)})"
                                                } else {
                                                    "Tidak ada order hutang pending"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(ratioColor.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CreditCard,
                                                contentDescription = null,
                                                tint = ratioColor,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Rasio terhadap Aset Penopang",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "$realHutangRatio%",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            fontWeight = FontWeight.Bold,
                                            color = ratioColor,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (realHutangRatio.coerceIn(0, 100)) / 100f },
                                        color = ratioColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        StatusBadge(
                                            text = statusLabel,
                                            variant = when {
                                                realHutangRatio > 80 -> BadgeVariant.DANGER
                                                realHutangRatio > 50 -> BadgeVariant.WARNING
                                                else -> BadgeVariant.SUCCESS
                                            },
                                        )
                                        Text(
                                            text = "Penopang: ${CurrencyFormatter.format(totalPenopangKoperasi)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        }
    }
}

@Composable
private fun AdminHeroHeader(
    omsetFormatted: String,
    labaFormatted: String,
    transaksiHariIniCount: Int,
    isBalanceHidden: Boolean,
    onToggleVisibility: () -> Unit,
    onOpenLaporan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val targetHeroHeight = remember(configuration) {
        configuration.screenHeightDp.dp * 0.28f
    }

    val prefixText = remember(omsetFormatted, isBalanceHidden) {
        if (isBalanceHidden) "Rp"
        else if (omsetFormatted.startsWith("-Rp ")) "-Rp"
        else if (omsetFormatted.startsWith("Rp ")) "Rp"
        else ""
    }
    val amountText = remember(omsetFormatted, isBalanceHidden) {
        if (isBalanceHidden) {
            "••••••"
        } else {
            val prefix = if (omsetFormatted.startsWith("-Rp ")) "-Rp " else if (omsetFormatted.startsWith("Rp ")) "Rp " else ""
            if (prefix.isNotEmpty()) omsetFormatted.removePrefix(prefix) else omsetFormatted
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = targetHeroHeight),
        shape = RoundedCornerShape(
            topStart = 0.dp,
            topEnd = 0.dp,
            bottomStart = 28.dp,
            bottomEnd = 28.dp,
        ),
        color = BrandNavy,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = targetHeroHeight)
                .background(
                    Brush.linearGradient(
                        colors = listOf(BrandNavy, BrandSlate),
                    )
                )
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                BrandEmerald.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.90f, size.height * 0.20f),
                            radius = size.maxDimension * 0.60f,
                        ),
                        center = Offset(size.width * 0.90f, size.height * 0.20f),
                        radius = size.maxDimension * 0.60f,
                    )
                }
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.koperasi_logo),
                    contentDescription = "Logo Koperasi",
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Fit,
                )
                Text(
                    text = "Koperasi PK",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    ),
                    color = Color.White,
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = "ADMIN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Penjualan Toko Hari Ini",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (prefixText.isNotEmpty()) {
                        Text(
                            text = prefixText,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color(0xFFCBD5E1),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = amountText,
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum",
                                    lineHeight = 44.sp,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = onToggleVisibility,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = if (isBalanceHidden) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = if (isBalanceHidden) {
                                        "Tampilkan nominal"
                                    } else {
                                        "Sembunyikan nominal"
                                    },
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (isBalanceHidden) "••••••" else labaFormatted,
                                modifier = Modifier.alignByBaseline(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = Color(0xFF6EE7B7),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Laba Hari Ini",
                                modifier = Modifier.alignByBaseline(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color(0xFF94A3B8),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Surface(
                onClick = onOpenLaporan,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                            contentDescription = null,
                            tint = Color(0xFF6EE7B7),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isBalanceHidden) {
                                "•••••• • Lihat Laporan Transaksi"
                            } else {
                                "$transaksiHariIniCount struk selesai hari ini • Lihat Laporan"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color(0xFFE2E8F0),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Lihat laporan transaksi",
                        tint = Color(0xFFCBD5E1),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OperationalAlertBanner(
    title: String,
    description: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accentColor)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = accentColor,
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}
