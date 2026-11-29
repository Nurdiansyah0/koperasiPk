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
    val errorMessage: String? = null,
)

sealed interface HistoriShuEvent {
    data object Refresh : HistoriShuEvent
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
