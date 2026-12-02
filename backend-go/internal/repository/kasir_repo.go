package repository

import (
	"context"
	"database/sql"
	"encoding/json"
	"fmt"
	"math"
	"math/rand"
	"strings"
	"time"

	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/model"
)

type KasirRepo struct {
	db *sqlx.DB
}

func NewKasirRepo(db *sqlx.DB) *KasirRepo {
	ensureBarangGambarColumnDB(db)
	return &KasirRepo{db: db}
}

// IsKasirUser checks if user has role 'kasir' or an active 'kasir' jabatan (matches Laravel User::isKasir).
func (r *KasirRepo) IsKasirUser(userID int) (bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var role string
	err := r.db.GetContext(ctx, &role, `SELECT COALESCE(role, '') FROM users WHERE user_id = ?`, userID)
	if err != nil {
		return false, err
	}
	if role == "kasir" {
		return true, nil
	}

	var cnt int
	err = r.db.GetContext(ctx, &cnt, `
		SELECT COUNT(*) FROM jabatan_anggota
		WHERE user_id = ? AND role = 'kasir' AND status = 'aktif'
	`, userID)
	if err != nil {
		return false, nil
	}
	return cnt > 0, nil
}

func (r *KasirRepo) parseHasilOpname(ctx context.Context, raw *string, barangPrices map[int]float64) *model.HasilOpnameDTO {
	if raw == nil || strings.TrimSpace(*raw) == "" {
		return nil
	}
	s := strings.TrimSpace(*raw)

	var h model.HasilOpnameDTO
	if err := json.Unmarshal([]byte(s), &h); err != nil {
		var inner string
		if err2 := json.Unmarshal([]byte(s), &inner); err2 == nil {
			if err3 := json.Unmarshal([]byte(inner), &h); err3 != nil {
				return nil
			}
		} else {
			return nil
		}
	}

	if barangPrices == nil && len(h.Items) > 0 {
		barangPrices = make(map[int]float64)
		type pRow struct {
			BarangID  int     `db:"barang_id"`
			HargaJual float64 `db:"harga_jual"`
		}
		var rows []pRow
		_ = r.db.SelectContext(ctx, &rows, `SELECT barang_id, COALESCE(harga_jual, 0) as harga_jual FROM barang`)
		for _, pr := range rows {
			barangPrices[pr.BarangID] = pr.HargaJual
		}
	}

	if len(h.Items) > 0 {
		totalMinusNominal := 0.0
		barangSelisih := 0
		rokokKeywords := []string{"rokok", "samsu", "surya", "mild", "sampoerna", "camel", "djarum"}

		for i := range h.Items {
			it := &h.Items[i]
			if it.HargaJual == 0 && barangPrices != nil {
				if p, ok := barangPrices[it.BarangID]; ok {
					it.HargaJual = p
				}
			}
			if it.RiskBadge == nil || *it.RiskBadge == "" {
				nameLower := strings.ToLower(it.NamaBarang)
				isRokok := false
				for _, kw := range rokokKeywords {
					if strings.Contains(nameLower, kw) {
						isRokok = true
						break
					}
				}
				badge := "Cycle Count"
				if isRokok {
					badge = "Rokok"
				} else if it.Selisih != 0 {
					badge = "Riwayat Minus"
				}
				it.RiskBadge = &badge
			}
			if it.Selisih != 0 {
				barangSelisih++
			}
			it.SelisihNominal = float64(it.Selisih) * it.HargaJual
			if it.Selisih < 0 {
				totalMinusNominal += math.Abs(it.SelisihNominal)
			}
		}

		if h.Summary == nil {
			h.Summary = &model.OpnameSummaryDTO{}
		}
		h.Summary.BarangSelisih = barangSelisih
		h.Summary.TotalMinusNominal = totalMinusNominal
	}

	return &h
}

func (r *KasirRepo) calculateSaldoKasKasir(ctx context.Context, kasirID int) float64 {
	type handoverRow struct {
		SerahID     int     `db:"serah_id"`
		KasirFrom   int     `db:"kasir_from"`
		KasirTo     int     `db:"kasir_to"`
		HasilOpname *string `db:"hasil_opname"`
		CreatedAt   string  `db:"created_at"`
	}
	var lastHandover handoverRow
	err := r.db.GetContext(ctx, &lastHandover, `
		SELECT serah_id, kasir_from, kasir_to, hasil_opname, COALESCE(created_at, '') as created_at
		FROM serah_terima_kasir
		WHERE status = 'approved' AND (kasir_to = ? OR kasir_from = ?)
		ORDER BY created_at DESC, serah_id DESC
		LIMIT 1
	`, kasirID, kasirID)

	hasShift := err == nil && lastHandover.CreatedAt != ""
	shiftStart := lastHandover.CreatedAt

	startingBalance := 0.0
	if err == nil && lastHandover.KasirTo == kasirID {
		if parsed := r.parseHasilOpname(ctx, lastHandover.HasilOpname, nil); parsed != nil {
			startingBalance = parsed.UangFisik
		}
	}

	var cashInTrx float64
	if hasShift {
		_ = r.db.GetContext(ctx, &cashInTrx, `
			SELECT COALESCE(SUM(total_harga), 0) FROM transaksi
			WHERE kasir_id = ? AND status = 'selesai'
			  AND metode_pembayaran IN ('cash', 'tunai', 'potong_tarik_tunai')
			  AND created_at >= ?
		`, kasirID, shiftStart)
	} else {
		_ = r.db.GetContext(ctx, &cashInTrx, `
			SELECT COALESCE(SUM(total_harga), 0) FROM transaksi
			WHERE kasir_id = ? AND status = 'selesai'
			  AND metode_pembayaran IN ('cash', 'tunai', 'potong_tarik_tunai')
		`, kasirID)
	}

	var cashOutSetor float64
	if hasShift {
		_ = r.db.GetContext(ctx, &cashOutSetor, `
			SELECT COALESCE(SUM(nominal), 0) FROM setoran_kasir
			WHERE kasir_id = ? AND status = 'approved' AND created_at >= ?
		`, kasirID, shiftStart)
	} else {
		_ = r.db.GetContext(ctx, &cashOutSetor, `
			SELECT COALESCE(SUM(nominal), 0) FROM setoran_kasir
			WHERE kasir_id = ? AND status = 'approved'
		`, kasirID)
	}

	var cashDebtRepay float64
	if hasShift {
		_ = r.db.GetContext(ctx, &cashDebtRepay, `
			SELECT COALESCE(SUM(nominal), 0) FROM pembayaran_hutang
			WHERE kasir_id = ? AND status = 'approved' AND metode_pembayaran = 'cash' AND created_at >= ?
		`, kasirID, shiftStart)
	} else {
		_ = r.db.GetContext(ctx, &cashDebtRepay, `
			SELECT COALESCE(SUM(nominal), 0) FROM pembayaran_hutang
			WHERE kasir_id = ? AND status = 'approved' AND metode_pembayaran = 'cash'
		`, kasirID)
	}

	var cashWithdrawals float64
	if hasShift {
		_ = r.db.GetContext(ctx, &cashWithdrawals, `
			SELECT COALESCE(SUM(nominal), 0) FROM tarik_tunai
			WHERE kasir_id = ? AND status IN ('completed', 'approved') AND COALESCE(approved_at, created_at) >= ?
		`, kasirID, shiftStart)
	} else {
		_ = r.db.GetContext(ctx, &cashWithdrawals, `
			SELECT COALESCE(SUM(nominal), 0) FROM tarik_tunai
			WHERE kasir_id = ? AND status IN ('completed', 'approved')
		`, kasirID)
	}

	return startingBalance + cashInTrx + cashDebtRepay - cashWithdrawals - cashOutSetor
}

func (r *KasirRepo) getLatestIncomingShift(ctx context.Context, kasirID int) *model.ActiveShiftDetailDTO {
	type shiftRow struct {
		SerahID           int     `db:"serah_id"`
		KasirFromName     string  `db:"kasir_from_name"`
		KasirFromUsername string  `db:"kasir_from_username"`
		KasirToName       string  `db:"kasir_to_name"`
		KasirToUsername   string  `db:"kasir_to_username"`
		HasilOpname       *string `db:"hasil_opname"`
		CreatedAt         *string `db:"created_at"`
	}
	var sr shiftRow
	err := r.db.GetContext(ctx, &sr, `
		SELECT st.serah_id,
		       COALESCE(NULLIF(af.nama_lengkap, ''), uf.username, 'Kasir') as kasir_from_name,
		       COALESCE(uf.username, '') as kasir_from_username,
		       COALESCE(NULLIF(at.nama_lengkap, ''), ut.username, 'Anda') as kasir_to_name,
		       COALESCE(ut.username, '') as kasir_to_username,
		       st.hasil_opname, st.created_at
		FROM serah_terima_kasir st
		LEFT JOIN users uf ON uf.user_id = st.kasir_from
		LEFT JOIN anggota af ON af.user_id = st.kasir_from
		LEFT JOIN users ut ON ut.user_id = st.kasir_to
		LEFT JOIN anggota at ON at.user_id = st.kasir_to
		WHERE st.kasir_to = ? AND st.status = 'approved'
		ORDER BY st.created_at DESC, st.serah_id DESC
		LIMIT 1
	`, kasirID)
	if err != nil {
		return nil
	}

	return &model.ActiveShiftDetailDTO{
		SerahID:           sr.SerahID,
		KasirFromName:     sr.KasirFromName,
		KasirFromUsername: sr.KasirFromUsername,
		KasirToName:       sr.KasirToName,
		KasirToUsername:   sr.KasirToUsername,
		HasilOpname:       r.parseHasilOpname(ctx, sr.HasilOpname, nil),
		CreatedAt:         sr.CreatedAt,
	}
}

// GetDashboard mengambil ringkasan dashboard kasir
func (r *KasirRepo) GetDashboard(kasirID int) (*model.DashboardKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	todayStart := todayStartWIBString()
	todayEnd := nowWIB().Format("2006-01-02") + " 23:59:59"

	type DailyStat struct {
		TotalTransaksi int     `db:"total_transaksi"`
		TotalPenjualan float64 `db:"total_penjualan"`
	}
	var ds DailyStat
	_ = r.db.GetContext(ctx, &ds, `
		SELECT COUNT(*) as total_transaksi, COALESCE(SUM(total_harga), 0) as total_penjualan
		FROM transaksi
		WHERE kasir_id = ? AND status = 'selesai' AND created_at >= ? AND created_at <= ?
	`, kasirID, todayStart, todayEnd)

	var itemTerjual int
	if ds.TotalTransaksi > 0 {
		_ = r.db.GetContext(ctx, &itemTerjual, `
			SELECT COALESCE(SUM(d.jumlah), 0)
			FROM transaksi_detail d
			JOIN transaksi t ON t.transaksi_id = d.transaksi_id
			WHERE t.kasir_id = ? AND t.status = 'selesai' AND t.created_at >= ? AND t.created_at <= ?
		`, kasirID, todayStart, todayEnd)
	}

	var totalDilayani int
	_ = r.db.GetContext(ctx, &totalDilayani, `
		SELECT COUNT(*) FROM transaksi WHERE kasir_id = ? AND status = 'selesai'
	`, kasirID)

	saldoKas := r.calculateSaldoKasKasir(ctx, kasirID)

	var anggotaShu struct {
		AnggotaID int     `db:"anggota_id"`
		Shu       float64 `db:"shu"`
	}
	_ = r.db.GetContext(ctx, &anggotaShu, `
		SELECT anggota_id, COALESCE(shu, 0) as shu FROM anggota WHERE user_id = ? LIMIT 1
	`, kasirID)

	var shuBulanIni float64
	if anggotaShu.AnggotaID > 0 {
		now := nowWIB()
		startOfMonth := time.Date(now.Year(), now.Month(), 1, 0, 0, 0, 0, now.Location()).Format("2006-01-02 15:04:05")
		endOfMonth := time.Date(now.Year(), now.Month()+1, 0, 23, 59, 59, 0, now.Location()).Format("2006-01-02 15:04:05")
		_ = r.db.GetContext(ctx, &shuBulanIni, `
			SELECT COALESCE(SUM(shu_60_percent), 0)
			FROM shu_distribusi
			WHERE anggota_id = ? AND created_at >= ? AND created_at <= ?
		`, anggotaShu.AnggotaID, startOfMonth, endOfMonth)
	}

	var pendingSerahTerima int
	_ = r.db.GetContext(ctx, &pendingSerahTerima, `
		SELECT COUNT(*) FROM serah_terima_kasir WHERE kasir_to = ? AND status = 'pending'
	`, kasirID)

	var pendingPesanan int
	_ = r.db.GetContext(ctx, &pendingPesanan, `SELECT COUNT(*) FROM transaksi WHERE status = 'pending'`)

	var pendingHutang int
	_ = r.db.GetContext(ctx, &pendingHutang, `SELECT COUNT(*) FROM pembayaran_hutang WHERE status = 'pending'`)

	transaksiTerbaru, _ := r.GetTransaksiTerbaru(kasirID)
	activeShift := r.getLatestIncomingShift(ctx, kasirID)

	return &model.DashboardKasirDTO{
		TotalPendapatanHariIni:  ds.TotalPenjualan,
		TotalTransaksiHariIni:   ds.TotalTransaksi,
		TotalItemTerjualHariIni: itemTerjual,
		TotalTransaksiDilayani:  totalDilayani,
		SaldoKas:                saldoKas,
		Shu:                     anggotaShu.Shu,
		ShuBulanIni:             shuBulanIni,
		PendingSerahTerima:      pendingSerahTerima,
		PendingPesanan:          pendingPesanan,
		PendingHutang:           pendingHutang,
		TransaksiTerbaru:        transaksiTerbaru,
		ActiveShift:             activeShift,
	}, nil
}

// GetTransaksiTerbaru mengambil 10 transaksi terakhir kasir
func (r *KasirRepo) GetTransaksiTerbaru(kasirID int) ([]model.TransaksiTerbaruDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		TransaksiID      int     `db:"transaksi_id"`
		TotalHarga       float64 `db:"total_harga"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		Status           string  `db:"status"`
		CreatedAt        *string `db:"created_at"`
		NamaAnggota      *string `db:"nama_anggota"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT t.transaksi_id, COALESCE(t.total_harga, 0) as total_harga,
		       COALESCE(t.metode_pembayaran, 'cash') as metode_pembayaran,
		       COALESCE(t.status, 'selesai') as status,
		       t.created_at,
		       COALESCE(a.nama_lengkap, 'Non-Anggota') as nama_anggota
		FROM transaksi t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		WHERE t.kasir_id = ?
		ORDER BY t.created_at DESC, t.transaksi_id DESC
		LIMIT 10
	`, kasirID)
	if err != nil {
		return nil, err
	}

	list := make([]model.TransaksiTerbaruDTO, 0, len(rows))
	for _, row := range rows {
		list = append(list, model.TransaksiTerbaruDTO{
			ID:               row.TransaksiID,
			TransaksiID:      row.TransaksiID,
			CreatedAt:        row.CreatedAt,
			TotalHarga:       row.TotalHarga,
			MetodePembayaran: row.MetodePembayaran,
			Status:           row.Status,
			NamaAnggota:      row.NamaAnggota,
		})
	}

	return list, nil
}

// GetDataBarang mengambil barang aktif untuk POS
func (r *KasirRepo) GetDataBarang() ([]model.BarangKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		BarangID  int     `db:"barang_id"`
		Nama      string  `db:"nama_barang"`
		Gambar    *string `db:"gambar"`
		StokToko  int     `db:"stok_toko"`
		HargaJual float64 `db:"harga_jual"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT barang_id, COALESCE(nama_barang, '') as nama_barang, gambar, stok_toko, COALESCE(harga_jual, 0) as harga_jual
		FROM barang
		ORDER BY CASE WHEN stok_toko > 0 THEN 0 ELSE 1 END, nama_barang ASC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.BarangKasirDTO, 0, len(rows))
	for _, row := range rows {
		h := row.HargaJual
		list = append(list, model.BarangKasirDTO{
			BarangID:  row.BarangID,
			Nama:      row.Nama,
			Gambar:    row.Gambar,
			Stok:      row.StokToko,
			HargaJual: h,
			Harga:     &h,
		})
	}

	return list, nil
}

// GetPaketBelanja mengambil daftar paket belanja untuk kasir
func (r *KasirRepo) GetPaketBelanja(userID int) ([]model.PaketBelanjaDTO, *model.PaketBelanjaDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var anggotaID int
	var pAnggotaID *int
	if err := r.db.GetContext(ctx, &anggotaID, `SELECT anggota_id FROM anggota WHERE user_id = ? LIMIT 1`, userID); err == nil && anggotaID > 0 {
		pAnggotaID = &anggotaID
	}
	return buildPaketBelanja(ctx, r.db, pAnggotaID)
}

// GetAllAnggota mengambil seluruh data anggota untuk dropdown kasir
func (r *KasirRepo) GetAllAnggota() ([]model.AnggotaKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		AnggotaID     int     `db:"anggota_id"`
		UserID        int     `db:"user_id"`
		NamaLengkap   string  `db:"nama_lengkap"`
		Username      string  `db:"username"`
		Email         *string `db:"email"`
		Saldo         float64 `db:"saldo"`
		Hutang        float64 `db:"hutang"`
		Shu           float64 `db:"shu"`
		SimpananPokok float64 `db:"simpanan_pokok"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT a.anggota_id, COALESCE(a.user_id, 0) as user_id,
		       COALESCE(a.nama_lengkap, '') as nama_lengkap,
		       COALESCE(u.username, '') as username,
		       a.email,
		       COALESCE(a.saldo, 0) as saldo,
		       COALESCE(a.hutang, 0) as hutang,
		       COALESCE(a.shu, 0) as shu,
		       COALESCE(a.simpanan_pokok, 0) as simpanan_pokok
		FROM anggota a
		LEFT JOIN users u ON u.user_id = a.user_id
		ORDER BY a.nama_lengkap ASC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.AnggotaKasirDTO, 0, len(rows))
	for _, row := range rows {
		allowance := 0.0
		if row.SimpananPokok > 0 {
			allowance = 100000.0
		}
		limitHutang := 0.0
		if row.SimpananPokok > 0 {
			limitHutang = row.SimpananPokok + allowance
		}
		sisaLimit := math.Max(0, limitHutang-row.Hutang)
		nLengkap := row.NamaLengkap

		list = append(list, model.AnggotaKasirDTO{
			AnggotaID:       row.AnggotaID,
			UserID:          row.UserID,
			NamaLengkap:     row.NamaLengkap,
			Nama:            &nLengkap,
			Username:        row.Username,
			Email:           row.Email,
			Saldo:           row.Saldo,
			Hutang:          row.Hutang,
			Shu:             row.Shu,
			SimpananPokok:   row.SimpananPokok,
			AllowanceHutang: allowance,
			LimitHutang:     limitHutang,
			SisaLimitHutang: sisaLimit,
		})
	}

	return list, nil
}

// CariProfilAnggota mencari anggota by search term atau anggota_id
func (r *KasirRepo) CariProfilAnggota(search string, anggotaID *int) (*model.AnggotaKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		AnggotaID     int     `db:"anggota_id"`
		UserID        int     `db:"user_id"`
		NamaLengkap   string  `db:"nama_lengkap"`
		Username      string  `db:"username"`
		Email         *string `db:"email"`
		Saldo         float64 `db:"saldo"`
		Hutang        float64 `db:"hutang"`
		Shu           float64 `db:"shu"`
		SimpananPokok float64 `db:"simpanan_pokok"`
	}

	var row Row
	var err error

	if anggotaID != nil && *anggotaID > 0 {
		err = r.db.GetContext(ctx, &row, `
			SELECT a.anggota_id, COALESCE(a.user_id, 0) as user_id,
			       COALESCE(a.nama_lengkap, '') as nama_lengkap,
			       COALESCE(u.username, '') as username,
			       a.email,
			       COALESCE(a.saldo, 0) as saldo,
			       COALESCE(a.hutang, 0) as hutang,
			       COALESCE(a.shu, 0) as shu,
			       COALESCE(a.simpanan_pokok, 0) as simpanan_pokok
			FROM anggota a
			LEFT JOIN users u ON u.user_id = a.user_id
			WHERE a.anggota_id = ?
			LIMIT 1
		`, *anggotaID)
	} else {
		err = r.db.GetContext(ctx, &row, `
			SELECT a.anggota_id, COALESCE(a.user_id, 0) as user_id,
			       COALESCE(a.nama_lengkap, '') as nama_lengkap,
			       COALESCE(u.username, '') as username,
			       a.email,
			       COALESCE(a.saldo, 0) as saldo,
			       COALESCE(a.hutang, 0) as hutang,
			       COALESCE(a.shu, 0) as shu,
			       COALESCE(a.simpanan_pokok, 0) as simpanan_pokok
			FROM anggota a
			LEFT JOIN users u ON u.user_id = a.user_id
			WHERE a.nama_lengkap LIKE ? OR COALESCE(a.email, '') LIKE ? OR COALESCE(u.username, '') LIKE ?
			LIMIT 1
		`, "%"+search+"%", "%"+search+"%", "%"+search+"%")
	}

	if err != nil {
		if err == sql.ErrNoRows {
			return nil, model.NewAppError(404, "Anggota tidak ditemukan")
		}
		return nil, err
	}

	allowance := 0.0
	if row.SimpananPokok > 0 {
		allowance = 100000.0
	}
	limitHutang := 0.0
	if row.SimpananPokok > 0 {
		limitHutang = row.SimpananPokok + allowance
	}
	sisaLimit := math.Max(0, limitHutang-row.Hutang)
	nLengkap := row.NamaLengkap

	return &model.AnggotaKasirDTO{
		AnggotaID:       row.AnggotaID,
		UserID:          row.UserID,
		NamaLengkap:     row.NamaLengkap,
		Nama:            &nLengkap,
		Username:        row.Username,
		Email:           row.Email,
		Saldo:           row.Saldo,
		Hutang:          row.Hutang,
		Shu:             row.Shu,
		SimpananPokok:   row.SimpananPokok,
		AllowanceHutang: allowance,
		LimitHutang:     limitHutang,
		SisaLimitHutang: sisaLimit,
	}, nil
}

// BuatTransaksi memproses checkout kasir (100% parity with ProcessPosCheckoutAction)
func (r *KasirRepo) BuatTransaksi(kasirID int, req *model.BuatTransaksiRequest) (*model.BuatTransaksiResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	// Normalize duplicate barang_id lines preserving first-occurrence order
	order := make([]int, 0, len(req.Items))
	qtyMap := make(map[int]int)
	priceOverrideMap := make(map[int]*float64)
	for _, it := range req.Items {
		if _, exists := qtyMap[it.BarangID]; !exists {
			order = append(order, it.BarangID)
			priceOverrideMap[it.BarangID] = it.HargaSatuan
		}
		qtyMap[it.BarangID] += it.Jumlah
	}

	if req.AnggotaID == nil || *req.AnggotaID <= 0 {
		return nil, model.NewAppError(400, "Transaksi belanja wajib memilih Anggota Koperasi (semua transaksi khusus anggota).")
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	type ProcessedItem struct {
		BarangID    int
		Jumlah      int
		HargaSatuan float64
		Subtotal    float64
		Keuntungan  float64
	}
	processedItems := make([]ProcessedItem, 0, len(order))
	totalHarga := 0.0
	totalKeuntungan := 0.0

	for _, bID := range order {
		qty := qtyMap[bID]
		var b struct {
			BarangID   int     `db:"barang_id"`
			NamaBarang string  `db:"nama_barang"`
			StokToko   int     `db:"stok_toko"`
			StokGudang int     `db:"stok_gudang"`
			HargaModal float64 `db:"harga_modal"`
			HargaJual  float64 `db:"harga_jual"`
		}
		err := tx.GetContext(ctx, &b, `
			SELECT barang_id, COALESCE(nama_barang, '') as nama_barang, stok_toko, stok_gudang,
			       COALESCE(harga_modal, 0) as harga_modal,
			       COALESCE(harga_jual, 0) as harga_jual
			FROM barang WHERE barang_id = ?
		`, bID)
		if err != nil || b.StokToko < qty {
			return nil, model.NewAppError(400, fmt.Sprintf("Stok etalase tidak mencukupi untuk barang ID: %d", bID))
		}

		newToko := b.StokToko - qty
		newTotal := newToko + b.StokGudang
		if _, err := tx.ExecContext(ctx, `UPDATE barang SET stok_toko = ?, stok = ? WHERE barang_id = ?`, newToko, newTotal, bID); err != nil {
			return nil, err
		}

		hSatuan := b.HargaJual
		if ov := priceOverrideMap[bID]; ov != nil && *ov > 0 && b.HargaJual == 0 {
			hSatuan = *ov
		}
		subtotal := hSatuan * float64(qty)
		itemKeuntungan := (hSatuan - b.HargaModal) * float64(qty)

		totalHarga += subtotal
		totalKeuntungan += itemKeuntungan

		processedItems = append(processedItems, ProcessedItem{
			BarangID:    bID,
			Jumlah:      qty,
			HargaSatuan: hSatuan,
			Subtotal:    subtotal,
			Keuntungan:  itemKeuntungan,
		})
	}

	var anggota model.Anggota
	err = tx.GetContext(ctx, &anggota, `
		SELECT anggota_id, user_id, nama_lengkap,
		       COALESCE(saldo, 0) as saldo, COALESCE(hutang, 0) as hutang,
		       COALESCE(shu, 0) as shu, COALESCE(simpanan_pokok, 0) as simpanan_pokok,
		       persetujuan_shu_master_at
		FROM anggota WHERE anggota_id = ?
	`, *req.AnggotaID)
	if err != nil {
		return nil, model.NewAppError(400, "Data Anggota Koperasi tidak ditemukan.")
	}

	metode := req.MetodePembayaran
	if metode == "saldo" || metode == "e-wallet" {
		metode = "ewallet"
	}

	nowStr := nowWIBString()
	hasTarikTunai := req.SertakanTarikTunai != nil && *req.SertakanTarikTunai && req.TarikTunaiNominal != nil && *req.TarikTunaiNominal > 0
	var tarikTunaiData *model.PosTarikTunaiResultDTO
	var tarikID int64

	// Only deduct ewallet / add hutang when NOT settled via potong_tarik_tunai (prevents double-charge).
	if !hasTarikTunai {
		if metode == "ewallet" {
			if anggota.Saldo < totalHarga {
				return nil, model.NewAppError(400, fmt.Sprintf("Gagal: Saldo tidak mencukupi. Saldo tersedia: %s", formatRupiah(anggota.Saldo)))
			}
			anggota.Saldo -= totalHarga
			if _, err := tx.ExecContext(ctx, `UPDATE anggota SET saldo = ? WHERE anggota_id = ?`, anggota.Saldo, anggota.AnggotaID); err != nil {
				return nil, err
			}
		} else if metode == "hutang" {
			allowance := 0.0
			if anggota.SimpananPokok > 0 {
				allowance = 100000.0
			}
			limitHutang := 0.0
			if anggota.SimpananPokok > 0 {
				limitHutang = anggota.SimpananPokok + allowance
			}
			sisaLimit := math.Max(0, limitHutang-anggota.Hutang)
			if totalHarga > sisaLimit {
				return nil, model.NewAppError(400, fmt.Sprintf("Gagal: Total belanja %s melebihi sisa limit hutang %s", formatRupiah(totalHarga), formatRupiah(sisaLimit)))
			}
			anggota.Hutang += totalHarga
			if _, err := tx.ExecContext(ctx, `UPDATE anggota SET hutang = ? WHERE anggota_id = ?`, anggota.Hutang, anggota.AnggotaID); err != nil {
				return nil, err
			}
		}
	}

	if hasTarikTunai {
		nominalTarik := *req.TarikTunaiNominal
		sumberTarik := "shu"
		if req.TarikTunaiSumber != nil && *req.TarikTunaiSumber != "" {
			sumberTarik = *req.TarikTunaiSumber
		}

		if totalHarga <= 25000 {
			return nil, model.NewAppError(400, fmt.Sprintf("Syarat penarikan tunai: Total belanja saat ini harus lebih dari Rp 25.000 (Belanja saat ini: %s).", formatRupiah(totalHarga)))
		}
		if nominalTarik < totalHarga {
			kurang := totalHarga - nominalTarik
			return nil, model.NewAppError(400, fmt.Sprintf("Nominal penarikan tunai (%s) tidak mencukupi untuk menutup total belanja (%s). Kurang %s.", formatRupiah(nominalTarik), formatRupiah(totalHarga), formatRupiah(kurang)))
		}

		if sumberTarik == "shu" {
			elig := computeShuEligibility(anggota.Shu, anggota.Hutang, totalHarga)
			if nominalTarik > elig.FinalWithdrawalLimit {
				return nil, model.NewAppError(400, fmt.Sprintf("Nominal tarik tunai (%s) melebihi batas maksimal penarikan SHU %s.", formatRupiah(nominalTarik), formatRupiah(elig.FinalWithdrawalLimit)))
			}
			if nominalTarik > anggota.Shu {
				return nil, model.NewAppError(400, fmt.Sprintf("Saldo shu tidak mencukupi (Tersedia: %s).", formatRupiah(anggota.Shu)))
			}
		} else {
			maxPlafon := 100000.0
			if nominalTarik > maxPlafon {
				return nil, model.NewAppError(400, fmt.Sprintf("Nominal tarik tunai (%s) melebihi batas maksimal %s.", formatRupiah(nominalTarik), formatRupiah(maxPlafon)))
			}
			if nominalTarik > anggota.Saldo {
				return nil, model.NewAppError(400, fmt.Sprintf("Saldo saldo tidak mencukupi (Tersedia: %s).", formatRupiah(anggota.Saldo)))
			}
		}

		hasMasterConsent := anggota.PersetujuanShuMasterAt != nil && strings.TrimSpace(*anggota.PersetujuanShuMasterAt) != ""
		persetujuanReq := req.PersetujuanShu != nil && *req.PersetujuanShu
		if !hasMasterConsent && !persetujuanReq {
			return nil, model.NewAppError(400, "Wajib menyetujui ketentuan pemotongan SHU Hari Besar (Master Consent).")
		}
		if !hasMasterConsent {
			if _, err := tx.ExecContext(ctx, `
				UPDATE anggota SET persetujuan_shu_master_at = ?, persetujuan_shu_version = 'v1.0' WHERE anggota_id = ?
			`, nowStr, anggota.AnggotaID); err != nil {
				return nil, err
			}
		}

		if sumberTarik == "shu" {
			anggota.Shu -= nominalTarik
			if _, err := tx.ExecContext(ctx, `UPDATE anggota SET shu = ? WHERE anggota_id = ?`, anggota.Shu, anggota.AnggotaID); err != nil {
				return nil, err
			}
		} else {
			anggota.Saldo -= nominalTarik
			if _, err := tx.ExecContext(ctx, `UPDATE anggota SET saldo = ? WHERE anggota_id = ?`, anggota.Saldo, anggota.AnggotaID); err != nil {
				return nil, err
			}
		}

		uangBersih := nominalTarik - totalHarga
		kodePenarikan := fmt.Sprintf("TRK-%s-%04d", nowWIB().Format("060102"), rand.Intn(9000)+1000)
		ket := fmt.Sprintf("Tarik Tunai saat Belanja (Potong Belanja %s, Kas Diserahkan %s)", formatRupiah(totalHarga), formatRupiah(uangBersih))

		resTT, err := tx.ExecContext(ctx, `
			INSERT INTO tarik_tunai (kode_penarikan, kasir_id, anggota_id, nominal, status, sumber_dana, persetujuan_shu, approved_at, keterangan, created_at)
			VALUES (?, ?, ?, ?, 'completed', ?, 1, ?, ?, ?)
		`, kodePenarikan, kasirID, anggota.AnggotaID, nominalTarik, sumberTarik, nowStr, ket, nowStr)
		if err != nil {
			return nil, err
		}
		tarikID, _ = resTT.LastInsertId()

		tarikTunaiData = &model.PosTarikTunaiResultDTO{
			TarikID:              int(tarikID),
			KodePenarikan:        kodePenarikan,
			NominalTarik:         nominalTarik,
			PotongBelanja:        totalHarga,
			UangBersihDiserahkan: uangBersih,
			SumberDana:           sumberTarik,
			SisaShu:              anggota.Shu,
			SisaSaldo:            anggota.Saldo,
		}
		metode = "potong_tarik_tunai"
	}

	resTrx, err := tx.ExecContext(ctx, `
		INSERT INTO transaksi (anggota_id, kasir_id, total_harga, total_keuntungan, metode_pembayaran, status, created_at)
		VALUES (?, ?, ?, ?, ?, 'selesai', ?)
	`, anggota.AnggotaID, kasirID, totalHarga, totalKeuntungan, metode, nowStr)
	if err != nil {
		return nil, err
	}
	trxID64, _ := resTrx.LastInsertId()
	trxID := int(trxID64)

	if tarikTunaiData != nil && tarikID > 0 {
		if _, err := tx.ExecContext(ctx, `UPDATE tarik_tunai SET transaksi_id = ? WHERE tarik_id = ?`, trxID, tarikID); err != nil {
			return nil, err
		}
	}

	for _, it := range processedItems {
		if _, err := tx.ExecContext(ctx, `
			INSERT INTO transaksi_detail (transaksi_id, barang_id, jumlah, harga_satuan, subtotal, keuntungan)
			VALUES (?, ?, ?, ?, ?, ?)
		`, trxID, it.BarangID, it.Jumlah, it.HargaSatuan, it.Subtotal, it.Keuntungan); err != nil {
			return nil, err
		}
	}

	// SHU Distribution (60% Anggota, 10% Pengurus, 30% Cadangan Koperasi)
	if totalKeuntungan > 0 {
		shu60 := totalKeuntungan * 0.60
		shu10 := totalKeuntungan * 0.10
		shu30 := totalKeuntungan * 0.30

		if _, err := tx.ExecContext(ctx, `UPDATE anggota SET shu = shu + ? WHERE anggota_id = ?`, shu60, anggota.AnggotaID); err != nil {
			return nil, err
		}
		if tarikTunaiData != nil {
			tarikTunaiData.SisaShu += shu60
		}

		_, _ = tx.ExecContext(ctx, `
			INSERT INTO shu_distribusi (anggota_id, tahun, shu_60_percent, shu_10_percent, shu_30_percent, created_at)
			VALUES (?, ?, ?, ?, ?, ?)
		`, anggota.AnggotaID, nowWIB().Year(), shu60, shu10, shu30, nowStr)
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	msg := "Transaksi berhasil"
	if tarikTunaiData != nil {
		msg = fmt.Sprintf("Transaksi & Tarik Tunai Berhasil! Serahkan kas bersih sebesar %s ke pembeli.", formatRupiah(tarikTunaiData.UangBersihDiserahkan))
	}

	return &model.BuatTransaksiResponse{
		Success:         true,
		Message:         msg,
		TransaksiID:     &trxID,
		Total:           &totalHarga,
		TotalKeuntungan: &totalKeuntungan,
		TarikTunai:      tarikTunaiData,
	}, nil
}

// GetHistoryTransaksi mengambil daftar riwayat transaksi kasir dengan filter dan detail items
func (r *KasirRepo) GetHistoryTransaksi(kasirID int, req *model.HistoryTransaksiRequest) (*model.LaravelPaginatorDTO[model.RiwayatTransaksiDTO], error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	page := req.Page
	if page < 1 {
		page = 1
	}
	perPage := req.PerPage
	if perPage < 1 {
		perPage = 20
	}
	offset := (page - 1) * perPage

	whereParts := []string{"t.kasir_id = ?"}
	args := []interface{}{kasirID}

	if req.TanggalAwal != nil && strings.TrimSpace(*req.TanggalAwal) != "" {
		whereParts = append(whereParts, "DATE(t.created_at) >= ?")
		args = append(args, strings.TrimSpace(*req.TanggalAwal))
	}
	if req.TanggalAkhir != nil && strings.TrimSpace(*req.TanggalAkhir) != "" {
		whereParts = append(whereParts, "DATE(t.created_at) <= ?")
		args = append(args, strings.TrimSpace(*req.TanggalAkhir))
	}
	jenis := req.JenisTransaksi
	if (jenis == nil || strings.TrimSpace(*jenis) == "") && req.MetodePembayaran != nil {
		jenis = req.MetodePembayaran
	}
	if jenis != nil && strings.TrimSpace(*jenis) != "" {
		whereParts = append(whereParts, "t.metode_pembayaran = ?")
		args = append(args, strings.TrimSpace(*jenis))
	}
	if req.Status != nil && strings.TrimSpace(*req.Status) != "" {
		whereParts = append(whereParts, "t.status = ?")
		args = append(args, strings.TrimSpace(*req.Status))
	}
	if req.Search != nil && strings.TrimSpace(*req.Search) != "" {
		whereParts = append(whereParts, "(COALESCE(a.nama_lengkap, '') LIKE ? OR CAST(t.transaksi_id AS TEXT) LIKE ?)")
		q := "%" + strings.TrimSpace(*req.Search) + "%"
		args = append(args, q, q)
	}

	whereClause := "WHERE " + strings.Join(whereParts, " AND ")

	var total int
	countSQL := fmt.Sprintf(`SELECT COUNT(*) FROM transaksi t LEFT JOIN anggota a ON a.anggota_id = t.anggota_id %s`, whereClause)
	if err := r.db.GetContext(ctx, &total, countSQL, args...); err != nil {
		return nil, err
	}

	lastPage := int(math.Ceil(float64(total) / float64(perPage)))
	if lastPage < 1 {
		lastPage = 1
	}

	type TrxRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		AnggotaID        *int    `db:"anggota_id"`
		TotalHarga       float64 `db:"total_harga"`
		TotalKeuntungan  float64 `db:"total_keuntungan"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		Status           string  `db:"status"`
		CreatedAt        *string `db:"created_at"`
		NamaAnggota      *string `db:"nama_anggota"`
		NamaKasir        *string `db:"nama_kasir"`
	}

	querySQL := fmt.Sprintf(`
		SELECT t.transaksi_id, t.anggota_id,
		       COALESCE(t.total_harga, 0) as total_harga,
		       COALESCE(t.total_keuntungan, 0) as total_keuntungan,
		       COALESCE(t.metode_pembayaran, 'cash') as metode_pembayaran,
		       COALESCE(t.status, 'selesai') as status,
		       t.created_at,
		       a.nama_lengkap as nama_anggota,
		       u.username as nama_kasir
		FROM transaksi t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN users u ON u.user_id = t.kasir_id
		%s
		ORDER BY t.created_at DESC, t.transaksi_id DESC
		LIMIT ? OFFSET ?
	`, whereClause)
	queryArgs := append(append([]interface{}{}, args...), perPage, offset)

	var rows []TrxRow
	if err := r.db.SelectContext(ctx, &rows, querySQL, queryArgs...); err != nil {
		return nil, err
	}

	list := make([]model.RiwayatTransaksiDTO, 0, len(rows))
	for _, row := range rows {
		type detailRow struct {
			DetailID    int     `db:"detail_id"`
			BarangID    int     `db:"barang_id"`
			NamaBarang  string  `db:"nama_barang"`
			Jumlah      int     `db:"jumlah"`
			HargaSatuan float64 `db:"harga_satuan"`
			Subtotal    float64 `db:"subtotal"`
		}
		var dRows []detailRow
		_ = r.db.SelectContext(ctx, &dRows, `
			SELECT d.detail_id, d.barang_id,
			       COALESCE(b.nama_barang, 'Barang dihapus') as nama_barang,
			       COALESCE(d.jumlah, 0) as jumlah,
			       COALESCE(d.harga_satuan, 0) as harga_satuan,
			       COALESCE(d.subtotal, 0) as subtotal
			FROM transaksi_detail d
			LEFT JOIN barang b ON b.barang_id = d.barang_id
			WHERE d.transaksi_id = ?
		`, row.TransaksiID)

		details := make([]model.RiwayatTransaksiDetailDTO, 0, len(dRows))
		for _, d := range dRows {
			details = append(details, model.RiwayatTransaksiDetailDTO{
				DetailID:    d.DetailID,
				BarangID:    d.BarangID,
				NamaBarang:  d.NamaBarang,
				Jumlah:      d.Jumlah,
				HargaSatuan: d.HargaSatuan,
				Subtotal:    d.Subtotal,
			})
		}

		list = append(list, model.RiwayatTransaksiDTO{
			ID:               row.TransaksiID,
			TransaksiID:      row.TransaksiID,
			AnggotaID:        row.AnggotaID,
			Total:            row.TotalHarga,
			TotalHarga:       row.TotalHarga,
			TotalKeuntungan:  row.TotalKeuntungan,
			JenisTransaksi:   row.MetodePembayaran,
			MetodePembayaran: row.MetodePembayaran,
			Status:           row.Status,
			Tanggal:          row.CreatedAt,
			CreatedAt:        row.CreatedAt,
			NamaAnggota:      row.NamaAnggota,
			NamaKasir:        row.NamaKasir,
			Details:          details,
		})
	}

	return &model.LaravelPaginatorDTO[model.RiwayatTransaksiDTO]{
		CurrentPage: page,
		LastPage:    lastPage,
		Total:       total,
		PerPage:     perPage,
		Data:        list,
	}, nil
}

// SetorAdmin menyimpan setoran kasir ke admin
func (r *KasirRepo) SetorAdmin(kasirID int, nominal float64) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	_, err := r.db.ExecContext(ctx, `
		INSERT INTO setoran_kasir (kasir_id, nominal, status, created_at)
		VALUES (?, ?, 'pending', ?)
	`, kasirID, nominal, nowWIBString())
	return err
}

// GetRiwayatSetoran mengambil histori setoran kasir
func (r *KasirRepo) GetRiwayatSetoran(kasirID int) ([]model.SetoranKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		SetoranID  int     `db:"setoran_id"`
		KasirID    *int    `db:"kasir_id"`
		Nominal    float64 `db:"nominal"`
		Status     string  `db:"status"`
		ApprovedBy *int    `db:"approved_by"`
		CreatedAt  *string `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT setoran_id, kasir_id, COALESCE(nominal, 0) as nominal, status, approved_by, created_at
		FROM setoran_kasir
		WHERE kasir_id = ?
		ORDER BY created_at DESC, setoran_id DESC
	`, kasirID)
	if err != nil {
		return nil, err
	}

	list := make([]model.SetoranKasirDTO, 0, len(rows))
	for _, row := range rows {
		list = append(list, model.SetoranKasirDTO{
			SetoranID:  row.SetoranID,
			ID:         row.SetoranID,
			KasirID:    row.KasirID,
			Nominal:    row.Nominal,
			Status:     row.Status,
			ApprovedBy: row.ApprovedBy,
			CreatedAt:  row.CreatedAt,
		})
	}

	return list, nil
}

// GetDaftarKasir mengambil daftar user kasir untuk tujuan serah terima
func (r *KasirRepo) GetDaftarKasir() ([]model.DaftarKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		UserID      int    `db:"user_id"`
		Username    string `db:"username"`
		NamaLengkap string `db:"nama_lengkap"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT DISTINCT u.user_id, COALESCE(u.username, '') as username,
		       COALESCE(NULLIF(a.nama_lengkap, ''), u.username, '') as nama_lengkap
		FROM users u
		LEFT JOIN anggota a ON a.user_id = u.user_id
		WHERE u.role = 'kasir'
		   OR u.user_id IN (SELECT user_id FROM jabatan_anggota WHERE role = 'kasir' AND status = 'aktif')
		ORDER BY u.username ASC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.DaftarKasirDTO, 0, len(rows))
	for _, row := range rows {
		list = append(list, model.DaftarKasirDTO{
			UserID:      row.UserID,
			Username:    row.Username,
			NamaLengkap: row.NamaLengkap,
		})
	}

	return list, nil
}

// GetSerahTerimaDraft menyusun draft serah terima shift kasir (CalculateSerahTerimaDraftAction)
func (r *KasirRepo) GetSerahTerimaDraft(kasirID int) (*model.SerahTerimaDraftDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	allKasir, err := r.GetDaftarKasir()
	if err != nil {
		return nil, err
	}
	kasirList := make([]model.DaftarKasirDTO, 0, len(allKasir))
	for _, k := range allKasir {
		if k.UserID != kasirID {
			kasirList = append(kasirList, k)
		}
	}

	type barangRow struct {
		BarangID   int     `db:"barang_id"`
		NamaBarang string  `db:"nama_barang"`
		StokToko   int     `db:"stok_toko"`
		StokGudang int     `db:"stok_gudang"`
		Pkm        int     `db:"pkm"`
		HargaJual  float64 `db:"harga_jual"`
		UpdatedAt  *string `db:"updated_at"`
	}
	var bRows []barangRow
	err = r.db.SelectContext(ctx, &bRows, `
		SELECT barang_id, COALESCE(nama_barang, '') as nama_barang,
		       COALESCE(stok_toko, 0) as stok_toko,
		       COALESCE(stok_gudang, 0) as stok_gudang,
		       COALESCE(pkm, 1) as pkm,
		       COALESCE(harga_jual, 0) as harga_jual,
		       updated_at
		FROM barang
		ORDER BY nama_barang ASC
	`)
	if err != nil {
		return nil, err
	}

	rokokKeywords := []string{"rokok", "sampoerna", "surya", "marlboro", "gudang garam", "magnum", "djarum", "camel", "esse", "filter", "kretek", "mild", "samsu"}
	threeDaysAgo := nowWIB().AddDate(0, 0, -3)

	cycleItems := make([]model.CycleCountBarangDTO, 0, len(bRows))
	allItems := make([]model.CycleCountBarangDTO, 0, len(bRows))

	for _, b := range bRows {
		nameLower := strings.ToLower(b.NamaBarang)
		isRokok := false
		for _, kw := range rokokKeywords {
			if strings.Contains(nameLower, kw) {
				isRokok = true
				break
			}
		}

		pkmVal := b.Pkm
		if pkmVal <= 0 {
			pkmVal = 1
		}

		var badge, reason string
		if isRokok {
			badge = "Rokok"
			reason = fmt.Sprintf("PKM Toko: %d pcs (Risiko Rokok)", pkmVal)
		} else if b.StokToko < pkmVal {
			badge = "Perlu Restock"
			reason = fmt.Sprintf("PKM Toko: %d pcs (Stok Toko < PKM)", pkmVal)
		} else {
			badge = "Display Toko"
			reason = fmt.Sprintf("PKM Toko 4 Hari: %d pcs", pkmVal)
		}

		isZeroStock := b.StokToko <= 0 && b.StokGudang <= 0
		isOldZero := false
		if isZeroStock {
			if b.UpdatedAt == nil || strings.TrimSpace(*b.UpdatedAt) == "" {
				isOldZero = true
			} else {
				raw := strings.TrimSpace(*b.UpdatedAt)
				if len(raw) >= 19 {
					if parsed, err := time.ParseInLocation("2006-01-02 15:04:05", raw[:19], wibLocation); err == nil {
						isOldZero = parsed.Before(threeDaysAgo)
					} else if parsedISO, errISO := time.Parse(time.RFC3339, raw); errISO == nil {
						isOldZero = parsedISO.Before(threeDaysAgo)
					}
				}
			}
		}

		dto := model.CycleCountBarangDTO{
			BarangID:        b.BarangID,
			NamaBarang:      b.NamaBarang,
			StokToko:        b.StokToko,
			StokGudang:      b.StokGudang,
			Pkm:             pkmVal,
			HargaJual:       b.HargaJual,
			UpdatedAt:       b.UpdatedAt,
			RiskBadge:       &badge,
			AuditReason:     &reason,
			IsHiddenDefault: isOldZero,
		}
		allItems = append(allItems, dto)
		if !isOldZero {
			cycleItems = append(cycleItems, dto)
		}
	}

	saldoKasSistem := r.calculateSaldoKasKasir(ctx, kasirID)

	type pendingCashRow struct {
		Count   int     `db:"cnt"`
		Nominal float64 `db:"nom"`
	}
	var pCash pendingCashRow
	_ = r.db.GetContext(ctx, &pCash, `
		SELECT COUNT(*) as cnt, COALESCE(SUM(total_harga), 0) as nom
		FROM transaksi
		WHERE status = 'pending' AND metode_pembayaran IN ('cash', 'tunai')
	`)
	var totalPending int
	_ = r.db.GetContext(ctx, &totalPending, `SELECT COUNT(*) FROM transaksi WHERE status = 'pending'`)

	return &model.SerahTerimaDraftDTO{
		KasirList:       kasirList,
		SaldoKasSistem:  saldoKasSistem,
		CycleCountItems: cycleItems,
		AllItems:        allItems,
		PendingCashOrders: &model.PendingCashOrdersDTO{
			Count:             pCash.Count,
			Nominal:           pCash.Nominal,
			TotalPendingCount: totalPending,
		},
	}, nil
}

// GetActiveShiftInfo mengambil info shift aktif & apakah ada outgoing serah terima pending
func (r *KasirRepo) GetActiveShiftInfo(kasirID int) (*model.ActiveShiftInfoDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	latestIncoming := r.getLatestIncomingShift(ctx, kasirID)
	var pendingOut int
	_ = r.db.GetContext(ctx, &pendingOut, `
		SELECT COUNT(*) FROM serah_terima_kasir WHERE kasir_from = ? AND status = 'pending'
	`, kasirID)

	return &model.ActiveShiftInfoDTO{
		LatestIncoming:     latestIncoming,
		HasPendingOutgoing: pendingOut > 0,
	}, nil
}

// GetSerahTerimaForMe mengambil daftar serah terima kasir masuk / keluar
func (r *KasirRepo) GetSerahTerimaForMe(kasirID int, filterType string, page, perPage int) (*model.LaravelPaginatorDTO[model.SerahTerimaDTO], error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if page < 1 {
		page = 1
	}
	if perPage < 1 {
		perPage = 15
	}
	offset := (page - 1) * perPage

	var whereClause string
	var args []interface{}
	switch filterType {
	case "pending":
		whereClause = "WHERE st.kasir_to = ? AND st.status = 'pending'"
		args = []interface{}{kasirID}
	case "history":
		whereClause = "WHERE (st.kasir_to = ? OR st.kasir_from = ?) AND st.status != 'pending'"
		args = []interface{}{kasirID, kasirID}
	default:
		whereClause = "WHERE (st.kasir_to = ? OR st.kasir_from = ?)"
		args = []interface{}{kasirID, kasirID}
	}

	var total int
	if err := r.db.GetContext(ctx, &total, `SELECT COUNT(*) FROM serah_terima_kasir st `+whereClause, args...); err != nil {
		return nil, err
	}

	lastPage := int(math.Ceil(float64(total) / float64(perPage)))
	if lastPage < 1 {
		lastPage = 1
	}

	type Row struct {
		SerahID           int     `db:"serah_id"`
		KasirFrom         int     `db:"kasir_from"`
		KasirTo           int     `db:"kasir_to"`
		Status            string  `db:"status"`
		HasilOpname       *string `db:"hasil_opname"`
		AlasanPenolakan   *string `db:"alasan_penolakan"`
		CreatedAt         *string `db:"created_at"`
		KasirFromName     string  `db:"kasir_from_name"`
		KasirFromUsername string  `db:"kasir_from_username"`
		KasirToName       string  `db:"kasir_to_name"`
		KasirToUsername   string  `db:"kasir_to_username"`
	}

	querySQL := fmt.Sprintf(`
		SELECT st.serah_id, st.kasir_from, st.kasir_to, st.status,
		       st.hasil_opname, st.alasan_penolakan, st.created_at,
		       COALESCE(NULLIF(af.nama_lengkap, ''), uf.username, '') as kasir_from_name,
		       COALESCE(uf.username, '') as kasir_from_username,
		       COALESCE(NULLIF(at.nama_lengkap, ''), ut.username, '') as kasir_to_name,
		       COALESCE(ut.username, '') as kasir_to_username
		FROM serah_terima_kasir st
		LEFT JOIN users uf ON uf.user_id = st.kasir_from
		LEFT JOIN anggota af ON af.user_id = st.kasir_from
		LEFT JOIN users ut ON ut.user_id = st.kasir_to
		LEFT JOIN anggota at ON at.user_id = st.kasir_to
		%s
		ORDER BY st.created_at DESC, st.serah_id DESC
		LIMIT ? OFFSET ?
	`, whereClause)
	qArgs := append(append([]interface{}{}, args...), perPage, offset)

	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, querySQL, qArgs...); err != nil {
		return nil, err
	}

	barangPrices := make(map[int]float64)
	type priceRow struct {
		BarangID  int     `db:"barang_id"`
		HargaJual float64 `db:"harga_jual"`
	}
	var pRows []priceRow
	_ = r.db.SelectContext(ctx, &pRows, `SELECT barang_id, COALESCE(harga_jual, 0) as harga_jual FROM barang`)
	for _, pr := range pRows {
		barangPrices[pr.BarangID] = pr.HargaJual
	}

	list := make([]model.SerahTerimaDTO, 0, len(rows))
	for _, row := range rows {
		parsedOpname := r.parseHasilOpname(ctx, row.HasilOpname, barangPrices)
		list = append(list, model.SerahTerimaDTO{
			SerahID:           row.SerahID,
			SerahTerimaID:     row.SerahID,
			KasirFrom:         row.KasirFrom,
			KasirTo:           row.KasirTo,
			KasirFromName:     row.KasirFromName,
			KasirFromUsername: row.KasirFromUsername,
			KasirToName:       row.KasirToName,
			KasirToUsername:   row.KasirToUsername,
			HasilOpname:       parsedOpname,
			Status:            row.Status,
			AlasanPenolakan:   row.AlasanPenolakan,
			CreatedAt:         row.CreatedAt,
		})
	}

	return &model.LaravelPaginatorDTO[model.SerahTerimaDTO]{
		CurrentPage: page,
		LastPage:    lastPage,
		Total:       total,
		PerPage:     perPage,
		Data:        list,
	}, nil
}

// CreateSerahTerima membuat draft penyerahan shift kasir
func (r *KasirRepo) CreateSerahTerima(kasirFrom int, req *model.CreateSerahTerimaRequest) (*model.CreateSerahTerimaDataDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var opname interface{}
	if req.HasilOpname != nil {
		opname = req.HasilOpname
	} else {
		uangFisik := 0.0
		if req.UangFisik != nil {
			uangFisik = *req.UangFisik
		}
		catatan := ""
		if req.Catatan != nil {
			catatan = *req.Catatan
		}
		items := req.Items
		if items == nil {
			items = []model.OpnameItemDTO{}
		}
		ts := nowWIBString()
		opname = &model.HasilOpnameDTO{
			UangFisik: uangFisik,
			Catatan:   &catatan,
			Items:     items,
			Timestamp: &ts,
		}
	}

	b, err := json.Marshal(opname)
	if err != nil {
		return nil, err
	}

	nowStr := nowWIBString()
	res, err := r.db.ExecContext(ctx, `
		INSERT INTO serah_terima_kasir (kasir_from, kasir_to, hasil_opname, status, created_at, updated_at)
		VALUES (?, ?, ?, 'pending', ?, ?)
	`, kasirFrom, req.KasirTo, string(b), nowStr, nowStr)
	if err != nil {
		return nil, err
	}

	id, _ := res.LastInsertId()
	return &model.CreateSerahTerimaDataDTO{
		SerahID:       int(id),
		SerahTerimaID: int(id),
	}, nil
}

// ApproveSerahTerima menyetujui penerimaan shift kasir dan sinkronisasi stok fisik (ApproveSerahTerimaAction)
func (r *KasirRepo) ApproveSerahTerima(serahID, kasirTo int) error {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	var st struct {
		SerahID     int     `db:"serah_id"`
		Status      string  `db:"status"`
		HasilOpname *string `db:"hasil_opname"`
	}
	err = tx.GetContext(ctx, &st, `
		SELECT serah_id, status, hasil_opname
		FROM serah_terima_kasir
		WHERE serah_id = ? AND kasir_to = ?
	`, serahID, kasirTo)
	if err != nil || st.Status != "pending" {
		return model.NewAppError(400, "Data tidak valid atau sudah diproses")
	}

	if _, err := tx.ExecContext(ctx, `
		UPDATE serah_terima_kasir
		SET status = 'approved', updated_at = ?
		WHERE serah_id = ? AND kasir_to = ? AND status = 'pending'
	`, nowWIBString(), serahID, kasirTo); err != nil {
		return err
	}

	if st.HasilOpname != nil && strings.TrimSpace(*st.HasilOpname) != "" {
		if parsed := r.parseHasilOpname(ctx, st.HasilOpname, nil); parsed != nil {
			for _, it := range parsed.Items {
				if it.BarangID > 0 {
					targetStock := it.StokAktual
					if targetStock < 0 {
						targetStock = 0
					}
					var stokGudang int
					if err := tx.GetContext(ctx, &stokGudang, `SELECT COALESCE(stok_gudang, 0) FROM barang WHERE barang_id = ?`, it.BarangID); err == nil {
						_, _ = tx.ExecContext(ctx, `
							UPDATE barang SET stok_toko = ?, stok = ? WHERE barang_id = ?
						`, targetStock, targetStock+stokGudang, it.BarangID)
					}
				}
			}
		}
	}

	return tx.Commit()
}

// RejectSerahTerima menolak penerimaan shift kasir
func (r *KasirRepo) RejectSerahTerima(serahID, kasirTo int, alasan string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	res, err := r.db.ExecContext(ctx, `
		UPDATE serah_terima_kasir
		SET status = 'rejected', alasan_penolakan = ?, updated_at = ?
		WHERE serah_id = ? AND kasir_to = ? AND status = 'pending'
	`, alasan, nowWIBString(), serahID, kasirTo)
	if err != nil {
		return err
	}
	affected, _ := res.RowsAffected()
	if affected == 0 {
		return model.NewAppError(400, "Data tidak valid atau sudah diproses")
	}
	return nil
}

// CekKelayakanTarikTunai mengevaluasi kelayakan tarik tunai anggota tertentu (untuk kasir)
func (r *KasirRepo) CekKelayakanTarikTunai(anggotaID int) (*model.KasirKelayakanTarikTunaiDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var anggota model.Anggota
	err := r.db.GetContext(ctx, &anggota, `
		SELECT anggota_id, nama_lengkap, COALESCE(saldo, 0) as saldo,
		       COALESCE(shu, 0) as shu, COALESCE(hutang, 0) as hutang
		FROM anggota WHERE anggota_id = ?
	`, anggotaID)
	if err != nil {
		if err == sql.ErrNoRows {
			return nil, model.NewAppError(404, "Anggota tidak ditemukan")
		}
		return nil, err
	}

	todayStart := todayStartWIBString()
	type trxRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		TotalHarga       float64 `db:"total_harga"`
		MetodePembayaran *string `db:"metode_pembayaran"`
		CreatedAt        *string `db:"created_at"`
	}
	var pRows []trxRow
	_ = r.db.SelectContext(ctx, &pRows, `
		SELECT transaksi_id, COALESCE(total_harga, 0) as total_harga, metode_pembayaran, created_at
		FROM transaksi
		WHERE anggota_id = ? AND status = 'selesai' AND created_at >= ? AND total_harga > 25000
		ORDER BY created_at DESC
	`, anggotaID, todayStart)

	qualifyingBelanja := 0.0
	todayTransactions := make([]model.TransaksiValidHariIniDTO, 0, len(pRows))
	for _, p := range pRows {
		if p.TotalHarga > qualifyingBelanja {
			qualifyingBelanja = p.TotalHarga
		}
		todayTransactions = append(todayTransactions, model.TransaksiValidHariIniDTO{
			TransaksiID:      p.TransaksiID,
			TotalHarga:       p.TotalHarga,
			MetodePembayaran: p.MetodePembayaran,
			CreatedAt:        p.CreatedAt,
		})
	}
	hasQualifyingPurchase := len(todayTransactions) > 0

	elig := computeShuEligibility(anggota.Shu, anggota.Hutang, qualifyingBelanja)
	namaLengkap := ""
	if anggota.NamaLengkap != nil {
		namaLengkap = *anggota.NamaLengkap
	}

	return &model.KasirKelayakanTarikTunaiDTO{
		AnggotaID:             anggota.AnggotaID,
		NamaLengkap:           namaLengkap,
		SaldoEwallet:          anggota.Saldo,
		SaldoShu:              anggota.Shu,
		Hutang:                anggota.Hutang,
		TransaksiValidHariIni: todayTransactions,
		HasQualifyingPurchase: hasQualifyingPurchase,
		MinBelanjaRequired:    25000,
		EligibleShu:           elig.EligibleShu,
		RawWithdrawalLimit:    elig.RawWithdrawalLimit,
		PreRoundLimit:         elig.PreRoundLimit,
		FinalWithdrawalLimit:  elig.FinalWithdrawalLimit,
		MaxKuotaTarikTunai:    elig.FinalWithdrawalLimit,
		MaxShuWithdrawal:      elig.FinalWithdrawalLimit,
		IsEligible:            elig.IsEligible,
		IneligibleReasons:     elig.IneligibleReasons,
	}, nil
}

// GetAntreanTarikTunai mengambil antrean pengajuan tarik tunai anggota
func (r *KasirRepo) GetAntreanTarikTunai() ([]model.AntreanTarikTunaiDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		TarikID        int      `db:"tarik_id"`
		KodePenarikan  string   `db:"kode_penarikan"`
		AnggotaID      int      `db:"anggota_id"`
		NamaAnggota    string   `db:"nama_lengkap"`
		Nominal        float64  `db:"nominal"`
		SumberDana     string   `db:"sumber_dana"`
		TransaksiID    *int     `db:"transaksi_id"`
		BelanjaNominal *float64 `db:"belanja_nominal"`
		Keterangan     *string  `db:"keterangan"`
		Status         string   `db:"status"`
		CreatedAt      string   `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT t.tarik_id, COALESCE(t.kode_penarikan, '') as kode_penarikan, t.anggota_id,
		       COALESCE(a.nama_lengkap, 'Anggota') as nama_lengkap,
		       COALESCE(t.nominal, 0) as nominal, t.sumber_dana,
		       t.transaksi_id, trx.total_harga as belanja_nominal,
		       t.keterangan, t.status,
		       COALESCE(t.created_at, '') as created_at
		FROM tarik_tunai t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN transaksi trx ON trx.transaksi_id = t.transaksi_id
		WHERE t.status = 'pending' AND (trx.transaksi_id IS NULL OR trx.status != 'pending')
		ORDER BY t.created_at ASC, t.tarik_id ASC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.AntreanTarikTunaiDTO, 0, len(rows))
	for _, row := range rows {
		bNom := 0.0
		if row.BelanjaNominal != nil {
			bNom = *row.BelanjaNominal
		}
		list = append(list, model.AntreanTarikTunaiDTO{
			TarikID:        row.TarikID,
			KodePenarikan:  row.KodePenarikan,
			AnggotaID:      row.AnggotaID,
			NamaAnggota:    row.NamaAnggota,
			Nominal:        row.Nominal,
			SumberDana:     row.SumberDana,
			TransaksiID:    row.TransaksiID,
			BelanjaNominal: bNom,
			Keterangan:     row.Keterangan,
			Status:         row.Status,
			CreatedAt:      row.CreatedAt,
		})
	}

	return list, nil
}

// ProsesTarikTunai mengeksekusi approve/reject tiket penarikan tunai (ProsesTarikTunaiAction)
func (r *KasirRepo) ProsesTarikTunai(kasirID int, req *model.ProsesTarikTunaiRequest) (string, *model.TarikTunaiReceiptDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return "", nil, err
	}
	defer tx.Rollback()

	var t struct {
		TarikID       int     `db:"tarik_id"`
		KodePenarikan string  `db:"kode_penarikan"`
		AnggotaID     int     `db:"anggota_id"`
		Nominal       float64 `db:"nominal"`
		SumberDana    string  `db:"sumber_dana"`
		TransaksiID   *int    `db:"transaksi_id"`
		Status        string  `db:"status"`
		CreatedAt     *string `db:"created_at"`
	}
	err = tx.GetContext(ctx, &t, `
		SELECT tarik_id, COALESCE(kode_penarikan, '') as kode_penarikan, anggota_id,
		       COALESCE(nominal, 0) as nominal, sumber_dana, transaksi_id, status, created_at
		FROM tarik_tunai WHERE tarik_id = ?
	`, req.TarikID)
	if err != nil || t.Status != "pending" {
		return "", nil, model.NewAppError(400, "Tiket penarikan tidak valid atau sudah diproses.")
	}
	if t.TransaksiID != nil {
		var trxStatus string
		if errTrx := tx.GetContext(ctx, &trxStatus, `SELECT status FROM transaksi WHERE transaksi_id = ?`, *t.TransaksiID); errTrx == nil && trxStatus == "pending" {
			return "", nil, model.NewAppError(400, "Tiket penarikan ini terikat pesanan belanja pending. Proses melalui menu Pesanan Anggota.")
		}
	}

	var anggota struct {
		NamaLengkap string  `db:"nama_lengkap"`
		Hutang      float64 `db:"hutang"`
		Shu         float64 `db:"shu"`
		Saldo       float64 `db:"saldo"`
	}
	err = tx.GetContext(ctx, &anggota, `
		SELECT COALESCE(nama_lengkap, '') as nama_lengkap,
		       COALESCE(hutang, 0) as hutang,
		       COALESCE(shu, 0) as shu,
		       COALESCE(saldo, 0) as saldo
		FROM anggota WHERE anggota_id = ?
	`, t.AnggotaID)
	if err != nil {
		return "", nil, model.NewAppError(400, "Data anggota tidak ditemukan.")
	}

	nowStr := nowWIBString()

	if req.Action == "reject" {
		alasan := "Ditolak oleh kasir toko."
		if req.AlasanTolak != nil && strings.TrimSpace(*req.AlasanTolak) != "" {
			alasan = strings.TrimSpace(*req.AlasanTolak)
		}
		if _, err := tx.ExecContext(ctx, `
			UPDATE tarik_tunai
			SET status = 'rejected', kasir_id = ?, alasan_tolak = ?, updated_at = ?
			WHERE tarik_id = ?
		`, kasirID, alasan, nowStr, req.TarikID); err != nil {
			return "", nil, err
		}
		if err := tx.Commit(); err != nil {
			return "", nil, err
		}
		return "Tiket penarikan tunai berhasil ditolak.", nil, nil
	}

	// 1. Re-verify debt at approval time
	if anggota.Hutang > 0 {
		return "", nil, model.NewAppError(400, fmt.Sprintf("Penarikan dibatalkan: Anggota masih memiliki saldo hutang belanja sebesar %s.", formatRupiah(anggota.Hutang)))
	}

	// 2. Verify & deduct funds
	if t.SumberDana == "shu" {
		if anggota.Shu < t.Nominal {
			return "", nil, model.NewAppError(400, fmt.Sprintf("Saldo SHU anggota tidak mencukupi (Tersedia: %s).", formatRupiah(anggota.Shu)))
		}
		anggota.Shu -= t.Nominal
		if _, err := tx.ExecContext(ctx, `UPDATE anggota SET shu = ? WHERE anggota_id = ?`, anggota.Shu, t.AnggotaID); err != nil {
			return "", nil, err
		}
	} else {
		if anggota.Saldo < t.Nominal {
			return "", nil, model.NewAppError(400, fmt.Sprintf("Saldo E-Wallet anggota tidak mencukupi (Tersedia: %s).", formatRupiah(anggota.Saldo)))
		}
		anggota.Saldo -= t.Nominal
		if _, err := tx.ExecContext(ctx, `UPDATE anggota SET saldo = ? WHERE anggota_id = ?`, anggota.Saldo, t.AnggotaID); err != nil {
			return "", nil, err
		}
	}

	if _, err := tx.ExecContext(ctx, `
		UPDATE tarik_tunai
		SET status = 'completed', kasir_id = ?, approved_at = ?, updated_at = ?
		WHERE tarik_id = ?
	`, kasirID, nowStr, nowStr, req.TarikID); err != nil {
		return "", nil, err
	}

	if err := tx.Commit(); err != nil {
		return "", nil, err
	}

	var kasirName string
	_ = r.db.GetContext(ctx, &kasirName, `SELECT COALESCE(username, '') FROM users WHERE user_id = ?`, kasirID)

	receipt := &model.TarikTunaiReceiptDTO{
		TarikID:              t.TarikID,
		KodePenarikan:        t.KodePenarikan,
		Nominal:              t.Nominal,
		SisaShu:              anggota.Shu,
		SisaSaldo:            anggota.Saldo,
		NamaAnggota:          anggota.NamaLengkap,
		TransaksiID:          t.TransaksiID,
		CreatedAt:            t.CreatedAt,
		SumberDana:           t.SumberDana,
		UangBersihDiserahkan: t.Nominal,
		Status:               "completed",
		KasirName:            kasirName,
		ApprovedAt:           nowStr,
	}
	msg := fmt.Sprintf("Uang tunai sebesar %s berhasil diserahkan ke %s.", formatRupiah(t.Nominal), anggota.NamaLengkap)
	return msg, receipt, nil
}

// TarikTunai memproses tarik tunai langsung oleh kasir (TarikTunaiAction)
func (r *KasirRepo) TarikTunai(kasirID int, req *model.TarikTunaiRequest) (*model.TarikTunaiReceiptDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	var anggota struct {
		AnggotaID   int     `db:"anggota_id"`
		NamaLengkap string  `db:"nama_lengkap"`
		Saldo       float64 `db:"saldo"`
		Hutang      float64 `db:"hutang"`
		Shu         float64 `db:"shu"`
		ConsentAt   *string `db:"persetujuan_shu_master_at"`
	}
	err = tx.GetContext(ctx, &anggota, `
		SELECT anggota_id, COALESCE(nama_lengkap, '') as nama_lengkap,
		       COALESCE(saldo, 0) as saldo, COALESCE(hutang, 0) as hutang,
		       COALESCE(shu, 0) as shu, persetujuan_shu_master_at
		FROM anggota WHERE anggota_id = ?
	`, req.AnggotaID)
	if err != nil {
		return nil, model.NewAppError(400, "Anggota tidak ditemukan")
	}

	hasMasterConsent := anggota.ConsentAt != nil && strings.TrimSpace(*anggota.ConsentAt) != ""
	persetujuanReq := req.PersetujuanShu != nil && *req.PersetujuanShu
	if !hasMasterConsent && !persetujuanReq {
		return nil, model.NewAppError(422, "Penarikan tunai gagal: Anggota wajib menyetujui ketentuan pemotongan SHU Hari Besar (Master Consent) secara sadar.")
	}

	nowStr := nowWIBString()
	if !hasMasterConsent && persetujuanReq {
		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota SET persetujuan_shu_master_at = ?, persetujuan_shu_version = 'v1.0' WHERE anggota_id = ?
		`, nowStr, anggota.AnggotaID); err != nil {
			return nil, err
		}
	}

	var transaksiID int
	var qualifyingBelanja float64
	if req.TransaksiID != nil && *req.TransaksiID > 0 {
		err = tx.GetContext(ctx, &qualifyingBelanja, `
			SELECT COALESCE(total_harga, 0) FROM transaksi
			WHERE transaksi_id = ? AND anggota_id = ? AND status = 'selesai'
		`, *req.TransaksiID, anggota.AnggotaID)
		if err != nil || qualifyingBelanja <= 25000 {
			return nil, model.NewAppError(400, fmt.Sprintf("Transaksi belanja yang ditautkan tidak memenuhi syarat minimal lebih dari Rp 25.000 (Nilai: %s)", formatRupiah(qualifyingBelanja)))
		}
		transaksiID = *req.TransaksiID
	} else {
		var vt struct {
			TransaksiID int     `db:"transaksi_id"`
			TotalHarga  float64 `db:"total_harga"`
		}
		err = tx.GetContext(ctx, &vt, `
			SELECT transaksi_id, COALESCE(total_harga, 0) as total_harga
			FROM transaksi
			WHERE anggota_id = ? AND status = 'selesai' AND created_at >= ? AND total_harga > 25000
			ORDER BY created_at DESC
			LIMIT 1
		`, anggota.AnggotaID, todayStartWIBString())
		if err != nil {
			return nil, model.NewAppError(400, "Syarat penarikan tunai belum terpenuhi: Wajib disertai transaksi belanja produk koperasi lebih dari Rp 25.000 hari ini.")
		}
		transaksiID = vt.TransaksiID
		qualifyingBelanja = vt.TotalHarga
	}

	if req.SumberDana == "shu" {
		elig := computeShuEligibility(anggota.Shu, anggota.Hutang, qualifyingBelanja)
		if !elig.PurchaseQualified {
			return nil, model.NewAppError(400, "Syarat penarikan tunai belum terpenuhi: Total belanja harus lebih dari Rp 25.000.")
		}
		if req.Nominal > elig.FinalWithdrawalLimit {
			return nil, model.NewAppError(400, fmt.Sprintf("Nominal penarikan (%s) melebihi batas maksimal penarikan SHU %s.", formatRupiah(req.Nominal), formatRupiah(elig.FinalWithdrawalLimit)))
		}
		if anggota.Shu < req.Nominal {
			return nil, model.NewAppError(400, fmt.Sprintf("Saldo SHU tidak mencukupi. Saldo SHU saat ini: %s", formatRupiah(anggota.Shu)))
		}
		anggota.Shu -= req.Nominal
		if _, err := tx.ExecContext(ctx, `UPDATE anggota SET shu = ? WHERE anggota_id = ?`, anggota.Shu, anggota.AnggotaID); err != nil {
			return nil, err
		}
	} else {
		maxPlafon := 100000.0
		if req.Nominal > maxPlafon {
			return nil, model.NewAppError(400, fmt.Sprintf("Nominal penarikan (%s) melebihi batas maksimal %s.", formatRupiah(req.Nominal), formatRupiah(maxPlafon)))
		}
		if anggota.Saldo < req.Nominal {
			return nil, model.NewAppError(400, fmt.Sprintf("Saldo E-Wallet tidak mencukupi. Saldo saat ini: %s", formatRupiah(anggota.Saldo)))
		}
		anggota.Saldo -= req.Nominal
		if _, err := tx.ExecContext(ctx, `UPDATE anggota SET saldo = ? WHERE anggota_id = ?`, anggota.Saldo, anggota.AnggotaID); err != nil {
			return nil, err
		}
	}

	kode := fmt.Sprintf("TRK-%s-%04d", nowWIB().Format("060102"), rand.Intn(9000)+1000)
	ket := fmt.Sprintf("Tarik Tunai dari %s (Disertai Belanja Trx #%d)", req.SumberDana, transaksiID)
	if req.Keterangan != nil && strings.TrimSpace(*req.Keterangan) != "" {
		ket = *req.Keterangan
	}

	res, err := tx.ExecContext(ctx, `
		INSERT INTO tarik_tunai (kode_penarikan, kasir_id, anggota_id, nominal, status, sumber_dana, transaksi_id, persetujuan_shu, approved_at, keterangan, created_at, updated_at)
		VALUES (?, ?, ?, ?, 'completed', ?, ?, 1, ?, ?, ?, ?)
	`, kode, kasirID, anggota.AnggotaID, req.Nominal, req.SumberDana, transaksiID, nowStr, ket, nowStr, nowStr)
	if err != nil {
		return nil, err
	}
	tarikID64, _ := res.LastInsertId()

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	var kasirName string
	_ = r.db.GetContext(ctx, &kasirName, `SELECT COALESCE(username, '') FROM users WHERE user_id = ?`, kasirID)

	return &model.TarikTunaiReceiptDTO{
		TarikID:              int(tarikID64),
		KodePenarikan:        kode,
		Nominal:              req.Nominal,
		SisaShu:              anggota.Shu,
		SisaSaldo:            anggota.Saldo,
		NamaAnggota:          anggota.NamaLengkap,
		TransaksiID:          &transaksiID,
		CreatedAt:            &nowStr,
		SumberDana:           req.SumberDana,
		UangBersihDiserahkan: req.Nominal,
		Status:               "completed",
		KasirName:            kasirName,
		ApprovedAt:           nowStr,
	}, nil
}

// GetRiwayatTarikTunaiKasir mengambil 50 riwayat tarik tunai yang diproses kasir
func (r *KasirRepo) GetRiwayatTarikTunaiKasir(kasirID int) ([]model.RiwayatTarikTunaiKasirDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		TarikID        int      `db:"tarik_id"`
		AnggotaID      int      `db:"anggota_id"`
		NamaAnggota    string   `db:"nama_anggota"`
		Nominal        float64  `db:"nominal"`
		SumberDana     string   `db:"sumber_dana"`
		TransaksiID    *int     `db:"transaksi_id"`
		BelanjaNominal *float64 `db:"belanja_nominal"`
		Keterangan     *string  `db:"keterangan"`
		CreatedAt      *string  `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT t.tarik_id, COALESCE(t.anggota_id, 0) as anggota_id,
		       COALESCE(a.nama_lengkap, 'Anggota') as nama_anggota,
		       COALESCE(t.nominal, 0) as nominal,
		       COALESCE(t.sumber_dana, '') as sumber_dana,
		       t.transaksi_id,
		       trx.total_harga as belanja_nominal,
		       t.keterangan,
		       t.created_at
		FROM tarik_tunai t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN transaksi trx ON trx.transaksi_id = t.transaksi_id
		WHERE t.kasir_id = ?
		ORDER BY t.created_at DESC, t.tarik_id DESC
		LIMIT 50
	`, kasirID)
	if err != nil {
		return nil, err
	}

	list := make([]model.RiwayatTarikTunaiKasirDTO, 0, len(rows))
	for _, row := range rows {
		bNom := 0.0
		if row.BelanjaNominal != nil {
			bNom = *row.BelanjaNominal
		}
		list = append(list, model.RiwayatTarikTunaiKasirDTO{
			TarikID:        row.TarikID,
			AnggotaID:      row.AnggotaID,
			NamaAnggota:    row.NamaAnggota,
			Nominal:        row.Nominal,
			SumberDana:     row.SumberDana,
			TransaksiID:    row.TransaksiID,
			BelanjaNominal: bNom,
			Keterangan:     row.Keterangan,
			CreatedAt:      row.CreatedAt,
		})
	}
	return list, nil
}

// ─── Pesanan Anggota Online & Polling Notifikasi ─────────────────────────────

func (r *KasirRepo) GetLatestPendingOrders(kasirID int) (*model.LatestPendingOrdersResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var activeShiftCount int
	_ = r.db.GetContext(ctx, &activeShiftCount, `
		SELECT COUNT(*) FROM serah_terima_kasir WHERE kasir_to = ? AND status = 'approved'
	`, kasirID)
	isActiveShift := activeShiftCount > 0

	var role string
	_ = r.db.GetContext(ctx, &role, `SELECT COALESCE(role, '') FROM users WHERE user_id = ?`, kasirID)
	if role == "admin" {
		isActiveShift = true
	}

	type OrderRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		AnggotaID        *int    `db:"anggota_id"`
		NamaAnggota      *string `db:"nama_anggota"`
		Username         *string `db:"username"`
		TotalHarga       float64 `db:"total_harga"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		CreatedAt        *string `db:"created_at"`
	}

	var rows []OrderRow
	err := r.db.SelectContext(ctx, &rows, `
		SELECT t.transaksi_id, t.anggota_id,
		       COALESCE(a.nama_lengkap, 'Anggota #' || COALESCE(t.anggota_id, 0)) as nama_anggota,
		       COALESCE(u.username, '') as username,
		       COALESCE(t.total_harga, 0) as total_harga,
		       COALESCE(t.metode_pembayaran, 'cash') as metode_pembayaran,
		       t.created_at
		FROM transaksi t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN users u ON u.user_id = a.user_id
		WHERE t.status = 'pending'
		ORDER BY t.created_at DESC, t.transaksi_id DESC
		LIMIT 10
	`)
	if err != nil {
		return nil, err
	}

	orders := make([]model.LatestOrderDTO, 0, len(rows))
	for _, row := range rows {
		type ItemRow struct {
			Jumlah     int    `db:"jumlah"`
			NamaBarang string `db:"nama_barang"`
		}
		var itemRows []ItemRow
		_ = r.db.SelectContext(ctx, &itemRows, `
			SELECT COALESCE(d.jumlah, 0) as jumlah, COALESCE(b.nama_barang, 'Item') as nama_barang
			FROM transaksi_detail d
			LEFT JOIN barang b ON b.barang_id = d.barang_id
			WHERE d.transaksi_id = ?
		`, row.TransaksiID)

		var summaries []string
		for _, ir := range itemRows {
			summaries = append(summaries, fmt.Sprintf("%dx %s", ir.Jumlah, ir.NamaBarang))
		}
		summaryStr := strings.Join(summaries, ", ")

		namaAnggota := ""
		if row.NamaAnggota != nil {
			namaAnggota = *row.NamaAnggota
		}
		uname := ""
		if row.Username != nil {
			uname = *row.Username
		}

		orders = append(orders, model.LatestOrderDTO{
			TransaksiID:      row.TransaksiID,
			AnggotaID:        row.AnggotaID,
			NamaAnggota:      namaAnggota,
			Username:         uname,
			TotalHarga:       row.TotalHarga,
			MetodePembayaran: row.MetodePembayaran,
			ItemsCount:       len(itemRows),
			ItemsSummary:     summaryStr,
			CreatedAt:        row.CreatedAt,
			IsTest:           false,
		})
	}

	var latestOrder *model.LatestOrderDTO
	if len(orders) > 0 {
		latestOrder = &orders[0]
	}

	var totalPendingCount int
	_ = r.db.GetContext(ctx, &totalPendingCount, `SELECT COUNT(*) FROM transaksi WHERE status = 'pending'`)

	alerts := make([]model.LatestAlertDTO, 0, 4)
	if latestOrder != nil {
		sub := latestOrder.ItemsSummary
		if sub == "" {
			sub = fmt.Sprintf("%d Barang", latestOrder.ItemsCount)
		}
		alerts = append(alerts, model.LatestAlertDTO{
			AlertType: "pesanan",
			RefID:     latestOrder.TransaksiID,
			Title:     latestOrder.NamaAnggota,
			Subtitle:  sub,
			Amount:    latestOrder.TotalHarga,
			CreatedAt: latestOrder.CreatedAt,
		})
	}

	var hutangRow struct {
		PembayaranID int     `db:"pembayaran_id"`
		NamaAnggota  string  `db:"nama_anggota"`
		Nominal      float64 `db:"nominal"`
		CreatedAt    *string `db:"created_at"`
	}
	if err := r.db.GetContext(ctx, &hutangRow, `
		SELECT p.pembayaran_id, COALESCE(a.nama_lengkap, 'Anggota') as nama_anggota,
		       COALESCE(p.nominal, 0) as nominal, p.created_at
		FROM pembayaran_hutang p
		LEFT JOIN anggota a ON a.anggota_id = p.anggota_id
		WHERE p.status = 'pending'
		ORDER BY p.created_at DESC, p.pembayaran_id DESC
		LIMIT 1
	`); err == nil && hutangRow.PembayaranID > 0 {
		alerts = append(alerts, model.LatestAlertDTO{
			AlertType: "hutang",
			RefID:     hutangRow.PembayaranID,
			Title:     hutangRow.NamaAnggota,
			Subtitle:  "Konfirmasi pembayaran hutang",
			Amount:    hutangRow.Nominal,
			CreatedAt: hutangRow.CreatedAt,
		})
	}

	var serahRow struct {
		SerahID       int     `db:"serah_id"`
		KasirFromName string  `db:"kasir_from_name"`
		CreatedAt     *string `db:"created_at"`
	}
	if err := r.db.GetContext(ctx, &serahRow, `
		SELECT st.serah_id, COALESCE(NULLIF(a.nama_lengkap, ''), u.username, 'Kasir') as kasir_from_name, st.created_at
		FROM serah_terima_kasir st
		LEFT JOIN users u ON u.user_id = st.kasir_from
		LEFT JOIN anggota a ON a.user_id = st.kasir_from
		WHERE st.kasir_to = ? AND st.status = 'pending'
		ORDER BY st.created_at DESC, st.serah_id DESC
		LIMIT 1
	`, kasirID); err == nil && serahRow.SerahID > 0 {
		alerts = append(alerts, model.LatestAlertDTO{
			AlertType: "serah_terima",
			RefID:     serahRow.SerahID,
			Title:     serahRow.KasirFromName,
			Subtitle:  "Pengajuan serah terima shift masuk",
			Amount:    0,
			CreatedAt: serahRow.CreatedAt,
		})
	}

	var tarikRow struct {
		TarikID       int     `db:"tarik_id"`
		KodePenarikan string  `db:"kode_penarikan"`
		NamaAnggota   string  `db:"nama_anggota"`
		Nominal       float64 `db:"nominal"`
		CreatedAt     *string `db:"created_at"`
	}
	if err := r.db.GetContext(ctx, &tarikRow, `
		SELECT tt.tarik_id, COALESCE(tt.kode_penarikan, '') as kode_penarikan,
		       COALESCE(a.nama_lengkap, 'Anggota') as nama_anggota,
		       COALESCE(tt.nominal, 0) as nominal, tt.created_at
		FROM tarik_tunai tt
		LEFT JOIN anggota a ON a.anggota_id = tt.anggota_id
		WHERE tt.status = 'pending'
		ORDER BY tt.created_at DESC, tt.tarik_id DESC
		LIMIT 1
	`); err == nil && tarikRow.TarikID > 0 {
		sub := "Pengajuan tarik tunai"
		if tarikRow.KodePenarikan != "" {
			sub = fmt.Sprintf("Tiket #%s", tarikRow.KodePenarikan)
		}
		alerts = append(alerts, model.LatestAlertDTO{
			AlertType: "tarik_tunai",
			RefID:     tarikRow.TarikID,
			Title:     tarikRow.NamaAnggota,
			Subtitle:  sub,
			Amount:    tarikRow.Nominal,
			CreatedAt: tarikRow.CreatedAt,
		})
	}

	nowTs := float64(time.Now().UnixNano()) / 1e9
	return &model.LatestPendingOrdersResponse{
		Success:         true,
		IsActiveShift:   isActiveShift,
		PendingCount:    totalPendingCount,
		LatestOrder:     latestOrder,
		Orders:          orders,
		LatestAlerts:    alerts,
		ServerTimestamp: &nowTs,
	}, nil
}

func (r *KasirRepo) TestOrderNotification() (*model.LatestOrderDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var dummyNama string
	_ = r.db.GetContext(ctx, &dummyNama, `SELECT COALESCE(nama_lengkap, 'Zulkarnain') FROM anggota LIMIT 1`)
	if dummyNama == "" {
		dummyNama = "Zulkarnain"
	}

	nowStr := nowWIBString()
	simulatedID := 9000 + rand.Intn(999)

	return &model.LatestOrderDTO{
		TransaksiID:      simulatedID,
		AnggotaID:        nil,
		NamaAnggota:      dummyNama,
		Username:         "anggota_simulasi",
		TotalHarga:       25500,
		MetodePembayaran: "hutang",
		ItemsCount:       2,
		ItemsSummary:     "2x Kopi Kapal Api, 1x Roti Manis",
		CreatedAt:        &nowStr,
		IsTest:           true,
	}, nil
}

func (r *KasirRepo) GetPesananAnggota() ([]model.PesananAnggotaDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type TrxRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		AnggotaID        *int    `db:"anggota_id"`
		NamaAnggota      *string `db:"nama_anggota"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		TotalHarga       float64 `db:"total_harga"`
		CreatedAt        *string `db:"created_at"`
	}

	var trxs []TrxRow
	err := r.db.SelectContext(ctx, &trxs, `
		SELECT t.transaksi_id, t.anggota_id,
		       COALESCE(a.nama_lengkap, 'Unknown') as nama_anggota,
		       COALESCE(t.metode_pembayaran, 'cash') as metode_pembayaran,
		       COALESCE(t.total_harga, 0) as total_harga,
		       t.created_at
		FROM transaksi t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		WHERE t.status = 'pending'
		ORDER BY t.created_at DESC, t.transaksi_id DESC
	`)
	if err != nil {
		return nil, err
	}

	result := make([]model.PesananAnggotaDTO, 0, len(trxs))
	for _, t := range trxs {
		type DetailRow struct {
			BarangID    int     `db:"barang_id"`
			NamaBarang  string  `db:"nama_barang"`
			Jumlah      int     `db:"jumlah"`
			HargaSatuan float64 `db:"harga_satuan"`
		}
		var dRows []DetailRow
		_ = r.db.SelectContext(ctx, &dRows, `
			SELECT d.barang_id, COALESCE(b.nama_barang, '') as nama_barang,
			       COALESCE(d.jumlah, 0) as jumlah, COALESCE(d.harga_satuan, 0) as harga_satuan
			FROM transaksi_detail d
			LEFT JOIN barang b ON b.barang_id = d.barang_id
			WHERE d.transaksi_id = ?
		`, t.TransaksiID)

		items := make([]model.PesananItemDTO, 0, len(dRows))
		for _, d := range dRows {
			items = append(items, model.PesananItemDTO{
				BarangID:    d.BarangID,
				NamaBarang:  d.NamaBarang,
				Jumlah:      d.Jumlah,
				HargaSatuan: d.HargaSatuan,
			})
		}

		type TTRow struct {
			TarikID       int     `db:"tarik_id"`
			KodePenarikan string  `db:"kode_penarikan"`
			Nominal       float64 `db:"nominal"`
			SumberDana    string  `db:"sumber_dana"`
		}
		var ttRow TTRow
		var ttDTO *model.PesananTarikTunaiDTO
		errTT := r.db.GetContext(ctx, &ttRow, `
			SELECT tarik_id, COALESCE(kode_penarikan, '') as kode_penarikan,
			       COALESCE(nominal, 0) as nominal, sumber_dana
			FROM tarik_tunai
			WHERE transaksi_id = ? AND status = 'pending'
			LIMIT 1
		`, t.TransaksiID)
		if errTT == nil {
			uangBersih := math.Max(0, ttRow.Nominal-t.TotalHarga)
			ttDTO = &model.PesananTarikTunaiDTO{
				TarikID:              ttRow.TarikID,
				KodePenarikan:        ttRow.KodePenarikan,
				Nominal:              ttRow.Nominal,
				SumberDana:           ttRow.SumberDana,
				UangBersihDiserahkan: uangBersih,
			}
		}

		namaAnggota := "Unknown"
		if t.NamaAnggota != nil {
			namaAnggota = *t.NamaAnggota
		}

		result = append(result, model.PesananAnggotaDTO{
			TransaksiID:      t.TransaksiID,
			AnggotaID:        t.AnggotaID,
			NamaAnggota:      namaAnggota,
			MetodePembayaran: t.MetodePembayaran,
			TotalHarga:       t.TotalHarga,
			CreatedAt:        t.CreatedAt,
			TarikTunai:       ttDTO,
			Items:            items,
		})
	}

	return result, nil
}

func (r *KasirRepo) SimpanTransaksiKasir(kasirID int, transaksiIDs []int) error {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	nowStr := nowWIBString()
	tahun := nowWIB().Year()

	for _, tid := range transaksiIDs {
		var trx struct {
			TransaksiID     int     `db:"transaksi_id"`
			AnggotaID       *int    `db:"anggota_id"`
			TotalKeuntungan float64 `db:"total_keuntungan"`
			Status          string  `db:"status"`
		}
		err := tx.GetContext(ctx, &trx, `
			SELECT transaksi_id, anggota_id, COALESCE(total_keuntungan, 0) as total_keuntungan, status
			FROM transaksi WHERE transaksi_id = ? AND status = 'pending'
		`, tid)
		if err != nil {
			continue
		}

		if _, err := tx.ExecContext(ctx, `
			UPDATE transaksi
			SET status = 'selesai', kasir_id = ?
			WHERE transaksi_id = ?
		`, kasirID, tid); err != nil {
			return err
		}

		if trx.AnggotaID != nil && trx.TotalKeuntungan > 0 {
			shu60 := trx.TotalKeuntungan * 0.60
			shu10 := trx.TotalKeuntungan * 0.10
			shu30 := trx.TotalKeuntungan * 0.30

			if _, err := tx.ExecContext(ctx, `UPDATE anggota SET shu = shu + ? WHERE anggota_id = ?`, shu60, *trx.AnggotaID); err != nil {
				return err
			}
			_, _ = tx.ExecContext(ctx, `
				INSERT INTO shu_distribusi (anggota_id, tahun, shu_60_percent, shu_10_percent, shu_30_percent, created_at)
				VALUES (?, ?, ?, ?, ?, ?)
			`, *trx.AnggotaID, tahun, shu60, shu10, shu30, nowStr)
		}

		_, _ = tx.ExecContext(ctx, `
			UPDATE tarik_tunai
			SET status = 'completed', kasir_id = ?, approved_at = ?, updated_at = ?
			WHERE transaksi_id = ? AND status = 'pending'
		`, kasirID, nowStr, nowStr, tid)
	}

	return tx.Commit()
}

func (r *KasirRepo) TolakPesananAnggota(kasirID int, transaksiIDs []int, alasan *string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	alasanStr := "Pesanan belanja dibatalkan/ditolak oleh kasir."
	if alasan != nil && strings.TrimSpace(*alasan) != "" {
		alasanStr = *alasan
	}

	for _, tid := range transaksiIDs {
		var trx struct {
			TransaksiID      int     `db:"transaksi_id"`
			AnggotaID        *int    `db:"anggota_id"`
			TotalHarga       float64 `db:"total_harga"`
			MetodePembayaran string  `db:"metode_pembayaran"`
			Status           string  `db:"status"`
		}
		err := tx.GetContext(ctx, &trx, `
			SELECT transaksi_id, anggota_id, COALESCE(total_harga, 0) as total_harga, metode_pembayaran, status
			FROM transaksi WHERE transaksi_id = ? AND status = 'pending'
		`, tid)
		if err != nil {
			continue
		}

		type Detail struct {
			BarangID int `db:"barang_id"`
			Jumlah   int `db:"jumlah"`
		}
		var details []Detail
		_ = tx.SelectContext(ctx, &details, `SELECT barang_id, jumlah FROM transaksi_detail WHERE transaksi_id = ?`, tid)
		for _, d := range details {
			_, _ = tx.ExecContext(ctx, `
				UPDATE barang SET stok_toko = stok_toko + ?, stok = stok + ? WHERE barang_id = ?
			`, d.Jumlah, d.Jumlah, d.BarangID)
		}

		if trx.AnggotaID != nil {
			if trx.MetodePembayaran == "hutang" {
				_, _ = tx.ExecContext(ctx, `UPDATE anggota SET hutang = CASE WHEN hutang - ? < 0 THEN 0 ELSE hutang - ? END WHERE anggota_id = ?`, trx.TotalHarga, trx.TotalHarga, *trx.AnggotaID)
			} else if trx.MetodePembayaran == "saldo" || trx.MetodePembayaran == "ewallet" {
				_, _ = tx.ExecContext(ctx, `UPDATE anggota SET saldo = saldo + ? WHERE anggota_id = ?`, trx.TotalHarga, *trx.AnggotaID)
			}

			var tt struct {
				TarikID    int     `db:"tarik_id"`
				Nominal    float64 `db:"nominal"`
				SumberDana string  `db:"sumber_dana"`
			}
			errTT := tx.GetContext(ctx, &tt, `SELECT tarik_id, nominal, sumber_dana FROM tarik_tunai WHERE transaksi_id = ? AND status = 'pending'`, tid)
			if errTT == nil {
				if tt.SumberDana == "shu" {
					_, _ = tx.ExecContext(ctx, `UPDATE anggota SET shu = shu + ? WHERE anggota_id = ?`, tt.Nominal, *trx.AnggotaID)
				} else {
					_, _ = tx.ExecContext(ctx, `UPDATE anggota SET saldo = saldo + ? WHERE anggota_id = ?`, tt.Nominal, *trx.AnggotaID)
				}
				_, _ = tx.ExecContext(ctx, `UPDATE tarik_tunai SET status = 'rejected', alasan_tolak = ?, kasir_id = ? WHERE tarik_id = ?`, alasanStr, kasirID, tt.TarikID)
			}
		}

		if _, err := tx.ExecContext(ctx, `
			UPDATE transaksi
			SET status = 'batal', kasir_id = ?
			WHERE transaksi_id = ?
		`, kasirID, tid); err != nil {
			return err
		}
	}

	return tx.Commit()
}

func (r *KasirRepo) GetAllPembayaranHutang() ([]model.PembayaranHutangDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		PembayaranID int     `db:"pembayaran_id"`
		AnggotaID    int     `db:"anggota_id"`
		NamaAnggota  *string `db:"nama_anggota"`
		Nominal          float64 `db:"nominal"`
		Status           string  `db:"status"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		CreatedAt        *string `db:"created_at"`
		NamaKasir        *string `db:"nama_kasir"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT p.pembayaran_id, p.anggota_id,
		       COALESCE(a.nama_lengkap, 'Unknown') as nama_anggota,
		       COALESCE(p.nominal, 0) as nominal, p.status,
		       COALESCE(p.metode_pembayaran, '') as metode_pembayaran, p.created_at,
		       u.username as nama_kasir
		FROM pembayaran_hutang p
		LEFT JOIN anggota a ON a.anggota_id = p.anggota_id
		LEFT JOIN users u ON u.user_id = p.kasir_id
		ORDER BY CASE p.status WHEN 'pending' THEN 1 WHEN 'approved' THEN 2 WHEN 'rejected' THEN 3 ELSE 4 END,
		         p.created_at DESC, p.pembayaran_id DESC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.PembayaranHutangDTO, 0, len(rows))
	for _, row := range rows {
		nama := "Unknown"
		if row.NamaAnggota != nil {
			nama = *row.NamaAnggota
		}
		list = append(list, model.PembayaranHutangDTO{
			PembayaranID: row.PembayaranID,
			AnggotaID:    row.AnggotaID,
			NamaAnggota:  nama,
			Nominal:          row.Nominal,
			Status:           row.Status,
			MetodePembayaran: row.MetodePembayaran,
			CreatedAt:        row.CreatedAt,
			NamaKasir:    row.NamaKasir,
		})
	}
	return list, nil
}

func (r *KasirRepo) ApprovePembayaranHutang(kasirID int, pembayaranID int, action string, metodePembayaran string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	var p struct {
		PembayaranID int     `db:"pembayaran_id"`
		AnggotaID    int     `db:"anggota_id"`
		Nominal      float64 `db:"nominal"`
		Status       string  `db:"status"`
	}
	err = tx.GetContext(ctx, &p, `
		SELECT pembayaran_id, anggota_id, COALESCE(nominal, 0) as nominal, status
		FROM pembayaran_hutang WHERE pembayaran_id = ?
	`, pembayaranID)
	if err != nil || p.Status != "pending" {
		return model.NewAppError(400, "Data pembayaran tidak valid atau sudah diproses")
	}

	nowStr := nowWIBString()

	if action == "approve" {
		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota
			SET hutang = CASE WHEN hutang - ? < 0 THEN 0 ELSE hutang - ? END
			WHERE anggota_id = ?
		`, p.Nominal, p.Nominal, p.AnggotaID); err != nil {
			return err
		}

		metode := "cash"
		if metodePembayaran != "" {
			metode = metodePembayaran
		}

		if _, err := tx.ExecContext(ctx, `
			UPDATE pembayaran_hutang
			SET status = 'approved', kasir_id = ?, approved_at = ?, metode_pembayaran = ?
			WHERE pembayaran_id = ?
		`, kasirID, nowStr, metode, pembayaranID); err != nil {
			return err
		}
	} else {
		if _, err := tx.ExecContext(ctx, `
			UPDATE pembayaran_hutang
			SET status = 'rejected', kasir_id = ?, approved_at = ?
			WHERE pembayaran_id = ?
		`, kasirID, nowStr, pembayaranID); err != nil {
			return err
		}
	}

	return tx.Commit()
}
