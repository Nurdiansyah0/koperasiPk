package id.koperasipk.app.feature.admin

import app.cash.turbine.test
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.apikeys.AdminApiIntegrationEffect
import id.koperasipk.app.feature.admin.apikeys.AdminApiIntegrationEvent
import id.koperasipk.app.feature.admin.apikeys.AdminApiIntegrationViewModel
import id.koperasipk.app.feature.admin.apikeys.ApiIntegrationTab
import id.koperasipk.app.feature.admin.apikeys.CreateApiKeyFormState
import id.koperasipk.app.feature.admin.data.ApiKeyItemDto
import id.koperasipk.app.feature.admin.data.ApiKeyListResponse
import id.koperasipk.app.feature.admin.data.CreateApiKeyResponse
import id.koperasipk.app.feature.admin.data.ToggleApiKeyDataDto
import id.koperasipk.app.feature.admin.data.ToggleApiKeyResponse
import id.koperasipk.app.testing.MainDispatcherRule
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminApiIntegrationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleKeysResponse(): ApiKeyListResponse = ApiKeyListResponse(
        success = true,
        gatewayUrl = "https://koperasi.local/laravel/api/v1",
        data = listOf(
            ApiKeyItemDto(id = 1, name = "Dashboard Web", key = "kpk_live_111", isActive = true, isExpired = false),
            ApiKeyItemDto(id = 2, name = "Old Key", key = "kpk_live_222", isActive = true, isExpired = true),
            ApiKeyItemDto(id = 3, name = "Paused Key", key = "kpk_live_333", isActive = false, isExpired = false),
        ),
    )

    @Test
    fun `initial load populates keys gatewayUrl activeKeyCount and selects first key`() = runTest {
        val repo = FakeAdminRepository().apply {
            apiKeyListResult = ApiResult.Success(sampleKeysResponse())
        }
        val vm = AdminApiIntegrationViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(3, state.keys.size)
        assertEquals(1, state.activeKeyCount)
        assertEquals("https://koperasi.local/laravel/api/v1", state.gatewayUrl)
        assertEquals("kpk_live_111", state.selectedKeyForTest)
    }

    @Test
    fun `initial load error sets errorMessage when empty and refresh error emits effect`() = runTest {
        val repo = FakeAdminRepository().apply {
            apiKeyListResult = ApiResult.Error("Gagal memuat API key")
        }
        val vm = AdminApiIntegrationViewModel(repo)
        advanceUntilIdle()
        assertEquals("Gagal memuat API key", vm.uiState.value.errorMessage)

        repo.apiKeyListResult = ApiResult.Success(sampleKeysResponse())
        vm.onEvent(AdminApiIntegrationEvent.Load)
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.keys.size)

        repo.apiKeyListResult = ApiResult.Error("Gagal refresh")
        vm.effects.test {
            vm.onEvent(AdminApiIntegrationEvent.Refresh)
            assertEquals(AdminApiIntegrationEffect.ShowMessage("Gagal refresh", isError = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `tabChanged tester selection and togglePermission update state`() = runTest {
        val repo = FakeAdminRepository().apply {
            apiKeyListResult = ApiResult.Success(sampleKeysResponse())
        }
        val vm = AdminApiIntegrationViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminApiIntegrationEvent.TabChanged(ApiIntegrationTab.TESTER))
        vm.onEvent(AdminApiIntegrationEvent.SelectedEndpointChanged("/laravel/api/v1/anggota"))
        vm.onEvent(AdminApiIntegrationEvent.SelectedTestKeyChanged("kpk_live_333"))
        vm.onEvent(AdminApiIntegrationEvent.CodeLangChanged("python"))

        assertEquals(ApiIntegrationTab.TESTER, vm.uiState.value.activeTab)
        assertEquals("/laravel/api/v1/anggota", vm.uiState.value.selectedEndpoint)
        assertEquals("kpk_live_333", vm.uiState.value.selectedKeyForTest)
        assertEquals("python", vm.uiState.value.codeLang)

        vm.onEvent(AdminApiIntegrationEvent.OpenCreateDialog)
        assertEquals(setOf("*"), vm.uiState.value.createForm?.selectedPermissions)

        vm.onEvent(AdminApiIntegrationEvent.TogglePermission("summary:read"))
        assertEquals(setOf("summary:read"), vm.uiState.value.createForm?.selectedPermissions)

        vm.onEvent(AdminApiIntegrationEvent.TogglePermission("*"))
        assertEquals(setOf("*"), vm.uiState.value.createForm?.selectedPermissions)

        vm.onEvent(AdminApiIntegrationEvent.TogglePermission("*"))
        assertTrue(vm.uiState.value.createForm?.selectedPermissions?.isEmpty() == true)
    }

    @Test
    fun `submitCreateKey validates blank name creates key and blocks double submit`() = runTest {
        val createdDto = ApiKeyItemDto(id = 9, name = "Partner App", key = "kpk_live_999", secret = "sec_999")
        val gate = CompletableDeferred<Unit>()
        val repo = FakeAdminRepository().apply {
            apiKeyListResult = ApiResult.Success(sampleKeysResponse())
            createApiKeyResult = ApiResult.Success(
                CreateApiKeyResponse(success = true, message = "API Key berhasil dibuat", data = createdDto),
            )
            writeDelayGate = gate
        }
        val vm = AdminApiIntegrationViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(AdminApiIntegrationEvent.OpenCreateDialog)
            vm.onEvent(AdminApiIntegrationEvent.UpdateCreateForm(CreateApiKeyFormState(name = "  ")))
            vm.onEvent(AdminApiIntegrationEvent.SubmitCreateKey)
            assertEquals(
                AdminApiIntegrationEffect.ShowMessage("Nama API Key wajib diisi", isError = true),
                awaitItem(),
            )
            assertTrue(repo.createApiKeyCalls.isEmpty())

            vm.onEvent(
                AdminApiIntegrationEvent.UpdateCreateForm(
                    CreateApiKeyFormState(
                        name = "Partner App",
                        allowedOrigins = "https://partner.id",
                        selectedPermissions = setOf("summary:read"),
                        expiresInDays = "30",
                    ),
                ),
            )
            vm.onEvent(AdminApiIntegrationEvent.SubmitCreateKey)
            vm.onEvent(AdminApiIntegrationEvent.SubmitCreateKey) // blocked by writeJob guard
            assertTrue(vm.uiState.value.isSubmitting)
            assertEquals(1, repo.createApiKeyCalls.size)
            assertEquals(30, repo.createApiKeyCalls.first().expiresInDays)

            gate.complete(Unit)
            assertEquals(AdminApiIntegrationEffect.ShowMessage("API Key berhasil dibuat"), awaitItem())
            assertEquals(createdDto, vm.uiState.value.createForm?.createdResult)
            assertFalse(vm.uiState.value.isSubmitting)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggleKeyActive and confirmDeleteKey call repo and emit ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            apiKeyListResult = ApiResult.Success(sampleKeysResponse())
            toggleApiKeyResult = ApiResult.Success(
                ToggleApiKeyResponse(
                    success = true,
                    message = "Status diubah",
                    data = ToggleApiKeyDataDto(id = 1, name = "Dashboard Web", isActive = false),
                ),
            )
            deleteApiKeyResult = ApiResult.Success("Key dihapus")
        }
        val vm = AdminApiIntegrationViewModel(repo)
        advanceUntilIdle()

        val target = vm.uiState.value.keys.first()
        vm.effects.test {
            vm.onEvent(AdminApiIntegrationEvent.ToggleKeyActive(target.id))
            assertEquals(AdminApiIntegrationEffect.ShowMessage("Status diubah"), awaitItem())
            assertEquals(listOf(1), repo.toggleApiKeyIds)

            vm.onEvent(AdminApiIntegrationEvent.RequestDeleteKey(target))
            assertEquals(target, vm.uiState.value.deleteTarget)
            vm.onEvent(AdminApiIntegrationEvent.ConfirmDeleteKey)
            assertEquals(AdminApiIntegrationEffect.ShowMessage("Key dihapus"), awaitItem())
            assertNull(vm.uiState.value.deleteTarget)
            assertEquals(listOf(1), repo.deleteApiKeyIds)

            repo.deleteApiKeyResult = ApiResult.Error("Gagal hapus key")
            vm.onEvent(AdminApiIntegrationEvent.RequestDeleteKey(target))
            vm.onEvent(AdminApiIntegrationEvent.ConfirmDeleteKey)
            assertEquals(AdminApiIntegrationEffect.ShowMessage("Gagal hapus key", isError = true), awaitItem())
            assertNull(vm.uiState.value.deleteTarget)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `runLiveTest validates key blocks concurrent run and handles success and error`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeAdminRepository().apply {
            apiKeyListResult = ApiResult.Success(ApiKeyListResponse(success = true, data = emptyList()))
            testGatewayResult = ApiResult.Success("""{"ok":true}""")
            testGatewayGate = gate
        }
        val vm = AdminApiIntegrationViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            // Empty key emits validation error
            vm.onEvent(AdminApiIntegrationEvent.RunLiveTest)
            assertEquals(
                AdminApiIntegrationEffect.ShowMessage("Pilih atau buat API Key terlebih dahulu", isError = true),
                awaitItem(),
            )
            assertTrue(repo.testGatewayCalls.isEmpty())

            vm.onEvent(AdminApiIntegrationEvent.SelectedTestKeyChanged("kpk_live_111"))
            vm.onEvent(AdminApiIntegrationEvent.RunLiveTest)
            vm.onEvent(AdminApiIntegrationEvent.RunLiveTest) // blocked by testJob guard
            assertTrue(vm.uiState.value.isTesting)
            assertEquals(1, repo.testGatewayCalls.size)

            gate.complete(Unit)
            assertEquals(AdminApiIntegrationEffect.ShowMessage("Response diterima dari Gateway!"), awaitItem())
            assertEquals("""{"ok":true}""", vm.uiState.value.testResponseJson)
            assertFalse(vm.uiState.value.isTesting)

            // Error response
            repo.testGatewayGate = null
            repo.testGatewayResult = ApiResult.Error("Unauthorized")
            vm.onEvent(AdminApiIntegrationEvent.RunLiveTest)
            assertEquals(AdminApiIntegrationEffect.ShowMessage("Unauthorized", isError = true), awaitItem())
            assertNotNull(vm.uiState.value.testResponseJson)
            assertTrue(vm.uiState.value.testResponseJson!!.contains("Unauthorized"))
            cancelAndIgnoreRemainingEvents()
        }
    }
}
