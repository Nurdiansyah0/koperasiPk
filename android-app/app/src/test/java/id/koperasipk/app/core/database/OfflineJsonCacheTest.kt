package id.koperasipk.app.core.database

import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.core.network.NetworkModule
import id.koperasipk.app.feature.admin.data.AdminDashboardResponse
import id.koperasipk.app.feature.admin.data.StokKritisItemDto
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

class OfflineJsonCacheTest {

    private class FakeJsonSnapshotDao : JsonSnapshotDao {
        private val store = mutableMapOf<String, CachedJsonSnapshotEntity>()

        override suspend fun upsert(snapshot: CachedJsonSnapshotEntity) {
            store[snapshot.cacheKey] = snapshot
        }

        override suspend fun getByKey(key: String): CachedJsonSnapshotEntity? = store[key]

        override suspend fun deleteByKey(key: String) {
            store.remove(key)
        }

        override suspend fun clearAll() {
            store.clear()
        }
    }

    @Test
    fun `fetchWithFallback stores snapshot on success and returns cached data on IOException`() = runTest {
        val dao = FakeJsonSnapshotDao()
        val cache = OfflineJsonCache(dao, NetworkModule.json)

        val liveData = AdminDashboardResponse(
            success = true,
            totalAnggota = 66,
            totalPendapatanHariIni = 350_000.0,
            stokKritisCount = 2,
            stokKritisItems = listOf(StokKritisItemDto(barangId = 1, namaBarang = "Beras 5kg", stok = 1)),
        )

        val onlineRes = cache.fetchWithFallback(key = "admin_dashboard_stats") {
            ApiResult.Success(liveData)
        }
        assertTrue(onlineRes is ApiResult.Success)
        assertNotNull(dao.getByKey("admin_dashboard_stats"))

        val offlineRes = cache.fetchWithFallback<AdminDashboardResponse>(key = "admin_dashboard_stats") {
            ApiResult.Error("Tidak dapat terhubung ke server", cause = IOException("Connection refused"))
        }
        assertTrue(offlineRes is ApiResult.Success)
        val cachedPayload = (offlineRes as ApiResult.Success).data
        assertEquals(66, cachedPayload.totalAnggota)
        assertEquals(350_000.0, cachedPayload.totalPendapatanHariIni, 0.01)
        assertEquals(2, cachedPayload.stokKritisCount)
    }

    @Test
    fun `fetchWithFallback uses fallbackBuilder when no snapshot saved yet`() = runTest {
        val dao = FakeJsonSnapshotDao()
        val cache = OfflineJsonCache(dao, NetworkModule.json)

        val res = cache.fetchWithFallback(
            key = "admin_dashboard_stats",
            fallbackBuilder = {
                AdminDashboardResponse(success = true, totalAnggota = 12, totalAsetBarang = 1_500_000.0)
            },
        ) {
            ApiResult.Error("Tidak dapat terhubung ke server", cause = IOException("Timeout"))
        }

        assertTrue(res is ApiResult.Success)
        assertEquals(12, (res as ApiResult.Success).data.totalAnggota)
    }

    @Test
    fun `fetchWithFallback does not mask 401 unauthorized error with stale cache`() = runTest {
        val dao = FakeJsonSnapshotDao()
        val cache = OfflineJsonCache(dao, NetworkModule.json)

        cache.fetchWithFallback(key = "admin_dashboard_stats") {
            ApiResult.Success(AdminDashboardResponse(success = true, totalAnggota = 50))
        }

        val authErrorRes = cache.fetchWithFallback<AdminDashboardResponse>(key = "admin_dashboard_stats") {
            ApiResult.Error("Sesi berakhir", code = 401)
        }
        assertTrue(authErrorRes is ApiResult.Error)
        assertEquals(401, (authErrorRes as ApiResult.Error).code)
    }
}
