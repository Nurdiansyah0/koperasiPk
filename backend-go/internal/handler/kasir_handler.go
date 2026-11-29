package handler

import (
	"encoding/json"
	"fmt"
	"net/http"
	"strconv"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/service"
)

type KasirHandler struct {
	kasirSvc *service.KasirService
}

func NewKasirHandler(kasirSvc *service.KasirService) *KasirHandler {
	return &KasirHandler{kasirSvc: kasirSvc}
}

func (h *KasirHandler) requireKasir() gin.HandlerFunc {
	return func(c *gin.Context) {
		userID := c.GetInt("user_id")
		ok, err := h.kasirSvc.IsKasirUser(userID)
		if err != nil || !ok {
			c.AbortWithStatusJSON(http.StatusForbidden, model.BasicResponse{
				Success: false,
				Message: "Unauthorized: Hanya Petugas Kasir atau Admin yang memiliki izin akses fitur ini.",
			})
			return
		}
		c.Next()
	}
}

// RegisterRoutes mounts all Kasir endpoints onto the protected router group.
func (h *KasirHandler) RegisterRoutes(protected *gin.RouterGroup) {
	kasir := protected.Group("/kasir")
	kasir.Use(h.requireKasir())
	{
		kasir.GET("/dashboard", h.GetDashboard)
		kasir.GET("/transaksi-terbaru", h.GetTransaksiTerbaru)
		kasir.GET("/barang-belanja", h.GetDataBarang)
		kasir.GET("/paket-belanja", h.GetPaketBelanja)
		kasir.GET("/pesanan-anggota", h.GetPesananAnggota)
		kasir.POST("/tolak-pesanan-anggota", h.TolakPesananAnggota)
		kasir.POST("/simpan-transaksi-kasir", h.SimpanTransaksiKasir)
		kasir.POST("/buat-transaksi", h.BuatTransaksi)
		kasir.GET("/all-anggota", h.GetAllAnggota)
		kasir.GET("/cari-profil-anggota", h.CariProfilAnggota)
		kasir.GET("/all-pembayaran-hutang", h.GetAllPembayaranHutang)
		kasir.POST("/approve-pembayaran-hutang", h.ApprovePembayaranHutang)
		kasir.POST("/history-transaksi", h.GetHistoryTransaksi)
		kasir.POST("/setor-admin", h.SetorAdmin)
		kasir.GET("/setoran-history", h.GetRiwayatSetoran)
		kasir.POST("/tarik-tunai", h.TarikTunai)
		kasir.GET("/antrean-tarik-tunai", h.GetAntreanTarikTunai)
		kasir.POST("/proses-tarik-tunai", h.ProsesTarikTunai)
		kasir.GET("/cek-kelayakan-tarik-tunai/:anggota_id", h.CekKelayakanTarikTunai)
		kasir.GET("/riwayat-tarik-tunai", h.GetRiwayatTarikTunaiKasir)
		kasir.GET("/daftar-kasir", h.GetDaftarKasir)
		kasir.GET("/serah-terima-for-me", h.GetSerahTerimaForMe)
		kasir.GET("/serah-terima-draft", h.GetSerahTerimaDraft)
		kasir.GET("/active-shift-info", h.GetActiveShiftInfo)
		kasir.POST("/create-serah-terima", h.CreateSerahTerima)
		kasir.POST("/approve-serah-terima", h.ApproveSerahTerima)
		kasir.POST("/reject-serah-terima", h.RejectSerahTerima)
		kasir.POST("/push-subscribe", h.StorePushSubscription)
		kasir.POST("/push-unsubscribe", h.DeletePushSubscription)
		kasir.GET("/order-stream", h.OrderStream)
		kasir.GET("/latest-pending-orders", h.GetLatestPendingOrders)
		kasir.POST("/test-order-notification", h.TestOrderNotification)
	}
}

// GET /kasir/dashboard
func (h *KasirHandler) GetDashboard(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	data, err := h.kasirSvc.GetDashboard(kasirID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.DashboardKasirDTO]{
		Success: true,
		Message: "Dashboard kasir berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/transaksi-terbaru
func (h *KasirHandler) GetTransaksiTerbaru(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	data, err := h.kasirSvc.GetTransaksiTerbaru(kasirID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.TransaksiTerbaruDTO]{
		Success: true,
		Message: "Transaksi terbaru berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/barang-belanja
func (h *KasirHandler) GetDataBarang(c *gin.Context) {
	data, err := h.kasirSvc.GetDataBarang()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.BarangKasirDTO]{
		Success: true,
		Message: "Katalog barang kasir berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/paket-belanja
func (h *KasirHandler) GetPaketBelanja(c *gin.Context) {
	userID := c.GetInt("user_id")
	pakets, seringDibeli, err := h.kasirSvc.GetPaketBelanja(userID)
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

// GET /kasir/all-anggota
func (h *KasirHandler) GetAllAnggota(c *gin.Context) {
	data, err := h.kasirSvc.GetAllAnggota()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.AnggotaKasirDTO]{
		Success: true,
		Message: "Daftar anggota berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/cari-profil-anggota
func (h *KasirHandler) CariProfilAnggota(c *gin.Context) {
	search := c.Query("search")
	var pAnggotaID *int
	if idStr := c.Query("anggota_id"); idStr != "" {
		if id, err := strconv.Atoi(idStr); err == nil && id > 0 {
			pAnggotaID = &id
		}
	}

	data, err := h.kasirSvc.CariProfilAnggota(search, pAnggotaID)
	if err != nil {
		c.JSON(http.StatusNotFound, model.CariProfilAnggotaResponse{
			Success: false,
			Message: "Anggota tidak ditemukan",
		})
		return
	}

	c.JSON(http.StatusOK, model.CariProfilAnggotaResponse{
		Success: true,
		Message: "Profil anggota ditemukan",
		Profil:  data,
	})
}

// POST /kasir/buat-transaksi
func (h *KasirHandler) BuatTransaksi(c *gin.Context) {
	var req model.BuatTransaksiRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Format data transaksi tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	res, err := h.kasirSvc.BuatTransaksi(kasirID, &req)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, res)
}

// POST /kasir/history-transaksi
func (h *KasirHandler) GetHistoryTransaksi(c *gin.Context) {
	var req model.HistoryTransaksiRequest
	_ = c.ShouldBindJSON(&req)

	kasirID := c.GetInt("user_id")
	paginator, err := h.kasirSvc.GetHistoryTransaksi(kasirID, &req)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.LaravelPaginatorDTO[model.RiwayatTransaksiDTO]]{
		Success: true,
		Message: "Histori transaksi kasir berhasil dimuat",
		Data:    paginator,
	})
}

// POST /kasir/setor-admin
func (h *KasirHandler) SetorAdmin(c *gin.Context) {
	var req model.SetorAdminRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Nominal setoran tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	if err := h.kasirSvc.SetorAdmin(kasirID, req.Nominal); err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Setoran berhasil diajukan",
	})
}

// GET /kasir/setoran-history
func (h *KasirHandler) GetRiwayatSetoran(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	data, err := h.kasirSvc.GetRiwayatSetoran(kasirID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.SetoranKasirDTO]{
		Success: true,
		Message: "Histori setoran berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/daftar-kasir
func (h *KasirHandler) GetDaftarKasir(c *gin.Context) {
	data, err := h.kasirSvc.GetDaftarKasir()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.DaftarKasirDTO]{
		Success: true,
		Message: "Daftar kasir berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/serah-terima-draft
func (h *KasirHandler) GetSerahTerimaDraft(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	data, err := h.kasirSvc.GetSerahTerimaDraft(kasirID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.SerahTerimaDraftDTO]{
		Success: true,
		Message: "Draft serah terima berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/active-shift-info
func (h *KasirHandler) GetActiveShiftInfo(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	data, err := h.kasirSvc.GetActiveShiftInfo(kasirID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.ActiveShiftInfoDTO]{
		Success: true,
		Message: "Informasi shift aktif berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/serah-terima-for-me
func (h *KasirHandler) GetSerahTerimaForMe(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	filterType := c.DefaultQuery("type", "all")
	page, _ := strconv.Atoi(c.DefaultQuery("page", "1"))
	perPage, _ := strconv.Atoi(c.DefaultQuery("per_page", "15"))

	data, err := h.kasirSvc.GetSerahTerimaForMe(kasirID, filterType, page, perPage)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.LaravelPaginatorDTO[model.SerahTerimaDTO]]{
		Success: true,
		Message: "Daftar serah terima berhasil dimuat",
		Data:    data,
	})
}

// POST /kasir/create-serah-terima
func (h *KasirHandler) CreateSerahTerima(c *gin.Context) {
	var req model.CreateSerahTerimaRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Data serah terima tidak valid: " + err.Error(),
		})
		return
	}

	kasirFrom := c.GetInt("user_id")
	data, err := h.kasirSvc.CreateSerahTerima(kasirFrom, &req)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.CreateSerahTerimaDataDTO]{
		Success: true,
		Message: "Serah terima berhasil dibuat",
		Data:    data,
	})
}

// POST /kasir/approve-serah-terima
func (h *KasirHandler) ApproveSerahTerima(c *gin.Context) {
	var req model.ApproveSerahTerimaRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "ID serah terima tidak valid",
		})
		return
	}

	kasirTo := c.GetInt("user_id")
	if err := h.kasirSvc.ApproveSerahTerima(req.SerahID, kasirTo); err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Shift operasional disetujui dan stok fisik berhasil disinkronkan ke sistem",
	})
}

// POST /kasir/reject-serah-terima
func (h *KasirHandler) RejectSerahTerima(c *gin.Context) {
	var req model.RejectSerahTerimaRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Data penolakan tidak valid: " + err.Error(),
		})
		return
	}

	alasan := req.AlasanPenolakan
	if alasan == "" {
		alasan = req.Alasan
	}

	kasirTo := c.GetInt("user_id")
	if err := h.kasirSvc.RejectSerahTerima(req.SerahID, kasirTo, alasan); err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Serah terima shift berhasil ditolak",
	})
}

// GET /kasir/cek-kelayakan-tarik-tunai/:anggota_id
func (h *KasirHandler) CekKelayakanTarikTunai(c *gin.Context) {
	anggotaID, err := strconv.Atoi(c.Param("anggota_id"))
	if err != nil || anggotaID <= 0 {
		c.JSON(http.StatusBadRequest, model.BasicResponse{
			Success: false,
			Message: "ID anggota tidak valid",
		})
		return
	}

	data, err := h.kasirSvc.CekKelayakanTarikTunai(anggotaID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.KasirKelayakanTarikTunaiDTO]{
		Success: true,
		Message: "Kelayakan tarik tunai berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/antrean-tarik-tunai
func (h *KasirHandler) GetAntreanTarikTunai(c *gin.Context) {
	data, err := h.kasirSvc.GetAntreanTarikTunai()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.AntreanTarikTunaiDTO]{
		Success: true,
		Message: "Antrean penarikan tunai berhasil dimuat",
		Data:    data,
	})
}

// POST /kasir/proses-tarik-tunai
func (h *KasirHandler) ProsesTarikTunai(c *gin.Context) {
	var req model.ProsesTarikTunaiRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Data proses tarik tunai tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	msg, receipt, err := h.kasirSvc.ProsesTarikTunai(kasirID, &req)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.TarikTunaiReceiptDTO]{
		Success: true,
		Message: msg,
		Data:    receipt,
	})
}

// POST /kasir/tarik-tunai
func (h *KasirHandler) TarikTunai(c *gin.Context) {
	var req model.TarikTunaiRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Data tarik tunai tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	receipt, err := h.kasirSvc.TarikTunai(kasirID, &req)
	if err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[*model.TarikTunaiReceiptDTO]{
		Success: true,
		Message: "Tarik tunai berhasil diproses.",
		Data:    receipt,
	})
}

// GET /kasir/riwayat-tarik-tunai
func (h *KasirHandler) GetRiwayatTarikTunaiKasir(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	data, err := h.kasirSvc.GetRiwayatTarikTunaiKasir(kasirID)
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.RiwayatTarikTunaiKasirDTO]{
		Success: true,
		Message: "Riwayat tarik tunai kasir berhasil dimuat",
		Data:    data,
	})
}

// GET /kasir/latest-pending-orders
func (h *KasirHandler) GetLatestPendingOrders(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	res, err := h.kasirSvc.GetLatestPendingOrders(kasirID)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.LatestPendingOrdersResponse{
			Success: false,
		})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /kasir/test-order-notification
func (h *KasirHandler) TestOrderNotification(c *gin.Context) {
	order, err := h.kasirSvc.TestOrderNotification()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.TestOrderNotificationResponse{
			Success: false,
			Message: "Gagal membuat simulasi notifikasi: " + err.Error(),
		})
		return
	}

	c.JSON(http.StatusOK, model.TestOrderNotificationResponse{
		Success: true,
		Message: "Test event notifikasi berhasil di-broadcast ke seluruh kasir aktif!",
		Data:    order,
	})
}

// GET /kasir/pesanan-anggota
func (h *KasirHandler) GetPesananAnggota(c *gin.Context) {
	pesanan, err := h.kasirSvc.GetPesananAnggota()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.PesananAnggotaDTO]{
		Success: true,
		Message: "Daftar pesanan anggota berhasil dimuat",
		Data:    pesanan,
	})
}

// POST /kasir/simpan-transaksi-kasir
func (h *KasirHandler) SimpanTransaksiKasir(c *gin.Context) {
	var req model.SimpanTransaksiKasirRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Format data transaksi tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	if err := h.kasirSvc.SimpanTransaksiKasir(kasirID, &req); err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Pesanan berhasil diselesaikan",
	})
}

// POST /kasir/tolak-pesanan-anggota
func (h *KasirHandler) TolakPesananAnggota(c *gin.Context) {
	var req model.TolakPesananRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Format data tolak pesanan tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	if err := h.kasirSvc.TolakPesananAnggota(kasirID, &req); err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: "Pesanan berhasil dibatalkan dan saldo dikembalikan",
	})
}

// GET /kasir/all-pembayaran-hutang
func (h *KasirHandler) GetAllPembayaranHutang(c *gin.Context) {
	list, err := h.kasirSvc.GetAllPembayaranHutang()
	if err != nil {
		respondAppError(c, err, http.StatusInternalServerError)
		return
	}

	c.JSON(http.StatusOK, model.KasirDataResponse[[]model.PembayaranHutangDTO]{
		Success: true,
		Message: "Daftar pembayaran hutang berhasil dimuat",
		Data:    list,
	})
}

// POST /kasir/approve-pembayaran-hutang
func (h *KasirHandler) ApprovePembayaranHutang(c *gin.Context) {
	var req model.ApprovePembayaranHutangRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrorResponse{
			Success: false,
			Message: "Format persetujuan pembayaran hutang tidak valid: " + err.Error(),
		})
		return
	}

	kasirID := c.GetInt("user_id")
	if err := h.kasirSvc.ApprovePembayaranHutang(kasirID, &req); err != nil {
		respondAppError(c, err, http.StatusBadRequest)
		return
	}

	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: fmt.Sprintf("Pembayaran %sd", req.Action),
	})
}

// POST /kasir/push-subscribe
func (h *KasirHandler) StorePushSubscription(c *gin.Context) {
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Subscription saved"})
}

// POST /kasir/push-unsubscribe
func (h *KasirHandler) DeletePushSubscription(c *gin.Context) {
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Subscription removed"})
}

// GET /kasir/order-stream (SSE fallback for web)
func (h *KasirHandler) OrderStream(c *gin.Context) {
	kasirID := c.GetInt("user_id")
	pending, err := h.kasirSvc.GetLatestPendingOrders(kasirID)
	hasActiveShift := err == nil && pending != nil && pending.IsActiveShift

	c.Header("Content-Type", "text/event-stream")
	c.Header("Cache-Control", "no-cache, no-transform")
	c.Header("Connection", "keep-alive")
	c.Header("X-Accel-Buffering", "no")

	connectedPayload, _ := json.Marshal(map[string]interface{}{
		"status":           "CONNECTED",
		"kasir_id":         kasirID,
		"has_active_shift": hasActiveShift,
		"server_time":      time.Now().Format(time.RFC3339),
	})
	_, _ = fmt.Fprintf(c.Writer, "event: connected\ndata: %s\n\n", connectedPayload)
	c.Writer.Flush()

	heartbeatPayload, _ := json.Marshal(map[string]interface{}{
		"timestamp": time.Now().Unix(),
	})
	_, _ = fmt.Fprintf(c.Writer, "event: heartbeat\ndata: %s\n\n", heartbeatPayload)
	c.Writer.Flush()
}
