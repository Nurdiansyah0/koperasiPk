package repository

import (
	"context"
	"crypto/rand"
	"database/sql"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"strings"
	"time"

	"github.com/koperasipk/backend-go/internal/model"
	"golang.org/x/crypto/bcrypt"
)

// ─── Anggota & Users ─────────────────────────────────────────────────────────

func (r *AdminRepo) GetAnggota() ([]model.AdminAnggotaDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		AnggotaID         int     `db:"anggota_id"`
		UserID            int     `db:"user_id"`
		NamaLengkap       *string `db:"nama_lengkap"`
		Username          string  `db:"username"`
		Role              string  `db:"role"`
		Saldo             float64 `db:"saldo"`
		Hutang            float64 `db:"hutang"`
		Shu               float64 `db:"shu"`
		SimpananPokok     float64 `db:"simpanan_pokok"`
		SimpananWajib     float64 `db:"simpanan_wajib"`
		StatusKeanggotaan string  `db:"status_keanggotaan"`
		TanggalKeluar     *string `db:"tanggal_keluar"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT a.anggota_id, COALESCE(a.user_id, 0) as user_id,
		       a.nama_lengkap, COALESCE(u.username, '') as username,
		       COALESCE(u.role, 'anggota') as role,
		       COALESCE(a.saldo, 0) as saldo,
		       COALESCE(a.hutang, 0) as hutang,
		       COALESCE(a.shu, 0) as shu,
		       COALESCE(a.simpanan_pokok, 0) as simpanan_pokok,
		       COALESCE(a.simpanan_wajib, 0) as simpanan_wajib,
		       COALESCE(NULLIF(a.status_keanggotaan, ''), 'aktif') as status_keanggotaan,
		       a.tanggal_keluar
		FROM anggota a
		LEFT JOIN users u ON u.user_id = a.user_id
		ORDER BY a.nama_lengkap ASC
	`)
	if err != nil {
		return nil, err
	}

	list := make([]model.AdminAnggotaDTO, 0, len(rows))
	for _, row := range rows {
		list = append(list, model.AdminAnggotaDTO{
			AnggotaID:         row.AnggotaID,
			UserID:            row.UserID,
			NamaLengkap:       row.NamaLengkap,
			Username:          row.Username,
			Role:              row.Role,
			Saldo:             row.Saldo,
			Hutang:            row.Hutang,
			Shu:               row.Shu,
			SimpananPokok:     row.SimpananPokok,
			SimpananWajib:     row.SimpananWajib,
			StatusKeanggotaan: row.StatusKeanggotaan,
			TanggalKeluar:     row.TanggalKeluar,
		})
	}
	return list, nil
}

func (r *AdminRepo) TambahUser(adminID int, req *model.TambahUserRequest) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	role := strings.ToLower(strings.TrimSpace(req.Role))
	if role != "admin" && role != "kasir" && role != "pengurus" && role != "anggota" {
		return errors.New("Role harus admin, kasir, pengurus, atau anggota")
	}

	var dup int
	_ = r.db.GetContext(ctx, &dup, `SELECT COUNT(*) FROM users WHERE username = ?`, req.Username)
	if dup > 0 {
		return errors.New("Username sudah terdaftar")
	}

	hash, err := bcrypt.GenerateFromPassword([]byte(req.Password), bcrypt.DefaultCost)
	if err != nil {
		return err
	}

	namaLengkap := req.Username
	if req.NamaLengkap != nil && strings.TrimSpace(*req.NamaLengkap) != "" {
		namaLengkap = strings.TrimSpace(*req.NamaLengkap)
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	res, err := tx.ExecContext(ctx, `
		INSERT INTO users (username, password_hash, role, created_at)
		VALUES (?, ?, ?, CURRENT_TIMESTAMP)
	`, req.Username, string(hash), role)
	if err != nil {
		return err
	}

	userID, _ := res.LastInsertId()

	if _, err := tx.ExecContext(ctx, `
		INSERT INTO anggota (user_id, nama_lengkap, email, saldo, simpanan_pokok, simpanan_wajib, hutang, shu, created_at, updated_at)
		VALUES (?, ?, ?, 0, 0, 0, 0, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
	`, userID, namaLengkap, strings.ToLower(req.Username)+"@koperasi.local"); err != nil {
		return err
	}

	if role == "admin" || role == "kasir" || role == "pengurus" {
		if _, err := tx.ExecContext(ctx, `
			INSERT INTO jabatan_anggota (user_id, role, status, ditugaskan_oleh, catatan, assigned_at, created_at, updated_at)
			VALUES (?, ?, 'aktif', ?, 'Penugasan awal saat registrasi akun', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
		`, userID, role, adminID); err != nil {
			return err
		}
	}

	return tx.Commit()
}

func (r *AdminRepo) UpdateUser(adminID int, req *model.UpdateUserRequest) (bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var oldRole string
	err := r.db.GetContext(ctx, &oldRole, `SELECT role FROM users WHERE user_id = ?`, req.UserID)
	if err != nil {
		if err == sql.ErrNoRows {
			return false, nil
		}
		return false, err
	}

	newRole := oldRole
	if req.Role != nil && strings.TrimSpace(*req.Role) != "" {
		newRole = strings.ToLower(strings.TrimSpace(*req.Role))
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return true, err
	}
	defer tx.Rollback()

	if req.Password != nil && strings.TrimSpace(*req.Password) != "" {
		hash, err := bcrypt.GenerateFromPassword([]byte(*req.Password), bcrypt.DefaultCost)
		if err != nil {
			return true, err
		}
		if _, err := tx.ExecContext(ctx, `
			UPDATE users SET username = ?, role = ?, password_hash = ? WHERE user_id = ?
		`, req.Username, newRole, string(hash), req.UserID); err != nil {
			return true, err
		}
	} else {
		if _, err := tx.ExecContext(ctx, `
			UPDATE users SET username = ?, role = ? WHERE user_id = ?
		`, req.Username, newRole, req.UserID); err != nil {
			return true, err
		}
	}

	if req.NamaLengkap != nil && strings.TrimSpace(*req.NamaLengkap) != "" {
		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota SET nama_lengkap = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?
		`, strings.TrimSpace(*req.NamaLengkap), req.UserID); err != nil {
			return true, err
		}
	}

	if newRole != oldRole {
		type oldMandate struct {
			JabatanID int     `db:"jabatan_id"`
			Catatan   *string `db:"catatan"`
		}
		var mandates []oldMandate
		_ = tx.SelectContext(ctx, &mandates, `
			SELECT jabatan_id, catatan FROM jabatan_anggota WHERE user_id = ? AND role = ? AND status = 'aktif'
		`, req.UserID, oldRole)

		for _, m := range mandates {
			note := "Diubah melalui update user"
			if m.Catatan != nil && strings.TrimSpace(*m.Catatan) != "" {
				note = *m.Catatan + " | Diubah melalui update user"
			}
			if _, err := tx.ExecContext(ctx, `
				UPDATE jabatan_anggota
				SET status = 'nonaktif', revoked_at = CURRENT_TIMESTAMP, catatan = ?, updated_at = CURRENT_TIMESTAMP
				WHERE jabatan_id = ?
			`, note, m.JabatanID); err != nil {
				return true, err
			}
		}

		if newRole == "admin" || newRole == "kasir" || newRole == "pengurus" {
			if _, err := tx.ExecContext(ctx, `
				INSERT INTO jabatan_anggota (user_id, role, status, ditugaskan_oleh, catatan, assigned_at, created_at, updated_at)
				VALUES (?, ?, 'aktif', ?, 'Penugasan peran baru via perbaruan data user', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
			`, req.UserID, newRole, adminID); err != nil {
				return true, err
			}
		}
	}

	return true, tx.Commit()
}

func (r *AdminRepo) ResetPasswordUser(userID int, newPassword string) (string, bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var username string
	err := r.db.GetContext(ctx, &username, `SELECT username FROM users WHERE user_id = ?`, userID)
	if err != nil {
		if err == sql.ErrNoRows {
			return "", false, nil
		}
		return "", false, err
	}

	hash, err := bcrypt.GenerateFromPassword([]byte(newPassword), bcrypt.DefaultCost)
	if err != nil {
		return "", true, err
	}

	_, err = r.db.ExecContext(ctx, `UPDATE users SET password_hash = ? WHERE user_id = ?`, string(hash), userID)
	return username, true, err
}

// HapusUser returns (found, statusCode, error).
func (r *AdminRepo) HapusUser(userID int) (bool, int, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var role string
	err := r.db.GetContext(ctx, &role, `SELECT role FROM users WHERE user_id = ?`, userID)
	if err != nil {
		if err == sql.ErrNoRows {
			return false, 404, errors.New("User tidak ditemukan")
		}
		return false, 500, err
	}

	if userID == 1 {
		return true, 422, errors.New("Tidak dapat menghapus Administrator Utama")
	}

	if role == "admin" {
		var adminUsers int
		_ = r.db.GetContext(ctx, &adminUsers, `SELECT COUNT(*) FROM users WHERE role = 'admin'`)
		if adminUsers <= 1 {
			return true, 422, errors.New("Tidak dapat menghapus admin terakhir")
		}
	}

	isUserAdmin, _ := r.IsAdmin(userID)
	if isUserAdmin {
		var activeAdminCount int
		_ = r.db.GetContext(ctx, &activeAdminCount, `
			SELECT (
				SELECT COUNT(*) FROM jabatan_anggota WHERE role = 'admin' AND status = 'aktif'
			) + (
				SELECT COUNT(*) FROM users u WHERE u.role = 'admin'
				AND u.user_id NOT IN (SELECT user_id FROM jabatan_anggota WHERE role = 'admin' AND status = 'aktif')
			)
		`)
		if activeAdminCount <= 1 {
			return true, 422, errors.New("Tidak dapat menghapus admin terakhir")
		}
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return true, 500, err
	}
	defer tx.Rollback()

	var anggotaRow struct {
		AnggotaID     int     `db:"anggota_id"`
		NamaLengkap   *string `db:"nama_lengkap"`
		SimpananPokok float64 `db:"simpanan_pokok"`
		SimpananWajib float64 `db:"simpanan_wajib"`
		Saldo         float64 `db:"saldo"`
		Shu           float64 `db:"shu"`
		Hutang        float64 `db:"hutang"`
	}
	if err := tx.GetContext(ctx, &anggotaRow, `
		SELECT anggota_id, nama_lengkap,
		       COALESCE(simpanan_pokok, 0) as simpanan_pokok,
		       COALESCE(simpanan_wajib, 0) as simpanan_wajib,
		       COALESCE(saldo, 0) as saldo,
		       COALESCE(shu, 0) as shu,
		       COALESCE(hutang, 0) as hutang
		FROM anggota WHERE user_id = ? LIMIT 1
	`, userID); err == nil {
		totalHak := anggotaRow.SimpananPokok + anggotaRow.SimpananWajib + anggotaRow.Saldo + anggotaRow.Shu
		totalKewajiban := anggotaRow.Hutang
		var historyCnt int
		_ = tx.GetContext(ctx, &historyCnt, `
			SELECT (SELECT COUNT(*) FROM transaksi WHERE anggota_id = ?) +
			       (SELECT COUNT(*) FROM pembayaran_hutang WHERE anggota_id = ?) +
			       (SELECT COUNT(*) FROM tarik_tunai WHERE anggota_id = ?) +
			       (SELECT COUNT(*) FROM shu_distribusi WHERE anggota_id = ?)
		`, anggotaRow.AnggotaID, anggotaRow.AnggotaID, anggotaRow.AnggotaID, anggotaRow.AnggotaID)

		if totalHak > 0 || totalKewajiban > 0 || historyCnt > 0 {
			nama := "Anggota"
			if anggotaRow.NamaLengkap != nil && *anggotaRow.NamaLengkap != "" {
				nama = *anggotaRow.NamaLengkap
			}
			return true, 422, fmt.Errorf("Anggota %s memiliki riwayat transaksi atau dana aktif. Gunakan menu \"Proses Anggota Keluar\" agar hak dicairkan dan pembukuan tetap utuh.", nama)
		}
	}

	_, _ = tx.ExecContext(ctx, `DELETE FROM jabatan_anggota WHERE user_id = ?`, userID)
	_, _ = tx.ExecContext(ctx, `DELETE FROM qris_payments WHERE user_id = ?`, userID)
	// Delete anggota before users to satisfy FK cleanly
	_, _ = tx.ExecContext(ctx, `DELETE FROM anggota WHERE user_id = ?`, userID)
	if _, err := tx.ExecContext(ctx, `DELETE FROM users WHERE user_id = ?`, userID); err != nil {
		return true, 422, errors.New("Akun tidak dapat dihapus permanen karena masih terhubung dengan riwayat data koperasi. Gunakan menu Proses Anggota Keluar.")
	}

	if err := tx.Commit(); err != nil {
		return true, 500, err
	}
	return true, 200, nil
}

func (r *AdminRepo) GetSettlementPreview(anggotaID int) (*model.SettlementPreviewDTO, bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var row struct {
		AnggotaID         int     `db:"anggota_id"`
		UserID            *int    `db:"user_id"`
		NamaLengkap       *string `db:"nama_lengkap"`
		StatusKeanggotaan string  `db:"status_keanggotaan"`
		SimpananPokok     float64 `db:"simpanan_pokok"`
		SimpananWajib     float64 `db:"simpanan_wajib"`
		Saldo             float64 `db:"saldo"`
		Shu               float64 `db:"shu"`
		Hutang            float64 `db:"hutang"`
	}
	err := r.db.GetContext(ctx, &row, `
		SELECT anggota_id, user_id, nama_lengkap,
		       COALESCE(NULLIF(status_keanggotaan, ''), 'aktif') as status_keanggotaan,
		       COALESCE(simpanan_pokok, 0) as simpanan_pokok,
		       COALESCE(simpanan_wajib, 0) as simpanan_wajib,
		       COALESCE(saldo, 0) as saldo,
		       COALESCE(shu, 0) as shu,
		       COALESCE(hutang, 0) as hutang
		FROM anggota WHERE anggota_id = ? LIMIT 1
	`, anggotaID)
	if err != nil {
		if err == sql.ErrNoRows {
			return nil, false, nil
		}
		return nil, false, err
	}

	totalHak := round2(row.SimpananPokok + row.SimpananWajib + row.Saldo + row.Shu)
	totalKewajiban := round2(row.Hutang)
	bersihRaw := round2(totalHak - totalKewajiban)

	var pendingTrx, pendingTarik, pendingBayar int
	_ = r.db.GetContext(ctx, &pendingTrx, `SELECT COUNT(*) FROM transaksi WHERE anggota_id = ? AND status = 'pending'`, anggotaID)
	_ = r.db.GetContext(ctx, &pendingTarik, `SELECT COUNT(*) FROM tarik_tunai WHERE anggota_id = ? AND status = 'pending'`, anggotaID)
	_ = r.db.GetContext(ctx, &pendingBayar, `SELECT COUNT(*) FROM pembayaran_hutang WHERE anggota_id = ? AND status = 'pending'`, anggotaID)

	blockers := make([]string, 0)
	if row.StatusKeanggotaan == "keluar" {
		blockers = append(blockers, "Anggota ini sudah berstatus keluar.")
	}
	if pendingTrx > 0 {
		blockers = append(blockers, fmt.Sprintf("Masih ada %d pesanan belanja pending. Selesaikan atau tolak di kasir terlebih dahulu.", pendingTrx))
	}
	if pendingTarik > 0 {
		blockers = append(blockers, fmt.Sprintf("Masih ada %d tiket tarik tunai pending.", pendingTarik))
	}
	if pendingBayar > 0 {
		blockers = append(blockers, fmt.Sprintf("Masih ada %d pengajuan bayar hutang pending.", pendingBayar))
	}
	if bersihRaw < 0 {
		blockers = append(blockers, fmt.Sprintf("Hutang melebihi total hak anggota. Anggota wajib melunasi kekurangan %.0f sebelum keluar.", -bersihRaw))
	}

	pencairanBersih := bersihRaw
	kekurangan := 0.0
	if bersihRaw < 0 {
		pencairanBersih = 0
		kekurangan = -bersihRaw
	}

	return &model.SettlementPreviewDTO{
		AnggotaID:          row.AnggotaID,
		UserID:             row.UserID,
		NamaLengkap:        row.NamaLengkap,
		StatusKeanggotaan:  row.StatusKeanggotaan,
		SimpananPokok:      round2(row.SimpananPokok),
		SimpananWajib:      round2(row.SimpananWajib),
		Saldo:              round2(row.Saldo),
		Shu:                round2(row.Shu),
		Hutang:             round2(row.Hutang),
		TotalHak:           totalHak,
		TotalKewajiban:     totalKewajiban,
		PencairanBersih:    pencairanBersih,
		KekuranganBayar:    kekurangan,
		PendingTransaksi:   pendingTrx,
		PendingTarikTunai:  pendingTarik,
		PendingBayarHutang: pendingBayar,
		CanProcess:         len(blockers) == 0,
		Blockers:           blockers,
	}, true, nil
}

func (r *AdminRepo) ProsesAnggotaKeluar(adminID int, req *model.ProsesAnggotaKeluarRequest) (*model.SettlementPreviewDTO, int, error) {
	preview, found, err := r.GetSettlementPreview(req.AnggotaID)
	if err != nil {
		return nil, 500, err
	}
	if !found {
		return nil, 404, errors.New("Anggota tidak ditemukan.")
	}
	if preview.UserID != nil && *preview.UserID == adminID {
		return nil, 422, errors.New("Anda tidak dapat memproses keluar akun Anda sendiri.")
	}
	if preview.UserID != nil && *preview.UserID == 1 {
		return nil, 422, errors.New("Administrator Utama tidak dapat diproses keluar.")
	}
	if !preview.CanProcess {
		return nil, 422, errors.New(strings.Join(preview.Blockers, " "))
	}

	metode := "CASH"
	if strings.EqualFold(strings.TrimSpace(req.MetodePencairan), "BANK") {
		metode = "BANK"
	}

	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, 500, err
	}
	defer tx.Rollback()

	now := time.Now()
	var cashAdjID *int64
	if preview.PencairanBersih > 0 {
		nama := fmt.Sprintf("Anggota #%d", req.AnggotaID)
		if preview.NamaLengkap != nil && *preview.NamaLengkap != "" {
			nama = *preview.NamaLengkap
		}
		reason := fmt.Sprintf("Pencairan hak anggota keluar: %s", nama)
		ref := fmt.Sprintf("KELUAR-%d-%s", req.AnggotaID, now.Format("20060102150405"))
		resAdj, err := tx.ExecContext(ctx, `
			INSERT INTO cash_adjustments (adjustment_date, type, amount, direction, source, reason, reference, status, created_by, approved_by, approved_at, created_at, updated_at)
			VALUES (?, 'PENCAIRAN_ANGGOTA_KELUAR', ?, 'OUT', ?, ?, ?, 'APPROVED', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
		`, now.Format("2006-01-02"), preview.PencairanBersih, metode, reason, ref, adminID, adminID)
		if err != nil {
			return nil, 500, err
		}
		if id, err := resAdj.LastInsertId(); err == nil {
			cashAdjID = &id
		}
	}

	if _, err := tx.ExecContext(ctx, `
		INSERT INTO anggota_keluar (anggota_id, user_id, nama_lengkap, simpanan_pokok, simpanan_wajib, saldo, shu, hutang, total_hak, total_kewajiban, pencairan_bersih, metode_pencairan, alasan, processed_by, cash_adjustment_id, created_at)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
	`, req.AnggotaID, preview.UserID, preview.NamaLengkap, preview.SimpananPokok, preview.SimpananWajib, preview.Saldo, preview.Shu, preview.Hutang, preview.TotalHak, preview.TotalKewajiban, preview.PencairanBersih, metode, req.Alasan, adminID, cashAdjID); err != nil {
		return nil, 500, err
	}

	if _, err := tx.ExecContext(ctx, `
		UPDATE anggota
		SET simpanan_pokok = 0, simpanan_wajib = 0, saldo = 0, shu = 0, hutang = 0,
		    status_keanggotaan = 'keluar', tanggal_keluar = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP
		WHERE anggota_id = ?
	`, req.AnggotaID); err != nil {
		return nil, 500, err
	}

	if preview.UserID != nil {
		_, _ = tx.ExecContext(ctx, `
			UPDATE jabatan_anggota SET status = 'nonaktif', revoked_at = CURRENT_TIMESTAMP, updated_at = CURRENT_TIMESTAMP
			WHERE user_id = ? AND status = 'aktif'
		`, *preview.UserID)
	}

	if err := tx.Commit(); err != nil {
		return nil, 500, err
	}
	preview.StatusKeanggotaan = "keluar"
	return preview, 200, nil
}

func (r *AdminRepo) GetRiwayatAnggotaKeluar() ([]model.RiwayatAnggotaKeluarDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		KeluarID            int     `db:"keluar_id"`
		AnggotaID           int     `db:"anggota_id"`
		UserID              *int    `db:"user_id"`
		NamaLengkap         *string `db:"nama_lengkap"`
		SimpananPokok       float64 `db:"simpanan_pokok"`
		SimpananWajib       float64 `db:"simpanan_wajib"`
		Saldo               float64 `db:"saldo"`
		Shu                 float64 `db:"shu"`
		Hutang              float64 `db:"hutang"`
		TotalHak            float64 `db:"total_hak"`
		TotalKewajiban      float64 `db:"total_kewajiban"`
		PencairanBersih     float64 `db:"pencairan_bersih"`
		MetodePencairan     string  `db:"metode_pencairan"`
		Alasan              *string `db:"alasan"`
		ProcessedByUsername string  `db:"processed_by_username"`
		CashAdjustmentID    *int    `db:"cash_adjustment_id"`
		CreatedAt           *string `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT ak.keluar_id, ak.anggota_id, ak.user_id, ak.nama_lengkap,
		       ak.simpanan_pokok, ak.simpanan_wajib, ak.saldo, ak.shu, ak.hutang,
		       ak.total_hak, ak.total_kewajiban, ak.pencairan_bersih,
		       ak.metode_pencairan, ak.alasan,
		       COALESCE(u.username, 'Admin') as processed_by_username,
		       ak.cash_adjustment_id, ak.created_at
		FROM anggota_keluar ak
		LEFT JOIN users u ON u.user_id = ak.processed_by
		ORDER BY ak.keluar_id DESC
		LIMIT 100
	`)
	if err != nil {
		return []model.RiwayatAnggotaKeluarDTO{}, nil
	}

	out := make([]model.RiwayatAnggotaKeluarDTO, 0, len(rows))
	for _, r := range rows {
		out = append(out, model.RiwayatAnggotaKeluarDTO{
			KeluarID:            r.KeluarID,
			AnggotaID:           r.AnggotaID,
			UserID:              r.UserID,
			NamaLengkap:         r.NamaLengkap,
			SimpananPokok:       r.SimpananPokok,
			SimpananWajib:       r.SimpananWajib,
			Saldo:               r.Saldo,
			Shu:                 r.Shu,
			Hutang:              r.Hutang,
			TotalHak:            r.TotalHak,
			TotalKewajiban:      r.TotalKewajiban,
			PencairanBersih:     r.PencairanBersih,
			MetodePencairan:     r.MetodePencairan,
			Alasan:              r.Alasan,
			ProcessedByUsername: r.ProcessedByUsername,
			CashAdjustmentID:    r.CashAdjustmentID,
			CreatedAt:           r.CreatedAt,
		})
	}
	return out, nil
}

func round2(v float64) float64 {
	return float64(int64(v*100+0.5)) / 100
}

// ─── Jabatan Management ──────────────────────────────────────────────────────

func (r *AdminRepo) GetDaftarJabatan() (*model.JabatanListResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		JabatanID      int     `db:"jabatan_id"`
		UserID         int     `db:"user_id"`
		Username       string  `db:"username"`
		NamaLengkap    string  `db:"nama_lengkap"`
		Role           string  `db:"role"`
		Status         string  `db:"status"`
		Catatan        *string `db:"catatan"`
		AssignedAt     *string `db:"assigned_at"`
		RevokedAt      *string `db:"revoked_at"`
		DitugaskanOleh string  `db:"ditugaskan_oleh"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT j.jabatan_id, j.user_id, COALESCE(u.username, 'Unknown') as username,
		       COALESCE(NULLIF(a.nama_lengkap, ''), u.username, 'Unknown') as nama_lengkap,
		       j.role, j.status, j.catatan,
		       j.assigned_at, j.revoked_at,
		       COALESCE(NULLIF(adma.nama_lengkap, ''), adm.username, 'Sistem Utama') as ditugaskan_oleh
		FROM jabatan_anggota j
		LEFT JOIN users u ON u.user_id = j.user_id
		LEFT JOIN anggota a ON a.user_id = j.user_id
		LEFT JOIN users adm ON adm.user_id = j.ditugaskan_oleh
		LEFT JOIN anggota adma ON adma.user_id = j.ditugaskan_oleh
		ORDER BY j.status ASC, j.assigned_at DESC
	`)
	if err != nil {
		return nil, err
	}

	var adminAktif, kasirAktif, pengurusAktif, totalNonaktif int
	list := make([]model.JabatanItemDTO, 0, len(rows))
	for _, row := range rows {
		if row.Status == "aktif" {
			switch row.Role {
			case "admin":
				adminAktif++
			case "kasir":
				kasirAktif++
			case "pengurus":
				pengurusAktif++
			}
		} else if row.Status == "nonaktif" {
			totalNonaktif++
		}
		list = append(list, model.JabatanItemDTO{
			JabatanID:      row.JabatanID,
			UserID:         row.UserID,
			Username:       row.Username,
			NamaLengkap:    row.NamaLengkap,
			Role:           row.Role,
			Status:         row.Status,
			Catatan:        row.Catatan,
			AssignedAt:     formatYMDHM(row.AssignedAt),
			RevokedAt:      formatYMDHM(row.RevokedAt),
			DitugaskanOleh: row.DitugaskanOleh,
		})
	}

	return &model.JabatanListResponse{
		Success: true,
		Data:    list,
		Summary: &model.JabatanSummaryDTO{
			AdminAktif:    adminAktif,
			KasirAktif:    kasirAktif,
			PengurusAktif: pengurusAktif,
			TotalRiwayat:  len(list),
			TotalNonaktif: totalNonaktif,
		},
	}, nil
}

func (r *AdminRepo) AssignJabatan(adminID int, req *model.AssignJabatanRequest) (int, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	role := strings.ToLower(strings.TrimSpace(req.Role))
	if role != "admin" && role != "kasir" && role != "pengurus" {
		return 422, errors.New("Role harus admin, kasir, atau pengurus")
	}

	var currentUserRole string
	if err := r.db.GetContext(ctx, &currentUserRole, `SELECT role FROM users WHERE user_id = ?`, req.UserID); err != nil {
		if err == sql.ErrNoRows {
			return 422, errors.New("User tidak ditemukan")
		}
		return 500, err
	}

	var existing int
	_ = r.db.GetContext(ctx, &existing, `
		SELECT COUNT(*) FROM jabatan_anggota WHERE user_id = ? AND role = ? AND status = 'aktif'
	`, req.UserID, role)
	if existing > 0 {
		return 422, fmt.Errorf("Anggota ini sudah memiliki mandat aktif sebagai %s.", strings.ToUpper(role))
	}

	catatan := fmt.Sprintf("Penugasan mandat %s oleh Admin", role)
	if req.Catatan != nil && strings.TrimSpace(*req.Catatan) != "" {
		catatan = strings.TrimSpace(*req.Catatan)
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return 500, err
	}
	defer tx.Rollback()

	if _, err := tx.ExecContext(ctx, `
		INSERT INTO jabatan_anggota (user_id, role, status, ditugaskan_oleh, catatan, assigned_at, created_at, updated_at)
		VALUES (?, ?, 'aktif', ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
	`, req.UserID, role, adminID, catatan); err != nil {
		return 400, err
	}

	if role == "admin" || (role == "kasir" && currentUserRole != "admin") {
		if _, err := tx.ExecContext(ctx, `UPDATE users SET role = ? WHERE user_id = ?`, role, req.UserID); err != nil {
			return 400, err
		}
	}

	if err := tx.Commit(); err != nil {
		return 500, err
	}
	return 200, nil
}

func (r *AdminRepo) RevokeJabatan(req *model.RevokeJabatanRequest) (int, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var j struct {
		UserID  int     `db:"user_id"`
		Role    string  `db:"role"`
		Status  string  `db:"status"`
		Catatan *string `db:"catatan"`
	}
	err := r.db.GetContext(ctx, &j, `SELECT user_id, role, status, catatan FROM jabatan_anggota WHERE jabatan_id = ?`, req.JabatanID)
	if err != nil {
		if err == sql.ErrNoRows {
			return 422, errors.New("Mandat jabatan tidak ditemukan")
		}
		return 500, err
	}

	if j.Status == "nonaktif" {
		return 422, errors.New("Mandat jabatan ini sudah berstatus nonaktif sebelumnya.")
	}

	if j.Role == "admin" {
		var activeAdmins int
		_ = r.db.GetContext(ctx, &activeAdmins, `SELECT COUNT(*) FROM jabatan_anggota WHERE role = 'admin' AND status = 'aktif'`)
		if activeAdmins <= 1 {
			return 422, errors.New("Tidak dapat mencabut mandat Admin utama terakhir! Sistem membutuhkan minimal 1 Admin aktif.")
		}
	}

	catatan := ""
	if j.Catatan != nil {
		catatan = *j.Catatan
	}
	if req.Alasan != nil && strings.TrimSpace(*req.Alasan) != "" {
		if catatan != "" {
			catatan += " | "
		}
		catatan += "Alasan pencabutan: " + strings.TrimSpace(*req.Alasan)
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return 500, err
	}
	defer tx.Rollback()

	if _, err := tx.ExecContext(ctx, `
		UPDATE jabatan_anggota
		SET status = 'nonaktif', revoked_at = CURRENT_TIMESTAMP, catatan = ?, updated_at = CURRENT_TIMESTAMP
		WHERE jabatan_id = ?
	`, catatan, req.JabatanID); err != nil {
		return 400, err
	}

	var remaining []string
	_ = tx.SelectContext(ctx, &remaining, `SELECT role FROM jabatan_anggota WHERE user_id = ? AND status = 'aktif'`, j.UserID)
	fallbackRole := "anggota"
	hasKasir := false
	for _, rRole := range remaining {
		if rRole == "admin" {
			fallbackRole = "admin"
			break
		}
		if rRole == "kasir" {
			hasKasir = true
		}
	}
	if fallbackRole != "admin" && hasKasir {
		fallbackRole = "kasir"
	}

	if _, err := tx.ExecContext(ctx, `UPDATE users SET role = ? WHERE user_id = ?`, fallbackRole, j.UserID); err != nil {
		return 400, err
	}

	if err := tx.Commit(); err != nil {
		return 500, err
	}
	return 200, nil
}

// ─── API Keys Management ─────────────────────────────────────────────────────

func randomHex(nBytes int) string {
	b := make([]byte, nBytes)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

func maskSecret(secret *string) *string {
	if secret == nil || *secret == "" {
		return nil
	}
	s := *secret
	if len(s) <= 16 {
		m := s[:2] + "***"
		return &m
	}
	m := s[:10] + "..." + s[len(s)-6:]
	return &m
}

func (r *AdminRepo) ListApiKeys(gatewayURL string) (*model.ApiKeyListResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		ID             int     `db:"id"`
		Name           string  `db:"name"`
		Key            string  `db:"key"`
		Secret         *string `db:"secret"`
		Permissions    *string `db:"permissions"`
		AllowedOrigins *string `db:"allowed_origins"`
		IsActive       int     `db:"is_active"`
		LastUsedAt     *string `db:"last_used_at"`
		ExpiresAt      *string `db:"expires_at"`
		CreatedBy      string  `db:"created_by"`
		CreatedAt      *string `db:"created_at"`
	}

	var rows []Row
	if err := r.db.SelectContext(ctx, &rows, `
		SELECT ak.id, ak.name, ak.`+"`key`"+`, ak.secret, ak.permissions, ak.allowed_origins,
		       ak.is_active, ak.last_used_at, ak.expires_at,
		       COALESCE(u.username, 'System') as created_by,
		       ak.created_at
		FROM api_keys ak
		LEFT JOIN users u ON u.user_id = ak.created_by
		ORDER BY ak.created_at DESC, ak.id DESC
	`); err != nil {
		return nil, err
	}

	now := time.Now().In(time.Local)
	list := make([]model.ApiKeyItemDTO, 0, len(rows))
	for _, row := range rows {
		perms := []string{"*"}
		if row.Permissions != nil && strings.TrimSpace(*row.Permissions) != "" {
			var parsed []string
			if err := json.Unmarshal([]byte(*row.Permissions), &parsed); err == nil && len(parsed) > 0 {
				perms = parsed
			}
		}
		origins := "*"
		if row.AllowedOrigins != nil && strings.TrimSpace(*row.AllowedOrigins) != "" {
			origins = *row.AllowedOrigins
		}
		isExpired := false
		if row.ExpiresAt != nil {
			if t, ok := parseFlexibleTime(*row.ExpiresAt); ok && t.Before(now) {
				isExpired = true
			}
		}
		list = append(list, model.ApiKeyItemDTO{
			ID:             row.ID,
			Name:           row.Name,
			Key:            row.Key,
			MaskedSecret:   maskSecret(row.Secret),
			Permissions:    perms,
			AllowedOrigins: origins,
			IsActive:       row.IsActive != 0,
			LastUsedAt:     formatISOString(row.LastUsedAt),
			ExpiresAt:      formatISOString(row.ExpiresAt),
			IsExpired:      isExpired,
			CreatedBy:      row.CreatedBy,
			CreatedAt:      formatISOString(row.CreatedAt),
		})
	}

	return &model.ApiKeyListResponse{
		Success:    true,
		Status:     "SUCCESS",
		Data:       list,
		Total:      len(list),
		GatewayURL: gatewayURL,
	}, nil
}

func (r *AdminRepo) CreateApiKey(adminID int, req *model.CreateApiKeyRequest) (*model.ApiKeyItemDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	perms := req.Permissions
	if len(perms) == 0 {
		perms = []string{"*"}
	}
	permsJSON, _ := json.Marshal(perms)

	allowedOrigins := "*"
	if req.AllowedOrigins != nil && strings.TrimSpace(*req.AllowedOrigins) != "" {
		allowedOrigins = strings.TrimSpace(*req.AllowedOrigins)
	}

	var expiresAtSQL interface{}
	var expiresAtISO *string
	if req.ExpiresInDays != nil && *req.ExpiresInDays > 0 {
		exp := time.Now().In(time.Local).AddDate(0, 0, *req.ExpiresInDays)
		s := exp.Format("2006-01-02 15:04:05")
		iso := exp.Format(time.RFC3339)
		expiresAtSQL = s
		expiresAtISO = &iso
	}

	key := "kop_live_" + randomHex(16)
	secret := "kop_sec_" + randomHex(24)

	res, err := r.db.ExecContext(ctx, `
		INSERT INTO api_keys (name, `+"`key`"+`, secret, permissions, allowed_origins, is_active, expires_at, created_by, created_at, updated_at)
		VALUES (?, ?, ?, ?, ?, 1, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
	`, req.Name, key, secret, string(permsJSON), allowedOrigins, expiresAtSQL, adminID)
	if err != nil {
		return nil, err
	}

	id64, _ := res.LastInsertId()
	nowISO := time.Now().In(time.Local).Format(time.RFC3339)
	return &model.ApiKeyItemDTO{
		ID:             int(id64),
		Name:           req.Name,
		Key:            key,
		Secret:         &secret,
		Permissions:    perms,
		AllowedOrigins: allowedOrigins,
		IsActive:       true,
		ExpiresAt:      expiresAtISO,
		CreatedAt:      &nowISO,
	}, nil
}

func (r *AdminRepo) ToggleApiKey(id int) (*model.ToggleApiKeyDataDTO, bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var row struct {
		ID       int    `db:"id"`
		Name     string `db:"name"`
		IsActive int    `db:"is_active"`
	}
	err := r.db.GetContext(ctx, &row, `SELECT id, name, is_active FROM api_keys WHERE id = ?`, id)
	if err != nil {
		if err == sql.ErrNoRows {
			return nil, false, nil
		}
		return nil, false, err
	}

	newActive := 1
	if row.IsActive != 0 {
		newActive = 0
	}

	if _, err := r.db.ExecContext(ctx, `UPDATE api_keys SET is_active = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?`, newActive, id); err != nil {
		return nil, true, err
	}

	return &model.ToggleApiKeyDataDTO{
		ID:       row.ID,
		Name:     row.Name,
		IsActive: newActive != 0,
	}, true, nil
}

func (r *AdminRepo) DeleteApiKey(id int) (bool, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	res, err := r.db.ExecContext(ctx, `DELETE FROM api_keys WHERE id = ?`, id)
	if err != nil {
		return false, err
	}
	affected, _ := res.RowsAffected()
	return affected > 0, nil
}

// ValidateApiKey verifies an external gateway API key, checks active/expiry status, and updates last_used_at.
func (r *AdminRepo) ValidateApiKey(rawKey string) (int, []string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var row struct {
		ID          int     `db:"id"`
		Permissions *string `db:"permissions"`
		IsActive    int     `db:"is_active"`
		ExpiresAt   *string `db:"expires_at"`
	}
	err := r.db.GetContext(ctx, &row, `
		SELECT id, permissions, is_active, expires_at
		FROM api_keys
		WHERE `+"`key`"+` = ?
	`, strings.TrimSpace(rawKey))
	if err != nil {
		if err == sql.ErrNoRows {
			return 0, nil, errors.New("API Key tidak valid")
		}
		return 0, nil, err
	}
	if row.IsActive == 0 {
		return 0, nil, errors.New("API Key sedang nonaktif")
	}
	if row.ExpiresAt != nil {
		if exp, ok := parseFlexibleTime(*row.ExpiresAt); ok && exp.Before(time.Now().In(time.Local)) {
			return 0, nil, errors.New("API Key telah kedaluwarsa")
		}
	}

	perms := []string{"*"}
	if row.Permissions != nil && strings.TrimSpace(*row.Permissions) != "" {
		var parsed []string
		if err := json.Unmarshal([]byte(*row.Permissions), &parsed); err == nil && len(parsed) > 0 {
			perms = parsed
		}
	}

	_, _ = r.db.ExecContext(ctx, `UPDATE api_keys SET last_used_at = CURRENT_TIMESTAMP WHERE id = ?`, row.ID)
	return row.ID, perms, nil
}
