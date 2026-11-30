package handler

import (
	"net/http"
	"strings"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/service"
)

type ExternalGatewayHandler struct {
	adminSvc *service.AdminService
}

func NewExternalGatewayHandler(adminSvc *service.AdminService) *ExternalGatewayHandler {
	return &ExternalGatewayHandler{adminSvc: adminSvc}
}

func (h *ExternalGatewayHandler) RegisterRoutes(base *gin.RouterGroup) {
	v1 := base.Group("/v1")
	v1.Use(h.requireAPIKey())
	{
		v1.GET("/ping", h.Ping)
		v1.GET("/summary", h.Summary)
		v1.GET("/katalog", h.Katalog)
		v1.GET("/anggota", h.Anggota)
		v1.GET("/laporan", h.Laporan)
		v1.GET("/transaksi", h.Transaksi)
		v1.GET("/assets", h.Assets)
		v1.GET("/ui/widget-data", h.WidgetData)
	}
}

func (h *ExternalGatewayHandler) requireAPIKey() gin.HandlerFunc {
	return func(c *gin.Context) {
		rawKey := strings.TrimSpace(c.GetHeader("X-API-KEY"))
		if rawKey == "" {
			rawKey = strings.TrimSpace(c.Query("api_key"))
		}
		keyID, perms, err := h.adminSvc.ValidateApiKey(rawKey)
		if err != nil {
			c.AbortWithStatusJSON(http.StatusUnauthorized, gin.H{
				"success": false,
				"message": err.Error(),
			})
			return
		}
		c.Set("api_key_id", keyID)
		c.Set("api_key_perms", perms)
		c.Next()
	}
}

func (h *ExternalGatewayHandler) Ping(c *gin.Context) {
	c.JSON(http.StatusOK, gin.H{
		"success":   true,
		"status":    "OK",
		"service":   "koperasi-pk-gateway-v1",
		"timestamp": time.Now().Format(time.RFC3339),
	})
}

func (h *ExternalGatewayHandler) Summary(c *gin.Context) {
	stats, err := h.adminSvc.GetDashboardStats()
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"success": false, "message": "Gagal memuat ringkasan finansial"})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"data":    stats,
	})
}

func (h *ExternalGatewayHandler) Katalog(c *gin.Context) {
	items, err := h.adminSvc.GetBarang()
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"success": false, "message": "Gagal memuat katalog barang"})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"total":   len(items),
		"data":    items,
	})
}

func (h *ExternalGatewayHandler) Anggota(c *gin.Context) {
	items, err := h.adminSvc.GetAnggota()
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"success": false, "message": "Gagal memuat daftar anggota"})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"total":   len(items),
		"data":    items,
	})
}

func (h *ExternalGatewayHandler) Laporan(c *gin.Context) {
	data, err := h.adminSvc.GetShuManagement()
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"success": false, "message": "Gagal memuat laporan SHU"})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"data":    data,
	})
}

func (h *ExternalGatewayHandler) Transaksi(c *gin.Context) {
	res, err := h.adminSvc.GetLaporanTransaksi(&model.LaporanTransaksiRequest{
		Page:    1,
		PerPage: model.FlexString("20"),
	})
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"success": false, "message": "Gagal memuat histori transaksi"})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"data":    res.Data,
		"summary": res.Summary,
	})
}

func (h *ExternalGatewayHandler) Assets(c *gin.Context) {
	scheme := "http"
	if c.Request.TLS != nil || c.GetHeader("X-Forwarded-Proto") == "https" {
		scheme = "https"
	}
	baseURL := scheme + "://" + c.Request.Host
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"data": gin.H{
			"name":     "Koperasi PK",
			"base_url": baseURL,
			"logo_url": baseURL + "/assets/logo.png",
		},
	})
}

func (h *ExternalGatewayHandler) WidgetData(c *gin.Context) {
	stats, err := h.adminSvc.GetDashboardStats()
	if err != nil {
		c.JSON(http.StatusInternalServerError, gin.H{"success": false, "message": "Gagal memuat widget data"})
		return
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"data": gin.H{
			"total_anggota":              stats.TotalAnggota,
			"total_aset_barang":          stats.TotalAsetBarang,
			"total_saldo_anggota":        stats.TotalSaldoAnggota,
			"total_shu_tersedia":         stats.TotalShuTersedia,
			"total_pendapatan_hari_ini":  stats.TotalPendapatanHariIni,
			"total_transaksi_hari_ini":   stats.TotalTransaksiHariIni,
			"updated_at":                 time.Now().Format(time.RFC3339),
		},
	})
}
