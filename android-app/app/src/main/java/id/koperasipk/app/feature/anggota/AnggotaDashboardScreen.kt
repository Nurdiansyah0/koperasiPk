package id.koperasipk.app.feature.anggota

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import java.util.Calendar
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.R
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.datastore.UserSession
import id.koperasipk.app.core.designsystem.BrandEmerald
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.BrandSlate
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.SectionHeader
import id.koperasipk.app.core.designsystem.ShimmerBox
import id.koperasipk.app.core.designsystem.StickyCartBar

@Composable
fun AnggotaDashboardScreen(
    viewModel: AnggotaDashboardViewModel,
    belanjaViewModel: BelanjaViewModel,
    session: UserSession,
    onNavigateBelanja: () -> Unit,
    onNavigateBayarHutang: () -> Unit,
    onNavigateHistoriShu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val belanjaState by belanjaViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val profil = state.profil
    val hasProfil = profil != null
    val statusBarHeightPx = WindowInsets.statusBars.getTop(LocalDensity.current)
    val isHeroUnderStatusBar by remember(listState, hasProfil, statusBarHeightPx) {
        derivedStateOf {
            if (!hasProfil || listState.firstVisibleItemIndex > 0) {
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
                is AnggotaDashboardEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(belanjaViewModel) {
        belanjaViewModel.effects.collect { effect ->
            when (effect) {
                is BelanjaEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message)
                    viewModel.onEvent(AnggotaDashboardEvent.Refresh)
                }
            }
        }
    }

    BelanjaTicketAndCartOverlays(
        state = belanjaState,
        session = session,
        onEvent = belanjaViewModel::onEvent,
    )

    if (state.showQrDialog) {
        val memberCode = "#${profil?.anggotaId ?: session.anggotaId ?: session.username}"
        val memberName = profil?.namaLengkap?.takeIf { it.isNotBlank() } ?: session.name
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(AnggotaDashboardEvent.DismissQrDialog) },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Kartu Digital Anggota",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = "QR Anggota",
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .size(112.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = memberCode,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Text(
                        text = memberName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Tunjukkan ID / QR ini ke kasir saat berbelanja di Koperasi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.onEvent(AnggotaDashboardEvent.DismissQrDialog) }) {
                    Text("Tutup", fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading && profil == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        shape = RoundedCornerShape(24.dp),
                    )
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                        shape = RoundedCornerShape(16.dp),
                    )
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            }
            state.errorMessage != null && profil == null -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(AnggotaDashboardEvent.Refresh) },
                    modifier = Modifier
                        .padding(innerPadding)
                        .statusBarsPadding(),
                )
            }
            else -> {
                val cartQtyMap = remember(belanjaState.cartItems) {
                    belanjaState.cartItems.associate { it.barangId to it.qty }
                }
                val focusManager = LocalFocusManager.current

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    KoperasiPullToRefreshBox(
                        isRefreshing = state.isRefreshing || belanjaState.isRefreshing,
                        onRefresh = {
                            viewModel.onEvent(AnggotaDashboardEvent.Refresh)
                            belanjaViewModel.onEvent(BelanjaEvent.Refresh)
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val memberIdBadge = "ID: #${profil?.anggotaId ?: session.anggotaId ?: session.username}"
                        val saldoValue = CurrencyFormatter.format(profil?.saldo ?: 0.0)
                        val shuValue = CurrencyFormatter.formatPlain(profil?.shu ?: 0.0)
                        val shuBulanIniValue = CurrencyFormatter.formatPlain(profil?.shuBulanIni ?: 0.0)

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .imePadding(),
                            contentPadding = PaddingValues(
                                bottom = if (belanjaState.cartItems.isNotEmpty()) 96.dp else 16.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                        item(key = "immersive_hero_header") {
                            AnggotaHeroHeader(
                                memberId = memberIdBadge,
                                saldo = saldoValue,
                                shu = shuValue,
                                shuBulanIni = shuBulanIniValue,
                                isBalanceHidden = state.isBalanceHidden,
                                onToggleVisibility = { viewModel.onEvent(AnggotaDashboardEvent.ToggleBalanceVisibility) },
                                onNavigateHistoriShu = onNavigateHistoriShu,
                            )
                        }

                        item(key = "quick_actions") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SectionHeader(title = "Layanan Anggota")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val errorAccent = MaterialTheme.colorScheme.error
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Surface(
                                            onClick = onNavigateBayarHutang,
                                            shape = CircleShape,
                                            color = errorAccent.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, errorAccent.copy(alpha = 0.18f)),
                                            modifier = Modifier.size(52.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CreditCard,
                                                    contentDescription = "Bayar Hutang",
                                                    tint = errorAccent,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Bayar Hutang",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f),
                                        ),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.HourglassEmpty,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = "Layanan Lainnya",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Text(
                                                    text = "Sedang dalam pengembangan",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        belanjaModuleItems(
                            state = belanjaState,
                            cartQtyMap = cartQtyMap,
                            focusManager = focusManager,
                            onEvent = belanjaViewModel::onEvent,
                            onLihatSemua = onNavigateBelanja,
                            compact = true,
                        )
                        }
                    }

                    if (belanjaState.cartItems.isNotEmpty()) {
                        StickyCartBar(
                            itemCount = belanjaState.cartTotalItemCount,
                            totalFormatted = CurrencyFormatter.format(belanjaState.cartEstimatedTotal),
                            ctaLabel = "Keranjang",
                            onClick = { belanjaViewModel.onEvent(BelanjaEvent.OpenCartSheet) },
                            onClear = { belanjaViewModel.onEvent(BelanjaEvent.ClearCart) },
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
private fun AnggotaHeroHeader(
    memberId: String,
    saldo: String,
    shu: String,
    shuBulanIni: String,
    isBalanceHidden: Boolean,
    onToggleVisibility: () -> Unit,
    onNavigateHistoriShu: () -> Unit,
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
            // Top row: [logo] Koperasi PK + member ID badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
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

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = BrandEmerald.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.40f)),
                ) {
                    Text(
                        text = memberId,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

            // Balance display + toggle button + SHU
            val prefixText = remember(saldo, isBalanceHidden) {
                if (isBalanceHidden) "Rp"
                else if (saldo.startsWith("-Rp ")) "-Rp"
                else if (saldo.startsWith("Rp ")) "Rp"
                else ""
            }
            val amountText = remember(saldo, isBalanceHidden) {
                if (isBalanceHidden) {
                    "••••••"
                } else {
                    val prefix = if (saldo.startsWith("-Rp ")) "-Rp " else if (saldo.startsWith("Rp ")) "Rp " else ""
                    if (prefix.isNotEmpty()) saldo.removePrefix(prefix) else saldo
                }
            }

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
                                    "Tampilkan saldo"
                                } else {
                                    "Sembunyikan saldo"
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

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = targetHeroHeight * 0.08f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onNavigateHistoriShu)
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
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}
