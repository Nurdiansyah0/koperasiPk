package id.koperasipk.app.feature.kasir.ui.dashboard

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Calendar
import id.koperasipk.app.R
import id.koperasipk.app.core.common.CurrencyFormatter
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
import id.koperasipk.app.core.designsystem.StickyCartBar
import id.koperasipk.app.feature.kasir.ui.pos.PosEffect
import id.koperasipk.app.feature.kasir.ui.pos.PosEvent
import id.koperasipk.app.feature.kasir.ui.pos.PosOverlays
import id.koperasipk.app.feature.kasir.ui.pos.PosViewModel
import id.koperasipk.app.feature.kasir.ui.pos.posModuleItems

@Composable
fun KasirDashboardScreen(
    viewModel: KasirDashboardViewModel,
    posViewModel: PosViewModel,
    onOpenPos: () -> Unit,
    onOpenPesanan: () -> Unit,
    onOpenHutang: () -> Unit,
    onOpenSetoran: () -> Unit,
    onOpenSerahTerima: () -> Unit,
    onOpenRiwayat: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistoriShu: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val posState by posViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    var isBalanceHidden by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val isShowingHero = !state.isLoading && !(state.errorMessage != null && state.dashboard == null)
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
                is KasirDashboardEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(posViewModel) {
        posViewModel.effects.collect { effect ->
            when (effect) {
                is PosEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message)
                    viewModel.onEvent(KasirDashboardEvent.Refresh)
                }
            }
        }
    }

    PosOverlays(
        state = posState,
        onEvent = posViewModel::onEvent,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading -> {
                LoadingState(
                    message = "Memuat Dashboard Kasir POS...",
                    modifier = Modifier
                        .padding(innerPadding)
                        .statusBarsPadding(),
                )
            }
            state.errorMessage != null && state.dashboard == null -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(KasirDashboardEvent.Load) },
                    modifier = Modifier
                        .padding(innerPadding)
                        .statusBarsPadding(),
                )
            }
            else -> {
                val dash = state.dashboard
                val cartQtyMap = remember(posState.cart) {
                    posState.cart.associate { it.barangId to it.qty }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    KoperasiPullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = {
                            viewModel.onEvent(KasirDashboardEvent.Refresh)
                            posViewModel.onEvent(PosEvent.Refresh)
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                bottom = if (posState.cart.isNotEmpty()) 88.dp else 16.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                        // 1. Immersive Hero Kasir Header
                        item(key = "immersive_hero_header") {
                            KasirHeroHeader(
                                saldoKas = CurrencyFormatter.format(dash?.saldoKas ?: 0.0),
                                shu = CurrencyFormatter.formatPlain(dash?.shu ?: 0.0),
                                shuBulanIni = CurrencyFormatter.formatPlain(dash?.shuBulanIni ?: 0.0),
                                transaksiHariIniCount = dash?.totalTransaksiHariIni ?: 0,
                                isBalanceHidden = isBalanceHidden,
                                onToggleVisibility = { isBalanceHidden = !isBalanceHidden },
                                onOpenRiwayat = onOpenRiwayat,
                                onOpenHistoriShu = onOpenHistoriShu,
                            )
                        }

                        // 2. Quick Action Strip (Mobbin style)
                        item(key = "quick_actions") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SectionHeader(title = "Pintasan")
                                QuickActionRow(
                                    actions = listOf(
                                        QuickActionItem(
                                            label = "Pesanan",
                                            icon = Icons.Rounded.ShoppingBag,
                                            badgeCount = dash?.pendingPesanan ?: 0,
                                            onClick = onOpenPesanan,
                                        ),
                                        QuickActionItem(
                                            label = "Hutang",
                                            icon = Icons.Rounded.CreditCard,
                                            badgeCount = dash?.pendingHutang ?: 0,
                                            onClick = onOpenHutang,
                                        ),
                                        QuickActionItem(
                                            label = "Setor Kas",
                                            icon = Icons.Rounded.AccountBalance,
                                            onClick = onOpenSetoran,
                                        ),
                                        QuickActionItem(
                                            label = "Serah Terima",
                                            icon = Icons.Rounded.SwapHoriz,
                                            badgeCount = dash?.pendingSerahTerima ?: 0,
                                            onClick = onOpenSerahTerima,
                                        ),
                                    ),
                                )
                            }
                        }

                        // 3. Stat Card (Omset Hari Ini)
                        item(key = "stats_row") {
                            StatCard(
                                title = "Omset Hari Ini",
                                value = CurrencyFormatter.format(dash?.totalPendapatanHariIni ?: 0.0),
                                subtitle = "${dash?.totalTransaksiHariIni ?: 0} struk • ${dash?.totalItemTerjualHariIni ?: 0} item terjual",
                                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                                accentColor = BrandEmeraldDark,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                onClick = onOpenRiwayat,
                            )
                        }

                        // 4. POS Module (Terlaris + Search + Katalog Produk)
                        posModuleItems(
                            state = posState,
                            cartQtyMap = cartQtyMap,
                            focusManager = focusManager,
                            onEvent = posViewModel::onEvent,
                            onLihatSemua = onOpenPos,
                        )
                    }
                    }

                    if (posState.cart.isNotEmpty()) {
                        StickyCartBar(
                            itemCount = posState.totalItemCount,
                            totalFormatted = CurrencyFormatter.format(posState.cartPreviewTotal),
                            ctaLabel = "Lanjut Bayar",
                            onClick = { posViewModel.onEvent(PosEvent.SetCartSheetVisible(true)) },
                            onClear = { posViewModel.onEvent(PosEvent.ClearCart) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KasirHeroHeader(
    saldoKas: String,
    shu: String,
    shuBulanIni: String,
    transaksiHariIniCount: Int,
    isBalanceHidden: Boolean,
    onToggleVisibility: () -> Unit,
    onOpenRiwayat: () -> Unit,
    onOpenHistoriShu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val targetHeroHeight = remember(configuration) {
        configuration.screenHeightDp.dp * 0.35f
    }
    val namaBulanBerjalan = remember {
        val bulan = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember",
        )
        val idx = Calendar.getInstance().get(Calendar.MONTH)
        bulan.getOrElse(idx) { "" }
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
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top row: [logo] Koperasi PK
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
            }

            // Saldo Kas Laci + toggle button
            val prefixText = remember(saldoKas, isBalanceHidden) {
                if (isBalanceHidden) "Rp"
                else if (saldoKas.startsWith("-Rp ")) "-Rp"
                else if (saldoKas.startsWith("Rp ")) "Rp"
                else ""
            }
            val amountText = remember(saldoKas, isBalanceHidden) {
                if (isBalanceHidden) {
                    "••••••"
                } else {
                    val prefix = if (saldoKas.startsWith("-Rp ")) "-Rp " else if (saldoKas.startsWith("Rp ")) "Rp " else ""
                    if (prefix.isNotEmpty()) saldoKas.removePrefix(prefix) else saldoKas
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Saldo Kas Laci",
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
                                        "Tampilkan saldo kas"
                                    } else {
                                        "Sembunyikan saldo kas"
                                    },
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (isBalanceHidden) "••••••" else shu,
                                modifier = Modifier.alignByBaseline(),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "SHU",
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenHistoriShu)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                    contentDescription = null,
                    tint = Color(0xFF6EE7B7),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isBalanceHidden) {
                        "•••••• pendapatan SHU di $namaBulanBerjalan"
                    } else {
                        "$shuBulanIni pendapatan SHU di $namaBulanBerjalan"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = Color(0xFFCBD5E1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Lihat histori SHU",
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = targetHeroHeight * 0.08f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenRiwayat)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                    contentDescription = null,
                    tint = Color(0xFF6EE7B7),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isBalanceHidden) {
                        "•••••• • Lihat Riwayat"
                    } else {
                        "$transaksiHariIniCount transaksi hari ini • Lihat Riwayat"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = Color(0xFFCBD5E1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Lihat riwayat transaksi",
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(18.dp),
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
