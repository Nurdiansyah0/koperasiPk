package id.koperasipk.app.feature.admin

import app.cash.turbine.test
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.data.LaporanSelisihDataDto
import id.koperasipk.app.feature.admin.data.RekapSelisihKasirDto
import id.koperasipk.app.feature.admin.data.RiwayatSelisihShiftDto
import id.koperasipk.app.feature.admin.selisih.AdminSelisihEffect
import id.koperasipk.app.feature.admin.selisih.AdminSelisihEvent
import id.koperasipk.app.feature.admin.selisih.AdminSelisihViewModel
import id.koperasipk.app.feature.admin.selisih.SelisihTab
import id.koperasipk.app.testing.MainDispatcherRule
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdminSelisihViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleSelisihData(): LaporanSelisihDataDto = LaporanSelisihDataDto(
        rekapPerKasir = listOf(
            RekapSelisihKasirDto(
                kasirId = 1,
                kasirName = "Budi",
                totalShiftSelesai = 10,
                totalShiftAdaSelisih = 2,
                totalMinusBarangNominal = 15000.0,
                totalMinusKasNominal = 5000.0,
                totalAkumulasiKerugian = 20000.0,
            ),
            RekapSelisihKasirDto(
                kasirId = 2,
                kasirName = "Sari",
                totalShiftSelesai = 8,
                totalShiftAdaSelisih = 1,
                totalMinusBarangNominal = 10000.0,
                totalMinusKasNominal = 0.0,
                totalAkumulasiKerugian = 10000.0,
            ),
        ),
        riwayatSelisih = listOf(
            RiwayatSelisihShiftDto(
                serahId = 101,
                kasirFromName = "Budi",
                kasirToName = "Sari",
                selisihKas = -5000.0,
                totalKerugianShift = 20000.0,
            ),
            RiwayatSelisihShiftDto(
                serahId = 202,
                kasirFromName = "Andi",
                kasirToName = "Citra",
                selisihKas = 0.0,
                totalKerugianShift = 10000.0,
            ),
        ),
    )

    @Test
    fun `initial load populates rekap riwayat and summary totals`() = runTest {
        val repo = FakeAdminRepository().apply {
            selisihResult = ApiResult.Success(sampleSelisihData())
        }
        val vm = AdminSelisihViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(2, state.rekapList.size)
        assertEquals(2, state.riwayatList.size)
        assertEquals(30000.0, state.totalKerugianAkumulasi, 0.01)
        assertEquals(25000.0, state.totalMinusBarang, 0.01)
        assertEquals(5000.0, state.totalMinusKas, 0.01)
        assertEquals(3, state.totalShiftBermasalah)
    }

    @Test
    fun `initial load error sets errorMessage when lists empty`() = runTest {
        val repo = FakeAdminRepository().apply {
            selisihResult = ApiResult.Error("Gagal memuat laporan selisih")
        }
        val vm = AdminSelisihViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.rekapList.isEmpty())
        assertEquals("Gagal memuat laporan selisih", state.errorMessage)
    }

    @Test
    fun `refresh error keeps existing data and emits error ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            selisihResult = ApiResult.Success(sampleSelisihData())
        }
        val vm = AdminSelisihViewModel(repo)
        advanceUntilIdle()

        repo.selisihResult = ApiResult.Error("Koneksi gagal")
        vm.effects.test {
            vm.onEvent(AdminSelisihEvent.Refresh)
            assertEquals(AdminSelisihEffect.ShowMessage("Koneksi gagal", isError = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(2, vm.uiState.value.rekapList.size)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `tabChanged searchChanged and pageChanged filter and paginate rekap and riwayat`() = runTest {
        val manyRekap = (1..18).map { idx ->
            RekapSelisihKasirDto(kasirId = idx, kasirName = if (idx == 1) "Budi" else "Kasir $idx")
        }
        val manyRiwayat = (1..17).map { idx ->
            RiwayatSelisihShiftDto(serahId = 500 + idx, kasirFromName = "From $idx", kasirToName = "To $idx")
        }
        val repo = FakeAdminRepository().apply {
            selisihResult = ApiResult.Success(
                LaporanSelisihDataDto(rekapPerKasir = manyRekap, riwayatSelisih = manyRiwayat),
            )
        }
        val vm = AdminSelisihViewModel(repo)
        advanceUntilIdle()

        assertEquals(SelisihTab.REKAP, vm.uiState.value.activeTab)
        assertEquals(2, vm.uiState.value.totalPages)
        assertEquals(15, vm.uiState.value.pagedRekap.size)

        vm.onEvent(AdminSelisihEvent.PageChanged(2))
        assertEquals(3, vm.uiState.value.pagedRekap.size)

        vm.onEvent(AdminSelisihEvent.TabChanged(SelisihTab.RIWAYAT))
        assertEquals(1, vm.uiState.value.currentPage)
        assertEquals(SelisihTab.RIWAYAT, vm.uiState.value.activeTab)
        vm.onEvent(AdminSelisihEvent.PageChanged(2))
        assertEquals(2, vm.uiState.value.pagedRiwayat.size)

        vm.onEvent(AdminSelisihEvent.SearchChanged("510"))
        assertEquals(1, vm.uiState.value.currentPage)
        assertEquals(listOf(510), vm.uiState.value.filteredRiwayat.map { it.serahId })

        vm.onEvent(AdminSelisihEvent.TabChanged(SelisihTab.REKAP))
        vm.onEvent(AdminSelisihEvent.SearchChanged("budi"))
        assertEquals(listOf("Budi"), vm.uiState.value.filteredRekap.map { it.kasirName })
    }

    @Test
    fun `openShiftDetail and dismissShiftDetail update selectedShiftDetail`() = runTest {
        val repo = FakeAdminRepository().apply {
            selisihResult = ApiResult.Success(sampleSelisihData())
        }
        val vm = AdminSelisihViewModel(repo)
        advanceUntilIdle()

        val shift = vm.uiState.value.riwayatList.first()
        vm.onEvent(AdminSelisihEvent.OpenShiftDetail(shift))
        assertEquals(shift, vm.uiState.value.selectedShiftDetail)

        vm.onEvent(AdminSelisihEvent.DismissShiftDetail)
        assertNull(vm.uiState.value.selectedShiftDetail)
    }
}
