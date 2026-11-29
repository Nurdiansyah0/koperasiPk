package handler

import (
	"errors"
	"net/http"
	"strconv"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/service"
)

type AnggotaHandler struct {
	anggotaSvc *service.AnggotaService
}

func NewAnggotaHandler(anggotaSvc *service.AnggotaService) *AnggotaHandler {
	return &AnggotaHandler{anggotaSvc: anggotaSvc}
}

// RegisterRoutes mounts all Anggota endpoints onto the protected router group.
func (h *AnggotaHandler) RegisterRoutes(protected *gin.RouterGroup) {
	protected.GET("/barang", h.GetBarang)

	anggota := protected.Group("/anggota")
	{
		anggota.GET("/profil", h.GetProfil)
		anggota.POST("/update-profile", h.UpdateProfile)
		anggota.POST("/change-password", h.ChangePassword)
		anggota.GET("/barang", h.GetBarang)
		anggota.GET("/paket-belanja", h.GetPaketBelanja)
		anggota.POST("/transaksi", h.SimpanTransaksi)
		anggota.GET("/transaksi", h.GetHistoriTransaksi)
		anggota.POST("/bayar-hutang", h.BayarHutang)
		anggota.GET("/bayar-hutang", h.GetHistoriBayarHutang)
		anggota.GET("/cek-kelayakan-tarik-tunai", h.CekKelayakanTarikTunai)
		anggota.POST("/setujui-master-consent-shu", h.SetujuiMasterConsentShu)
		anggota.POST("/ajukan-tarik-tunai", h.AjukanTarikTunai)
		anggota.GET("/riwayat-tarik-tunai", h.GetRiwayatTarikTunai)
		anggota.GET("/histori-shu", h.GetHistoriShu)
		anggota.GET("/kesehatan-keuangan", h.GetKesehatanKeuangan)
	}
}

func respondAppError(c *gin.Context, err error, defaultStatus int) {
	var appErr *model.AppError
	if errors.As(err, &appErr) {
		if len(appErr.Errors) > 0 {
			c.JSON(appErr.StatusCode, model.ValidationErrorResponse{
				Success: false,
				Message: appErr.Message,
				Errors:  appErr.Errors,
			})
			return
		}
		c.JSON(appErr.StatusCode, model.BasicResponse{
			Success: false,
			Message: appErr.Message,
		})
		return
	}
	c.JSON(defaultStatus, model.BasicResponse{
		Success: false,
		Message: err.Error(),
	})
}

// GET /anggota/profil
func (h *AnggotaHandler) GetProfil(c *gin.Context) {
	userID := c.GetInt("user_id")
	profil, err := h.anggotaSvc.GetProfil(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.AnggotaProfilResponse{
		Success: true,
		Message: "Profil anggota berhasil dimuat",
		User:    profil,
	})
}

// POST /anggota/update-profile
func (h *AnggotaHandler) UpdateProfile(c *gin.Context) {
	var req model.UpdateProfileRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Format data profil tidak valid",
			Errors:  map[string][]string{"username": {"Username wajib diisi."}},
		})
		return
	}

	userID := c.GetInt("user_id")
	if err := h.anggotaSvc.UpdateProfile(userID, req.Username); err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Profil berhasil diupdate",
	})
}

// POST /anggota/change-password
func (h *AnggotaHandler) ChangePassword(c *gin.Context) {
	var req model.AnggotaChangePasswordRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Data perubahan password tidak valid",
			Errors:  map[string][]string{"new_password": {"Password saat ini dan password baru wajib diisi."}},
		})
		return
	}

	userID := c.GetInt("user_id")
	if err := h.anggotaSvc.ChangePassword(userID, req.CurrentPassword, req.NewPassword); err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Password berhasil diubah",
	})
}

// GET /anggota/transaksi
func (h *AnggotaHandler) GetHistoriTransaksi(c *gin.Context) {
	userID := c.GetInt("user_id")
	page, _ := strconv.Atoi(c.DefaultQuery("page", "1"))
	perPage, _ := strconv.Atoi(c.DefaultQuery("per_page", "15"))

	paginator, err := h.anggotaSvc.GetHistoriTransaksi(userID, page, perPage)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.HistoriTransaksiResponse{
		Success: true,
		Message: "Histori transaksi berhasil dimuat",
		Data:    paginator,
	})
}

// GET /anggota/barang & GET /barang
func (h *AnggotaHandler) GetBarang(c *gin.Context) {
	barang, err := h.anggotaSvc.GetBarang()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.AnggotaBarangResponse{
		Success: true,
		Message: "Katalog barang berhasil dimuat",
		Data:    barang,
	})
}

// GET /anggota/paket-belanja
func (h *AnggotaHandler) GetPaketBelanja(c *gin.Context) {
	userID := c.GetInt("user_id")
	pakets, seringDibeli, err := h.anggotaSvc.GetPaketBelanja(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.PaketBelanjaResponse{
		Success:      true,
		Message:      "Paket belanja berhasil dimuat",
		Data:         pakets,
		SeringDibeli: seringDibeli,
	})
}

// GET /anggota/cek-kelayakan-tarik-tunai
func (h *AnggotaHandler) CekKelayakanTarikTunai(c *gin.Context) {
	userID := c.GetInt("user_id")
	kelayakan, err := h.anggotaSvc.CekKelayakanTarikTunai(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KelayakanTarikTunaiResponse{
		Success: true,
		Message: "Pengecekan kelayakan penarikan berhasil",
		Data:    kelayakan,
	})
}

// POST /anggota/setujui-master-consent-shu
func (h *AnggotaHandler) SetujuiMasterConsentShu(c *gin.Context) {
	userID := c.GetInt("user_id")
	data, err := h.anggotaSvc.SetujuiMasterConsent(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.MasterConsentResponse{
		Success: true,
		Message: "Persetujuan Sadar Penarikan SHU (Master Consent) berhasil disimpan.",
		Data:    data,
	})
}

// POST /anggota/ajukan-tarik-tunai
func (h *AnggotaHandler) AjukanTarikTunai(c *gin.Context) {
	var req model.AjukanTarikTunaiRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Data pengajuan tidak valid: " + err.Error(),
		})
		return
	}

	userID := c.GetInt("user_id")
	data, err := h.anggotaSvc.AjukanTarikTunai(userID, &req)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.AjukanTarikTunaiResponse{
		Success: true,
		Message: "Tiket penarikan tunai berhasil dibuat! Silakan tunjukkan kode tiket ini ke kasir toko.",
		Data:    data,
	})
}

// GET /anggota/riwayat-tarik-tunai
func (h *AnggotaHandler) GetRiwayatTarikTunai(c *gin.Context) {
	userID := c.GetInt("user_id")
	data, err := h.anggotaSvc.GetRiwayatTarikTunai(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.RiwayatTarikTunaiResponse{
		Success: true,
		Message: "Riwayat penarikan berhasil dimuat",
		Data:    data,
	})
}

// POST /anggota/transaksi
func (h *AnggotaHandler) SimpanTransaksi(c *gin.Context) {
	var req model.SimpanTransaksiRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Format data pemesanan tidak valid: " + err.Error(),
		})
		return
	}

	userID := c.GetInt("user_id")
	res, err := h.anggotaSvc.SimpanTransaksi(userID, req)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, res)
}

// POST /anggota/bayar-hutang
func (h *AnggotaHandler) BayarHutang(c *gin.Context) {
	var req model.BayarHutangRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Nominal pembayaran tidak valid: " + err.Error(),
		})
		return
	}

	userID := c.GetInt("user_id")
	pembayaranID, err := h.anggotaSvc.BayarHutang(userID, req.Jumlah)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BayarHutangResponse{
		Success:      true,
		Message:      "Pengajuan pembayaran hutang berhasil dibuat, silakan bayar ke kasir.",
		PembayaranID: &pembayaranID,
	})
}

// GET /anggota/bayar-hutang
func (h *AnggotaHandler) GetHistoriBayarHutang(c *gin.Context) {
	userID := c.GetInt("user_id")
	data, err := h.anggotaSvc.GetHistoriBayarHutang(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.HistoriBayarHutangResponse{
		Success: true,
		Message: "Riwayat pembayaran hutang berhasil dimuat",
		Data:    data,
	})
}

// GET /anggota/histori-shu
func (h *AnggotaHandler) GetHistoriShu(c *gin.Context) {
	userID := c.GetInt("user_id")
	data, err := h.anggotaSvc.GetHistoriShu(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.HistoriShuResponse{
		Success: true,
		Data:    data,
	})
}

// GET /anggota/kesehatan-keuangan
func (h *AnggotaHandler) GetKesehatanKeuangan(c *gin.Context) {
	userID := c.GetInt("user_id")
	data, err := h.anggotaSvc.GetKesehatanKeuangan(userID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KesehatanKeuanganResponse{
		Success: true,
		Data:    data,
	})
}
