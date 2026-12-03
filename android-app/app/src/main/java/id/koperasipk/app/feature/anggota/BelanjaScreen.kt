package id.koperasipk.app.feature.anggota

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.database.CachedBarangEntity
import id.koperasipk.app.core.datastore.UserSession
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.FilterChipBar
import id.koperasipk.app.core.designsystem.KoperasiBottomSheet
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.SectionHeader
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.core.designsystem.StickyCartBar
import id.koperasipk.app.feature.admin.barang.BarangImageHelper

@Composable
fun BelanjaScreen(
    viewModel: BelanjaViewModel,
    session: UserSession,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is BelanjaEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    BelanjaTicketAndCartOverlays(
        state = state,
        session = session,
        onEvent = viewModel::onEvent,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            KoperasiTopBar(
                title = "Katalog Belanja",
                subtitle = "${state.filteredCatalogItems.size} barang tersedia",
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading && state.catalogItems.isEmpty() -> {
                LoadingState(
                    message = "Memuat katalog barang...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.catalogItems.isEmpty() -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(BelanjaEvent.Refresh) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                val cartQtyMap = remember(state.cartItems) {
                    state.cartItems.associate { it.barangId to it.qty }
                }
                val focusManager = LocalFocusManager.current

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    KoperasiPullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = { viewModel.onEvent(BelanjaEvent.Refresh) },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .imePadding(),
                            contentPadding = PaddingValues(
                                top = 12.dp,
                                bottom = if (state.cartItems.isNotEmpty()) 108.dp else 20.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            belanjaModuleItems(
                                state = state,
                                cartQtyMap = cartQtyMap,
                                focusManager = focusManager,
                                onEvent = viewModel::onEvent,
                            )
                        }
                    }

                    if (state.cartItems.isNotEmpty()) {
                        StickyCartBar(
                            itemCount = state.cartTotalItemCount,
                            totalFormatted = CurrencyFormatter.format(state.cartEstimatedTotal),
                            ctaLabel = "Keranjang",
                            onClick = { viewModel.onEvent(BelanjaEvent.OpenCartSheet) },
                            onClear = { viewModel.onEvent(BelanjaEvent.ClearCart) },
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
fun BelanjaTicketAndCartOverlays(
    state: BelanjaUiState,
    session: UserSession,
    onEvent: (BelanjaEvent) -> Unit,
) {
    state.createdTicket?.let { ticket ->
        AlertDialog(
            onDismissRequest = { onEvent(BelanjaEvent.DismissTicketDialog) },
            title = { Text("Tiket Tarik Tunai Terbit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tunjukkan kode ini kepada kasir toko:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = ticket.kodePenarikan,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Hak ${ticket.sumberDana.uppercase()} ditarik:", style = MaterialTheme.typography.bodySmall)
                        Text(CurrencyFormatter.format(ticket.nominalTarik), fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Potong belanja:", style = MaterialTheme.typography.bodySmall)
                        Text("-${CurrencyFormatter.format(ticket.potongBelanja)}", fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Kas bersih diterima:", fontWeight = FontWeight.Bold)
                        Text(
                            text = CurrencyFormatter.format(ticket.uangBersihDiserahkan),
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandEmeraldDark,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onEvent(BelanjaEvent.DismissTicketDialog) }) {
                    Text("Saya Mengerti")
                }
            },
        )
    }

    if (state.showCartSheet) {
        KoperasiBottomSheet(
            onDismissRequest = { onEvent(BelanjaEvent.DismissCartSheet) },
            title = "Keranjang Belanja",
            subtitle = "${state.cartTotalItemCount} item terpilih",
            footer = {
                Button(
                    onClick = { onEvent(BelanjaEvent.SubmitCheckout) },
                    enabled = !state.isSubmitting && state.cartItems.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    if (state.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memproses Transaksi...")
                    } else {
                        Text(
                            text = "Konfirmasi Checkout (${CurrencyFormatter.format(state.cartEstimatedTotal)})",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
        ) {
            CartCheckoutSheetContent(
                state = state,
                session = session,
                onEvent = onEvent,
            )
        }
    }
}

fun LazyListScope.belanjaModuleItems(
    state: BelanjaUiState,
    cartQtyMap: Map<Int, Int>,
    focusManager: FocusManager,
    onEvent: (BelanjaEvent) -> Unit,
    maxCatalogItems: Int? = null,
    onLihatSemua: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    if (!compact) {
        item(key = "belanja_filter_chips") {
            FilterChipBar(
                options = BelanjaUiState.filterOptions,
                selected = state.selectedFilter,
                onSelect = { onEvent(BelanjaEvent.FilterSelected(it)) },
                contentPadding = PaddingValues(horizontal = 16.dp),
            )
        }
    }

    if (state.selectedFilter != BelanjaUiState.FILTER_LOW_STOCK &&
        state.searchQuery.isBlank() &&
        state.paketList.isNotEmpty()
    ) {
        item(key = "belanja_paket_header") {
            SectionHeader(
                title = "Terlaris",
                subtitle = if (compact) null else "Paket genap tanpa pecahan 500",
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item(key = "belanja_paket_carousel") {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
            ) {
                items(
                    items = state.paketList,
                    key = { it.id },
                ) { paket ->
                    PaketCard(
                        paket = paket,
                        onAdd = { onEvent(BelanjaEvent.AddPaket(paket)) },
                        compact = compact,
                    )
                }
            }
        }
    }

    item(key = "belanja_search_bar") {
        if (compact) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(38.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = "Cari nama barang di katalog...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = { onEvent(BelanjaEvent.SearchChanged(it)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onEvent(BelanjaEvent.SearchChanged("")) },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Hapus pencarian",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { onEvent(BelanjaEvent.SearchChanged(it)) },
                placeholder = { Text("Cari nama barang di katalog...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onEvent(BelanjaEvent.SearchChanged("")) }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
        }
    }

    item(key = "belanja_catalog_header") {
        SectionHeader(
            title = when {
                state.searchQuery.isNotBlank() -> "Hasil Pencarian"
                state.selectedFilter == BelanjaUiState.FILTER_LOW_STOCK -> "Barang Stok Menipis"
                state.selectedFilter == BelanjaUiState.FILTER_BUNDLES -> "Semua Barang (Kombinasi Paket)"
                else -> "Katalog Product"
            },
            subtitle = "${state.filteredCatalogItems.size} produk",
            actionLabel = if (onLihatSemua != null) "Lihat Semua" else null,
            onActionClick = onLihatSemua,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }

    if (state.isLoading && state.catalogItems.isEmpty()) {
        item(key = "belanja_loading") {
            LoadingState(
                message = "Memuat katalog barang...",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    } else if (state.errorMessage != null && state.catalogItems.isEmpty()) {
        item(key = "belanja_error") {
            ErrorState(
                message = state.errorMessage.orEmpty(),
                onRetry = { onEvent(BelanjaEvent.Refresh) },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    } else if (state.filteredCatalogItems.isEmpty()) {
        item(key = "belanja_catalog_empty") {
            EmptyState(
                title = "Barang tidak ditemukan",
                description = if (state.searchQuery.isNotBlank()) {
                    "Coba kata kunci lain atau hapus pencarian"
                } else {
                    "Belum ada barang tersedia untuk kategori ini"
                },
                icon = Icons.Rounded.ShoppingCart,
                compact = true,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        } else if (compact) {
        item(key = "belanja_catalog_carousel") {
            CatalogHorizontalCarousel(
                items = state.filteredCatalogItems,
                cartQtyMap = cartQtyMap,
                onAdd = { item -> onEvent(BelanjaEvent.AddBarang(item)) },
                onIncrement = { item -> onEvent(BelanjaEvent.UpdateCartQty(item.barangId, 1)) },
            )
        }
    } else {
        val visibleItems = if (maxCatalogItems != null && state.searchQuery.isBlank()) {
            state.filteredCatalogItems.take(maxCatalogItems)
        } else {
            state.filteredCatalogItems
        }
        items(
            items = visibleItems,
            key = { "belanja_item_${it.barangId}" },
        ) { item ->
            BarangCatalogItemCard(
                item = item,
                qtyInCart = cartQtyMap[item.barangId] ?: 0,
                onAdd = { onEvent(BelanjaEvent.AddBarang(item)) },
                onIncrement = { onEvent(BelanjaEvent.UpdateCartQty(item.barangId, 1)) },
                onDecrement = {
                    val qty = cartQtyMap[item.barangId] ?: 0
                    if (qty <= 1) {
                        onEvent(BelanjaEvent.RemoveCartItem(item.barangId))
                    } else {
                        onEvent(BelanjaEvent.UpdateCartQty(item.barangId, -1))
                    }
                },
                compact = false,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun CatalogHorizontalCarousel(
    items: List<CachedBarangEntity>,
    cartQtyMap: Map<Int, Int>,
    onAdd: (CachedBarangEntity) -> Unit,
    onIncrement: (CachedBarangEntity) -> Unit,
) {
    val shuffledItems = remember(items) { items.shuffled() }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = shuffledItems,
            key = { it.barangId },
        ) { item ->
            val qty = cartQtyMap[item.barangId] ?: 0
            BarangCarouselCard(
                item = item,
                qtyInCart = qty,
                onAddToCart = {
                    if (qty == 0) onAdd(item) else onIncrement(item)
                },
            )
        }
    }
}

@Composable
private fun BarangCarouselCard(
    item: CachedBarangEntity,
    qtyInCart: Int,
    onAddToCart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formattedPrice = remember(item.hargaJual) {
        CurrencyFormatter.format(item.hargaJual)
    }
    val thumbnail = BarangImageHelper.rememberBarangImageBitmap(item.gambar)
    val cardShape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .width(126.dp)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .then(
                if (qtyInCart > 0) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, cardShape)
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), cardShape)
                }
            )
            .clickable(onClick = onAddToCart)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.60f)),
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
                    imageVector = Icons.Rounded.ShoppingBag,
                    contentDescription = item.namaBarang,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                    modifier = Modifier.size(24.dp),
                )
            }
            if (qtyInCart > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = qtyInCart.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }

        Text(
            text = item.namaBarang,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formattedPrice,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddShoppingCart,
                    contentDescription = "Tambah ke keranjang",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun PaketCard(
    paket: PaketBelanjaDto,
    onAdd: () -> Unit,
    compact: Boolean = false,
) {
    val isFavorite = paket.id == "sering_dibeli"
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val cardWidth = if (compact) {
        (screenWidthDp * 0.42f).dp.coerceIn(145.dp, 180.dp)
    } else {
        (screenWidthDp * 0.70f).dp.coerceIn(220.dp, 280.dp)
    }
    Card(
        modifier = Modifier.width(cardWidth),
        shape = RoundedCornerShape(if (compact) 14.dp else 18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isFavorite) 1.5.dp else 1.dp,
            color = if (isFavorite) BrandEmeraldDark else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            ) {
                if (paket.icon.isNotBlank()) {
                    Text(
                        text = paket.icon,
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = BrandEmeraldDark,
                        modifier = Modifier.size(if (compact) 14.dp else 18.dp),
                    )
                }
                Text(
                    text = paket.namaPaket,
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            if (compact) {
                Text(
                    text = CurrencyFormatter.format(paket.totalHarga),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (paket.tag.isNotBlank()) {
                        StatusBadge(
                            text = paket.tag,
                            variant = if (isFavorite) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = CurrencyFormatter.format(paket.totalHarga),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (paket.items.isNotEmpty()) {
                Text(
                    text = paket.items.joinToString("\n") {
                        "${it.namaBarang} ${it.resolvedQty}pcs"
                    },
                    style = if (compact) {
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                        )
                    } else {
                        MaterialTheme.typography.bodySmall
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Button(
                onClick = onAdd,
                enabled = paket.isAvailable,
                shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
                contentPadding = if (compact) PaddingValues(horizontal = 8.dp, vertical = 0.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (compact) Modifier.height(30.dp) else Modifier),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(if (compact) 14.dp else 16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (paket.isAvailable) (if (compact) "Tambah" else "Tambah Paket") else "Stok Habis",
                    style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun BarangCatalogItemCard(
    item: CachedBarangEntity,
    qtyInCart: Int,
    onAdd: () -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isLowStock = item.stok <= 2
    val thumbnail = BarangImageHelper.rememberBarangImageBitmap(item.gambar)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (compact) 12.dp else 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isLowStock) {
                ColorBorderAmber
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 8.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 46.dp else 60.dp)
                    .clip(RoundedCornerShape(if (compact) 10.dp else 12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.60f)),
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
                        imageVector = Icons.Rounded.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                        modifier = Modifier.size(if (compact) 20.dp else 26.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                if (compact) {
                    Text(
                        text = "#${item.barangId} • ${if (isLowStock) "Sisa ${item.stok}" else "Stok ${item.stok}"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = if (isLowStock) ColorBorderAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = item.namaBarang,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = CurrencyFormatter.format(item.hargaJual),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "#${item.barangId}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusBadge(
                            text = if (isLowStock) "Sisa ${item.stok}" else "Stok ${item.stok}",
                            variant = if (isLowStock) BadgeVariant.WARNING else BadgeVariant.DEFAULT,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.namaBarang,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = CurrencyFormatter.format(item.hargaJual),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(modifier = Modifier.width(if (compact) 8.dp else 12.dp))

            if (qtyInCart == 0) {
                OutlinedButton(
                    onClick = onAdd,
                    shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
                    contentPadding = if (compact) PaddingValues(horizontal = 10.dp, vertical = 0.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = if (compact) Modifier.height(32.dp) else Modifier,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(if (compact) 14.dp else 16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Tambah",
                        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
                ) {
                    IconButton(
                        onClick = onDecrement,
                        modifier = if (compact) Modifier.size(30.dp) else Modifier,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Kurangi",
                            modifier = Modifier.size(if (compact) 16.dp else 24.dp),
                        )
                    }
                    Text(
                        text = qtyInCart.toString(),
                        style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(
                        onClick = onIncrement,
                        modifier = if (compact) Modifier.size(30.dp) else Modifier,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Tambah",
                            modifier = Modifier.size(if (compact) 16.dp else 24.dp),
                        )
                    }
                }
            }
        }
    }
}

private val ColorBorderAmber = androidx.compose.ui.graphics.Color(0xFFF59E0B)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CartCheckoutSheetContent(
    state: BelanjaUiState,
    session: UserSession,
    onEvent: (BelanjaEvent) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.cartItems.forEach { item ->
                val cartThumb = BarangImageHelper.rememberBarangImageBitmap(item.gambar)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (cartThumb != null) {
                                Image(
                                    bitmap = cartThumb,
                                    contentDescription = item.namaBarang,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ShoppingBag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.namaBarang,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = CurrencyFormatter.format(item.subtotal),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = { onEvent(BelanjaEvent.UpdateCartQty(item.barangId, -1)) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi")
                        }
                        Text(
                            text = item.qty.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = { onEvent(BelanjaEvent.UpdateCartQty(item.barangId, 1)) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah")
                        }
                        IconButton(onClick = { onEvent(BelanjaEvent.RemoveCartItem(item.barangId)) }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Hapus",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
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
            Column {
                Text(
                    text = "Estimasi Total Tagihan",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Pesanan atas nama ${session.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = CurrencyFormatter.format(state.cartEstimatedTotal),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Metode Pembayaran",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MetodePembayaranOption.entries.forEach { option ->
                    val isSelected = state.selectedMetode == option
                    FilterChip(
                        selected = isSelected,
                        onClick = { onEvent(BelanjaEvent.MetodeSelected(option)) },
                        label = {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
            if (state.selectedMetode == MetodePembayaranOption.HUTANG) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "Jaminan Simpanan Pokok: Belanja kredit menggunakan pagu jaminan simpanan pokok Anda di koperasi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}
