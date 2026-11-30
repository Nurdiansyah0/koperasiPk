package id.koperasipk.app.feature.kasir.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.koperasipk.app.core.common.CurrencyFormatter
import id.koperasipk.app.core.designsystem.BadgeVariant
import id.koperasipk.app.core.designsystem.BrandEmeraldDark
import id.koperasipk.app.core.designsystem.BrandNavy
import id.koperasipk.app.core.designsystem.StatusBadge
import id.koperasipk.app.feature.kasir.KasirAlertType
import id.koperasipk.app.feature.kasir.KasirLiveAlert
import id.koperasipk.app.feature.kasir.data.LatestOrderDto
import kotlinx.coroutines.delay

@Composable
fun OrderAlertDialog(
    order: LatestOrderDto?,
    onDismiss: () -> Unit,
    onOpenOrders: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mapped = remember(order) {
        order?.let {
            KasirLiveAlert(
                type = KasirAlertType.PESANAN,
                refId = it.transaksiId,
                title = it.namaAnggota.ifBlank { "Anggota Koperasi" },
                subtitle = it.itemsSummary.ifBlank { "${it.itemsCount} Barang" },
                amount = it.totalHarga,
            )
        }
    }
    KasirLiveBanner(
        alert = mapped,
        onDismiss = onDismiss,
        onOpen = onOpenOrders,
        modifier = modifier,
    )
}

@Composable
fun KasirLiveBanner(
    alert: KasirLiveAlert?,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastAlert by remember { mutableStateOf(alert) }
    if (alert != null) {
        lastAlert = alert
    }

    LaunchedEffect(alert?.type, alert?.refId) {
        if (alert != null) {
            delay(10_000L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = alert != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        val displayed = alert ?: lastAlert ?: return@AnimatedVisibility
        val visual = remember(displayed.type) { alertVisualStyle(displayed.type) }

        Surface(
            onClick = onOpen,
            shape = RoundedCornerShape(18.dp),
            color = BrandNavy,
            border = BorderStroke(1.dp, Color(0xFF334155)),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(visual.accentTint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = visual.iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(text = visual.badgeLabel, variant = visual.badgeVariant)
                        Text(
                            text = "${visual.refPrefix}${displayed.refId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                    Text(
                        text = displayed.title.ifBlank { "Anggota Koperasi" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val detailText = if (displayed.amount > 0.0) {
                        "${displayed.subtitle} • ${CurrencyFormatter.format(displayed.amount)}"
                    } else {
                        displayed.subtitle
                    }
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = Color(0xFFCBD5E1),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tutup notifikasi",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Button(
                        onClick = onOpen,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandEmeraldDark,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "Lihat",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

private data class AlertVisualStyle(
    val badgeLabel: String,
    val badgeVariant: BadgeVariant,
    val refPrefix: String,
    val icon: ImageVector,
    val accentTint: Color,
    val iconTint: Color,
)

private fun alertVisualStyle(type: KasirAlertType): AlertVisualStyle = when (type) {
    KasirAlertType.PESANAN -> AlertVisualStyle(
        badgeLabel = "PESANAN BARU",
        badgeVariant = BadgeVariant.DANGER,
        refPrefix = "#TRX-",
        icon = Icons.Rounded.NotificationsActive,
        accentTint = Color(0xFFEF4444),
        iconTint = Color(0xFFFCA5A5),
    )
    KasirAlertType.HUTANG -> AlertVisualStyle(
        badgeLabel = "BAYAR HUTANG",
        badgeVariant = BadgeVariant.INFO,
        refPrefix = "#HTG-",
        icon = Icons.Rounded.CreditCard,
        accentTint = Color(0xFF3B82F6),
        iconTint = Color(0xFF93C5FD),
    )
    KasirAlertType.SERAH_TERIMA -> AlertVisualStyle(
        badgeLabel = "SERAH TERIMA",
        badgeVariant = BadgeVariant.WARNING,
        refPrefix = "#ST-",
        icon = Icons.Rounded.SwapHoriz,
        accentTint = Color(0xFFF59E0B),
        iconTint = Color(0xFFFCD34D),
    )
    KasirAlertType.TARIK_TUNAI -> AlertVisualStyle(
        badgeLabel = "TARIK TUNAI",
        badgeVariant = BadgeVariant.SUCCESS,
        refPrefix = "#TT-",
        icon = Icons.Rounded.LocalAtm,
        accentTint = Color(0xFF10B981),
        iconTint = Color(0xFF6EE7B7),
    )
}
