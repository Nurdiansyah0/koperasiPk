package handler_test

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/handler"
	"github.com/koperasipk/backend-go/internal/repository"
	"github.com/koperasipk/backend-go/internal/service"
	_ "modernc.org/sqlite"
)

func setupTestDB(t *testing.T) *sqlx.DB {
	t.Helper()
	db, err := sqlx.Open("sqlite", ":memory:")
	if err != nil {
		t.Fatalf("open sqlite: %v", err)
	}

	schema := `
	CREATE TABLE users (
		user_id INTEGER PRIMARY KEY AUTOINCREMENT,
		username TEXT UNIQUE,
		password_hash TEXT,
		role TEXT NOT NULL,
		created_at TEXT
	);
	CREATE TABLE jabatan_anggota (
		jabatan_id INTEGER PRIMARY KEY AUTOINCREMENT,
		user_id INTEGER NOT NULL,
		role TEXT NOT NULL,
		status TEXT NOT NULL DEFAULT 'aktif'
	);
	CREATE TABLE anggota (
		anggota_id INTEGER PRIMARY KEY AUTOINCREMENT,
		user_id INTEGER,
		nama_lengkap TEXT,
		email TEXT,
		saldo REAL DEFAULT 0,
		simpanan_pokok REAL DEFAULT 0,
		simpanan_wajib REAL DEFAULT 0,
		hutang REAL DEFAULT 0,
		shu REAL DEFAULT 0,
		persetujuan_shu_master_at TEXT,
		persetujuan_shu_version TEXT
	);
	CREATE TABLE barang (
		barang_id INTEGER PRIMARY KEY AUTOINCREMENT,
		nama_barang TEXT,
		stok INTEGER DEFAULT 0,
		stok_toko INTEGER DEFAULT 0,
		stok_gudang INTEGER DEFAULT 0,
		tgl_kadaluarsa_toko TEXT,
		tgl_kadaluarsa_gudang TEXT,
		pkm INTEGER DEFAULT 1,
		harga_modal REAL DEFAULT 0,
		harga_jual REAL DEFAULT 0,
		updated_at TEXT
	);
	CREATE TABLE transaksi (
		transaksi_id INTEGER PRIMARY KEY AUTOINCREMENT,
		anggota_id INTEGER,
		kasir_id INTEGER,
		total_harga REAL DEFAULT 0,
		total_keuntungan REAL DEFAULT 0,
		metode_pembayaran TEXT,
		status TEXT DEFAULT 'pending',
		created_at TEXT
	);
	CREATE TABLE transaksi_detail (
		detail_id INTEGER PRIMARY KEY AUTOINCREMENT,
		transaksi_id INTEGER,
		barang_id INTEGER,
		jumlah INTEGER,
		harga_satuan REAL,
		subtotal REAL,
		keuntungan REAL
	);
	CREATE TABLE tarik_tunai (
		tarik_id INTEGER PRIMARY KEY AUTOINCREMENT,
		kode_penarikan TEXT,
		anggota_id INTEGER,
		kasir_id INTEGER,
		nominal REAL,
		status TEXT DEFAULT 'completed',
		sumber_dana TEXT DEFAULT 'shu',
		transaksi_id INTEGER,
		persetujuan_shu INTEGER DEFAULT 1,
		approved_at TEXT,
		alasan_tolak TEXT,
		keterangan TEXT,
		created_at TEXT,
		updated_at TEXT
	);
	CREATE TABLE pembayaran_hutang (
		pembayaran_id INTEGER PRIMARY KEY AUTOINCREMENT,
		anggota_id INTEGER,
		kasir_id INTEGER,
		nominal REAL,
		status TEXT DEFAULT 'pending',
		approved_at TEXT,
		created_at TEXT,
		metode_pembayaran TEXT DEFAULT 'cash'
	);
	CREATE TABLE setoran_kasir (
		setoran_id INTEGER PRIMARY KEY AUTOINCREMENT,
		kasir_id INTEGER,
		nominal REAL,
		status TEXT DEFAULT 'pending',
		approved_by INTEGER,
		created_at TEXT
	);
	CREATE TABLE serah_terima_kasir (
		serah_id INTEGER PRIMARY KEY AUTOINCREMENT,
		kasir_from INTEGER,
		kasir_to INTEGER,
		hasil_opname TEXT,
		status TEXT DEFAULT 'pending',
		alasan_penolakan TEXT,
		created_at TEXT,
		updated_at TEXT
	);
	CREATE TABLE shu_distribusi (
		shu_id INTEGER PRIMARY KEY AUTOINCREMENT,
		anggota_id INTEGER,
		tahun INTEGER,
		shu_60_percent REAL,
		shu_10_percent REAL,
		shu_30_percent REAL,
		created_at TEXT
	);
	`
	if _, err := db.Exec(schema); err != nil {
		t.Fatalf("create schema: %v", err)
	}

	loc := time.FixedZone("WIB", 7*3600)
	now := time.Now().In(loc).Format("2006-01-02 15:04:05")

	// Seed users: 1=kasir1, 2=kasir2, 3=member1
	db.MustExec(`INSERT INTO users (user_id, username, password_hash, role, created_at) VALUES (1, 'kasir1', 'hash', 'kasir', ?)`, now)
	db.MustExec(`INSERT INTO users (user_id, username, password_hash, role, created_at) VALUES (2, 'kasir2', 'hash', 'kasir', ?)`, now)
	db.MustExec(`INSERT INTO users (user_id, username, password_hash, role, created_at) VALUES (3, 'budi', 'hash', 'anggota', ?)`, now)
	db.MustExec(`INSERT INTO users (user_id, username, password_hash, role, created_at) VALUES (4, 'taken_user', 'hash', 'anggota', ?)`, now)

	db.MustExec(`INSERT INTO anggota (anggota_id, user_id, nama_lengkap, saldo, simpanan_pokok, hutang, shu) VALUES (1, 1, 'Kasir Satu', 100000, 300000, 0, 50000)`)
	db.MustExec(`INSERT INTO anggota (anggota_id, user_id, nama_lengkap, saldo, simpanan_pokok, hutang, shu) VALUES (10, 3, 'Budi Santoso', 80000, 300000, 0, 150000)`)

	db.MustExec(`INSERT INTO barang (barang_id, nama_barang, stok, stok_toko, stok_gudang, pkm, harga_modal, harga_jual, updated_at) VALUES (53, 'Kopi', 20, 15, 5, 5, 2500, 3500, ?)`, now)
	db.MustExec(`INSERT INTO barang (barang_id, nama_barang, stok, stok_toko, stok_gudang, pkm, harga_modal, harga_jual, updated_at) VALUES (57, 'Gula sachet', 20, 15, 5, 5, 300, 500, ?)`, now)
	db.MustExec(`INSERT INTO barang (barang_id, nama_barang, stok, stok_toko, stok_gudang, pkm, harga_modal, harga_jual, updated_at) VALUES (40, 'Indomie Goreng', 30, 20, 10, 8, 3000, 4000, ?)`, now)
	db.MustExec(`INSERT INTO barang (barang_id, nama_barang, stok, stok_toko, stok_gudang, pkm, harga_modal, harga_jual, updated_at) VALUES (100, 'Rokok Surya 16', 10, 6, 4, 8, 30000, 35000, ?)`, now)

	return db
}

func setupRouter(db *sqlx.DB, userID int) *gin.Engine {
	gin.SetMode(gin.TestMode)
	r := gin.New()
	protected := r.Group("/")
	protected.Use(func(c *gin.Context) {
		c.Set("user_id", userID)
		c.Next()
	})

	anggotaRepo := repository.NewAnggotaRepo(db)
	anggotaSvc := service.NewAnggotaService(anggotaRepo)
	anggotaHandler := handler.NewAnggotaHandler(anggotaSvc)
	anggotaHandler.RegisterRoutes(protected)

	kasirRepo := repository.NewKasirRepo(db)
	kasirSvc := service.NewKasirService(kasirRepo)
	kasirHandler := handler.NewKasirHandler(kasirSvc)
	kasirHandler.RegisterRoutes(protected)

	return r
}

func doJSONReq(r *gin.Engine, method, path string, body interface{}) *httptest.ResponseRecorder {
	var buf bytes.Buffer
	if body != nil {
		_ = json.NewEncoder(&buf).Encode(body)
	}
	req := httptest.NewRequest(method, path, &buf)
	req.Header.Set("Content-Type", "application/json")
	w := httptest.NewRecorder()
	r.ServeHTTP(w, req)
	return w
}

func TestAnggotaEndpointsParity(t *testing.T) {
	db := setupTestDB(t)
	defer db.Close()

	// Member user_id = 3 (anggota_id = 10)
	r := setupRouter(db, 3)

	// 1. Role guard: anggota cannot hit kasir route
	w := doJSONReq(r, "GET", "/kasir/dashboard", nil)
	if w.Code != http.StatusForbidden {
		t.Fatalf("expected 403 for anggota on kasir route, got %d: %s", w.Code, w.Body.String())
	}

	// 2. Update profile: duplicate username -> 422
	w = doJSONReq(r, "POST", "/anggota/update-profile", map[string]string{"username": "taken_user"})
	if w.Code != http.StatusUnprocessableEntity {
		t.Fatalf("expected 422 on duplicate username, got %d: %s", w.Code, w.Body.String())
	}
	// Valid update profile -> 200
	w = doJSONReq(r, "POST", "/anggota/update-profile", map[string]string{"username": "budi_baru"})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on update-profile, got %d: %s", w.Code, w.Body.String())
	}

	// 3. Paket belanja returns 7 curated packages
	w = doJSONReq(r, "GET", "/anggota/paket-belanja", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on paket-belanja, got %d", w.Code)
	}
	var paketRes struct {
		Success bool `json:"success"`
		Data    []struct {
			ID          string `json:"id"`
			IsAvailable bool   `json:"is_available"`
		} `json:"data"`
	}
	if err := json.Unmarshal(w.Body.Bytes(), &paketRes); err != nil || len(paketRes.Data) != 7 {
		t.Fatalf("expected 7 packages, got %d (%v)", len(paketRes.Data), err)
	}

	// 4. Cek kelayakan before qualifying purchase -> is_eligible=false, final_withdrawal_limit=75000 (50% of 150000)
	w = doJSONReq(r, "GET", "/anggota/cek-kelayakan-tarik-tunai", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on cek-kelayakan, got %d", w.Code)
	}
	var eligRes struct {
		Success bool `json:"success"`
		Data    struct {
			IsEligible           bool    `json:"is_eligible"`
			FinalWithdrawalLimit float64 `json:"final_withdrawal_limit"`
			MaxKuotaTarikTunai   float64 `json:"max_kuota_tarik_tunai"`
			SaldoShu             float64 `json:"saldo_shu"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &eligRes)
	if eligRes.Data.IsEligible {
		t.Fatalf("expected ineligible before qualifying purchase")
	}
	if eligRes.Data.FinalWithdrawalLimit != 75000 || eligRes.Data.MaxKuotaTarikTunai != 75000 {
		t.Fatalf("expected limit 75000, got %.0f", eligRes.Data.FinalWithdrawalLimit)
	}

	// 5. Consent + online order with tarik tunai + bayar hutang
	w = doJSONReq(r, "POST", "/anggota/setujui-master-consent-shu", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on master consent, got %d", w.Code)
	}

	w = doJSONReq(r, "POST", "/anggota/transaksi", map[string]interface{}{
		"metode_pembayaran":    "cash",
		"sertakan_tarik_tunai": true,
		"tarik_tunai_nominal":  50000,
		"tarik_tunai_sumber":   "shu",
		"items": []map[string]interface{}{
			{"barang_id": 100, "jumlah": 1},
		},
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on anggota transaksi with tarik tunai, got %d: %s", w.Code, w.Body.String())
	}
	var trxRes struct {
		Success     bool   `json:"success"`
		TransaksiID int    `json:"transaksi_id"`
		TarikTunai  *struct {
			TarikID int `json:"tarik_id"`
		} `json:"tarik_tunai"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &trxRes)
	if !trxRes.Success || trxRes.TransaksiID == 0 || trxRes.TarikTunai == nil {
		t.Fatalf("expected transaksi_id and tarik_tunai, got %s", w.Body.String())
	}

	w = doJSONReq(r, "GET", "/anggota/transaksi?page=1", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on get histori transaksi, got %d", w.Code)
	}

	w = doJSONReq(r, "POST", "/anggota/bayar-hutang", map[string]interface{}{"jumlah": 10000})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on bayar-hutang, got %d", w.Code)
	}
}

func TestKasirEndpointsParity(t *testing.T) {
	db := setupTestDB(t)
	defer db.Close()

	// Seed a completed purchase > 25000 today for anggota_id=10
	loc := time.FixedZone("WIB", 7*3600)
	now := time.Now().In(loc).Format("2006-01-02 15:04:05")
	db.MustExec(`INSERT INTO transaksi (transaksi_id, anggota_id, kasir_id, total_harga, total_keuntungan, metode_pembayaran, status, created_at) VALUES (501, 10, 1, 35000, 5000, 'cash', 'selesai', ?)`, now)
	db.MustExec(`INSERT INTO transaksi_detail (transaksi_id, barang_id, jumlah, harga_satuan, subtotal, keuntungan) VALUES (501, 100, 1, 35000, 35000, 5000)`)

	rKasir := setupRouter(db, 1)
	rAnggota := setupRouter(db, 3)

	// 1. Kasir cek-kelayakan-tarik-tunai/:anggota_id
	w := doJSONReq(rKasir, "GET", "/kasir/cek-kelayakan-tarik-tunai/10", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on kasir cek-kelayakan, got %d: %s", w.Code, w.Body.String())
	}
	var kasirElig struct {
		Success bool `json:"success"`
		Data    struct {
			IsEligible           bool    `json:"is_eligible"`
			FinalWithdrawalLimit float64 `json:"final_withdrawal_limit"`
			HasQualifying        bool    `json:"has_qualifying_purchase"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &kasirElig)
	if !kasirElig.Data.IsEligible || !kasirElig.Data.HasQualifying || kasirElig.Data.FinalWithdrawalLimit != 75000 {
		t.Fatalf("unexpected kasir eligibility: %+v", kasirElig.Data)
	}

	// 2. Anggota ajukan tarik tunai without consent -> 422
	w = doJSONReq(rAnggota, "POST", "/anggota/ajukan-tarik-tunai", map[string]interface{}{
		"nominal":     50000,
		"sumber_dana": "shu",
	})
	if w.Code != http.StatusUnprocessableEntity {
		t.Fatalf("expected 422 without consent, got %d: %s", w.Code, w.Body.String())
	}

	// Ajukan with consent -> 200
	w = doJSONReq(rAnggota, "POST", "/anggota/ajukan-tarik-tunai", map[string]interface{}{
		"nominal":         50000,
		"sumber_dana":     "shu",
		"persetujuan_shu": true,
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on ajukan tarik tunai, got %d: %s", w.Code, w.Body.String())
	}
	var ajukanRes struct {
		Success bool `json:"success"`
		Data    struct {
			TarikID int `json:"tarik_id"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &ajukanRes)

	// 3. Kasir proses-tarik-tunai reject & approve
	w = doJSONReq(rKasir, "POST", "/kasir/proses-tarik-tunai", map[string]interface{}{
		"tarik_id":     ajukanRes.Data.TarikID,
		"action":       "reject",
		"alasan_tolak": "Stok uang habis",
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on reject tarik tunai, got %d: %s", w.Code, w.Body.String())
	}

	// Direct kasir tarik-tunai -> 200
	w = doJSONReq(rKasir, "POST", "/kasir/tarik-tunai", map[string]interface{}{
		"anggota_id":      10,
		"nominal":         25000,
		"sumber_dana":     "shu",
		"persetujuan_shu": true,
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on direct tarik-tunai, got %d: %s", w.Code, w.Body.String())
	}

	// Riwayat tarik tunai kasir -> 200 with 2 entries (1 rejected + 1 completed)
	w = doJSONReq(rKasir, "GET", "/kasir/riwayat-tarik-tunai", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on riwayat-tarik-tunai, got %d", w.Code)
	}
	var riwayatTT struct {
		Success bool          `json:"success"`
		Data    []interface{} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &riwayatTT)
	if len(riwayatTT.Data) != 2 {
		t.Fatalf("expected 2 riwayat tarik tunai rows, got %d", len(riwayatTT.Data))
	}

	// 4. Serah terima draft, create, reject 422, approve, active-shift-info
	w = doJSONReq(rKasir, "GET", "/kasir/serah-terima-draft", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on serah-terima-draft, got %d: %s", w.Code, w.Body.String())
	}
	var draftRes struct {
		Success bool `json:"success"`
		Data    struct {
			SaldoKasSistem float64 `json:"saldo_kas_sistem"`
			KasirList      []struct {
				UserID int `json:"user_id"`
			} `json:"kasir_list"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &draftRes)
	// 35000 cash in - 25000 tarik tunai = 10000
	if draftRes.Data.SaldoKasSistem != 10000 {
		t.Fatalf("expected saldo_kas_sistem 10000, got %.0f", draftRes.Data.SaldoKasSistem)
	}
	if len(draftRes.Data.KasirList) != 1 || draftRes.Data.KasirList[0].UserID != 2 {
		t.Fatalf("expected kasir_list [2], got %+v", draftRes.Data.KasirList)
	}

	// Create serah terima to kasir 2
	w = doJSONReq(rKasir, "POST", "/kasir/create-serah-terima", map[string]interface{}{
		"kasir_to": 2,
		"hasil_opname": map[string]interface{}{
			"uang_fisik":       10000,
			"saldo_kas_sistem": 10000,
			"items": []map[string]interface{}{
				{"barang_id": 100, "nama_barang": "Rokok Surya 16", "stok_aktual": 5, "stok_input": 5, "selisih": -1},
			},
		},
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on create-serah-terima, got %d: %s", w.Code, w.Body.String())
	}
	var createST struct {
		Data struct {
			SerahID int `json:"serah_id"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &createST)

	rKasir2 := setupRouter(db, 2)
	// Reject without alasan -> 422
	w = doJSONReq(rKasir2, "POST", "/kasir/reject-serah-terima", map[string]interface{}{
		"serah_id": createST.Data.SerahID,
		"alasan":   "",
	})
	if w.Code != http.StatusUnprocessableEntity {
		t.Fatalf("expected 422 on empty reject alasan, got %d", w.Code)
	}

	// Approve serah terima -> syncs stok_toko=5 & check active-shift-info
	w = doJSONReq(rKasir2, "POST", "/kasir/approve-serah-terima", map[string]interface{}{
		"serah_id": createST.Data.SerahID,
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on approve-serah-terima, got %d: %s", w.Code, w.Body.String())
	}
	w = doJSONReq(rKasir2, "GET", "/kasir/active-shift-info", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on active-shift-info, got %d", w.Code)
	}

	// 5. History transaksi with details and jenis_transaksi filter
	w = doJSONReq(rKasir, "POST", "/kasir/history-transaksi", map[string]interface{}{
		"jenis_transaksi": "cash",
		"page":            1,
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on history-transaksi, got %d", w.Code)
	}
	var histRes struct {
		Success bool `json:"success"`
		Data    struct {
			Total int `json:"total"`
			Data  []struct {
				Details []struct {
					DetailID int `json:"detail_id"`
				} `json:"details"`
			} `json:"data"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &histRes)
	if histRes.Data.Total != 1 || len(histRes.Data.Data[0].Details) != 1 || histRes.Data.Data[0].Details[0].DetailID == 0 {
		t.Fatalf("unexpected history-transaksi response: %s", w.Body.String())
	}

	// 6. Kasir buat-transaksi with sertakan_tarik_tunai
	w = doJSONReq(rKasir, "POST", "/kasir/buat-transaksi", map[string]interface{}{
		"anggota_id":           10,
		"metode_pembayaran":    "potong_tarik_tunai",
		"sertakan_tarik_tunai": true,
		"tarik_tunai_nominal":  50000,
		"tarik_tunai_sumber":   "shu",
		"persetujuan_shu":      true,
		"items": []map[string]interface{}{
			{"barang_id": 100, "jumlah": 1},
		},
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on buat-transaksi with tarik tunai, got %d: %s", w.Code, w.Body.String())
	}

	// 7. Anggota creates online order, kasir fetches pesanan-anggota & approves via simpan-transaksi-kasir
	w = doJSONReq(rAnggota, "POST", "/anggota/transaksi", map[string]interface{}{
		"metode_pembayaran": "ewallet",
		"items": []map[string]interface{}{
			{"barang_id": 40, "jumlah": 2},
		},
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on online order, got %d: %s", w.Code, w.Body.String())
	}
	var orderRes struct {
		TransaksiID int `json:"transaksi_id"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &orderRes)

	w = doJSONReq(rKasir, "GET", "/kasir/pesanan-anggota", nil)
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on pesanan-anggota, got %d", w.Code)
	}

	w = doJSONReq(rKasir, "POST", "/kasir/simpan-transaksi-kasir", map[string]interface{}{
		"transaksi": []map[string]interface{}{{"transaksi_id": orderRes.TransaksiID}},
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on simpan-transaksi-kasir, got %d: %s", w.Code, w.Body.String())
	}

	// 8. Approve pending tarik tunai ticket
	w = doJSONReq(rAnggota, "POST", "/anggota/ajukan-tarik-tunai", map[string]interface{}{
		"nominal":         20000,
		"sumber_dana":     "shu",
		"persetujuan_shu": true,
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on ajukan tarik tunai #2, got %d: %s", w.Code, w.Body.String())
	}
	var ajukan2 struct {
		Data struct {
			TarikID int `json:"tarik_id"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &ajukan2)

	w = doJSONReq(rKasir, "POST", "/kasir/proses-tarik-tunai", map[string]interface{}{
		"tarik_id": ajukan2.Data.TarikID,
		"action":   "approve",
	})
	if w.Code != http.StatusOK {
		t.Fatalf("expected 200 on approve tarik tunai, got %d: %s", w.Code, w.Body.String())
	}
	var approveReceipt struct {
		Success bool `json:"success"`
		Data    struct {
			SisaShu float64 `json:"sisa_shu"`
			Status  string  `json:"status"`
		} `json:"data"`
	}
	_ = json.Unmarshal(w.Body.Bytes(), &approveReceipt)
	if !approveReceipt.Success || approveReceipt.Data.Status != "completed" {
		t.Fatalf("expected completed receipt, got %s", w.Body.String())
	}
}
