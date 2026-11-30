package handler

import (
	"net/http"
	"strconv"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/service"
)

type QrisHandler struct {
	svc *service.QrisService
}

func NewQrisHandler(svc *service.QrisService) *QrisHandler {
	return &QrisHandler{svc: svc}
}

func (h *QrisHandler) RegisterRoutes(rg *gin.RouterGroup) {
	g := rg.Group("/qris")
	g.POST("/create", h.Create)
	g.GET("/pending", h.ListPending)
	g.POST("/confirm", h.Confirm)
	g.POST("/cancel/:id", h.Cancel)
}

func (h *QrisHandler) Create(c *gin.Context) {
	var req model.CreateQrisPaymentRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, model.ErrResponse("Nominal pokok wajib lebih dari 0"))
		return
	}
	userID, _ := c.Get("user_id")
	username, _ := c.Get("username")
	uid, _ := userID.(int)
	uname, _ := username.(string)

	item, err := h.svc.CreatePayment(uid, uname, req)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.ErrResponse(err.Error()))
		return
	}
	c.JSON(http.StatusOK, gin.H{"success": true, "data": item})
}

func (h *QrisHandler) ListPending(c *gin.Context) {
	userID, _ := c.Get("user_id")
	role, _ := c.Get("role")
	uid, _ := userID.(int)
	r, _ := role.(string)

	items, err := h.svc.ListPending(uid, r)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.ErrResponse(err.Error()))
		return
	}
	c.JSON(http.StatusOK, gin.H{"success": true, "data": items})
}

func (h *QrisHandler) Confirm(c *gin.Context) {
	role, _ := c.Get("role")
	r, _ := role.(string)
	if r != "admin" && r != "kasir" && r != "pengurus" {
		c.JSON(http.StatusForbidden, model.ErrResponse("Hanya admin atau kasir yang dapat mengkonfirmasi pembayaran QRIS"))
		return
	}
	var req model.ConfirmQrisPaymentRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusBadRequest, model.ErrResponse("Payload konfirmasi tidak valid"))
		return
	}
	item, err := h.svc.ConfirmPayment(req)
	if err != nil {
		c.JSON(http.StatusNotFound, model.ErrResponse("Transaksi QRIS pending tidak ditemukan"))
		return
	}
	c.JSON(http.StatusOK, gin.H{"success": true, "message": "Pembayaran QRIS berhasil dikonfirmasi", "data": item})
}

func (h *QrisHandler) Cancel(c *gin.Context) {
	id, err := strconv.Atoi(c.Param("id"))
	if err != nil || id <= 0 {
		c.JSON(http.StatusBadRequest, model.ErrResponse("ID transaksi tidak valid"))
		return
	}
	userID, _ := c.Get("user_id")
	role, _ := c.Get("role")
	uid, _ := userID.(int)
	r, _ := role.(string)

	if err := h.svc.CancelPayment(id, uid, r); err != nil {
		c.JSON(http.StatusNotFound, model.ErrResponse(err.Error()))
		return
	}
	c.JSON(http.StatusOK, gin.H{"success": true, "message": "Transaksi QRIS dibatalkan"})
}
