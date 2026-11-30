package model

// ─── Setoran Kasir Admin ─────────────────────────────────────────────────────

type SetoranKasirUserDTO struct {
	NamaLengkap *string `json:"nama_lengkap,omitempty"`
	Username    string  `json:"username"`
}

type SetoranKasirItemDTO struct {
	ID        int                  `json:"id"`
	SetoranID int                  `json:"setoran_id"`
	Nominal   float64              `json:"nominal"`
	NamaKasir *string              `json:"nama_kasir,omitempty"`
	Kasir     *SetoranKasirUserDTO `json:"kasir,omitempty"`
	Tanggal   *string              `json:"tanggal,omitempty"`
	CreatedAt *string              `json:"created_at,omitempty"`
	Status    string               `json:"status"`
}

type SetoranKasirListResponse struct {
	Success bool                  `json:"success"`
	Data    []SetoranKasirItemDTO `json:"data"`
}

type ApproveSetoranRequest struct {
	SetoranID int    `json:"setoran_id" binding:"required"`
	Action    string `json:"action"`
}

// ─── SHU Management, Topup, Konversi, Distribusi ─────────────────────────────

type ShuManagementSummaryDTO struct {
	TotalShu            float64 `json:"total_shu"`
	TotalSaldo          float64 `json:"total_saldo"`
	TotalHutang         float64 `json:"total_hutang"`
	TotalAnggota        int     `json:"total_anggota"`
	AnggotaConsentCount int     `json:"anggota_consent_count"`
	ConsentPercentage   float64 `json:"consent_percentage"`
}

type ShuAnggotaDTO struct {
	AnggotaID        int     `json:"anggota_id"`
	NamaLengkap      string  `json:"nama_lengkap"`
	Saldo            float64 `json:"saldo"`
	Shu              float64 `json:"shu"`
	Hutang           float64 `json:"hutang"`
	HasMasterConsent bool    `json:"has_master_consent"`
	MasterConsentAt  *string `json:"master_consent_at"`
}

type KonversiShuDTO struct {
	KonversiID   int     `json:"konversi_id"`
	AnggotaID    *int    `json:"anggota_id"`
	NamaAnggota  string  `json:"nama_anggota"`
	AdminName    string  `json:"admin_name"`
	Nominal      float64 `json:"nominal"`
	TipeKonversi string  `json:"tipe_konversi"`
	Keterangan   *string `json:"keterangan"`
	CreatedAt    *string `json:"created_at"`
}

type PendingShuReconciliationDTO struct {
	TransaksiID      int     `json:"transaksi_id"`
	AnggotaID        int     `json:"anggota_id"`
	NamaAnggota      string  `json:"nama_anggota"`
	TotalHarga       float64 `json:"total_harga"`
	TotalKeuntungan  float64 `json:"total_keuntungan"`
	MetodePembayaran string  `json:"metode_pembayaran"`
	ItemsSummary     string  `json:"items_summary"`
	CreatedAt        *string `json:"created_at"`
	SaldoShu         float64 `json:"saldo_shu"`
	Hutang           float64 `json:"hutang"`
	SurplusShu       float64 `json:"surplus_shu"`
	KekuranganShu    float64 `json:"kekurangan_shu"`
	CanReconcile     bool    `json:"can_reconcile"`
}

type ShuManagementDataDTO struct {
	Summary             ShuManagementSummaryDTO       `json:"summary"`
	Anggota             []ShuAnggotaDTO               `json:"anggota"`
	RiwayatKonversi     []KonversiShuDTO              `json:"riwayat_konversi"`
	PendingReconcilable []PendingShuReconciliationDTO `json:"pending_reconcilable"`
}

type ShuManagementResponse struct {
	Success bool                  `json:"success"`
	Data    *ShuManagementDataDTO `json:"data,omitempty"`
}

type TopupShuRequest struct {
	NamaAnggota string  `json:"nama_anggota" binding:"required"`
	Nominal     float64 `json:"nominal" binding:"required,gt=0"`
}

type ProsesKonversiShuRequest struct {
	Mode        string   `json:"mode" binding:"required"`
	AnggotaID   *int     `json:"anggota_id,omitempty"`
	TransaksiID *int     `json:"transaksi_id,omitempty"`
	Nominal     *float64 `json:"nominal,omitempty"`
	Persentase  *float64 `json:"persentase,omitempty"`
	Keterangan  *string  `json:"keterangan,omitempty"`
}

type ShuDistribusiItemDTO struct {
	ShuID        int     `json:"shu_id"`
	AnggotaID    int     `json:"anggota_id"`
	Tahun        string  `json:"tahun"`
	NamaAnggota  string  `json:"nama_anggota"`
	Shu60Percent float64 `json:"shu_60_percent"`
	Shu10Percent float64 `json:"shu_10_percent"`
	Shu30Percent float64 `json:"shu_30_percent"`
	TotalShu     float64 `json:"total_shu"`
	CreatedAt    *string `json:"created_at"`
}

type ShuDistribusiSummaryDTO struct {
	TotalShu60      float64 `json:"totalShu60"`
	TotalShu10      float64 `json:"totalShu10"`
	TotalShu30      float64 `json:"totalShu30"`
	TotalAllShu     float64 `json:"totalAllShu"`
	TotalDistribusi int     `json:"totalDistribusi"`
	TahunAktif      string  `json:"tahunAktif"`
}

type ShuDistribusiResponse struct {
	Success bool                     `json:"success"`
	Data    []ShuDistribusiItemDTO   `json:"data"`
	Summary *ShuDistribusiSummaryDTO `json:"summary,omitempty"`
}

// ─── Laporan Transaksi, Pengeluaran & Cash Adjustments ───────────────────────

type LaporanTransaksiRequest struct {
	TanggalAwal      *string    `json:"tanggal_awal,omitempty"`
	TanggalAkhir     *string    `json:"tanggal_akhir,omitempty"`
	MetodePembayaran *string    `json:"metode_pembayaran,omitempty"`
	KasirID          FlexString `json:"kasir_id,omitempty"`
	PembeliType      *string    `json:"pembeli_type,omitempty"`
	Search           *string    `json:"search,omitempty"`
	Page             int        `json:"page"`
	PerPage          FlexString `json:"per_page"`
}

type AnalisisKesehatanDTO struct {
	TotalAnggotaTerdaftar     int     `json:"total_anggota_terdaftar"`
	JumlahAnggotaAktif        int     `json:"jumlah_anggota_aktif"`
	RasioPartisipasiPersen    float64 `json:"rasio_partisipasi_persen"`
	KasLikuidMasuk            float64 `json:"kas_likuid_masuk"`
	TotalPiutangBerjalan      float64 `json:"total_piutang_berjalan"`
	RasioPiutangOmsetPersen   float64 `json:"rasio_piutang_omset_persen"`
	CashCoverageRatioPersen   float64 `json:"cash_coverage_ratio_persen"`
	GrossProfitMarginPersen   float64 `json:"gross_profit_margin_persen"`
	NetProfitMarginPersen     float64 `json:"net_profit_margin_persen"`
	OperatingExpenseRatioPct  float64 `json:"operating_expense_ratio_persen"`
	SkorKesehatan             int     `json:"skor_kesehatan"`
	StatusKesehatan           string  `json:"status_kesehatan"`
	BadgeColor                string  `json:"badge_color"`
	KesimpulanEvaluasi        string  `json:"kesimpulan_evaluasi"`
}

type LaporanSummaryDTO struct {
	TotalTransaksi           int                   `json:"total_transaksi"`
	TotalPendapatan          float64               `json:"total_pendapatan"`
	TotalKeuntungan          float64               `json:"total_keuntungan"`
	TotalLabaKotor           float64               `json:"total_laba_kotor"`
	TotalHpp                 float64               `json:"total_hpp"`
	TotalBebanOperasional    float64               `json:"total_beban_operasional"`
	TotalLabaBersih          float64               `json:"total_laba_bersih"`
	TotalPembelianInventory  float64               `json:"total_pembelian_inventory"`
	HistoricalCashAdjustment float64               `json:"historical_cash_adjustment"`
	EstimatedInventoryValue  float64               `json:"estimated_inventory_value"`
	NetCashFlow              float64               `json:"net_cash_flow"`
	ShuAnggota60             float64               `json:"shu_anggota_60"`
	ShuCadangan30            float64               `json:"shu_cadangan_30"`
	ShuPengurus10            float64               `json:"shu_pengurus_10"`
	TotalHutang              float64               `json:"total_hutang"`
	TotalCash                float64               `json:"total_cash"`
	TotalEwallet             float64               `json:"total_ewallet"`
	TotalQr                    float64               `json:"total_qr"`
	TotalTransfer              float64               `json:"total_transfer"`
	TotalPotongTarikTunai      float64               `json:"total_potong_tarik_tunai"`
	PelunasanHutangMasuk       float64               `json:"pelunasan_hutang_masuk"`
	TarikTunaiKeluar           float64               `json:"tarik_tunai_keluar"`
	OmsetAnggota               float64               `json:"omset_anggota"`
	OmsetUmum                  float64               `json:"omset_umum"`
	AvgTransaksi               float64               `json:"avg_transaksi"`
	TotalSaldoAnggota          float64               `json:"total_saldo_anggota"`
	TotalShuAnggota            float64               `json:"total_shu_anggota"`
	TotalPiutangBeredar        float64               `json:"total_piutang_beredar"`
	JaminanPerAnggota          float64               `json:"jaminan_per_anggota"`
	PiutangTanpaJaminan        float64               `json:"piutang_tanpa_jaminan"`
	TransaksiPendingCount      int                   `json:"transaksi_pending_count"`
	TransaksiPendingNominal    float64               `json:"transaksi_pending_nominal"`
	RasioEksposurPiutangPersen float64               `json:"rasio_eksposur_piutang_persen"`
	AnalisisKesehatan          *AnalisisKesehatanDTO `json:"analisis_kesehatan,omitempty"`
}

type LaporanTransaksiDetailDTO struct {
	DetailID         int     `json:"detail_id"`
	BarangID         int     `json:"barang_id"`
	NamaBarang       string  `json:"nama_barang"`
	Jumlah           int     `json:"jumlah"`
	HargaSatuan      float64 `json:"harga_satuan"`
	HargaBeliSaatIni float64 `json:"harga_beli_saat_ini"`
	Subtotal         float64 `json:"subtotal"`
	Keuntungan       float64 `json:"keuntungan"`
}

type LaporanTransaksiItemDTO struct {
	TransaksiID      int                         `json:"transaksi_id"`
	CreatedAt        *string                     `json:"created_at"`
	AnggotaID        *int                        `json:"anggota_id"`
	NamaAnggota      string                      `json:"nama_anggota"`
	KasirID          *int                        `json:"kasir_id"`
	KasirUsername    *string                     `json:"kasir_username"`
	MetodePembayaran string                      `json:"metode_pembayaran"`
	TotalHarga       float64                     `json:"total_harga"`
	TotalKeuntungan  float64                     `json:"total_keuntungan"`
	ModalHpp         float64                     `json:"modal_hpp"`
	Status           string                      `json:"status"`
	ItemsCount       int                         `json:"items_count"`
	Details          []LaporanTransaksiDetailDTO `json:"details"`
}

type RekapAnggotaShuDTO struct {
	AnggotaID           int     `json:"anggota_id"`
	NamaLengkap         string  `json:"nama_lengkap"`
	FrekuensiBelanja    int     `json:"frekuensi_belanja"`
	TotalBelanja        float64 `json:"total_belanja"`
	TotalLunas          float64 `json:"total_lunas"`
	TotalHutang         float64 `json:"total_hutang"`
	SaldoHutangKoperasi float64 `json:"saldo_hutang_koperasi"`
	PorsiPersen         float64 `json:"porsi_persen"`
	HakShu              float64 `json:"hak_shu"`
}

type RekapBulananDTO struct {
	PeriodeBulan   string  `json:"periode_bulan"`
	TotalTransaksi int     `json:"total_transaksi"`
	OmsetBulan     float64 `json:"omset_bulan"`
	MarginBulan    float64 `json:"margin_bulan"`
	PiutangBulan   float64 `json:"piutang_bulan"`
}

type RekapBarangDTO struct {
	BarangID      int     `json:"barang_id"`
	NamaBarang    string  `json:"nama_barang"`
	QtyTerjual    int     `json:"qty_terjual"`
	Revenue       float64 `json:"revenue"`
	HistoricalHpp float64 `json:"historical_hpp"`
	GrossProfit   float64 `json:"gross_profit"`
}

type PaginationMetaDTO struct {
	CurrentPage int `json:"current_page"`
	LastPage    int `json:"last_page"`
	Total       int `json:"total"`
	PerPage     int `json:"per_page"`
}

type BreakdownPembayaranDTO struct {
	Cash     float64 `json:"cash"`
	Ewallet  float64 `json:"ewallet"`
	Hutang   float64 `json:"hutang"`
	Qr       float64 `json:"qr"`
	Transfer float64 `json:"transfer"`
}

type BreakdownKasirDTO struct {
	KasirID        *int    `json:"kasir_id"`
	KasirUsername  string  `json:"kasir_username"`
	TotalTransaksi int     `json:"total_transaksi"`
	TotalOmset     float64 `json:"total_omset"`
	TotalLaba      float64 `json:"total_laba"`
}

type TransaksiHarianDTO struct {
	Tanggal         string  `json:"tanggal"`
	JumlahTransaksi int     `json:"jumlah_transaksi"`
	TotalPendapatan float64 `json:"total_pendapatan"`
	TotalKeuntungan float64 `json:"total_keuntungan"`
}

type KasirDropdownDTO struct {
	UserID      int     `json:"user_id"`
	Username    string  `json:"username"`
	NamaLengkap *string `json:"nama_lengkap,omitempty"`
}

type DataKasirResponse struct {
	Success bool               `json:"success"`
	Data    []KasirDropdownDTO `json:"data"`
}

type PeriodeDTO struct {
	TanggalAwal  *string `json:"tanggal_awal"`
	TanggalAkhir *string `json:"tanggal_akhir"`
}

type PengeluaranDTO struct {
	PengeluaranID   int     `json:"pengeluaran_id"`
	NamaPengeluaran string  `json:"nama_pengeluaran"`
	Nominal         float64 `json:"nominal"`
	Kategori        *string `json:"kategori"`
	Tanggal         string  `json:"tanggal"`
	Keterangan      *string `json:"keterangan"`
	CreatedBy       *int    `json:"created_by"`
	CreatedAt       *string `json:"created_at"`
}

type PengeluaranListResponse struct {
	Success          bool             `json:"success"`
	TotalPengeluaran float64          `json:"total_pengeluaran"`
	Data             []PengeluaranDTO `json:"data"`
}

type TambahPengeluaranRequest struct {
	NamaPengeluaran string  `json:"nama_pengeluaran" binding:"required"`
	Nominal         float64 `json:"nominal" binding:"required,gt=0"`
	Tanggal         *string `json:"tanggal,omitempty"`
	Kategori        *string `json:"kategori,omitempty"`
	Keterangan      *string `json:"keterangan,omitempty"`
}

type TambahPengeluaranResponse struct {
	Success bool            `json:"success"`
	Message string          `json:"message"`
	Error   *string         `json:"error,omitempty"`
	Data    *PengeluaranDTO `json:"data,omitempty"`
}

type SimpleUsernameDTO struct {
	UserID   int    `json:"user_id"`
	Username string `json:"username"`
}

type CashAdjustmentDTO struct {
	AdjustmentID   int                `json:"adjustment_id"`
	AdjustmentDate string             `json:"adjustment_date"`
	Type           string             `json:"type"`
	Amount         float64            `json:"amount"`
	Direction      string             `json:"direction"`
	Source         string             `json:"source"`
	Reason         string             `json:"reason"`
	Reference      *string            `json:"reference"`
	Status         string             `json:"status"`
	CreatedAt      *string            `json:"created_at"`
	Creator        *SimpleUsernameDTO `json:"creator,omitempty"`
	Approver       *SimpleUsernameDTO `json:"approver,omitempty"`
}

type CashAdjustmentListResponse struct {
	Success bool                `json:"success"`
	Data    []CashAdjustmentDTO `json:"data"`
}

type CashAdjustmentRequest struct {
	AdjustmentDate string  `json:"adjustment_date" binding:"required"`
	Type           string  `json:"type" binding:"required"`
	Amount         float64 `json:"amount" binding:"required,gt=0"`
	Direction      string  `json:"direction" binding:"required"`
	Source         string  `json:"source" binding:"required"`
	Reason         string  `json:"reason" binding:"required,min=3"`
	Reference      *string `json:"reference,omitempty"`
}

type CashAdjustmentResponse struct {
	Success bool               `json:"success"`
	Message string             `json:"message"`
	Error   *string            `json:"error,omitempty"`
	Data    *CashAdjustmentDTO `json:"data,omitempty"`
}

type LaporanTransaksiResponse struct {
	Success                bool                      `json:"success"`
	Summary                *LaporanSummaryDTO        `json:"summary,omitempty"`
	Data                   []LaporanTransaksiItemDTO `json:"data"`
	RekapAnggota           []RekapAnggotaShuDTO      `json:"rekap_anggota"`
	RekapBulanan           []RekapBulananDTO         `json:"rekap_bulanan"`
	RekapBarang            []RekapBarangDTO          `json:"rekap_barang"`
	AnalisisKesehatan      *AnalisisKesehatanDTO     `json:"analisis_kesehatan,omitempty"`
	PengeluaranOperasional []PengeluaranDTO          `json:"pengeluaran_operasional"`
	CashAdjustments        []CashAdjustmentDTO       `json:"cash_adjustments"`
	Pagination             *PaginationMetaDTO        `json:"pagination,omitempty"`
	BreakdownPembayaran    *BreakdownPembayaranDTO   `json:"breakdown_pembayaran,omitempty"`
	BreakdownKasir         []BreakdownKasirDTO       `json:"breakdown_kasir"`
	TransaksiHarian        []TransaksiHarianDTO      `json:"transaksi_harian"`
	DaftarKasir            []KasirDropdownDTO        `json:"daftar_kasir"`
	Periode                *PeriodeDTO               `json:"periode,omitempty"`
}

// ─── Laporan Selisih Kasir & Tarik Tunai ─────────────────────────────────────

type RekapSelisihKasirDTO struct {
	KasirID                 int     `json:"kasir_id"`
	KasirName               string  `json:"kasir_name"`
	TotalShiftSelesai       int     `json:"total_shift_selesai"`
	TotalShiftAdaSelisih    int     `json:"total_shift_ada_selisih"`
	TotalMinusBarangNominal float64 `json:"total_minus_barang_nominal"`
	TotalMinusKasNominal    float64 `json:"total_minus_kas_nominal"`
	TotalAkumulasiKerugian  float64 `json:"total_akumulasi_kerugian"`
}

type DiscrepantItemDTO struct {
	NamaBarang     string  `json:"nama_barang"`
	Selisih        int     `json:"selisih"`
	HargaJual      float64 `json:"harga_jual"`
	SelisihNominal float64 `json:"selisih_nominal"`
}

type RiwayatSelisihShiftDTO struct {
	SerahID                 int                 `json:"serah_id"`
	KasirFromName           string              `json:"kasir_from_name"`
	KasirToName             string              `json:"kasir_to_name"`
	CreatedAt               *string             `json:"created_at"`
	UangFisik               float64             `json:"uang_fisik"`
	SaldoKasSistem          float64             `json:"saldo_kas_sistem"`
	SelisihKas              float64             `json:"selisih_kas"`
	TotalMinusBarangNominal float64             `json:"total_minus_barang_nominal"`
	TotalKerugianShift      float64             `json:"total_kerugian_shift"`
	Catatan                 *string             `json:"catatan"`
	DiscrepantItems         []DiscrepantItemDTO `json:"discrepant_items"`
}

type LaporanSelisihDataDTO struct {
	RekapPerKasir  []RekapSelisihKasirDTO   `json:"rekap_per_kasir"`
	RiwayatSelisih []RiwayatSelisihShiftDTO `json:"riwayat_selisih"`
}

type LaporanSelisihKasirResponse struct {
	Success bool                   `json:"success"`
	Data    *LaporanSelisihDataDTO `json:"data,omitempty"`
}

type TarikTunaiReportItemDTO struct {
	TarikID        int     `json:"tarik_id"`
	NamaAnggota    string  `json:"nama_anggota"`
	KasirName      string  `json:"kasir_name"`
	Nominal        float64 `json:"nominal"`
	SumberDana     string  `json:"sumber_dana"`
	TransaksiID    *int    `json:"transaksi_id,omitempty"`
	BelanjaNominal float64 `json:"belanja_nominal"`
	PersetujuanShu bool    `json:"persetujuan_shu"`
	Keterangan     *string `json:"keterangan,omitempty"`
	CreatedAt      *string `json:"created_at,omitempty"`
}

type TarikTunaiReportSummaryDTO struct {
	TotalPenarikanCount  int     `json:"total_penarikan_count"`
	TotalNominalKeluar   float64 `json:"total_nominal_keluar"`
	TotalSalesKontribusi float64 `json:"total_sales_kontribusi"`
	RasioSalesToTarik    float64 `json:"rasio_sales_to_tarik"`
}

type LaporanTarikTunaiResponse struct {
	Success bool                        `json:"success"`
	Data    []TarikTunaiReportItemDTO   `json:"data"`
	Summary *TarikTunaiReportSummaryDTO `json:"summary,omitempty"`
}
