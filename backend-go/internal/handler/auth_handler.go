package handler

import (
	"errors"
	"net/http"
	"strings"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/go-playground/validator/v10"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/service"
)

type AuthHandler struct {
	authSvc *service.AuthService
}

func NewAuthHandler(authSvc *service.AuthService) *AuthHandler {
	return &AuthHandler{authSvc: authSvc}
}

// GET /ping
func (h *AuthHandler) Ping(c *gin.Context) {
	c.JSON(http.StatusOK, gin.H{
		"status":    "ONLINE",
		"app":       "Koperasi PK Batam API",
		"timestamp": time.Now().Format(time.RFC3339),
	})
}

// POST /login
func (h *AuthHandler) Login(c *gin.Context) {
	var req struct {
		Username string `json:"username" binding:"required"`
		Password string `json:"password" binding:"required"`
	}
	if err := c.ShouldBindJSON(&req); err != nil {
		errMsg := "Username dan password wajib diisi"
		errs := extractValidationErrors(err, map[string]string{
			"Username": "username",
			"Password": "password",
		})
		c.JSON(http.StatusUnprocessableEntity, model.LoginResponse{
			Success: false,
			Message: errMsg,
			Error:   &errMsg,
			Errors:  errs,
		})
		return
	}

	token, user, err := h.authSvc.Login(req.Username, req.Password)
	if err != nil {
		errMsg := err.Error()
		c.JSON(http.StatusUnauthorized, model.LoginResponse{
			Success: false,
			Message: errMsg,
			Error:   &errMsg,
		})
		return
	}

	c.JSON(http.StatusOK, model.LoginResponse{
		Success: true,
		Message: "Login berhasil",
		Token:   token,
		User:    user,
	})
}

// GET /me
func (h *AuthHandler) Me(c *gin.Context) {
	userID := c.GetInt("user_id")
	user, err := h.authSvc.Me(userID)
	if err != nil {
		status := http.StatusInternalServerError
		if errors.Is(err, service.ErrUserNotFound) {
			status = http.StatusUnauthorized
		}
		c.JSON(status, model.MeResponse{
			Success: false,
			Message: err.Error(),
		})
		return
	}
	c.JSON(http.StatusOK, model.MeResponse{
		Success: true,
		Message: "OK",
		User:    user,
	})
}

// POST /logout
func (h *AuthHandler) Logout(c *gin.Context) {
	// JWT stateless — client side drop token
	c.JSON(http.StatusOK, model.OkResponse("Logged out successfully"))
}

// POST /change-password
func (h *AuthHandler) ChangePassword(c *gin.Context) {
	var req struct {
		CurrentPassword string `json:"current_password" binding:"required"`
		NewPassword     string `json:"new_password" binding:"required,min=6"`
	}
	if err := c.ShouldBindJSON(&req); err != nil {
		errs := extractValidationErrors(err, map[string]string{
			"CurrentPassword": "current_password",
			"NewPassword":     "new_password",
		})
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrResponse("Data tidak valid", errs))
		return
	}

	userID := c.GetInt("user_id")
	if err := h.authSvc.ChangePassword(userID, req.CurrentPassword, req.NewPassword); err != nil {
		status := http.StatusBadRequest
		if errors.Is(err, service.ErrUserNotFound) {
			status = http.StatusUnauthorized
		}
		c.JSON(status, model.ErrResponse(err.Error()))
		return
	}

	c.JSON(http.StatusOK, model.OkResponse("Password berhasil diubah"))
}

// POST /me/update-contact
func (h *AuthHandler) UpdateContact(c *gin.Context) {
	var req struct {
		Email      string  `json:"email"`
		NoWhatsapp string  `json:"no_whatsapp"`
		FotoProfil *string `json:"foto_profil"`
	}
	if err := c.ShouldBindJSON(&req); err != nil {
		c.JSON(http.StatusUnprocessableEntity, model.ErrResponse("Format data tidak valid"))
		return
	}

	userID := c.GetInt("user_id")
	user, err := h.authSvc.UpdateContactAndPhoto(userID, req.Email, req.NoWhatsapp, req.FotoProfil)
	if err != nil {
		status := http.StatusBadRequest
		if errors.Is(err, service.ErrUserNotFound) {
			status = http.StatusUnauthorized
		}
		c.JSON(status, model.ErrResponse(err.Error()))
		return
	}

	c.JSON(http.StatusOK, model.MeResponse{
		Success: true,
		Message: "Data profil berhasil diperbarui",
		User:    user,
	})
}

// POST /reset-password
func (h *AuthHandler) ResetPassword(c *gin.Context) {
	var req struct {
		Username     string `json:"username" binding:"required"`
		DigitHutang  string `json:"digit_hutang" binding:"required"`
		DigitShu     string `json:"digit_shu" binding:"required"`
		PasswordBaru string `json:"password_baru" binding:"required,min=6"`
	}
	if err := c.ShouldBindJSON(&req); err != nil {
		errs := extractValidationErrors(err, map[string]string{
			"Username":     "username",
			"DigitHutang":  "digit_hutang",
			"DigitShu":     "digit_shu",
			"PasswordBaru": "password_baru",
		})
		c.JSON(http.StatusUnprocessableEntity, model.ValidationErrResponse("Data tidak valid", errs))
		return
	}

	if err := h.authSvc.ResetPassword(req.Username, req.DigitHutang, req.DigitShu, req.PasswordBaru); err != nil {
		status := http.StatusUnprocessableEntity
		if err.Error() == "Username anggota tidak ditemukan" {
			status = http.StatusNotFound
		} else if err.Error() == "Akun ini bukan akun anggota atau data buku anggota tidak terdaftar" {
			status = http.StatusBadRequest
		}
		c.JSON(status, model.ErrResponse(err.Error()))
		return
	}

	c.JSON(http.StatusOK, model.OkResponse("Password berhasil diperbarui! Silakan masuk menggunakan password baru Anda."))
}

func extractValidationErrors(err error, fieldMap map[string]string) map[string][]string {
	result := make(map[string][]string)
	var ve validator.ValidationErrors
	if errors.As(err, &ve) {
		for _, fe := range ve {
			field := fe.Field()
			if mapped, ok := fieldMap[field]; ok {
				field = mapped
			} else {
				field = strings.ToLower(field)
			}
			var msg string
			switch fe.Tag() {
			case "required":
				msg = field + " wajib diisi"
			case "min":
				msg = field + " minimal " + fe.Param() + " karakter"
			default:
				msg = field + " tidak valid"
			}
			result[field] = append(result[field], msg)
		}
		return result
	}
	result["request"] = []string{"Format JSON tidak valid"}
	return result
}
