package repository

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"math"
	"strings"
	"time"

	"github.com/koperasipk/backend-go/internal/model"
)

// ─── Setoran Kasir ───────────────────────────────────────────────────────────

func (r *AdminRepo) GetSetoranKasir() ([]model.SetoranKasirItemDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		SetoranID int     `db:"setoran_id"`
		Nominal   float64 `db:"nominal"`
		Status    string  `db:"status"`
		NamaKasir string  `db:"nama_kasir"`
		Username  string  `db:"username"`
		CreatedAt *string `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT s.setoran_id, COALESCE(s.nominal, 0) as nominal, COALESCE(s.status, 'pending') as status,
		       COALESCE(NULLIF(a.nama_lengkap, ''), u.username, 'Kasir') as nama_kasir,
		       COALESCE(u.username, '') as username,
		       s.created_at
		FROM setoran_kasir s
		LEFT JOIN users u ON u.user_id = s.kasir_id
		LEFT JOIN anggota a ON a.user_id = s.kasir_id
		ORDER BY s.created_at DESC, s.setoran_id DESC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.SetoranKasirItemDTO, 0, len(rows))
	for _, row := range rows {
		nama := row.NamaKasir
		tglISO := formatISOString(row.CreatedAt)
		list = append(list, model.SetoranKasirItemDTO{
			ID:        row.SetoranID,
			SetoranID: row.SetoranID,
			Nominal:   row.Nominal,
			NamaKasir: &nama,
			Kasir: &model.SetoranKasirUserDTO{
				NamaLengkap: &nama,
				Username:    row.Username,
			},
			Tanggal:   tglISO,
			CreatedAt: tglISO,
			Status:    row.Status,
		})
	}
	return list, nil
}

func (r *AdminRepo) ApproveSetoranKasir(setoranID, adminID int, action string) (bool, string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var currentStatus string
	err := r.db.GetContext(ctx, &currentStatus, `SELECT status FROM setoran_kasir WHERE setoran_id = ?`, setoranID)
	if err != nil {
		if err == sql.ErrNoRows {
			return false, "", nil
		}
		return false, "", err
	}
	if currentStatus != "pending" {
		return true, "", errors.New("Setoran ini sudah diproses sebelumnya.")
	}

	status := "approved"
	msg := "Setoran disetujui"
	if strings.ToLower(strings.TrimSpace(action)) == "reject" {
		status = "rejected"
		msg = "Setoran ditolak"
	}

	res, err := r.db.ExecContext(ctx, `
		UPDATE setoran_kasir SET status = ?, approved_by = ? WHERE setoran_id = ? AND status = 'pending'
	`, status, adminID, setoranID)
	if err != nil {
		return true, "", err
	}
	if affected, _ := res.RowsAffected(); affected == 0 {
		return true, "", errors.New("Setoran ini sudah diproses sebelumnya.")
	}
	return true, msg, nil
}

// ─── SHU Management, Topup, Konversi, Distribusi ─────────────────────────────

func (r *AdminRepo) TopupSHU(namaAnggota string, nominal float64) (bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var anggotaID int
	err := r.db.GetContext(ctx, &anggotaID, `
		SELECT a.anggota_id
		FROM users u
		JOIN anggota a ON a.user_id = u.user_id
		WHERE u.username = ?
		LIMIT 1
	`, namaAnggota)
	if err != nil {
		if err == sql.ErrNoRows {
			return false, nil
		}
		return false, err
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return true, err
	}
	defer tx.Rollback()

	if _, err := tx.ExecContext(ctx, `
		UPDATE anggota SET shu = COALESCE(shu, 0) + ?, updated_at = CURRENT_TIMESTAMP WHERE anggota_id = ?
	`, nominal, anggotaID); err != nil {
		return true, err
	}

	return true, tx.Commit()
}

func (r *AdminRepo) GetShuManagement() (*model.ShuManagementDataDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var stat struct {
		TotalShu            float64 `db:"total_shu"`
		TotalSaldo          float64 `db:"total_saldo"`
		TotalHutang         float64 `db:"total_hutang"`
		TotalAnggota        int     `db:"total_anggota"`
		AnggotaConsentCount int     `db:"anggota_consent_count"`
	}
	if err := r.db.GetContext(ctx, &stat, `
		SELECT COALESCE(SUM(shu), 0) as total_shu,
		       COALESCE(SUM(saldo), 0) as total_saldo,
		       COALESCE(SUM(hutang), 0) as total_hutang,
		       COUNT(*) as total_anggota,
		       COALESCE(SUM(CASE WHEN persetujuan_shu_master_at IS NOT NULL THEN 1 ELSE 0 END), 0) as anggota_consent_count
		FROM anggota
	`); err != nil {
		return nil, err
	}

	type AnggotaRow struct {
		AnggotaID              int     `db:"anggota_id"`
		NamaLengkap            string  `db:"nama_lengkap"`
		Saldo                  float64 `db:"saldo"`
		Shu                    float64 `db:"shu"`
		Hutang                 float64 `db:"hutang"`
		PersetujuanShuMasterAt *string `db:"persetujuan_shu_master_at"`
	}
	var aRows []AnggotaRow
	if err := r.db.SelectContext(ctx, &aRows, `
		SELECT anggota_id, COALESCE(nama_lengkap, '') as nama_lengkap,
		       COALESCE(saldo, 0) as saldo,
		       COALESCE(shu, 0) as shu,
		       COALESCE(hutang, 0) as hutang,
		       persetujuan_shu_master_at
		FROM anggota
		ORDER BY nama_lengkap ASC
	`); err != nil {
		return nil, err
	}

	anggotaList := make([]model.ShuAnggotaDTO, 0, len(aRows))
	for _, a := range aRows {
		hasConsent := a.PersetujuanShuMasterAt != nil && strings.TrimSpace(*a.PersetujuanShuMasterAt) != ""
		var consentAt *string
		if hasConsent {
			consentAt = a.PersetujuanShuMasterAt
		}
		anggotaList = append(anggotaList, model.ShuAnggotaDTO{
			AnggotaID:        a.AnggotaID,
			NamaLengkap:      a.NamaLengkap,
			Saldo:            a.Saldo,
			Shu:              a.Shu,
			Hutang:           a.Hutang,
			HasMasterConsent: hasConsent,
			MasterConsentAt:  consentAt,
		})
	}

	type KonversiRow struct {
		KonversiID   int     `db:"konversi_id"`
		AnggotaID    *int    `db:"anggota_id"`
		NamaAnggota  string  `db:"nama_anggota"`
		AdminName    string  `db:"admin_name"`
		Nominal      float64 `db:"nominal"`
		TipeKonversi string  `db:"tipe_konversi"`
		Keterangan   *string `db:"keterangan"`
		CreatedAt    *string `db:"created_at"`
	}
	var kRows []KonversiRow
	_ = r.db.SelectContext(ctx, &kRows, `
		SELECT k.konversi_id, k.anggota_id,
		       COALESCE(a.nama_lengkap, 'Semua Anggota (Massal)') as nama_anggota,
		       COALESCE(u.username, 'Admin') as admin_name,
		       COALESCE(k.nominal, 0) as nominal,
		       COALESCE(k.tipe_konversi, 'ke_saldo_belanja') as tipe_konversi,
		       k.keterangan,
		       k.created_at
		FROM konversi_shu k
		LEFT JOIN anggota a ON a.anggota_id = k.anggota_id
		LEFT JOIN users u ON u.user_id = k.admin_id
		ORDER BY k.created_at DESC, k.konversi_id DESC
		LIMIT 50
	`)

	riwayat := make([]model.KonversiShuDTO, 0, len(kRows))
	for _, k := range kRows {
		riwayat = append(riwayat, model.KonversiShuDTO{
			KonversiID:   k.KonversiID,
			AnggotaID:    k.AnggotaID,
			NamaAnggota:  k.NamaAnggota,
			AdminName:    k.AdminName,
			Nominal:      k.Nominal,
			TipeKonversi: k.TipeKonversi,
			Keterangan:   k.Keterangan,
			CreatedAt:    k.CreatedAt,
		})
	}

	consentPct := 0.0
	if stat.TotalAnggota > 0 {
		consentPct = roundTo(float64(stat.AnggotaConsentCount)/float64(stat.TotalAnggota)*100.0, 1)
	}

	type PendingTrxRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		AnggotaID        int     `db:"anggota_id"`
		NamaAnggota      string  `db:"nama_anggota"`
		TotalHarga       float64 `db:"total_harga"`
		TotalKeuntungan  float64 `db:"total_keuntungan"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		CreatedAt        *string `db:"created_at"`
		SaldoShu         float64 `db:"saldo_shu"`
		Hutang           float64 `db:"hutang"`
	}
	var pRows []PendingTrxRow
	_ = r.db.SelectContext(ctx, &pRows, `
		SELECT t.transaksi_id, t.anggota_id,
		       COALESCE(a.nama_lengkap, 'Anggota') as nama_anggota,
		       COALESCE(t.total_harga, 0) as total_harga,
		       COALESCE(t.total_keuntungan, 0) as total_keuntungan,
		       LOWER(COALESCE(t.metode_pembayaran, 'cash')) as metode_pembayaran,
		       t.created_at,
		       COALESCE(a.shu, 0) as saldo_shu,
		       COALESCE(a.hutang, 0) as hutang
		FROM transaksi t
		INNER JOIN anggota a ON a.anggota_id = t.anggota_id
		WHERE t.status = 'pending'
		  AND LOWER(COALESCE(t.metode_pembayaran, 'cash')) IN ('cash', 'tunai', 'qr', 'qris', 'transfer')
		ORDER BY t.created_at DESC, t.transaksi_id DESC
	`)

	pendingList := make([]model.PendingShuReconciliationDTO, 0, len(pRows))
	for _, p := range pRows {
		type ItemRow struct {
			Jumlah     int    `db:"jumlah"`
			NamaBarang string `db:"nama_barang"`
		}
		var itemRows []ItemRow
		_ = r.db.SelectContext(ctx, &itemRows, `
			SELECT COALESCE(d.jumlah, 0) as jumlah, COALESCE(b.nama_barang, 'Barang') as nama_barang
			FROM transaksi_detail d
			LEFT JOIN barang b ON b.barang_id = d.barang_id
			WHERE d.transaksi_id = ?
		`, p.TransaksiID)

		parts := make([]string, 0, len(itemRows))
		for _, ir := range itemRows {
			parts = append(parts, fmt.Sprintf("%dx %s", ir.Jumlah, ir.NamaBarang))
		}
		surplus := roundTo(math.Max(0.0, p.SaldoShu-p.Hutang), 2)
		kekurangan := roundTo(math.Max(0.0, p.TotalHarga-surplus), 2)
		canReconcile := p.TotalHarga > 0 && surplus >= p.TotalHarga

		pendingList = append(pendingList, model.PendingShuReconciliationDTO{
			TransaksiID:      p.TransaksiID,
			AnggotaID:        p.AnggotaID,
			NamaAnggota:      p.NamaAnggota,
			TotalHarga:       p.TotalHarga,
			TotalKeuntungan:  p.TotalKeuntungan,
			MetodePembayaran: p.MetodePembayaran,
			ItemsSummary:     strings.Join(parts, ", "),
			CreatedAt:        formatISOString(p.CreatedAt),
			SaldoShu:         p.SaldoShu,
			Hutang:           p.Hutang,
			SurplusShu:       surplus,
			KekuranganShu:    kekurangan,
			CanReconcile:     canReconcile,
		})
	}

	return &model.ShuManagementDataDTO{
		Summary: model.ShuManagementSummaryDTO{
			TotalShu:            stat.TotalShu,
			TotalSaldo:          stat.TotalSaldo,
			TotalHutang:         stat.TotalHutang,
			TotalAnggota:        stat.TotalAnggota,
			AnggotaConsentCount: stat.AnggotaConsentCount,
			ConsentPercentage:   consentPct,
		},
		Anggota:             anggotaList,
		RiwayatKonversi:     riwayat,
		PendingReconcilable: pendingList,
	}, nil
}

func (r *AdminRepo) ProsesKonversiShu(adminID int, req *model.ProsesKonversiShuRequest) (string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return "", err
	}
	defer tx.Rollback()

	mode := strings.TrimSpace(req.Mode)
	switch mode {
	case "individual", "ke_saldo_belanja":
		if req.AnggotaID == nil || *req.AnggotaID <= 0 {
			return "", errors.New("Data anggota tidak ditemukan.")
		}
		nominal := 0.0
		if req.Nominal != nil {
			nominal = *req.Nominal
		}

		var a struct {
			NamaLengkap string  `db:"nama_lengkap"`
			Shu         float64 `db:"shu"`
		}
		if err := tx.GetContext(ctx, &a, `SELECT COALESCE(nama_lengkap, '') as nama_lengkap, COALESCE(shu, 0) as shu FROM anggota WHERE anggota_id = ?`, *req.AnggotaID); err != nil {
			return "", errors.New("Data anggota tidak ditemukan.")
		}
		if nominal <= 0 || nominal > a.Shu {
			return "", fmt.Errorf("Nominal konversi tidak valid atau melebihi saldo SHU (Tersedia: Rp %.0f).", a.Shu)
		}

		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota SET shu = shu - ?, saldo = COALESCE(saldo, 0) + ?, updated_at = CURRENT_TIMESTAMP WHERE anggota_id = ?
		`, nominal, nominal, *req.AnggotaID); err != nil {
			return "", err
		}

		ket := "Konversi SHU ke Saldo Belanja E-Wallet"
		if req.Keterangan != nil && strings.TrimSpace(*req.Keterangan) != "" {
			ket = strings.TrimSpace(*req.Keterangan)
		}
		if _, err := tx.ExecContext(ctx, `
			INSERT INTO konversi_shu (anggota_id, admin_id, nominal, tipe_konversi, keterangan, created_at, updated_at)
			VALUES (?, ?, ?, 'ke_saldo_belanja', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
		`, *req.AnggotaID, adminID, nominal, ket); err != nil {
			return "", err
		}
		if err := tx.Commit(); err != nil {
			return "", err
		}
		return fmt.Sprintf("Berhasil memindahkan SHU sebesar Rp %.0f ke Saldo Belanja %s.", nominal, a.NamaLengkap), nil

	case "pelunasan_hutang":
		if req.AnggotaID == nil || *req.AnggotaID <= 0 {
			return "", errors.New("Data anggota tidak ditemukan.")
		}
		var a struct {
			NamaLengkap string  `db:"nama_lengkap"`
			Shu         float64 `db:"shu"`
			Hutang      float64 `db:"hutang"`
		}
		if err := tx.GetContext(ctx, &a, `SELECT COALESCE(nama_lengkap, '') as nama_lengkap, COALESCE(shu, 0) as shu, COALESCE(hutang, 0) as hutang FROM anggota WHERE anggota_id = ?`, *req.AnggotaID); err != nil {
			return "", errors.New("Data anggota tidak ditemukan.")
		}
		if a.Hutang <= 0 {
			return "", errors.New("Anggota tidak memiliki tunggakan hutang.")
		}

		maxPotong := math.Min(a.Shu, a.Hutang)
		nominal := maxPotong
		if req.Nominal != nil && *req.Nominal < maxPotong {
			nominal = *req.Nominal
		}
		if nominal <= 0 {
			return "", errors.New("Saldo SHU tidak mencukupi untuk memotong hutang.")
		}

		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota SET shu = shu - ?, hutang = hutang - ?, updated_at = CURRENT_TIMESTAMP WHERE anggota_id = ?
		`, nominal, nominal, *req.AnggotaID); err != nil {
			return "", err
		}

		ket := "Kompensasi Pelunasan Hutang dari Saldo SHU"
		if req.Keterangan != nil && strings.TrimSpace(*req.Keterangan) != "" {
			ket = strings.TrimSpace(*req.Keterangan)
		}
		if _, err := tx.ExecContext(ctx, `
			INSERT INTO konversi_shu (anggota_id, admin_id, nominal, tipe_konversi, keterangan, created_at, updated_at)
			VALUES (?, ?, ?, 'pelunasan_hutang', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
		`, *req.AnggotaID, adminID, nominal, ket); err != nil {
			return "", err
		}
		if err := tx.Commit(); err != nil {
			return "", err
		}
		return fmt.Sprintf("Berhasil memotong SHU sebesar Rp %.0f untuk pelunasan hutang %s.", nominal, a.NamaLengkap), nil

	case "massal_ke_saldo", "massal":
		persentase := 100.0
		if req.Persentase != nil {
			persentase = *req.Persentase
		}
		if persentase <= 0 || persentase > 100 {
			return "", errors.New("Persentase harus antara 1 sampai 100.")
		}
		ratio := persentase / 100.0
		ket := fmt.Sprintf("Distribusi Massal SHU (%.0f%%) ke Saldo Belanja Hari Raya", persentase)
		if req.Keterangan != nil && strings.TrimSpace(*req.Keterangan) != "" {
			ket = strings.TrimSpace(*req.Keterangan)
		}

		type Row struct {
			AnggotaID int     `db:"anggota_id"`
			Shu       float64 `db:"shu"`
		}
		var rows []Row
		if err := tx.SelectContext(ctx, &rows, `SELECT anggota_id, COALESCE(shu, 0) as shu FROM anggota WHERE shu > 0`); err != nil {
			return "", err
		}

		totalConverted := 0.0
		countMembers := 0
		for _, a := range rows {
			nom := roundTo(a.Shu*ratio, 2)
			if nom <= 0 {
				continue
			}
			if _, err := tx.ExecContext(ctx, `
				UPDATE anggota SET shu = shu - ?, saldo = COALESCE(saldo, 0) + ?, updated_at = CURRENT_TIMESTAMP WHERE anggota_id = ?
			`, nom, nom, a.AnggotaID); err != nil {
				return "", err
			}
			if _, err := tx.ExecContext(ctx, `
				INSERT INTO konversi_shu (anggota_id, admin_id, nominal, tipe_konversi, keterangan, created_at, updated_at)
				VALUES (?, ?, ?, 'distribusi_hari_raya', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
			`, a.AnggotaID, adminID, nom, ket); err != nil {
				return "", err
			}
			totalConverted += nom
			countMembers++
		}
		if err := tx.Commit(); err != nil {
			return "", err
		}
		return fmt.Sprintf("Distribusi massal berhasil! Rp %.0f dipindahkan ke saldo belanja %d anggota.", totalConverted, countMembers), nil

	case "rekonsiliasi_pending":
		if req.TransaksiID == nil || *req.TransaksiID <= 0 {
			return "", errors.New("ID transaksi pending tidak valid.")
		}
		trxID := *req.TransaksiID

		var trx struct {
			TransaksiID      int     `db:"transaksi_id"`
			AnggotaID        *int    `db:"anggota_id"`
			TotalHarga       float64 `db:"total_harga"`
			TotalKeuntungan  float64 `db:"total_keuntungan"`
			MetodePembayaran string  `db:"metode_pembayaran"`
			Status           string  `db:"status"`
		}
		if err := tx.GetContext(ctx, &trx, `
			SELECT transaksi_id, anggota_id,
			       COALESCE(total_harga, 0) as total_harga,
			       COALESCE(total_keuntungan, 0) as total_keuntungan,
			       LOWER(COALESCE(metode_pembayaran, 'cash')) as metode_pembayaran,
			       COALESCE(status, '') as status
			FROM transaksi
			WHERE transaksi_id = ?
		`, trxID); err != nil {
			return "", errors.New("Transaksi tidak ditemukan.")
		}
		if trx.Status != "pending" {
			return "", errors.New("Transaksi ini sudah tidak berstatus pending.")
		}
		if trx.AnggotaID == nil || *trx.AnggotaID <= 0 {
			return "", errors.New("Transaksi tidak terhubung dengan data anggota.")
		}

		switch trx.MetodePembayaran {
		case "cash", "tunai", "qr", "qris", "transfer":
			// Eligible unpaid pending payment methods
		default:
			return "", fmt.Errorf("Metode pembayaran '%s' sudah dipotong di awal dan tidak dapat direkonsiliasi ulang dengan SHU.", trx.MetodePembayaran)
		}

		if trx.TotalHarga <= 0 {
			return "", errors.New("Nominal transaksi tidak valid untuk rekonsiliasi.")
		}

		var a struct {
			NamaLengkap string  `db:"nama_lengkap"`
			Shu         float64 `db:"shu"`
			Hutang      float64 `db:"hutang"`
		}
		if err := tx.GetContext(ctx, &a, `
			SELECT COALESCE(nama_lengkap, '') as nama_lengkap,
			       COALESCE(shu, 0) as shu,
			       COALESCE(hutang, 0) as hutang
			FROM anggota WHERE anggota_id = ?
		`, *trx.AnggotaID); err != nil {
			return "", errors.New("Data anggota tidak ditemukan.")
		}

		surplusShu := roundTo(math.Max(0.0, a.Shu-a.Hutang), 2)
		if surplusShu < trx.TotalHarga {
			return "", fmt.Errorf(
				"Surplus SHU di atas kolateral hutang tidak mencukupi (Surplus bebas: Rp %.0f, Tagihan: Rp %.0f, Kolateral hutang terkunci: Rp %.0f).",
				surplusShu, trx.TotalHarga, a.Hutang,
			)
		}

		// Step 1: Deduct from surplus SHU while strictly preserving anggota.hutang untouched (shu_akhir >= hutang).
		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota
			SET shu = shu - ?, updated_at = CURRENT_TIMESTAMP
			WHERE anggota_id = ?
		`, trx.TotalHarga, *trx.AnggotaID); err != nil {
			return "", err
		}

		// Step 2: Settle pending transaction as 'ewallet' (funded by converted SHU) so cashier cash drawer & bank QR/Transfer stay exact.
		resUpd, err := tx.ExecContext(ctx, `
			UPDATE transaksi
			SET status = 'selesai', metode_pembayaran = 'ewallet', kasir_id = COALESCE(kasir_id, ?)
			WHERE transaksi_id = ? AND status = 'pending'
		`, adminID, trxID)
		if err != nil {
			return "", err
		}
		if rowsAff, _ := resUpd.RowsAffected(); rowsAff == 0 {
			return "", errors.New("Transaksi sudah diproses oleh sesi lain.")
		}

		// Step 3: Now that transaction is 'selesai', distribute its earned SHU (60% Anggota, 10% Pengurus, 30% Cadangan).
		nowStr := nowWIBString()
		tahun := fmt.Sprintf("%d", nowWIB().Year())
		if trx.TotalKeuntungan > 0 {
			shu60 := roundTo(trx.TotalKeuntungan*0.60, 2)
			shu10 := roundTo(trx.TotalKeuntungan*0.10, 2)
			shu30 := roundTo(trx.TotalKeuntungan*0.30, 2)

			if _, err := tx.ExecContext(ctx, `
				UPDATE anggota SET shu = shu + ?, updated_at = CURRENT_TIMESTAMP WHERE anggota_id = ?
			`, shu60, *trx.AnggotaID); err != nil {
				return "", err
			}
			if _, err := tx.ExecContext(ctx, `
				INSERT INTO shu_distribusi (anggota_id, tahun, shu_60_percent, shu_10_percent, shu_30_percent, created_at)
				VALUES (?, ?, ?, ?, ?, ?)
			`, *trx.AnggotaID, tahun, shu60, shu10, shu30, nowStr); err != nil {
				return "", err
			}
		}

		// Step 4: Record audit trail in konversi_shu.
		ket := fmt.Sprintf(
			"Rekonsiliasi Transaksi Pending #%d (awal: %s) via Surplus SHU — Kolateral Hutang Terjaga",
			trxID, strings.ToUpper(trx.MetodePembayaran),
		)
		if req.Keterangan != nil && strings.TrimSpace(*req.Keterangan) != "" {
			ket = strings.TrimSpace(*req.Keterangan)
		}
		if _, err := tx.ExecContext(ctx, `
			INSERT INTO konversi_shu (anggota_id, admin_id, nominal, tipe_konversi, keterangan, created_at, updated_at)
			VALUES (?, ?, ?, 'rekonsiliasi_pending', ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
		`, *trx.AnggotaID, adminID, trx.TotalHarga, ket); err != nil {
			return "", err
		}

		if err := tx.Commit(); err != nil {
			return "", err
		}
		return fmt.Sprintf(
			"Transaksi #%d (%s) berhasil direkonsiliasi sebesar Rp %.0f menggunakan Surplus SHU tanpa mengurangi kolateral hutang.",
			trxID, a.NamaLengkap, trx.TotalHarga,
		), nil

	default:
		return "", errors.New("Mode konversi tidak valid.")
	}
}

func (r *AdminRepo) GetShuDistribusi(tahun string, limit int) (*model.ShuDistribusiResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if limit <= 0 {
		limit = 100
	}

	var agg struct {
		TotalDistribusi int     `db:"total_distribusi"`
		TotalShu60      float64 `db:"total_shu_60"`
		TotalShu10      float64 `db:"total_shu_10"`
		TotalShu30      float64 `db:"total_shu_30"`
		TotalAllShu     float64 `db:"total_all_shu"`
	}
	if err := r.db.GetContext(ctx, &agg, `
		SELECT COUNT(*) as total_distribusi,
		       COALESCE(SUM(shu_60_percent), 0) as total_shu_60,
		       COALESCE(SUM(shu_10_percent), 0) as total_shu_10,
		       COALESCE(SUM(shu_30_percent), 0) as total_shu_30,
		       COALESCE(SUM(COALESCE(shu_60_percent, 0) + COALESCE(shu_10_percent, 0) + COALESCE(shu_30_percent, 0)), 0) as total_all_shu
		FROM shu_distribusi
	`); err != nil {
		return nil, err
	}

	type Row struct {
		ShuID        int     `db:"shu_id"`
		AnggotaID    int     `db:"anggota_id"`
		Tahun        string  `db:"tahun"`
		NamaAnggota  string  `db:"nama_anggota"`
		Shu60Percent float64 `db:"shu_60_percent"`
		Shu10Percent float64 `db:"shu_10_percent"`
		Shu30Percent float64 `db:"shu_30_percent"`
		CreatedAt    *string `db:"created_at"`
	}

	query := `
		SELECT s.shu_id, COALESCE(s.anggota_id, 0) as anggota_id,
		       COALESCE(s.tahun, '') as tahun,
		       COALESCE(a.nama_lengkap, '') as nama_anggota,
		       COALESCE(s.shu_60_percent, 0) as shu_60_percent,
		       COALESCE(s.shu_10_percent, 0) as shu_10_percent,
		       COALESCE(s.shu_30_percent, 0) as shu_30_percent,
		       s.created_at
		FROM shu_distribusi s
		LEFT JOIN anggota a ON a.anggota_id = s.anggota_id
	`
	var args []interface{}
	tahunAktif := "All"
	if strings.TrimSpace(tahun) != "" {
		tahunAktif = strings.TrimSpace(tahun)
		query += ` WHERE s.tahun = ?`
		args = append(args, tahunAktif)
	}
	query += ` ORDER BY s.created_at DESC, s.shu_id DESC LIMIT ?`
	args = append(args, limit)

	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, query, args...); err != nil {
		return nil, err
	}

	data := make([]model.ShuDistribusiItemDTO, 0, len(rows))
	for _, row := range rows {
		data = append(data, model.ShuDistribusiItemDTO{
			ShuID:        row.ShuID,
			AnggotaID:    row.AnggotaID,
			Tahun:        row.Tahun,
			NamaAnggota:  row.NamaAnggota,
			Shu60Percent: row.Shu60Percent,
			Shu10Percent: row.Shu10Percent,
			Shu30Percent: row.Shu30Percent,
			TotalShu:     row.Shu60Percent + row.Shu10Percent + row.Shu30Percent,
			CreatedAt:    formatISOString(row.CreatedAt),
		})
	}

	return &model.ShuDistribusiResponse{
		Success: true,
		Data:    data,
		Summary: &model.ShuDistribusiSummaryDTO{
			TotalShu60:      agg.TotalShu60,
			TotalShu10:      agg.TotalShu10,
			TotalShu30:      agg.TotalShu30,
			TotalAllShu:     agg.TotalAllShu,
			TotalDistribusi: agg.TotalDistribusi,
			TahunAktif:      tahunAktif,
		},
	}, nil
}

// ─── Pengeluaran Operasional ─────────────────────────────────────────────────

func (r *AdminRepo) GetPengeluaran(tglAwal, tglAkhir, search string) (*model.PengeluaranListResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	whereParts := []string{"1=1"}
	var args []interface{}

	if strings.TrimSpace(tglAwal) != "" {
		whereParts = append(whereParts, "DATE(tanggal) >= ?")
		args = append(args, strings.TrimSpace(tglAwal))
	}
	if strings.TrimSpace(tglAkhir) != "" {
		whereParts = append(whereParts, "DATE(tanggal) <= ?")
		args = append(args, strings.TrimSpace(tglAkhir))
	}
	if strings.TrimSpace(search) != "" {
		pat := "%" + strings.TrimSpace(search) + "%"
		whereParts = append(whereParts, "(nama_pengeluaran LIKE ? OR kategori LIKE ? OR keterangan LIKE ?)")
		args = append(args, pat, pat, pat)
	}

	whereSQL := strings.Join(whereParts, " AND ")

	var totalNominal float64
	_ = r.db.GetContext(ctx, &totalNominal, `SELECT COALESCE(SUM(nominal), 0) FROM pengeluaran_operasional WHERE `+whereSQL, args...)

	type Row struct {
		PengeluaranID   int     `db:"pengeluaran_id"`
		NamaPengeluaran string  `db:"nama_pengeluaran"`
		Nominal         float64 `db:"nominal"`
		Kategori        *string `db:"kategori"`
		Tanggal         string  `db:"tanggal"`
		Keterangan      *string `db:"keterangan"`
		CreatedBy       *int    `db:"created_by"`
		CreatedAt       *string `db:"created_at"`
	}

	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, `
		SELECT pengeluaran_id, nama_pengeluaran, COALESCE(nominal, 0) as nominal,
		       kategori, COALESCE(tanggal, '') as tanggal, keterangan, created_by, created_at
		FROM pengeluaran_operasional
		WHERE `+whereSQL+`
		ORDER BY tanggal DESC, created_at DESC, pengeluaran_id DESC
	`, args...); err != nil {
		return nil, err
	}

	data := make([]model.PengeluaranDTO, 0, len(rows))
	for _, row := range rows {
		tgl := row.Tanggal
		if d := formatDateOnly(&tgl); d != nil {
			tgl = *d
		}
		data = append(data, model.PengeluaranDTO{
			PengeluaranID:   row.PengeluaranID,
			NamaPengeluaran: row.NamaPengeluaran,
			Nominal:         row.Nominal,
			Kategori:        row.Kategori,
			Tanggal:         tgl,
			Keterangan:      row.Keterangan,
			CreatedBy:       row.CreatedBy,
			CreatedAt:       formatISOString(row.CreatedAt),
		})
	}

	return &model.PengeluaranListResponse{
		Success:          true,
		TotalPengeluaran: totalNominal,
		Data:             data,
	}, nil
}

func (r *AdminRepo) TambahPengeluaran(adminID int, req *model.TambahPengeluaranRequest) (*model.PengeluaranDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	kategori := "Operasional"
	if req.Kategori != nil && strings.TrimSpace(*req.Kategori) != "" {
		kategori = strings.TrimSpace(*req.Kategori)
	}
	tanggal := time.Now().In(time.Local).Format("2006-01-02")
	if req.Tanggal != nil && strings.TrimSpace(*req.Tanggal) != "" {
		if d := formatDateOnly(req.Tanggal); d != nil {
			tanggal = *d
		}
	}

	res, err := r.db.ExecContext(ctx, `
		INSERT INTO pengeluaran_operasional (nama_pengeluaran, nominal, kategori, tanggal, keterangan, created_by, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
	`, req.NamaPengeluaran, req.Nominal, kategori, tanggal, nullIfBlank(req.Keterangan), adminID)
	if err != nil {
		return nil, err
	}

	id64, _ := res.LastInsertId()
	nowISO := time.Now().In(time.Local).Format(time.RFC3339)
	return &model.PengeluaranDTO{
		PengeluaranID:   int(id64),
		NamaPengeluaran: req.NamaPengeluaran,
		Nominal:         req.Nominal,
		Kategori:        &kategori,
		Tanggal:         tanggal,
		Keterangan:      req.Keterangan,
		CreatedBy:       &adminID,
		CreatedAt:       &nowISO,
	}, nil
}

func (r *AdminRepo) UpdatePengeluaran(id int, req *model.TambahPengeluaranRequest) (*model.PengeluaranDTO, bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var exists int
	if err := r.db.GetContext(ctx, &exists, `SELECT COUNT(*) FROM pengeluaran_operasional WHERE pengeluaran_id = ?`, id); err != nil || exists == 0 {
		return nil, false, err
	}

	kategori := "Operasional"
	if req.Kategori != nil && strings.TrimSpace(*req.Kategori) != "" {
		kategori = strings.TrimSpace(*req.Kategori)
	}
	tanggal := time.Now().In(time.Local).Format("2006-01-02")
	if req.Tanggal != nil && strings.TrimSpace(*req.Tanggal) != "" {
		if d := formatDateOnly(req.Tanggal); d != nil {
			tanggal = *d
		}
	}

	if _, err := r.db.ExecContext(ctx, `
		UPDATE pengeluaran_operasional
		SET nama_pengeluaran = ?, nominal = ?, kategori = ?, tanggal = ?, keterangan = ?, updated_at = CURRENT_TIMESTAMP
		WHERE pengeluaran_id = ?
	`, req.NamaPengeluaran, req.Nominal, kategori, tanggal, nullIfBlank(req.Keterangan), id); err != nil {
		return nil, true, err
	}

	return &model.PengeluaranDTO{
		PengeluaranID:   id,
		NamaPengeluaran: req.NamaPengeluaran,
		Nominal:         req.Nominal,
		Kategori:        &kategori,
		Tanggal:         tanggal,
		Keterangan:      req.Keterangan,
	}, true, nil
}

func (r *AdminRepo) HapusPengeluaran(id int) (bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	res, err := r.db.ExecContext(ctx, `DELETE FROM pengeluaran_operasional WHERE pengeluaran_id = ?`, id)
	if err != nil {
		return false, err
	}
	affected, _ := res.RowsAffected()
	return affected > 0, nil
}

// ─── Cash Adjustments ────────────────────────────────────────────────────────

func (r *AdminRepo) GetCashAdjustments() ([]model.CashAdjustmentDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		AdjustmentID     int     `db:"adjustment_id"`
		AdjustmentDate   string  `db:"adjustment_date"`
		Type             string  `db:"type"`
		Amount           float64 `db:"amount"`
		Direction        string  `db:"direction"`
		Source           string  `db:"source"`
		Reason           string  `db:"reason"`
		Reference        *string `db:"reference"`
		Status           string  `db:"status"`
		CreatedAt        *string `db:"created_at"`
		CreatedBy        int     `db:"created_by"`
		CreatorUsername  string  `db:"creator_username"`
		ApprovedBy       *int    `db:"approved_by"`
		ApproverUsername *string `db:"approver_username"`
	}

	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, `
		SELECT ca.adjustment_id, COALESCE(ca.adjustment_date, '') as adjustment_date,
		       ca.type, COALESCE(ca.amount, 0) as amount, ca.direction, ca.source,
		       ca.reason, ca.reference, ca.status, ca.created_at,
		       ca.created_by, COALESCE(cu.username, '') as creator_username,
		       ca.approved_by, au.username as approver_username
		FROM cash_adjustments ca
		LEFT JOIN users cu ON cu.user_id = ca.created_by
		LEFT JOIN users au ON au.user_id = ca.approved_by
		ORDER BY ca.adjustment_date DESC, ca.adjustment_id DESC
	`); err != nil {
		return nil, err
	}

	list := make([]model.CashAdjustmentDTO, 0, len(rows))
	for _, row := range rows {
		adjDate := row.AdjustmentDate
		if d := formatDateOnly(&adjDate); d != nil {
			adjDate = *d
		}
		var creator *model.SimpleUsernameDTO
		if row.CreatedBy > 0 {
			creator = &model.SimpleUsernameDTO{UserID: row.CreatedBy, Username: row.CreatorUsername}
		}
		var approver *model.SimpleUsernameDTO
		if row.ApprovedBy != nil && row.ApproverUsername != nil {
			approver = &model.SimpleUsernameDTO{UserID: *row.ApprovedBy, Username: *row.ApproverUsername}
		}
		list = append(list, model.CashAdjustmentDTO{
			AdjustmentID:   row.AdjustmentID,
			AdjustmentDate: adjDate,
			Type:           row.Type,
			Amount:         row.Amount,
			Direction:      row.Direction,
			Source:         row.Source,
			Reason:         row.Reason,
			Reference:      row.Reference,
			Status:         row.Status,
			CreatedAt:      formatISOString(row.CreatedAt),
			Creator:        creator,
			Approver:       approver,
		})
	}
	return list, nil
}

func (r *AdminRepo) StoreCashAdjustment(adminID int, req *model.CashAdjustmentRequest) (*model.CashAdjustmentDTO, bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if req.Reference != nil && strings.TrimSpace(*req.Reference) != "" {
		var dup int
		_ = r.db.GetContext(ctx, &dup, `SELECT COUNT(*) FROM cash_adjustments WHERE reference = ?`, strings.TrimSpace(*req.Reference))
		if dup > 0 {
			return nil, true, errors.New("Duplikasi terdeteksi: Penyesuaian dengan referensi ini sudah ada.")
		}
	}

	adjDate := req.AdjustmentDate
	if d := formatDateOnly(&adjDate); d != nil {
		adjDate = *d
	}

	res, err := r.db.ExecContext(ctx, `
		INSERT INTO cash_adjustments (adjustment_date, type, amount, direction, source, reason, reference, status, created_by, approved_by, approved_at, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, ?, ?, 'APPROVED', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
	`, adjDate, req.Type, req.Amount, req.Direction, req.Source, req.Reason, nullIfBlank(req.Reference), adminID, adminID)
	if err != nil {
		return nil, false, err
	}

	id64, _ := res.LastInsertId()
	var username string
	_ = r.db.GetContext(ctx, &username, `SELECT COALESCE(username, 'Admin') FROM users WHERE user_id = ?`, adminID)
	nowISO := time.Now().In(time.Local).Format(time.RFC3339)

	return &model.CashAdjustmentDTO{
		AdjustmentID:   int(id64),
		AdjustmentDate: adjDate,
		Type:           req.Type,
		Amount:         req.Amount,
		Direction:      req.Direction,
		Source:         req.Source,
		Reason:         req.Reason,
		Reference:      req.Reference,
		Status:         "APPROVED",
		CreatedAt:      &nowISO,
		Creator:        &model.SimpleUsernameDTO{UserID: adminID, Username: username},
		Approver:       &model.SimpleUsernameDTO{UserID: adminID, Username: username},
	}, false, nil
}

// ─── Data Kasir, Selisih Kasir, Tarik Tunai ──────────────────────────────────

func (r *AdminRepo) GetDataKasir() ([]model.KasirDropdownDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		UserID      int     `db:"user_id"`
		Username    string  `db:"username"`
		NamaLengkap *string `db:"nama_lengkap"`
	}
	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, `
		SELECT DISTINCT u.user_id, u.username,
		       COALESCE(NULLIF(a.nama_lengkap, ''), u.username) as nama_lengkap
		FROM users u
		LEFT JOIN anggota a ON a.user_id = u.user_id
		LEFT JOIN jabatan_anggota j ON j.user_id = u.user_id AND j.status = 'aktif' AND j.role = 'kasir'
		WHERE u.role = 'kasir' OR j.jabatan_id IS NOT NULL
		ORDER BY u.username ASC
	`); err != nil {
		return nil, err
	}

	list := make([]model.KasirDropdownDTO, 0, len(rows))
	for _, row := range rows {
		list = append(list, model.KasirDropdownDTO{
			UserID:      row.UserID,
			Username:    row.Username,
			NamaLengkap: row.NamaLengkap,
		})
	}
	return list, nil
}

func (r *AdminRepo) GetLaporanSelisihKasir() (*model.LaporanSelisihDataDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		SerahID       int     `db:"serah_id"`
		KasirFrom     int     `db:"kasir_from"`
		KasirTo       int     `db:"kasir_to"`
		KasirFromName *string `db:"kasir_from_name"`
		KasirToName   *string `db:"kasir_to_name"`
		HasilOpname   *string `db:"hasil_opname"`
		CreatedAt     *string `db:"created_at"`
	}
	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, `
		SELECT st.serah_id,
		       COALESCE(st.kasir_from, 0) as kasir_from,
		       COALESCE(st.kasir_to, 0) as kasir_to,
		       uf.username as kasir_from_name,
		       ut.username as kasir_to_name,
		       st.hasil_opname, st.created_at
		FROM serah_terima_kasir st
		LEFT JOIN users uf ON uf.user_id = st.kasir_from
		LEFT JOIN users ut ON ut.user_id = st.kasir_to
		WHERE st.status = 'approved'
		ORDER BY st.created_at DESC, st.serah_id DESC
	`); err != nil {
		return nil, err
	}

	type opnamePayload struct {
		Summary *struct {
			TotalMinusNominal float64 `json:"totalMinusNominal"`
		} `json:"summary"`
		UangFisik      float64 `json:"uang_fisik"`
		SaldoKasSistem float64 `json:"saldo_kas_sistem"`
		SelisihKas     float64 `json:"selisih_kas"`
		Catatan        *string `json:"catatan"`
		Items          []struct {
			NamaBarang     string  `json:"nama_barang"`
			Selisih        int     `json:"selisih"`
			HargaJual      float64 `json:"harga_jual"`
			SelisihNominal float64 `json:"selisih_nominal"`
		} `json:"items"`
	}

	lossOrder := make([]int, 0)
	lossMap := make(map[int]*model.RekapSelisihKasirDTO)
	detailedLogs := make([]model.RiwayatSelisihShiftDTO, 0)

	for _, row := range rows {
		if row.HasilOpname == nil || strings.TrimSpace(*row.HasilOpname) == "" {
			continue
		}
		var parsed opnamePayload
		if err := json.Unmarshal([]byte(*row.HasilOpname), &parsed); err != nil || parsed.Summary == nil {
			continue
		}

		totalMinusNominal := parsed.Summary.TotalMinusNominal
		selisihKas := parsed.SelisihKas
		minusKasNominal := 0.0
		if selisihKas < 0 {
			minusKasNominal = math.Abs(selisihKas)
		}
		totalKerugianShift := totalMinusNominal + minusKasNominal

		fromName := fmt.Sprintf("Kasir #%d", row.KasirFrom)
		if row.KasirFromName != nil && strings.TrimSpace(*row.KasirFromName) != "" {
			fromName = *row.KasirFromName
		}
		toName := fmt.Sprintf("Kasir #%d", row.KasirTo)
		if row.KasirToName != nil && strings.TrimSpace(*row.KasirToName) != "" {
			toName = *row.KasirToName
		}

		rekap, exists := lossMap[row.KasirFrom]
		if !exists {
			rekap = &model.RekapSelisihKasirDTO{
				KasirID:   row.KasirFrom,
				KasirName: fromName,
			}
			lossMap[row.KasirFrom] = rekap
			lossOrder = append(lossOrder, row.KasirFrom)
		}

		rekap.TotalShiftSelesai++
		if totalKerugianShift > 0 {
			rekap.TotalShiftAdaSelisih++
			rekap.TotalMinusBarangNominal += totalMinusNominal
			rekap.TotalMinusKasNominal += minusKasNominal
			rekap.TotalAkumulasiKerugian += totalKerugianShift
		}

		discrepantItems := make([]model.DiscrepantItemDTO, 0)
		for _, it := range parsed.Items {
			if it.Selisih != 0 {
				discrepantItems = append(discrepantItems, model.DiscrepantItemDTO{
					NamaBarang:     it.NamaBarang,
					Selisih:        it.Selisih,
					HargaJual:      it.HargaJual,
					SelisihNominal: it.SelisihNominal,
				})
			}
		}

		detailedLogs = append(detailedLogs, model.RiwayatSelisihShiftDTO{
			SerahID:                 row.SerahID,
			KasirFromName:           fromName,
			KasirToName:             toName,
			CreatedAt:               formatISOString(row.CreatedAt),
			UangFisik:               parsed.UangFisik,
			SaldoKasSistem:          parsed.SaldoKasSistem,
			SelisihKas:              selisihKas,
			TotalMinusBarangNominal: totalMinusNominal,
			TotalKerugianShift:      totalKerugianShift,
			Catatan:                 parsed.Catatan,
			DiscrepantItems:         discrepantItems,
		})
	}

	rekapList := make([]model.RekapSelisihKasirDTO, 0, len(lossOrder))
	for _, id := range lossOrder {
		rekapList = append(rekapList, *lossMap[id])
	}

	return &model.LaporanSelisihDataDTO{
		RekapPerKasir:  rekapList,
		RiwayatSelisih: detailedLogs,
	}, nil
}

func (r *AdminRepo) GetLaporanTarikTunai() (*model.LaporanTarikTunaiResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		TarikID        int      `db:"tarik_id"`
		NamaAnggota    string   `db:"nama_anggota"`
		KasirName      string   `db:"kasir_name"`
		Nominal        float64  `db:"nominal"`
		SumberDana     string   `db:"sumber_dana"`
		TransaksiID    *int     `db:"transaksi_id"`
		BelanjaNominal *float64 `db:"belanja_nominal"`
		PersetujuanShu int      `db:"persetujuan_shu"`
		Keterangan     *string  `db:"keterangan"`
		CreatedAt      *string  `db:"created_at"`
	}

	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, `
		SELECT t.tarik_id,
		       COALESCE(a.nama_lengkap, 'Anggota') as nama_anggota,
		       COALESCE(u.username, 'Kasir') as kasir_name,
		       COALESCE(t.nominal, 0) as nominal,
		       COALESCE(t.sumber_dana, 'shu') as sumber_dana,
		       t.transaksi_id,
		       trx.total_harga as belanja_nominal,
		       COALESCE(t.persetujuan_shu, 1) as persetujuan_shu,
		       t.keterangan,
		       t.created_at
		FROM tarik_tunai t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN users u ON u.user_id = t.kasir_id
		LEFT JOIN transaksi trx ON trx.transaksi_id = t.transaksi_id
		WHERE t.status IN ('completed', 'approved')
		ORDER BY t.created_at DESC, t.tarik_id DESC
	`); err != nil {
		return nil, err
	}

	var totalNominal, totalSales float64
	list := make([]model.TarikTunaiReportItemDTO, 0, len(rows))
	for _, row := range rows {
		bNom := 0.0
		if row.BelanjaNominal != nil {
			bNom = *row.BelanjaNominal
		}
		totalNominal += row.Nominal
		totalSales += bNom

		list = append(list, model.TarikTunaiReportItemDTO{
			TarikID:        row.TarikID,
			NamaAnggota:    row.NamaAnggota,
			KasirName:      row.KasirName,
			Nominal:        row.Nominal,
			SumberDana:     row.SumberDana,
			TransaksiID:    row.TransaksiID,
			BelanjaNominal: bNom,
			PersetujuanShu: row.PersetujuanShu != 0,
			Keterangan:     row.Keterangan,
			CreatedAt:      formatISOString(row.CreatedAt),
		})
	}

	rasio := 0.0
	if totalNominal > 0 {
		rasio = roundTo((totalSales/totalNominal)*100.0, 1)
	}

	return &model.LaporanTarikTunaiResponse{
		Success: true,
		Data:    list,
		Summary: &model.TarikTunaiReportSummaryDTO{
			TotalPenarikanCount:  len(rows),
			TotalNominalKeluar:   totalNominal,
			TotalSalesKontribusi: totalSales,
			RasioSalesToTarik:    rasio,
		},
	}, nil
}

// ─── Full Laporan Transaksi & Kesehatan Koperasi ─────────────────────────────

func (r *AdminRepo) GetLaporanTransaksi(req *model.LaporanTransaksiRequest) (*model.LaporanTransaksiResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()

	if req == nil {
		req = &model.LaporanTransaksiRequest{}
	}

	var startDateTime, endDateTime *string
	whereParts := []string{"t.status = 'selesai'"}
	var args []interface{}

	if req.TanggalAwal != nil && strings.TrimSpace(*req.TanggalAwal) != "" {
		if d := formatDateOnly(req.TanggalAwal); d != nil {
			s := *d + " 00:00:00"
			startDateTime = &s
			whereParts = append(whereParts, "t.created_at >= ?")
			args = append(args, s)
		}
	}
	if req.TanggalAkhir != nil && strings.TrimSpace(*req.TanggalAkhir) != "" {
		if d := formatDateOnly(req.TanggalAkhir); d != nil {
			s := *d + " 23:59:59"
			endDateTime = &s
			whereParts = append(whereParts, "t.created_at <= ?")
			args = append(args, s)
		}
	}
	metode := ""
	if req.MetodePembayaran != nil {
		metode = strings.TrimSpace(*req.MetodePembayaran)
	}
	if metode != "" && metode != "all" {
		whereParts = append(whereParts, "t.metode_pembayaran = ?")
		args = append(args, metode)
	}
	kasirID := strings.TrimSpace(string(req.KasirID))
	if kasirID != "" && kasirID != "all" {
		whereParts = append(whereParts, "t.kasir_id = ?")
		args = append(args, kasirID)
	}
	if req.PembeliType != nil {
		switch strings.TrimSpace(*req.PembeliType) {
		case "anggota":
			whereParts = append(whereParts, "t.anggota_id IS NOT NULL")
		case "umum":
			whereParts = append(whereParts, "t.anggota_id IS NULL")
		}
	}
	if req.Search != nil && strings.TrimSpace(*req.Search) != "" {
		pat := "%" + strings.TrimSpace(*req.Search) + "%"
		castExpr := "CAST(t.transaksi_id AS CHAR)"
		if r.isSQLite() {
			castExpr = "CAST(t.transaksi_id AS TEXT)"
		}
		whereParts = append(whereParts, fmt.Sprintf("(%s LIKE ? OR a.nama_lengkap LIKE ? OR u.username LIKE ?)", castExpr))
		args = append(args, pat, pat, pat)
	}

	whereSQL := strings.Join(whereParts, " AND ")
	joinFrom := `
		FROM transaksi t
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN users u ON u.user_id = t.kasir_id
		WHERE ` + whereSQL

	// 1. Summary aggregates
	var sumAgg struct {
		TotalTransaksi  int     `db:"total_transaksi"`
		TotalPendapatan float64 `db:"total_pendapatan"`
		TotalKeuntungan float64 `db:"total_keuntungan"`
		TotalCash             float64 `db:"total_cash"`
		TotalEwallet          float64 `db:"total_ewallet"`
		TotalHutang           float64 `db:"total_hutang"`
		TotalQr               float64 `db:"total_qr"`
		TotalTransfer         float64 `db:"total_transfer"`
		TotalPotongTarikTunai float64 `db:"total_potong_tarik_tunai"`
		OmsetAnggota          float64 `db:"omset_anggota"`
		OmsetUmum             float64 `db:"omset_umum"`
		LabaAnggota           float64 `db:"laba_anggota"`
		LabaUmum              float64 `db:"laba_umum"`
	}
	if err := r.db.GetContext(ctx, &sumAgg, `
		SELECT COUNT(*) as total_transaksi,
		       COALESCE(SUM(t.total_harga), 0) as total_pendapatan,
		       COALESCE(SUM(t.total_keuntungan), 0) as total_keuntungan,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran IN ('cash', 'tunai') THEN t.total_harga ELSE 0 END), 0) as total_cash,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'ewallet' THEN t.total_harga ELSE 0 END), 0) as total_ewallet,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'hutang' THEN t.total_harga ELSE 0 END), 0) as total_hutang,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'qr' THEN t.total_harga ELSE 0 END), 0) as total_qr,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'transfer' THEN t.total_harga ELSE 0 END), 0) as total_transfer,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'potong_tarik_tunai' THEN t.total_harga ELSE 0 END), 0) as total_potong_tarik_tunai,
		       COALESCE(SUM(CASE WHEN t.anggota_id IS NOT NULL THEN t.total_harga ELSE 0 END), 0) as omset_anggota,
		       COALESCE(SUM(CASE WHEN t.anggota_id IS NULL THEN t.total_harga ELSE 0 END), 0) as omset_umum,
		       COALESCE(SUM(CASE WHEN t.anggota_id IS NOT NULL THEN t.total_keuntungan ELSE 0 END), 0) as laba_anggota,
		       COALESCE(SUM(CASE WHEN t.anggota_id IS NULL THEN t.total_keuntungan ELSE 0 END), 0) as laba_umum
	`+joinFrom, args...); err != nil {
		return nil, err
	}

	totalTransaksi := sumAgg.TotalTransaksi
	totalPendapatan := sumAgg.TotalPendapatan
	totalKeuntungan := sumAgg.TotalKeuntungan
	totalHpp := totalPendapatan - totalKeuntungan
	avgTransaksi := 0.0
	if totalTransaksi > 0 {
		avgTransaksi = roundTo(totalPendapatan/float64(totalTransaksi), 2)
	}

	breakdownPembayaran := &model.BreakdownPembayaranDTO{
		Cash:     sumAgg.TotalCash,
		Ewallet:  sumAgg.TotalEwallet,
		Hutang:   sumAgg.TotalHutang,
		Qr:       sumAgg.TotalQr,
		Transfer: sumAgg.TotalTransfer,
	}

	// 2. Breakdown Kasir
	type KasirAggRow struct {
		KasirID        *int    `db:"kasir_id"`
		KasirUsername  string  `db:"kasir_username"`
		TotalTransaksi int     `db:"total_transaksi"`
		TotalOmset     float64 `db:"total_omset"`
		TotalLaba      float64 `db:"total_laba"`
	}
	var kasirRows []KasirAggRow
	_ = r.db.SelectContext(ctx, &kasirRows, `
		SELECT t.kasir_id, COALESCE(u.username, 'System') as kasir_username,
		       COUNT(*) as total_transaksi,
		       COALESCE(SUM(t.total_harga), 0) as total_omset,
		       COALESCE(SUM(t.total_keuntungan), 0) as total_laba
	`+joinFrom+` GROUP BY t.kasir_id, u.username`, args...)
	breakdownKasir := make([]model.BreakdownKasirDTO, 0, len(kasirRows))
	for _, kr := range kasirRows {
		breakdownKasir = append(breakdownKasir, model.BreakdownKasirDTO{
			KasirID:        kr.KasirID,
			KasirUsername:  kr.KasirUsername,
			TotalTransaksi: kr.TotalTransaksi,
			TotalOmset:     kr.TotalOmset,
			TotalLaba:      kr.TotalLaba,
		})
	}

	// 3. Transaksi Harian
	type HarianRow struct {
		Tanggal         string  `db:"tanggal"`
		JumlahTransaksi int     `db:"jumlah_transaksi"`
		TotalPendapatan float64 `db:"total_pendapatan"`
		TotalKeuntungan float64 `db:"total_keuntungan"`
	}
	var harianRows []HarianRow
	_ = r.db.SelectContext(ctx, &harianRows, `
		SELECT COALESCE(DATE(t.created_at), '') as tanggal,
		       COUNT(*) as jumlah_transaksi,
		       COALESCE(SUM(t.total_harga), 0) as total_pendapatan,
		       COALESCE(SUM(t.total_keuntungan), 0) as total_keuntungan
	`+joinFrom+` GROUP BY DATE(t.created_at) ORDER BY tanggal ASC`, args...)
	transaksiHarian := make([]model.TransaksiHarianDTO, 0, len(harianRows))
	for _, hr := range harianRows {
		tgl := hr.Tanggal
		if d := formatDateOnly(&tgl); d != nil {
			tgl = *d
		}
		transaksiHarian = append(transaksiHarian, model.TransaksiHarianDTO{
			Tanggal:         tgl,
			JumlahTransaksi: hr.JumlahTransaksi,
			TotalPendapatan: hr.TotalPendapatan,
			TotalKeuntungan: hr.TotalKeuntungan,
		})
	}

	// 4. Restock outflow & Cash Adjustments & Inventory Valuation
	restockWhere := []string{"sumber_dana != 'hutang_supplier'"}
	var restockArgs []interface{}
	if startDateTime != nil {
		restockWhere = append(restockWhere, "created_at >= ?")
		restockArgs = append(restockArgs, *startDateTime)
	}
	if endDateTime != nil {
		restockWhere = append(restockWhere, "created_at <= ?")
		restockArgs = append(restockArgs, *endDateTime)
	}
	var totalPembelianInventory float64
	_ = r.db.GetContext(ctx, &totalPembelianInventory, `SELECT COALESCE(SUM(total_biaya), 0) FROM riwayat_restock WHERE `+strings.Join(restockWhere, " AND "), restockArgs...)

	adjWhere := []string{"ca.status = 'APPROVED'"}
	var adjArgs []interface{}
	if startDateTime != nil {
		adjWhere = append(adjWhere, "ca.adjustment_date >= ?")
		adjArgs = append(adjArgs, (*startDateTime)[:10])
	}
	if endDateTime != nil {
		adjWhere = append(adjWhere, "ca.adjustment_date <= ?")
		adjArgs = append(adjArgs, (*endDateTime)[:10])
	}
	if metode != "" && metode != "all" {
		if metode == "cash" {
			adjWhere = append(adjWhere, "ca.source = 'CASH'")
		} else if metode == "transfer" || metode == "ewallet" || metode == "qr" {
			adjWhere = append(adjWhere, "ca.source = 'BANK'")
		} else {
			adjWhere = append(adjWhere, "1 = 0")
		}
	}
	adjWhereSQL := strings.Join(adjWhere, " AND ")

	var adjAgg struct {
		AdjIn  float64 `db:"adj_in"`
		AdjOut float64 `db:"adj_out"`
	}
	_ = r.db.GetContext(ctx, &adjAgg, `
		SELECT COALESCE(SUM(CASE WHEN ca.direction = 'IN' THEN ca.amount ELSE 0 END), 0) as adj_in,
		       COALESCE(SUM(CASE WHEN ca.direction = 'OUT' THEN ca.amount ELSE 0 END), 0) as adj_out
		FROM cash_adjustments ca WHERE `+adjWhereSQL, adjArgs...)
	historicalCashAdjustment := adjAgg.AdjIn - adjAgg.AdjOut

	type AdjRow struct {
		AdjustmentID     int     `db:"adjustment_id"`
		AdjustmentDate   string  `db:"adjustment_date"`
		Type             string  `db:"type"`
		Amount           float64 `db:"amount"`
		Direction        string  `db:"direction"`
		Source           string  `db:"source"`
		Reason           string  `db:"reason"`
		Reference        *string `db:"reference"`
		Status           string  `db:"status"`
		CreatedAt        *string `db:"created_at"`
		CreatedBy        int     `db:"created_by"`
		CreatorUsername  string  `db:"creator_username"`
		ApprovedBy       *int    `db:"approved_by"`
		ApproverUsername *string `db:"approver_username"`
	}
	var adjRows []AdjRow
	_ = r.db.SelectContext(ctx, &adjRows, `
		SELECT ca.adjustment_id, COALESCE(ca.adjustment_date, '') as adjustment_date,
		       ca.type, COALESCE(ca.amount, 0) as amount, ca.direction, ca.source,
		       ca.reason, ca.reference, ca.status, ca.created_at,
		       ca.created_by, COALESCE(cu.username, '') as creator_username,
		       ca.approved_by, au.username as approver_username
		FROM cash_adjustments ca
		LEFT JOIN users cu ON cu.user_id = ca.created_by
		LEFT JOIN users au ON au.user_id = ca.approved_by
		WHERE `+adjWhereSQL+`
		ORDER BY ca.adjustment_date DESC
	`, adjArgs...)
	cashAdjustmentsList := make([]model.CashAdjustmentDTO, 0, len(adjRows))
	for _, row := range adjRows {
		adjDate := row.AdjustmentDate
		if d := formatDateOnly(&adjDate); d != nil {
			adjDate = *d
		}
		var creator *model.SimpleUsernameDTO
		if row.CreatedBy > 0 {
			creator = &model.SimpleUsernameDTO{UserID: row.CreatedBy, Username: row.CreatorUsername}
		}
		var approver *model.SimpleUsernameDTO
		if row.ApprovedBy != nil && row.ApproverUsername != nil {
			approver = &model.SimpleUsernameDTO{UserID: *row.ApprovedBy, Username: *row.ApproverUsername}
		}
		cashAdjustmentsList = append(cashAdjustmentsList, model.CashAdjustmentDTO{
			AdjustmentID:   row.AdjustmentID,
			AdjustmentDate: adjDate,
			Type:           row.Type,
			Amount:         row.Amount,
			Direction:      row.Direction,
			Source:         row.Source,
			Reason:         row.Reason,
			Reference:      row.Reference,
			Status:         row.Status,
			CreatedAt:      formatISOString(row.CreatedAt),
			Creator:        creator,
			Approver:       approver,
		})
	}

	var inventoryValue float64
	_ = r.db.GetContext(ctx, &inventoryValue, `SELECT COALESCE(SUM((COALESCE(stok_toko, 0) + COALESCE(stok_gudang, 0)) * COALESCE(harga_modal, 0)), 0) FROM barang`)

	// 5. Paginated Transaksi + Details
	page := req.Page
	if page < 1 {
		page = 1
	}
	perPageRaw := strings.ToLower(strings.TrimSpace(string(req.PerPage)))
	fetchAll := perPageRaw == "all" || perPageRaw == "-1"
	perPage := req.PerPage.IntOr(25)
	if perPage < 1 {
		perPage = 25
	}

	type TrxRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		CreatedAt        *string `db:"created_at"`
		AnggotaID        *int    `db:"anggota_id"`
		NamaAnggota      string  `db:"nama_anggota"`
		KasirID          *int    `db:"kasir_id"`
		KasirUsername    *string `db:"kasir_username"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		TotalHarga       float64 `db:"total_harga"`
		TotalKeuntungan  float64 `db:"total_keuntungan"`
		Status           string  `db:"status"`
	}
	trxQuery := `
		SELECT t.transaksi_id, t.created_at, t.anggota_id,
		       COALESCE(a.nama_lengkap, 'Pelanggan Umum') as nama_anggota,
		       t.kasir_id, u.username as kasir_username,
		       COALESCE(t.metode_pembayaran, 'cash') as metode_pembayaran,
		       COALESCE(t.total_harga, 0) as total_harga,
		       COALESCE(t.total_keuntungan, 0) as total_keuntungan,
		       COALESCE(t.status, 'selesai') as status
	` + joinFrom + ` ORDER BY t.created_at DESC, t.transaksi_id DESC`
	trxArgs := append([]interface{}{}, args...)
	if !fetchAll {
		offset := (page - 1) * perPage
		trxQuery += ` LIMIT ? OFFSET ?`
		trxArgs = append(trxArgs, perPage, offset)
	}

	var trxRows []TrxRow
	if err := r.db.SelectContext(ctx, &trxRows, trxQuery, trxArgs...); err != nil {
		return nil, err
	}

	detailsMap := make(map[int][]model.LaporanTransaksiDetailDTO)
	if len(trxRows) > 0 {
		idPlaceholders := make([]string, len(trxRows))
		idArgs := make([]interface{}, len(trxRows))
		for i, tr := range trxRows {
			idPlaceholders[i] = "?"
			idArgs[i] = tr.TransaksiID
		}
		type DetRow struct {
			DetailID    int     `db:"detail_id"`
			TransaksiID int     `db:"transaksi_id"`
			BarangID    int     `db:"barang_id"`
			NamaBarang  *string `db:"nama_barang"`
			Jumlah      int     `db:"jumlah"`
			HargaSatuan float64 `db:"harga_satuan"`
			Subtotal    float64 `db:"subtotal"`
			Keuntungan  float64 `db:"keuntungan"`
		}
		var dRows []DetRow
		_ = r.db.SelectContext(ctx, &dRows, `
			SELECT td.detail_id, td.transaksi_id, COALESCE(td.barang_id, 0) as barang_id,
			       b.nama_barang as nama_barang,
			       COALESCE(td.jumlah, 0) as jumlah,
			       COALESCE(td.harga_satuan, 0) as harga_satuan,
			       COALESCE(td.subtotal, 0) as subtotal,
			       COALESCE(td.keuntungan, 0) as keuntungan
			FROM transaksi_detail td
			LEFT JOIN barang b ON b.barang_id = td.barang_id
			WHERE td.transaksi_id IN (`+strings.Join(idPlaceholders, ",")+`)
			ORDER BY td.detail_id ASC
		`, idArgs...)
		for _, d := range dRows {
			namaBrg := fmt.Sprintf("Barang #%d", d.BarangID)
			if d.NamaBarang != nil && strings.TrimSpace(*d.NamaBarang) != "" {
				namaBrg = *d.NamaBarang
			}
			detailsMap[d.TransaksiID] = append(detailsMap[d.TransaksiID], model.LaporanTransaksiDetailDTO{
				DetailID:         d.DetailID,
				BarangID:         d.BarangID,
				NamaBarang:       namaBrg,
				Jumlah:           d.Jumlah,
				HargaSatuan:      d.HargaSatuan,
				HargaBeliSaatIni: 0,
				Subtotal:         d.Subtotal,
				Keuntungan:       d.Keuntungan,
			})
		}
	}

	data := make([]model.LaporanTransaksiItemDTO, 0, len(trxRows))
	for _, tr := range trxRows {
		dets := detailsMap[tr.TransaksiID]
		if dets == nil {
			dets = []model.LaporanTransaksiDetailDTO{}
		}
		data = append(data, model.LaporanTransaksiItemDTO{
			TransaksiID:      tr.TransaksiID,
			CreatedAt:        formatISOString(tr.CreatedAt),
			AnggotaID:        tr.AnggotaID,
			NamaAnggota:      tr.NamaAnggota,
			KasirID:          tr.KasirID,
			KasirUsername:    tr.KasirUsername,
			MetodePembayaran: tr.MetodePembayaran,
			TotalHarga:       tr.TotalHarga,
			TotalKeuntungan:  tr.TotalKeuntungan,
			ModalHpp:         math.Max(0, tr.TotalHarga-tr.TotalKeuntungan),
			Status:           tr.Status,
			ItemsCount:       len(dets),
			Details:          dets,
		})
	}

	var pagination *model.PaginationMetaDTO
	if fetchAll {
		pagination = &model.PaginationMetaDTO{
			CurrentPage: 1,
			LastPage:    1,
			Total:       totalTransaksi,
			PerPage:     len(data),
		}
	} else {
		lastPage := 1
		if totalTransaksi > 0 {
			lastPage = int(math.Ceil(float64(totalTransaksi) / float64(perPage)))
		}
		pagination = &model.PaginationMetaDTO{
			CurrentPage: page,
			LastPage:    lastPage,
			Total:       totalTransaksi,
			PerPage:     perPage,
		}
	}

	// 6. Daftar Kasir Dropdown
	daftarKasir, _ := r.GetDataKasir()

	// 7. Beban Operasional (OPEX)
	opexStart := ""
	if d := formatDateOnly(req.TanggalAwal); d != nil {
		opexStart = *d
	}
	opexEnd := ""
	if d := formatDateOnly(req.TanggalAkhir); d != nil {
		opexEnd = *d
	}
	opexRes, _ := r.GetPengeluaran(opexStart, opexEnd, "")
	totalBebanOperasional := 0.0
	daftarPengeluaran := []model.PengeluaranDTO{}
	if opexRes != nil {
		totalBebanOperasional = opexRes.TotalPengeluaran
		daftarPengeluaran = opexRes.Data
	}

	totalLabaKotor := totalKeuntungan
	totalLabaBersih := totalLabaKotor - totalBebanOperasional

	var shuAnggota60, shuPengurus10, shuCadangan30 float64
	if totalLabaBersih <= 0 {
		shuAnggota60 = 0
		shuPengurus10 = 0
		shuCadangan30 = roundTo(totalLabaBersih, 2)
	} else {
		shareAnggota := 0.0
		if totalLabaKotor > 0 && sumAgg.LabaAnggota > 0 {
			shareAnggota = math.Min(1.0, math.Max(0.0, sumAgg.LabaAnggota/totalLabaKotor))
		}
		proporsiOpexAnggota := shareAnggota * totalBebanOperasional
		netLabaAnggota := math.Max(0, math.Min(totalLabaBersih, sumAgg.LabaAnggota-proporsiOpexAnggota))
		shuAnggota60 = roundTo(0.60*netLabaAnggota, 2)
		shuPengurus10 = roundTo(0.10*netLabaAnggota, 2)
		shuCadangan30 = roundTo(totalLabaBersih-shuAnggota60-shuPengurus10, 2)
	}

	// 8. Rekap Anggota & Hak SHU
	type AnggotaBase struct {
		AnggotaID   int     `db:"anggota_id"`
		NamaLengkap *string `db:"nama_lengkap"`
		Hutang      float64 `db:"hutang"`
		Saldo       float64 `db:"saldo"`
		Shu         float64 `db:"shu"`
	}
	var allAnggota []AnggotaBase
	_ = r.db.SelectContext(ctx, &allAnggota, `SELECT anggota_id, nama_lengkap, COALESCE(hutang, 0) as hutang, COALESCE(saldo, 0) as saldo, COALESCE(shu, 0) as shu FROM anggota ORDER BY nama_lengkap ASC`)

	type AnggotaTxAgg struct {
		AnggotaID        int     `db:"anggota_id"`
		FrekuensiBelanja int     `db:"frekuensi_belanja"`
		TotalBelanja     float64 `db:"total_belanja"`
		TotalLunas       float64 `db:"total_lunas"`
		TotalHutang      float64 `db:"total_hutang"`
		TotalMargin      float64 `db:"total_margin"`
	}
	var aTxRows []AnggotaTxAgg
	_ = r.db.SelectContext(ctx, &aTxRows, `
		SELECT t.anggota_id,
		       COUNT(*) as frekuensi_belanja,
		       COALESCE(SUM(t.total_harga), 0) as total_belanja,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran != 'hutang' THEN t.total_harga ELSE 0 END), 0) as total_lunas,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'hutang' THEN t.total_harga ELSE 0 END), 0) as total_hutang,
		       COALESCE(SUM(t.total_keuntungan), 0) as total_margin
	`+joinFrom+` AND t.anggota_id IS NOT NULL GROUP BY t.anggota_id`, args...)

	aTxMap := make(map[int]AnggotaTxAgg, len(aTxRows))
	for _, r := range aTxRows {
		aTxMap[r.AnggotaID] = r
	}

	positiveMarginSum := 0.0
	for _, a := range allAnggota {
		if m := aTxMap[a.AnggotaID].TotalMargin; m > 0 {
			positiveMarginSum += m
		}
	}

	rekapAnggota := make([]model.RekapAnggotaShuDTO, 0, len(allAnggota))
	jumlahAnggotaAktif := 0
	for _, a := range allAnggota {
		tx := aTxMap[a.AnggotaID]
		if tx.TotalBelanja > 0 {
			jumlahAnggotaAktif++
		}
		rasioBelanja := 0.0
		if sumAgg.OmsetAnggota > 0 && tx.TotalBelanja > 0 {
			rasioBelanja = tx.TotalBelanja / sumAgg.OmsetAnggota
		}
		rasioMargin := 0.0
		if positiveMarginSum > 0 && tx.TotalMargin > 0 {
			rasioMargin = tx.TotalMargin / positiveMarginSum
		}
		nama := fmt.Sprintf("Anggota #%d", a.AnggotaID)
		if a.NamaLengkap != nil && strings.TrimSpace(*a.NamaLengkap) != "" {
			nama = *a.NamaLengkap
		}
		rekapAnggota = append(rekapAnggota, model.RekapAnggotaShuDTO{
			AnggotaID:           a.AnggotaID,
			NamaLengkap:         nama,
			FrekuensiBelanja:    tx.FrekuensiBelanja,
			TotalBelanja:        tx.TotalBelanja,
			TotalLunas:          tx.TotalLunas,
			TotalHutang:         tx.TotalHutang,
			SaldoHutangKoperasi: a.Hutang,
			PorsiPersen:         roundTo(rasioBelanja*100, 2),
			HakShu:              roundTo(rasioMargin*shuAnggota60, 2),
		})
	}

	// 9. Rekap Bulanan
	monthExpr := "DATE_FORMAT(t.created_at, '%Y-%m')"
	if r.isSQLite() {
		monthExpr = "strftime('%Y-%m', t.created_at)"
	}
	type BulananRow struct {
		PeriodeBulan   string  `db:"periode_bulan"`
		TotalTransaksi int     `db:"total_transaksi"`
		OmsetBulan     float64 `db:"omset_bulan"`
		MarginBulan    float64 `db:"margin_bulan"`
		PiutangBulan   float64 `db:"piutang_bulan"`
	}
	var bulananRows []BulananRow
	_ = r.db.SelectContext(ctx, &bulananRows, fmt.Sprintf(`
		SELECT COALESCE(%s, '') as periode_bulan,
		       COUNT(*) as total_transaksi,
		       COALESCE(SUM(t.total_harga), 0) as omset_bulan,
		       COALESCE(SUM(t.total_keuntungan), 0) as margin_bulan,
		       COALESCE(SUM(CASE WHEN t.metode_pembayaran = 'hutang' THEN t.total_harga ELSE 0 END), 0) as piutang_bulan
		%s GROUP BY %s ORDER BY periode_bulan ASC
	`, monthExpr, joinFrom, monthExpr), args...)
	rekapBulanan := make([]model.RekapBulananDTO, 0, len(bulananRows))
	for _, m := range bulananRows {
		rekapBulanan = append(rekapBulanan, model.RekapBulananDTO{
			PeriodeBulan:   m.PeriodeBulan,
			TotalTransaksi: m.TotalTransaksi,
			OmsetBulan:     m.OmsetBulan,
			MarginBulan:    m.MarginBulan,
			PiutangBulan:   m.PiutangBulan,
		})
	}

	// 10. Rekap Barang
	type BarangAggRow struct {
		BarangID      int     `db:"barang_id"`
		NamaBarang    string  `db:"nama_barang"`
		QtyTerjual    int     `db:"qty_terjual"`
		Revenue       float64 `db:"revenue"`
		GrossProfit   float64 `db:"gross_profit"`
		HistoricalHpp float64 `db:"historical_hpp"`
	}
	var bRows []BarangAggRow
	_ = r.db.SelectContext(ctx, &bRows, `
		SELECT td.barang_id,
		       COALESCE(b.nama_barang, 'Barang') as nama_barang,
		       COALESCE(SUM(td.jumlah), 0) as qty_terjual,
		       COALESCE(SUM(td.subtotal), 0) as revenue,
		       COALESCE(SUM(td.keuntungan), 0) as gross_profit,
		       COALESCE(SUM(td.subtotal - COALESCE(td.keuntungan, 0)), 0) as historical_hpp
		FROM transaksi_detail td
		JOIN transaksi t ON t.transaksi_id = td.transaksi_id
		LEFT JOIN barang b ON b.barang_id = td.barang_id
		LEFT JOIN anggota a ON a.anggota_id = t.anggota_id
		LEFT JOIN users u ON u.user_id = t.kasir_id
		WHERE `+whereSQL+`
		GROUP BY td.barang_id, b.nama_barang
		ORDER BY qty_terjual DESC
	`, args...)
	rekapBarang := make([]model.RekapBarangDTO, 0, len(bRows))
	for _, b := range bRows {
		rekapBarang = append(rekapBarang, model.RekapBarangDTO{
			BarangID:      b.BarangID,
			NamaBarang:    b.NamaBarang,
			QtyTerjual:    b.QtyTerjual,
			Revenue:       b.Revenue,
			HistoricalHpp: b.HistoricalHpp,
			GrossProfit:   b.GrossProfit,
		})
	}

	// 11. Real Cash Inflows / Outflows & Analisis Kesehatan Keuangan Koperasi
	repayWhere := []string{"status = 'approved'", "metode_pembayaran IN ('cash', 'tunai', 'transfer', 'qr')"}
	var repayArgs []interface{}
	if startDateTime != nil {
		repayWhere = append(repayWhere, "created_at >= ?")
		repayArgs = append(repayArgs, *startDateTime)
	}
	if endDateTime != nil {
		repayWhere = append(repayWhere, "created_at <= ?")
		repayArgs = append(repayArgs, *endDateTime)
	}
	var pelunasanHutangMasuk float64
	_ = r.db.GetContext(ctx, &pelunasanHutangMasuk, `SELECT COALESCE(SUM(nominal), 0) FROM pembayaran_hutang WHERE `+strings.Join(repayWhere, " AND "), repayArgs...)

	tarikWhere := []string{"status IN ('completed', 'approved')"}
	var tarikArgs []interface{}
	if startDateTime != nil {
		tarikWhere = append(tarikWhere, "COALESCE(approved_at, created_at) >= ?")
		tarikArgs = append(tarikArgs, *startDateTime)
	}
	if endDateTime != nil {
		tarikWhere = append(tarikWhere, "COALESCE(approved_at, created_at) <= ?")
		tarikArgs = append(tarikArgs, *endDateTime)
	}
	var tarikTunaiKeluar float64
	_ = r.db.GetContext(ctx, &tarikTunaiKeluar, `SELECT COALESCE(SUM(nominal), 0) FROM tarik_tunai WHERE `+strings.Join(tarikWhere, " AND "), tarikArgs...)

	totalSeluruhAnggota := len(allAnggota)
	rasioPartisipasi := 0.0
	if totalSeluruhAnggota > 0 {
		rasioPartisipasi = roundTo(float64(jumlahAnggotaAktif)/float64(totalSeluruhAnggota)*100, 1)
	}

	// Real cash inflow excludes ewallet & potong_tarik_tunai (liability settlements) and includes approved debt repayments.
	kasPenjualanRiil := sumAgg.TotalCash + sumAgg.TotalQr + sumAgg.TotalTransfer
	kasLikuidMasuk := kasPenjualanRiil + pelunasanHutangMasuk
	totalPiutang := sumAgg.TotalHutang

	rasioPiutang := 0.0
	if totalPendapatan > 0 {
		rasioPiutang = roundTo((totalPiutang/totalPendapatan)*100, 1)
	}
	pembagiKas := totalPembelianInventory + totalBebanOperasional + tarikTunaiKeluar
	cashCoverageRatio := 0.0
	if pembagiKas > 0 {
		cashCoverageRatio = roundTo((kasLikuidMasuk/pembagiKas)*100, 1)
	} else if kasLikuidMasuk > 0 {
		cashCoverageRatio = 100.0
	}
	gpm := 0.0
	npm := 0.0
	if totalPendapatan > 0 {
		gpm = roundTo((totalLabaKotor/totalPendapatan)*100, 1)
		npm = roundTo((totalLabaBersih/totalPendapatan)*100, 1)
	}
	oer := 0.0
	if totalLabaKotor > 0 {
		oer = roundTo((totalBebanOperasional/totalLabaKotor)*100, 1)
	} else if totalBebanOperasional > 0 {
		oer = 100.0
	}

	totalSkor := 0
	statusKesehatan := "BELUM ADA DATA"
	badgeColor := "gray"
	kesimpulan := "Belum ada transaksi selesai maupun beban tercatat pada periode yang dipilih."

	if totalPendapatan > 0 || totalBebanOperasional > 0 {
		skorLikuiditas := 10
		if cashCoverageRatio >= 100 {
			skorLikuiditas = 30
		} else if cashCoverageRatio >= 50 {
			skorLikuiditas = 20
		}

		skorPiutang := 5
		if totalPendapatan == 0 {
			skorPiutang = 5
		} else if rasioPiutang <= 15 {
			skorPiutang = 25
		} else if rasioPiutang <= 35 {
			skorPiutang = 18
		} else if rasioPiutang <= 50 {
			skorPiutang = 10
		}

		skorProfitabilitas := 0
		if npm >= 10 {
			skorProfitabilitas = 25
		} else if npm >= 5 {
			skorProfitabilitas = 18
		} else if npm > 0 {
			skorProfitabilitas = 12
		}

		skorEfisiensi := 5
		if totalLabaKotor <= 0 && totalBebanOperasional > 0 {
			skorEfisiensi = 5
		} else if oer <= 35 {
			skorEfisiensi = 20
		} else if oer <= 60 {
			skorEfisiensi = 15
		} else if oer <= 85 {
			skorEfisiensi = 10
		}

		totalSkor = skorLikuiditas + skorPiutang + skorProfitabilitas + skorEfisiensi
		if totalLabaBersih < 0 && totalSkor >= 60 {
			totalSkor = 55
		}

		statusKesehatan = "KRITIS / DALAM PENGAWASAN (GRADE D)"
		badgeColor = "red"
		kesimpulan = "Arus kas atau profitabilitas terganggu signifikan. Perlu evaluasi beban operasional, pembatasan kasbon, dan penagihan piutang anggota."
		if totalSkor >= 80 && totalLabaBersih > 0 {
			statusKesehatan = "SEHAT (GRADE A)"
			badgeColor = "green"
			kesimpulan = "Perputaran kas, margin usaha, dan kolektibilitas sangat prima. Koperasi mandiri dan kuat menopang operasional."
		} else if totalSkor >= 60 && totalLabaBersih >= 0 {
			statusKesehatan = "CUKUP SEHAT (GRADE B)"
			badgeColor = "blue"
			kesimpulan = "Kondisi operasional stabil dan menghasilkan laba, namun tetap perlu menjaga efisiensi beban dan batas kasbon anggota."
		} else if totalSkor >= 40 {
			statusKesehatan = "KURANG SEHAT (GRADE C)"
			badgeColor = "yellow"
			if totalLabaBersih < 0 {
				kesimpulan = "Usaha mengalami defisit/rugi bersih pada periode ini. Perlu evaluasi margin penjualan dan pengendalian beban operasional."
			} else {
				kesimpulan = "Terjadi tekanan likuiditas. Modal kulakan terhambat oleh besarnya akumulasi piutang atau arus kas keluar."
			}
		}
	}

	analisisKesehatan := &model.AnalisisKesehatanDTO{
		TotalAnggotaTerdaftar:    totalSeluruhAnggota,
		JumlahAnggotaAktif:       jumlahAnggotaAktif,
		RasioPartisipasiPersen:   rasioPartisipasi,
		KasLikuidMasuk:           kasLikuidMasuk,
		TotalPiutangBerjalan:     totalPiutang,
		RasioPiutangOmsetPersen:  rasioPiutang,
		CashCoverageRatioPersen:  cashCoverageRatio,
		GrossProfitMarginPersen:  gpm,
		NetProfitMarginPersen:    npm,
		OperatingExpenseRatioPct: oer,
		SkorKesehatan:            totalSkor,
		StatusKesehatan:          statusKesehatan,
		BadgeColor:               badgeColor,
		KesimpulanEvaluasi:       kesimpulan,
	}

	netCashFlow := kasLikuidMasuk - totalPembelianInventory - totalBebanOperasional - tarikTunaiKeluar + historicalCashAdjustment

	// 12. Posisi Likuiditas Koperasi (Per-Anggota Collateral Offset & Tanpa Double-Count Pending Hutang)
	totalSaldoAnggota := 0.0
	totalShuAnggota := 0.0
	totalPiutangBeredar := 0.0
	jaminanPerAnggota := 0.0
	for _, a := range allAnggota {
		totalSaldoAnggota += a.Saldo
		totalShuAnggota += a.Shu
		totalPiutangBeredar += a.Hutang
		if a.Hutang > 0 {
			hakAnggota := math.Max(0, a.Saldo+a.Shu)
			jaminanPerAnggota += math.Min(a.Hutang, hakAnggota)
		}
	}
	piutangTanpaJaminan := math.Max(0, totalPiutangBeredar-jaminanPerAnggota)

	var pendingTrx struct {
		PendingCount   int     `db:"pending_count"`
		PendingNominal float64 `db:"pending_nominal"`
	}
	_ = r.db.GetContext(ctx, &pendingTrx, `
		SELECT COUNT(*) as pending_count,
		       COALESCE(SUM(total_harga), 0) as pending_nominal
		FROM transaksi
		WHERE status = 'pending'
	`)

	// totalPiutangBeredar already includes pending hutang orders (anggota_repo:1218), so do NOT add pendingTrx.PendingNominal again.
	// Ratio measures net exposure against real inventory + per-member collateral offset (not aggregate liabilities).
	penopangRasio := inventoryValue + jaminanPerAnggota
	rasioEksposurPiutang := 0.0
	if totalPiutangBeredar > 0 {
		if penopangRasio > 0 {
			rasioEksposurPiutang = roundTo((totalPiutangBeredar/penopangRasio)*100.0, 2)
		} else {
			rasioEksposurPiutang = 100.0
		}
	}

	return &model.LaporanTransaksiResponse{
		Success: true,
		Summary: &model.LaporanSummaryDTO{
			TotalTransaksi:             totalTransaksi,
			TotalPendapatan:            totalPendapatan,
			TotalKeuntungan:            totalKeuntungan,
			TotalLabaKotor:             totalLabaKotor,
			TotalHpp:                   totalHpp,
			TotalBebanOperasional:      totalBebanOperasional,
			TotalLabaBersih:            totalLabaBersih,
			TotalPembelianInventory:    totalPembelianInventory,
			HistoricalCashAdjustment:   historicalCashAdjustment,
			EstimatedInventoryValue:    inventoryValue,
			NetCashFlow:                netCashFlow,
			ShuAnggota60:               shuAnggota60,
			ShuCadangan30:              shuCadangan30,
			ShuPengurus10:              shuPengurus10,
			TotalHutang:                sumAgg.TotalHutang,
			TotalCash:                  sumAgg.TotalCash,
			TotalEwallet:               sumAgg.TotalEwallet,
			TotalQr:                    sumAgg.TotalQr,
			TotalTransfer:              sumAgg.TotalTransfer,
			TotalPotongTarikTunai:      sumAgg.TotalPotongTarikTunai,
			PelunasanHutangMasuk:       pelunasanHutangMasuk,
			TarikTunaiKeluar:           tarikTunaiKeluar,
			OmsetAnggota:               sumAgg.OmsetAnggota,
			OmsetUmum:                  sumAgg.OmsetUmum,
			AvgTransaksi:               avgTransaksi,
			TotalSaldoAnggota:          totalSaldoAnggota,
			TotalShuAnggota:            totalShuAnggota,
			TotalPiutangBeredar:        totalPiutangBeredar,
			JaminanPerAnggota:          roundTo(jaminanPerAnggota, 2),
			PiutangTanpaJaminan:        roundTo(piutangTanpaJaminan, 2),
			TransaksiPendingCount:      pendingTrx.PendingCount,
			TransaksiPendingNominal:    pendingTrx.PendingNominal,
			RasioEksposurPiutangPersen: rasioEksposurPiutang,
			AnalisisKesehatan:          analisisKesehatan,
		},
		Data:                   data,
		RekapAnggota:           rekapAnggota,
		RekapBulanan:           rekapBulanan,
		RekapBarang:            rekapBarang,
		AnalisisKesehatan:      analisisKesehatan,
		PengeluaranOperasional: daftarPengeluaran,
		CashAdjustments:        cashAdjustmentsList,
		Pagination:             pagination,
		BreakdownPembayaran:    breakdownPembayaran,
		BreakdownKasir:         breakdownKasir,
		TransaksiHarian:        transaksiHarian,
		DaftarKasir:            daftarKasir,
		Periode: &model.PeriodeDTO{
			TanggalAwal:  req.TanggalAwal,
			TanggalAkhir: req.TanggalAkhir,
		},
	}, nil
}
