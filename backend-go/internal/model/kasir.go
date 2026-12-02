package model

// Generic response untuk kasir
type KasirDataResponse[T any] struct {
	Success bool    `json:"success"`
	Message string  `json:"message"`
	Error   *string `json:"error,omitempty"`
	Data    T       `json:"data,omitempty"`
}

type LaravelPaginatorDTO[T any] struct {
	CurrentPage int `json:"current_page"`
	LastPage    int `json:"last_page"`
	Total       int `json:"total"`
	PerPage     int `json:"per_page"`
	Data        []T `json:"data"`
}

// ─── Opname & Shift DTOs ─────────────────────────────────────────────────────

type PendingCashOrdersDTO struct {
	Count             int     `json:"count"`
	Nominal           float64 `json:"nominal"`
	TotalPendingCount int     `json:"total_pending_count"`
}

type OpnameSummaryDTO struct {
	TotalBarang              int     `json:"totalBarang"`
	BarangSesuai             int     `json:"barangSesuai"`
	BarangSelisih            int     `json:"barangSelisih"`
	TotalSelisihQty          int     `json:"totalSelisihQty"`
	TotalSelisihNominal      float64 `json:"totalSelisihNominal"`
	TotalMinusNominal        float64 `json:"totalMinusNominal"`
	PendingCashOrdersCount   int     `json:"pendingCashOrdersCount"`
	PendingCashOrdersNominal float64 `json:"pendingCashOrdersNominal"`
}

type OpnameItemDTO struct {
	BarangID       int      `json:"barang_id"`
	NamaBarang     string   `json:"nama_barang"`
	HargaJual      float64  `json:"harga_jual"`
	Harga          *float64 `json:"harga,omitempty"`
	StokAktual     int      `json:"stok_aktual"`
	StokInput      int      `json:"stok_input"`
	Selisih        int      `json:"selisih"`
	SelisihNominal float64  `json:"selisih_nominal"`
	Status         string   `json:"status"`
	AuditReason    *string  `json:"audit_reason,omitempty"`
	RiskBadge      *string  `json:"risk_badge,omitempty"`
}

type HasilOpnameDTO struct {
	Summary           *OpnameSummaryDTO     `json:"summary,omitempty"`
	PendingCashOrders *PendingCashOrdersDTO `json:"pending_cash_orders,omitempty"`
	SaldoKasSistem    float64               `json:"saldo_kas_sistem"`
	UangFisik         float64               `json:"uang_fisik"`
	SelisihKas        *float64              `json:"selisih_kas,omitempty"`
	Catatan           *string               `json:"catatan,omitempty"`
	Items             []OpnameItemDTO       `json:"items"`
	Type              *string               `json:"type,omitempty"`
	Timestamp         *string               `json:"timestamp,omitempty"`
}

// ─── Dashboard ───────────────────────────────────────────────────────────────

type ActiveShiftDetailDTO struct {
	SerahID           int             `json:"serah_id"`
	KasirFromName     string          `json:"kasir_from_name"`
	KasirFromUsername string          `json:"kasir_from_username"`
	KasirToName       string          `json:"kasir_to_name"`
	KasirToUsername   string          `json:"kasir_to_username"`
	HasilOpname       *HasilOpnameDTO `json:"hasil_opname,omitempty"`
	CreatedAt         *string         `json:"created_at,omitempty"`
}

type ActiveShiftInfoDTO struct {
	LatestIncoming     *ActiveShiftDetailDTO `json:"latest_incoming"`
	HasPendingOutgoing bool                  `json:"has_pending_outgoing"`
}

type TransaksiTerbaruDTO struct {
	ID               int     `json:"id"`
	TransaksiID      int     `json:"transaksi_id"`
	CreatedAt        *string `json:"created_at,omitempty"`
	TotalHarga       float64 `json:"total_harga"`
	MetodePembayaran string  `json:"metode_pembayaran"`
	Status           string  `json:"status"`
	NamaAnggota      *string `json:"nama_anggota,omitempty"`
}

type DashboardKasirDTO struct {
	TotalPendapatanHariIni  float64               `json:"total_pendapatan_hari_ini"`
	TotalTransaksiHariIni   int                   `json:"total_transaksi_hari_ini"`
	TotalItemTerjualHariIni int                   `json:"total_item_terjual_hari_ini"`
	TotalTransaksiDilayani  int                   `json:"total_transaksi_dilayani"`
	SaldoKas                float64               `json:"saldo_kas"`
	Shu                     float64               `json:"shu"`
	ShuBulanIni             float64               `json:"shu_bulan_ini"`
	PendingSerahTerima      int                   `json:"pending_serah_terima"`
	PendingPesanan          int                   `json:"pending_pesanan"`
	PendingHutang           int                   `json:"pending_hutang"`
	TransaksiTerbaru        []TransaksiTerbaruDTO `json:"transaksi_terbaru"`
	ActiveShift             *ActiveShiftDetailDTO `json:"active_shift"`
}

// ─── Barang & Anggota Kasir ──────────────────────────────────────────────────

type BarangKasirDTO struct {
	BarangID  int      `json:"barang_id"`
	Nama      string   `json:"nama_barang"`
	Gambar    *string  `json:"gambar,omitempty"`
	HargaJual float64  `json:"harga_jual"`
	Harga     *float64 `json:"harga,omitempty"`
	Stok      int      `json:"stok"`
	Satuan    *string  `json:"satuan,omitempty"`
}

type AnggotaKasirDTO struct {
	AnggotaID       int     `json:"anggota_id"`
	UserID          int     `json:"user_id"`
	NamaLengkap     string  `json:"nama_lengkap"`
	Nama            *string `json:"nama,omitempty"`
	Username        string  `json:"username"`
	Email           *string `json:"email,omitempty"`
	Saldo           float64 `json:"saldo"`
	Hutang          float64 `json:"hutang"`
	Shu             float64 `json:"shu"`
	SimpananPokok   float64 `json:"simpanan_pokok"`
	AllowanceHutang float64 `json:"allowance_hutang"`
	LimitHutang     float64 `json:"limit_hutang"`
	SisaLimitHutang float64 `json:"sisa_limit_hutang"`
}

type CariProfilAnggotaResponse struct {
	Success bool             `json:"success"`
	Message string           `json:"message"`
	Profil  *AnggotaKasirDTO `json:"profil,omitempty"`
}

// ─── Transaksi POS / Checkout ────────────────────────────────────────────────

type CheckoutItemRequest struct {
	BarangID    int      `json:"barang_id" binding:"required"`
	Jumlah      int      `json:"jumlah" binding:"required,min=1"`
	HargaSatuan *float64 `json:"harga_satuan,omitempty"`
}

type BuatTransaksiRequest struct {
	Items              []CheckoutItemRequest `json:"items" binding:"required,min=1"`
	AnggotaID          *int                  `json:"anggota_id,omitempty"`
	MetodePembayaran   string                `json:"metode_pembayaran" binding:"required"`
	Total              *float64              `json:"total,omitempty"`
	SertakanTarikTunai *bool                 `json:"sertakan_tarik_tunai,omitempty"`
	TarikTunaiNominal  *float64              `json:"tarik_tunai_nominal,omitempty"`
	TarikTunaiSumber   *string               `json:"tarik_tunai_sumber,omitempty"`
	PersetujuanShu     *bool                 `json:"persetujuan_shu,omitempty"`
}

type PosTarikTunaiResultDTO struct {
	TarikID              int     `json:"tarik_id"`
	KodePenarikan        string  `json:"kode_penarikan"`
	NominalTarik         float64 `json:"nominal_tarik"`
	PotongBelanja        float64 `json:"potong_belanja"`
	UangBersihDiserahkan float64 `json:"uang_bersih_diserahkan"`
	SumberDana           string  `json:"sumber_dana"`
	SisaShu              float64 `json:"sisa_shu"`
	SisaSaldo            float64 `json:"sisa_saldo"`
}

type BuatTransaksiResponse struct {
	Success         bool                    `json:"success"`
	Message         string                  `json:"message"`
	Error           *string                 `json:"error,omitempty"`
	TransaksiID     *int                    `json:"transaksi_id,omitempty"`
	Total           *float64                `json:"total,omitempty"`
	TotalKeuntungan *float64                `json:"total_keuntungan,omitempty"`
	TarikTunai      *PosTarikTunaiResultDTO `json:"tarik_tunai,omitempty"`
}

// ─── Riwayat Transaksi Kasir ─────────────────────────────────────────────────

type RiwayatTransaksiDetailDTO struct {
	DetailID    int     `json:"detail_id"`
	BarangID    int     `json:"barang_id"`
	NamaBarang  string  `json:"nama_barang"`
	Jumlah      int     `json:"jumlah"`
	HargaSatuan float64 `json:"harga_satuan"`
	Subtotal    float64 `json:"subtotal"`
}

type RiwayatTransaksiDTO struct {
	ID               int                         `json:"id"`
	TransaksiID      int                         `json:"transaksi_id"`
	AnggotaID        *int                        `json:"anggota_id,omitempty"`
	Total            float64                     `json:"total"`
	TotalHarga       float64                     `json:"total_harga"`
	TotalKeuntungan  float64                     `json:"total_keuntungan"`
	JenisTransaksi   string                      `json:"jenis_transaksi"`
	MetodePembayaran string                      `json:"metode_pembayaran"`
	Status           string                      `json:"status"`
	Tanggal          *string                     `json:"tanggal,omitempty"`
	CreatedAt        *string                     `json:"created_at,omitempty"`
	NamaAnggota      *string                     `json:"nama_anggota,omitempty"`
	NamaKasir        *string                     `json:"nama_kasir,omitempty"`
	Details          []RiwayatTransaksiDetailDTO `json:"details"`
}

type HistoryTransaksiRequest struct {
	Page             int     `json:"page"`
	PerPage          int     `json:"per_page"`
	Search           *string `json:"search,omitempty"`
	TanggalAwal      *string `json:"tanggal_awal,omitempty"`
	TanggalAkhir     *string `json:"tanggal_akhir,omitempty"`
	JenisTransaksi   *string `json:"jenis_transaksi,omitempty"`
	MetodePembayaran *string `json:"metode_pembayaran,omitempty"`
	Status           *string `json:"status,omitempty"`
}

// ─── Setoran Kasir ───────────────────────────────────────────────────────────

type SetoranKasirDTO struct {
	SetoranID  int     `json:"setoran_id"`
	ID         int     `json:"id"`
	KasirID    *int    `json:"kasir_id,omitempty"`
	Nominal    float64 `json:"nominal"`
	Status     string  `json:"status"`
	ApprovedBy *int    `json:"approved_by,omitempty"`
	CreatedAt  *string `json:"created_at,omitempty"`
}

type SetorAdminRequest struct {
	Nominal float64 `json:"nominal"`
	Catatan *string `json:"catatan,omitempty"`
}

// ─── Serah Terima Shift ──────────────────────────────────────────────────────

type DaftarKasirDTO struct {
	UserID      int    `json:"user_id"`
	Username    string `json:"username"`
	NamaLengkap string `json:"nama_lengkap"`
}

type CycleCountBarangDTO struct {
	BarangID        int     `json:"barang_id"`
	NamaBarang      string  `json:"nama_barang"`
	StokToko        int     `json:"stok_toko"`
	StokGudang      int     `json:"stok_gudang"`
	Pkm             int     `json:"pkm"`
	HargaJual       float64 `json:"harga_jual"`
	UpdatedAt       *string `json:"updated_at,omitempty"`
	RiskBadge       *string `json:"risk_badge,omitempty"`
	AuditReason     *string `json:"audit_reason,omitempty"`
	IsHiddenDefault bool    `json:"is_hidden_default"`
}

type SerahTerimaDraftDTO struct {
	KasirList         []DaftarKasirDTO      `json:"kasir_list"`
	SaldoKasSistem    float64               `json:"saldo_kas_sistem"`
	CycleCountItems   []CycleCountBarangDTO `json:"cycle_count_items"`
	AllItems          []CycleCountBarangDTO `json:"all_items"`
	PendingCashOrders *PendingCashOrdersDTO `json:"pending_cash_orders"`
}

type SerahTerimaDTO struct {
	SerahID           int             `json:"serah_id"`
	SerahTerimaID     int             `json:"serah_terima_id"`
	KasirFrom         int             `json:"kasir_from"`
	KasirTo           int             `json:"kasir_to"`
	KasirFromName     string          `json:"kasir_from_name"`
	KasirFromUsername string          `json:"kasir_from_username"`
	KasirToName       string          `json:"kasir_to_name"`
	KasirToUsername   string          `json:"kasir_to_username"`
	HasilOpname       *HasilOpnameDTO `json:"hasil_opname,omitempty"`
	Status            string          `json:"status"`
	AlasanPenolakan   *string         `json:"alasan_penolakan,omitempty"`
	CreatedAt         *string         `json:"created_at,omitempty"`
}

type CreateSerahTerimaRequest struct {
	KasirTo     int             `json:"kasir_to" binding:"required"`
	HasilOpname *HasilOpnameDTO `json:"hasil_opname,omitempty"`
	UangFisik   *float64        `json:"uang_fisik,omitempty"`
	Catatan     *string         `json:"catatan,omitempty"`
	Items       []OpnameItemDTO `json:"items,omitempty"`
}

type CreateSerahTerimaDataDTO struct {
	SerahID       int `json:"serah_id"`
	SerahTerimaID int `json:"serah_terima_id"`
}

type ApproveSerahTerimaRequest struct {
	SerahID int `json:"serah_id" binding:"required"`
}

type RejectSerahTerimaRequest struct {
	SerahID         int    `json:"serah_id" binding:"required"`
	Alasan          string `json:"alasan"`
	AlasanPenolakan string `json:"alasan_penolakan"`
}

// ─── Tarik Tunai Kasir ──────────────────────────────────────────────────────

type KasirKelayakanTarikTunaiDTO struct {
	AnggotaID             int                        `json:"anggota_id"`
	NamaLengkap           string                     `json:"nama_lengkap"`
	SaldoEwallet          float64                    `json:"saldo_ewallet"`
	SaldoShu              float64                    `json:"saldo_shu"`
	Hutang                float64                    `json:"hutang"`
	TransaksiValidHariIni []TransaksiValidHariIniDTO `json:"transaksi_valid_hari_ini"`
	HasQualifyingPurchase bool                       `json:"has_qualifying_purchase"`
	MinBelanjaRequired    float64                    `json:"min_belanja_required"`
	EligibleShu           float64                    `json:"eligible_shu"`
	RawWithdrawalLimit    float64                    `json:"raw_withdrawal_limit"`
	PreRoundLimit         float64                    `json:"pre_round_limit"`
	FinalWithdrawalLimit  float64                    `json:"final_withdrawal_limit"`
	MaxKuotaTarikTunai    float64                    `json:"max_kuota_tarik_tunai"`
	MaxShuWithdrawal      float64                    `json:"max_shu_withdrawal"`
	IsEligible            bool                       `json:"is_eligible"`
	IneligibleReasons     []string                   `json:"ineligible_reasons"`
}

type AntreanTarikTunaiDTO struct {
	TarikID        int     `json:"tarik_id"`
	KodePenarikan  string  `json:"kode_penarikan"`
	AnggotaID      int     `json:"anggota_id"`
	NamaAnggota    string  `json:"nama_anggota"`
	Nominal        float64 `json:"nominal"`
	SumberDana     string  `json:"sumber_dana"`
	TransaksiID    *int    `json:"transaksi_id,omitempty"`
	BelanjaNominal float64 `json:"belanja_nominal"`
	Keterangan     *string `json:"keterangan,omitempty"`
	Status         string  `json:"status"`
	CreatedAt      string  `json:"created_at"`
}

type ProsesTarikTunaiRequest struct {
	TarikID     int     `json:"tarik_id"`
	Action      string  `json:"action"`
	AlasanTolak *string `json:"alasan_tolak,omitempty"`
}

type TarikTunaiRequest struct {
	AnggotaID      int     `json:"anggota_id"`
	Nominal        float64 `json:"nominal"`
	SumberDana     string  `json:"sumber_dana"`
	PersetujuanShu *bool   `json:"persetujuan_shu,omitempty"`
	TransaksiID    *int    `json:"transaksi_id,omitempty"`
	Keterangan     *string `json:"keterangan,omitempty"`
}

type TarikTunaiReceiptDTO struct {
	TarikID              int     `json:"tarik_id"`
	KodePenarikan        string  `json:"kode_penarikan"`
	Nominal              float64 `json:"nominal"`
	SisaShu              float64 `json:"sisa_shu"`
	SisaSaldo            float64 `json:"sisa_saldo"`
	NamaAnggota          string  `json:"nama_anggota"`
	TransaksiID          *int    `json:"transaksi_id,omitempty"`
	CreatedAt            *string `json:"created_at,omitempty"`
	SumberDana           string  `json:"sumber_dana"`
	UangBersihDiserahkan float64 `json:"uang_bersih_diserahkan"`
	Status               string  `json:"status"`
	KasirName            string  `json:"kasir_name"`
	ApprovedAt           string  `json:"approved_at"`
}

type RiwayatTarikTunaiKasirDTO struct {
	TarikID        int     `json:"tarik_id"`
	AnggotaID      int     `json:"anggota_id"`
	NamaAnggota    string  `json:"nama_anggota"`
	Nominal        float64 `json:"nominal"`
	SumberDana     string  `json:"sumber_dana"`
	TransaksiID    *int    `json:"transaksi_id,omitempty"`
	BelanjaNominal float64 `json:"belanja_nominal"`
	Keterangan     *string `json:"keterangan,omitempty"`
	CreatedAt      *string `json:"created_at,omitempty"`
}

// ─── Pembayaran Hutang Kasir ────────────────────────────────────────────────

type PembayaranHutangDTO struct {
	PembayaranID int     `json:"pembayaran_id"`
	AnggotaID    int     `json:"anggota_id"`
	NamaAnggota  string  `json:"nama_anggota"`
	Nominal          float64 `json:"nominal"`
	Status           string  `json:"status"`
	MetodePembayaran string  `json:"metode_pembayaran"`
	CreatedAt        *string `json:"created_at,omitempty"`
	NamaKasir    *string `json:"nama_kasir,omitempty"`
}

type ApprovePembayaranHutangRequest struct {
	PembayaranID     int    `json:"pembayaran_id" binding:"required"`
	Action           string `json:"action" binding:"required"`
	MetodePembayaran string `json:"metode_pembayaran"`
}

// ─── Pesanan Anggota Online & Polling ────────────────────────────────────────

type PesananTarikTunaiDTO struct {
	TarikID              int     `json:"tarik_id"`
	KodePenarikan        string  `json:"kode_penarikan"`
	Nominal              float64 `json:"nominal"`
	SumberDana           string  `json:"sumber_dana"`
	UangBersihDiserahkan float64 `json:"uang_bersih_diserahkan"`
}

type PesananItemDTO struct {
	BarangID    int     `json:"barang_id"`
	NamaBarang  string  `json:"nama_barang"`
	Jumlah      int     `json:"jumlah"`
	HargaSatuan float64 `json:"harga_satuan"`
}

type PesananAnggotaDTO struct {
	TransaksiID      int                   `json:"transaksi_id"`
	AnggotaID        *int                  `json:"anggota_id,omitempty"`
	NamaAnggota      string                `json:"nama_anggota"`
	MetodePembayaran string                `json:"metode_pembayaran"`
	TotalHarga       float64               `json:"total_harga"`
	CreatedAt        *string               `json:"created_at,omitempty"`
	TarikTunai       *PesananTarikTunaiDTO `json:"tarik_tunai,omitempty"`
	Items            []PesananItemDTO      `json:"items"`
}

type SimpanTransaksiIdDTO struct {
	TransaksiID int `json:"transaksi_id"`
}

type SimpanTransaksiKasirRequest struct {
	Transaksi   []SimpanTransaksiIdDTO `json:"transaksi,omitempty"`
	TransaksiID *int                   `json:"transaksi_id,omitempty"`
}

type TolakPesananRequest struct {
	TransaksiIDs []int   `json:"transaksi_ids,omitempty"`
	TransaksiID  *int    `json:"transaksi_id,omitempty"`
	Alasan       *string `json:"alasan,omitempty"`
}

type LatestOrderDTO struct {
	TransaksiID      int     `json:"transaksi_id"`
	AnggotaID        *int    `json:"anggota_id,omitempty"`
	NamaAnggota      string  `json:"nama_anggota"`
	Username         string  `json:"username"`
	TotalHarga       float64 `json:"total_harga"`
	MetodePembayaran string  `json:"metode_pembayaran"`
	ItemsCount       int     `json:"items_count"`
	ItemsSummary     string  `json:"items_summary"`
	CreatedAt        *string `json:"created_at,omitempty"`
	IsTest           bool    `json:"is_test"`
}

type LatestAlertDTO struct {
	AlertType string  `json:"alert_type"`
	RefID     int     `json:"ref_id"`
	Title     string  `json:"title"`
	Subtitle  string  `json:"subtitle"`
	Amount    float64 `json:"amount"`
	CreatedAt *string `json:"created_at,omitempty"`
}

type LatestPendingOrdersResponse struct {
	Success         bool             `json:"success"`
	IsActiveShift   bool             `json:"is_active_shift"`
	PendingCount    int              `json:"pending_count"`
	LatestOrder     *LatestOrderDTO  `json:"latest_order"`
	Orders          []LatestOrderDTO `json:"orders"`
	LatestAlerts    []LatestAlertDTO `json:"latest_alerts,omitempty"`
	ServerTimestamp *float64         `json:"server_timestamp,omitempty"`
}

type TestOrderNotificationResponse struct {
	Success bool            `json:"success"`
	Message string          `json:"message"`
	Data    *LatestOrderDTO `json:"data,omitempty"`
}
