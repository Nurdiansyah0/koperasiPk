package service

import (
	"errors"
	"strings"

	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/repository"
)

type AdminService struct {
	adminRepo *repository.AdminRepo
}

func NewAdminService(adminRepo *repository.AdminRepo) *AdminService {
	return &AdminService{adminRepo: adminRepo}
}

func (s *AdminService) IsAdmin(userID int) (bool, error) {
	return s.adminRepo.IsAdmin(userID)
}

func (s *AdminService) GetDashboardStats() (*model.AdminDashboardResponse, error) {
	return s.adminRepo.GetDashboardStats()
}

func (s *AdminService) GetBarang() ([]model.AdminBarangDTO, error) {
	return s.adminRepo.GetBarang()
}

func (s *AdminService) TambahBarang(req *model.TambahBarangRequest) error {
	if strings.TrimSpace(req.NamaBarang) == "" {
		return errors.New("Nama barang tidak boleh kosong")
	}
	return s.adminRepo.TambahBarang(req)
}

func (s *AdminService) UpdateBarang(req *model.UpdateBarangRequest) (bool, error) {
	if strings.TrimSpace(req.NamaBarang) == "" {
		return true, errors.New("Nama barang tidak boleh kosong")
	}
	return s.adminRepo.UpdateBarang(req)
}

func (s *AdminService) HapusBarang(barangID int) error {
	return s.adminRepo.HapusBarang(barangID)
}

func (s *AdminService) RestockBarang(adminID int, req *model.RestockBarangRequest) (*model.StokMutationResponse, error) {
	if req.JumlahTambah <= 0 {
		return nil, errors.New("Jumlah restock harus lebih dari 0")
	}
	return s.adminRepo.RestockBarang(adminID, req)
}

func (s *AdminService) BulkRestock(adminID int, req *model.BulkRestockRequest) (*model.BulkRestockResponse, error) {
	if len(req.Items) == 0 {
		return nil, errors.New("Daftar item kulakan tidak boleh kosong")
	}
	return s.adminRepo.BulkRestock(adminID, req)
}

func (s *AdminService) GetRiwayatRestock() (*model.RiwayatRestockResponse, error) {
	return s.adminRepo.GetRiwayatRestock()
}

func (s *AdminService) MutasiStok(req *model.MutasiStokRequest) (*model.StokMutationResponse, error) {
	if req.Jumlah <= 0 {
		return nil, errors.New("Jumlah mutasi harus lebih dari 0")
	}
	return s.adminRepo.MutasiStok(req)
}

func (s *AdminService) AutoRefillDisplay(req *model.AutoRefillRequest) (*model.AutoRefillResponse, error) {
	return s.adminRepo.AutoRefillDisplay(req)
}

func (s *AdminService) WriteOffExpired(req *model.WriteOffExpiredRequest) (*model.StokMutationResponse, error) {
	if req.Jumlah <= 0 {
		return nil, errors.New("Jumlah write-off harus lebih dari 0")
	}
	return s.adminRepo.WriteOffExpired(req)
}

func (s *AdminService) SubmitOpnameMassal(req *model.OpnameMassalRequest) error {
	if req == nil || len(req.Adjustments) == 0 {
		return errors.New("Invalid data")
	}
	return s.adminRepo.SubmitOpnameMassal(req)
}

func (s *AdminService) GetPkmAnalysis(days, leadTimeDays int, search string) (*model.PkmAnalysisResponse, error) {
	return s.adminRepo.GetPkmAnalysis(days, leadTimeDays, search)
}

func (s *AdminService) UpdatePkm(barangID, pkm int) (string, error) {
	if pkm < 1 {
		return "", errors.New("PKM minimal 1")
	}
	return s.adminRepo.UpdatePkm(barangID, pkm)
}

func (s *AdminService) AutoCalculatePkm(days, leadTimeDays int) (int, error) {
	return s.adminRepo.AutoCalculatePkm(days, leadTimeDays)
}

// ─── Users & Jabatan & API Keys ──────────────────────────────────────────────

func (s *AdminService) GetAnggota() ([]model.AdminAnggotaDTO, error) {
	return s.adminRepo.GetAnggota()
}

func (s *AdminService) TambahUser(adminID int, req *model.TambahUserRequest) error {
	if strings.TrimSpace(req.Username) == "" || strings.TrimSpace(req.Password) == "" {
		return errors.New("Username dan password wajib diisi")
	}
	return s.adminRepo.TambahUser(adminID, req)
}

func (s *AdminService) UpdateUser(adminID int, req *model.UpdateUserRequest) (bool, error) {
	return s.adminRepo.UpdateUser(adminID, req)
}

func (s *AdminService) ResetPasswordUser(userID, adminID int, newPassword string) (string, int, error) {
	if userID == adminID {
		return "", 422, errors.New("Gunakan menu Akun Saya untuk mengganti password Anda sendiri")
	}
	if len(newPassword) < 6 {
		return "", 422, errors.New("Password baru minimal 6 karakter")
	}
	username, found, err := s.adminRepo.ResetPasswordUser(userID, newPassword)
	if err != nil {
		return "", 500, err
	}
	if !found {
		return "", 404, errors.New("User tidak ditemukan")
	}
	return username, 200, nil
}

func (s *AdminService) HapusUser(userID int) (bool, int, error) {
	return s.adminRepo.HapusUser(userID)
}

func (s *AdminService) GetSettlementPreview(anggotaID int) (*model.SettlementPreviewDTO, bool, error) {
	return s.adminRepo.GetSettlementPreview(anggotaID)
}

func (s *AdminService) ProsesAnggotaKeluar(adminID int, req *model.ProsesAnggotaKeluarRequest) (*model.SettlementPreviewDTO, int, error) {
	return s.adminRepo.ProsesAnggotaKeluar(adminID, req)
}

func (s *AdminService) GetRiwayatAnggotaKeluar() ([]model.RiwayatAnggotaKeluarDTO, error) {
	return s.adminRepo.GetRiwayatAnggotaKeluar()
}

func (s *AdminService) GetDaftarJabatan() (*model.JabatanListResponse, error) {
	return s.adminRepo.GetDaftarJabatan()
}

func (s *AdminService) AssignJabatan(adminID int, req *model.AssignJabatanRequest) (int, error) {
	return s.adminRepo.AssignJabatan(adminID, req)
}

func (s *AdminService) RevokeJabatan(req *model.RevokeJabatanRequest) (int, error) {
	return s.adminRepo.RevokeJabatan(req)
}

func (s *AdminService) ListApiKeys(gatewayURL string) (*model.ApiKeyListResponse, error) {
	return s.adminRepo.ListApiKeys(gatewayURL)
}

func (s *AdminService) CreateApiKey(adminID int, req *model.CreateApiKeyRequest) (*model.ApiKeyItemDTO, error) {
	if strings.TrimSpace(req.Name) == "" {
		return nil, errors.New("Nama API Key wajib diisi")
	}
	if req.ExpiresInDays != nil && (*req.ExpiresInDays < 1 || *req.ExpiresInDays > 3650) {
		return nil, errors.New("Masa berlaku API Key harus antara 1 sampai 3650 hari")
	}
	return s.adminRepo.CreateApiKey(adminID, req)
}

func (s *AdminService) ToggleApiKey(id int) (*model.ToggleApiKeyDataDTO, bool, error) {
	return s.adminRepo.ToggleApiKey(id)
}

func (s *AdminService) DeleteApiKey(id int) (bool, error) {
	return s.adminRepo.DeleteApiKey(id)
}

func (s *AdminService) ValidateApiKey(rawKey string) (int, []string, error) {
	if strings.TrimSpace(rawKey) == "" {
		return 0, nil, errors.New("Header X-API-KEY wajib disertakan")
	}
	return s.adminRepo.ValidateApiKey(rawKey)
}
