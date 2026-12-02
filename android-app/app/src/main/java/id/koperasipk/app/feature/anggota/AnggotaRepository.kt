package id.koperasipk.app.feature.anggota

import id.koperasipk.app.AppContainer
import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.core.common.safeApiCall
import id.koperasipk.app.core.database.AnggotaDao
import id.koperasipk.app.core.database.BarangDao
import id.koperasipk.app.core.database.CachedBarangEntity
import id.koperasipk.app.core.database.OfflineJsonCache
import id.koperasipk.app.core.datastore.SessionManager
import id.koperasipk.app.core.network.BasicResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PaketBelanjaBundleResult(
    val packages: List<PaketBelanjaDto>,
    val seringDibeli: PaketBelanjaDto? = null,
)

interface AnggotaRepository {
    suspend fun getProfil(): ApiResult<ProfilAnggotaDto>
    suspend fun updateProfile(username: String): ApiResult<BasicResponse>

    fun observeAvailableBarang(query: String = "", limit: Int = 200): Flow<List<CachedBarangEntity>>
    suspend fun refreshBarangCatalog(): ApiResult<List<BarangAnggotaDto>>
    suspend fun getPaketBelanja(): ApiResult<PaketBelanjaBundleResult>

    suspend fun simpanTransaksi(request: SimpanTransaksiRequest): ApiResult<SimpanTransaksiResponse>
    suspend fun getHistoriTransaksi(page: Int = 1): ApiResult<TransaksiPaginatorDto>

    suspend fun bayarHutang(jumlah: Double): ApiResult<BayarHutangResponse>
    suspend fun getHistoriBayarHutang(): ApiResult<List<HistoriBayarHutangDto>>

    suspend fun cekKelayakanTarikTunai(): ApiResult<KelayakanTarikTunaiDto>
    suspend fun setujuiMasterConsentShu(): ApiResult<MasterConsentResponse>
    suspend fun ajukanTarikTunai(request: AjukanTarikTunaiRequest): ApiResult<AjukanTarikTunaiResponse>
    suspend fun getRiwayatTarikTunai(): ApiResult<List<TarikTunaiItemDto>>
    suspend fun getHistoriShu(): ApiResult<HistoriShuDataDto>
    suspend fun getKesehatanKeuangan(): ApiResult<KesehatanKeuanganDto>
}

class NetworkAnggotaRepository(
    private val api: AnggotaApi,
    private val barangDao: BarangDao,
    private val json: Json,
    private val sessionManager: SessionManager? = null,
    private val anggotaDao: AnggotaDao? = null,
    private val offlineCache: OfflineJsonCache? = null,
) : AnggotaRepository {

    private val scopeKey: String
        get() = sessionManager?.currentSession?.let { "${it.userId}_${it.anggotaId ?: 0}" } ?: "default"

    private suspend inline fun <reified T> cachedCall(
        key: String,
        noinline fallbackBuilder: (suspend () -> T?)? = null,
        crossinline block: suspend () -> ApiResult<T>,
    ): ApiResult<T> {
        return if (offlineCache != null) {
            offlineCache.fetchWithFallback(
                key = "${key}_$scopeKey",
                fallbackBuilder = fallbackBuilder,
                networkCall = block,
            )
        } else {
            block()
        }
    }

    override suspend fun getProfil(): ApiResult<ProfilAnggotaDto> =
        cachedCall(
            key = "anggota_profil",
            fallbackBuilder = {
                val session = sessionManager?.currentSession
                val roomMatch = runCatching {
                    anggotaDao?.getAll().orEmpty().firstOrNull {
                        (session?.anggotaId != null && it.anggotaId == session.anggotaId) ||
                            (session?.userId != null && session.userId > 0 && it.userId == session.userId)
                    }
                }.getOrNull()
                if (roomMatch != null) {
                    ProfilAnggotaDto(
                        anggotaId = roomMatch.anggotaId,
                        userId = roomMatch.userId,
                        namaLengkap = roomMatch.namaLengkap,
                        username = roomMatch.username,
                        saldo = roomMatch.saldo,
                        hutang = roomMatch.hutang,
                        shu = roomMatch.shu,
                    )
                } else if (session != null) {
                    ProfilAnggotaDto(
                        anggotaId = session.anggotaId ?: 0,
                        userId = session.userId,
                        namaLengkap = session.name,
                        username = session.username,
                    )
                } else {
                    null
                }
            },
        ) {
            when (val result = safeApiCall(json) { api.getProfil() }) {
                is ApiResult.Success -> {
                    val user = result.data.user
                    if (result.data.success && user != null) {
                        ApiResult.Success(user)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat profil anggota" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun updateProfile(username: String): ApiResult<BasicResponse> {
        val trimmed = username.trim()
        val result = safeApiCall(json) { api.updateProfile(UpdateProfileRequest(username = trimmed)) }
        return when (result) {
            is ApiResult.Success -> {
                if (result.data.success) {
                    sessionManager?.currentSession?.let { current ->
                        sessionManager.saveSession(current.copy(username = trimmed))
                    }
                    ApiResult.Success(result.data)
                } else {
                    ApiResult.Error(
                        result.data.message.ifBlank { result.data.error ?: "Gagal memperbarui profil" }
                    )
                }
            }
            is ApiResult.Error -> result
        }
    }

    override fun observeAvailableBarang(query: String, limit: Int): Flow<List<CachedBarangEntity>> =
        barangDao.observeAvailableBarang(query = query.trim(), limit = limit)

    override suspend fun refreshBarangCatalog(): ApiResult<List<BarangAnggotaDto>> {
        return when (val result = safeApiCall(json) { api.getBarang() }) {
            is ApiResult.Success -> {
                if (!result.data.success) {
                    ApiResult.Error(
                        result.data.message.ifBlank { result.data.error ?: "Gagal memuat katalog barang" }
                    )
                } else {
                    val now = System.currentTimeMillis()
                    val entities = result.data.data.map { it.toCachedEntity(updatedAt = now) }
                    withContext(Dispatchers.IO) {
                        barangDao.replaceAll(entities)
                    }
                    ApiResult.Success(result.data.data)
                }
            }
            is ApiResult.Error -> {
                val cached = withContext(Dispatchers.IO) {
                    runCatching { barangDao.getAll() }.getOrDefault(emptyList())
                }
                if (cached.isNotEmpty()) {
                    ApiResult.Success(
                        cached.map {
                            BarangAnggotaDto(
                                barangId = it.barangId,
                                namaBarang = it.namaBarang,
                                gambar = it.gambar,
                                stok = it.stok,
                                hargaJual = it.hargaJual,
                                harga = it.hargaJual,
                                satuan = it.satuan,
                                kategori = it.kategori,
                                statusKadaluarsaToko = it.statusKadaluarsaToko,
                                statusKadaluarsaGudang = it.statusKadaluarsaGudang,
                            )
                        }
                    )
                } else {
                    result
                }
            }
        }
    }

    override suspend fun getPaketBelanja(): ApiResult<PaketBelanjaBundleResult> =
        cachedCall(key = "anggota_paket_belanja") {
            when (val result = safeApiCall(json) { api.getPaketBelanja() }) {
                is ApiResult.Success -> {
                    if (result.data.success) {
                        ApiResult.Success(
                            PaketBelanjaBundleResult(
                                packages = result.data.data,
                                seringDibeli = result.data.resolvedSeringDibeli,
                            )
                        )
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat paket belanja" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun simpanTransaksi(request: SimpanTransaksiRequest): ApiResult<SimpanTransaksiResponse> {
        return when (val result = safeApiCall(json) { api.simpanTransaksi(request) }) {
            is ApiResult.Success -> {
                if (result.data.success) {
                    ApiResult.Success(result.data)
                } else {
                    ApiResult.Error(
                        result.data.message.ifBlank { result.data.error ?: "Gagal membuat pesanan" }
                    )
                }
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun getHistoriTransaksi(page: Int): ApiResult<TransaksiPaginatorDto> =
        cachedCall(key = "anggota_histori_transaksi_$page") {
            when (val result = safeApiCall(json) { api.getHistoriTransaksi(page) }) {
                is ApiResult.Success -> {
                    val paginator = result.data.data
                    if (result.data.success && paginator != null) {
                        ApiResult.Success(paginator)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat riwayat transaksi" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun bayarHutang(jumlah: Double): ApiResult<BayarHutangResponse> {
        return when (val result = safeApiCall(json) { api.bayarHutang(BayarHutangRequest(jumlah = jumlah)) }) {
            is ApiResult.Success -> {
                if (result.data.success) {
                    ApiResult.Success(result.data)
                } else {
                    ApiResult.Error(
                        result.data.message.ifBlank { result.data.error ?: "Gagal mengirim pengajuan pembayaran hutang" }
                    )
                }
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun getHistoriBayarHutang(): ApiResult<List<HistoriBayarHutangDto>> =
        cachedCall(key = "anggota_histori_bayar_hutang") {
            when (val result = safeApiCall(json) { api.getHistoriBayarHutang() }) {
                is ApiResult.Success -> {
                    if (result.data.success) {
                        ApiResult.Success(result.data.data)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat riwayat bayar hutang" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun cekKelayakanTarikTunai(): ApiResult<KelayakanTarikTunaiDto> =
        cachedCall(key = "anggota_kelayakan_tarik_tunai") {
            when (val result = safeApiCall(json) { api.cekKelayakanTarikTunai() }) {
                is ApiResult.Success -> {
                    val dto = result.data.data
                    if (result.data.success && dto != null) {
                        ApiResult.Success(dto)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memeriksa kelayakan tarik tunai" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun setujuiMasterConsentShu(): ApiResult<MasterConsentResponse> {
        return when (val result = safeApiCall(json) { api.setujuiMasterConsentShu() }) {
            is ApiResult.Success -> {
                if (result.data.success) {
                    ApiResult.Success(result.data)
                } else {
                    ApiResult.Error(
                        result.data.message.ifBlank { result.data.error ?: "Gagal menyimpan Master Consent SHU" }
                    )
                }
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun ajukanTarikTunai(request: AjukanTarikTunaiRequest): ApiResult<AjukanTarikTunaiResponse> {
        return when (val result = safeApiCall(json) { api.ajukanTarikTunai(request) }) {
            is ApiResult.Success -> {
                if (result.data.success) {
                    ApiResult.Success(result.data)
                } else {
                    ApiResult.Error(
                        result.data.message.ifBlank { result.data.error ?: "Gagal mengajukan tarik tunai" }
                    )
                }
            }
            is ApiResult.Error -> result
        }
    }

    override suspend fun getRiwayatTarikTunai(): ApiResult<List<TarikTunaiItemDto>> =
        cachedCall(key = "anggota_riwayat_tarik_tunai") {
            when (val result = safeApiCall(json) { api.getRiwayatTarikTunai() }) {
                is ApiResult.Success -> {
                    if (result.data.success) {
                        ApiResult.Success(result.data.data)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat riwayat tarik tunai" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun getHistoriShu(): ApiResult<HistoriShuDataDto> =
        cachedCall(key = "anggota_histori_shu") {
            when (val result = safeApiCall(json) { api.getHistoriShu() }) {
                is ApiResult.Success -> {
                    val payload = result.data.data
                    if (result.data.success && payload != null) {
                        ApiResult.Success(payload)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat histori SHU" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }

    override suspend fun getKesehatanKeuangan(): ApiResult<KesehatanKeuanganDto> =
        cachedCall(key = "anggota_kesehatan_keuangan") {
            when (val result = safeApiCall(json) { api.getKesehatanKeuangan() }) {
                is ApiResult.Success -> {
                    val payload = result.data.data
                    if (result.data.success && payload != null) {
                        ApiResult.Success(payload)
                    } else {
                        ApiResult.Error(
                            result.data.message.ifBlank { result.data.error ?: "Gagal memuat kesehatan keuangan" }
                        )
                    }
                }
                is ApiResult.Error -> result
            }
        }
}

fun createAnggotaRepository(container: AppContainer): AnggotaRepository {
    return NetworkAnggotaRepository(
        api = container.createService<AnggotaApi>(),
        barangDao = container.database.barangDao(),
        json = container.json,
        sessionManager = container.sessionManager,
        anggotaDao = container.database.anggotaDao(),
        offlineCache = container.offlineCache,
    )
}
