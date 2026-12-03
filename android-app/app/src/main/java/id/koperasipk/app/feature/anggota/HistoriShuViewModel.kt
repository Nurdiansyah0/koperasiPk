package id.koperasipk.app.feature.anggota

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.koperasipk.app.core.common.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HistoriShuUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val data: HistoriShuDataDto? = null,
    val currentPage: Int = 1,
    val errorMessage: String? = null,
) {
    val allItems: List<HistoriShuItemDto>
        get() = data?.items.orEmpty()

    val totalPages: Int
        get() = ((allItems.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)

    val pagedItems: List<HistoriShuItemDto>
        get() {
            if (allItems.isEmpty()) return emptyList()
            val safe = currentPage.coerceIn(1, totalPages)
            val from = (safe - 1) * PAGE_SIZE
            val to = minOf(from + PAGE_SIZE, allItems.size)
            return if (from < to) allItems.subList(from, to) else emptyList()
        }

    companion object {
        const val PAGE_SIZE = 15
    }
}

sealed interface HistoriShuEvent {
    data object Refresh : HistoriShuEvent
    data class PageChanged(val page: Int) : HistoriShuEvent
}

class HistoriShuViewModel(
    private val repository: AnggotaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoriShuUiState())
    val uiState: StateFlow<HistoriShuUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(isInitial = true)
    }

    fun onEvent(event: HistoriShuEvent) {
        when (event) {
            HistoriShuEvent.Refresh -> load(isInitial = false)
            is HistoriShuEvent.PageChanged -> {
                _uiState.update { it.copy(currentPage = event.page.coerceIn(1, it.totalPages)) }
            }
        }
    }

    private fun load(isInitial: Boolean) {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isLoading = isInitial && current.data == null,
                    isRefreshing = !isInitial || current.data != null,
                    errorMessage = if (current.data == null) null else current.errorMessage,
                )
            }
            try {
                when (val result = repository.getHistoriShu()) {
                    is ApiResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                data = result.data,
                                currentPage = 1,
                                errorMessage = null,
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = if (it.data == null) result.message else null,
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    companion object {
        fun factory(repository: AnggotaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HistoriShuViewModel(repository) as T
                }
            }
    }
}
