package id.koperasipk.app.feature.admin.data

import id.koperasipk.app.core.common.ApiResult
import id.koperasipk.app.core.common.safeApiCall
import id.koperasipk.app.core.database.AnggotaDao
import id.koperasipk.app.core.database.BarangDao
import id.koperasipk.app.core.database.CachedAnggotaEntity
import id.koperasipk.app.core.database.CachedBarangEntity
import id.koperasipk.app.core.database.OfflineJsonCache
import kotlinx.serialization.json.Json

interface AdminRepository {
    suspend fun getDashboardStats(): ApiResult<AdminDashboardResponse>
    suspend fun getBarang(): ApiResult<List<AdminBarangDto>>
    suspend fun tambahBarang(request: TambahBarangRequest): ApiResult<String>
    suspend fun updateBarang(request: UpdateBarangRequest): ApiResult<String>
    suspend fun hapusBarang(barangId: Int): ApiResult<String>
    suspend fun restockBarang(request: RestockBarangRequest): ApiResult<StokMutationResponse>
    suspend fun bulkRestock(request: BulkRestockRequest): ApiResult<BulkRestockResponse>
    suspend fun getRiwayatRestock(): ApiResult<RiwayatRestockResponse>
    suspend fun mutasiStok(request: MutasiStokRequest): ApiResult<StokMutationResponse>
    suspend fun autoRefillDisplay(request: AutoRefillRequest): ApiResult<AutoRefillResponse>
    suspend fun writeOffExpired(request: WriteOffExpiredRequest): ApiResult<StokMutationResponse>
    suspend fun submitOpnameMassal(adjustments: List<OpnameAdjustmentRequest>): ApiResult<String>

    suspend fun getAnggota(): ApiResult<List<AdminAnggotaDto>>
    suspend fun getSettlementPreview(anggotaId: Int): ApiResult<SettlementPreviewDto>
    suspend fun prosesAnggotaKeluar(request: ProsesAnggotaKeluarRequest): ApiResult<String>
    suspend fun tambahUser(request: TambahUserRequest): ApiResult<String>
    suspend fun updateUser(request: UpdateUserRequest): ApiResult<String>
    suspend fun resetPasswordUser(userId: Int, passwordBaru: String): ApiResult<String>
    suspend fun hapusUser(userId: Int): ApiResult<String>

    suspend fun getSetoranKasir(): ApiResult<List<SetoranKasirItemDto>>
    suspend fun approveSetoranKasir(setoranId: Int, action: String): ApiResult<String>

    suspend fun getShuManagement(): ApiResult<ShuManagementDataDto>
    suspend fun prosesKonversiShu(request: ProsesKonversiShuRequest): ApiResult<String>
    suspend fun topupShu(namaAnggotaUsername: String, nominal: Double): ApiResult<String>
    suspend fun getShuDistribusi(tahun: String? = null, limit: Int? = 100): ApiResult<ShuDistribusiResponse>

    suspend fun getPkmAnalysis(days: Int, leadTimeDays: Int, search: String? = null): ApiResult<PkmAnalysisResponse>
    suspend fun updatePkm(barangId: Int, pkm: Int): ApiResult<String>
    suspend fun autoCalculatePkm(days: Int, leadTimeDays: Int): ApiResult<String>

    suspend fun getLaporanTransaksi(request: LaporanTransaksiRequest): ApiResult<LaporanTransaksiResponse>
    suspend fun getPengeluaran(tanggalAwal: String? = null, tanggalAkhir: String? = null, search: String? = null): ApiResult<PengeluaranListResponse>
    suspend fun tambahPengeluaran(request: TambahPengeluaranRequest): ApiResult<TambahPengeluaranResponse>
    suspend fun hapusPengeluaran(id: Int): ApiResult<String>
    suspend fun storeCashAdjustment(request: CashAdjustmentRequest): ApiResult<CashAdjustmentResponse>
    suspend fun getDataKasir(): ApiResult<List<KasirDropdownDto>>

    suspend fun getLaporanSelisihKasir(): ApiResult<LaporanSelisihDataDto>
    suspend fun getLaporanTarikTunai(): ApiResult<LaporanTarikTunaiResponse>

    suspend fun getDaftarJabatan(): ApiResult<JabatanListResponse>
    suspend fun assignJabatan(request: AssignJabatanRequest): ApiResult<String>
    suspend fun revokeJabatan(request: RevokeJabatanRequest): ApiResult<String>

    suspend fun listApiKeys(): ApiResult<ApiKeyListResponse>
    suspend fun createApiKey(request: CreateApiKeyRequest): ApiResult<CreateApiKeyResponse>
    suspend fun toggleApiKey(id: Int): ApiResult<ToggleApiKeyResponse>
    suspend fun deleteApiKey(id: Int): ApiResult<String>
    suspend fun testExternalGateway(endpointPath: String, apiKey: String): ApiResult<String>
}

class NetworkAdminRepository(
    private val api: AdminApi,
    private val json: Json,
    private val barangDao: BarangDao? = null,
    private val anggotaDao: AnggotaDao? = null,
    private val offlineCache: OfflineJsonCache? = null,
) : AdminRepository {

    private suspend inline fun <reified T> cachedCall(
        key: String,
        noinline fallbackBuilder: (suspend () -> T?)? = null,
        crossinline block: suspend () -> ApiResult<T>,
    ): ApiResult<T> {
        return if (offlineCache != null) {
            offlineCache.fetchWithFallback(
                key = key,
                fallbackBuilder = fallbackBuilder,
                networkCall = block,
            )
        } else {
            block()
        }
    }

    private suspend fun synthesizeDashboardFromLocalTables(): AdminDashboardResponse? {
        val barangList = runCatching { barangDao?.getAll().orEmpty() }.getOrDefault(emptyList())
        val anggotaList = runCatching { anggotaDao?.getAll().orEmpty() }.getOrDefault(emptyList())
        if (barangList.isEmpty() && anggotaList.isEmpty()) return null

        val dtoBarang = barangList.map { it.toDto() }
        val kritisItems = dtoBarang
            .filter { it.isTokoUnderPkm }
            .map {
                StokKritisItemDto(
                    barangId = it.barangId,
                    namaBarang = it.namaBarang,
                    stok = it.stok,
                    pkm = it.effectivePkm,
                    hargaModal = it.hargaModal,
                )
            }

        return AdminDashboardResponse(
            success = true,
            totalAnggota = anggotaList.size,
            totalHutangBeredar = anggotaList.sumOf { it.hutang },
            totalSaldoAnggota = anggotaList.sumOf { it.saldo },
            totalShuTersedia = anggotaList.sumOf { it.shu },
            totalAsetBarang = dtoBarang.sumOf { it.stok * it.hargaModal },
            stokKritisCount = kritisItems.size,
            stokKritisItems = kritisItems.take(20),
            expiredCount = dtoBarang.count { it.isAnyExpired },
            nearExpiryCount = dtoBarang.count { it.isAnyNearExpiry },
        )
    }

    override suspend fun getDashboardStats(): ApiResult<AdminDashboardResponse> =
        cachedCall(
            key = "admin_dashboard_stats",
            fallbackBuilder = { synthesizeDashboardFromLocalTables() },
        ) {
            safeApiCall(json) { api.getDashboardStats() }
        }

    override suspend fun getBarang(): ApiResult<List<AdminBarangDto>> {
        val result = safeApiCall(json) { api.getBarang().data }
        return when (result) {
            is ApiResult.Success -> {
                runCatching {
                    barangDao?.replaceAll(result.data.map { it.toCachedEntity() })
                }
                result
            }
            is ApiResult.Error -> {
                val cached = runCatching { barangDao?.getAll().orEmpty() }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    ApiResult.Success(cached.map { it.toDto() })
                } else {
                    result
                }
            }
        }
    }

    override suspend fun tambahBarang(request: TambahBarangRequest): ApiResult<String> =
        safeCheckedMessage { api.tambahBarang(request) }

    override suspend fun updateBarang(request: UpdateBarangRequest): ApiResult<String> =
        safeCheckedMessage { api.updateBarang(request) }

    override suspend fun hapusBarang(barangId: Int): ApiResult<String> =
        safeCheckedMessage { api.hapusBarang(HapusBarangRequest(barangId)) }

    override suspend fun restockBarang(request: RestockBarangRequest): ApiResult<StokMutationResponse> =
        safeChecked {
            val res = api.restockBarang(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal restock" })
            res
        }

    override suspend fun bulkRestock(request: BulkRestockRequest): ApiResult<BulkRestockResponse> =
        safeChecked {
            val res = api.bulkRestock(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal bulk restock" })
            res
        }

    override suspend fun getRiwayatRestock(): ApiResult<RiwayatRestockResponse> =
        cachedCall(key = "admin_riwayat_restock") {
            safeApiCall(json) { api.getRiwayatRestock() }
        }

    override suspend fun mutasiStok(request: MutasiStokRequest): ApiResult<StokMutationResponse> =
        safeChecked {
            val res = api.mutasiStok(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal mutasi stok" })
            res
        }

    override suspend fun autoRefillDisplay(request: AutoRefillRequest): ApiResult<AutoRefillResponse> =
        safeChecked {
            val res = api.autoRefillDisplay(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal refill rak" })
            res
        }

    override suspend fun writeOffExpired(request: WriteOffExpiredRequest): ApiResult<StokMutationResponse> =
        safeChecked {
            val res = api.writeOffExpired(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal write-off" })
            res
        }

    override suspend fun submitOpnameMassal(adjustments: List<OpnameAdjustmentRequest>): ApiResult<String> =
        safeCheckedMessage { api.submitOpnameMassal(OpnameMassalRequest(adjustments)) }

    override suspend fun getAnggota(): ApiResult<List<AdminAnggotaDto>> {
        val result = safeApiCall(json) { api.getAnggota().data }
        return when (result) {
            is ApiResult.Success -> {
                runCatching {
                    anggotaDao?.replaceAll(result.data.map { it.toCachedEntity() })
                }
                result
            }
            is ApiResult.Error -> {
                val cached = runCatching { anggotaDao?.getAll().orEmpty() }.getOrDefault(emptyList())
                if (cached.isNotEmpty()) {
                    ApiResult.Success(cached.map { it.toDto() })
                } else {
                    result
                }
            }
        }
    }

    override suspend fun tambahUser(request: TambahUserRequest): ApiResult<String> =
        safeCheckedMessage { api.tambahUser(request) }

    override suspend fun updateUser(request: UpdateUserRequest): ApiResult<String> =
        safeCheckedMessage { api.updateUser(request) }

    override suspend fun resetPasswordUser(userId: Int, passwordBaru: String): ApiResult<String> =
        safeCheckedMessage { api.resetPasswordUser(ResetPasswordUserRequest(userId, passwordBaru)) }

    override suspend fun hapusUser(userId: Int): ApiResult<String> =
        safeCheckedMessage { api.hapusUser(HapusUserRequest(userId)) }

    override suspend fun getSettlementPreview(anggotaId: Int): ApiResult<SettlementPreviewDto> =
        safeChecked {
            val res = api.getSettlementPreview(anggotaId)
            val data = res.data
            if (!res.success || data == null) {
                throw AdminFailureException(res.message.ifBlank { "Gagal menghitung hak anggota" })
            }
            data
        }

    override suspend fun prosesAnggotaKeluar(request: ProsesAnggotaKeluarRequest): ApiResult<String> =
        safeCheckedMessage { api.prosesAnggotaKeluar(request) }

    override suspend fun getSetoranKasir(): ApiResult<List<SetoranKasirItemDto>> =
        cachedCall(key = "admin_setoran_kasir") {
            safeApiCall(json) { api.getSetoranKasir().data }
        }

    override suspend fun approveSetoranKasir(setoranId: Int, action: String): ApiResult<String> =
        safeCheckedMessage { api.approveSetoranKasir(ApproveSetoranRequest(setoranId, action)) }

    override suspend fun getShuManagement(): ApiResult<ShuManagementDataDto> =
        cachedCall(
            key = "admin_shu_management",
            fallbackBuilder = {
                val anggotaCached = runCatching { anggotaDao?.getAll().orEmpty() }.getOrDefault(emptyList())
                if (anggotaCached.isEmpty()) {
                    null
                } else {
                    ShuManagementDataDto(
                        summary = ShuManagementSummaryDto(
                            totalShu = anggotaCached.sumOf { it.shu },
                            totalSaldo = anggotaCached.sumOf { it.saldo },
                            totalHutang = anggotaCached.sumOf { it.hutang },
                            totalAnggota = anggotaCached.size,
                        ),
                        anggota = anggotaCached.map {
                            ShuAnggotaDto(
                                anggotaId = it.anggotaId,
                                namaLengkap = it.namaLengkap.ifBlank { it.username },
                                saldo = it.saldo,
                                shu = it.shu,
                                hutang = it.hutang,
                            )
                        },
                    )
                }
            },
        ) {
            safeApiCall(json) { api.getShuManagement().data ?: ShuManagementDataDto() }
        }

    override suspend fun prosesKonversiShu(request: ProsesKonversiShuRequest): ApiResult<String> =
        safeCheckedMessage { api.prosesKonversiShu(request) }

    override suspend fun topupShu(namaAnggotaUsername: String, nominal: Double): ApiResult<String> =
        safeCheckedMessage { api.topupShu(TopupShuRequest(namaAnggotaUsername, nominal)) }

    override suspend fun getShuDistribusi(tahun: String?, limit: Int?): ApiResult<ShuDistribusiResponse> =
        cachedCall(key = "admin_shu_distribusi_${tahun ?: "all"}_${limit ?: 100}") {
            safeApiCall(json) { api.getShuDistribusi(tahun = tahun, limit = limit) }
        }

    override suspend fun getPkmAnalysis(days: Int, leadTimeDays: Int, search: String?): ApiResult<PkmAnalysisResponse> =
        cachedCall(
            key = "admin_pkm_${days}_${leadTimeDays}_${search.orEmpty()}",
            fallbackBuilder = {
                val cachedBarang = runCatching { barangDao?.getAll().orEmpty() }.getOrDefault(emptyList())
                if (cachedBarang.isEmpty()) {
                    null
                } else {
                    val q = search?.trim()?.lowercase().orEmpty()
                    val filtered = if (q.isEmpty()) cachedBarang else cachedBarang.filter { it.namaBarang.lowercase().contains(q) }
                    val items = filtered.map { b ->
                        val pkmVal = b.pkm.coerceAtLeast(1)
                        val recBuy = (pkmVal - b.stok).coerceAtLeast(0)
                        PkmItemDto(
                            barangId = b.barangId,
                            namaBarang = b.namaBarang,
                            stok = b.stok,
                            stokToko = b.stokToko,
                            stokGudang = b.stokGudang,
                            hargaModal = b.hargaModal,
                            hargaJual = b.hargaJual,
                            salesPeriodDays = days,
                            leadTimeDays = leadTimeDays,
                            recommendedPkm = pkmVal,
                            recommendedBuy = recBuy,
                            estimasiBiayaKulakan = recBuy * b.hargaModal,
                            pkm = pkmVal,
                            statusPkm = if (b.stokToko < pkmVal) "under_pkm" else "aman",
                        )
                    }
                    PkmAnalysisResponse(
                        success = true,
                        data = items,
                        summary = PkmSummaryDto(
                            totalBarang = items.size,
                            days = days,
                            leadTimeDays = leadTimeDays,
                            totalPkmUnits = items.sumOf { it.pkm },
                            avgPkm = if (items.isNotEmpty()) items.sumOf { it.pkm }.toDouble() / items.size else 0.0,
                            totalEstimatedBudget = items.sumOf { it.estimasiBiayaKulakan },
                            totalItemsToBuy = items.count { it.recommendedBuy > 0 },
                        ),
                    )
                }
            },
        ) {
            safeApiCall(json) { api.getPkmAnalysis(days = days, leadTimeDays = leadTimeDays, search = search) }
        }

    override suspend fun updatePkm(barangId: Int, pkm: Int): ApiResult<String> =
        safeCheckedMessage { api.updatePkm(UpdatePkmRequest(barangId, pkm)) }

    override suspend fun autoCalculatePkm(days: Int, leadTimeDays: Int): ApiResult<String> =
        safeCheckedMessage { api.autoCalculatePkm(AutoCalculatePkmRequest(days, leadTimeDays)) }

    override suspend fun getLaporanTransaksi(request: LaporanTransaksiRequest): ApiResult<LaporanTransaksiResponse> {
        val key = "admin_laporan_${request.tanggalAwal.orEmpty()}_${request.tanggalAkhir.orEmpty()}_${request.metodePembayaran.orEmpty()}_${request.kasirId.orEmpty()}_${request.pembeliType.orEmpty()}_${request.search.orEmpty()}_${request.page}_${request.perPage}"
        return cachedCall(
            key = key,
            fallbackBuilder = {
                offlineCache?.read("admin_laporan_latest", LaporanTransaksiResponse.serializer())
            },
        ) {
            val res = safeApiCall(json) { api.getLaporanTransaksi(request) }
            if (res is ApiResult.Success && request.page == 1 && request.search.isNullOrBlank()) {
                offlineCache?.save("admin_laporan_latest", LaporanTransaksiResponse.serializer(), res.data)
            }
            res
        }
    }

    override suspend fun getPengeluaran(tanggalAwal: String?, tanggalAkhir: String?, search: String?): ApiResult<PengeluaranListResponse> =
        cachedCall(key = "admin_pengeluaran_${tanggalAwal.orEmpty()}_${tanggalAkhir.orEmpty()}_${search.orEmpty()}") {
            safeApiCall(json) { api.getPengeluaran(tanggalAwal = tanggalAwal, tanggalAkhir = tanggalAkhir, search = search) }
        }

    override suspend fun tambahPengeluaran(request: TambahPengeluaranRequest): ApiResult<TambahPengeluaranResponse> =
        safeChecked {
            val res = api.tambahPengeluaran(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal menyimpan pengeluaran" })
            res
        }

    override suspend fun hapusPengeluaran(id: Int): ApiResult<String> =
        safeCheckedMessage { api.hapusPengeluaran(id) }

    override suspend fun storeCashAdjustment(request: CashAdjustmentRequest): ApiResult<CashAdjustmentResponse> =
        safeChecked {
            val res = api.storeCashAdjustment(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { res.error ?: "Gagal menyimpan penyesuaian kas" })
            res
        }

    override suspend fun getDataKasir(): ApiResult<List<KasirDropdownDto>> =
        cachedCall(key = "admin_data_kasir") {
            safeApiCall(json) { api.getDataKasir().data }
        }

    override suspend fun getLaporanSelisihKasir(): ApiResult<LaporanSelisihDataDto> =
        cachedCall(key = "admin_laporan_selisih") {
            safeApiCall(json) { api.getLaporanSelisihKasir().data ?: LaporanSelisihDataDto() }
        }

    override suspend fun getLaporanTarikTunai(): ApiResult<LaporanTarikTunaiResponse> =
        cachedCall(key = "admin_laporan_tarik_tunai") {
            safeApiCall(json) { api.getLaporanTarikTunai() }
        }

    override suspend fun getDaftarJabatan(): ApiResult<JabatanListResponse> =
        cachedCall(key = "admin_daftar_jabatan") {
            safeApiCall(json) { api.getDaftarJabatan() }
        }

    override suspend fun assignJabatan(request: AssignJabatanRequest): ApiResult<String> =
        safeCheckedMessage { api.assignJabatan(request) }

    override suspend fun revokeJabatan(request: RevokeJabatanRequest): ApiResult<String> =
        safeCheckedMessage { api.revokeJabatan(request) }

    override suspend fun listApiKeys(): ApiResult<ApiKeyListResponse> =
        cachedCall(key = "admin_api_keys") {
            safeApiCall(json) { api.listApiKeys() }
        }

    override suspend fun createApiKey(request: CreateApiKeyRequest): ApiResult<CreateApiKeyResponse> =
        safeChecked {
            val res = api.createApiKey(request)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { "Gagal membuat API Key" })
            res
        }

    override suspend fun toggleApiKey(id: Int): ApiResult<ToggleApiKeyResponse> =
        safeChecked {
            val res = api.toggleApiKey(id)
            if (!res.success) throw AdminFailureException(res.message.ifBlank { "Gagal mengubah status API Key" })
            res
        }

    override suspend fun deleteApiKey(id: Int): ApiResult<String> =
        safeCheckedMessage { api.deleteApiKey(id) }

    override suspend fun testExternalGateway(endpointPath: String, apiKey: String): ApiResult<String> =
        safeApiCall(json) {
            val relativePath = endpointPath.removePrefix("/laravel/api/").removePrefix("/")
            val raw = api.testExternalGateway(relativePath, apiKey).string()
            try {
                val parsed = json.parseToJsonElement(raw)
                prettyJson.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), parsed)
            } catch (_: Exception) {
                raw
            }
        }

    private suspend fun safeCheckedMessage(block: suspend () -> AdminMessageResponse): ApiResult<String> {
        return when (val result = safeApiCall(json, block)) {
            is ApiResult.Success -> {
                val res = result.data
                if (res.success) {
                    ApiResult.Success(res.resolvedMessage.ifBlank { "Berhasil" })
                } else {
                    ApiResult.Error(res.resolvedMessage.ifBlank { "Operasi gagal diproses server" })
                }
            }
            is ApiResult.Error -> result
        }
    }

    private suspend fun <T> safeChecked(block: suspend () -> T): ApiResult<T> =
        safeApiCall(json, block)

    private class AdminFailureException(message: String) : Exception(message)

    companion object {
        private val prettyJson = Json { prettyPrint = true }
    }
}

private fun AdminBarangDto.toCachedEntity(): CachedBarangEntity =
    CachedBarangEntity(
        barangId = barangId,
        namaBarang = namaBarang,
        gambar = gambar,
        stok = stok,
        stokToko = effectiveStokToko,
        stokGudang = effectiveStokGudang,
        hargaJual = hargaJual,
        hargaModal = hargaModal,
        pkm = effectivePkm,
        tglKadaluarsaToko = tglKadaluarsaToko,
        tglKadaluarsaGudang = tglKadaluarsaGudang,
        statusKadaluarsaToko = statusKadaluarsaToko,
        statusKadaluarsaGudang = statusKadaluarsaGudang,
    )

private fun CachedBarangEntity.toDto(): AdminBarangDto =
    AdminBarangDto(
        barangId = barangId,
        namaBarang = namaBarang,
        gambar = gambar,
        stok = stok,
        stokToko = stokToko,
        stokGudang = stokGudang,
        pkm = pkm,
        hargaModal = hargaModal,
        hargaJual = hargaJual,
        keuntungan = hargaJual - hargaModal,
        tglKadaluarsaToko = tglKadaluarsaToko,
        tglKadaluarsaGudang = tglKadaluarsaGudang,
        statusKadaluarsaToko = statusKadaluarsaToko,
        statusKadaluarsaGudang = statusKadaluarsaGudang,
    )

private fun AdminAnggotaDto.toCachedEntity(): CachedAnggotaEntity =
    CachedAnggotaEntity(
        userId = userId,
        anggotaId = anggotaId,
        username = username,
        namaLengkap = namaLengkap.orEmpty(),
        role = role,
        saldo = saldo,
        hutang = hutang,
        shu = shu,
    )

private fun CachedAnggotaEntity.toDto(): AdminAnggotaDto =
    AdminAnggotaDto(
        userId = userId,
        anggotaId = anggotaId,
        username = username,
        namaLengkap = namaLengkap.orEmpty(),
        role = role,
        saldo = saldo,
        hutang = hutang,
        shu = shu,
    )
