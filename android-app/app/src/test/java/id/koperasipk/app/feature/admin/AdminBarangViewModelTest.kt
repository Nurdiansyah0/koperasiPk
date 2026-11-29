package id.koperasipk.app.feature.admin

import app.cash.turbine.test
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.barang.AdminBarangEffect
import id.koperasipk.app.feature.admin.barang.AdminBarangEvent
import id.koperasipk.app.feature.admin.barang.AdminBarangViewModel
import id.koperasipk.app.feature.admin.barang.BarangFilterTab
import id.koperasipk.app.feature.admin.barang.BarangFormState
import id.koperasipk.app.feature.admin.data.AdminBarangDto
import id.koperasipk.app.feature.admin.data.AutoRefillResponse
import id.koperasipk.app.feature.admin.data.RiwayatRestockDto
import id.koperasipk.app.feature.admin.data.RiwayatRestockResponse
import id.koperasipk.app.feature.admin.data.StokMutationResponse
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
class AdminBarangViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleItems(): List<AdminBarangDto> = listOf(
        AdminBarangDto(
            barangId = 1,
            namaBarang = "Susu UHT",
            stok = 10,
            stokToko = 2,
            stokGudang = 8,
            pkm = 6,
            statusKadaluarsaToko = "expired",
            hargaModal = 5000.0,
            hargaJual = 7000.0,
        ),
        AdminBarangDto(
            barangId = 2,
            namaBarang = "Roti Tawar",
            stok = 5,
            stokToko = 2,
            stokGudang = 3,
            pkm = 5,
            statusKadaluarsaGudang = "near_expiry",
            hargaModal = 8000.0,
            hargaJual = 11000.0,
        ),
        AdminBarangDto(
            barangId = 3,
            namaBarang = "Air Mineral",
            stok = 3,
            stokToko = 3,
            stokGudang = 0,
            pkm = 8,
            hargaModal = 2000.0,
            hargaJual = 3500.0,
        ),
    )

    @Test
    fun `initial load populates items and computes counts`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleItems())
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertNull(state.errorMessage)
        assertEquals(3, state.allItems.size)
        assertEquals(1, state.expiredCount)
        assertEquals(1, state.nearExpiryCount)
        assertEquals(3, state.deficitItems.size)
        assertEquals(1, state.outOfStockGudangItems.size)
    }

    @Test
    fun `initial load error sets errorMessage when items empty`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Error("Gagal memuat barang")
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.allItems.isEmpty())
        assertEquals("Gagal memuat barang", state.errorMessage)
    }

    @Test
    fun `refresh error keeps existing items and emits error effect`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleItems())
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        repo.barangResult = ApiResult.Error("Koneksi putus")
        vm.effects.test {
            vm.onEvent(AdminBarangEvent.Refresh)
            val effect = awaitItem()
            assertEquals(AdminBarangEffect.ShowMessage("Koneksi putus", isError = true), effect)
            cancelAndIgnoreRemainingEvents()
        }

        val state = vm.uiState.value
        assertEquals(3, state.allItems.size)
        assertNull(state.errorMessage)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun `search filter tab and pagination filter items accurately`() = runTest {
        val manyItems = (1..15).map { idx ->
            AdminBarangDto(
                barangId = idx,
                namaBarang = if (idx == 1) "Kopi Tubruk" else "Barang $idx",
                stok = 10,
                stokToko = if (idx == 2) 1 else 6,
                stokGudang = 4,
                pkm = 5,
                statusKadaluarsaToko = if (idx == 3) "expired" else null,
                statusKadaluarsaGudang = if (idx == 4) "near_expiry" else null,
                hargaModal = 1000.0,
                hargaJual = 1500.0,
            )
        }
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(manyItems)
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.totalPages)
        assertEquals(12, vm.uiState.value.pagedItems.size)

        vm.onEvent(AdminBarangEvent.PageChanged(2))
        assertEquals(2, vm.uiState.value.currentPage)
        assertEquals(3, vm.uiState.value.pagedItems.size)

        vm.onEvent(AdminBarangEvent.FilterChanged(BarangFilterTab.EXPIRED))
        assertEquals(1, vm.uiState.value.currentPage)
        assertEquals(listOf(3), vm.uiState.value.filteredItems.map { it.barangId })

        vm.onEvent(AdminBarangEvent.FilterChanged(BarangFilterTab.NEAR_EXPIRY))
        assertEquals(listOf(4), vm.uiState.value.filteredItems.map { it.barangId })

        vm.onEvent(AdminBarangEvent.FilterChanged(BarangFilterTab.REFILL))
        assertEquals(listOf(2), vm.uiState.value.filteredItems.map { it.barangId })

        vm.onEvent(AdminBarangEvent.FilterChanged(BarangFilterTab.ALL))
        vm.onEvent(AdminBarangEvent.SearchChanged("kopi"))
        assertEquals(listOf(1), vm.uiState.value.filteredItems.map { it.barangId })
    }

    @Test
    fun `submitBarangForm validation error emits ShowMessage without calling repo`() = runTest {
        val repo = FakeAdminRepository()
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(AdminBarangEvent.OpenAddOrEdit(null))
            vm.onEvent(AdminBarangEvent.UpdateBarangForm(BarangFormState(namaBarang = "   ")))
            vm.onEvent(AdminBarangEvent.SubmitBarangForm)

            val effect = awaitItem() as AdminBarangEffect.ShowMessage
            assertTrue(effect.isError)
            assertEquals("Nama, harga modal, dan harga jual wajib diisi", effect.message)
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(repo.tambahBarangCalls.isEmpty())
        assertTrue(repo.updateBarangCalls.isEmpty())
    }

    @Test
    fun `submitBarangForm creates and updates barang and emits ShowMessage`() = runTest {
        val existing = sampleItems().first()
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(listOf(existing))
            tambahBarangResult = ApiResult.Success("Barang baru tersimpan")
            updateBarangResult = ApiResult.Success("Barang diperbarui")
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(AdminBarangEvent.OpenAddOrEdit(null))
            vm.onEvent(
                AdminBarangEvent.UpdateBarangForm(
                    BarangFormState(
                        namaBarang = "Teh Kotak",
                        hargaModalDigits = "3000",
                        hargaJualDigits = "4500",
                        stokToko = "10",
                        stokGudang = "20",
                        pkm = "8",
                    ),
                ),
            )
            vm.onEvent(AdminBarangEvent.SubmitBarangForm)
            assertEquals(AdminBarangEffect.ShowMessage("Barang baru tersimpan"), awaitItem())
            assertNull(vm.uiState.value.barangForm)
            assertEquals(1, repo.tambahBarangCalls.size)

            vm.onEvent(AdminBarangEvent.OpenAddOrEdit(existing))
            val prefilled = vm.uiState.value.barangForm
            assertNotNull(prefilled)
            assertTrue(prefilled!!.isEditing)
            vm.onEvent(
                AdminBarangEvent.UpdateBarangForm(
                    prefilled.copy(namaBarang = "Susu UHT Full Cream"),
                ),
            )
            vm.onEvent(AdminBarangEvent.SubmitBarangForm)
            assertEquals(AdminBarangEffect.ShowMessage("Barang diperbarui"), awaitItem())
            assertNull(vm.uiState.value.barangForm)
            assertEquals(1, repo.updateBarangCalls.size)
            assertEquals(1, repo.updateBarangCalls.first().barangId)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `submitBarangForm double submit is blocked while writeJob is active`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeAdminRepository().apply {
            writeDelayGate = gate
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminBarangEvent.OpenAddOrEdit(null))
        vm.onEvent(
            AdminBarangEvent.UpdateBarangForm(
                BarangFormState(
                    namaBarang = "Gula Pasir",
                    hargaModalDigits = "12000",
                    hargaJualDigits = "15000",
                ),
            ),
        )
        vm.onEvent(AdminBarangEvent.SubmitBarangForm)
        vm.onEvent(AdminBarangEvent.SubmitBarangForm)

        assertTrue(vm.uiState.value.isSubmitting)
        assertEquals(1, repo.tambahBarangCalls.size)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSubmitting)
        assertNull(vm.uiState.value.barangForm)
    }

    @Test
    fun `confirmDelete handles success and error with ShowMessage`() = runTest {
        val item = sampleItems().first()
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(listOf(item))
            hapusBarangResult = ApiResult.Success("Barang dihapus")
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(AdminBarangEvent.RequestDelete(item))
            assertEquals(item, vm.uiState.value.deleteTarget)
            vm.onEvent(AdminBarangEvent.ConfirmDelete)
            assertEquals(AdminBarangEffect.ShowMessage("Barang dihapus"), awaitItem())
            assertNull(vm.uiState.value.deleteTarget)
            assertEquals(listOf(item.barangId), repo.hapusBarangIds)

            repo.hapusBarangResult = ApiResult.Error("Masih dipakai transaksi")
            vm.onEvent(AdminBarangEvent.RequestDelete(item))
            vm.onEvent(AdminBarangEvent.ConfirmDelete)
            assertEquals(
                AdminBarangEffect.ShowMessage("Masih dipakai transaksi", isError = true),
                awaitItem(),
            )
            assertNull(vm.uiState.value.deleteTarget)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `restock mutasi and writeOff submit requests and emit ShowMessage`() = runTest {
        val item = sampleItems().first()
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(listOf(item))
            restockResult = ApiResult.Success(StokMutationResponse(success = true, message = "Restock dicatat"))
            mutasiStokResult = ApiResult.Success(StokMutationResponse(success = true, message = "Mutasi berhasil"))
            writeOffResult = ApiResult.Success(StokMutationResponse(success = true, message = "Write-off dicatat"))
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(AdminBarangEvent.OpenRestock(item))
            vm.onEvent(AdminBarangEvent.SubmitRestock)
            val invalidRestock = awaitItem() as AdminBarangEffect.ShowMessage
            assertTrue(invalidRestock.isError)

            val restockForm = vm.uiState.value.restockForm!!
            vm.onEvent(AdminBarangEvent.UpdateRestockForm(restockForm.copy(jumlahTambah = "12")))
            vm.onEvent(AdminBarangEvent.SubmitRestock)
            assertEquals(AdminBarangEffect.ShowMessage("Restock dicatat"), awaitItem())
            assertNull(vm.uiState.value.restockForm)
            assertEquals(1, repo.restockCalls.size)
            assertEquals(12, repo.restockCalls.first().jumlahTambah)

            vm.onEvent(AdminBarangEvent.OpenMutasi(item))
            val mutasiForm = vm.uiState.value.mutasiForm!!
            vm.onEvent(AdminBarangEvent.UpdateMutasiForm(mutasiForm.copy(jumlah = "4")))
            vm.onEvent(AdminBarangEvent.SubmitMutasi)
            assertEquals(AdminBarangEffect.ShowMessage("Mutasi berhasil"), awaitItem())
            assertNull(vm.uiState.value.mutasiForm)
            assertEquals(1, repo.mutasiStokCalls.size)
            assertEquals(4, repo.mutasiStokCalls.first().jumlah)

            vm.onEvent(AdminBarangEvent.OpenWriteOff(item))
            vm.onEvent(AdminBarangEvent.RequestConfirmWriteOff)
            assertTrue(vm.uiState.value.confirmWriteOffPending)
            vm.onEvent(AdminBarangEvent.ConfirmWriteOff)
            assertEquals(AdminBarangEffect.ShowMessage("Write-off dicatat"), awaitItem())
            assertNull(vm.uiState.value.writeOffForm)
            assertFalse(vm.uiState.value.confirmWriteOffPending)
            assertEquals(1, repo.writeOffCalls.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `refill dialog and history load update state and emit ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleItems())
            autoRefillResult = ApiResult.Success(AutoRefillResponse(success = true, message = "Refill sukses"))
            riwayatRestockResult = ApiResult.Success(
                RiwayatRestockResponse(
                    success = true,
                    data = listOf(
                        RiwayatRestockDto(
                            restockId = 10,
                            namaBarang = "Susu UHT",
                            jumlahTambah = 10,
                            totalBiaya = 50000.0,
                        ),
                    ),
                    totalPengeluaran = 50000.0,
                ),
            )
        }
        val vm = AdminBarangViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminBarangEvent.OpenRefillDialog)
        assertTrue(vm.uiState.value.showRefillDialog)
        assertEquals(2, vm.uiState.value.refillItems.size)
        // Item 1: minOf(pkm 6 - toko 2, gudang 8) = 4
        assertEquals(4, vm.uiState.value.refillItems.first().jumlahAmbil)

        vm.onEvent(AdminBarangEvent.UpdateRefillQty(barangId = 1, qty = 999))
        assertEquals(8, vm.uiState.value.refillItems.first().jumlahAmbil)

        vm.effects.test {
            vm.onEvent(AdminBarangEvent.ToggleRefillItem(1))
            vm.onEvent(AdminBarangEvent.ToggleRefillItem(2))
            vm.onEvent(AdminBarangEvent.ConfirmRefill)
            val emptySel = awaitItem() as AdminBarangEffect.ShowMessage
            assertTrue(emptySel.isError)

            vm.onEvent(AdminBarangEvent.ToggleRefillItem(1))
            vm.onEvent(AdminBarangEvent.RequestConfirmRefill)
            assertTrue(vm.uiState.value.confirmRefillPending)
            vm.onEvent(AdminBarangEvent.ConfirmRefill)
            assertEquals(AdminBarangEffect.ShowMessage("Refill sukses"), awaitItem())
            assertFalse(vm.uiState.value.showRefillDialog)
            assertEquals(1, repo.autoRefillCalls.size)
            assertEquals(1, repo.autoRefillCalls.first().items?.size)
            cancelAndIgnoreRemainingEvents()
        }

        vm.onEvent(AdminBarangEvent.OpenHistory)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showHistoryDialog)
        assertFalse(vm.uiState.value.isLoadingHistory)
        assertEquals(1, vm.uiState.value.historyItems.size)
        assertEquals(50000.0, vm.uiState.value.totalHistoryPengeluaran, 0.01)

        vm.onEvent(AdminBarangEvent.DismissHistory)
        assertFalse(vm.uiState.value.showHistoryDialog)
    }
}
