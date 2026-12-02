package repository

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"math"
	"strings"
	"time"

	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/model"
)

type AdminRepo struct {
	db *sqlx.DB
}

func NewAdminRepo(db *sqlx.DB) *AdminRepo {
	r := &AdminRepo{db: db}
	r.ensureBarangGambarColumn()
	r.ensureMemberExitSchema()
	return r
}

func (r *AdminRepo) ensureMemberExitSchema() {
	if r.db == nil {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	if r.isSQLite() {
		_, _ = r.db.ExecContext(ctx, `ALTER TABLE anggota ADD COLUMN status_keanggotaan TEXT NOT NULL DEFAULT 'aktif'`)
		_, _ = r.db.ExecContext(ctx, `ALTER TABLE anggota ADD COLUMN tanggal_keluar TEXT NULL`)
		_, _ = r.db.ExecContext(ctx, `CREATE TABLE IF NOT EXISTS anggota_keluar (
			keluar_id INTEGER PRIMARY KEY AUTOINCREMENT,
			anggota_id INTEGER NOT NULL,
			user_id INTEGER NULL,
			nama_lengkap TEXT NULL,
			simpanan_pokok REAL NOT NULL DEFAULT 0,
			simpanan_wajib REAL NOT NULL DEFAULT 0,
			saldo REAL NOT NULL DEFAULT 0,
			shu REAL NOT NULL DEFAULT 0,
			hutang REAL NOT NULL DEFAULT 0,
			total_hak REAL NOT NULL DEFAULT 0,
			total_kewajiban REAL NOT NULL DEFAULT 0,
			pencairan_bersih REAL NOT NULL DEFAULT 0,
			metode_pencairan TEXT NOT NULL DEFAULT 'CASH',
			alasan TEXT NULL,
			processed_by INTEGER NULL,
			cash_adjustment_id INTEGER NULL,
			created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
		)`)
	} else {
		_, _ = r.db.ExecContext(ctx, `ALTER TABLE anggota ADD COLUMN status_keanggotaan VARCHAR(20) NOT NULL DEFAULT 'aktif'`)
		_, _ = r.db.ExecContext(ctx, `ALTER TABLE anggota ADD COLUMN tanggal_keluar TIMESTAMP NULL`)
		_, _ = r.db.ExecContext(ctx, `CREATE TABLE IF NOT EXISTS anggota_keluar (
			keluar_id BIGINT AUTO_INCREMENT PRIMARY KEY,
			anggota_id INT NOT NULL,
			user_id INT NULL,
			nama_lengkap VARCHAR(100) NULL,
			simpanan_pokok DECIMAL(15,2) NOT NULL DEFAULT 0,
			simpanan_wajib DECIMAL(15,2) NOT NULL DEFAULT 0,
			saldo DECIMAL(15,2) NOT NULL DEFAULT 0,
			shu DECIMAL(15,2) NOT NULL DEFAULT 0,
			hutang DECIMAL(15,2) NOT NULL DEFAULT 0,
			total_hak DECIMAL(15,2) NOT NULL DEFAULT 0,
			total_kewajiban DECIMAL(15,2) NOT NULL DEFAULT 0,
			pencairan_bersih DECIMAL(15,2) NOT NULL DEFAULT 0,
			metode_pencairan VARCHAR(20) NOT NULL DEFAULT 'CASH',
			alasan TEXT NULL,
			processed_by INT NULL,
			cash_adjustment_id BIGINT UNSIGNED NULL,
			created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
		)`)
	}
}

func ensureBarangGambarColumnDB(db *sqlx.DB) {
	if db == nil {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()
	if strings.Contains(strings.ToLower(db.DriverName()), "sqlite") {
		_, _ = db.ExecContext(ctx, `ALTER TABLE barang ADD COLUMN gambar TEXT NULL`)
	} else {
		_, _ = db.ExecContext(ctx, `ALTER TABLE barang ADD COLUMN gambar LONGTEXT NULL`)
	}
}

func (r *AdminRepo) ensureBarangGambarColumn() {
	ensureBarangGambarColumnDB(r.db)
}

func (r *AdminRepo) isSQLite() bool {
	return strings.Contains(strings.ToLower(r.db.DriverName()), "sqlite")
}

// IsAdmin checks whether a user has admin privileges via users.role or active jabatan_anggota.
func (r *AdminRepo) IsAdmin(userID int) (bool, error) {
	if userID <= 0 {
		return false, nil
	}
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var count int
	err := r.db.GetContext(ctx, &count, `
		SELECT (
			SELECT COUNT(*) FROM users WHERE user_id = ? AND role = 'admin'
		) + (
			SELECT COUNT(*) FROM jabatan_anggota WHERE user_id = ? AND role = 'admin' AND status = 'aktif'
		)
	`, userID, userID)
	if err != nil {
		return false, err
	}
	return count > 0, nil
}

func parseFlexibleTime(raw string) (time.Time, bool) {
	s := strings.TrimSpace(raw)
	if s == "" {
		return time.Time{}, false
	}
	layouts := []string{
		time.RFC3339Nano,
		time.RFC3339,
		"2006-01-02 15:04:05",
		"2006-01-02T15:04:05",
		"2006-01-02",
	}
	for _, layout := range layouts {
		if t, err := time.ParseInLocation(layout, s, time.Local); err == nil {
			return t, true
		}
	}
	if len(s) >= 10 {
		if t, err := time.ParseInLocation("2006-01-02", s[:10], time.Local); err == nil {
			return t, true
		}
	}
	return time.Time{}, false
}

func formatISOString(raw *string) *string {
	if raw == nil || strings.TrimSpace(*raw) == "" {
		return nil
	}
	if t, ok := parseFlexibleTime(*raw); ok {
		s := t.Format(time.RFC3339)
		return &s
	}
	s := strings.TrimSpace(*raw)
	return &s
}

func formatDateOnly(raw *string) *string {
	if raw == nil || strings.TrimSpace(*raw) == "" {
		return nil
	}
	s := strings.TrimSpace(*raw)
	if len(s) >= 10 {
		d := s[:10]
		return &d
	}
	return &s
}

func formatYMDHM(raw *string) *string {
	if raw == nil || strings.TrimSpace(*raw) == "" {
		return nil
	}
	if t, ok := parseFlexibleTime(*raw); ok {
		s := t.Format("2006-01-02 15:04")
		return &s
	}
	s := strings.TrimSpace(*raw)
	return &s
}

func nullIfBlank(s *string) interface{} {
	if s == nil {
		return nil
	}
	trimmed := strings.TrimSpace(*s)
	if trimmed == "" {
		return nil
	}
	return trimmed
}

func roundTo(val float64, decimals int) float64 {
	p := math.Pow(10, float64(decimals))
	return math.Round(val*p) / p
}

func computeExpiryInfo(raw *string, todayMidnight time.Time) (*int, string) {
	d := formatDateOnly(raw)
	if d == nil {
		return nil, "tidak_ada"
	}
	t, ok := parseFlexibleTime(*d)
	if !ok {
		return nil, "tidak_ada"
	}
	dateMidnight := time.Date(t.Year(), t.Month(), t.Day(), 0, 0, 0, 0, time.Local)
	days := int(dateMidnight.Sub(todayMidnight).Hours() / 24)
	status := "aman"
	if days < 0 {
		status = "expired"
	} else if days <= 30 {
		status = "near_expiry"
	}
	return &days, status
}

// GetDashboardStats computes aggregate metrics for the Admin dashboard.
func (r *AdminRepo) GetDashboardStats() (*model.AdminDashboardResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	now := time.Now().In(time.Local)
	todayStart := time.Date(now.Year(), now.Month(), now.Day(), 0, 0, 0, 0, time.Local).Format("2006-01-02 15:04:05")
	todayEnd := time.Date(now.Year(), now.Month(), now.Day(), 23, 59, 59, 0, time.Local).Format("2006-01-02 15:04:05")
	monthStart := time.Date(now.Year(), now.Month(), 1, 0, 0, 0, 0, time.Local).Format("2006-01-02 15:04:05")
	monthEnd := time.Date(now.Year(), now.Month()+1, 0, 23, 59, 59, 0, time.Local).Format("2006-01-02 15:04:05")
	todayDate := now.Format("2006-01-02")
	in30DaysDate := now.AddDate(0, 0, 30).Format("2006-01-02")

	// 1. Daily Metrics
	var dr struct {
		TotalCount      int     `db:"total_count"`
		TotalPendapatan float64 `db:"total_pendapatan"`
		TotalKeuntungan float64 `db:"total_keuntungan"`
	}
	_ = r.db.GetContext(ctx, &dr, `
		SELECT COUNT(*) as total_count,
		       COALESCE(SUM(total_harga), 0) as total_pendapatan,
		       COALESCE(SUM(total_keuntungan), 0) as total_keuntungan
		FROM transaksi
		WHERE status = 'selesai' AND created_at >= ? AND created_at <= ?
	`, todayStart, todayEnd)

	// 2. Anggota Aggregates
	var as struct {
		TotalAnggota     int     `db:"total_anggota"`
		TotalHutang      float64 `db:"total_hutang"`
		TotalSaldo       float64 `db:"total_saldo"`
		TotalShu         float64 `db:"total_shu"`
		LimitKritisCount int     `db:"limit_kritis_count"`
	}
	_ = r.db.GetContext(ctx, &as, `
		SELECT COUNT(*) as total_anggota,
		       COALESCE(SUM(hutang), 0) as total_hutang,
		       COALESCE(SUM(saldo), 0) as total_saldo,
		       COALESCE(SUM(shu), 0) as total_shu,
		       COALESCE(SUM(CASE WHEN hutang >= 300000 THEN 1 ELSE 0 END), 0) as limit_kritis_count
		FROM anggota
	`)

	// 2b. SHU Distribusi Aggregates
	var shuDist struct {
		TotalShuPengurus float64 `db:"total_shu_pengurus"`
		TotalShuKoperasi float64 `db:"total_shu_koperasi"`
	}
	_ = r.db.GetContext(ctx, &shuDist, `
		SELECT COALESCE(SUM(shu_10_percent), 0) as total_shu_pengurus,
		       COALESCE(SUM(shu_30_percent), 0) as total_shu_koperasi
		FROM shu_distribusi
	`)

	// 3. Total Aset Barang (Stok * Harga Modal)
	var totalAsetBarang float64
	_ = r.db.GetContext(ctx, &totalAsetBarang, `
		SELECT COALESCE(SUM(stok * COALESCE(harga_modal, 0)), 0) FROM barang
	`)

	// 4. Stok Kritis (< PKM or stok <= 2)
	type KritisRow struct {
		BarangID   int     `db:"barang_id"`
		NamaBarang string  `db:"nama_barang"`
		Stok       int     `db:"stok"`
		Pkm        *int    `db:"pkm"`
		HargaModal float64 `db:"harga_modal"`
	}
	var kritisRows []KritisRow
	_ = r.db.SelectContext(ctx, &kritisRows, `
		SELECT barang_id, nama_barang, stok, pkm, COALESCE(harga_modal, 0) as harga_modal
		FROM barang
		WHERE stok <= 2 OR stok < COALESCE(pkm, 1)
		ORDER BY stok ASC
		LIMIT 5
	`)

	var stokKritisCount int
	_ = r.db.GetContext(ctx, &stokKritisCount, `
		SELECT COUNT(*) FROM barang WHERE stok <= 2 OR stok < COALESCE(pkm, 1)
	`)

	kritisItems := make([]model.StokKritisItemDTO, 0, len(kritisRows))
	for _, kr := range kritisRows {
		kritisItems = append(kritisItems, model.StokKritisItemDTO{
			BarangID:   kr.BarangID,
			NamaBarang: kr.NamaBarang,
			Stok:       kr.Stok,
			Pkm:        kr.Pkm,
			HargaModal: kr.HargaModal,
		})
	}

	// 5. Pending Setoran Kasir
	var ss struct {
		PendingCount   int     `db:"pending_count"`
		PendingNominal float64 `db:"pending_nominal"`
	}
	_ = r.db.GetContext(ctx, &ss, `
		SELECT COUNT(*) as pending_count, COALESCE(SUM(nominal), 0) as pending_nominal
		FROM setoran_kasir WHERE status = 'pending'
	`)

	// 6. Restock Bulan Ini
	var totalRestockBulan float64
	_ = r.db.GetContext(ctx, &totalRestockBulan, `
		SELECT COALESCE(SUM(total_biaya), 0)
		FROM riwayat_restock
		WHERE created_at >= ? AND created_at <= ?
	`, monthStart, monthEnd)

	// 7. Expiry Tracking Telemetry
	var expiredCount int
	_ = r.db.GetContext(ctx, &expiredCount, `
		SELECT COUNT(*) FROM barang
		WHERE (tgl_kadaluarsa_toko IS NOT NULL AND tgl_kadaluarsa_toko != '' AND tgl_kadaluarsa_toko < ? AND stok_toko > 0)
		   OR (tgl_kadaluarsa_gudang IS NOT NULL AND tgl_kadaluarsa_gudang != '' AND tgl_kadaluarsa_gudang < ? AND stok_gudang > 0)
	`, todayDate, todayDate)

	var nearExpiryCount int
	_ = r.db.GetContext(ctx, &nearExpiryCount, `
		SELECT COUNT(*) FROM barang
		WHERE (tgl_kadaluarsa_toko IS NOT NULL AND tgl_kadaluarsa_toko != '' AND tgl_kadaluarsa_toko >= ? AND tgl_kadaluarsa_toko <= ? AND stok_toko > 0)
		   OR (tgl_kadaluarsa_gudang IS NOT NULL AND tgl_kadaluarsa_gudang != '' AND tgl_kadaluarsa_gudang >= ? AND tgl_kadaluarsa_gudang <= ? AND stok_gudang > 0)
	`, todayDate, in30DaysDate, todayDate, in30DaysDate)

	// 8. Pending Transaksi (eksposur pesanan berjalan)
	var tp struct {
		PendingCount   int     `db:"pending_count"`
		PendingNominal float64 `db:"pending_nominal"`
	}
	_ = r.db.GetContext(ctx, &tp, `
		SELECT COUNT(*) as pending_count, COALESCE(SUM(total_harga), 0) as pending_nominal
		FROM transaksi WHERE status = 'pending'
	`)

	return &model.AdminDashboardResponse{
		Success:                 true,
		TotalAnggota:            as.TotalAnggota,
		TotalTransaksiHariIni:   dr.TotalCount,
		TotalPendapatanHariIni:  dr.TotalPendapatan,
		TotalKeuntunganHariIni:  dr.TotalKeuntungan,
		TotalHutangBeredar:      as.TotalHutang,
		TotalSaldoAnggota:       as.TotalSaldo,
		TotalShuTersedia:        as.TotalShu,
		TotalShuPengurus:        shuDist.TotalShuPengurus,
		TotalShuKoperasi:        shuDist.TotalShuKoperasi,
		TotalAsetBarang:         totalAsetBarang,
		StokKritisCount:         stokKritisCount,
		StokKritisItems:         kritisItems,
		SetoranPendingCount:     ss.PendingCount,
		SetoranPendingNominal:   ss.PendingNominal,
		AnggotaLimitKritisCount: as.LimitKritisCount,
		TotalRestockBulanIni:    totalRestockBulan,
		ExpiredCount:            expiredCount,
		NearExpiryCount:         nearExpiryCount,
		TransaksiPendingCount:   tp.PendingCount,
		TransaksiPendingNominal: tp.PendingNominal,
	}, nil
}

// GetBarang fetches all products with dual-location stock and expiry metadata.
func (r *AdminRepo) GetBarang() ([]model.AdminBarangDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		BarangID            int      `db:"barang_id"`
		NamaBarang          string   `db:"nama_barang"`
		Gambar              *string  `db:"gambar"`
		Stok                int      `db:"stok"`
		StokToko            int      `db:"stok_toko"`
		StokGudang          int      `db:"stok_gudang"`
		TglKadaluarsaToko   *string  `db:"tgl_kadaluarsa_toko"`
		TglKadaluarsaGudang *string  `db:"tgl_kadaluarsa_gudang"`
		Pkm                 *int     `db:"pkm"`
		HargaModal          float64  `db:"harga_modal"`
		HargaJual           float64  `db:"harga_jual"`
		Keuntungan          *float64 `db:"keuntungan"`
		UpdatedAt           *string  `db:"updated_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT barang_id, COALESCE(nama_barang, '') as nama_barang,
		       gambar,
		       COALESCE(stok, 0) as stok,
		       COALESCE(stok_toko, 0) as stok_toko,
		       COALESCE(stok_gudang, 0) as stok_gudang,
		       tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang, pkm,
		       COALESCE(harga_modal, 0) as harga_modal,
		       COALESCE(harga_jual, 0) as harga_jual,
		       keuntungan, updated_at
		FROM barang
		ORDER BY nama_barang ASC
	`)
	if err != nil {
		return nil, err
	}

	now := time.Now().In(time.Local)
	todayMidnight := time.Date(now.Year(), now.Month(), now.Day(), 0, 0, 0, 0, time.Local)

	list := make([]model.AdminBarangDTO, 0, len(rows))
	for _, row := range rows {
		st := row.StokToko
		sg := row.StokGudang
		tglToko := formatDateOnly(row.TglKadaluarsaToko)
		tglGudang := formatDateOnly(row.TglKadaluarsaGudang)
		hariToko, statusToko := computeExpiryInfo(tglToko, todayMidnight)
		hariGudang, statusGudang := computeExpiryInfo(tglGudang, todayMidnight)

		list = append(list, model.AdminBarangDTO{
			BarangID:             row.BarangID,
			NamaBarang:           row.NamaBarang,
			Gambar:               row.Gambar,
			Stok:                 row.Stok,
			StokToko:             &st,
			StokGudang:           &sg,
			TglKadaluarsaToko:    tglToko,
			TglKadaluarsaGudang:  tglGudang,
			HariKadaluarsaToko:   hariToko,
			StatusKadaluarsaToko: statusToko,
			HariKadaluarsaGudang: hariGudang,
			StatusKadaluarsaGud:  statusGudang,
			Pkm:                  row.Pkm,
			HargaModal:           row.HargaModal,
			HargaJual:            row.HargaJual,
			Keuntungan:           row.Keuntungan,
			UpdatedAt:            row.UpdatedAt,
		})
	}
	return list, nil
}

// TambahBarang inserts a new product with toko/gudang stock allocation.
func (r *AdminRepo) TambahBarang(req *model.TambahBarangRequest) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	pkm := 1
	if req.Pkm != nil && *req.Pkm >= 1 {
		pkm = *req.Pkm
	}
	inputStok := 0
	if req.Stok != nil && *req.Stok > 0 {
		inputStok = *req.Stok
	}

	stokToko := inputStok
	if stokToko > pkm {
		stokToko = pkm
	}
	if req.StokToko != nil {
		stokToko = *req.StokToko
	}

	stokGudang := inputStok - stokToko
	if stokGudang < 0 {
		stokGudang = 0
	}
	if req.StokGudang != nil {
		stokGudang = *req.StokGudang
	}

	totalStok := stokToko + stokGudang
	keuntungan := req.HargaJual - req.HargaModal

	_, err := r.db.ExecContext(ctx, `
		INSERT INTO barang (nama_barang, gambar, stok, stok_toko, stok_gudang, tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang, pkm, harga_modal, harga_jual, keuntungan, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
	`, req.NamaBarang, nullIfBlank(req.Gambar), totalStok, stokToko, stokGudang, nullIfBlank(req.TglKadaluarsaToko), nullIfBlank(req.TglKadaluarsaGudang), pkm, req.HargaModal, req.HargaJual, keuntungan)
	return err
}

// UpdateBarang updates product details, preserving omitted optional pricing/expiry fields.
func (r *AdminRepo) UpdateBarang(req *model.UpdateBarangRequest) (bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var existing struct {
		Gambar              *string  `db:"gambar"`
		Pkm                 *int     `db:"pkm"`
		HargaModal          float64  `db:"harga_modal"`
		HargaJual           float64  `db:"harga_jual"`
		TglKadaluarsaToko   *string  `db:"tgl_kadaluarsa_toko"`
		TglKadaluarsaGudang *string  `db:"tgl_kadaluarsa_gudang"`
	}
	err := r.db.GetContext(ctx, &existing, `
		SELECT gambar, pkm, COALESCE(harga_modal, 0) as harga_modal, COALESCE(harga_jual, 0) as harga_jual,
		       tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang
		FROM barang WHERE barang_id = ?
	`, req.BarangID)
	if err != nil {
		if err == sql.ErrNoRows {
			return false, nil
		}
		return false, err
	}

	pkm := 1
	if existing.Pkm != nil && *existing.Pkm >= 1 {
		pkm = *existing.Pkm
	}
	if req.Pkm != nil && *req.Pkm >= 1 {
		pkm = *req.Pkm
	}

	hargaModal := existing.HargaModal
	if req.HargaModal != nil {
		hargaModal = *req.HargaModal
	}
	hargaJual := existing.HargaJual
	if req.HargaJual != nil {
		hargaJual = *req.HargaJual
	}
	keuntungan := hargaJual - hargaModal

	gambar := existing.Gambar
	if req.Gambar != nil {
		if strings.TrimSpace(*req.Gambar) == "" {
			gambar = nil
		} else {
			trimmed := strings.TrimSpace(*req.Gambar)
			gambar = &trimmed
		}
	}

	tglToko := existing.TglKadaluarsaToko
	if req.TglKadaluarsaToko != nil {
		if strings.TrimSpace(*req.TglKadaluarsaToko) == "" {
			tglToko = nil
		} else {
			tglToko = req.TglKadaluarsaToko
		}
	}
	tglGudang := existing.TglKadaluarsaGudang
	if req.TglKadaluarsaGudang != nil {
		if strings.TrimSpace(*req.TglKadaluarsaGudang) == "" {
			tglGudang = nil
		} else {
			tglGudang = req.TglKadaluarsaGudang
		}
	}

	_, err = r.db.ExecContext(ctx, `
		UPDATE barang
		SET nama_barang = ?, gambar = ?, pkm = ?, harga_modal = ?, harga_jual = ?, keuntungan = ?,
		    tgl_kadaluarsa_toko = ?, tgl_kadaluarsa_gudang = ?, updated_at = CURRENT_TIMESTAMP
		WHERE barang_id = ?
	`, req.NamaBarang, gambar, pkm, hargaModal, hargaJual, keuntungan, tglToko, tglGudang, req.BarangID)
	return true, err
}

// HapusBarang deletes a product, failing cleanly when referenced by sales/restock history.
func (r *AdminRepo) HapusBarang(barangID int) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var refCount int
	_ = r.db.GetContext(ctx, &refCount, `
		SELECT (SELECT COUNT(*) FROM transaksi_detail WHERE barang_id = ?) +
		       (SELECT COUNT(*) FROM riwayat_restock WHERE barang_id = ?)
	`, barangID, barangID)
	if refCount > 0 {
		return errors.New("Barang tidak dapat dihapus karena sudah memiliki riwayat penjualan atau restock.")
	}

	res, err := r.db.ExecContext(ctx, `DELETE FROM barang WHERE barang_id = ?`, barangID)
	if err != nil {
		return errors.New("Barang tidak dapat dihapus karena sudah memiliki riwayat penjualan atau restock.")
	}
	affected, _ := res.RowsAffected()
	if affected == 0 {
		return errors.New("Barang tidak ditemukan")
	}
	return nil
}

// RestockBarang records a restock event and updates 2-tier stock & expiry.
func (r *AdminRepo) RestockBarang(adminID int, req *model.RestockBarangRequest) (*model.StokMutationResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	alokasi := "gudang"
	if req.Alokasi != nil && strings.TrimSpace(*req.Alokasi) != "" {
		alokasi = strings.ToLower(strings.TrimSpace(*req.Alokasi))
	}
	if alokasi != "gudang" && alokasi != "toko" && alokasi != "auto" {
		return nil, errors.New("Alokasi restock harus gudang, toko, atau auto")
	}

	var b struct {
		StokToko            int     `db:"stok_toko"`
		StokGudang          int     `db:"stok_gudang"`
		Pkm                 *int    `db:"pkm"`
		HargaJual           float64 `db:"harga_jual"`
		TglKadaluarsaToko   *string `db:"tgl_kadaluarsa_toko"`
		TglKadaluarsaGudang *string `db:"tgl_kadaluarsa_gudang"`
	}
	err = tx.GetContext(ctx, &b, `
		SELECT COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang,
		       pkm, COALESCE(harga_jual, 0) as harga_jual, tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang
		FROM barang WHERE barang_id = ?
	`, req.BarangID)
	if err != nil {
		return nil, errors.New("Barang tidak ditemukan")
	}

	totalBiaya := float64(req.JumlahTambah) * req.HargaBeliSatuan
	tglExpired := formatDateOnly(req.TanggalKadaluarsa)
	catatan := fmt.Sprintf("Alokasi: %s", alokasi)
	if req.Catatan != nil && strings.TrimSpace(*req.Catatan) != "" {
		catatan = fmt.Sprintf("%s [Alokasi: %s]", strings.TrimSpace(*req.Catatan), alokasi)
	}

	nowStr := nowWIBString()
	_, err = tx.ExecContext(ctx, `
		INSERT INTO riwayat_restock (barang_id, admin_id, jumlah_tambah, harga_beli_satuan, total_biaya, sumber_dana, tanggal_kadaluarsa, catatan, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
	`, req.BarangID, adminID, req.JumlahTambah, req.HargaBeliSatuan, totalBiaya, req.SumberDana, tglExpired, catatan, nowStr, nowStr)
	if err != nil {
		return nil, err
	}

	stokToko := b.StokToko
	stokGudang := b.StokGudang
	tglToko := formatDateOnly(b.TglKadaluarsaToko)
	tglGudang := formatDateOnly(b.TglKadaluarsaGudang)

	switch alokasi {
	case "toko":
		stokToko += req.JumlahTambah
		if tglExpired != nil {
			tglToko = tglExpired
		}
	case "auto":
		pkm := 1
		if b.Pkm != nil && *b.Pkm > 1 {
			pkm = *b.Pkm
		}
		needed := pkm - stokToko
		if needed < 0 {
			needed = 0
		}
		fillToko := req.JumlahTambah
		if fillToko > needed {
			fillToko = needed
		}
		stokToko += fillToko
		stokGudang += (req.JumlahTambah - fillToko)
		if tglExpired != nil {
			if fillToko > 0 && tglToko == nil {
				tglToko = tglExpired
			}
			tglGudang = tglExpired
		}
	default:
		stokGudang += req.JumlahTambah
		if tglExpired != nil {
			tglGudang = tglExpired
		}
	}

	totalStok := stokToko + stokGudang
	keuntungan := b.HargaJual - req.HargaBeliSatuan

	_, err = tx.ExecContext(ctx, `
		UPDATE barang
		SET stok_toko = ?, stok_gudang = ?, stok = ?, harga_modal = ?, keuntungan = ?,
		    tgl_kadaluarsa_toko = ?, tgl_kadaluarsa_gudang = ?, updated_at = CURRENT_TIMESTAMP
		WHERE barang_id = ?
	`, stokToko, stokGudang, totalStok, req.HargaBeliSatuan, keuntungan, tglToko, tglGudang, req.BarangID)
	if err != nil {
		return nil, err
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	return &model.StokMutationResponse{
		Success: true,
		Message: fmt.Sprintf("Restock berhasil: %d pcs dialokasikan ke %s", req.JumlahTambah, alokasi),
		Data: &model.StokMutationDataDTO{
			BarangID:            req.BarangID,
			StokToko:            stokToko,
			StokGudang:          stokGudang,
			TglKadaluarsaToko:   tglToko,
			TglKadaluarsaGudang: tglGudang,
			TotalStok:           totalStok,
		},
	}, nil
}

// BulkRestock processes multi-item supplier restock invoices atomically.
func (r *AdminRepo) BulkRestock(adminID int, req *model.BulkRestockRequest) (*model.BulkRestockResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	faktur := "-"
	if req.NomorFaktur != nil && strings.TrimSpace(*req.NomorFaktur) != "" {
		faktur = strings.TrimSpace(*req.NomorFaktur)
	}
	supplier := "-"
	if req.NamaSupplier != nil && strings.TrimSpace(*req.NamaSupplier) != "" {
		supplier = strings.TrimSpace(*req.NamaSupplier)
	}
	globalNote := ""
	if req.Catatan != nil {
		globalNote = strings.TrimSpace(*req.Catatan)
	}

	var totalExpenditure float64
	var totalItemsCount int

	for _, item := range req.Items {
		var b struct {
			StokToko            int     `db:"stok_toko"`
			StokGudang          int     `db:"stok_gudang"`
			Pkm                 *int    `db:"pkm"`
			HargaJual           float64 `db:"harga_jual"`
			TglKadaluarsaToko   *string `db:"tgl_kadaluarsa_toko"`
			TglKadaluarsaGudang *string `db:"tgl_kadaluarsa_gudang"`
		}
		err := tx.GetContext(ctx, &b, `
			SELECT COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang,
			       pkm, COALESCE(harga_jual, 0) as harga_jual, tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang
			FROM barang WHERE barang_id = ?
		`, item.BarangID)
		if err != nil {
			if err == sql.ErrNoRows {
				continue
			}
			return nil, err
		}

		alokasi := "gudang"
		if item.Alokasi != nil && strings.TrimSpace(*item.Alokasi) != "" {
			alokasi = strings.ToLower(strings.TrimSpace(*item.Alokasi))
		}
		tglExpired := formatDateOnly(item.TanggalKadaluarsa)
		totalBiaya := float64(item.JumlahTambah) * item.HargaBeliSatuan
		itemNote := fmt.Sprintf("Faktur: %s | Supplier: %s [Alokasi: %s]", faktur, supplier, alokasi)
		if globalNote != "" {
			itemNote += " - " + globalNote
		}

		nowStr := nowWIBString()
		_, err = tx.ExecContext(ctx, `
			INSERT INTO riwayat_restock (barang_id, admin_id, jumlah_tambah, harga_beli_satuan, total_biaya, sumber_dana, tanggal_kadaluarsa, catatan, created_at, updated_at)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
		`, item.BarangID, adminID, item.JumlahTambah, item.HargaBeliSatuan, totalBiaya, req.SumberDana, tglExpired, itemNote, nowStr, nowStr)
		if err != nil {
			return nil, err
		}

		stokToko := b.StokToko
		stokGudang := b.StokGudang
		tglToko := formatDateOnly(b.TglKadaluarsaToko)
		tglGudang := formatDateOnly(b.TglKadaluarsaGudang)

		switch alokasi {
		case "toko":
			stokToko += item.JumlahTambah
			if tglExpired != nil {
				tglToko = tglExpired
			}
		case "auto":
			pkm := 1
			if b.Pkm != nil && *b.Pkm > 1 {
				pkm = *b.Pkm
			}
			needed := pkm - stokToko
			if needed < 0 {
				needed = 0
			}
			fillToko := item.JumlahTambah
			if fillToko > needed {
				fillToko = needed
			}
			stokToko += fillToko
			stokGudang += (item.JumlahTambah - fillToko)
			if tglExpired != nil {
				if fillToko > 0 && tglToko == nil {
					tglToko = tglExpired
				}
				tglGudang = tglExpired
			}
		default:
			stokGudang += item.JumlahTambah
			if tglExpired != nil {
				tglGudang = tglExpired
			}
		}

		totalStok := stokToko + stokGudang
		keuntungan := b.HargaJual - item.HargaBeliSatuan
		_, err = tx.ExecContext(ctx, `
			UPDATE barang
			SET stok_toko = ?, stok_gudang = ?, stok = ?, harga_modal = ?, keuntungan = ?,
			    tgl_kadaluarsa_toko = ?, tgl_kadaluarsa_gudang = ?, updated_at = CURRENT_TIMESTAMP
			WHERE barang_id = ?
		`, stokToko, stokGudang, totalStok, item.HargaBeliSatuan, keuntungan, tglToko, tglGudang, item.BarangID)
		if err != nil {
			return nil, err
		}

		totalExpenditure += totalBiaya
		totalItemsCount += item.JumlahTambah
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	return &model.BulkRestockResponse{
		Success: true,
		Message: fmt.Sprintf("Faktur kulakan berhasil dicatat: %d pcs barang masuk (Total Rp %.0f)", totalItemsCount, totalExpenditure),
		Data: &model.BulkRestockDataDTO{
			TotalBiaya:   totalExpenditure,
			TotalItems:   totalItemsCount,
			NomorFaktur:  &faktur,
			NamaSupplier: &supplier,
		},
	}, nil
}

// GetRiwayatRestock lists historical restock entries and total restock expenditure.
func (r *AdminRepo) GetRiwayatRestock() (*model.RiwayatRestockResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		RestockID       int     `db:"restock_id"`
		NamaBarang      string  `db:"nama_barang"`
		NamaAdmin       string  `db:"nama_admin"`
		JumlahTambah    int     `db:"jumlah_tambah"`
		HargaBeliSatuan float64 `db:"harga_beli_satuan"`
		TotalBiaya      float64 `db:"total_biaya"`
		SumberDana      string  `db:"sumber_dana"`
		Catatan         *string `db:"catatan"`
		CreatedAt       *string `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT r.restock_id,
		       COALESCE(b.nama_barang, 'Barang Dihapus') as nama_barang,
		       COALESCE(u.username, 'Unknown') as nama_admin,
		       r.jumlah_tambah,
		       COALESCE(r.harga_beli_satuan, 0) as harga_beli_satuan,
		       COALESCE(r.total_biaya, 0) as total_biaya,
		       COALESCE(r.sumber_dana, 'kas_koperasi') as sumber_dana,
		       r.catatan,
		       r.created_at
		FROM riwayat_restock r
		LEFT JOIN barang b ON b.barang_id = r.barang_id
		LEFT JOIN users u ON u.user_id = r.admin_id
		ORDER BY r.created_at DESC, r.restock_id DESC
	`)
	if err != nil {
		return nil, err
	}

	var totalPengeluaran float64
	_ = r.db.GetContext(ctx, &totalPengeluaran, `SELECT COALESCE(SUM(total_biaya), 0) FROM riwayat_restock`)

	list := make([]model.RiwayatRestockDTO, 0, len(rows))
	for _, row := range rows {
		tgl := ""
		if formatted := formatYMDHM(row.CreatedAt); formatted != nil {
			tgl = *formatted
		}
		list = append(list, model.RiwayatRestockDTO{
			RestockID:       row.RestockID,
			NamaBarang:      row.NamaBarang,
			NamaAdmin:       row.NamaAdmin,
			JumlahTambah:    row.JumlahTambah,
			HargaBeliSatuan: row.HargaBeliSatuan,
			TotalBiaya:      row.TotalBiaya,
			SumberDana:      row.SumberDana,
			Catatan:         row.Catatan,
			Tanggal:         tgl,
		})
	}

	return &model.RiwayatRestockResponse{
		Success:          true,
		Data:             list,
		TotalPengeluaran: totalPengeluaran,
	}, nil
}

// MutasiStok moves stock between gudang and toko display shelves.
func (r *AdminRepo) MutasiStok(req *model.MutasiStokRequest) (*model.StokMutationResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	var b struct {
		NamaBarang string `db:"nama_barang"`
		StokToko   int    `db:"stok_toko"`
		StokGudang int    `db:"stok_gudang"`
	}
	err = tx.GetContext(ctx, &b, `
		SELECT COALESCE(nama_barang, '') as nama_barang, COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang
		FROM barang WHERE barang_id = ?
	`, req.BarangID)
	if err != nil {
		return nil, errors.New("Barang tidak ditemukan")
	}

	stokToko := b.StokToko
	stokGudang := b.StokGudang
	var arah string

	switch req.Tipe {
	case "gudang_ke_toko":
		if stokGudang < req.Jumlah {
			return nil, fmt.Errorf("Stok gudang tidak mencukupi (Tersedia di gudang: %d pcs)", stokGudang)
		}
		stokGudang -= req.Jumlah
		stokToko += req.Jumlah
		arah = "Gudang ➔ Toko"
	case "toko_ke_gudang":
		if stokToko < req.Jumlah {
			return nil, fmt.Errorf("Stok toko tidak mencukupi (Tersedia di etalase toko: %d pcs)", stokToko)
		}
		stokToko -= req.Jumlah
		stokGudang += req.Jumlah
		arah = "Toko ➔ Gudang"
	default:
		return nil, errors.New("Tipe mutasi tidak valid (harus 'gudang_ke_toko' atau 'toko_ke_gudang')")
	}

	totalStok := stokToko + stokGudang
	_, err = tx.ExecContext(ctx, `
		UPDATE barang
		SET stok_toko = ?, stok_gudang = ?, stok = ?, updated_at = CURRENT_TIMESTAMP
		WHERE barang_id = ?
	`, stokToko, stokGudang, totalStok, req.BarangID)
	if err != nil {
		return nil, err
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	return &model.StokMutationResponse{
		Success: true,
		Message: fmt.Sprintf("Mutasi stok %s (%d pcs, %s) berhasil!", b.NamaBarang, req.Jumlah, arah),
		Data: &model.StokMutationDataDTO{
			BarangID:   req.BarangID,
			StokToko:   stokToko,
			StokGudang: stokGudang,
			TotalStok:  totalStok,
		},
	}, nil
}

// AutoRefillDisplay transfers stock from gudang to toko display either for explicit items or all PKM deficits.
func (r *AdminRepo) AutoRefillDisplay(req *model.AutoRefillRequest) (*model.AutoRefillResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	totalRefilled := 0
	itemsRefilled := 0

	if req != nil && len(req.Items) > 0 {
		for _, item := range req.Items {
			var b struct {
				StokToko            int     `db:"stok_toko"`
				StokGudang          int     `db:"stok_gudang"`
				TglKadaluarsaToko   *string `db:"tgl_kadaluarsa_toko"`
				TglKadaluarsaGudang *string `db:"tgl_kadaluarsa_gudang"`
			}
			err := tx.GetContext(ctx, &b, `
				SELECT COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang,
				       tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang
				FROM barang WHERE barang_id = ?
			`, item.BarangID)
			if err != nil {
				continue
			}

			canTransfer := item.Jumlah
			if canTransfer > b.StokGudang {
				canTransfer = b.StokGudang
			}
			if canTransfer <= 0 {
				continue
			}

			newToko := b.StokToko + canTransfer
			newGudang := b.StokGudang - canTransfer
			newTotal := newToko + newGudang
			tglToko := formatDateOnly(b.TglKadaluarsaToko)
			if tglToko == nil {
				tglToko = formatDateOnly(b.TglKadaluarsaGudang)
			}

			_, err = tx.ExecContext(ctx, `
				UPDATE barang
				SET stok_toko = ?, stok_gudang = ?, stok = ?, tgl_kadaluarsa_toko = ?, updated_at = CURRENT_TIMESTAMP
				WHERE barang_id = ?
			`, newToko, newGudang, newTotal, tglToko, item.BarangID)
			if err != nil {
				return nil, err
			}
			totalRefilled += canTransfer
			itemsRefilled++
		}
	} else {
		type Row struct {
			BarangID            int     `db:"barang_id"`
			StokToko            int     `db:"stok_toko"`
			StokGudang          int     `db:"stok_gudang"`
			Pkm                 *int    `db:"pkm"`
			TglKadaluarsaToko   *string `db:"tgl_kadaluarsa_toko"`
			TglKadaluarsaGudang *string `db:"tgl_kadaluarsa_gudang"`
		}
		var rows []Row
		if err := tx.SelectContext(ctx, &rows, `
			SELECT barang_id, COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang,
			       pkm, tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang
			FROM barang WHERE stok_gudang > 0
		`); err != nil {
			return nil, err
		}

		for _, b := range rows {
			pkm := 1
			if b.Pkm != nil && *b.Pkm > 1 {
				pkm = *b.Pkm
			}
			if b.StokToko >= pkm {
				continue
			}
			deficit := pkm - b.StokToko
			canTransfer := deficit
			if canTransfer > b.StokGudang {
				canTransfer = b.StokGudang
			}
			if canTransfer <= 0 {
				continue
			}

			newToko := b.StokToko + canTransfer
			newGudang := b.StokGudang - canTransfer
			newTotal := newToko + newGudang
			tglToko := formatDateOnly(b.TglKadaluarsaToko)
			if tglToko == nil {
				tglToko = formatDateOnly(b.TglKadaluarsaGudang)
			}

			_, err = tx.ExecContext(ctx, `
				UPDATE barang
				SET stok_toko = ?, stok_gudang = ?, stok = ?, tgl_kadaluarsa_toko = ?, updated_at = CURRENT_TIMESTAMP
				WHERE barang_id = ?
			`, newToko, newGudang, newTotal, tglToko, b.BarangID)
			if err != nil {
				return nil, err
			}
			totalRefilled += canTransfer
			itemsRefilled++
		}
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	return &model.AutoRefillResponse{
		Success:       true,
		Message:       fmt.Sprintf("Refill berhasil dikonfirmasi: %d pcs telah dipindahkan ke display rak toko (%d SKU)", totalRefilled, itemsRefilled),
		TotalRefilled: totalRefilled,
		ItemsRefilled: itemsRefilled,
	}, nil
}

// WriteOffExpired deducts damaged/expired inventory from toko, gudang, or semua.
func (r *AdminRepo) WriteOffExpired(req *model.WriteOffExpiredRequest) (*model.StokMutationResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	lokasi := strings.ToLower(strings.TrimSpace(req.Lokasi))
	if lokasi != "toko" && lokasi != "gudang" && lokasi != "semua" {
		return nil, errors.New("Lokasi harus toko, gudang, atau semua")
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	var b struct {
		NamaBarang string `db:"nama_barang"`
		Stok       int    `db:"stok"`
		StokToko   int    `db:"stok_toko"`
		StokGudang int    `db:"stok_gudang"`
	}
	err = tx.GetContext(ctx, &b, `
		SELECT COALESCE(nama_barang, '') as nama_barang, COALESCE(stok, 0) as stok,
		       COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang
		FROM barang WHERE barang_id = ?
	`, req.BarangID)
	if err != nil {
		return nil, errors.New("Barang tidak ditemukan")
	}

	stokToko := b.StokToko
	stokGudang := b.StokGudang
	jumlah := req.Jumlah

	switch lokasi {
	case "toko":
		if stokToko < jumlah {
			return nil, fmt.Errorf("Stok toko (%d pcs) kurang dari jumlah write-off (%d pcs)", stokToko, jumlah)
		}
		stokToko -= jumlah
	case "gudang":
		if stokGudang < jumlah {
			return nil, fmt.Errorf("Stok gudang (%d pcs) kurang dari jumlah write-off (%d pcs)", stokGudang, jumlah)
		}
		stokGudang -= jumlah
	case "semua":
		if stokToko+stokGudang < jumlah {
			return nil, fmt.Errorf("Total stok (%d pcs) kurang dari jumlah write-off (%d pcs)", stokToko+stokGudang, jumlah)
		}
		if stokToko >= jumlah {
			stokToko -= jumlah
		} else {
			rem := jumlah - stokToko
			stokToko = 0
			stokGudang -= rem
			if stokGudang < 0 {
				stokGudang = 0
			}
		}
	}

	totalStok := stokToko + stokGudang
	_, err = tx.ExecContext(ctx, `
		UPDATE barang
		SET stok_toko = ?, stok_gudang = ?, stok = ?, updated_at = CURRENT_TIMESTAMP
		WHERE barang_id = ?
	`, stokToko, stokGudang, totalStok, req.BarangID)
	if err != nil {
		return nil, err
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	return &model.StokMutationResponse{
		Success: true,
		Message: fmt.Sprintf("Pemusnahan/Tarik barang kadaluarsa %s (%d pcs dari %s) berhasil dicatat!", b.NamaBarang, jumlah, lokasi),
		Data: &model.StokMutationDataDTO{
			BarangID:   req.BarangID,
			StokToko:   stokToko,
			StokGudang: stokGudang,
			TotalStok:  totalStok,
		},
	}, nil
}

// SubmitOpnameMassal adjusts physical stock counts in bulk for toko or gudang.
func (r *AdminRepo) SubmitOpnameMassal(req *model.OpnameMassalRequest) error {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	for _, adj := range req.Adjustments {
		var b struct {
			StokToko   int `db:"stok_toko"`
			StokGudang int `db:"stok_gudang"`
		}
		if err := tx.GetContext(ctx, &b, `SELECT COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang FROM barang WHERE barang_id = ?`, adj.BarangID); err != nil {
			continue
		}

		lokasi := strings.ToLower(strings.TrimSpace(adj.Lokasi))
		if lokasi == "gudang" {
			b.StokGudang = adj.StokAkhir
		} else {
			b.StokToko = adj.StokAkhir
		}
		total := b.StokToko + b.StokGudang

		if _, err := tx.ExecContext(ctx, `
			UPDATE barang SET stok_toko = ?, stok_gudang = ?, stok = ?, updated_at = CURRENT_TIMESTAMP WHERE barang_id = ?
		`, b.StokToko, b.StokGudang, total, adj.BarangID); err != nil {
			return err
		}
	}

	return tx.Commit()
}

func (r *AdminRepo) getSalesMapSince(ctx context.Context, days int) (map[int]int, error) {
	var maxDatePtr *string
	_ = r.db.GetContext(ctx, &maxDatePtr, `SELECT MAX(created_at) FROM transaksi`)

	refTime := time.Now().In(time.Local)
	if maxDatePtr != nil {
		if t, ok := parseFlexibleTime(*maxDatePtr); ok {
			refTime = t
		}
	}
	startDate := refTime.AddDate(0, 0, -days).Format("2006-01-02 15:04:05")

	type SalesRow struct {
		BarangID  int `db:"barang_id"`
		TotalSold int `db:"total_sold"`
	}
	var sRows []SalesRow
	if err := r.db.SelectContext(ctx, &sRows, `
		SELECT td.barang_id, COALESCE(SUM(td.jumlah), 0) as total_sold
		FROM transaksi_detail td
		JOIN transaksi t ON td.transaksi_id = t.transaksi_id
		WHERE t.created_at >= ?
		GROUP BY td.barang_id
	`, startDate); err != nil {
		return nil, err
	}

	salesMap := make(map[int]int, len(sRows))
	for _, sr := range sRows {
		salesMap[sr.BarangID] = sr.TotalSold
	}
	return salesMap, nil
}

// GetPkmAnalysis returns ADS, recommended PKM, recommended purchase quantity, and budget estimate.
func (r *AdminRepo) GetPkmAnalysis(days, leadTimeDays int, search string) (*model.PkmAnalysisResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	if days <= 0 {
		days = 30
	}
	if leadTimeDays <= 0 {
		leadTimeDays = 4
	}

	salesMap, err := r.getSalesMapSince(ctx, days)
	if err != nil {
		return nil, err
	}

	type BarangRow struct {
		BarangID   int     `db:"barang_id"`
		NamaBarang string  `db:"nama_barang"`
		Stok       int     `db:"stok"`
		StokToko   int     `db:"stok_toko"`
		StokGudang int     `db:"stok_gudang"`
		Pkm        *int    `db:"pkm"`
		HargaModal float64 `db:"harga_modal"`
		HargaJual  float64 `db:"harga_jual"`
	}

	query := `
		SELECT barang_id, COALESCE(nama_barang, '') as nama_barang,
		       COALESCE(stok, 0) as stok, COALESCE(stok_toko, 0) as stok_toko, COALESCE(stok_gudang, 0) as stok_gudang,
		       pkm, COALESCE(harga_modal, 0) as harga_modal, COALESCE(harga_jual, 0) as harga_jual
		FROM barang
	`
	var args []interface{}
	if strings.TrimSpace(search) != "" {
		query += ` WHERE nama_barang LIKE ?`
		args = append(args, "%"+strings.TrimSpace(search)+"%")
	}
	query += ` ORDER BY nama_barang ASC`

	var barangs []BarangRow
	if err := r.db.SelectContext(ctx, &barangs, query, args...); err != nil {
		return nil, err
	}

	data := make([]model.PkmItemDTO, 0, len(barangs))
	var totalPkmUnits int
	var totalEstimatedBudget float64
	var totalItemsToBuy int

	for _, b := range barangs {
		sold := salesMap[b.BarangID]
		ads := roundTo(float64(sold)/float64(days), 2)
		currentPkm := 1
		if b.Pkm != nil && *b.Pkm > 1 {
			currentPkm = *b.Pkm
		}

		recommendedPkm := currentPkm
		if sold > 0 {
			rec := int(math.Ceil(ads * float64(leadTimeDays)))
			if rec < 1 {
				rec = 1
			}
			recommendedPkm = rec
		}

		recommendedBuy := 0
		if sold > 0 {
			targetBuffer := recommendedPkm * 2
			if targetBuffer > b.Stok {
				recommendedBuy = targetBuffer - b.Stok
			}
		}

		estimasiBiaya := float64(recommendedBuy) * b.HargaModal
		statusPkm := "Optimal"
		if b.Stok > currentPkm {
			statusPkm = "Stok Aman"
		} else if b.Stok < currentPkm {
			statusPkm = "Kritis / Butuh Kulakan"
		}

		st := b.StokToko
		sg := b.StokGudang

		data = append(data, model.PkmItemDTO{
			BarangID:             b.BarangID,
			NamaBarang:           b.NamaBarang,
			Stok:                 b.Stok,
			StokToko:             &st,
			StokGudang:           &sg,
			HargaModal:           b.HargaModal,
			HargaJual:            b.HargaJual,
			SalesPeriodDays:      days,
			TotalSold:            sold,
			Ads:                  ads,
			LeadTimeDays:         leadTimeDays,
			RecommendedPkm:       recommendedPkm,
			RecommendedBuy:       recommendedBuy,
			EstimasiBiayaKulakan: estimasiBiaya,
			Pkm:                  currentPkm,
			StatusPkm:            statusPkm,
		})

		totalPkmUnits += currentPkm
		totalEstimatedBudget += estimasiBiaya
		totalItemsToBuy += recommendedBuy
	}

	avgPkm := 0.0
	if len(data) > 0 {
		avgPkm = roundTo(float64(totalPkmUnits)/float64(len(data)), 1)
	}

	return &model.PkmAnalysisResponse{
		Success: true,
		Data:    data,
		Summary: &model.PkmSummaryDTO{
			TotalBarang:          len(barangs),
			Days:                 days,
			LeadTimeDays:         leadTimeDays,
			TotalPkmUnits:        totalPkmUnits,
			AvgPkm:               avgPkm,
			TotalEstimatedBudget: totalEstimatedBudget,
			TotalItemsToBuy:      totalItemsToBuy,
		},
	}, nil
}

// UpdatePkm updates the PKM threshold of a single product.
func (r *AdminRepo) UpdatePkm(barangID, pkm int) (string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var nama string
	err := r.db.GetContext(ctx, &nama, `SELECT COALESCE(nama_barang, '') FROM barang WHERE barang_id = ?`, barangID)
	if err != nil {
		return "", errors.New("Barang tidak ditemukan")
	}

	if _, err := r.db.ExecContext(ctx, `UPDATE barang SET pkm = ?, updated_at = CURRENT_TIMESTAMP WHERE barang_id = ?`, pkm, barangID); err != nil {
		return "", err
	}
	return fmt.Sprintf("PKM %s berhasil diperbarui menjadi %d pcs.", nama, pkm), nil
}

// AutoCalculatePkm recalculates and applies PKM values for all products.
func (r *AdminRepo) AutoCalculatePkm(days, leadTimeDays int) (int, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	if days <= 0 {
		days = 30
	}
	if leadTimeDays <= 0 {
		leadTimeDays = 4
	}

	salesMap, err := r.getSalesMapSince(ctx, days)
	if err != nil {
		return 0, err
	}

	var barangIDs []int
	if err := r.db.SelectContext(ctx, &barangIDs, `SELECT barang_id FROM barang`); err != nil {
		return 0, err
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return 0, err
	}
	defer tx.Rollback()

	count := 0
	for _, id := range barangIDs {
		sold := salesMap[id]
		ads := float64(sold) / float64(days)
		pkm := int(math.Ceil(ads * float64(leadTimeDays)))
		if pkm < 1 {
			pkm = 1
		}
		if _, err := tx.ExecContext(ctx, `UPDATE barang SET pkm = ?, updated_at = CURRENT_TIMESTAMP WHERE barang_id = ?`, pkm, id); err != nil {
			return 0, err
		}
		count++
	}

	if err := tx.Commit(); err != nil {
		return 0, err
	}
	return count, nil
}
