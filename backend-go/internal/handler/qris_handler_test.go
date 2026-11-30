package handler

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/gin-gonic/gin"
	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/model"
	"github.com/koperasipk/backend-go/internal/repository"
	"github.com/koperasipk/backend-go/internal/service"
	_ "modernc.org/sqlite"
)

func setupQrisTestRouter(t *testing.T) *gin.Engine {
	t.Helper()
	db, err := sqlx.Open("sqlite", ":memory:")
	if err != nil {
		t.Fatalf("failed to open sqlite: %v", err)
	}
	t.Cleanup(func() { _ = db.Close() })

	qrisRepo := repository.NewQrisRepo(db)
	qrisSvc := service.NewQrisService(qrisRepo)
	qrisHandler := NewQrisHandler(qrisSvc)

	gin.SetMode(gin.TestMode)
	r := gin.New()
	r.Use(func(c *gin.Context) {
		c.Set("user_id", 10)
		c.Set("username", "kasir1")
		c.Set("role", "kasir")
		c.Next()
	})
	qrisHandler.RegisterRoutes(r.Group(""))
	return r
}

func TestQrisCreateListConfirmFlow(t *testing.T) {
	r := setupQrisTestRouter(t)

	body := bytes.NewBufferString(`{"nominal_pokok": 50000, "catatan": "Belanja sembako"}`)
	req := httptest.NewRequest(http.MethodPost, "/qris/create", body)
	req.Header.Set("Content-Type", "application/json")
	w := httptest.NewRecorder()
	r.ServeHTTP(w, req)

	if w.Code != http.StatusOK {
		t.Fatalf("create expected 200, got %d: %s", w.Code, w.Body.String())
	}

	var createResp struct {
		Success bool                 `json:"success"`
		Data    model.QrisPaymentDTO `json:"data"`
	}
	if err := json.Unmarshal(w.Body.Bytes(), &createResp); err != nil {
		t.Fatalf("unmarshal create failed: %v", err)
	}
	if createResp.Data.KodeUnik < 1 || createResp.Data.KodeUnik > 999 {
		t.Fatalf("kode_unik out of range: %d", createResp.Data.KodeUnik)
	}
	if createResp.Data.TotalBayar != createResp.Data.NominalPokok+float64(createResp.Data.KodeUnik) {
		t.Fatalf("total_bayar mismatch: got %v, want %v", createResp.Data.TotalBayar, createResp.Data.NominalPokok+float64(createResp.Data.KodeUnik))
	}

	// List pending
	reqList := httptest.NewRequest(http.MethodGet, "/qris/pending", nil)
	wList := httptest.NewRecorder()
	r.ServeHTTP(wList, reqList)
	if wList.Code != http.StatusOK {
		t.Fatalf("list expected 200, got %d", wList.Code)
	}

	// Confirm by total_bayar (same pattern as mutasi/notif listener)
	confirmBody, _ := json.Marshal(map[string]any{"total_bayar": createResp.Data.TotalBayar})
	reqConfirm := httptest.NewRequest(http.MethodPost, "/qris/confirm", bytes.NewReader(confirmBody))
	reqConfirm.Header.Set("Content-Type", "application/json")
	wConfirm := httptest.NewRecorder()
	r.ServeHTTP(wConfirm, reqConfirm)
	if wConfirm.Code != http.StatusOK {
		t.Fatalf("confirm expected 200, got %d: %s", wConfirm.Code, wConfirm.Body.String())
	}
}
