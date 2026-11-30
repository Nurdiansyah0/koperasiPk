package model

type QrisPaymentDTO struct {
	ID           int     `db:"id" json:"id"`
	OrderCode    string  `db:"order_code" json:"order_code"`
	UserID       int     `db:"user_id" json:"user_id"`
	Username     string  `db:"username" json:"username"`
	NominalPokok float64 `db:"nominal_pokok" json:"nominal_pokok"`
	KodeUnik     int     `db:"kode_unik" json:"kode_unik"`
	TotalBayar   float64 `db:"total_bayar" json:"total_bayar"`
	Status       string  `db:"status" json:"status"`
	Catatan      string  `db:"catatan" json:"catatan"`
	ExpiredAt    string  `db:"expired_at" json:"expired_at"`
	PaidAt       *string `db:"paid_at" json:"paid_at,omitempty"`
	CreatedAt    string  `db:"created_at" json:"created_at"`
}

type CreateQrisPaymentRequest struct {
	NominalPokok float64 `json:"nominal_pokok" binding:"required,gt=0"`
	Catatan      string  `json:"catatan"`
}

type ConfirmQrisPaymentRequest struct {
	ID         int     `json:"id"`
	TotalBayar float64 `json:"total_bayar"`
}
