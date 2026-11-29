package handler

import (
	"errors"
	"io"
	"net/http"
	"strconv"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
)

// GET /admin/setoran-kasir
func (h *AdminHandler) GetSetoranKasir(c *gin.Context) {
	data, err := h.adminSvc.GetSetoranKasir()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.SetoranKasirListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.SetoranKasirListResponse{Success: true, Data: data})
}

// POST /admin/approve-setoran-kasir
func (h *AdminHandler) ApproveSetoranKasir(c *gin.Context) {
	var req model.ApproveSetoranRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: "ID setoran tidak valid"})
		return
	}

	adminID := c.GetInt("user_id")
	found, msg, err := h.adminSvc.ApproveSetoranKasir(req.SetoranID, adminID, req.Action)
	if !found {
		errMsg := "Setoran tidak ditemukan"
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: errMsg, Error: &errMsg})
		return
	}
	if err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: msg})
}

// POST /admin/topup-shu
func (h *AdminHandler) TopupSHU(c *gin.Context) {
	var req model.TopupShuRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data topup SHU tidak valid: " + err.Error()})
		return
	}
	found, err := h.adminSvc.TopupSHU(req.NamaAnggota, req.Nominal)
	if !found {
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: "Anggota tidak ditemukan"})
		return
	}
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: "Gagal topup SHU: " + err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "SHU berhasil ditopup"})
}

// GET /admin/shu-management
func (h *AdminHandler) GetShuManagement(c *gin.Context) {
	data, err := h.adminSvc.GetShuManagement()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.ShuManagementResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.ShuManagementResponse{Success: true, Data: data})
}

// POST /admin/konversi-shu
func (h *AdminHandler) ProsesKonversiShu(c *gin.Context) {
	var req model.ProsesKonversiShuRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data konversi SHU tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	msg, err := h.adminSvc.ProsesKonversiShu(adminID, &req)
	if err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: msg})
}

// GET /admin/shu-distribusi
func (h *AdminHandler) GetShuDistribusi(c *gin.Context) {
	tahun := c.Query("tahun")
	limit, _ := strconv.Atoi(c.DefaultQuery("limit", "100"))
	res, err := h.adminSvc.GetShuDistribusi(tahun, limit)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.ShuDistribusiResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/laporan-transaksi
func (h *AdminHandler) GetLaporanTransaksi(c *gin.Context) {
	var req model.LaporanTransaksiRequest
	if err := c.ShouldBindJSON(&req); err != nil && !errors.Is(err, io.EOF) {
		c.JSON(http.StatusBadRequest, model.LaporanTransaksiResponse{Success: false})
		return
	}
	res, err := h.adminSvc.GetLaporanTransaksi(&req)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.LaporanTransaksiResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// GET /admin/pengeluaran
func (h *AdminHandler) GetPengeluaran(c *gin.Context) {
	res, err := h.adminSvc.GetPengeluaran(
		c.Query("tanggal_awal"),
		c.Query("tanggal_akhir"),
		c.Query("search"),
	)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.PengeluaranListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/pengeluaran
func (h *AdminHandler) TambahPengeluaran(c *gin.Context) {
	var req model.TambahPengeluaranRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.TambahPengeluaranResponse{Success: false, Message: "Data pengeluaran tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	item, err := h.adminSvc.TambahPengeluaran(adminID, &req)
	if err != nil {
		c.JSON(http.StatusBadRequest, model.TambahPengeluaranResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.TambahPengeluaranResponse{
		Success: true,
		Message: "Pengeluaran kas berhasil dicatat",
		Data:    item,
	})
}

// PUT /admin/pengeluaran/:id
func (h *AdminHandler) UpdatePengeluaran(c *gin.Context) {
	id, err := strconv.Atoi(c.Param("id"))
	if err != nil || id <= 0 {
		c.JSON(http.StatusBadRequest, model.TambahPengeluaranResponse{Success: false, Message: "ID pengeluaran tidak valid"})
		return
	}
	var req model.TambahPengeluaranRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.TambahPengeluaranResponse{Success: false, Message: "Data pengeluaran tidak valid: " + err.Error()})
		return
	}
	item, found, err := h.adminSvc.UpdatePengeluaran(id, &req)
	if !found {
		c.JSON(http.StatusNotFound, model.TambahPengeluaranResponse{Success: false, Message: "Data pengeluaran tidak ditemukan"})
		return
	}
	if err != nil {
		c.JSON(http.StatusBadRequest, model.TambahPengeluaranResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.TambahPengeluaranResponse{
		Success: true,
		Message: "Pengeluaran kas berhasil diperbarui",
		Data:    item,
	})
}

// DELETE /admin/pengeluaran/:id
func (h *AdminHandler) HapusPengeluaran(c *gin.Context) {
	id, err := strconv.Atoi(c.Param("id"))
	if err != nil || id <= 0 {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: "ID pengeluaran tidak valid"})
		return
	}
	deleted, err := h.adminSvc.HapusPengeluaran(id)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	if !deleted {
		errMsg := "Data pengeluaran tidak ditemukan"
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: errMsg, Error: &errMsg})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Catatan pengeluaran berhasil dihapus"})
}

// GET /admin/cash-adjustments
func (h *AdminHandler) GetCashAdjustments(c *gin.Context) {
	data, err := h.adminSvc.GetCashAdjustments()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.CashAdjustmentListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.CashAdjustmentListResponse{Success: true, Data: data})
}

// POST /admin/cash-adjustments
func (h *AdminHandler) StoreCashAdjustment(c *gin.Context) {
	var req model.CashAdjustmentRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.CashAdjustmentResponse{Success: false, Message: "Data penyesuaian kas tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	item, code, err := h.adminSvc.StoreCashAdjustment(adminID, &req)
	if err != nil {
		c.JSON(code, model.CashAdjustmentResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.CashAdjustmentResponse{
		Success: true,
		Message: "Penyesuaian kas historis berhasil disimpan dan disetujui.",
		Data:    item,
	})
}

// GET /admin/data-kasir
func (h *AdminHandler) GetDataKasir(c *gin.Context) {
	data, err := h.adminSvc.GetDataKasir()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.DataKasirResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.DataKasirResponse{Success: true, Data: data})
}

// GET /admin/laporan-selisih-kasir
func (h *AdminHandler) GetLaporanSelisihKasir(c *gin.Context) {
	data, err := h.adminSvc.GetLaporanSelisihKasir()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.LaporanSelisihKasirResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.LaporanSelisihKasirResponse{Success: true, Data: data})
}

// GET /admin/laporan-tarik-tunai
func (h *AdminHandler) GetLaporanTarikTunai(c *gin.Context) {
	res, err := h.adminSvc.GetLaporanTarikTunai()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.LaporanTarikTunaiResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}
