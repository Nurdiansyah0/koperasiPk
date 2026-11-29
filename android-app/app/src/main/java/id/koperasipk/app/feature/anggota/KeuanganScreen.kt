package id.koperasipk.app.feature.anggota

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.designsystem.BrandEmerald
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.ErrorState
import id.koperasipk.app.core.designsystem.KoperasiPullToRefreshBox
import id.koperasipk.app.core.designsystem.KoperasiTopBar
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.designsystem.SectionHeader
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun KeuanganScreen(
    viewModel: KeuanganViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profil = state.profil
    val kesehatan = state.kesehatan

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            KoperasiTopBar(
                title = "Keuangan",
            )
        },
    ) { innerPadding ->
        when {
            state.isLoading && profil == null -> {
                LoadingState(
                    message = "Memuat analisis keuangan...",
                    modifier = Modifier.padding(innerPadding),
                )
            }
            state.errorMessage != null && profil == null -> {
                ErrorState(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.onEvent(KeuanganEvent.Refresh) },
                    modifier = Modifier.padding(innerPadding),
                )
            }
            else -> {
                KoperasiPullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { viewModel.onEvent(KeuanganEvent.Refresh) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(key = "keuangan_ringkasan_terpadu") {
                            RingkasanKeuanganCard(profil = profil)
                        }

                        if (kesehatan != null) {
                            item(key = "keuangan_kesehatan_skor") {
                                KesehatanSkorSection(kesehatan = kesehatan)
                            }

                            if (kesehatan.monthlyStats.isNotEmpty()) {
                                item(key = "keuangan_monthly_chart") {
                                    MonthlyBelanjaBarChart(stats = kesehatan.monthlyStats)
                                }
                            }

                            if (kesehatan.metodeBreakdown.isNotEmpty()) {
                                item(key = "keuangan_metode_breakdown") {
                                    MetodePembayaranSection(breakdown = kesehatan.metodeBreakdown)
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
private fun RingkasanKeuanganCard(profil: ProfilAnggotaDto?) {
    val saldo = profil?.saldo ?: 0.0
    val shu = profil?.shu ?: 0.0
    val simpananPokok = profil?.simpananPokok ?: 0.0
    val hutang = profil?.hutang ?: 0.0
    val limitHutang = profil?.limitHutang ?: 0.0
    val sisaLimit = profil?.sisaLimitHutang ?: 0.0
    val creditFraction = if (limitHutang > 0.0) (hutang / limitHutang).toFloat().coerceIn(0f, 1f) else 0f
    val creditColor = when {
        creditFraction > 0.75f -> MaterialTheme.colorScheme.error
        creditFraction > 0.40f -> Color(0xFFD97706)
        else -> BrandEmeraldDark
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title = "Ringkasan Keuangan")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AsetGridCell(
                        label = "Saldo",
                        value = CurrencyFormatter.formatPlain(saldo),
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    AsetGridCell(
                        label = "SHU",
                        value = CurrencyFormatter.formatPlain(shu),
                        valueColor = BrandEmeraldDark,
                        modifier = Modifier.weight(1f),
                    )
                    AsetGridCell(
                        label = "Simp. Pokok",
                        value = CurrencyFormatter.formatPlain(simpananPokok),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Hutang Berjalan",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = CurrencyFormatter.formatPlain(hutang),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hutang > 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Sisa Limit",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = CurrencyFormatter.formatPlain(sisaLimit),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = BrandEmeraldDark,
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { creditFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = creditColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                    )

                    Text(
                        text = "Terpakai ${CurrencyFormatter.formatPlain(hutang)} dari batas limit ${CurrencyFormatter.formatPlain(limitHutang)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AsetGridCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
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
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun KesehatanSkorSection(kesehatan: KesehatanKeuanganDto) {
    val accentColor = when {
        kesehatan.skor >= 75 -> BrandEmeraldDark
        kesehatan.skor >= 50 -> Color(0xFFD97706)
        else -> MaterialTheme.colorScheme.error
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title = "Kesehatan Perilaku Keuangan")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "${kesehatan.skor} / 100",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = kesehatan.predikat.ifBlank { "Sehat" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { (kesehatan.skor / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

                KeuanganMetricRow(
                    label = "Rasio Bayar Non-Hutang",
                    value = String.format(Locale.US, "%.1f%%", kesehatan.rasioNonHutangPersen),
                    valueColor = if (kesehatan.rasioNonHutangPersen >= 50.0) BrandEmeraldDark else MaterialTheme.colorScheme.onSurface,
                )
                KeuanganMetricRow(
                    label = "Rata-rata Interval Bayar Hutang",
                    value = if (kesehatan.rataIntervalBayarHari > 0.0) {
                        String.format(Locale.US, "%.1f hari", kesehatan.rataIntervalBayarHari)
                    } else {
                        "-"
                    },
                )
                KeuanganMetricRow(
                    label = "Transaksi Pending",
                    value = "${kesehatan.totalTransaksiPending} (${CurrencyFormatter.formatPlain(kesehatan.nominalTransaksiPending)})",
                    valueColor = if (kesehatan.totalTransaksiPending > 0) MaterialTheme.colorScheme.error else BrandEmeraldDark,
                )
                KeuanganMetricRow(
                    label = "Pemakaian Limit Hutang",
                    value = String.format(Locale.US, "%.1f%%", kesehatan.utilisasiLimitPersen),
                    valueColor = if (kesehatan.utilisasiLimitPersen > 75.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )

                if (kesehatan.rekomendasi.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.10f),
                    ) {
                        Text(
                            text = kesehatan.rekomendasi,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyBelanjaBarChart(stats: List<MonthlyBelanjaStatDto>) {
    val maxNominal = remember(stats) {
        stats.maxOfOrNull { it.totalBelanja }?.coerceAtLeast(1.0) ?: 1.0
    }
    val averageNominal = remember(stats) {
        if (stats.isEmpty()) 0.0 else stats.sumOf { it.totalBelanja } / stats.size
    }
    val avgFraction = (averageNominal / maxNominal).toFloat().coerceIn(0f, 1f)
    val maxBarHeight = 110.dp
    val avgLineColor = Color(0xFFF59E0B)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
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
                    text = "Tren Belanja Per Bulan",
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
                        text = "Rerata ${formatCompactAmount(averageNominal)}",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    stats.forEachIndexed { index, entry ->
                        val isCurrentMonth = index == stats.lastIndex
                        Text(
                            text = if (entry.totalBelanja > 0.0) formatCompactAmount(entry.totalBelanja) else "0",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Medium,
                            color = if (isCurrentMonth) BrandEmeraldDark else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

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
                            val fraction = (entry.totalBelanja / maxNominal).toFloat().coerceIn(0f, 1f)
                            val barHeight = if (entry.totalBelanja <= 0.0) 4.dp else (maxBarHeight * fraction).coerceAtLeast(10.dp)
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
                                            if (entry.totalBelanja <= 0.0) {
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
        }
    }
}

@Composable
private fun MetodePembayaranSection(breakdown: List<PaymentMethodBreakdownDto>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title = "Distribusi Metode Pembayaran")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.30f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                breakdown.forEachIndexed { index, item ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${item.label} (${item.jumlahTransaksi}x)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f%%", item.persentase)} • ${CurrencyFormatter.formatPlain(item.totalNominal)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (item.persentase.toFloat() / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = if (item.metode == "hutang") {
                                MaterialTheme.colorScheme.error
                            } else {
                                BrandEmeraldDark
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                        )
                    }
                    if (index < breakdown.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
                    }
                }
            }
        }
    }
}

@Composable
private fun KeuanganMetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
        )
    }
}

private fun formatCompactAmount(amount: Double): String {
    val rounded = amount.roundToLong()
    return when {
        rounded >= 1_000_000L -> String.format(Locale.US, "%.1fjt", rounded / 1_000_000.0).replace(".0", "")
        rounded >= 10_000L -> "${rounded / 1_000L}rb"
        else -> CurrencyFormatter.formatPlain(rounded)
    }
}
