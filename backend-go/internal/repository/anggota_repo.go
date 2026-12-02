package repository

import (
	"context"
	"database/sql"
	"errors"
	"fmt"
	"math"
	"math/rand"
	"strconv"
	"strings"
	"time"

	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/model"
	"golang.org/x/crypto/bcrypt"
)

var wibLocation = func() *time.Location {
	loc, err := time.LoadLocation("Asia/Jakarta")
	if err != nil {
		return time.FixedZone("WIB", 7*3600)
	}
	return loc
}()

func nowWIB() time.Time {
	return time.Now().In(wibLocation)
}

func nowWIBString() string {
	return nowWIB().Format("2006-01-02 15:04:05")
}

func todayStartWIBString() string {
	return nowWIB().Format("2006-01-02") + " 00:00:00"
}

func formatRupiah(amount float64) string {
	neg := amount < 0
	if neg {
		amount = -amount
	}
	n := int64(math.Round(amount))
	s := strconv.FormatInt(n, 10)
	var parts []string
	for len(s) > 3 {
		parts = append([]string{s[len(s)-3:]}, parts...)
		s = s[:len(s)-3]
	}
	parts = append([]string{s}, parts...)
	res := "Rp " + strings.Join(parts, ".")
	if neg {
		return "-" + res
	}
	return res
}

func computeExpiryFields(tgl *string) (*int, *string) {
	if tgl == nil || strings.TrimSpace(*tgl) == "" {
		s := "tidak_ada"
		return nil, &s
	}
	raw := strings.TrimSpace(*tgl)
	if len(raw) >= 10 {
		raw = raw[:10]
	}
	parsed, err := time.ParseInLocation("2006-01-02", raw, wibLocation)
	if err != nil {
		s := "tidak_ada"
		return nil, &s
	}
	now := nowWIB()
	today := time.Date(now.Year(), now.Month(), now.Day(), 0, 0, 0, 0, wibLocation)
	days := int(parsed.Sub(today).Hours() / 24)

	var status string
	switch {
	case days < 0:
		status = "expired"
	case days <= 30:
		status = "near_expiry"
	default:
		status = "aman"
	}
	return &days, &status
}

type shuEligibilityResult struct {
	IsEligible           bool
	PurchaseQualified    bool
	SaldoShu             float64
	Hutang               float64
	EligibleShu          float64
	RawWithdrawalLimit   float64
	PreRoundLimit        float64
	FinalWithdrawalLimit float64
	TotalBelanja         float64
	IneligibleReasons    []string
}

func computeShuEligibility(shu, hutang, totalBelanja float64) shuEligibilityResult {
	eligibleShu := math.Max(0.0, math.Round((shu-hutang)*100)/100)
	rawLimit := math.Round((eligibleShu*0.50)*100) / 100
	flooredLimit := math.Floor(rawLimit/1000.0) * 1000.0
	finalLimit := math.Min(100000.0, math.Max(0.0, flooredLimit))
	preRoundLimit := math.Min(100000.0, rawLimit)
	purchaseQualified := totalBelanja > 25000.0
	isEligible := purchaseQualified && finalLimit > 0.0

	reasons := make([]string, 0)
	if !purchaseQualified {
		reasons = append(reasons, fmt.Sprintf("Total belanja harus lebih dari Rp 25.000 (Belanja saat ini: %s).", formatRupiah(totalBelanja)))
	}
	if finalLimit <= 0.0 {
		if shu <= 0.0 {
			reasons = append(reasons, "Saldo SHU Anda saat ini Rp 0.")
		} else if shu <= hutang {
			reasons = append(reasons, fmt.Sprintf("Saldo SHU habis terbebani oleh tagihan hutang berjalan (SHU: %s, Hutang: %s).", formatRupiah(shu), formatRupiah(hutang)))
		} else {
			reasons = append(reasons, "Hak penarikan SHU setelah pembulatan ke kelipatan Rp 1.000 adalah Rp 0.")
		}
	}

	return shuEligibilityResult{
		IsEligible:           isEligible,
		PurchaseQualified:    purchaseQualified,
		SaldoShu:             shu,
		Hutang:               hutang,
		EligibleShu:          eligibleShu,
		RawWithdrawalLimit:   rawLimit,
		PreRoundLimit:        preRoundLimit,
		FinalWithdrawalLimit: finalLimit,
		TotalBelanja:         totalBelanja,
		IneligibleReasons:    reasons,
	}
}

type paketItemDef struct {
	BarangID      int
	Jumlah        int
	FallbackNama  string
	FallbackHarga float64
}

func buildPaketBelanja(ctx context.Context, db *sqlx.DB, anggotaID *int) ([]model.PaketBelanjaDTO, *model.PaketBelanjaDTO, error) {
	type barangRow struct {
		BarangID   int     `db:"barang_id"`
		NamaBarang string  `db:"nama_barang"`
		Gambar     *string `db:"gambar"`
		StokToko   int     `db:"stok_toko"`
		HargaJual  float64 `db:"harga_jual"`
	}
	var rows []barangRow
	err := db.SelectContext(ctx, &rows, `
		SELECT barang_id, COALESCE(nama_barang, '') as nama_barang, gambar, stok_toko, COALESCE(harga_jual, 0) as harga_jual
		FROM barang
		WHERE stok_toko > 0
	`)
	if err != nil {
		return nil, nil, err
	}

	byID := make(map[int]barangRow, len(rows))
	for _, b := range rows {
		byID[b.BarangID] = b
	}

	makePackage := func(id, nama, deskripsi, tag, icon string, defs []paketItemDef) model.PaketBelanjaDTO {
		items := make([]model.PaketItemDTO, 0, len(defs))
		totalHarga := 0.0
		isAvailable := true
		for _, def := range defs {
			b, ok := byID[def.BarangID]
			if !ok || b.StokToko < def.Jumlah {
				isAvailable = false
			}
			hargaSatuan := def.FallbackHarga
			namaBarang := def.FallbackNama
			var gambar *string
			stokTersedia := 0
			if ok {
				hargaSatuan = b.HargaJual
				namaBarang = b.NamaBarang
				gambar = b.Gambar
				stokTersedia = b.StokToko
			}
			subtotal := hargaSatuan * float64(def.Jumlah)
			totalHarga += subtotal
			items = append(items, model.PaketItemDTO{
				BarangID:     def.BarangID,
				NamaBarang:   namaBarang,
				Gambar:       gambar,
				Jumlah:       def.Jumlah,
				Qty:          def.Jumlah,
				HargaSatuan:  hargaSatuan,
				Subtotal:     subtotal,
				StokTersedia: stokTersedia,
			})
		}
		return model.PaketBelanjaDTO{
			ID:          id,
			NamaPaket:   nama,
			Deskripsi:   deskripsi,
			Tag:         tag,
			Icon:        icon,
			TotalHarga:  totalHarga,
			Items:       items,
			IsAvailable: isAvailable,
		}
	}

	pakets := []model.PaketBelanjaDTO{
		makePackage("ngopi_manis", "Kopi + Gula", "Kopi seduh hitam + gula sachet takaran pas tanpa pecahan 500.", "Genap Pas Rp 4.000", "☕", []paketItemDef{
			{BarangID: 53, Jumlah: 1, FallbackNama: "Kopi", FallbackHarga: 3500},
			{BarangID: 57, Jumlah: 1, FallbackNama: "Gula sachet", FallbackHarga: 500},
		}),
		makePackage("kopi_susu", "Kopi Susu", "Racikan kopi hitam + gula sachet + susu kental manis legit komplit.", "Paling Laris Rp 6.000", "🥛", []paketItemDef{
			{BarangID: 53, Jumlah: 1, FallbackNama: "Kopi", FallbackHarga: 3500},
			{BarangID: 57, Jumlah: 1, FallbackNama: "Gula sachet", FallbackHarga: 500},
			{BarangID: 46, Jumlah: 1, FallbackNama: "Susu Sachet", FallbackHarga: 2000},
		}),
		makePackage("sarapan_indomie", "Indomie + Telur", "Indomie goreng gurih lezat dipadukan telur ayam segar bergizi.", "Favorit Karyawan Rp 7.000", "🍳", []paketItemDef{
			{BarangID: 40, Jumlah: 1, FallbackNama: "Indomie Goreng", FallbackHarga: 4000},
			{BarangID: 38, Jumlah: 1, FallbackNama: "Telur", FallbackHarga: 3000},
		}),
		makePackage("sarapan_komplit", "Indomie + Telur + Teh", "Indomie goreng + telur ayam segar + teh botol sosro dingin segar.", "Kenyang Mantap Rp 12.000", "🥤", []paketItemDef{
			{BarangID: 40, Jumlah: 1, FallbackNama: "Indomie Goreng", FallbackHarga: 4000},
			{BarangID: 38, Jumlah: 1, FallbackNama: "Telur", FallbackHarga: 3000},
			{BarangID: 20, Jumlah: 1, FallbackNama: "Teh Botol", FallbackHarga: 5000},
		}),
		makePackage("lembur_cup", "Cup Soto + Telur", "Cup mie sedap kuah soto hangat praktis + telur ayam siap seduh.", "Hangat Praktis Rp 9.000", "🍜", []paketItemDef{
			{BarangID: 85, Jumlah: 1, FallbackNama: "Cup sedap soto", FallbackHarga: 6000},
			{BarangID: 38, Jumlah: 1, FallbackNama: "Telur", FallbackHarga: 3000},
		}),
		makePackage("lembur_komplit", "Cup Soto + Telur + Teh", "Cup mie soto hangat + telur ayam + teh botol segar amunisi kerja.", "Shift Malam Rp 14.000", "🌙", []paketItemDef{
			{BarangID: 85, Jumlah: 1, FallbackNama: "Cup sedap soto", FallbackHarga: 6000},
			{BarangID: 38, Jumlah: 1, FallbackNama: "Telur", FallbackHarga: 3000},
			{BarangID: 20, Jumlah: 1, FallbackNama: "Teh Botol", FallbackHarga: 5000},
		}),
		makePackage("snack_sore", "Beng-Beng + Goodtime", "Kombinasi Beng-Beng wafer cokelat renyah dan biskuit Goodtime manis.", "Cemilan Pas Rp 5.000", "🍪", []paketItemDef{
			{BarangID: 44, Jumlah: 1, FallbackNama: "Beng-Beng", FallbackHarga: 2500},
			{BarangID: 45, Jumlah: 1, FallbackNama: "Goodtime", FallbackHarga: 2500},
		}),
	}

	var seringDibeli *model.PaketBelanjaDTO
	if anggotaID != nil && *anggotaID > 0 {
		type freqRow struct {
			BarangID int `db:"barang_id"`
			Freq     int `db:"freq"`
		}
		var topRows []freqRow
		_ = db.SelectContext(ctx, &topRows, `
			SELECT td.barang_id, COUNT(*) as freq
			FROM transaksi_detail td
			JOIN transaksi t ON td.transaksi_id = t.transaksi_id
			WHERE t.anggota_id = ?
			GROUP BY td.barang_id
			ORDER BY freq DESC
			LIMIT 3
		`, *anggotaID)

		var defs []paketItemDef
		for _, tr := range topRows {
			if b, ok := byID[tr.BarangID]; ok {
				defs = append(defs, paketItemDef{
					BarangID:      b.BarangID,
					Jumlah:        1,
					FallbackNama:  b.NamaBarang,
					FallbackHarga: b.HargaJual,
				})
			}
		}
		if len(defs) > 0 {
			pkg := makePackage(
				"sering_dibeli",
				"Yang Sering Anda Beli",
				"Kombinasi barang yang paling sering Anda beli dari histori transaksi Anda.",
				"Sering Anda Beli",
				"⭐",
				defs,
			)
			seringDibeli = &pkg
		}
	}

	return pakets, seringDibeli, nil
}

type AnggotaRepo struct {
	db *sqlx.DB
}

func NewAnggotaRepo(db *sqlx.DB) *AnggotaRepo {
	ensureBarangGambarColumnDB(db)
	return &AnggotaRepo{db: db}
}

// GetAnggotaByUserID mengambil data anggota berdasarkan user_id
func (r *AnggotaRepo) GetAnggotaByUserID(userID int) (*model.Anggota, *model.User, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var user model.User
	err := r.db.GetContext(ctx, &user, `
		SELECT user_id, username, role, COALESCE(created_at, '') as created_at
		FROM users WHERE user_id = ?
	`, userID)
	if err != nil {
		return nil, nil, err
	}

	var anggota model.Anggota
	err = r.db.GetContext(ctx, &anggota, `
		SELECT anggota_id, user_id, nama_lengkap, email,
		       COALESCE(saldo, 0) as saldo,
		       COALESCE(simpanan_pokok, 0) as simpanan_pokok,
		       COALESCE(simpanan_wajib, 0) as simpanan_wajib,
		       COALESCE(hutang, 0) as hutang,
		       COALESCE(shu, 0) as shu,
		       persetujuan_shu_master_at
		FROM anggota WHERE user_id = ?
		LIMIT 1
	`, userID)
	if err != nil {
		if err == sql.ErrNoRows {
			return nil, &user, model.NewAppError(403, "Akses ditolak. Akun Anda tidak memiliki profil data anggota terdaftar.")
		}
		return nil, &user, err
	}

	return &anggota, &user, nil
}

// GetProfil mengambil profil terhitung untuk anggota
func (r *AnggotaRepo) GetProfil(userID int) (*model.ProfilAnggotaDTO, error) {
	anggota, user, err := r.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}

	simpananPokok := anggota.SimpananPokok
	allowance := 0.0
	if simpananPokok > 0 {
		allowance = 100000.0
	}
	limitHutang := 0.0
	if simpananPokok > 0 {
		limitHutang = simpananPokok + allowance
	}
	sisaLimit := math.Max(0, limitHutang-anggota.Hutang)

	shuBulanIni, _ := r.getShuBulanIni(anggota.AnggotaID)

	return &model.ProfilAnggotaDTO{
		AnggotaID:       anggota.AnggotaID,
		UserID:          user.UserID,
		NamaLengkap:     anggota.NamaLengkap,
		Username:        user.Username,
		Saldo:           anggota.Saldo,
		Hutang:          anggota.Hutang,
		Shu:             anggota.Shu,
		ShuBulanIni:     shuBulanIni,
		SimpananPokok:   simpananPokok,
		AllowanceHutang: allowance,
		LimitHutang:     limitHutang,
		SisaLimitHutang: sisaLimit,
	}, nil
}

// UpdateProfile mengupdate username akun anggota
func (r *AnggotaRepo) UpdateProfile(userID int, username string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	clean := strings.TrimSpace(username)
	if clean == "" {
		return model.NewValidationError("Username wajib diisi.", "username", "Username wajib diisi.")
	}

	var count int
	err := r.db.GetContext(ctx, &count, `
		SELECT COUNT(*) FROM users WHERE LOWER(username) = LOWER(?) AND user_id != ?
	`, clean, userID)
	if err != nil {
		return err
	}
	if count > 0 {
		return model.NewValidationError("The username has already been taken.", "username", "Username sudah digunakan oleh akun lain.")
	}

	_, err = r.db.ExecContext(ctx, `UPDATE users SET username = ? WHERE user_id = ?`, clean, userID)
	return err
}

// ChangePassword mengganti password user sendiri
func (r *AnggotaRepo) ChangePassword(userID int, currentPassword, newPassword string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var currentHash string
	err := r.db.GetContext(ctx, &currentHash, `SELECT password_hash FROM users WHERE user_id = ?`, userID)
	if err != nil {
		return model.NewAppError(404, "User tidak ditemukan")
	}

	normalizedHash := currentHash
	if strings.HasPrefix(normalizedHash, "$2y$") {
		normalizedHash = "$2a$" + normalizedHash[4:]
	}
	if err := bcrypt.CompareHashAndPassword([]byte(normalizedHash), []byte(currentPassword)); err != nil {
		return model.NewAppError(400, "Password saat ini salah")
	}

	newHash, err := bcrypt.GenerateFromPassword([]byte(newPassword), bcrypt.DefaultCost)
	if err != nil {
		return err
	}
	_, err = r.db.ExecContext(ctx, `UPDATE users SET password_hash = ? WHERE user_id = ?`, string(newHash), userID)
	return err
}

// GetHistoriTransaksi mengambil daftar transaksi anggota berpaginasi beserta item-itemnya
func (r *AnggotaRepo) GetHistoriTransaksi(anggotaID, page, perPage int) (*model.TransaksiPaginatorDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if page < 1 {
		page = 1
	}
	if perPage < 1 {
		perPage = 15
	}
	offset := (page - 1) * perPage

	var total int
	err := r.db.GetContext(ctx, &total, `SELECT COUNT(*) FROM transaksi WHERE anggota_id = ?`, anggotaID)
	if err != nil {
		return nil, err
	}

	lastPage := int(math.Ceil(float64(total) / float64(perPage)))
	if lastPage < 1 {
		lastPage = 1
	}

	type TrxRow struct {
		TransaksiID      int     `db:"transaksi_id"`
		AnggotaID        *int    `db:"anggota_id"`
		KasirID          *int    `db:"kasir_id"`
		TotalHarga       float64 `db:"total_harga"`
		TotalKeuntungan  float64 `db:"total_keuntungan"`
		MetodePembayaran string  `db:"metode_pembayaran"`
		Status           string  `db:"status"`
		CreatedAt        *string `db:"created_at"`
		NamaKasir        *string `db:"nama_kasir"`
	}

	var rows []TrxRow
	err = r.db.SelectContext(ctx, &rows, `
		SELECT t.transaksi_id, t.anggota_id, t.kasir_id,
		       COALESCE(t.total_harga, 0) as total_harga,
		       COALESCE(t.total_keuntungan, 0) as total_keuntungan,
		       COALESCE(t.metode_pembayaran, 'tunai') as metode_pembayaran,
		       COALESCE(t.status, 'selesai') as status,
		       t.created_at,
		       u.username as nama_kasir
		FROM transaksi t
		LEFT JOIN users u ON u.user_id = t.kasir_id
		WHERE t.anggota_id = ?
		ORDER BY t.created_at DESC, t.transaksi_id DESC
		LIMIT ? OFFSET ?
	`, anggotaID, perPage, offset)
	if err != nil {
		return nil, err
	}

	trxList := make([]model.TransaksiAnggotaDTO, 0, len(rows))
	for _, row := range rows {
		type ItemRow struct {
			DetailID    int     `db:"detail_id"`
			BarangID    int     `db:"barang_id"`
			NamaBarang  string  `db:"nama_barang"`
			Jumlah      int     `db:"jumlah"`
			HargaSatuan float64 `db:"harga_satuan"`
			Subtotal    float64 `db:"subtotal"`
			Keuntungan  float64 `db:"keuntungan"`
		}
		var itemRows []ItemRow
		_ = r.db.SelectContext(ctx, &itemRows, `
			SELECT d.detail_id, d.barang_id,
			       COALESCE(b.nama_barang, 'Barang Terhapus') as nama_barang,
			       COALESCE(d.jumlah, 1) as jumlah,
			       COALESCE(d.harga_satuan, 0) as harga_satuan,
			       COALESCE(d.subtotal, 0) as subtotal,
			       COALESCE(d.keuntungan, 0) as keuntungan
			FROM transaksi_detail d
			LEFT JOIN barang b ON b.barang_id = d.barang_id
			WHERE d.transaksi_id = ?
		`, row.TransaksiID)

		items := make([]model.TransaksiDetailItemDTO, 0, len(itemRows))
		for _, item := range itemRows {
			detailID := item.DetailID
			items = append(items, model.TransaksiDetailItemDTO{
				TransaksiDetailID: &detailID,
				BarangID:          item.BarangID,
				NamaBarang:        item.NamaBarang,
				Jumlah:            item.Jumlah,
				HargaSatuan:       item.HargaSatuan,
				Subtotal:          item.Subtotal,
				Keuntungan:        item.Keuntungan,
			})
		}

		trxList = append(trxList, model.TransaksiAnggotaDTO{
			TransaksiID:      row.TransaksiID,
			AnggotaID:        row.AnggotaID,
			KasirID:          row.KasirID,
			TotalHarga:       row.TotalHarga,
			TotalKeuntungan:  row.TotalKeuntungan,
			MetodePembayaran: row.MetodePembayaran,
			Status:           row.Status,
			CreatedAt:        row.CreatedAt,
			NamaKasir:        row.NamaKasir,
			Items:            items,
		})
	}

	return &model.TransaksiPaginatorDTO{
		CurrentPage: page,
		Data:        trxList,
		LastPage:    lastPage,
		PerPage:     perPage,
		Total:       total,
	}, nil
}

// GetBarang mengambil katalog barang yang memiliki stok di toko
func (r *AnggotaRepo) GetBarang() ([]model.BarangAnggotaDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type BarangRow struct {
		BarangID            int     `db:"barang_id"`
		Nama                string  `db:"nama_barang"`
		Gambar              *string `db:"gambar"`
		StokToko            int     `db:"stok_toko"`
		HargaJual           float64 `db:"harga_jual"`
		TglKadaluarsaToko   *string `db:"tgl_kadaluarsa_toko"`
		TglKadaluarsaGudang *string `db:"tgl_kadaluarsa_gudang"`
	}

	var rows []BarangRow
	err := r.db.SelectContext(ctx, &rows, `
		SELECT barang_id, COALESCE(nama_barang, '') as nama_barang, gambar, stok_toko,
		       COALESCE(harga_jual, 0) as harga_jual,
		       tgl_kadaluarsa_toko, tgl_kadaluarsa_gudang
		FROM barang
		WHERE stok_toko > 0
		ORDER BY nama_barang ASC
	`)
	if err != nil {
		return nil, err
	}

	result := make([]model.BarangAnggotaDTO, 0, len(rows))
	for _, row := range rows {
		hJual := row.HargaJual
		hariToko, statusToko := computeExpiryFields(row.TglKadaluarsaToko)
		hariGudang, statusGudang := computeExpiryFields(row.TglKadaluarsaGudang)
		result = append(result, model.BarangAnggotaDTO{
			BarangID:               row.BarangID,
			NamaBarang:             row.Nama,
			Gambar:                 row.Gambar,
			Stok:                   row.StokToko,
			HargaJual:              hJual,
			Harga:                  &hJual,
			HariKadaluarsaToko:     hariToko,
			StatusKadaluarsaToko:   statusToko,
			HariKadaluarsaGudang:   hariGudang,
			StatusKadaluarsaGudang: statusGudang,
		})
	}

	return result, nil
}

// GetPaketBelanja membangun daftar paket hemat & rekomendasi sering dibeli dari database
func (r *AnggotaRepo) GetPaketBelanja(anggotaID *int) ([]model.PaketBelanjaDTO, *model.PaketBelanjaDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	return buildPaketBelanja(ctx, r.db, anggotaID)
}

// CekKelayakanTarikTunai mengevaluasi aturan kelayakan penarikan SHU sesuai CalculateShuWithdrawalEligibilityAction
func (r *AnggotaRepo) CekKelayakanTarikTunai(anggotaID int) (*model.KelayakanTarikTunaiDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	var anggota model.Anggota
	err := r.db.GetContext(ctx, &anggota, `
		SELECT anggota_id, user_id, nama_lengkap,
		       COALESCE(saldo, 0) as saldo,
		       COALESCE(hutang, 0) as hutang,
		       COALESCE(shu, 0) as shu,
		       persetujuan_shu_master_at
		FROM anggota WHERE anggota_id = ?
	`, anggotaID)
	if err != nil {
		return nil, err
	}

	hasMasterConsent := anggota.PersetujuanShuMasterAt != nil && strings.TrimSpace(*anggota.PersetujuanShuMasterAt) != ""

	todayStart := todayStartWIBString()
	var todayPurchases []model.TransaksiValidHariIniDTO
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

	totalBelanjaHariIni := 0.0
	qualifyingBelanja := 0.0
	todayPurchases = make([]model.TransaksiValidHariIniDTO, 0, len(pRows))
	for _, p := range pRows {
		totalBelanjaHariIni += p.TotalHarga
		if p.TotalHarga > qualifyingBelanja {
			qualifyingBelanja = p.TotalHarga
		}
		todayPurchases = append(todayPurchases, model.TransaksiValidHariIniDTO{
			TransaksiID:      p.TransaksiID,
			TotalHarga:       p.TotalHarga,
			MetodePembayaran: p.MetodePembayaran,
			CreatedAt:        p.CreatedAt,
		})
	}
	hasQualifyingPurchase := len(todayPurchases) > 0

	elig := computeShuEligibility(anggota.Shu, anggota.Hutang, qualifyingBelanja)

	type TicketRow struct {
		TarikID       int     `db:"tarik_id"`
		KodePenarikan string  `db:"kode_penarikan"`
		Nominal       float64 `db:"nominal"`
		SumberDana    string  `db:"sumber_dana"`
		CreatedAt     *string `db:"created_at"`
	}
	var ticketRow TicketRow
	var pendingTicket *model.PendingTarikTicketDTO
	err = r.db.GetContext(ctx, &ticketRow, `
		SELECT tarik_id, COALESCE(kode_penarikan, '') as kode_penarikan,
		       COALESCE(nominal, 0) as nominal,
		       COALESCE(sumber_dana, 'shu') as sumber_dana,
		       created_at
		FROM tarik_tunai
		WHERE anggota_id = ? AND status = 'pending'
		LIMIT 1
	`, anggotaID)
	if err == nil {
		pendingTicket = &model.PendingTarikTicketDTO{
			TarikID:       ticketRow.TarikID,
			KodePenarikan: ticketRow.KodePenarikan,
			Nominal:       ticketRow.Nominal,
			SumberDana:    ticketRow.SumberDana,
			CreatedAt:     ticketRow.CreatedAt,
		}
	}

	reasons := elig.IneligibleReasons
	if pendingTicket != nil {
		reasons = append(reasons, fmt.Sprintf("Anda memiliki tiket penarikan aktif #%s yang belum diproses kasir.", pendingTicket.KodePenarikan))
	}
	isEligible := elig.IsEligible && pendingTicket == nil

	return &model.KelayakanTarikTunaiDTO{
		AnggotaID:             anggota.AnggotaID,
		NamaLengkap:           anggota.NamaLengkap,
		SaldoShu:              anggota.Shu,
		SaldoEwallet:          anggota.Saldo,
		Hutang:                anggota.Hutang,
		HasDebt:               anggota.Hutang > 0,
		HasMasterConsent:      hasMasterConsent,
		MasterConsentAt:       anggota.PersetujuanShuMasterAt,
		TotalBelanjaHariIni:   totalBelanjaHariIni,
		HasQualifyingPurchase: hasQualifyingPurchase,
		TransaksiValidHariIni: todayPurchases,
		EligibleShu:           elig.EligibleShu,
		RawWithdrawalLimit:    elig.RawWithdrawalLimit,
		PreRoundLimit:         elig.PreRoundLimit,
		FinalWithdrawalLimit:  elig.FinalWithdrawalLimit,
		MaxKuotaTarikTunai:    elig.FinalWithdrawalLimit,
		MaxShuWithdrawal:      elig.FinalWithdrawalLimit,
		IsEligible:            isEligible,
		IneligibleReasons:     reasons,
		PendingTicket:         pendingTicket,
	}, nil
}

// SetujuiMasterConsent mengupdate persetujuan consent SHU
func (r *AnggotaRepo) SetujuiMasterConsent(anggotaID int) (string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	nowStr := nowWIBString()
	_, err := r.db.ExecContext(ctx, `
		UPDATE anggota
		SET persetujuan_shu_master_at = ?, persetujuan_shu_version = 'v1.0'
		WHERE anggota_id = ?
	`, nowStr, anggotaID)
	return nowStr, err
}

func (r *AnggotaRepo) logRejectedTarikTunai(anggotaID int, req *model.AjukanTarikTunaiRequest, reason string) {
	if anggotaID <= 0 || req.Nominal <= 0 {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
	defer cancel()

	kode := fmt.Sprintf("TRK-REJ-%s-%04d", nowWIB().Format("060102"), rand.Intn(9000)+1000)
	sumber := req.SumberDana
	if sumber == "" {
		sumber = "shu"
	}
	consent := 0
	if req.PersetujuanShu != nil && *req.PersetujuanShu {
		consent = 1
	}
	_, _ = r.db.ExecContext(ctx, `
		INSERT INTO tarik_tunai (kode_penarikan, anggota_id, kasir_id, nominal, status, sumber_dana, transaksi_id, persetujuan_shu, alasan_tolak, keterangan, created_at)
		VALUES (?, ?, NULL, ?, 'rejected', ?, ?, ?, ?, 'Gagal Verifikasi Otomatis Sistem', ?)
	`, kode, anggotaID, req.Nominal, sumber, req.TransaksiID, consent, "Ditolak Otomatis Sistem: "+reason, nowWIBString())
}

// AjukanTarikTunai menyimpan tiket pengajuan penarikan (match AnggotaController::ajukanTarikTunai)
func (r *AnggotaRepo) AjukanTarikTunai(anggotaID int, req *model.AjukanTarikTunaiRequest) (*model.AjukanTarikDataDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	var anggota model.Anggota
	err = tx.GetContext(ctx, &anggota, `
		SELECT anggota_id, nama_lengkap, COALESCE(saldo, 0) as saldo, COALESCE(hutang, 0) as hutang,
		       COALESCE(shu, 0) as shu, persetujuan_shu_master_at
		FROM anggota WHERE anggota_id = ?
	`, anggotaID)
	if err != nil {
		return nil, model.NewAppError(400, "Data anggota tidak ditemukan")
	}

	hasMasterConsent := anggota.PersetujuanShuMasterAt != nil && strings.TrimSpace(*anggota.PersetujuanShuMasterAt) != ""
	persetujuanReq := req.PersetujuanShu != nil && *req.PersetujuanShu
	if !hasMasterConsent && !persetujuanReq {
		return nil, model.NewAppError(422, "Pengajuan gagal: Anda wajib menyetujui ketentuan pemotongan SHU Hari Besar (Master Consent) secara sadar.")
	}

	nowStr := nowWIBString()
	if !hasMasterConsent && persetujuanReq {
		if _, err := tx.ExecContext(ctx, `
			UPDATE anggota SET persetujuan_shu_master_at = ?, persetujuan_shu_version = 'v1.0' WHERE anggota_id = ?
		`, nowStr, anggotaID); err != nil {
			return nil, err
		}
	}

	var existingKode string
	err = tx.GetContext(ctx, &existingKode, `
		SELECT COALESCE(kode_penarikan, '') FROM tarik_tunai WHERE anggota_id = ? AND status = 'pending' LIMIT 1
	`, anggotaID)
	if err == nil {
		msg := fmt.Sprintf("Anda sudah memiliki tiket penarikan aktif dengan kode #%s yang belum diproses kasir.", existingKode)
		tx.Rollback()
		r.logRejectedTarikTunai(anggotaID, req, msg)
		return nil, model.NewAppError(400, msg)
	}

	// Qualifying purchase check (strictly > Rp 25.000)
	var transaksiID int
	var qualifyingBelanja float64
	if req.TransaksiID != nil && *req.TransaksiID > 0 {
		err = tx.GetContext(ctx, &qualifyingBelanja, `
			SELECT COALESCE(total_harga, 0) FROM transaksi
			WHERE transaksi_id = ? AND anggota_id = ? AND status = 'selesai'
		`, *req.TransaksiID, anggotaID)
		if err != nil || qualifyingBelanja <= 25000 {
			msg := "Transaksi belanja penyerta tidak memenuhi syarat minimal lebih dari Rp 25.000."
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
		transaksiID = *req.TransaksiID
	} else {
		type validTrxRow struct {
			TransaksiID int     `db:"transaksi_id"`
			TotalHarga  float64 `db:"total_harga"`
		}
		var vt validTrxRow
		err = tx.GetContext(ctx, &vt, `
			SELECT transaksi_id, COALESCE(total_harga, 0) as total_harga
			FROM transaksi
			WHERE anggota_id = ? AND status = 'selesai' AND created_at >= ? AND total_harga > 25000
			ORDER BY created_at DESC
			LIMIT 1
		`, anggotaID, todayStartWIBString())
		if err != nil {
			msg := "Syarat belum terpenuhi: Wajib berbelanja produk koperasi lebih dari Rp 25.000 hari ini."
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
		transaksiID = vt.TransaksiID
		qualifyingBelanja = vt.TotalHarga
	}

	if req.SumberDana == "shu" {
		elig := computeShuEligibility(anggota.Shu, anggota.Hutang, qualifyingBelanja)
		if !elig.PurchaseQualified {
			msg := "Syarat penarikan tunai belum terpenuhi: Total belanja harus lebih dari Rp 25.000."
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
		if req.Nominal > elig.FinalWithdrawalLimit {
			msg := fmt.Sprintf("Nominal penarikan (%s) melebihi batas maksimal penarikan SHU %s.", formatRupiah(req.Nominal), formatRupiah(elig.FinalWithdrawalLimit))
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
		if anggota.Shu < req.Nominal {
			msg := fmt.Sprintf("Saldo SHU tidak mencukupi (Tersedia: %s).", formatRupiah(anggota.Shu))
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
	} else {
		maxPlafon := 100000.0
		if req.Nominal > maxPlafon {
			msg := fmt.Sprintf("Nominal penarikan (%s) melebihi batas maksimal %s.", formatRupiah(req.Nominal), formatRupiah(maxPlafon))
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
		if anggota.Saldo < req.Nominal {
			msg := fmt.Sprintf("Saldo E-Wallet tidak mencukupi (Tersedia: %s).", formatRupiah(anggota.Saldo))
			tx.Rollback()
			r.logRejectedTarikTunai(anggotaID, req, msg)
			return nil, model.NewAppError(400, msg)
		}
	}

	kode := fmt.Sprintf("TRK-%s-%04d", nowWIB().Format("060102"), rand.Intn(9000)+1000)
	ket := fmt.Sprintf("Pengajuan mandiri dari %s (Trx Belanja #%d)", req.SumberDana, transaksiID)
	if req.Keterangan != nil && strings.TrimSpace(*req.Keterangan) != "" {
		ket = *req.Keterangan
	}

	res, err := tx.ExecContext(ctx, `
		INSERT INTO tarik_tunai (kode_penarikan, anggota_id, kasir_id, nominal, status, sumber_dana, transaksi_id, persetujuan_shu, keterangan, created_at)
		VALUES (?, ?, NULL, ?, 'pending', ?, ?, 1, ?, ?)
	`, kode, anggotaID, req.Nominal, req.SumberDana, transaksiID, ket, nowStr)
	if err != nil {
		return nil, err
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	lastID, _ := res.LastInsertId()
	return &model.AjukanTarikDataDTO{
		TarikID:       int(lastID),
		KodePenarikan: kode,
		Nominal:       req.Nominal,
		SumberDana:    req.SumberDana,
		Status:        "pending",
		NamaAnggota:   anggota.NamaLengkap,
		CreatedAt:     nowStr,
	}, nil
}

// GetRiwayatTarikTunai mengambil histori pengajuan tarik tunai anggota
func (r *AnggotaRepo) GetRiwayatTarikTunai(anggotaID int) ([]model.TarikTunaiItemDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		TarikID        int      `db:"tarik_id"`
		KodePenarikan  *string  `db:"kode_penarikan"`
		Status         string   `db:"status"`
		Nominal        float64  `db:"nominal"`
		SumberDana     string   `db:"sumber_dana"`
		TransaksiID    *int     `db:"transaksi_id"`
		BelanjaNominal *float64 `db:"belanja_nominal"`
		AlasanTolak    *string  `db:"alasan_tolak"`
		ApprovedAt     *string  `db:"approved_at"`
		Keterangan     *string  `db:"keterangan"`
		KasirName      *string  `db:"kasir_name"`
		CreatedAt      *string  `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT t.tarik_id, t.kode_penarikan, t.status, COALESCE(t.nominal, 0) as nominal, t.sumber_dana,
		       t.transaksi_id, trx.total_harga as belanja_nominal,
		       t.alasan_tolak, t.approved_at, t.keterangan,
		       u.username as kasir_name, t.created_at
		FROM tarik_tunai t
		LEFT JOIN transaksi trx ON trx.transaksi_id = t.transaksi_id
		LEFT JOIN users u ON u.user_id = t.kasir_id
		WHERE t.anggota_id = ?
		ORDER BY t.created_at DESC, t.tarik_id DESC
	`, anggotaID)
	if err != nil {
		return nil, err
	}

	list := make([]model.TarikTunaiItemDTO, 0, len(rows))
	for _, row := range rows {
		bNom := 0.0
		if row.BelanjaNominal != nil {
			bNom = *row.BelanjaNominal
		}
		kasirName := row.KasirName
		if kasirName == nil {
			defaultName := "Kasir"
			if row.Status == "rejected" {
				defaultName = "Verifikasi Sistem"
			}
			kasirName = &defaultName
		}
		list = append(list, model.TarikTunaiItemDTO{
			TarikID:        row.TarikID,
			KodePenarikan:  row.KodePenarikan,
			Status:         row.Status,
			Nominal:        row.Nominal,
			SumberDana:     row.SumberDana,
			TransaksiID:    row.TransaksiID,
			BelanjaNominal: bNom,
			AlasanTolak:    row.AlasanTolak,
			ApprovedAt:     row.ApprovedAt,
			Keterangan:     row.Keterangan,
			KasirName:      kasirName,
			CreatedAt:      row.CreatedAt,
		})
	}

	return list, nil
}

// BayarHutang mengajukan pembayaran hutang ke kasir
func (r *AnggotaRepo) BayarHutang(anggotaID int, jumlah float64) (int, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	res, err := r.db.ExecContext(ctx, `
		INSERT INTO pembayaran_hutang (anggota_id, nominal, status, created_at, metode_pembayaran)
		VALUES (?, ?, 'pending', ?, 'cash')
	`, anggotaID, jumlah, nowWIBString())
	if err != nil {
		return 0, err
	}

	id, err := res.LastInsertId()
	if err != nil {
		return 0, err
	}
	return int(id), nil
}

// GetHistoriBayarHutang mengambil riwayat pengajuan pembayaran hutang anggota
func (r *AnggotaRepo) GetHistoriBayarHutang(anggotaID int) ([]model.HistoriBayarHutangDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	type Row struct {
		PembayaranID     int     `db:"pembayaran_id"`
		AnggotaID        *int    `db:"anggota_id"`
		KasirID          *int    `db:"kasir_id"`
		Nominal          float64 `db:"nominal"`
		Status           string  `db:"status"`
		MetodePembayaran *string `db:"metode_pembayaran"`
		ApprovedAt       *string `db:"approved_at"`
		CreatedAt        *string `db:"created_at"`
	}

	var rows []Row
	err := r.db.SelectContext(ctx, &rows, `
		SELECT pembayaran_id, anggota_id, kasir_id, COALESCE(nominal, 0) as nominal, status,
		       metode_pembayaran, approved_at, created_at
		FROM pembayaran_hutang
		WHERE anggota_id = ?
		ORDER BY created_at DESC, pembayaran_id DESC
	`, anggotaID)
	if err != nil {
		return nil, err
	}

	list := make([]model.HistoriBayarHutangDTO, 0, len(rows))
	for _, row := range rows {
		nom := row.Nominal
		list = append(list, model.HistoriBayarHutangDTO{
			PembayaranID:     row.PembayaranID,
			AnggotaID:        row.AnggotaID,
			KasirID:          row.KasirID,
			Nominal:          row.Nominal,
			Jumlah:           &nom,
			Status:           row.Status,
			MetodePembayaran: row.MetodePembayaran,
			ApprovedAt:       row.ApprovedAt,
			CreatedAt:        row.CreatedAt,
		})
	}
	return list, nil
}

// SimpanTransaksi membuat transaksi pemesanan online oleh anggota
func (r *AnggotaRepo) SimpanTransaksi(anggotaID int, req model.SimpanTransaksiRequest) (*model.SimpanTransaksiResponse, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()

	metode := req.MetodePembayaran
	if metode == "saldo" {
		metode = "ewallet"
	}
	switch metode {
	case "cash", "qr", "ewallet", "transfer", "hutang", "potong_tarik_tunai":
	default:
		return nil, model.NewValidationError("Metode pembayaran tidak valid.", "metode_pembayaran", "Metode pembayaran tidak valid.")
	}

	tx, err := r.db.BeginTxx(ctx, nil)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback()

	type BarangRow struct {
		BarangID   int     `db:"barang_id"`
		NamaBarang string  `db:"nama_barang"`
		StokToko   int     `db:"stok_toko"`
		StokGudang int     `db:"stok_gudang"`
		HargaJual  float64 `db:"harga_jual"`
		HargaModal float64 `db:"harga_modal"`
	}

	totalHarga := 0.0
	totalKeuntungan := 0.0

	type ItemCalc struct {
		BarangID    int
		Jumlah      int
		HargaSatuan float64
		Subtotal    float64
		Keuntungan  float64
	}
	itemsCalc := make([]ItemCalc, 0, len(req.Items))

	for _, it := range req.Items {
		var b BarangRow
		err := tx.GetContext(ctx, &b, `
			SELECT barang_id, COALESCE(nama_barang, '') as nama_barang, stok_toko, stok_gudang,
			       COALESCE(harga_jual, 0) as harga_jual, COALESCE(harga_modal, 0) as harga_modal
			FROM barang WHERE barang_id = ?
		`, it.BarangID)
		if err != nil || b.StokToko < it.Jumlah {
			return nil, model.NewAppError(400, fmt.Sprintf("Stok etalase tidak mencukupi untuk barang ID: %d", it.BarangID))
		}

		subtotal := b.HargaJual * float64(it.Jumlah)
		keuntungan := (b.HargaJual - b.HargaModal) * float64(it.Jumlah)
		totalHarga += subtotal
		totalKeuntungan += keuntungan

		itemsCalc = append(itemsCalc, ItemCalc{
			BarangID:    b.BarangID,
			Jumlah:      it.Jumlah,
			HargaSatuan: b.HargaJual,
			Subtotal:    subtotal,
			Keuntungan:  keuntungan,
		})

		newToko := b.StokToko - it.Jumlah
		newTotal := newToko + b.StokGudang
		_, err = tx.ExecContext(ctx, `UPDATE barang SET stok_toko = ?, stok = ? WHERE barang_id = ?`, newToko, newTotal, b.BarangID)
		if err != nil {
			return nil, err
		}
	}

	type AnggotaRow struct {
		Hutang        float64 `db:"hutang"`
		Saldo         float64 `db:"saldo"`
		Shu           float64 `db:"shu"`
		SimpananPokok float64 `db:"simpanan_pokok"`
		ConsentAt     *string `db:"persetujuan_shu_master_at"`
	}
	var a AnggotaRow
	err = tx.GetContext(ctx, &a, `
		SELECT COALESCE(hutang, 0) as hutang, COALESCE(saldo, 0) as saldo,
		       COALESCE(shu, 0) as shu, COALESCE(simpanan_pokok, 0) as simpanan_pokok,
		       persetujuan_shu_master_at
		FROM anggota WHERE anggota_id = ?
	`, anggotaID)
	if err != nil {
		return nil, errors.New("Data anggota tidak ditemukan.")
	}

	nowStr := nowWIBString()
	hasTarikTunai := req.SertakanTarikTunai != nil && *req.SertakanTarikTunai && req.TarikTunaiNominal != nil && *req.TarikTunaiNominal > 0

	var tarikTunaiDTO *model.CheckoutTarikTunaiDTO
	var tarikID int64

	if hasTarikTunai {
		nominalTarik := *req.TarikTunaiNominal
		if totalHarga <= 25000 {
			return nil, model.NewAppError(400, fmt.Sprintf("Syarat tarik tunai saat belanja: Total pesanan belanja harus lebih dari Rp 25.000 (Pesanan saat ini: %s).", formatRupiah(totalHarga)))
		}
		if nominalTarik < 1000 {
			return nil, model.NewAppError(400, "Nominal tarik tunai minimal Rp 1.000.")
		}

		sumberDana := "shu"
		if req.TarikTunaiSumber != nil && *req.TarikTunaiSumber != "" {
			sumberDana = *req.TarikTunaiSumber
		}

		if sumberDana == "shu" {
			elig := computeShuEligibility(a.Shu, a.Hutang, totalHarga)
			if nominalTarik > elig.FinalWithdrawalLimit {
				return nil, model.NewAppError(400, fmt.Sprintf("Nominal tarik tunai (%s) melebihi batas maksimal penarikan SHU %s.", formatRupiah(nominalTarik), formatRupiah(elig.FinalWithdrawalLimit)))
			}
			if nominalTarik > a.Shu {
				return nil, model.NewAppError(400, fmt.Sprintf("Saldo SHU Anda tidak mencukupi (Tersedia: %s).", formatRupiah(a.Shu)))
			}
		} else {
			maxPlafon := 100000.0
			if nominalTarik > maxPlafon {
				return nil, model.NewAppError(400, fmt.Sprintf("Nominal tarik tunai (%s) melebihi batas maksimal %s.", formatRupiah(nominalTarik), formatRupiah(maxPlafon)))
			}
			if nominalTarik > a.Saldo {
				return nil, model.NewAppError(400, fmt.Sprintf("Saldo E-Wallet Anda tidak mencukupi (Tersedia: %s).", formatRupiah(a.Saldo)))
			}
		}

		hasMasterConsent := a.ConsentAt != nil && strings.TrimSpace(*a.ConsentAt) != ""
		persetujuanReq := req.PersetujuanShu != nil && *req.PersetujuanShu
		if !hasMasterConsent && !persetujuanReq {
			return nil, model.NewAppError(400, "Wajib menyetujui ketentuan pemotongan SHU Hari Besar (Master Consent).")
		}
		if !hasMasterConsent {
			_, err = tx.ExecContext(ctx, `
				UPDATE anggota SET persetujuan_shu_master_at = ?, persetujuan_shu_version = 'v1.0' WHERE anggota_id = ?
			`, nowStr, anggotaID)
			if err != nil {
				return nil, err
			}
		}

		if sumberDana == "shu" {
			a.Shu -= nominalTarik
			_, err = tx.ExecContext(ctx, `UPDATE anggota SET shu = ? WHERE anggota_id = ?`, a.Shu, anggotaID)
		} else {
			a.Saldo -= nominalTarik
			_, err = tx.ExecContext(ctx, `UPDATE anggota SET saldo = ? WHERE anggota_id = ?`, a.Saldo, anggotaID)
		}
		if err != nil {
			return nil, err
		}

		uangBersih := math.Max(0, nominalTarik-totalHarga)
		kodePenarikan := fmt.Sprintf("TRK-%s-%04d", nowWIB().Format("060102"), rand.Intn(9000)+1000)
		ket := fmt.Sprintf("Tarik Tunai Belanja App (Potong Belanja %s, Kas %s)", formatRupiah(totalHarga), formatRupiah(uangBersih))

		resTT, err := tx.ExecContext(ctx, `
			INSERT INTO tarik_tunai (kode_penarikan, kasir_id, anggota_id, nominal, status, sumber_dana, persetujuan_shu, keterangan, created_at)
			VALUES (?, NULL, ?, ?, 'pending', ?, 1, ?, ?)
		`, kodePenarikan, anggotaID, nominalTarik, sumberDana, ket, nowStr)
		if err != nil {
			return nil, err
		}
		tarikID, _ = resTT.LastInsertId()

		tarikTunaiDTO = &model.CheckoutTarikTunaiDTO{
			TarikID:              int(tarikID),
			KodePenarikan:        kodePenarikan,
			NominalTarik:         nominalTarik,
			PotongBelanja:        totalHarga,
			UangBersihDiserahkan: uangBersih,
			SumberDana:           sumberDana,
			SisaShu:              a.Shu,
			SisaSaldo:            a.Saldo,
		}
		metode = "potong_tarik_tunai"
	} else {
		if metode == "hutang" {
			allowance := 0.0
			if a.SimpananPokok > 0 {
				allowance = 100000.0
			}
			limit := 0.0
			if a.SimpananPokok > 0 {
				limit = a.SimpananPokok + allowance
			}
			sisaLimit := math.Max(0, limit-a.Hutang)
			if sisaLimit <= 0 || totalHarga > sisaLimit {
				return nil, model.NewAppError(400, fmt.Sprintf("Gagal: Limit hutang Koperasi tidak mencukupi. Sisa limit Anda: %s", formatRupiah(sisaLimit)))
			}
			_, err = tx.ExecContext(ctx, `UPDATE anggota SET hutang = hutang + ? WHERE anggota_id = ?`, totalHarga, anggotaID)
			if err != nil {
				return nil, err
			}
		} else if metode == "ewallet" {
			if a.Saldo < totalHarga {
				return nil, model.NewAppError(400, "Saldo tidak mencukupi")
			}
			_, err = tx.ExecContext(ctx, `UPDATE anggota SET saldo = saldo - ? WHERE anggota_id = ?`, totalHarga, anggotaID)
			if err != nil {
				return nil, err
			}
		}
	}

	resTrx, err := tx.ExecContext(ctx, `
		INSERT INTO transaksi (anggota_id, kasir_id, total_harga, total_keuntungan, metode_pembayaran, status, created_at)
		VALUES (?, NULL, ?, ?, ?, 'pending', ?)
	`, anggotaID, totalHarga, totalKeuntungan, metode, nowStr)
	if err != nil {
		return nil, err
	}
	trxID64, err := resTrx.LastInsertId()
	if err != nil {
		return nil, err
	}
	transaksiID := int(trxID64)

	if tarikTunaiDTO != nil && tarikID > 0 {
		_, err = tx.ExecContext(ctx, `UPDATE tarik_tunai SET transaksi_id = ? WHERE tarik_id = ?`, transaksiID, tarikID)
		if err != nil {
			return nil, err
		}
	}

	for _, it := range itemsCalc {
		_, err = tx.ExecContext(ctx, `
			INSERT INTO transaksi_detail (transaksi_id, barang_id, jumlah, harga_satuan, subtotal, keuntungan)
			VALUES (?, ?, ?, ?, ?, ?)
		`, transaksiID, it.BarangID, it.Jumlah, it.HargaSatuan, it.Subtotal, it.Keuntungan)
		if err != nil {
			return nil, err
		}
	}

	if err := tx.Commit(); err != nil {
		return nil, err
	}

	msg := "Pesanan berhasil dibuat, silakan ke kasir."
	if tarikTunaiDTO != nil {
		msg = fmt.Sprintf("Pesanan belanja & tiket tarik tunai #%s berhasil dibuat! Ambil kas bersih sebesar %s di kasir.", tarikTunaiDTO.KodePenarikan, formatRupiah(tarikTunaiDTO.UangBersihDiserahkan))
	}

	return &model.SimpanTransaksiResponse{
		Success:     true,
		Message:     msg,
		TransaksiID: &transaksiID,
		TarikTunai:  tarikTunaiDTO,
	}, nil
}

func (r *AnggotaRepo) getShuBulanIni(anggotaID int) (float64, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	now := time.Now()
	startOfMonth := time.Date(now.Year(), now.Month(), 1, 0, 0, 0, 0, now.Location()).Format("2006-01-02 15:04:05")
	endOfMonth := time.Date(now.Year(), now.Month()+1, 0, 23, 59, 59, 0, now.Location()).Format("2006-01-02 15:04:05")

	var total float64
	err := r.db.GetContext(ctx, &total, `
		SELECT COALESCE(SUM(shu_60_percent), 0)
		FROM shu_distribusi
		WHERE anggota_id = ? AND created_at >= ? AND created_at <= ?
	`, anggotaID, startOfMonth, endOfMonth)
	return total, err
}

func (r *AnggotaRepo) GetHistoriShu(anggotaID int, totalShu float64) (*model.HistoriShuDataDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	now := time.Now()
	bulanNames := []string{
		"Januari", "Februari", "Maret", "April", "Mei", "Juni",
		"Juli", "Agustus", "September", "Oktober", "November", "Desember",
	}
	bulanBerjalan := bulanNames[int(now.Month())-1]

	shuBulanIni, err := r.getShuBulanIni(anggotaID)
	if err != nil {
		return nil, err
	}

	type shuRow struct {
		ShuID     int     `db:"shu_id"`
		Nominal   float64 `db:"shu_60_percent"`
		Tahun     int     `db:"tahun"`
		CreatedAt *string `db:"created_at"`
	}

	var rows []shuRow
	err = r.db.SelectContext(ctx, &rows, `
		SELECT shu_id, shu_60_percent, tahun, created_at
		FROM shu_distribusi
		WHERE anggota_id = ?
		ORDER BY created_at DESC
		LIMIT 100
	`, anggotaID)
	if err != nil {
		return nil, err
	}

	items := make([]model.HistoriShuItemDTO, 0, len(rows))
	for _, row := range rows {
		items = append(items, model.HistoriShuItemDTO{
			ShuID:      row.ShuID,
			Nominal:    row.Nominal,
			Tahun:      row.Tahun,
			Keterangan: "Bagi Hasil Belanja",
			CreatedAt:  row.CreatedAt,
		})
	}

	shortBulan := []string{"Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"}
	monthlyStats := make([]model.HistoriShuMonthlyDTO, 0, 6)
	for i := 5; i >= 0; i-- {
		target := now.AddDate(0, -i, 0)
		mStart := time.Date(target.Year(), target.Month(), 1, 0, 0, 0, 0, target.Location()).Format("2006-01-02 15:04:05")
		mEnd := time.Date(target.Year(), target.Month()+1, 0, 23, 59, 59, 0, target.Location()).Format("2006-01-02 15:04:05")
		var mTotal float64
		_ = r.db.GetContext(ctx, &mTotal, `
			SELECT COALESCE(SUM(shu_60_percent), 0)
			FROM shu_distribusi
			WHERE anggota_id = ? AND created_at >= ? AND created_at <= ?
		`, anggotaID, mStart, mEnd)
		monthlyStats = append(monthlyStats, model.HistoriShuMonthlyDTO{
			Bulan:   shortBulan[int(target.Month())-1],
			Nominal: mTotal,
		})
	}

	var totalBelanjaBulanIni float64
	startOfMonth := time.Date(now.Year(), now.Month(), 1, 0, 0, 0, 0, now.Location()).Format("2006-01-02 15:04:05")
	endOfMonth := time.Date(now.Year(), now.Month()+1, 0, 23, 59, 59, 0, now.Location()).Format("2006-01-02 15:04:05")
	_ = r.db.GetContext(ctx, &totalBelanjaBulanIni, `
		SELECT COALESCE(SUM(total_harga), 0)
		FROM transaksi
		WHERE anggota_id = ? AND status = 'selesai' AND created_at >= ? AND created_at <= ?
	`, anggotaID, startOfMonth, endOfMonth)

	return &model.HistoriShuDataDTO{
		TotalShu:             totalShu,
		ShuBulanIni:          shuBulanIni,
		TotalBelanjaBulanIni: totalBelanjaBulanIni,
		BulanBerjalan:        bulanBerjalan,
		MonthlyStats:         monthlyStats,
		Items:                items,
	}, nil
}

func (r *AnggotaRepo) GetKesehatanKeuangan(anggota *model.Anggota) (*model.KesehatanKeuanganDTO, error) {
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	// 1. Metode pembayaran breakdown (completed transactions)
	type methodRow struct {
		Metode string  `db:"metode_pembayaran"`
		Cnt    int     `db:"cnt"`
		Total  float64 `db:"total"`
	}
	var methodRows []methodRow
	err := r.db.SelectContext(ctx, &methodRows, `
		SELECT LOWER(COALESCE(metode_pembayaran, 'cash')) AS metode_pembayaran,
		       COUNT(*) AS cnt,
		       COALESCE(SUM(total_harga), 0) AS total
		FROM transaksi
		WHERE anggota_id = ? AND status = 'selesai'
		GROUP BY LOWER(COALESCE(metode_pembayaran, 'cash'))
		ORDER BY cnt DESC
	`, anggota.AnggotaID)
	if err != nil {
		return nil, err
	}

	totalCompletedCnt := 0
	nonHutangCnt := 0
	for _, m := range methodRows {
		totalCompletedCnt += m.Cnt
		if m.Metode != "hutang" {
			nonHutangCnt += m.Cnt
		}
	}

	rasioNonHutang := 100.0
	if totalCompletedCnt > 0 {
		rasioNonHutang = math.Round((float64(nonHutangCnt)/float64(totalCompletedCnt))*1000) / 10
	}

	methodLabels := map[string]string{
		"cash":     "Tunai",
		"ewallet":  "Saldo",
		"qr":       "QRIS",
		"transfer": "Transfer",
		"hutang":   "Hutang",
	}
	breakdown := make([]model.PaymentMethodBreakdownDTO, 0, len(methodRows))
	for _, m := range methodRows {
		lbl := methodLabels[m.Metode]
		if lbl == "" {
			lbl = strings.ToUpper(m.Metode)
		}
		pct := 0.0
		if totalCompletedCnt > 0 {
			pct = math.Round((float64(m.Cnt)/float64(totalCompletedCnt))*1000) / 10
		}
		breakdown = append(breakdown, model.PaymentMethodBreakdownDTO{
			Metode:          m.Metode,
			Label:           lbl,
			JumlahTransaksi: m.Cnt,
			TotalNominal:    m.Total,
			Persentase:      pct,
		})
	}

	// 2. Pending transactions
	var pendingRow struct {
		Cnt     int     `db:"cnt"`
		Nominal float64 `db:"nominal"`
	}
	_ = r.db.GetContext(ctx, &pendingRow, `
		SELECT COUNT(*) AS cnt, COALESCE(SUM(total_harga), 0) AS nominal
		FROM transaksi
		WHERE anggota_id = ? AND status = 'pending'
	`, anggota.AnggotaID)

	// 3. Average interval (days) between approved pembayaran_hutang
	var payDates []string
	_ = r.db.SelectContext(ctx, &payDates, `
		SELECT COALESCE(approved_at, created_at) AS dt
		FROM pembayaran_hutang
		WHERE anggota_id = ? AND status = 'approved'
		ORDER BY COALESCE(approved_at, created_at) ASC
	`, anggota.AnggotaID)

	avgIntervalDays := 0.0
	if len(payDates) >= 2 {
		parsed := make([]time.Time, 0, len(payDates))
		for _, s := range payDates {
			if t, ok := parseFlexibleTime(s); ok {
				parsed = append(parsed, t)
			}
		}
		if len(parsed) >= 2 {
			totalDays := 0.0
			for i := 1; i < len(parsed); i++ {
				diff := parsed[i].Sub(parsed[i-1]).Hours() / 24.0
				if diff < 0 {
					diff = 0
				}
				totalDays += diff
			}
			avgIntervalDays = math.Round((totalDays/float64(len(parsed)-1))*10) / 10
		}
	}

	// 4. Limit utilization
	allowance := 0.0
	if anggota.SimpananPokok > 0 {
		allowance = 100000.0
	}
	limitHutang := 0.0
	if anggota.SimpananPokok > 0 {
		limitHutang = anggota.SimpananPokok + allowance
	}
	utilisasi := 0.0
	if limitHutang > 0 {
		utilisasi = math.Round((anggota.Hutang/limitHutang)*1000) / 10
	}

	// 5. Monthly belanja vs bayar hutang (last 6 months)
	now := time.Now()
	shortBulan := []string{"Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"}
	monthlyStats := make([]model.MonthlyBelanjaStatDTO, 0, 6)
	for i := 5; i >= 0; i-- {
		target := now.AddDate(0, -i, 0)
		mStart := time.Date(target.Year(), target.Month(), 1, 0, 0, 0, 0, target.Location()).Format("2006-01-02 15:04:05")
		mEnd := time.Date(target.Year(), target.Month()+1, 0, 23, 59, 59, 0, target.Location()).Format("2006-01-02 15:04:05")

		var mBelanja float64
		_ = r.db.GetContext(ctx, &mBelanja, `
			SELECT COALESCE(SUM(total_harga), 0)
			FROM transaksi
			WHERE anggota_id = ? AND status = 'selesai' AND created_at >= ? AND created_at <= ?
		`, anggota.AnggotaID, mStart, mEnd)

		var mBayar float64
		_ = r.db.GetContext(ctx, &mBayar, `
			SELECT COALESCE(SUM(nominal), 0)
			FROM pembayaran_hutang
			WHERE anggota_id = ? AND status = 'approved' AND COALESCE(approved_at, created_at) >= ? AND COALESCE(approved_at, created_at) <= ?
		`, anggota.AnggotaID, mStart, mEnd)

		monthlyStats = append(monthlyStats, model.MonthlyBelanjaStatDTO{
			Bulan:            shortBulan[int(target.Month())-1],
			TotalBelanja:     mBelanja,
			TotalBayarHutang: mBayar,
		})
	}

	// 6. Scoring (0 - 100)
	skorInterval := 35
	if anggota.Hutang > 0 || len(payDates) >= 2 {
		switch {
		case avgIntervalDays <= 7:
			skorInterval = 35
		case avgIntervalDays <= 14:
			skorInterval = 28
		case avgIntervalDays <= 21:
			skorInterval = 18
		case avgIntervalDays <= 30:
			skorInterval = 10
		default:
			skorInterval = 4
		}
	}

	skorMetode := int(math.Round((rasioNonHutang / 100.0) * 25.0))

	skorPending := 20
	switch {
	case pendingRow.Cnt == 0:
		skorPending = 20
	case pendingRow.Cnt <= 2:
		skorPending = 14
	case pendingRow.Cnt <= 5:
		skorPending = 8
	default:
		skorPending = 2
	}

	skorUtilisasi := 20
	switch {
	case utilisasi <= 30:
		skorUtilisasi = 20
	case utilisasi <= 50:
		skorUtilisasi = 15
	case utilisasi <= 75:
		skorUtilisasi = 10
	case utilisasi <= 90:
		skorUtilisasi = 5
	default:
		skorUtilisasi = 2
	}

	skor := skorInterval + skorMetode + skorPending + skorUtilisasi
	if skor > 100 {
		skor = 100
	}
	predikat := "Perlu Perhatian"
	if skor >= 75 {
		predikat = "Sehat"
	} else if skor >= 50 {
		predikat = "Cukup Baik"
	}

	rekomendasi := "Perilaku keuangan Anda baik. Pertahankan disiplin pembayaran dan transaksi non-hutang."
	switch {
	case pendingRow.Cnt > 0:
		rekomendasi = fmt.Sprintf("Selesaikan %d transaksi pending (%s) di kasir agar skor kesehatan meningkat.", pendingRow.Cnt, formatRupiah(pendingRow.Nominal))
	case utilisasi > 75:
		rekomendasi = "Pemakaian limit hutang sudah di atas 75%. Kurangi belanja hutang atau lakukan cicilan bayar."
	case avgIntervalDays > 14 && anggota.Hutang > 0:
		rekomendasi = fmt.Sprintf("Rata-rata interval bayar hutang %.0f hari. Usahakan bayar lebih rutin (≤ 14 hari).", avgIntervalDays)
	case rasioNonHutang < 50:
		rekomendasi = "Mayoritas transaksi masih memakai hutang. Gunakan saldo/tunai/QRIS untuk skor lebih sehat."
	}

	return &model.KesehatanKeuanganDTO{
		Skor:                    skor,
		Predikat:                predikat,
		RasioNonHutangPersen:    rasioNonHutang,
		RataIntervalBayarHari:   avgIntervalDays,
		TotalTransaksiPending:   pendingRow.Cnt,
		NominalTransaksiPending: pendingRow.Nominal,
		UtilisasiLimitPersen:    utilisasi,
		Rekomendasi:             rekomendasi,
		MetodeBreakdown:         breakdown,
		MonthlyStats:            monthlyStats,
	}, nil
}
