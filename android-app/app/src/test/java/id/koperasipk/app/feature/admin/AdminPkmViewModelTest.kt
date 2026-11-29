package id.koperasipk.app.feature.admin

import app.cash.turbine.test
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.data.BulkRestockResponse
import id.koperasipk.app.feature.admin.data.PkmAnalysisResponse
import id.koperasipk.app.feature.admin.data.PkmItemDto
import id.koperasipk.app.feature.admin.pkm.AdminPkmEffect
import id.koperasipk.app.feature.admin.pkm.AdminPkmEvent
import id.koperasipk.app.feature.admin.pkm.AdminPkmViewModel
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
class AdminPkmViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun samplePkmResponse(): PkmAnalysisResponse = PkmAnalysisResponse(
        success = true,
        data = listOf(
            PkmItemDto(
                barangId = 1,
                namaBarang = "Kopi Sachet",
                stok = 5,
                stokToko = 3,
                stokGudang = 2,
                hargaModal = 1500.0,
                hargaJual = 2000.0,
                totalSold = 20,
                recommendedPkm = 12,
                recommendedBuy = 7,
                pkm = 10,
                statusPkm = "kritis",
            ),
            PkmItemDto(
                barangId = 2,
                namaBarang = "Teh Celup",
                stok = 20,
                stokToko = null,
                stokGudang = null,
                hargaModal = 5000.0,
                hargaJual = 6500.0,
                totalSold = 4,
                recommendedPkm = 8,
                recommendedBuy = 0,
                pkm = 8,
                statusPkm = "aman",
            ),
        ),
    )

    @Test
    fun `initial load maps items selects recommendedBuy gt 0 and computes totals`() = runTest {
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Success(samplePkmResponse())
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(2, state.shoppingItems.size)
        assertTrue(state.shoppingItems[0].isSelected)
        assertFalse(state.shoppingItems[1].isSelected)
        // Item 2 fallback: stokToko = minOf(20, 8) = 8, stokGudang = 12
        assertEquals(8, state.shoppingItems[1].stokToko)
        assertEquals(12, state.shoppingItems[1].stokGudang)
        assertEquals(7, state.totalPiecesToBuy)
        assertEquals(10500.0, state.totalBudgetSelected, 0.01)
    }

    @Test
    fun `initial load error sets errorMessage when empty and refresh error emits effect`() = runTest {
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Error("Gagal memuat PKM")
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()
        assertEquals("Gagal memuat PKM", vm.uiState.value.errorMessage)

        repo.pkmAnalysisResult = ApiResult.Success(samplePkmResponse())
        vm.onEvent(AdminPkmEvent.Load)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.shoppingItems.size)

        repo.pkmAnalysisResult = ApiResult.Error("Server error")
        vm.effects.test {
            vm.onEvent(AdminPkmEvent.Refresh)
            assertEquals(AdminPkmEffect.ShowMessage("Server error", isError = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `days leadTime and submitSearch reload analysis with updated parameters`() = runTest {
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Success(samplePkmResponse())
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminPkmEvent.DaysChanged(14))
        vm.onEvent(AdminPkmEvent.LeadTimeChanged(6))
        vm.onEvent(AdminPkmEvent.SearchChanged("kopi"))
        vm.onEvent(AdminPkmEvent.SubmitSearch)
        advanceUntilIdle()

        val lastCall = repo.pkmAnalysisCalls.last()
        assertEquals(14, lastCall.first)
        assertEquals(6, lastCall.second)
        assertEquals("kopi", lastCall.third)
    }

    @Test
    fun `selection buyQty and pagination update shoppingItems state`() = runTest {
        val many = (1..18).map { idx ->
            PkmItemDto(barangId = idx, namaBarang = "SKU $idx", pkm = 5, recommendedBuy = 2, hargaModal = 1000.0)
        }
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Success(PkmAnalysisResponse(success = true, data = many))
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.totalPages)
        assertEquals(15, vm.uiState.value.pagedItems.size)
        vm.onEvent(AdminPkmEvent.PageChanged(2))
        assertEquals(3, vm.uiState.value.pagedItems.size)

        vm.onEvent(AdminPkmEvent.UpdateBuyQty(1, 0))
        val item1 = vm.uiState.value.shoppingItems.first { it.barangId == 1 }
        assertEquals(0, item1.jumlahBeli)
        assertFalse(item1.isSelected)

        vm.onEvent(AdminPkmEvent.UpdateBuyQty(1, 5))
        val item1Updated = vm.uiState.value.shoppingItems.first { it.barangId == 1 }
        assertEquals(5, item1Updated.jumlahBeli)
        assertTrue(item1Updated.isSelected)

        vm.onEvent(AdminPkmEvent.ToggleSelectAll)
        assertTrue(vm.uiState.value.shoppingItems.none { it.isSelected })
        vm.onEvent(AdminPkmEvent.ToggleSelectAll)
        assertTrue(vm.uiState.value.shoppingItems.all { it.isSelected })
    }

    @Test
    fun `confirmAutoCalc calls repository emits effect and blocks double submit`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Success(samplePkmResponse())
            autoPkmResult = ApiResult.Success("PKM dihitung otomatis")
            writeDelayGate = gate
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminPkmEvent.RequestAutoCalc)
        assertTrue(vm.uiState.value.showConfirmAutoCalc)

        vm.effects.test {
            vm.onEvent(AdminPkmEvent.ConfirmAutoCalc)
            vm.onEvent(AdminPkmEvent.ConfirmAutoCalc) // blocked by writeJob guard
            assertTrue(vm.uiState.value.isSubmitting)
            assertEquals(1, repo.autoCalculatePkmCalls.size)

            gate.complete(Unit)
            assertEquals(AdminPkmEffect.ShowMessage("PKM dihitung otomatis"), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertFalse(vm.uiState.value.isSubmitting)
        assertFalse(vm.uiState.value.showConfirmAutoCalc)
    }

    @Test
    fun `submitEditPkm validates minimum 1 and submits valid pkm`() = runTest {
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Success(samplePkmResponse())
            updatePkmResult = ApiResult.Success("PKM diperbarui")
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()

        val target = vm.uiState.value.shoppingItems.first()
        vm.effects.test {
            vm.onEvent(AdminPkmEvent.OpenEditPkm(target))
            vm.onEvent(AdminPkmEvent.UpdateEditPkmInput("0"))
            vm.onEvent(AdminPkmEvent.SubmitEditPkm)
            assertEquals(AdminPkmEffect.ShowMessage("PKM minimal 1 pcs", isError = true), awaitItem())
            assertTrue(repo.updatePkmCalls.isEmpty())

            vm.onEvent(AdminPkmEvent.UpdateEditPkmInput("abc12"))
            assertEquals("12", vm.uiState.value.editPkmForm?.pkmInput)
            vm.onEvent(AdminPkmEvent.SubmitEditPkm)
            assertEquals(AdminPkmEffect.ShowMessage("PKM diperbarui"), awaitItem())
            assertNull(vm.uiState.value.editPkmForm)
            assertEquals(listOf(target.barangId to 12), repo.updatePkmCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `inbound modal validates selection submits bulkRestock and handles error`() = runTest {
        val repo = FakeAdminRepository().apply {
            pkmAnalysisResult = ApiResult.Success(samplePkmResponse())
            bulkRestockResult = ApiResult.Success(BulkRestockResponse(success = true, message = "Faktur dicatat"))
        }
        val vm = AdminPkmViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            // Unselect item 1 so selectedActiveItems is empty
            vm.onEvent(AdminPkmEvent.ToggleItemSelection(1))
            vm.onEvent(AdminPkmEvent.OpenInboundModal)
            val noneSelected = awaitItem() as AdminPkmEffect.ShowMessage
            assertTrue(noneSelected.isError)
            assertNull(vm.uiState.value.inboundForm)

            // Re-select item 1 and open modal
            vm.onEvent(AdminPkmEvent.ToggleItemSelection(1))
            vm.onEvent(AdminPkmEvent.OpenInboundModal)
            val form = vm.uiState.value.inboundForm
            assertNotNull(form)
            assertTrue(form!!.nomorFaktur.startsWith("FAK-"))
            assertEquals(1, form.items.size)

            vm.onEvent(AdminPkmEvent.UpdateInboundHeader(namaSupplier = "PT Sumber Makmur", sumberDana = "bank"))
            vm.onEvent(AdminPkmEvent.UpdateInboundRow(barangId = 1, jumlahTambah = 10, alokasi = "toko"))
            assertEquals("PT Sumber Makmur", vm.uiState.value.inboundForm?.namaSupplier)
            assertEquals(10, vm.uiState.value.inboundForm?.items?.first()?.jumlahTambah)

            // Error path keeps modal open
            repo.bulkRestockResult = ApiResult.Error("Saldo tidak cukup")
            vm.onEvent(AdminPkmEvent.SubmitInbound)
            assertEquals(AdminPkmEffect.ShowMessage("Saldo tidak cukup", isError = true), awaitItem())
            assertNotNull(vm.uiState.value.inboundForm)

            // Success path clears modal
            repo.bulkRestockResult = ApiResult.Success(BulkRestockResponse(success = true, message = "Faktur dicatat"))
            vm.onEvent(AdminPkmEvent.SubmitInbound)
            assertEquals(AdminPkmEffect.ShowMessage("Faktur dicatat"), awaitItem())
            assertNull(vm.uiState.value.inboundForm)
            assertEquals(2, repo.bulkRestockCalls.size)

            // Removing all rows then submitting emits validation error
            vm.onEvent(AdminPkmEvent.OpenInboundModal)
            vm.onEvent(AdminPkmEvent.RemoveInboundRow(1))
            vm.onEvent(AdminPkmEvent.SubmitInbound)
            val emptyRowsEffect = awaitItem() as AdminPkmEffect.ShowMessage
            assertTrue(emptyRowsEffect.isError)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
