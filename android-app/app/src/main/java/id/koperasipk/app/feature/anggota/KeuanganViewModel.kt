package id.koperasipk.app.feature.anggota

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.koperasipk.app.core.common.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class KeuanganUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val profil: ProfilAnggotaDto? = null,
    val kesehatan: KesehatanKeuanganDto? = null,
    val errorMessage: String? = null,
)

sealed interface KeuanganEvent {
    data object Refresh : KeuanganEvent
}

class KeuanganViewModel(
    private val repository: AnggotaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(KeuanganUiState())
    val uiState: StateFlow<KeuanganUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(isInitial = true)
    }

    fun onEvent(event: KeuanganEvent) {
        when (event) {
            KeuanganEvent.Refresh -> load(isInitial = false)
        }
    }

    private fun load(isInitial: Boolean) {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isLoading = isInitial && current.profil == null,
                    isRefreshing = !isInitial || current.profil != null,
                    errorMessage = if (current.profil == null) null else current.errorMessage,
                )
            }
            try {
                val (profilRes, kesehatanRes) = coroutineScope {
                    val p = async { repository.getProfil() }
                    val k = async { repository.getKesehatanKeuangan() }
                    p.await() to k.await()
                }
                when (profilRes) {
                    is ApiResult.Success -> {
                        val kesehatanData = when (kesehatanRes) {
                            is ApiResult.Success -> kesehatanRes.data
                            is ApiResult.Error -> _uiState.value.kesehatan
                        }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                profil = profilRes.data,
                                kesehatan = kesehatanData,
                                errorMessage = null,
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = if (it.profil == null) profilRes.message else null,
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
                    return KeuanganViewModel(repository) as T
                }
            }
    }
}
