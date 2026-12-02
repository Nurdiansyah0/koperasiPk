package id.koperasipk.app.feature.admin.anggota

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.data.AdminAnggotaDto
import id.koperasipk.app.feature.admin.data.AdminRepository
import id.koperasipk.app.feature.admin.data.ProsesAnggotaKeluarRequest
import id.koperasipk.app.feature.admin.data.SettlementPreviewDto
import id.koperasipk.app.feature.admin.data.TambahUserRequest
import id.koperasipk.app.feature.admin.data.UpdateUserRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class UserCrudFormState(
    val isEditing: Boolean = false,
    val userId: Int = 0,
    val username: String = "",
    val namaLengkap: String = "",
    val role: String = "anggota",
    val password: String = "",
)

@Immutable
data class ResetPasswordFormState(
    val target: AdminAnggotaDto,
    val newPassword: String = "",
    val confirmPassword: String = "",
)

@Immutable
data class ExitSettlementFormState(
    val target: AdminAnggotaDto,
    val isLoadingPreview: Boolean = true,
    val preview: SettlementPreviewDto? = null,
    val metodePencairan: String = "CASH",
    val alasan: String = "",
)

enum class AnggotaFilterTab {
    ALL,
    BERHUTANG,
    BERSALDO,
    PENGURUS_KASIR,
    KELUAR,
}

@Immutable
data class AdminAnggotaUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSubmitting: Boolean = false,
    val items: List<AdminAnggotaDto> = emptyList(),
    val searchQuery: String = "",
    val filterTab: AnggotaFilterTab = AnggotaFilterTab.ALL,
    val currentPage: Int = 1,
    val errorMessage: String? = null,
    val userForm: UserCrudFormState? = null,
    val resetPasswordForm: ResetPasswordFormState? = null,
    val confirmResetPending: Boolean = false,
    val deleteTarget: AdminAnggotaDto? = null,
    val exitForm: ExitSettlementFormState? = null,
) {
    private val activeItems: List<AdminAnggotaDto> get() = items.filter { !it.isKeluar }
    val totalAnggota: Int get() = activeItems.size
    val totalKeluar: Int get() = items.count { it.isKeluar }
    val anggotaAktifSaldo: Int get() = activeItems.count { it.saldo > 0.0 }
    val anggotaBerhutang: Int get() = activeItems.count { it.hutang > 0.0 }
    val pengurusKasirCount: Int
        get() = activeItems.count {
            val role = it.role.lowercase()
            role == "admin" || role == "kasir" || role == "pengurus"
        }
    val rataRataSaldo: Double
        get() = if (activeItems.isNotEmpty()) activeItems.sumOf { it.saldo } / activeItems.size else 0.0

    val filteredItems: List<AdminAnggotaDto>
        get() {
            val sorted = items.sortedBy { it.displayName.lowercase() }
            val byFilter = when (filterTab) {
                AnggotaFilterTab.ALL -> sorted.filter { !it.isKeluar }
                AnggotaFilterTab.BERHUTANG -> sorted.filter { !it.isKeluar && it.hutang > 0.0 }
                AnggotaFilterTab.BERSALDO -> sorted.filter { !it.isKeluar && it.saldo > 0.0 }
                AnggotaFilterTab.PENGURUS_KASIR -> sorted.filter {
                    val role = it.role.lowercase()
                    !it.isKeluar && (role == "admin" || role == "kasir" || role == "pengurus")
                }
                AnggotaFilterTab.KELUAR -> sorted.filter { it.isKeluar }
            }
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return byFilter
            return byFilter.filter {
                it.displayName.lowercase().contains(q) ||
                    it.username.lowercase().contains(q) ||
                    it.anggotaId.toString().contains(q)
            }
        }

    val totalPages: Int
        get() = ((filteredItems.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)

    val pagedItems: List<AdminAnggotaDto>
        get() {
            val safePage = currentPage.coerceIn(1, totalPages)
            val from = (safePage - 1) * PAGE_SIZE
            val to = minOf(from + PAGE_SIZE, filteredItems.size)
            return if (from < to) filteredItems.subList(from, to) else emptyList()
        }

    companion object {
        const val PAGE_SIZE = 10
    }
}

sealed interface AdminAnggotaEvent {
    data object Load : AdminAnggotaEvent
    data object Refresh : AdminAnggotaEvent
    data class SearchChanged(val query: String) : AdminAnggotaEvent
    data class FilterChanged(val tab: AnggotaFilterTab) : AdminAnggotaEvent
    data class PageChanged(val page: Int) : AdminAnggotaEvent

    data class OpenAddOrEditUser(val target: AdminAnggotaDto? = null) : AdminAnggotaEvent
    data class UpdateUserForm(val form: UserCrudFormState) : AdminAnggotaEvent
    data object DismissUserForm : AdminAnggotaEvent
    data object SubmitUserForm : AdminAnggotaEvent

    data class OpenResetPassword(val target: AdminAnggotaDto) : AdminAnggotaEvent
    data class UpdateResetPasswordForm(val form: ResetPasswordFormState) : AdminAnggotaEvent
    data object RequestConfirmReset : AdminAnggotaEvent
    data object DismissConfirmReset : AdminAnggotaEvent
    data object DismissResetPassword : AdminAnggotaEvent
    data object ConfirmResetPassword : AdminAnggotaEvent

    data class RequestDeleteUser(val target: AdminAnggotaDto) : AdminAnggotaEvent
    data object DismissDeleteUser : AdminAnggotaEvent
    data object ConfirmDeleteUser : AdminAnggotaEvent

    data class OpenExitSettlement(val target: AdminAnggotaDto) : AdminAnggotaEvent
    data class UpdateExitMethod(val metode: String) : AdminAnggotaEvent
    data class UpdateExitReason(val alasan: String) : AdminAnggotaEvent
    data object DismissExitSettlement : AdminAnggotaEvent
    data object ConfirmExitSettlement : AdminAnggotaEvent
}

sealed interface AdminAnggotaEffect {
    data class ShowMessage(val message: String, val isError: Boolean = false) : AdminAnggotaEffect
}

class AdminAnggotaViewModel(
    private val repository: AdminRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminAnggotaUiState())
    val uiState: StateFlow<AdminAnggotaUiState> = _uiState.asStateFlow()

    private val _effects = Channel<AdminAnggotaEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var loadJob: Job? = null
    private var writeJob: Job? = null

    init {
        loadAnggota(isRefresh = false)
    }

    fun onEvent(event: AdminAnggotaEvent) {
        when (event) {
            AdminAnggotaEvent.Load -> loadAnggota(isRefresh = false)
            AdminAnggotaEvent.Refresh -> loadAnggota(isRefresh = true)
            is AdminAnggotaEvent.SearchChanged -> _uiState.update { it.copy(searchQuery = event.query, currentPage = 1) }
            is AdminAnggotaEvent.FilterChanged -> _uiState.update { it.copy(filterTab = event.tab, currentPage = 1) }
            is AdminAnggotaEvent.PageChanged -> _uiState.update { it.copy(currentPage = event.page.coerceIn(1, it.totalPages)) }

            is AdminAnggotaEvent.OpenAddOrEditUser -> openAddOrEditUser(event.target)
            is AdminAnggotaEvent.UpdateUserForm -> _uiState.update { it.copy(userForm = event.form) }
            AdminAnggotaEvent.DismissUserForm -> _uiState.update { it.copy(userForm = null) }
            AdminAnggotaEvent.SubmitUserForm -> submitUserForm()

            is AdminAnggotaEvent.OpenResetPassword -> {
                if (event.target.userId <= 0) {
                    viewModelScope.launch {
                        _effects.send(AdminAnggotaEffect.ShowMessage("Anggota belum terhubung ke akun user", isError = true))
                    }
                } else {
                    _uiState.update { it.copy(resetPasswordForm = ResetPasswordFormState(target = event.target)) }
                }
            }
            is AdminAnggotaEvent.UpdateResetPasswordForm -> _uiState.update { it.copy(resetPasswordForm = event.form) }
            AdminAnggotaEvent.RequestConfirmReset -> validateAndRequestReset()
            AdminAnggotaEvent.DismissConfirmReset -> _uiState.update { it.copy(confirmResetPending = false) }
            AdminAnggotaEvent.DismissResetPassword -> _uiState.update { it.copy(resetPasswordForm = null, confirmResetPending = false) }
            AdminAnggotaEvent.ConfirmResetPassword -> confirmResetPassword()

            is AdminAnggotaEvent.RequestDeleteUser -> {
                if (event.target.userId <= 0) {
                    viewModelScope.launch {
                        _effects.send(AdminAnggotaEffect.ShowMessage("Anggota belum terhubung ke akun user", isError = true))
                    }
                } else {
                    _uiState.update { it.copy(deleteTarget = event.target) }
                }
            }
            AdminAnggotaEvent.DismissDeleteUser -> _uiState.update { it.copy(deleteTarget = null) }
            AdminAnggotaEvent.ConfirmDeleteUser -> confirmDeleteUser()

            is AdminAnggotaEvent.OpenExitSettlement -> openExitSettlement(event.target)
            is AdminAnggotaEvent.UpdateExitMethod -> _uiState.update {
                it.copy(exitForm = it.exitForm?.copy(metodePencairan = event.metode))
            }
            is AdminAnggotaEvent.UpdateExitReason -> _uiState.update {
                it.copy(exitForm = it.exitForm?.copy(alasan = event.alasan))
            }
            AdminAnggotaEvent.DismissExitSettlement -> _uiState.update { it.copy(exitForm = null) }
            AdminAnggotaEvent.ConfirmExitSettlement -> confirmExitSettlement()
        }
    }

    private fun loadAnggota(isRefresh: Boolean) {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isRefresh && it.items.isEmpty(),
                    isRefreshing = isRefresh || it.items.isNotEmpty(),
                    errorMessage = null,
                )
            }
            try {
                when (val res = repository.getAnggota()) {
                    is ApiResult.Success -> {
                        _uiState.update {
                            val totalPages = ((res.data.size + AdminAnggotaUiState.PAGE_SIZE - 1) / AdminAnggotaUiState.PAGE_SIZE).coerceAtLeast(1)
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                items = res.data,
                                currentPage = it.currentPage.coerceIn(1, totalPages),
                                errorMessage = null,
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = if (it.items.isEmpty()) res.message else null,
                            )
                        }
                        if (_uiState.value.items.isNotEmpty()) {
                            _effects.send(AdminAnggotaEffect.ShowMessage(res.message, isError = true))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            }
        }
    }

    private fun openAddOrEditUser(target: AdminAnggotaDto?) {
        val form = if (target != null) {
            UserCrudFormState(
                isEditing = true,
                userId = target.userId,
                username = target.username,
                namaLengkap = target.namaLengkap.orEmpty(),
                role = target.role.ifBlank { "anggota" },
                password = "",
            )
        } else {
            UserCrudFormState(isEditing = false)
        }
        _uiState.update { it.copy(userForm = form) }
    }

    private fun submitUserForm() {
        val form = _uiState.value.userForm ?: return
        val username = form.username.trim()
        if (username.isEmpty()) {
            viewModelScope.launch { _effects.send(AdminAnggotaEffect.ShowMessage("Username wajib diisi", isError = true)) }
            return
        }
        if ((!form.isEditing && form.password.length < 6) ||
            (form.isEditing && form.password.isNotBlank() && form.password.length < 6)
        ) {
            viewModelScope.launch { _effects.send(AdminAnggotaEffect.ShowMessage("Password minimal 6 karakter", isError = true)) }
            return
        }
        if (writeJob?.isActive == true) return
        writeJob = viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            try {
                val res = if (form.isEditing) {
                    repository.updateUser(
                        UpdateUserRequest(
                            userId = form.userId,
                            username = username,
                            role = form.role,
                            password = form.password.takeIf { it.isNotBlank() },
                            namaLengkap = form.namaLengkap.trim().ifBlank { null },
                        )
                    )
                } else {
                    repository.tambahUser(
                        TambahUserRequest(
                            username = username,
                            password = form.password,
                            role = form.role,
                            namaLengkap = form.namaLengkap.trim().ifBlank { username },
                        )
                    )
                }
                when (res) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(userForm = null) }
                        _effects.send(AdminAnggotaEffect.ShowMessage(res.data))
                        loadAnggota(isRefresh = true)
                    }
                    is ApiResult.Error -> _effects.send(AdminAnggotaEffect.ShowMessage(res.message, isError = true))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    private fun validateAndRequestReset() {
        val form = _uiState.value.resetPasswordForm ?: return
        if (form.newPassword.length < 6) {
            viewModelScope.launch { _effects.send(AdminAnggotaEffect.ShowMessage("Password baru minimal 6 karakter", isError = true)) }
            return
        }
        if (form.newPassword != form.confirmPassword) {
            viewModelScope.launch { _effects.send(AdminAnggotaEffect.ShowMessage("Konfirmasi password tidak cocok", isError = true)) }
            return
        }
        _uiState.update { it.copy(confirmResetPending = true) }
    }

    private fun confirmResetPassword() {
        val form = _uiState.value.resetPasswordForm ?: return
        if (writeJob?.isActive == true) return
        writeJob = viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, confirmResetPending = false) }
            try {
                when (val res = repository.resetPasswordUser(form.target.userId, form.newPassword)) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(resetPasswordForm = null) }
                        _effects.send(AdminAnggotaEffect.ShowMessage(res.data))
                    }
                    is ApiResult.Error -> _effects.send(AdminAnggotaEffect.ShowMessage(res.message, isError = true))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    private fun confirmDeleteUser() {
        val target = _uiState.value.deleteTarget ?: return
        if (writeJob?.isActive == true) return
        writeJob = viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            try {
                when (val res = repository.hapusUser(target.userId)) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(deleteTarget = null) }
                        _effects.send(AdminAnggotaEffect.ShowMessage(res.data))
                        loadAnggota(isRefresh = true)
                    }
                    is ApiResult.Error -> {
                        _uiState.update { it.copy(deleteTarget = null) }
                        _effects.send(AdminAnggotaEffect.ShowMessage(res.message, isError = true))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    private fun openExitSettlement(target: AdminAnggotaDto) {
        _uiState.update {
            it.copy(
                exitForm = ExitSettlementFormState(
                    target = target,
                    isLoadingPreview = true,
                )
            )
        }
        viewModelScope.launch {
            when (val res = repository.getSettlementPreview(target.anggotaId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        val current = state.exitForm
                        if (current != null && current.target.anggotaId == target.anggotaId) {
                            state.copy(
                                exitForm = current.copy(
                                    isLoadingPreview = false,
                                    preview = res.data,
                                )
                            )
                        } else {
                            state
                        }
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(exitForm = null) }
                    _effects.send(AdminAnggotaEffect.ShowMessage(res.message, isError = true))
                }
            }
        }
    }

    private fun confirmExitSettlement() {
        val form = _uiState.value.exitForm ?: return
        val preview = form.preview ?: return
        if (!preview.canProcess || writeJob?.isActive == true) return

        writeJob = viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            try {
                val req = ProsesAnggotaKeluarRequest(
                    anggotaId = form.target.anggotaId,
                    metodePencairan = form.metodePencairan,
                    alasan = form.alasan.trim().takeIf { it.isNotEmpty() },
                )
                when (val res = repository.prosesAnggotaKeluar(req)) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(exitForm = null) }
                        _effects.send(AdminAnggotaEffect.ShowMessage(res.data))
                        loadAnggota(isRefresh = true)
                    }
                    is ApiResult.Error -> {
                        _effects.send(AdminAnggotaEffect.ShowMessage(res.message, isError = true))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isSubmitting = false) }
            }
        }
    }

    companion object {
        fun factory(repository: AdminRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AdminAnggotaViewModel(repository) as T
                }
            }
    }
}
