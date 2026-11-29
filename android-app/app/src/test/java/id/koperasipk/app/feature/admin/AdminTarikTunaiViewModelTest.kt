package id.koperasipk.app.feature.admin

import app.cash.turbine.test
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.feature.admin.data.LaporanTarikTunaiResponse
import id.koperasipk.app.feature.admin.data.TarikTunaiReportItemDto
import id.koperasipk.app.feature.admin.data.TarikTunaiReportSummaryDto
import id.koperasipk.app.feature.admin.tariktunai.AdminTarikTunaiEffect
import id.koperasipk.app.feature.admin.tariktunai.AdminTarikTunaiEvent
import id.koperasipk.app.feature.admin.tariktunai.AdminTarikTunaiViewModel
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
class AdminTarikTunaiViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun sampleResponse(): LaporanTarikTunaiResponse = LaporanTarikTunaiResponse(
        success = true,
        data = listOf(
            TarikTunaiReportItemDto(
                tarikId = 11,
                namaAnggota = "Ani Suryani",
                kasirName = "Dewi",
                nominal = 100000.0,
                belanjaNominal = 25000.0,
            ),
            TarikTunaiReportItemDto(
                tarikId = 22,
                namaAnggota = "Budi Santoso",
                kasirName = "Eko",
                nominal = 200000.0,
                belanjaNominal = 50000.0,
            ),
        ),
        summary = TarikTunaiReportSummaryDto(
            totalPenarikanCount = 2,
            totalNominalKeluar = 300000.0,
            totalSalesKontribusi = 75000.0,
            rasioSalesToTarik = 25.0,
        ),
    )

    @Test
    fun `initial load populates items and summary on success`() = runTest {
        val repo = FakeAdminRepository().apply {
            tarikTunaiResult = ApiResult.Success(sampleResponse())
        }
        val vm = AdminTarikTunaiViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(2, state.items.size)
        assertEquals(2, state.summary.totalPenarikanCount)
        assertEquals(300000.0, state.summary.totalNominalKeluar, 0.01)
    }

    @Test
    fun `initial load error sets errorMessage when items empty`() = runTest {
        val repo = FakeAdminRepository().apply {
            tarikTunaiResult = ApiResult.Error("Gagal memuat tarik tunai")
        }
        val vm = AdminTarikTunaiViewModel(repo)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.items.isEmpty())
        assertEquals("Gagal memuat tarik tunai", state.errorMessage)
    }

    @Test
    fun `refresh error preserves items and emits error ShowMessage`() = runTest {
        val repo = FakeAdminRepository().apply {
            tarikTunaiResult = ApiResult.Success(sampleResponse())
        }
        val vm = AdminTarikTunaiViewModel(repo)
        advanceUntilIdle()

        repo.tarikTunaiResult = ApiResult.Error("Jaringan bermasalah")
        vm.effects.test {
            vm.onEvent(AdminTarikTunaiEvent.Refresh)
            assertEquals(AdminTarikTunaiEffect.ShowMessage("Jaringan bermasalah", isError = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(2, vm.uiState.value.items.size)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `searchChanged filters by namaAnggota kasirName and tarikId`() = runTest {
        val repo = FakeAdminRepository().apply {
            tarikTunaiResult = ApiResult.Success(sampleResponse())
        }
        val vm = AdminTarikTunaiViewModel(repo)
        advanceUntilIdle()

        vm.onEvent(AdminTarikTunaiEvent.SearchChanged("ani"))
        assertEquals(listOf(11), vm.uiState.value.filteredItems.map { it.tarikId })

        vm.onEvent(AdminTarikTunaiEvent.SearchChanged("eko"))
        assertEquals(listOf(22), vm.uiState.value.filteredItems.map { it.tarikId })

        vm.onEvent(AdminTarikTunaiEvent.SearchChanged("11"))
        assertEquals(listOf(11), vm.uiState.value.filteredItems.map { it.tarikId })
    }

    @Test
    fun `pageChanged paginates items and clamps out of range pages`() = runTest {
        val many = (1..20).map { idx ->
            TarikTunaiReportItemDto(tarikId = idx, namaAnggota = "Anggota $idx", kasirName = "Kasir")
        }
        val repo = FakeAdminRepository().apply {
            tarikTunaiResult = ApiResult.Success(LaporanTarikTunaiResponse(success = true, data = many))
        }
        val vm = AdminTarikTunaiViewModel(repo)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.totalPages)
        assertEquals(15, vm.uiState.value.pagedItems.size)

        vm.onEvent(AdminTarikTunaiEvent.PageChanged(99))
        assertEquals(2, vm.uiState.value.currentPage)
        assertEquals(5, vm.uiState.value.pagedItems.size)

        vm.onEvent(AdminTarikTunaiEvent.SearchChanged("Anggota 1"))
        assertEquals(1, vm.uiState.value.currentPage)
    }
}
