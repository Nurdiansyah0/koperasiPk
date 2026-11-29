package service

import (
	"errors"
	"strings"

	"github.com/koperasipk/backend-go/internal/model"
)

func (s *AdminService) GetSetoranKasir() ([]model.SetoranKasirItemDTO, error) {
	return s.adminRepo.GetSetoranKasir()
}

func (s *AdminService) ApproveSetoranKasir(setoranID, adminID int, action string) (bool, string, error) {
	return s.adminRepo.ApproveSetoranKasir(setoranID, adminID, action)
}

func (s *AdminService) TopupSHU(namaAnggota string, nominal float64) (bool, error) {
	if nominal <= 0 {
		return true, errors.New("Nominal topup harus lebih dari 0")
	}
	return s.adminRepo.TopupSHU(namaAnggota, nominal)
}

func (s *AdminService) GetShuManagement() (*model.ShuManagementDataDTO, error) {
	return s.adminRepo.GetShuManagement()
}

func (s *AdminService) ProsesKonversiShu(adminID int, req *model.ProsesKonversiShuRequest) (string, error) {
	return s.adminRepo.ProsesKonversiShu(adminID, req)
}

func (s *AdminService) GetShuDistribusi(tahun string, limit int) (*model.ShuDistribusiResponse, error) {
	return s.adminRepo.GetShuDistribusi(tahun, limit)
}

func (s *AdminService) GetPengeluaran(tglAwal, tglAkhir, search string) (*model.PengeluaranListResponse, error) {
	return s.adminRepo.GetPengeluaran(tglAwal, tglAkhir, search)
}

func (s *AdminService) TambahPengeluaran(adminID int, req *model.TambahPengeluaranRequest) (*model.PengeluaranDTO, error) {
	if req.Nominal < 1 {
		return nil, errors.New("Nominal pengeluaran minimal 1")
	}
	return s.adminRepo.TambahPengeluaran(adminID, req)
}

func (s *AdminService) UpdatePengeluaran(id int, req *model.TambahPengeluaranRequest) (*model.PengeluaranDTO, bool, error) {
	if req.Nominal < 1 {
		return nil, true, errors.New("Nominal pengeluaran minimal 1")
	}
	return s.adminRepo.UpdatePengeluaran(id, req)
}

func (s *AdminService) HapusPengeluaran(id int) (bool, error) {
	return s.adminRepo.HapusPengeluaran(id)
}

func (s *AdminService) GetCashAdjustments() ([]model.CashAdjustmentDTO, error) {
	return s.adminRepo.GetCashAdjustments()
}

func (s *AdminService) StoreCashAdjustment(adminID int, req *model.CashAdjustmentRequest) (*model.CashAdjustmentDTO, int, error) {
	t := strings.TrimSpace(req.Type)
	if t != "HISTORICAL_INVENTORY_PURCHASE" && t != "CASH_RECONCILIATION" {
		return nil, 422, errors.New("Type harus HISTORICAL_INVENTORY_PURCHASE atau CASH_RECONCILIATION")
	}
	dir := strings.ToUpper(strings.TrimSpace(req.Direction))
	if dir != "IN" && dir != "OUT" {
		return nil, 422, errors.New("Direction harus IN atau OUT")
	}
	src := strings.ToUpper(strings.TrimSpace(req.Source))
	if src != "CASH" && src != "BANK" {
		return nil, 422, errors.New("Source harus CASH atau BANK")
	}
	req.Direction = dir
	req.Source = src

	item, isDup, err := s.adminRepo.StoreCashAdjustment(adminID, req)
	if err != nil {
		if isDup {
			return nil, 422, err
		}
		return nil, 500, err
	}
	return item, 200, nil
}

func (s *AdminService) GetDataKasir() ([]model.KasirDropdownDTO, error) {
	return s.adminRepo.GetDataKasir()
}

func (s *AdminService) GetLaporanSelisihKasir() (*model.LaporanSelisihDataDTO, error) {
	return s.adminRepo.GetLaporanSelisihKasir()
}

func (s *AdminService) GetLaporanTarikTunai() (*model.LaporanTarikTunaiResponse, error) {
	return s.adminRepo.GetLaporanTarikTunai()
}

func (s *AdminService) GetLaporanTransaksi(req *model.LaporanTransaksiRequest) (*model.LaporanTransaksiResponse, error) {
	return s.adminRepo.GetLaporanTransaksi(req)
}
