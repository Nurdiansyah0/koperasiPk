package handler_test

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"testing"

	"github.com/gin-gonic/gin"
	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/handler"
	"github.com/koperasipk/backend-go/internal/repository"
	"github.com/koperasipk/backend-go/internal/service"
	_ "modernc.org/sqlite"
)

func setupAdminTestRouter(t *testing.T) (*gin.Engine, *sqlx.DB) {
	t.Helper()
	gin.SetMode(gin.TestMode)

	db, err := sqlx.Connect("sqlite", ":memory:")
	if err != nil {
		t.Fatalf("failed to open sqlite memory db: %v", err)
	}
	t.Cleanup(func() { _ = db.Close() })

	schema := `
	CREATE TABLE users (
		user_id INTEGER PRIMARY KEY AUTOINCREMENT,
		username VARCHAR(50) UNIQUE,
		password_hash VARCHAR(255),
		role TEXT NOT NULL,
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE anggota (
		anggota_id INTEGER PRIMARY KEY AUTOINCREMENT,
		user_id INTEGER,
		nama_lengkap VARCHAR(100),
		email VARCHAR(100),
		saldo DECIMAL(15,2) DEFAULT 0,
		simpanan_pokok DECIMAL(15,2) NOT NULL DEFAULT 0,
		simpanan_wajib DECIMAL(15,2) NOT NULL DEFAULT 0,
		hutang DECIMAL(15,2) DEFAULT 0,
		shu DECIMAL(15,2) DEFAULT 0,
		persetujuan_shu_master_at TIMESTAMP NULL,
		persetujuan_shu_version VARCHAR(255) NULL,
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
		updated_at TIMESTAMP NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE jabatan_anggota (
		jabatan_id INTEGER PRIMARY KEY AUTOINCREMENT,
		user_id INTEGER NOT NULL,
		role VARCHAR(30) NOT NULL,
		status VARCHAR(20) NOT NULL DEFAULT 'aktif',
		ditugaskan_oleh INTEGER,
		catatan TEXT,
		assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
		revoked_at TIMESTAMP NULL,
		created_at TIMESTAMP NULL,
		updated_at TIMESTAMP NULL
	);
	CREATE TABLE barang (
		barang_id INTEGER PRIMARY KEY AUTOINCREMENT,
		nama_barang VARCHAR(100),
		stok INTEGER DEFAULT 0,
		stok_toko INTEGER NOT NULL DEFAULT 0,
		stok_gudang INTEGER NOT NULL DEFAULT 0,
		tgl_kadaluarsa_toko DATE NULL,
		tgl_kadaluarsa_gudang DATE NULL,
		pkm INTEGER NOT NULL DEFAULT 1,
		harga_modal DECIMAL(15,2),
		harga_jual DECIMAL(15,2),
		keuntungan DECIMAL(15,2),
		updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE riwayat_restock (
		restock_id INTEGER PRIMARY KEY AUTOINCREMENT,
		barang_id INTEGER NOT NULL,
		admin_id INTEGER NOT NULL,
		jumlah_tambah INTEGER NOT NULL,
		harga_beli_satuan DECIMAL(15,2) NOT NULL,
		total_biaya DECIMAL(15,2) NOT NULL,
		sumber_dana VARCHAR(255) NOT NULL DEFAULT 'kas_koperasi',
		tanggal_kadaluarsa DATE NULL,
		catatan TEXT,
		created_at TIMESTAMP NULL,
		updated_at TIMESTAMP NULL
	);
	CREATE TABLE transaksi (
		transaksi_id INTEGER PRIMARY KEY AUTOINCREMENT,
		anggota_id INTEGER,
		kasir_id INTEGER,
		total_harga DECIMAL(15,2),
		total_keuntungan DECIMAL(15,2),
		metode_pembayaran TEXT,
		status TEXT DEFAULT 'pending',
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE transaksi_detail (
		detail_id INTEGER PRIMARY KEY AUTOINCREMENT,
		transaksi_id INTEGER,
		barang_id INTEGER,
		jumlah INTEGER,
		harga_satuan DECIMAL(15,2),
		subtotal DECIMAL(15,2),
		keuntungan DECIMAL(15,2)
	);
	CREATE TABLE setoran_kasir (
		setoran_id INTEGER PRIMARY KEY AUTOINCREMENT,
		kasir_id INTEGER,
		nominal DECIMAL(15,2),
		status TEXT DEFAULT 'pending',
		approved_by INTEGER,
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE serah_terima_kasir (
		serah_id INTEGER PRIMARY KEY AUTOINCREMENT,
		kasir_from INTEGER,
		kasir_to INTEGER,
		hasil_opname LONGTEXT,
		status TEXT DEFAULT 'pending',
		alasan_penolakan VARCHAR(225),
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
		updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE tarik_tunai (
		tarik_id INTEGER PRIMARY KEY AUTOINCREMENT,
		kode_penarikan VARCHAR(255),
		anggota_id INTEGER,
		kasir_id INTEGER,
		nominal DECIMAL(15,2),
		status VARCHAR(255) NOT NULL DEFAULT 'completed',
		sumber_dana VARCHAR(255) NOT NULL DEFAULT 'shu',
		transaksi_id INTEGER,
		persetujuan_shu INTEGER NOT NULL DEFAULT 1,
		approved_at TIMESTAMP NULL,
		alasan_tolak VARCHAR(255),
		keterangan VARCHAR(255),
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
		updated_at TIMESTAMP NULL
	);
	CREATE TABLE shu_distribusi (
		shu_id INTEGER PRIMARY KEY AUTOINCREMENT,
		anggota_id INTEGER,
		tahun VARCHAR(4),
		shu_60_percent DECIMAL(15,2),
		shu_10_percent DECIMAL(15,2),
		shu_30_percent DECIMAL(15,2),
		created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE konversi_shu (
		konversi_id INTEGER PRIMARY KEY AUTOINCREMENT,
		anggota_id INTEGER NOT NULL,
		admin_id INTEGER,
		nominal DECIMAL(15,2) NOT NULL,
		tipe_konversi VARCHAR(255) NOT NULL DEFAULT 'ke_saldo_belanja',
		keterangan VARCHAR(255),
		created_at TIMESTAMP NULL,
		updated_at TIMESTAMP NULL
	);
	CREATE TABLE pengeluaran_operasional (
		pengeluaran_id INTEGER PRIMARY KEY AUTOINCREMENT,
		nama_pengeluaran VARCHAR(255) NOT NULL,
		nominal DECIMAL(15,2) NOT NULL,
		kategori VARCHAR(255) DEFAULT 'Operasional',
		tanggal DATE NOT NULL,
		keterangan TEXT,
		created_by INTEGER,
		created_at TIMESTAMP NULL,
		updated_at TIMESTAMP NULL
	);
	CREATE TABLE cash_adjustments (
		adjustment_id INTEGER PRIMARY KEY AUTOINCREMENT,
		adjustment_date DATE NOT NULL,
		type VARCHAR NOT NULL,
		amount NUMERIC NOT NULL,
		direction VARCHAR NOT NULL,
		source VARCHAR NOT NULL DEFAULT 'CASH',
		reason TEXT NOT NULL,
		reference VARCHAR UNIQUE,
		status VARCHAR NOT NULL DEFAULT 'APPROVED',
		created_by INTEGER NOT NULL,
		approved_by INTEGER,
		approved_at DATETIME,
		created_at DATETIME,
		updated_at DATETIME
	);
	CREATE TABLE api_keys (
		id INTEGER PRIMARY KEY AUTOINCREMENT,
		name VARCHAR(255) NOT NULL,
		key VARCHAR(64) NOT NULL UNIQUE,
		secret VARCHAR(128),
		permissions LONGTEXT,
		allowed_origins TEXT,
		is_active INTEGER NOT NULL DEFAULT 1,
		last_used_at TIMESTAMP NULL,
		expires_at TIMESTAMP NULL,
		created_by INTEGER,
		created_at TIMESTAMP NULL,
		updated_at TIMESTAMP NULL
	);
	`
	if _, err := db.Exec(schema); err != nil {
		t.Fatalf("failed to create schema: %v", err)
	}

	seed := `
	INSERT INTO users (user_id, username, password_hash, role) VALUES
		(1, 'Admin', 'hash', 'admin'),
		(2, 'kasir1', 'hash', 'kasir'),
		(3, 'budi', 'hash', 'anggota');
	INSERT INTO anggota (anggota_id, user_id, nama_lengkap, email, saldo, hutang, shu, persetujuan_shu_master_at) VALUES
		(1, 1, 'Admin Utama', 'admin@koperasi.local', 50000, 0, 100000, '2026-01-01 00:00:00'),
		(2, 2, 'Kasir Satu', 'kasir1@koperasi.local', 10000, 5000, 20000, NULL),
		(3, 3, 'Budi Santoso', 'budi@koperasi.local', 25000, 15000, 80000, '2026-02-01 00:00:00');
	INSERT INTO jabatan_anggota (user_id, role, status, ditugaskan_oleh, catatan) VALUES
		(1, 'admin', 'aktif', 1, 'Admin Utama'),
		(2, 'kasir', 'aktif', 1, 'Kasir Utama');
	INSERT INTO barang (barang_id, nama_barang, stok, stok_toko, stok_gudang, pkm, harga_modal, harga_jual, keuntungan, tgl_kadaluarsa_toko) VALUES
		(1, 'Aqua 600ml', 15, 5, 10, 10, 2000, 3500, 1500, '2020-01-01'),
		(2, 'Roti Coklat', 20, 10, 10, 5, 4000, 6000, 2000, NULL);
	INSERT INTO transaksi (transaksi_id, anggota_id, kasir_id, total_harga, total_keuntungan, metode_pembayaran, status, created_at) VALUES
		(1, 3, 2, 17500, 7500, 'cash', 'selesai', '2026-11-20 10:00:00'),
		(2, NULL, 2, 12000, 4000, 'hutang', 'selesai', '2026-11-21 11:00:00');
	INSERT INTO transaksi_detail (transaksi_id, barang_id, jumlah, harga_satuan, subtotal, keuntungan) VALUES
		(1, 1, 5, 3500, 17500, 7500),
		(2, 2, 2, 6000, 12000, 4000);
	INSERT INTO setoran_kasir (setoran_id, kasir_id, nominal, status) VALUES (1, 2, 50000, 'pending');
	INSERT INTO shu_distribusi (anggota_id, tahun, shu_60_percent, shu_10_percent, shu_30_percent) VALUES
		(3, '2026', 6000, 1000, 3000);
	INSERT INTO serah_terima_kasir (serah_id, kasir_from, kasir_to, hasil_opname, status) VALUES
		(1, 2, 1, '{"summary":{"totalMinusNominal":5000},"uang_fisik":90000,"saldo_kas_sistem":100000,"selisih_kas":-10000,"catatan":"Kurang","items":[{"nama_barang":"Aqua 600ml","selisih":-1,"harga_jual":3500,"selisih_nominal":-3500}]}', 'approved');
	INSERT INTO tarik_tunai (tarik_id, anggota_id, kasir_id, nominal, sumber_dana, transaksi_id, persetujuan_shu, keterangan) VALUES
		(1, 3, 2, 50000, 'shu', 1, 1, 'Tarik SHU');
	`
	if _, err := db.Exec(seed); err != nil {
		t.Fatalf("failed to seed db: %v", err)
	}

	adminRepo := repository.NewAdminRepo(db)
	adminSvc := service.NewAdminService(adminRepo)
	adminHandler := handler.NewAdminHandler(adminSvc)

	r := gin.New()
	protected := r.Group("/")
	protected.Use(func(c *gin.Context) {
		uid := 1
		if h := c.GetHeader("X-Test-User-ID"); h == "3" {
			uid = 3
		}
		c.Set("user_id", uid)
		c.Next()
	})
	adminHandler.RegisterRoutes(protected)
	return r, db
}

func doReq(t *testing.T, r *gin.Engine, method, path string, body any, headers ...[2]string) *httptest.ResponseRecorder {
	t.Helper()
	var buf bytes.Buffer
	if body != nil {
		if err := json.NewEncoder(&buf).Encode(body); err != nil {
			t.Fatalf("encode body: %v", err)
		}
	}
	req := httptest.NewRequest(method, path, &buf)
	req.Header.Set("Content-Type", "application/json")
	for _, h := range headers {
		req.Header.Set(h[0], h[1])
	}
	w := httptest.NewRecorder()
	r.ServeHTTP(w, req)
	return w
}

func TestAdminAuthorizationGuard(t *testing.T) {
	r, _ := setupAdminTestRouter(t)
	w := doReq(t, r, "GET", "/admin/dashboard-stats", nil, [2]string{"X-Test-User-ID", "3"})
	if w.Code != http.StatusForbidden {
		t.Fatalf("expected 403 for non-admin, got %d: %s", w.Code, w.Body.String())
	}
}

func TestAdminInventoryOpnamePkmEndpoints(t *testing.T) {
	r, db := setupAdminTestRouter(t)

	// Dashboard
	w := doReq(t, r, "GET", "/admin/dashboard-stats", nil)
	if w.Code != 200 {
		t.Fatalf("dashboard-stats failed: %d %s", w.Code, w.Body.String())
	}
	var dash map[string]any
	_ = json.Unmarshal(w.Body.Bytes(), &dash)
	if dash["expired_count"].(float64) < 1 || dash["total_shu_pengurus"].(float64) != 1000 {
		t.Fatalf("unexpected dashboard payload: %v", dash)
	}

	// Barang + Opname GET
	if w := doReq(t, r, "GET", "/admin/barang", nil); w.Code != 200 {
		t.Fatalf("get barang failed: %d", w.Code)
	}
	if w := doReq(t, r, "GET", "/admin/opname", nil); w.Code != 200 {
		t.Fatalf("get opname failed: %d", w.Code)
	}

	// Tambah + Update + Restock + BulkRestock + Mutasi + AutoRefill + WriteOff + Opname POST
	sampleImg := "data:image/jpeg;base64,/9j/4AAQSkZJRg=="
	if w := doReq(t, r, "POST", "/admin/tambah-barang", map[string]any{
		"nama_barang": "Kopi Sachet",
		"gambar":      sampleImg,
		"stok_toko":   5,
		"stok_gudang": 15,
		"pkm":         5,
		"harga_modal": 1000,
		"harga_jual":  2000,
	}); w.Code != 200 {
		t.Fatalf("tambah-barang failed: %d %s", w.Code, w.Body.String())
	}
	wList := doReq(t, r, "GET", "/admin/barang", nil)
	if wList.Code != 200 || !strings.Contains(wList.Body.String(), sampleImg) {
		t.Fatalf("expected gambar in /admin/barang response, got %d %s", wList.Code, wList.Body.String())
	}

	kasirItems, err := repository.NewKasirRepo(db).GetDataBarang()
	if err != nil {
		t.Fatalf("KasirRepo.GetDataBarang failed: %v", err)
	}
	foundKasirImg := false
	for _, it := range kasirItems {
		if it.Nama == "Kopi Sachet" && it.Gambar != nil && *it.Gambar == sampleImg {
			foundKasirImg = true
			break
		}
	}
	if !foundKasirImg {
		t.Fatalf("expected Gambar in KasirRepo.GetDataBarang, got %+v", kasirItems)
	}

	anggotaItems, err := repository.NewAnggotaRepo(db).GetBarang()
	if err != nil {
		t.Fatalf("AnggotaRepo.GetBarang failed: %v", err)
	}
	foundAnggotaImg := false
	for _, it := range anggotaItems {
		if it.NamaBarang == "Kopi Sachet" && it.Gambar != nil && *it.Gambar == sampleImg {
			foundAnggotaImg = true
			break
		}
	}
	if !foundAnggotaImg {
		t.Fatalf("expected Gambar in AnggotaRepo.GetBarang, got %+v", anggotaItems)
	}

	if w := doReq(t, r, "POST", "/admin/update-barang", map[string]any{
		"barang_id":   1,
		"nama_barang": "Aqua 600ml Baru",
		"gambar":      sampleImg,
		"pkm":         8,
	}); w.Code != 200 {
		t.Fatalf("update-barang failed: %d %s", w.Code, w.Body.String())
	}

	w = doReq(t, r, "POST", "/admin/restock-barang", map[string]any{
		"barang_id":         1,
		"jumlah_tambah":     10,
		"harga_beli_satuan": 2100,
		"sumber_dana":       "kas_koperasi",
		"alokasi":           "auto",
	})
	if w.Code != 200 {
		t.Fatalf("restock-barang failed: %d %s", w.Code, w.Body.String())
	}
	var restockRes map[string]any
	_ = json.Unmarshal(w.Body.Bytes(), &restockRes)
	if restockRes["data"] == nil {
		t.Fatalf("expected data object in StokMutationResponse, got %s", w.Body.String())
	}

	if w := doReq(t, r, "POST", "/admin/bulk-restock", map[string]any{
		"sumber_dana":  "kas_koperasi",
		"nomor_faktur": "INV-001",
		"items": []map[string]any{
			{"barang_id": 1, "jumlah_tambah": 5, "harga_beli_satuan": 2100, "alokasi": "gudang"},
			{"barang_id": 2, "jumlah_tambah": 5, "harga_beli_satuan": 4000, "alokasi": "toko"},
		},
	}); w.Code != 200 {
		t.Fatalf("bulk-restock failed: %d %s", w.Code, w.Body.String())
	}

	if w := doReq(t, r, "GET", "/admin/riwayat-restock", nil); w.Code != 200 {
		t.Fatalf("riwayat-restock failed: %d %s", w.Code, w.Body.String())
	}

	if w := doReq(t, r, "POST", "/admin/mutasi-stok", map[string]any{
		"barang_id": 1,
		"tipe":      "gudang_ke_toko",
		"jumlah":    2,
	}); w.Code != 200 {
		t.Fatalf("mutasi-stok failed: %d %s", w.Code, w.Body.String())
	}

	if w := doReq(t, r, "POST", "/admin/auto-refill-display", map[string]any{}); w.Code != 200 {
		t.Fatalf("auto-refill-display failed: %d %s", w.Code, w.Body.String())
	}

	if w := doReq(t, r, "POST", "/admin/write-off-expired", map[string]any{
		"barang_id": 1,
		"lokasi":    "toko",
		"jumlah":    1,
		"alasan":    "Expired",
	}); w.Code != 200 {
		t.Fatalf("write-off-expired failed: %d %s", w.Code, w.Body.String())
	}

	if w := doReq(t, r, "POST", "/admin/opname", map[string]any{
		"adjustments": []map[string]any{
			{"barang_id": 2, "stok_awal": 15, "stok_akhir": 12, "selisih": -3, "lokasi": "toko"},
		},
	}); w.Code != 200 {
		t.Fatalf("opname failed: %d %s", w.Code, w.Body.String())
	}

	// PKM
	if w := doReq(t, r, "GET", "/admin/pkm-analysis?days=30&lead_time_days=4", nil); w.Code != 200 {
		t.Fatalf("pkm-analysis failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/update-pkm", map[string]any{"barang_id": 1, "pkm": 12}); w.Code != 200 {
		t.Fatalf("update-pkm failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/auto-calculate-pkm", map[string]any{"days": 30, "lead_time_days": 4}); w.Code != 200 {
		t.Fatalf("auto-calculate-pkm failed: %d %s", w.Code, w.Body.String())
	}
}

func TestAdminFinanceAndReportsEndpoints(t *testing.T) {
	r, db := setupAdminTestRouter(t)

	// Setoran Kasir
	if w := doReq(t, r, "GET", "/admin/setoran-kasir", nil); w.Code != 200 {
		t.Fatalf("setoran-kasir failed: %d", w.Code)
	}
	if w := doReq(t, r, "POST", "/admin/approve-setoran-kasir", map[string]any{"setoran_id": 1, "action": "approve"}); w.Code != 200 {
		t.Fatalf("approve-setoran-kasir failed: %d %s", w.Code, w.Body.String())
	}

	// SHU endpoints
	if w := doReq(t, r, "POST", "/admin/topup-shu", map[string]any{"nama_anggota": "budi", "nominal": 10000}); w.Code != 200 {
		t.Fatalf("topup-shu failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/konversi-shu", map[string]any{
		"mode":       "ke_saldo_belanja",
		"anggota_id": 3,
		"nominal":    5000,
		"keterangan": "Tes konversi",
	}); w.Code != 200 {
		t.Fatalf("konversi-shu failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/konversi-shu", map[string]any{
		"mode":       "pelunasan_hutang",
		"anggota_id": 3,
		"nominal":    5000,
	}); w.Code != 200 {
		t.Fatalf("konversi-shu pelunasan_hutang failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/konversi-shu", map[string]any{
		"mode":       "massal_ke_saldo",
		"persentase": 50,
	}); w.Code != 200 {
		t.Fatalf("konversi-shu massal failed: %d %s", w.Code, w.Body.String())
	}

	// Pending SHU reconciliation: Budi currently has hutang=10000, shu=40000 -> surplus=30000.
	// 1) Too large pending transaction (35000 > 30000 surplus) MUST be rejected to protect collateral.
	_, _ = db.Exec(`
		INSERT INTO transaksi (transaksi_id, anggota_id, kasir_id, total_harga, total_keuntungan, metode_pembayaran, status, created_at)
		VALUES
			(10, 3, NULL, 35000, 5000, 'qr', 'pending', '2026-11-22 09:00:00'),
			(11, 3, NULL, 20000, 5000, 'qr', 'pending', '2026-11-22 09:05:00')
	`)
	if w := doReq(t, r, "POST", "/admin/konversi-shu", map[string]any{
		"mode":         "rekonsiliasi_pending",
		"transaksi_id": 10,
	}); w.Code != 400 {
		t.Fatalf("expected 400 when surplus SHU < total_harga, got %d: %s", w.Code, w.Body.String())
	}

	// 2) Eligible pending transaction (20000 <= 30000 surplus) succeeds, keeps hutang=10000 untouched,
	//    sets status='selesai' & metode='ewallet', and credits 60% of 5000 (=3000) SHU -> final SHU = 40000 - 20000 + 3000 = 23000 >= hutang(10000).
	if w := doReq(t, r, "POST", "/admin/konversi-shu", map[string]any{
		"mode":         "rekonsiliasi_pending",
		"transaksi_id": 11,
	}); w.Code != 200 {
		t.Fatalf("rekonsiliasi_pending failed: %d %s", w.Code, w.Body.String())
	}
	var budiCheck struct {
		Hutang float64 `db:"hutang"`
		Shu    float64 `db:"shu"`
	}
	_ = db.Get(&budiCheck, `SELECT hutang, shu FROM anggota WHERE anggota_id = 3`)
	if budiCheck.Hutang != 10000 || budiCheck.Shu != 23000 {
		t.Fatalf("unexpected Budi collateral/SHU after reconciliation: %+v", budiCheck)
	}
	var trx11 struct {
		Status string `db:"status"`
		Metode string `db:"metode_pembayaran"`
	}
	_ = db.Get(&trx11, `SELECT status, metode_pembayaran FROM transaksi WHERE transaksi_id = 11`)
	if trx11.Status != "selesai" || trx11.Metode != "ewallet" {
		t.Fatalf("expected trx 11 selesai via ewallet, got %+v", trx11)
	}

	w := doReq(t, r, "GET", "/admin/shu-management", nil)
	if w.Code != 200 {
		t.Fatalf("shu-management failed: %d %s", w.Code, w.Body.String())
	}
	var shuRes map[string]any
	_ = json.Unmarshal(w.Body.Bytes(), &shuRes)
	dataObj := shuRes["data"].(map[string]any)
	if len(dataObj["riwayat_konversi"].([]any)) == 0 {
		t.Fatalf("expected non-empty riwayat_konversi")
	}
	if len(dataObj["pending_reconcilable"].([]any)) != 1 {
		t.Fatalf("expected 1 remaining pending_reconcilable (trx 10), got %v", dataObj["pending_reconcilable"])
	}

	if w := doReq(t, r, "GET", "/admin/shu-distribusi?tahun=2026&limit=10", nil); w.Code != 200 {
		t.Fatalf("shu-distribusi failed: %d %s", w.Code, w.Body.String())
	}

	// Pengeluaran CRUD
	w = doReq(t, r, "POST", "/admin/pengeluaran", map[string]any{
		"nama_pengeluaran": "Listrik",
		"nominal":          25000,
		"tanggal":          "2026-11-20",
	})
	if w.Code != 200 {
		t.Fatalf("tambah pengeluaran failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "GET", "/admin/pengeluaran", nil); w.Code != 200 {
		t.Fatalf("get pengeluaran failed: %d", w.Code)
	}
	if w := doReq(t, r, "PUT", "/admin/pengeluaran/1", map[string]any{
		"nama_pengeluaran": "Listrik Updated",
		"nominal":          30000,
	}); w.Code != 200 {
		t.Fatalf("put pengeluaran failed: %d %s", w.Code, w.Body.String())
	}

	// Cash Adjustments
	if w := doReq(t, r, "POST", "/admin/cash-adjustments", map[string]any{
		"adjustment_date": "2026-11-20",
		"type":            "CASH_RECONCILIATION",
		"amount":          10000,
		"direction":       "IN",
		"source":          "CASH",
		"reason":          "Koreksi kas",
		"reference":       "REF-1",
	}); w.Code != 200 {
		t.Fatalf("store cash-adjustments failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "GET", "/admin/cash-adjustments", nil); w.Code != 200 {
		t.Fatalf("get cash-adjustments failed: %d", w.Code)
	}

	// Data Kasir, Selisih, Tarik Tunai, Laporan Transaksi
	if w := doReq(t, r, "GET", "/admin/data-kasir", nil); w.Code != 200 {
		t.Fatalf("data-kasir failed: %d", w.Code)
	}
	if w := doReq(t, r, "GET", "/admin/laporan-selisih-kasir", nil); w.Code != 200 {
		t.Fatalf("laporan-selisih-kasir failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "GET", "/admin/laporan-tarik-tunai", nil); w.Code != 200 {
		t.Fatalf("laporan-tarik-tunai failed: %d %s", w.Code, w.Body.String())
	}

	w = doReq(t, r, "POST", "/admin/laporan-transaksi", map[string]any{
		"kasir_id": "all",
		"page":     1,
		"per_page": 20,
	})
	if w.Code != 200 {
		t.Fatalf("laporan-transaksi failed: %d %s", w.Code, w.Body.String())
	}
	var lap map[string]any
	_ = json.Unmarshal(w.Body.Bytes(), &lap)
	for _, key := range []string{"summary", "data", "rekap_anggota", "rekap_bulanan", "rekap_barang", "analisis_kesehatan", "breakdown_pembayaran", "breakdown_kasir", "transaksi_harian", "daftar_kasir", "pagination"} {
		if lap[key] == nil {
			t.Fatalf("laporan-transaksi missing key %q: %s", key, w.Body.String())
		}
	}

	if w := doReq(t, r, "DELETE", "/admin/pengeluaran/1", nil); w.Code != 200 {
		t.Fatalf("delete pengeluaran failed: %d %s", w.Code, w.Body.String())
	}
}

func TestAdminUsersJabatanApiKeysEndpoints(t *testing.T) {
	r, _ := setupAdminTestRouter(t)

	// Users
	if w := doReq(t, r, "GET", "/admin/anggota", nil); w.Code != 200 {
		t.Fatalf("get anggota failed: %d", w.Code)
	}
	if w := doReq(t, r, "POST", "/admin/tambah-user", map[string]any{
		"username":     "kasir2",
		"password":     "secret123",
		"role":         "kasir",
		"nama_lengkap": "Kasir Dua",
	}); w.Code != 200 {
		t.Fatalf("tambah-user failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/update-user", map[string]any{
		"user_id":      4,
		"username":     "kasir2_new",
		"role":         "anggota",
		"nama_lengkap": "Kasir Dua Baru",
	}); w.Code != 200 {
		t.Fatalf("update-user failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/reset-password-user", map[string]any{
		"user_id":       4,
		"password_baru": "newpass123",
	}); w.Code != 200 {
		t.Fatalf("reset-password-user failed: %d %s", w.Code, w.Body.String())
	}

	// Jabatan
	if w := doReq(t, r, "GET", "/admin/jabatan", nil); w.Code != 200 {
		t.Fatalf("get jabatan failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/jabatan/assign", map[string]any{
		"user_id": 4,
		"role":    "pengurus",
		"catatan": "Mandat baru",
	}); w.Code != 200 {
		t.Fatalf("jabatan assign failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/jabatan/revoke", map[string]any{
		"jabatan_id": 4,
		"alasan":     "Selesai tugas",
	}); w.Code != 200 {
		t.Fatalf("jabatan revoke failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "POST", "/admin/hapus-user", map[string]any{"user_id": 4}); w.Code != 200 {
		t.Fatalf("hapus-user failed: %d %s", w.Code, w.Body.String())
	}

	// API Keys
	w := doReq(t, r, "POST", "/admin/api-keys", map[string]any{
		"name":            "Partner POS",
		"permissions":     []string{"read:catalog"},
		"allowed_origins": "*",
		"expires_in_days": 30,
	})
	if w.Code != 201 {
		t.Fatalf("create api-key failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "GET", "/admin/api-keys", nil); w.Code != 200 {
		t.Fatalf("list api-keys failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "PUT", "/admin/api-keys/1/toggle", nil); w.Code != 200 {
		t.Fatalf("toggle api-key failed: %d %s", w.Code, w.Body.String())
	}
	if w := doReq(t, r, "DELETE", "/admin/api-keys/1", nil); w.Code != 200 {
		t.Fatalf("delete api-key failed: %d %s", w.Code, w.Body.String())
	}
}

func TestAdminReadOnlyAgainstLiveSQLite(t *testing.T) {
	dbPath := "../../../backend-laravel/database/database.sqlite"
	if _, err := os.Stat(dbPath); err != nil {
		t.Skip("live database.sqlite not present")
	}

	db, err := sqlx.Connect("sqlite", dbPath+"?mode=ro")
	if err != nil {
		t.Fatalf("failed to open live sqlite ro: %v", err)
	}
	defer db.Close()

	gin.SetMode(gin.TestMode)
	adminRepo := repository.NewAdminRepo(db)
	adminSvc := service.NewAdminService(adminRepo)
	adminHandler := handler.NewAdminHandler(adminSvc)

	r := gin.New()
	protected := r.Group("/")
	protected.Use(func(c *gin.Context) {
		c.Set("user_id", 1)
		c.Next()
	})
	adminHandler.RegisterRoutes(protected)

	gets := []string{
		"/admin/dashboard-stats",
		"/admin/barang",
		"/admin/opname",
		"/admin/riwayat-restock",
		"/admin/pkm-analysis?days=7&lead_time_days=4",
		"/admin/anggota",
		"/admin/setoran-kasir",
		"/admin/shu-management",
		"/admin/shu-distribusi?limit=50",
		"/admin/pengeluaran",
		"/admin/cash-adjustments",
		"/admin/data-kasir",
		"/admin/laporan-selisih-kasir",
		"/admin/laporan-tarik-tunai",
		"/admin/jabatan",
		"/admin/api-keys",
		"/admin/monitor-barang",
	}
	for _, path := range gets {
		w := doReq(t, r, "GET", path, nil)
		if w.Code != 200 {
			t.Fatalf("GET %s failed: %d %s", path, w.Code, w.Body.String())
		}
	}

	w := doReq(t, r, "POST", "/admin/laporan-transaksi", map[string]any{
		"page":     1,
		"per_page": 20,
	})
	if w.Code != 200 {
		t.Fatalf("POST /admin/laporan-transaksi failed: %d %s", w.Code, w.Body.String())
	}
}
