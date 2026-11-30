package repository

import (
	"database/sql"
	"fmt"
	"time"

	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/model"
)

type QrisRepo struct {
	db *sqlx.DB
}

func NewQrisRepo(db *sqlx.DB) *QrisRepo {
	r := &QrisRepo{db: db}
	r.ensureTable()
	return r
}

func (r *QrisRepo) ensureTable() {
	driver := r.db.DriverName()
	var ddl string
	if driver == "sqlite" || driver == "sqlite3" {
		ddl = `CREATE TABLE IF NOT EXISTS qris_payments (
			id INTEGER PRIMARY KEY AUTOINCREMENT,
			order_code TEXT NOT NULL UNIQUE,
			user_id INTEGER NOT NULL,
			username TEXT NOT NULL DEFAULT '',
			nominal_pokok REAL NOT NULL,
			kode_unik INTEGER NOT NULL,
			total_bayar REAL NOT NULL,
			status TEXT NOT NULL DEFAULT 'pending',
			catatan TEXT NOT NULL DEFAULT '',
			expired_at TEXT NOT NULL,
			paid_at TEXT NULL,
			created_at TEXT NOT NULL
		)`
	} else {
		ddl = `CREATE TABLE IF NOT EXISTS qris_payments (
			id BIGINT AUTO_INCREMENT PRIMARY KEY,
			order_code VARCHAR(64) NOT NULL UNIQUE,
			user_id INT NOT NULL,
			username VARCHAR(100) NOT NULL DEFAULT '',
			nominal_pokok DECIMAL(15,2) NOT NULL,
			kode_unik INT NOT NULL,
			total_bayar DECIMAL(15,2) NOT NULL,
			status VARCHAR(20) NOT NULL DEFAULT 'pending',
			catatan VARCHAR(255) NOT NULL DEFAULT '',
			expired_at VARCHAR(32) NOT NULL,
			paid_at VARCHAR(32) NULL,
			created_at VARCHAR(32) NOT NULL
		)`
	}
	_, _ = r.db.Exec(ddl)
}

func (r *QrisRepo) IsTotalBayarPending(totalBayar float64, nowRFC3339 string) (bool, error) {
	var count int
	err := r.db.Get(&count,
		`SELECT COUNT(*) FROM qris_payments WHERE status = 'pending' AND total_bayar = ? AND expired_at > ?`,
		totalBayar, nowRFC3339,
	)
	return count > 0, err
}

func (r *QrisRepo) Create(p *model.QrisPaymentDTO) error {
	res, err := r.db.Exec(
		`INSERT INTO qris_payments (order_code, user_id, username, nominal_pokok, kode_unik, total_bayar, status, catatan, expired_at, created_at)
		 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
		p.OrderCode, p.UserID, p.Username, p.NominalPokok, p.KodeUnik, p.TotalBayar, p.Status, p.Catatan, p.ExpiredAt, p.CreatedAt,
	)
	if err != nil {
		return err
	}
	id, _ := res.LastInsertId()
	p.ID = int(id)
	return nil
}

func (r *QrisRepo) ListPending(userID int, isStaff bool) ([]model.QrisPaymentDTO, error) {
	now := time.Now().UTC().Format(time.RFC3339)
	_, _ = r.db.Exec(`UPDATE qris_payments SET status = 'expired' WHERE status = 'pending' AND expired_at <= ?`, now)

	var items []model.QrisPaymentDTO
	var err error
	if isStaff {
		err = r.db.Select(&items,
			`SELECT id, order_code, user_id, username, nominal_pokok, kode_unik, total_bayar, status, catatan, expired_at, paid_at, created_at
			 FROM qris_payments WHERE status = 'pending' ORDER BY id DESC LIMIT 100`)
	} else {
		err = r.db.Select(&items,
			`SELECT id, order_code, user_id, username, nominal_pokok, kode_unik, total_bayar, status, catatan, expired_at, paid_at, created_at
			 FROM qris_payments WHERE status = 'pending' AND user_id = ? ORDER BY id DESC LIMIT 50`, userID)
	}
	return items, err
}

func (r *QrisRepo) ConfirmByID(id int) (*model.QrisPaymentDTO, error) {
	now := time.Now().UTC().Format(time.RFC3339)
	res, err := r.db.Exec(
		`UPDATE qris_payments SET status = 'paid', paid_at = ? WHERE id = ? AND status = 'pending'`,
		now, id,
	)
	if err != nil {
		return nil, err
	}
	affected, _ := res.RowsAffected()
	if affected == 0 {
		return nil, sql.ErrNoRows
	}
	return r.GetByID(id)
}

func (r *QrisRepo) ConfirmByTotalBayar(totalBayar float64) (*model.QrisPaymentDTO, error) {
	now := time.Now().UTC().Format(time.RFC3339)
	var id int
	err := r.db.Get(&id,
		`SELECT id FROM qris_payments WHERE status = 'pending' AND total_bayar = ? AND expired_at > ? ORDER BY id DESC LIMIT 1`,
		totalBayar, now,
	)
	if err != nil {
		return nil, err
	}
	return r.ConfirmByID(id)
}

func (r *QrisRepo) CancelByID(id int, userID int, isStaff bool) error {
	var res sql.Result
	var err error
	if isStaff {
		res, err = r.db.Exec(`UPDATE qris_payments SET status = 'cancelled' WHERE id = ? AND status = 'pending'`, id)
	} else {
		res, err = r.db.Exec(`UPDATE qris_payments SET status = 'cancelled' WHERE id = ? AND user_id = ? AND status = 'pending'`, id, userID)
	}
	if err != nil {
		return err
	}
	affected, _ := res.RowsAffected()
	if affected == 0 {
		return fmt.Errorf("transaksi QRIS pending tidak ditemukan")
	}
	return nil
}

func (r *QrisRepo) GetByID(id int) (*model.QrisPaymentDTO, error) {
	var item model.QrisPaymentDTO
	err := r.db.Get(&item,
		`SELECT id, order_code, user_id, username, nominal_pokok, kode_unik, total_bayar, status, catatan, expired_at, paid_at, created_at
		 FROM qris_payments WHERE id = ?`, id)
	if err != nil {
		return nil, err
	}
	return &item, nil
}
