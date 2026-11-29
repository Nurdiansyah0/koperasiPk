package service

import (
	"errors"
	"strings"

	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/repository"
)

type KasirService struct {
	kasirRepo *repository.KasirRepo
}

func NewKasirService(kasirRepo *repository.KasirRepo) *KasirService {
	return &KasirService{kasirRepo: kasirRepo}
}

func (s *KasirService) IsKasirUser(userID int) (bool, error) {
	return s.kasirRepo.IsKasirUser(userID)
}

func (s *KasirService) GetDashboard(kasirID int) (*model.DashboardKasirDTO, error) {
	return s.kasirRepo.GetDashboard(kasirID)
}

func (s *KasirService) GetTransaksiTerbaru(kasirID int) ([]model.TransaksiTerbaruDTO, error) {
	return s.kasirRepo.GetTransaksiTerbaru(kasirID)
}

func (s *KasirService) GetDataBarang() ([]model.BarangKasirDTO, error) {
	return s.kasirRepo.GetDataBarang()
}

func (s *KasirService) GetPaketBelanja(userID int) ([]model.PaketBelanjaDTO, *model.PaketBelanjaDTO, error) {
	return s.kasirRepo.GetPaketBelanja(userID)
}

func (s *KasirService) GetAllAnggota() ([]model.AnggotaKasirDTO, error) {
	return s.kasirRepo.GetAllAnggota()
}

func (s *KasirService) CariProfilAnggota(search string, anggotaID *int) (*model.AnggotaKasirDTO, error) {
	return s.kasirRepo.CariProfilAnggota(search, anggotaID)
}

func (s *KasirService) BuatTransaksi(kasirID int, req *model.BuatTransaksiRequest) (*model.BuatTransaksiResponse, error) {
	if len(req.Items) == 0 {
		return nil, model.NewAppError(400, "Keranjang belanja kasir tidak boleh kosong.")
	}
	return s.kasirRepo.BuatTransaksi(kasirID, req)
}

func (s *KasirService) GetHistoryTransaksi(kasirID int, req *model.HistoryTransaksiRequest) (*model.LaravelPaginatorDTO[model.RiwayatTransaksiDTO], error) {
	return s.kasirRepo.GetHistoryTransaksi(kasirID, req)
}

func (s *KasirService) SetorAdmin(kasirID int, nominal float64) error {
	if nominal < 1 {
		return model.NewValidationError("Nominal setoran minimal Rp 1.", "nominal", "Nominal setoran minimal Rp 1.")
	}
	return s.kasirRepo.SetorAdmin(kasirID, nominal)
}

func (s *KasirService) GetRiwayatSetoran(kasirID int) ([]model.SetoranKasirDTO, error) {
	return s.kasirRepo.GetRiwayatSetoran(kasirID)
}

func (s *KasirService) GetDaftarKasir() ([]model.DaftarKasirDTO, error) {
	return s.kasirRepo.GetDaftarKasir()
}

func (s *KasirService) GetSerahTerimaDraft(kasirID int) (*model.SerahTerimaDraftDTO, error) {
	return s.kasirRepo.GetSerahTerimaDraft(kasirID)
}

func (s *KasirService) GetActiveShiftInfo(kasirID int) (*model.ActiveShiftInfoDTO, error) {
	return s.kasirRepo.GetActiveShiftInfo(kasirID)
}

func (s *KasirService) GetSerahTerimaForMe(kasirID int, filterType string, page, perPage int) (*model.LaravelPaginatorDTO[model.SerahTerimaDTO], error) {
	return s.kasirRepo.GetSerahTerimaForMe(kasirID, filterType, page, perPage)
}

func (s *KasirService) CreateSerahTerima(kasirFrom int, req *model.CreateSerahTerimaRequest) (*model.CreateSerahTerimaDataDTO, error) {
	if kasirFrom == req.KasirTo {
		return nil, model.NewAppError(400, "Tidak bisa serah terima ke diri sendiri")
	}
	return s.kasirRepo.CreateSerahTerima(kasirFrom, req)
}

func (s *KasirService) ApproveSerahTerima(serahID, kasirTo int) error {
	return s.kasirRepo.ApproveSerahTerima(serahID, kasirTo)
}

func (s *KasirService) RejectSerahTerima(serahID, kasirTo int, alasan string) error {
	if strings.TrimSpace(alasan) == "" {
		return model.NewValidationError("Alasan penolakan wajib diisi secara jelas", "alasan", "Alasan penolakan wajib diisi secara jelas")
	}
	return s.kasirRepo.RejectSerahTerima(serahID, kasirTo, strings.TrimSpace(alasan))
}

func (s *KasirService) CekKelayakanTarikTunai(anggotaID int) (*model.KasirKelayakanTarikTunaiDTO, error) {
	return s.kasirRepo.CekKelayakanTarikTunai(anggotaID)
}

func (s *KasirService) GetAntreanTarikTunai() ([]model.AntreanTarikTunaiDTO, error) {
	return s.kasirRepo.GetAntreanTarikTunai()
}

func (s *KasirService) ProsesTarikTunai(kasirID int, req *model.ProsesTarikTunaiRequest) (string, *model.TarikTunaiReceiptDTO, error) {
	if req.TarikID <= 0 {
		return "", nil, model.NewValidationError("ID penarikan tidak valid.", "tarik_id", "ID penarikan wajib diisi.")
	}
	if req.Action != "approve" && req.Action != "reject" {
		return "", nil, model.NewValidationError("Action harus 'approve' atau 'reject'.", "action", "Action harus 'approve' atau 'reject'.")
	}
	return s.kasirRepo.ProsesTarikTunai(kasirID, req)
}

func (s *KasirService) TarikTunai(kasirID int, req *model.TarikTunaiRequest) (*model.TarikTunaiReceiptDTO, error) {
	if req.Nominal < 1000 {
		return nil, model.NewValidationError("Nominal penarikan minimal Rp 1.000.", "nominal", "Nominal penarikan minimal Rp 1.000.")
	}
	if req.AnggotaID <= 0 {
		return nil, model.NewValidationError("Anggota wajib dipilih.", "anggota_id", "Anggota wajib dipilih.")
	}
	if req.SumberDana != "shu" && req.SumberDana != "saldo" {
		return nil, model.NewValidationError("Sumber dana harus 'shu' atau 'saldo'.", "sumber_dana", "Sumber dana harus 'shu' atau 'saldo'.")
	}
	return s.kasirRepo.TarikTunai(kasirID, req)
}

func (s *KasirService) GetRiwayatTarikTunaiKasir(kasirID int) ([]model.RiwayatTarikTunaiKasirDTO, error) {
	return s.kasirRepo.GetRiwayatTarikTunaiKasir(kasirID)
}

func (s *KasirService) GetLatestPendingOrders(kasirID int) (*model.LatestPendingOrdersResponse, error) {
	return s.kasirRepo.GetLatestPendingOrders(kasirID)
}

func (s *KasirService) TestOrderNotification() (*model.LatestOrderDTO, error) {
	return s.kasirRepo.TestOrderNotification()
}

func (s *KasirService) GetPesananAnggota() ([]model.PesananAnggotaDTO, error) {
	return s.kasirRepo.GetPesananAnggota()
}

func (s *KasirService) SimpanTransaksiKasir(kasirID int, req *model.SimpanTransaksiKasirRequest) error {
	var ids []int
	if req.TransaksiID != nil {
		ids = append(ids, *req.TransaksiID)
	}
	for _, t := range req.Transaksi {
		ids = append(ids, t.TransaksiID)
	}
	if len(ids) == 0 {
		return model.NewAppError(400, "Data transaksi kosong")
	}
	return s.kasirRepo.SimpanTransaksiKasir(kasirID, ids)
}

func (s *KasirService) TolakPesananAnggota(kasirID int, req *model.TolakPesananRequest) error {
	var ids []int
	if req.TransaksiID != nil {
		ids = append(ids, *req.TransaksiID)
	}
	ids = append(ids, req.TransaksiIDs...)
	if len(ids) == 0 {
		return model.NewAppError(400, "Tidak ada ID transaksi")
	}
	return s.kasirRepo.TolakPesananAnggota(kasirID, ids, req.Alasan)
}

func (s *KasirService) GetAllPembayaranHutang() ([]model.PembayaranHutangDTO, error) {
	return s.kasirRepo.GetAllPembayaranHutang()
}

func (s *KasirService) ApprovePembayaranHutang(kasirID int, req *model.ApprovePembayaranHutangRequest) error {
	if req.Action != "approve" && req.Action != "reject" {
		return model.NewValidationError("Action harus 'approve' atau 'reject'.", "action", "Action harus 'approve' atau 'reject'.")
	}
	return s.kasirRepo.ApprovePembayaranHutang(kasirID, req.PembayaranID, req.Action, req.MetodePembayaran)
}

var _ = errors.New
