package id.koperasipk.app.feature.anggota

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.koperasipk.app.feature.admin.ui.AdminPaginationFooter
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.core.designsystem.BrandEmerald
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.EmptyState
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.SectionHeader
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun HistoriShuScreen(
    viewModel: HistoriShuViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            KoperasiTopBar(
                title = "Histori Pendapatan SHU",
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        when {
            state.isLoading && state.data == null -> {
                LoadingState(
                    message = "Memuat histori penambahan SHU...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && state.data == null -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(HistoriShuEvent.Refresh) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                val data = state.data
                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(HistoriShuEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(key = "shu_summary") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Total SHU Terkumpul",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = CurrencyFormatter.format(data?.totalShu ?: 0.0),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "+${CurrencyFormatter.formatPlain(data?.shuBulanIni ?: 0.0)} pendapatan SHU di ${data?.bulanBerjalan.orEmpty()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BrandEmeraldDark,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                )
                            }
                        }

                        val monthlyStats = data?.monthlyStats.orEmpty()
                        if (monthlyStats.isNotEmpty()) {
                            item(key = "shu_bar_chart") {
                                MonthlyShuBarChart(
                                    stats = monthlyStats,
                                    totalBelanjaBulanIni = data?.totalBelanjaBulanIni ?: 0.0,
                                    bulanBerjalan = data?.bulanBerjalan.orEmpty(),
                                )
                            }
                        }

                        item(key = "shu_list_header") {
                            SectionHeader(
                                title = "Rincian SHU Masuk",
                                subtitle = "Reward otomatis dari setiap transaksi",
                            )
                        }

                        val itemsList = state.pagedItems
                        if (state.allItems.isEmpty()) {
                            item(key = "shu_empty") {
                                EmptyState(
                                    title = "Belum ada rincian SHU masuk",
                                    description = "Setiap transaksi belanja yang menghasilkan laba akan tercatat di sini.",
                                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                                    compact = true,
                                )
                            }
                        } else {
                            val grouped = itemsList.groupBy { formatMonthYearLabel(it.createdAt) }
                            grouped.forEach { (monthLabel, monthItems) ->
                                item(key = "shu_month_$monthLabel") {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = monthLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                monthItems.forEachIndexed { idx, item ->
                                                    HistoriShuMutationRow(item = item)
                                                    if (idx < monthItems.lastIndex) {
                                                        HorizontalDivider(
                                                            modifier = Modifier.padding(horizontal = 14.dp),
                                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (state.totalPages > 1) {
                                item(key = "shu_pagination") {
                                    AdminPaginationFooter(
                                        currentPage = state.currentPage,
                                        totalPages = state.totalPages,
                                        totalItems = state.allItems.size,
                                        onPrevPage = {
                                            viewModel.onEvent(HistoriShuEvent.PageChanged(state.currentPage - 1))
                                        },
                                        onNextPage = {
                                            viewModel.onEvent(HistoriShuEvent.PageChanged(state.currentPage + 1))
                                        },
                                        modifier = Modifier.navigationBarsPadding(),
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
private fun MonthlyShuBarChart(
    stats: List<HistoriShuMonthlyDto>,
    totalBelanjaBulanIni: Double,
    bulanBerjalan: String,
) {
    val maxNominal = remember(stats) {
        stats.maxOfOrNull { it.nominal }?.coerceAtLeast(1.0) ?: 1.0
    }
    val averageNominal = remember(stats) {
        if (stats.isEmpty()) 0.0 else stats.sumOf { it.nominal } / stats.size
    }
    val avgFraction = (averageNominal / maxNominal).toFloat().coerceIn(0f, 1f)
    val maxBarHeight = 120.dp
    val avgLineColor = Color(0xFFF59E0B)

    val currentEntry = stats.lastOrNull()
    val prevEntry = if (stats.size >= 2) stats[stats.lastIndex - 1] else null
    val delta = if (currentEntry != null && prevEntry != null) {
        currentEntry.nominal - prevEntry.nominal
    } else {
        0.0
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Penambahan SHU Per Bulan",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Canvas(modifier = Modifier.width(16.dp).height(2.dp)) {
                        drawLine(
                            color = avgLineColor,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
                        )
                    }
                    Text(
                        text = "Rerata ${CurrencyFormatter.format(averageNominal)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = avgLineColor,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Value labels row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    stats.forEachIndexed { index, entry ->
                        val isCurrentMonth = index == stats.lastIndex
                        Text(
                            text = if (entry.nominal > 0.0) formatCompactNominal(entry.nominal) else "0",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrentMonth) BrandEmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Bars + dashed average line overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(maxBarHeight),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        stats.forEachIndexed { index, entry ->
                            val fraction = (entry.nominal / maxNominal).toFloat().coerceIn(0f, 1f)
                            val barHeight = if (entry.nominal <= 0.0) 4.dp else (maxBarHeight * fraction).coerceAtLeast(10.dp)
                            val isCurrentMonth = index == stats.lastIndex

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(maxBarHeight),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.68f)
                                        .height(barHeight)
                                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                                        .background(
                                            if (entry.nominal <= 0.0) {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            } else if (isCurrentMonth) {
                                                BrandEmeraldDark
                                            } else {
                                                BrandEmerald.copy(alpha = 0.65f)
                                            },
                                        ),
                                )
                            }
                        }
                    }

                    if (averageNominal > 0.0) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val yPos = size.height * (1f - avgFraction)
                            drawLine(
                                color = avgLineColor,
                                start = Offset(0f, yPos),
                                end = Offset(size.width, yPos),
                                strokeWidth = 1.75.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                            )
                        }
                    }
                }

                // Month labels row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    stats.forEachIndexed { index, entry ->
                        val isCurrentMonth = index == stats.lastIndex
                        Text(
                            text = entry.bulan,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrentMonth) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (currentEntry != null && prevEntry != null) {
                val isUp = delta > 0.0
                val isDown = delta < 0.0
                val trendColor = when {
                    isUp -> BrandEmeraldDark
                    isDown -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val trendIcon = when {
                    isUp -> Icons.AutoMirrored.Rounded.TrendingUp
                    isDown -> Icons.AutoMirrored.Rounded.TrendingDown
                    else -> Icons.AutoMirrored.Rounded.TrendingFlat
                }
                val trendText = when {
                    isUp -> "Meningkat +${CurrencyFormatter.format(delta)} dibanding bulan ${prevEntry.bulan}"
                    isDown -> "Menurun -${CurrencyFormatter.format(abs(delta))} dibanding bulan ${prevEntry.bulan}"
                    else -> "Stabil sama dengan bulan ${prevEntry.bulan}"
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = trendColor.copy(alpha = 0.10f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = trendIcon,
                            contentDescription = null,
                            tint = trendColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = trendText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = trendColor,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Total belanja di ${bulanBerjalan.ifBlank { "bulan ini" }}: ${CurrencyFormatter.format(totalBelanjaBulanIni)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private fun formatCompactNominal(amount: Double): String {
    val rounded = amount.roundToLong()
    return when {
        rounded >= 1_000_000L -> String.format(Locale.US, "%.1fjt", rounded / 1_000_000.0).replace(".0", "")
        rounded >= 10_000L -> "${rounded / 1_000L}rb"
        else -> CurrencyFormatter.formatPlain(rounded)
    }
}

@Composable
private fun HistoriShuMutationRow(item: HistoriShuItemDto) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.keterangan.ifBlank { "Bagi Hasil Belanja" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = DateFormatter.formatDateTime(item.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = "+${CurrencyFormatter.formatPlain(item.nominal)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = BrandEmeraldDark,
        )
    }
}

private fun formatMonthYearLabel(isoDate: String?): String {
    if (isoDate.isNullOrBlank() || isoDate.length < 7) return "Lainnya"
    val year = isoDate.substring(0, 4)
    val monthNum = isoDate.substring(5, 7).toIntOrNull() ?: return "Lainnya"
    val bulanNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )
    val monthName = bulanNames.getOrNull(monthNum - 1) ?: return "Lainnya"
    return "$monthName $year"
}
