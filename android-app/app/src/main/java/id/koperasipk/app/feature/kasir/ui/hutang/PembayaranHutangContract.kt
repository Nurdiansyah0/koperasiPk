package id.koperasipk.app.feature.kasir.ui.hutang

import androidx.compose.runtime.Immutable
import id.koperasipk.app.feature.kasir.data.PembayaranHutangDto

enum class HutangTab(val label: String) {
    PENDING("Menunggu"),
    HISTORY("Riwayat"),
}

enum class HutangHistoryFilter(val label: String) {
    SEMUA("Semua"),
    APPROVED("Disetujui"),
    REJECTED("Ditolak"),
    CASH("Cash"),
    TRANSFER("Transfer"),
}

@Immutable
data class PendingApproveTarget(
    val item: PembayaranHutangDto,
    val metodePembayaran: String,
)

@Immutable
data class PembayaranHutangUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val items: List<PembayaranHutangDto> = emptyList(),
    val activeTab: HutangTab = HutangTab.PENDING,
    val historyFilter: HutangHistoryFilter = HutangHistoryFilter.SEMUA,
    val searchQuery: String = "",
    val processingId: Int? = null,
    val confirmApproveTarget: PendingApproveTarget? = null,
    val confirmRejectItem: PembayaranHutangDto? = null,
) {
    val pendingCount: Int
        get() = items.count { it.status.equals("pending", ignoreCase = true) }

    val filteredItems: List<PembayaranHutangDto>
        get() {
            val base = when (activeTab) {
                HutangTab.PENDING -> items.filter { it.status.equals("pending", ignoreCase = true) }
                HutangTab.HISTORY -> items.filter { !it.status.equals("pending", ignoreCase = true) }.filter { item ->
                    when (historyFilter) {
                        HutangHistoryFilter.SEMUA -> true
                        HutangHistoryFilter.APPROVED -> item.status.equals("approved", ignoreCase = true)
                        HutangHistoryFilter.REJECTED -> item.status.equals("rejected", ignoreCase = true)
                        HutangHistoryFilter.CASH -> item.metodePembayaran.equals("cash", ignoreCase = true)
                        HutangHistoryFilter.TRANSFER -> item.metodePembayaran.equals("transfer", ignoreCase = true)
                    }
                }
            }
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return base
            return base.filter { it.namaAnggota.lowercase().contains(q) }
        }

    val totalPendingNominal: Double
        get() = filteredItems.sumOf { it.nominal }

    val totalApprovedHistoryNominal: Double
        get() = filteredItems
            .filter { it.status.equals("approved", ignoreCase = true) }
            .sumOf { it.nominal }

    val totalApprovedCashNominal: Double
        get() = filteredItems
            .filter { it.status.equals("approved", ignoreCase = true) && it.metodePembayaran.equals("cash", ignoreCase = true) }
            .sumOf { it.nominal }

    val totalApprovedTransferNominal: Double
        get() = filteredItems
            .filter { it.status.equals("approved", ignoreCase = true) && it.metodePembayaran.equals("transfer", ignoreCase = true) }
            .sumOf { it.nominal }
}

sealed interface PembayaranHutangEvent {
    data object Load : PembayaranHutangEvent
    data object Refresh : PembayaranHutangEvent
    data class TabSelected(val tab: HutangTab) : PembayaranHutangEvent
    data class HistoryFilterSelected(val filter: HutangHistoryFilter) : PembayaranHutangEvent
    data class SearchChanged(val query: String) : PembayaranHutangEvent
    data class RequestApprove(val item: PembayaranHutangDto, val metodePembayaran: String) : PembayaranHutangEvent
    data object DismissApproveDialog : PembayaranHutangEvent
    data object ConfirmApprove : PembayaranHutangEvent
    data class Approve(val pembayaranId: Int, val metodePembayaran: String) : PembayaranHutangEvent
    data class RequestReject(val item: PembayaranHutangDto) : PembayaranHutangEvent
    data object DismissRejectDialog : PembayaranHutangEvent
    data object ConfirmReject : PembayaranHutangEvent
}

sealed interface PembayaranHutangEffect {
    data class ShowMessage(val message: String) : PembayaranHutangEffect
}
