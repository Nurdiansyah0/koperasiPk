package id.koperasipk.app.feature.admin

import app.cash.turbine.test
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.data.AdminBarangDto
import id.koperasipk.app.feature.admin.opname.AdminOpnameEffect
import id.koperasipk.app.feature.admin.opname.AdminOpnameEvent
import id.koperasipk.app.feature.admin.opname.AdminOpnameViewModel
import id.koperasipk.app.testing.MainDispatcherRule
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminOpnameViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleBarang(): List<AdminBarangDto> = listOf(
        AdminBarangDto(
            barangId = 1,
            namaBarang = "Beras 5kg",
            stok = 15,
            stokToko = 10,
            stokGudang = 5,
            pkm = 10,
        ),
        AdminBarangDto(
            barangId = 2,
            namaBarang = "Minyak Goreng",
            stok = 20,
            stokToko = 8,
            stokGudang = 12,
            pkm = 8,
        ),
    )

    @Test
    fun `initial load populates items and clears loading on success`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertNull(state.errorMessage)
        assertEquals(2, state.items.size)
    }

    @Test
    fun `initial load error sets errorMessage when items empty`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Error("Gagal memuat data opname")
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.items.isEmpty())
        assertEquals("Gagal memuat data opname", state.errorMessage)
    }

    @Test
    fun `refresh error keeps items and emits error ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        repo.barangResult = ApiResult.Error("Timeout server")
        vm.effects.test {
            vm.onEvent(AdminOpnameEvent.Refresh)
            assertEquals(AdminOpnameEffect.ShowMessage("Timeout server", isError = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(2, vm.uiState.value.items.size)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `physical count input sanitizes digits computes adjustments and lokasi change resets counts`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(1, "1a2"))
        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(2, "8")) // equal to stokToko = 8 -> ignored
        val adjustmentsToko = vm.uiState.value.pendingAdjustments
        assertEquals(1, adjustmentsToko.size)
        assertEquals(1, adjustmentsToko.first().barangId)
        assertEquals(10, adjustmentsToko.first().stokAwal)
        assertEquals(12, adjustmentsToko.first().stokAkhir)
        assertEquals(2, adjustmentsToko.first().selisih)
        assertEquals("toko", adjustmentsToko.first().lokasi)

        vm.onEvent(AdminOpnameEvent.LokasiChanged("gudang"))
        assertEquals("gudang", vm.uiState.value.lokasi)
        assertTrue(vm.uiState.value.physicalCounts.isEmpty())

        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(1, "3"))
        val adjustmentsGudang = vm.uiState.value.pendingAdjustments
        assertEquals(1, adjustmentsGudang.size)
        assertEquals(5, adjustmentsGudang.first().stokAwal)
        assertEquals(3, adjustmentsGudang.first().stokAkhir)
        assertEquals(-2, adjustmentsGudang.first().selisih)
        assertEquals("gudang", adjustmentsGudang.first().lokasi)
    }

    @Test
    fun `search toggleOnlyChanged and pagination filter items properly`() = runTest {
        val many = (1..18).map { idx ->
            AdminBarangDto(
                barangId = idx,
                namaBarang = if (idx == 5) "Gula Merah" else "Produk $idx",
                stok = 10,
                stokToko = 5,
                stokGudang = 5,
            )
        }
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(many)
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.totalPages)
        assertEquals(15, vm.uiState.value.pagedItems.size)
        vm.onEvent(AdminOpnameEvent.PageChanged(2))
        assertEquals(3, vm.uiState.value.pagedItems.size)

        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(5, "7"))
        vm.onEvent(AdminOpnameEvent.ToggleOnlyChanged(true))
        assertEquals(1, vm.uiState.value.currentPage)
        assertEquals(listOf(5), vm.uiState.value.filteredItems.map { it.barangId })

        vm.onEvent(AdminOpnameEvent.ToggleOnlyChanged(false))
        vm.onEvent(AdminOpnameEvent.SearchChanged("merah"))
        assertEquals(listOf(5), vm.uiState.value.filteredItems.map { it.barangId })
    }

    @Test
    fun `requestSubmit with no changes emits error ShowMessage without opening dialog`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        vm.effects.test {
            vm.onEvent(AdminOpnameEvent.RequestSubmit)
            val effect = awaitItem() as AdminOpnameEffect.ShowMessage
            assertTrue(effect.isError)
            assertEquals("Tidak ada selisih stok yang perlu disesuaikan", effect.message)
            cancelAndIgnoreRemainingEvents()
        }
        assertFalse(vm.uiState.value.showConfirmDialog)
    }

    @Test
    fun `confirmSubmit sends adjustments clears physicalCounts and emits ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
            opnameResult = ApiResult.Success("Opname berhasil disimpan")
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(1, "9"))
        vm.onEvent(AdminOpnameEvent.RequestSubmit)
        assertTrue(vm.uiState.value.showConfirmDialog)

        vm.effects.test {
            vm.onEvent(AdminOpnameEvent.ConfirmSubmit)
            assertEquals(AdminOpnameEffect.ShowMessage("Opname berhasil disimpan"), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertFalse(vm.uiState.value.showConfirmDialog)
        assertTrue(vm.uiState.value.physicalCounts.isEmpty())
        assertEquals(1, repo.submitOpnameCalls.size)
        assertEquals(-1, repo.submitOpnameCalls.first().first().selisih)
    }

    @Test
    fun `confirmSubmit error keeps physicalCounts and emits error ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
            opnameResult = ApiResult.Error("Gagal simpan opname")
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(1, "7"))
        vm.onEvent(AdminOpnameEvent.RequestSubmit)

        vm.effects.test {
            vm.onEvent(AdminOpnameEvent.ConfirmSubmit)
            assertEquals(AdminOpnameEffect.ShowMessage("Gagal simpan opname", isError = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals("7", vm.uiState.value.physicalCounts[1])
    }

    @Test
    fun `confirmSubmit double submit is blocked while submitJob is active`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeAdminRepository().apply {
            barangResult = ApiResult.Success(sampleBarang())
            writeDelayGate = gate
        }
        val vm = AdminOpnameViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminOpnameEvent.PhysicalCountChanged(1, "14"))
        vm.onEvent(AdminOpnameEvent.RequestSubmit)
        vm.onEvent(AdminOpnameEvent.ConfirmSubmit)
        vm.onEvent(AdminOpnameEvent.ConfirmSubmit)

        assertTrue(vm.uiState.value.isSubmitting)
        assertEquals(1, repo.submitOpnameCalls.size)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSubmitting)
        assertTrue(vm.uiState.value.physicalCounts.isEmpty())
    }
}
