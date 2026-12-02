package handler

import (
	"errors"
	"fmt"
	"io"
	"net/http"
	"strconv"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/service"
)

type AdminHandler struct {
	adminSvc *service.AdminService
}

func NewAdminHandler(adminSvc *service.AdminService) *AdminHandler {
	return &AdminHandler{adminSvc: adminSvc}
}

// RequireAdminMiddleware verifies that the authenticated user is an admin (either primary role or active jabatan).
func (h *AdminHandler) RequireAdminMiddleware() gin.HandlerFunc {
	return func(c *gin.Context) {
		userID := c.GetInt("user_id")
		ok, err := h.adminSvc.IsAdmin(userID)
		if err != nil || !ok {
			c.AbortWithStatusJSON(http.StatusForbidden, model.BasicResponse{
				Success: false,
				Message: "Unauthorized: Hanya Admin yang memiliki izin akses fitur ini.",
			})
			return
		}
		c.Next()
	}
}

// RegisterRoutes mounts all Admin domain routes under protected/admin.
func (h *AdminHandler) RegisterRoutes(protected *gin.RouterGroup) {
	admin := protected.Group("/admin")
	admin.Use(h.RequireAdminMiddleware())
	{
		// Dashboard & Monitoring
		admin.GET("/dashboard-stats", h.GetDashboardStats)
		admin.GET("/monitor-barang", h.GetMonitorBarang)

		// Inventory, Restock, Opname, PKM
		admin.GET("/barang", h.GetBarang)
		admin.POST("/tambah-barang", h.TambahBarang)
		admin.POST("/update-barang", h.UpdateBarang)
		admin.POST("/hapus-barang", h.HapusBarang)
		admin.POST("/restock-barang", h.RestockBarang)
		admin.POST("/barang/restock", h.RestockBarang)
		admin.POST("/bulk-restock", h.BulkRestock)
		admin.GET("/riwayat-restock", h.GetRiwayatRestock)
		admin.GET("/barang/restock", h.GetRiwayatRestock)
		admin.POST("/mutasi-stok", h.MutasiStok)
		admin.POST("/auto-refill-display", h.AutoRefillDisplay)
		admin.POST("/write-off-expired", h.WriteOffExpired)
		admin.GET("/opname", h.GetOpname)
		admin.POST("/opname", h.SubmitOpnameMassal)
		admin.GET("/pkm-analysis", h.GetPkmAnalysis)
		admin.POST("/update-pkm", h.UpdatePkm)
		admin.POST("/auto-calculate-pkm", h.AutoCalculatePkm)

		// Users & Jabatan
		admin.GET("/anggota", h.GetAnggota)
		admin.GET("/anggota/keluar/riwayat", h.GetRiwayatAnggotaKeluar)
		admin.GET("/anggota/:id/settlement-preview", h.GetSettlementPreview)
		admin.POST("/anggota/keluar", h.ProsesAnggotaKeluar)
		admin.POST("/tambah-user", h.TambahUser)
		admin.POST("/update-user", h.UpdateUser)
		admin.POST("/reset-password-user", h.ResetPasswordUser)
		admin.POST("/hapus-user", h.HapusUser)
		admin.GET("/jabatan", h.GetDaftarJabatan)
		admin.POST("/jabatan/assign", h.AssignJabatan)
		admin.POST("/jabatan/revoke", h.RevokeJabatan)

		// Setoran, SHU, Reports, Expenses, Cash Adjustments
		admin.GET("/setoran-kasir", h.GetSetoranKasir)
		admin.POST("/approve-setoran-kasir", h.ApproveSetoranKasir)
		admin.POST("/topup-shu", h.TopupSHU)
		admin.GET("/shu-management", h.GetShuManagement)
		admin.POST("/konversi-shu", h.ProsesKonversiShu)
		admin.GET("/shu-distribusi", h.GetShuDistribusi)
		admin.POST("/laporan-transaksi", h.GetLaporanTransaksi)
		admin.GET("/pengeluaran", h.GetPengeluaran)
		admin.POST("/pengeluaran", h.TambahPengeluaran)
		admin.PUT("/pengeluaran/:id", h.UpdatePengeluaran)
		admin.DELETE("/pengeluaran/:id", h.HapusPengeluaran)
		admin.GET("/cash-adjustments", h.GetCashAdjustments)
		admin.POST("/cash-adjustments", h.StoreCashAdjustment)
		admin.GET("/data-kasir", h.GetDataKasir)
		admin.GET("/laporan-selisih-kasir", h.GetLaporanSelisihKasir)
		admin.GET("/laporan-tarik-tunai", h.GetLaporanTarikTunai)

		// API Keys
		admin.GET("/api-keys", h.ListApiKeys)
		admin.POST("/api-keys", h.CreateApiKey)
		admin.PUT("/api-keys/:id/toggle", h.ToggleApiKey)
		admin.DELETE("/api-keys/:id", h.DeleteApiKey)
	}
}

// GET /admin/dashboard-stats
func (h *AdminHandler) GetDashboardStats(c *gin.Context) {
	stats, err := h.adminSvc.GetDashboardStats()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, stats)
}

// GET /admin/monitor-barang
func (h *AdminHandler) GetMonitorBarang(c *gin.Context) {
	c.JSON(http.StatusOK, gin.H{"success": true, "data": []interface{}{}})
}

// GET /admin/barang
func (h *AdminHandler) GetBarang(c *gin.Context) {
	data, err := h.adminSvc.GetBarang()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.AdminBarangListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.AdminBarangListResponse{Success: true, Data: data})
}

// GET /admin/opname
func (h *AdminHandler) GetOpname(c *gin.Context) {
	h.GetBarang(c)
}

// POST /admin/tambah-barang
func (h *AdminHandler) TambahBarang(c *gin.Context) {
	var req model.TambahBarangRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data barang tidak valid: " + err.Error()})
		return
	}
	if err := h.adminSvc.TambahBarang(&req); err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Barang berhasil ditambah dengan alokasi Toko & Gudang"})
}

// POST /admin/update-barang
func (h *AdminHandler) UpdateBarang(c *gin.Context) {
	var req model.UpdateBarangRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data barang tidak valid: " + err.Error()})
		return
	}
	found, err := h.adminSvc.UpdateBarang(&req)
	if !found {
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: "Barang tidak ditemukan"})
		return
	}
	if err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Barang berhasil diupdate"})
}

// POST /admin/hapus-barang
func (h *AdminHandler) HapusBarang(c *gin.Context) {
	var req model.HapusBarangRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: "ID barang tidak valid"})
		return
	}
	if err := h.adminSvc.HapusBarang(req.BarangID); err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Barang berhasil dihapus"})
}

// POST /admin/restock-barang & POST /admin/barang/restock
func (h *AdminHandler) RestockBarang(c *gin.Context) {
	var req model.RestockBarangRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.StokMutationResponse{Success: false, Message: "Data restock tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	res, err := h.adminSvc.RestockBarang(adminID, &req)
	if err != nil {
		c.JSON(http.StatusBadRequest, model.StokMutationResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/bulk-restock
func (h *AdminHandler) BulkRestock(c *gin.Context) {
	var req model.BulkRestockRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BulkRestockResponse{Success: false, Message: "Data bulk restock tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	res, err := h.adminSvc.BulkRestock(adminID, &req)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BulkRestockResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, res)
}

// GET /admin/riwayat-restock & GET /admin/barang/restock
func (h *AdminHandler) GetRiwayatRestock(c *gin.Context) {
	res, err := h.adminSvc.GetRiwayatRestock()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.RiwayatRestockResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/mutasi-stok
func (h *AdminHandler) MutasiStok(c *gin.Context) {
	var req model.MutasiStokRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.StokMutationResponse{Success: false, Message: "Data mutasi tidak valid: " + err.Error()})
		return
	}
	res, err := h.adminSvc.MutasiStok(&req)
	if err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.StokMutationResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/auto-refill-display
func (h *AdminHandler) AutoRefillDisplay(c *gin.Context) {
	var req model.AutoRefillRequest
	if err := c.ShouldBindJSON(&req); err != nil && !errors.Is(err, io.EOF) {
		c.JSON(http.StatusUnprocessableEntity, model.AutoRefillResponse{Success: false, Message: "Format request tidak valid"})
		return
	}
	res, err := h.adminSvc.AutoRefillDisplay(&req)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.AutoRefillResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/write-off-expired
func (h *AdminHandler) WriteOffExpired(c *gin.Context) {
	var req model.WriteOffExpiredRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.StokMutationResponse{Success: false, Message: "Data write-off tidak valid: " + err.Error()})
		return
	}
	res, err := h.adminSvc.WriteOffExpired(&req)
	if err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.StokMutationResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/opname
func (h *AdminHandler) SubmitOpnameMassal(c *gin.Context) {
	var req model.OpnameMassalRequest
	if err := c.ShouldBindJSON(&req); err != nil || len(req.Adjustments) == 0 {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: "Invalid data"})
		return
	}
	if err := h.adminSvc.SubmitOpnameMassal(&req); err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Stok berhasil disesuaikan"})
}

// GET /admin/pkm-analysis
func (h *AdminHandler) GetPkmAnalysis(c *gin.Context) {
	days, _ := strconv.Atoi(c.DefaultQuery("days", "30"))
	leadTimeDays, _ := strconv.Atoi(c.DefaultQuery("lead_time_days", "4"))
	search := c.Query("search")

	res, err := h.adminSvc.GetPkmAnalysis(days, leadTimeDays, search)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.PkmAnalysisResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/update-pkm
func (h *AdminHandler) UpdatePkm(c *gin.Context) {
	var req model.UpdatePkmRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data PKM tidak valid"})
		return
	}
	msg, err := h.adminSvc.UpdatePkm(req.BarangID, req.Pkm)
	if err != nil {
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: msg})
}

// POST /admin/auto-calculate-pkm
func (h *AdminHandler) AutoCalculatePkm(c *gin.Context) {
	req := model.AutoCalculatePkmRequest{Days: 30, LeadTimeDays: 4}
	if err := c.ShouldBindJSON(&req); err != nil && !errors.Is(err, io.EOF) {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Format data tidak valid"})
		return
	}
	if req.Days <= 0 {
		req.Days = 30
	}
	if req.LeadTimeDays <= 0 {
		req.LeadTimeDays = 4
	}
	count, err := h.adminSvc.AutoCalculatePkm(req.Days, req.LeadTimeDays)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: fmt.Sprintf("Berhasil mengkalkulasi dan menerapkan PKM %d hari untuk %d produk berdasarkan data penjualan %d hari terakhir.", req.LeadTimeDays, count, req.Days),
	})
}
