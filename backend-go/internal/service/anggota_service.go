package service

import (
	"errors"
	"strings"

	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/repository"
)

type AnggotaService struct {
	anggotaRepo *repository.AnggotaRepo
}

func NewAnggotaService(anggotaRepo *repository.AnggotaRepo) *AnggotaService {
	return &AnggotaService{anggotaRepo: anggotaRepo}
}

func (s *AnggotaService) GetProfil(userID int) (*model.ProfilAnggotaDTO, error) {
	return s.anggotaRepo.GetProfil(userID)
}

func (s *AnggotaService) UpdateProfile(userID int, username string) error {
	return s.anggotaRepo.UpdateProfile(userID, username)
}

func (s *AnggotaService) ChangePassword(userID int, currentPassword, newPassword string) error {
	if strings.TrimSpace(currentPassword) == "" {
		return model.NewValidationError("Password saat ini wajib diisi.", "current_password", "Password saat ini wajib diisi.")
	}
	if len(newPassword) < 6 {
		return model.NewValidationError("Password baru minimal 6 karakter.", "new_password", "Password baru minimal 6 karakter.")
	}
	return s.anggotaRepo.ChangePassword(userID, currentPassword, newPassword)
}

func (s *AnggotaService) GetHistoriTransaksi(userID, page, perPage int) (*model.TransaksiPaginatorDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.GetHistoriTransaksi(anggota.AnggotaID, page, perPage)
}

func (s *AnggotaService) GetBarang() ([]model.BarangAnggotaDTO, error) {
	return s.anggotaRepo.GetBarang()
}

func (s *AnggotaService) GetPaketBelanja(userID int) ([]model.PaketBelanjaDTO, *model.PaketBelanjaDTO, error) {
	var anggotaID *int
	if anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID); err == nil && anggota != nil {
		id := anggota.AnggotaID
		anggotaID = &id
	}
	return s.anggotaRepo.GetPaketBelanja(anggotaID)
}

func (s *AnggotaService) CekKelayakanTarikTunai(userID int) (*model.KelayakanTarikTunaiDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.CekKelayakanTarikTunai(anggota.AnggotaID)
}

func (s *AnggotaService) SetujuiMasterConsent(userID int) (*model.MasterConsentDataDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	ts, err := s.anggotaRepo.SetujuiMasterConsent(anggota.AnggotaID)
	if err != nil {
		return nil, err
	}
	return &model.MasterConsentDataDTO{
		HasMasterConsent:       true,
		PersetujuanShuMasterAt: &ts,
	}, nil
}

func (s *AnggotaService) AjukanTarikTunai(userID int, req *model.AjukanTarikTunaiRequest) (*model.AjukanTarikDataDTO, error) {
	if req.Nominal < 1000 {
		return nil, model.NewValidationError("Nominal penarikan minimal Rp 1.000.", "nominal", "Nominal penarikan minimal Rp 1.000.")
	}
	if req.SumberDana != "shu" && req.SumberDana != "saldo" {
		return nil, model.NewValidationError("Sumber dana harus 'shu' atau 'saldo'.", "sumber_dana", "Sumber dana harus 'shu' atau 'saldo'.")
	}
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.AjukanTarikTunai(anggota.AnggotaID, req)
}

func (s *AnggotaService) GetRiwayatTarikTunai(userID int) ([]model.TarikTunaiItemDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.GetRiwayatTarikTunai(anggota.AnggotaID)
}

func (s *AnggotaService) SimpanTransaksi(userID int, req model.SimpanTransaksiRequest) (*model.SimpanTransaksiResponse, error) {
	if len(req.Items) == 0 {
		return nil, model.NewValidationError("Keranjang belanja tidak boleh kosong.", "items", "Keranjang belanja tidak boleh kosong.")
	}
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.SimpanTransaksi(anggota.AnggotaID, req)
}

func (s *AnggotaService) BayarHutang(userID int, jumlah float64) (int, error) {
	if jumlah < 1 {
		return 0, model.NewValidationError("Nominal pembayaran hutang minimal Rp 1.", "jumlah", "Nominal pembayaran hutang minimal Rp 1.")
	}
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return 0, err
	}
	return s.anggotaRepo.BayarHutang(anggota.AnggotaID, jumlah)
}

func (s *AnggotaService) GetHistoriBayarHutang(userID int) ([]model.HistoriBayarHutangDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.GetHistoriBayarHutang(anggota.AnggotaID)
}

func (s *AnggotaService) GetHistoriShu(userID int) (*model.HistoriShuDataDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.GetHistoriShu(anggota.AnggotaID, anggota.Shu)
}

func (s *AnggotaService) GetKesehatanKeuangan(userID int) (*model.KesehatanKeuanganDTO, error) {
	anggota, _, err := s.anggotaRepo.GetAnggotaByUserID(userID)
	if err != nil {
		return nil, err
	}
	return s.anggotaRepo.GetKesehatanKeuangan(anggota)
}

// Keep unused errors import guard clean
var _ = errors.New
