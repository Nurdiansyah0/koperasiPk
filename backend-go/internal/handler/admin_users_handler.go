package handler

import (
	"fmt"
	"net/http"
	"strconv"
	"strings"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
)

// GET /admin/anggota
func (h *AdminHandler) GetAnggota(c *gin.Context) {
	data, err := h.adminSvc.GetAnggota()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.AdminAnggotaListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, model.AdminAnggotaListResponse{Success: true, Data: data})
}

// POST /admin/tambah-user
func (h *AdminHandler) TambahUser(c *gin.Context) {
	var req model.TambahUserRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data user tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	if err := h.adminSvc.TambahUser(adminID, &req); err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "User & anggota berhasil ditambahkan"})
}

// POST /admin/update-user
func (h *AdminHandler) UpdateUser(c *gin.Context) {
	var req model.UpdateUserRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data user tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	found, err := h.adminSvc.UpdateUser(adminID, &req)
	if !found {
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: "User tidak ditemukan"})
		return
	}
	if err != nil {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "User berhasil diupdate"})
}

// POST /admin/reset-password-user
func (h *AdminHandler) ResetPasswordUser(c *gin.Context) {
	var req model.ResetPasswordUserRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Format data tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	username, code, err := h.adminSvc.ResetPasswordUser(req.UserID, adminID, req.PasswordBaru)
	if err != nil {
		c.JSON(code, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: fmt.Sprintf("Password user %s berhasil direset", username),
	})
}

// POST /admin/hapus-user
func (h *AdminHandler) HapusUser(c *gin.Context) {
	var req model.HapusUserRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "ID user tidak valid"})
		return
	}
	_, code, err := h.adminSvc.HapusUser(req.UserID)
	if err != nil {
		c.JSON(code, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "User berhasil dihapus"})
}

// GET /admin/anggota/:id/settlement-preview
func (h *AdminHandler) GetSettlementPreview(c *gin.Context) {
	id, err := strconv.Atoi(c.Param("id"))
	if err != nil || id <= 0 {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: "ID anggota tidak valid"})
		return
	}
	data, found, err := h.adminSvc.GetSettlementPreview(id)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	if !found {
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: "Anggota tidak ditemukan"})
		return
	}
	c.JSON(http.StatusOK, gin.H{"success": true, "data": data})
}

// POST /admin/anggota/keluar
func (h *AdminHandler) ProsesAnggotaKeluar(c *gin.Context) {
	var req model.ProsesAnggotaKeluarRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Format data tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	res, code, err := h.adminSvc.ProsesAnggotaKeluar(adminID, &req)
	if err != nil {
		c.JSON(code, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	nama := fmt.Sprintf("Anggota #%d", req.AnggotaID)
	if res.NamaLengkap != nil && *res.NamaLengkap != "" {
		nama = *res.NamaLengkap
	}
	c.JSON(http.StatusOK, gin.H{
		"success": true,
		"message": fmt.Sprintf("Penyelesaian keanggotaan %s berhasil diproses.", nama),
		"data":    res,
	})
}

// GET /admin/anggota/keluar/riwayat
func (h *AdminHandler) GetRiwayatAnggotaKeluar(c *gin.Context) {
	items, err := h.adminSvc.GetRiwayatAnggotaKeluar()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, gin.H{"success": true, "data": items})
}

// GET /admin/jabatan
func (h *AdminHandler) GetDaftarJabatan(c *gin.Context) {
	res, err := h.adminSvc.GetDaftarJabatan()
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.JabatanListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/jabatan/assign
func (h *AdminHandler) AssignJabatan(c *gin.Context) {
	var req model.AssignJabatanRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data jabatan tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	code, err := h.adminSvc.AssignJabatan(adminID, &req)
	if err != nil {
		c.JSON(code, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{
		Success: true,
		Message: fmt.Sprintf("Mandat %s berhasil ditugaskan kepada anggota.", strings.ToUpper(strings.TrimSpace(req.Role))),
	})
}

// POST /admin/jabatan/revoke
func (h *AdminHandler) RevokeJabatan(c *gin.Context) {
	var req model.RevokeJabatanRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.BasicResponse{Success: false, Message: "Data jabatan tidak valid: " + err.Error()})
		return
	}
	code, err := h.adminSvc.RevokeJabatan(&req)
	if err != nil {
		c.JSON(code, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.BasicResponse{Success: true, Message: "Mandat jabatan berhasil dinonaktifkan/dicabut."})
}

// GET /admin/api-keys
func (h *AdminHandler) ListApiKeys(c *gin.Context) {
	scheme := "http"
	if c.Request.TLS != nil || strings.EqualFold(c.GetHeader("X-Forwarded-Proto"), "https") {
		scheme = "https"
	}
	host := c.Request.Host
	if host == "" {
		host = "127.0.0.1:8081"
	}
	gatewayURL := fmt.Sprintf("%s://%s/laravel/api/v1", scheme, host)

	res, err := h.adminSvc.ListApiKeys(gatewayURL)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.ApiKeyListResponse{Success: false})
		return
	}
	c.JSON(http.StatusOK, res)
}

// POST /admin/api-keys
func (h *AdminHandler) CreateApiKey(c *gin.Context) {
	var req model.CreateApiKeyRequest
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.CreateApiKeyResponse{Success: false, Message: "Data API Key tidak valid: " + err.Error()})
		return
	}
	adminID := c.GetInt("user_id")
	item, err := h.adminSvc.CreateApiKey(adminID, &req)
	if err != nil {
		c.JSON(http.StatusBadRequest, model.CreateApiKeyResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusCreated, model.CreateApiKeyResponse{
		Success: true,
		Status:  "CREATED",
		Message: "API Key berhasil dibuat. Simpan API Key ini dengan aman!",
		Data:    item,
	})
}

// PUT /admin/api-keys/:id/toggle
func (h *AdminHandler) ToggleApiKey(c *gin.Context) {
	id, err := strconv.Atoi(c.Param("id"))
	if err != nil || id <= 0 {
		c.JSON(http.StatusBadRequest, model.ToggleApiKeyResponse{Success: false, Message: "ID API Key tidak valid"})
		return
	}
	item, found, err := h.adminSvc.ToggleApiKey(id)
	if !found {
		c.JSON(http.StatusNotFound, model.ToggleApiKeyResponse{Success: false, Message: "API Key tidak ditemukan"})
		return
	}
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.ToggleApiKeyResponse{Success: false, Message: err.Error()})
		return
	}
	c.JSON(http.StatusOK, model.ToggleApiKeyResponse{
		Success: true,
		Status:  "UPDATED",
		Message: "Status API Key berhasil diubah.",
		Data:    item,
	})
}

// DELETE /admin/api-keys/:id
func (h *AdminHandler) DeleteApiKey(c *gin.Context) {
	id, err := strconv.Atoi(c.Param("id"))
	if err != nil || id <= 0 {
		c.JSON(http.StatusBadRequest, model.BasicResponse{Success: false, Message: "ID API Key tidak valid"})
		return
	}
	deleted, err := h.adminSvc.DeleteApiKey(id)
	if err != nil {
		c.JSON(http.StatusInternalServerError, model.BasicResponse{Success: false, Message: err.Error()})
		return
	}
	if !deleted {
		c.JSON(http.StatusNotFound, model.BasicResponse{Success: false, Message: "API Key tidak ditemukan"})
		return
	}
	c.JSON(http.StatusOK, model.DeleteApiKeyResponse{
		Success: true,
		Status:  "DELETED",
		Message: "API Key berhasil dihapus secara permanen.",
	})
}
