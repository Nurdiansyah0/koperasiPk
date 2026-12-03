package id.koperasipk.app.feature.kasir.ui.riwayatkasir

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.core.common.DateFormatter
import id.koperasipk.app.feature.kasir.data.HistoryTransaksiRequest
import id.koperasipk.app.feature.kasir.data.KasirRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RiwayatKasirViewModel(
    private val repository: KasirRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RiwayatKasirUiState())
    val uiState: StateFlow<RiwayatKasirUiState> = _uiState.asStateFlow()

    private val _effects = Channel<RiwayatKasirEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        load(isRefresh = false)
    }

    fun onEvent(event: RiwayatKasirEvent) {
        when (event) {
            RiwayatKasirEvent.Load -> load(isRefresh = false)
            RiwayatKasirEvent.Refresh -> load(isRefresh = true)
            is RiwayatKasirEvent.FilterSelected -> _uiState.update { it.copy(filter = event.filter, currentPage = 1) }
            is RiwayatKasirEvent.SearchChanged -> _uiState.update { it.copy(searchQuery = event.query, currentPage = 1) }
            is RiwayatKasirEvent.PageChanged -> _uiState.update {
                it.copy(currentPage = event.page.coerceIn(1, it.totalPages))
            }
            is RiwayatKasirEvent.SelectReceipt -> _uiState.update { it.copy(selectedReceipt = event.trx) }
        }
    }

    private fun load(isRefresh: Boolean) {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.activities.isEmpty(),
                    isRefreshing = isRefresh,
                    errorMessage = null,
                )
            }

            val (trxRes, setorRes, shiftRes) = coroutineScope {
                val trx = async { repository.getHistoryTransaksi(HistoryTransaksiRequest(page = 1)) }
                val setor = async { repository.getRiwayatSetoran() }
                val shift = async { repository.getSerahTerimaForMe(type = "all", page = 1) }
                Triple(trx.await(), setor.await(), shift.await())
            }

            val items = buildList {
                if (trxRes is ApiResult.Success) {
                    trxRes.data.data.forEach { t ->
                        add(KasirActivityItem.Penjualan(trx = t, sortKey = parseTimeMillis(t.createdAt)))
                    }
                }
                if (setorRes is ApiResult.Success) {
                    setorRes.data.forEach { s ->
                        add(KasirActivityItem.Setoran(setoran = s, sortKey = parseTimeMillis(s.createdAt)))
                    }
                }
                if (shiftRes is ApiResult.Success) {
                    shiftRes.data.data.forEach { sh ->
                        add(KasirActivityItem.SerahTerima(shift = sh, sortKey = parseTimeMillis(sh.createdAt)))
                    }
                }
            }.sortedByDescending { it.sortKey }

            val allFailed = trxRes is ApiResult.Error && setorRes is ApiResult.Error && shiftRes is ApiResult.Error
            if (allFailed) {
                val errMsg = trxRes.message
                if (_uiState.value.activities.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = errMsg,
                        )
                    }
                } else {
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                    _effects.send(RiwayatKasirEffect.ShowMessage(errMsg))
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        activities = items,
                        currentPage = 1,
                    )
                }
            }
        }
    }

    private fun parseTimeMillis(raw: String?): Long = DateFormatter.parse(raw)?.time ?: 0L

    companion object {
        fun factory(repository: KasirRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RiwayatKasirViewModel(repository) as T
                }
            }
    }
}
