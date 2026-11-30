package service

import (
	"crypto/rand"
	"fmt"
	"math/big"
	"time"

	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/repository"
)

type QrisService struct {
	repo *repository.QrisRepo
}

func NewQrisService(repo *repository.QrisRepo) *QrisService {
	return &QrisService{repo: repo}
}

func (s *QrisService) CreatePayment(userID int, username string, req model.CreateQrisPaymentRequest) (*model.QrisPaymentDTO, error) {
	now := time.Now().UTC()
	nowStr := now.Format(time.RFC3339)
	expStr := now.Add(30 * time.Minute).Format(time.RFC3339)

	var kodeUnik int
	var totalBayar float64
	found := false

	// Cari kode unik 3 digit (001..999) yang tidak bentrok dengan transaksi pending aktif
	for attempt := 0; attempt < 30; attempt++ {
		n, err := rand.Int(rand.Reader, big.NewInt(999))
		if err != nil {
			return nil, err
		}
		candidate := int(n.Int64()) + 1
		totalCandidate := req.NominalPokok + float64(candidate)
		exists, err := s.repo.IsTotalBayarPending(totalCandidate, nowStr)
		if err != nil {
			return nil, err
		}
		if !exists {
			kodeUnik = candidate
			totalBayar = totalCandidate
			found = true
			break
		}
	}

	if !found {
		return nil, fmt.Errorf("kode unik sedang penuh, coba beberapa saat lagi")
	}

	item := &model.QrisPaymentDTO{
		OrderCode:    fmt.Sprintf("QRIS-%d-%03d", now.Unix(), kodeUnik),
		UserID:       userID,
		Username:     username,
		NominalPokok: req.NominalPokok,
		KodeUnik:     kodeUnik,
		TotalBayar:   totalBayar,
		Status:       "pending",
		Catatan:      req.Catatan,
		ExpiredAt:    expStr,
		CreatedAt:    nowStr,
	}
	if err := s.repo.Create(item); err != nil {
		return nil, err
	}
	return item, nil
}

func (s *QrisService) ListPending(userID int, role string) ([]model.QrisPaymentDTO, error) {
	isStaff := role == "admin" || role == "kasir" || role == "pengurus"
	items, err := s.repo.ListPending(userID, isStaff)
	if err != nil {
		return nil, err
	}
	if items == nil {
		items = []model.QrisPaymentDTO{}
	}
	return items, nil
}

func (s *QrisService) ConfirmPayment(req model.ConfirmQrisPaymentRequest) (*model.QrisPaymentDTO, error) {
	if req.ID > 0 {
		return s.repo.ConfirmByID(req.ID)
	}
	if req.TotalBayar > 0 {
		return s.repo.ConfirmByTotalBayar(req.TotalBayar)
	}
	return nil, fmt.Errorf("id atau total_bayar wajib diisi")
}

func (s *QrisService) CancelPayment(id int, userID int, role string) error {
	isStaff := role == "admin" || role == "kasir" || role == "pengurus"
	return s.repo.CancelByID(id, userID, isStaff)
}
