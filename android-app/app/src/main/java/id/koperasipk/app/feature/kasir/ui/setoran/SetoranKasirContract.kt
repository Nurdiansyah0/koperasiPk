package id.koperasipk.app.feature.kasir.ui.setoran

import androidx.compose.runtime.Immutable
import id.koperasipk.app.feature.kasir.data.SetoranKasirDto

enum class SetoranStatusFilter(val label: String) {
    SEMUA("Semua"),
    PENDING("Menunggu"),
    APPROVED("Disetujui"),
    REJECTED("Ditolak"),
}

@Immutable
data class SetoranKasirUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val saldoKasLaci: Double? = null,
    val nominalText: String = "",
    val nominalError: String? = null,
    val isSubmitting: Boolean = false,
    val confirmSubmitNominal: Double? = null,
    val statusFilter: SetoranStatusFilter = SetoranStatusFilter.SEMUA,
    val riwayat: List<SetoranKasirDto> = emptyList(),
) {
    val parsedNominal: Double
        get() = nominalText.toDoubleOrNull() ?: 0.0

    val estimatedRemainingCash: Double?
        get() = saldoKasLaci?.let { it - parsedNominal }

    val pendingCount: Int
        get() = riwayat.count { it.status.equals("pending", ignoreCase = true) }

    val totalPendingNominal: Double
        get() = riwayat
            .filter { it.status.equals("pending", ignoreCase = true) }
            .sumOf { it.nominal }

    val totalApprovedNominal: Double
        get() = riwayat
            .filter { it.status.equals("approved", ignoreCase = true) }
            .sumOf { it.nominal }

    val filteredRiwayat: List<SetoranKasirDto>
        get() = when (statusFilter) {
            SetoranStatusFilter.SEMUA -> riwayat
            SetoranStatusFilter.PENDING -> riwayat.filter { it.status.equals("pending", ignoreCase = true) }
            SetoranStatusFilter.APPROVED -> riwayat.filter { it.status.equals("approved", ignoreCase = true) }
            SetoranStatusFilter.REJECTED -> riwayat.filter { it.status.equals("rejected", ignoreCase = true) }
        }
}

sealed interface SetoranKasirEvent {
    data object Load : SetoranKasirEvent
    data object Refresh : SetoranKasirEvent
    data class NominalChanged(val digits: String) : SetoranKasirEvent
    data class FilterSelected(val filter: SetoranStatusFilter) : SetoranKasirEvent
    data object RequestSubmitConfirm : SetoranKasirEvent
    data object DismissSubmitConfirm : SetoranKasirEvent
    data object ConfirmSubmitSetoran : SetoranKasirEvent
    data object SubmitSetoran : SetoranKasirEvent
}

sealed interface SetoranKasirEffect {
    data class ShowMessage(val message: String) : SetoranKasirEffect
}
