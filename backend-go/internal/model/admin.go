package model

import (
	"encoding/json"
	"strconv"
	"strings"
)

// FlexString accepts either a JSON string or a JSON number (e.g. kasir_id: "all" or 3, per_page: "all" or 20).
type FlexString string

func (f *FlexString) UnmarshalJSON(data []byte) error {
	s := strings.TrimSpace(string(data))
	if s == "" || s == "null" {
		*f = ""
		return nil
	}
	if strings.HasPrefix(s, "\"") {
		var str string
		if err := json.Unmarshal(data, &str); err != nil {
			return err
		}
		*f = FlexString(str)
		return nil
	}
	// Numeric or boolean literal
	*f = FlexString(s)
	return nil
}

func (f FlexString) IntOr(def int) int {
	s := strings.TrimSpace(string(f))
	if s == "" {
		return def
	}
	v, err := strconv.Atoi(s)
	if err != nil {
		return def
	}
	return v
}

// ─── Dashboard Admin ─────────────────────────────────────────────────────────

type StokKritisItemDTO struct {
	BarangID   int     `json:"barang_id"`
	NamaBarang string  `json:"nama_barang"`
	Stok       int     `json:"stok"`
	Pkm        *int    `json:"pkm,omitempty"`
	HargaModal float64 `json:"harga_modal"`
}

type AdminDashboardResponse struct {
	Success                 bool                `json:"success"`
	TotalAnggota            int                 `json:"total_anggota"`
	TotalTransaksiHariIni   int                 `json:"total_transaksi_hari_ini"`
	TotalPendapatanHariIni  float64             `json:"total_pendapatan_hari_ini"`
	TotalKeuntunganHariIni  float64             `json:"total_keuntungan_hari_ini"`
	TotalHutangBeredar      float64             `json:"total_hutang_beredar"`
	TotalSaldoAnggota       float64             `json:"total_saldo_anggota"`
	TotalShuTersedia        float64             `json:"total_shu_tersedia"`
	TotalShuPengurus        float64             `json:"total_shu_pengurus"`
	TotalShuKoperasi        float64             `json:"total_shu_koperasi"`
	TotalAsetBarang         float64             `json:"total_aset_barang"`
	StokKritisCount         int                 `json:"stok_kritis_count"`
	StokKritisItems         []StokKritisItemDTO `json:"stok_kritis_items"`
	SetoranPendingCount     int                 `json:"setoran_pending_count"`
	SetoranPendingNominal   float64             `json:"setoran_pending_nominal"`
	AnggotaLimitKritisCount int                 `json:"anggota_limit_kritis_count"`
	TotalRestockBulanIni    float64             `json:"total_restock_bulan_ini"`
	ExpiredCount            int                 `json:"expired_count"`
	NearExpiryCount         int                 `json:"near_expiry_count"`
	TransaksiPendingCount   int                 `json:"transaksi_pending_count"`
	TransaksiPendingNominal float64             `json:"transaksi_pending_nominal"`
}

// ─── Barang, Restock, Mutasi, Opname, PKM ────────────────────────────────────

type AdminBarangDTO struct {
	BarangID             int      `json:"barang_id"`
	NamaBarang           string   `json:"nama_barang"`
	Gambar               *string  `json:"gambar,omitempty"`
	Stok                 int      `json:"stok"`
	StokToko             *int     `json:"stok_toko,omitempty"`
	StokGudang           *int     `json:"stok_gudang,omitempty"`
	TglKadaluarsaToko    *string  `json:"tgl_kadaluarsa_toko"`
	TglKadaluarsaGudang  *string  `json:"tgl_kadaluarsa_gudang"`
	HariKadaluarsaToko   *int     `json:"hari_kadaluarsa_toko"`
	StatusKadaluarsaToko string   `json:"status_kadaluarsa_toko"`
	HariKadaluarsaGudang *int     `json:"hari_kadaluarsa_gudang"`
	StatusKadaluarsaGud  string   `json:"status_kadaluarsa_gudang"`
	Pkm                  *int     `json:"pkm,omitempty"`
	HargaModal           float64  `json:"harga_modal"`
	HargaJual            float64  `json:"harga_jual"`
	Keuntungan           *float64 `json:"keuntungan,omitempty"`
	UpdatedAt            *string  `json:"updated_at,omitempty"`
}

type AdminBarangListResponse struct {
	Success bool             `json:"success"`
	Data    []AdminBarangDTO `json:"data"`
}

type TambahBarangRequest struct {
	NamaBarang          string  `json:"nama_barang" binding:"required"`
	Gambar              *string `json:"gambar,omitempty"`
	Stok                *int    `json:"stok,omitempty"`
	StokToko            *int    `json:"stok_toko,omitempty"`
	StokGudang          *int    `json:"stok_gudang,omitempty"`
	Pkm                 *int    `json:"pkm,omitempty"`
	HargaModal          float64 `json:"harga_modal" binding:"min=0"`
	HargaJual           float64 `json:"harga_jual" binding:"min=0"`
	TglKadaluarsaToko   *string `json:"tgl_kadaluarsa_toko,omitempty"`
	TglKadaluarsaGudang *string `json:"tgl_kadaluarsa_gudang,omitempty"`
}

type UpdateBarangRequest struct {
	BarangID            int      `json:"barang_id" binding:"required"`
	NamaBarang          string   `json:"nama_barang" binding:"required"`
	Gambar              *string  `json:"gambar,omitempty"`
	Pkm                 *int     `json:"pkm,omitempty"`
	HargaModal          *float64 `json:"harga_modal,omitempty"`
	HargaJual           *float64 `json:"harga_jual,omitempty"`
	TglKadaluarsaToko   *string  `json:"tgl_kadaluarsa_toko,omitempty"`
	TglKadaluarsaGudang *string  `json:"tgl_kadaluarsa_gudang,omitempty"`
}

type HapusBarangRequest struct {
	BarangID int `json:"barang_id" binding:"required"`
}

type RestockBarangRequest struct {
	BarangID          int     `json:"barang_id" binding:"required"`
	JumlahTambah      int     `json:"jumlah_tambah" binding:"required,min=1"`
	HargaBeliSatuan   float64 `json:"harga_beli_satuan" binding:"min=0"`
	SumberDana        string  `json:"sumber_dana" binding:"required"`
	Alokasi           *string `json:"alokasi,omitempty"`
	TanggalKadaluarsa *string `json:"tanggal_kadaluarsa,omitempty"`
	Catatan           *string `json:"catatan,omitempty"`
}

type StokMutationDataDTO struct {
	BarangID            int     `json:"barang_id"`
	StokToko            int     `json:"stok_toko"`
	StokGudang          int     `json:"stok_gudang"`
	TglKadaluarsaToko   *string `json:"tgl_kadaluarsa_toko,omitempty"`
	TglKadaluarsaGudang *string `json:"tgl_kadaluarsa_gudang,omitempty"`
	TotalStok           int     `json:"total_stok"`
}

type StokMutationResponse struct {
	Success bool                 `json:"success"`
	Message string               `json:"message"`
	Error   *string              `json:"error,omitempty"`
	Data    *StokMutationDataDTO `json:"data,omitempty"`
}

type BulkRestockItemRequest struct {
	BarangID          int     `json:"barang_id" binding:"required"`
	JumlahTambah      int     `json:"jumlah_tambah" binding:"required,min=1"`
	HargaBeliSatuan   float64 `json:"harga_beli_satuan" binding:"min=0"`
	Alokasi           *string `json:"alokasi,omitempty"`
	TanggalKadaluarsa *string `json:"tanggal_kadaluarsa,omitempty"`
}

type BulkRestockRequest struct {
	Items        []BulkRestockItemRequest `json:"items" binding:"required,min=1"`
	SumberDana   string                   `json:"sumber_dana" binding:"required"`
	NomorFaktur  *string                  `json:"nomor_faktur,omitempty"`
	NamaSupplier *string                  `json:"nama_supplier,omitempty"`
	Catatan      *string                  `json:"catatan,omitempty"`
}

type BulkRestockDataDTO struct {
	TotalBiaya   float64 `json:"total_biaya"`
	TotalItems   int     `json:"total_items"`
	NomorFaktur  *string `json:"nomor_faktur,omitempty"`
	NamaSupplier *string `json:"nama_supplier,omitempty"`
}

type BulkRestockResponse struct {
	Success bool                `json:"success"`
	Message string              `json:"message"`
	Error   *string             `json:"error,omitempty"`
	Data    *BulkRestockDataDTO `json:"data,omitempty"`
}

type RiwayatRestockDTO struct {
	RestockID       int     `json:"restock_id"`
	NamaBarang      string  `json:"nama_barang"`
	NamaAdmin       string  `json:"nama_admin"`
	JumlahTambah    int     `json:"jumlah_tambah"`
	HargaBeliSatuan float64 `json:"harga_beli_satuan"`
	TotalBiaya      float64 `json:"total_biaya"`
	SumberDana      string  `json:"sumber_dana"`
	Catatan         *string `json:"catatan,omitempty"`
	Tanggal         string  `json:"tanggal"`
}

type RiwayatRestockResponse struct {
	Success          bool                `json:"success"`
	Data             []RiwayatRestockDTO `json:"data"`
	TotalPengeluaran float64             `json:"total_pengeluaran"`
}

type MutasiStokRequest struct {
	BarangID int     `json:"barang_id" binding:"required"`
	Tipe     string  `json:"tipe" binding:"required"`
	Jumlah   int     `json:"jumlah" binding:"required,min=1"`
	Catatan  *string `json:"catatan,omitempty"`
}

type AutoRefillItemRequest struct {
	BarangID int `json:"barang_id" binding:"required"`
	Jumlah   int `json:"jumlah" binding:"required,min=1"`
}

type AutoRefillRequest struct {
	Items []AutoRefillItemRequest `json:"items,omitempty"`
}

type AutoRefillResponse struct {
	Success       bool    `json:"success"`
	Message       string  `json:"message"`
	Error         *string `json:"error,omitempty"`
	TotalRefilled int     `json:"total_refilled"`
	ItemsRefilled int     `json:"items_refilled"`
}

type WriteOffExpiredRequest struct {
	BarangID int     `json:"barang_id" binding:"required"`
	Lokasi   string  `json:"lokasi" binding:"required"`
	Jumlah   int     `json:"jumlah" binding:"required,min=1"`
	Alasan   *string `json:"alasan,omitempty"`
}

type OpnameAdjustmentRequest struct {
	BarangID   int     `json:"barang_id" binding:"required"`
	StokAwal   int     `json:"stok_awal"`
	StokAkhir  int     `json:"stok_akhir"`
	Selisih    int     `json:"selisih"`
	Lokasi     string  `json:"lokasi"`
	Keterangan *string `json:"keterangan,omitempty"`
}

type OpnameMassalRequest struct {
	Adjustments []OpnameAdjustmentRequest `json:"adjustments" binding:"required,min=1"`
}

// ─── PKM Analysis ────────────────────────────────────────────────────────────

type PkmItemDTO struct {
	BarangID             int     `json:"barang_id"`
	NamaBarang           string  `json:"nama_barang"`
	Stok                 int     `json:"stok"`
	StokToko             *int    `json:"stok_toko,omitempty"`
	StokGudang           *int    `json:"stok_gudang,omitempty"`
	HargaModal           float64 `json:"harga_modal"`
	HargaJual            float64 `json:"harga_jual"`
	SalesPeriodDays      int     `json:"sales_period_days"`
	TotalSold            int     `json:"total_sold"`
	Ads                  float64 `json:"ads"`
	LeadTimeDays         int     `json:"lead_time_days"`
	RecommendedPkm       int     `json:"recommended_pkm"`
	RecommendedBuy       int     `json:"recommended_buy"`
	EstimasiBiayaKulakan float64 `json:"estimasi_biaya_kulakan"`
	Pkm                  int     `json:"pkm"`
	StatusPkm            string  `json:"status_pkm"`
}

type PkmSummaryDTO struct {
	TotalBarang          int     `json:"total_barang"`
	Days                 int     `json:"days"`
	LeadTimeDays         int     `json:"lead_time_days"`
	TotalPkmUnits        int     `json:"total_pkm_units"`
	AvgPkm               float64 `json:"avg_pkm"`
	TotalEstimatedBudget float64 `json:"total_estimated_budget"`
	TotalItemsToBuy      int     `json:"total_items_to_buy"`
}

type PkmAnalysisResponse struct {
	Success bool           `json:"success"`
	Data    []PkmItemDTO   `json:"data"`
	Summary *PkmSummaryDTO `json:"summary,omitempty"`
}

type UpdatePkmRequest struct {
	BarangID int `json:"barang_id" binding:"required"`
	Pkm      int `json:"pkm" binding:"required,min=1"`
}

type AutoCalculatePkmRequest struct {
	Days         int `json:"days"`
	LeadTimeDays int `json:"lead_time_days"`
}
