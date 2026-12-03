package id.koperasipk.app.feature.kasir.ui.riwayatkasir

import androidx.compose.runtime.Immutable
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.feature.kasir.data.RiwayatTransaksiDto
import id.koperasipk.app.feature.kasir.data.SerahTerimaDto
import id.koperasipk.app.feature.kasir.data.SetoranKasirDto

enum class RiwayatKasirFilter(val label: String) {
    SEMUA("Semua"),
    PENJUALAN("Penjualan"),
    SETORAN("Setoran"),
    SERAH_TERIMA("Serah Terima"),
}

@Immutable
sealed interface KasirActivityItem {
    val sortKey: Long
    val uniqueKey: String
    val createdAt: String?

    @Immutable
    data class Penjualan(
        val trx: RiwayatTransaksiDto,
        override val sortKey: Long,
    ) : KasirActivityItem {
        override val uniqueKey: String get() = "trx_${trx.resolvedId}"
        override val createdAt: String? get() = trx.createdAt
    }

    @Immutable
    data class Setoran(
        val setoran: SetoranKasirDto,
        override val sortKey: Long,
    ) : KasirActivityItem {
        override val uniqueKey: String get() = "setor_${setoran.resolvedId}"
        override val createdAt: String? get() = setoran.createdAt
    }

    @Immutable
    data class SerahTerima(
        val shift: SerahTerimaDto,
        override val sortKey: Long,
    ) : KasirActivityItem {
        override val uniqueKey: String get() = "shift_${shift.resolvedId}"
        override val createdAt: String? get() = shift.createdAt
    }
}

@Immutable
data class RiwayatKasirUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val activities: List<KasirActivityItem> = emptyList(),
    val filter: RiwayatKasirFilter = RiwayatKasirFilter.SEMUA,
    val searchQuery: String = "",
    val currentPage: Int = 1,
    val selectedReceipt: RiwayatTransaksiDto? = null,
) {
    val filteredActivities: List<KasirActivityItem>
        get() {
            val byType = when (filter) {
                RiwayatKasirFilter.SEMUA -> activities
                RiwayatKasirFilter.PENJUALAN -> activities.filterIsInstance<KasirActivityItem.Penjualan>()
                RiwayatKasirFilter.SETORAN -> activities.filterIsInstance<KasirActivityItem.Setoran>()
                RiwayatKasirFilter.SERAH_TERIMA -> activities.filterIsInstance<KasirActivityItem.SerahTerima>()
            }
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return byType
            return byType.filter { item ->
                when (item) {
                    is KasirActivityItem.Penjualan -> {
                        val t = item.trx
                        t.resolvedId.toString().contains(q) ||
                            t.namaAnggota.orEmpty().lowercase().contains(q) ||
                            t.details.any { it.namaBarang.lowercase().contains(q) }
                    }
                    is KasirActivityItem.Setoran -> {
                        item.setoran.resolvedId.toString().contains(q) ||
                            item.setoran.status.lowercase().contains(q) ||
                            "setoran".contains(q)
                    }
                    is KasirActivityItem.SerahTerima -> {
                        val s = item.shift
                        s.resolvedId.toString().contains(q) ||
                            s.kasirFromName.lowercase().contains(q) ||
                            s.kasirToName.lowercase().contains(q) ||
                            s.hasilOpname?.items.orEmpty().any { it.namaBarang.lowercase().contains(q) }
                    }
                }
            }
        }

    val penjualanCount: Int
        get() = activities.count { it is KasirActivityItem.Penjualan }

    val setoranCount: Int
        get() = activities.count { it is KasirActivityItem.Setoran }

    val serahTerimaCount: Int
        get() = activities.count { it is KasirActivityItem.SerahTerima }

    val totalPages: Int
        get() = ((filteredActivities.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)

    val pagedActivities: List<KasirActivityItem>
        get() {
            if (filteredActivities.isEmpty()) return emptyList()
            val safe = currentPage.coerceIn(1, totalPages)
            val from = (safe - 1) * PAGE_SIZE
            val to = minOf(from + PAGE_SIZE, filteredActivities.size)
            return if (from < to) filteredActivities.subList(from, to) else emptyList()
        }

    val groupedByDate: Map<String, List<KasirActivityItem>>
        get() = pagedActivities.groupBy { DateFormatter.dateKey(it.createdAt) }

    companion object {
        const val PAGE_SIZE = 15
    }
}

sealed interface RiwayatKasirEvent {
    data object Load : RiwayatKasirEvent
    data object Refresh : RiwayatKasirEvent
    data class FilterSelected(val filter: RiwayatKasirFilter) : RiwayatKasirEvent
    data class SearchChanged(val query: String) : RiwayatKasirEvent
    data class PageChanged(val page: Int) : RiwayatKasirEvent
    data class SelectReceipt(val trx: RiwayatTransaksiDto?) : RiwayatKasirEvent
}

sealed interface RiwayatKasirEffect {
    data class ShowMessage(val message: String) : RiwayatKasirEffect
}
