package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/gin-gonic/gin"
	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/config"
	"golang.org/x/crypto/bcrypt"
	_ "modernc.org/sqlite"
)

func setupTestRouter(t *testing.T) (*gin.Engine, *sqlx.DB) {
	t.Helper()
	gin.SetMode(gin.TestMode)

	db, err := sqlx.Open("sqlite", ":memory:")
	if err != nil {
		t.Fatalf("failed to open sqlite memory db: %v", err)
	}

	schema := `
	CREATE TABLE users (
		user_id INTEGER PRIMARY KEY AUTOINCREMENT,
		username TEXT UNIQUE,
		password_hash TEXT,
		role TEXT NOT NULL,
		created_at TEXT DEFAULT CURRENT_TIMESTAMP
	);
	CREATE TABLE anggota (
		anggota_id INTEGER PRIMARY KEY AUTOINCREMENT,
		user_id INTEGER,
		nama_lengkap TEXT,
		email TEXT,
		saldo REAL DEFAULT 0,
		simpanan_pokok REAL DEFAULT 0,
		simpanan_wajib REAL DEFAULT 0,
		hutang REAL DEFAULT 0,
		shu REAL DEFAULT 0,
		no_whatsapp TEXT NULL,
		foto_profil TEXT NULL,
		persetujuan_shu_master_at TEXT NULL
	);
	CREATE TABLE jabatan_anggota (
		jabatan_id INTEGER PRIMARY KEY AUTOINCREMENT,
		user_id INTEGER NOT NULL,
		role TEXT NOT NULL,
		status TEXT NOT NULL DEFAULT 'aktif'
	);`
	if _, err := db.Exec(schema); err != nil {
		t.Fatalf("failed to create test schema: %v", err)
	}

	rawHash2a, err := bcrypt.GenerateFromPassword([]byte("koperasi123"), bcrypt.MinCost)
	if err != nil {
		t.Fatalf("failed to hash password: %v", err)
	}
	hash2y := "$2y$" + strings.TrimPrefix(string(rawHash2a), "$2a$")

	_, err = db.Exec(`INSERT INTO users (user_id, username, password_hash, role) VALUES
		(1, 'Admin', ?, 'admin'),
		(2, 'budi', ?, 'anggota')`, string(rawHash2a), hash2y)
	if err != nil {
		t.Fatalf("failed to seed users: %v", err)
	}

	_, err = db.Exec(`INSERT INTO anggota (anggota_id, user_id, nama_lengkap, email, saldo, hutang, shu) VALUES
		(10, 1, 'Pengurus Koperasi', 'admin@example.com', 50000, 0, 10000),
		(20, 2, 'Budi Santoso', 'budi@example.com', 100000, 35000, 12750)`)
	if err != nil {
		t.Fatalf("failed to seed anggota: %v", err)
	}

	_, err = db.Exec(`INSERT INTO jabatan_anggota (user_id, role, status) VALUES (2, 'kasir', 'aktif')`)
	if err != nil {
		t.Fatalf("failed to seed jabatan_anggota: %v", err)
	}

	cfg := &config.Config{
		AppPort:        "8081",
		AppEnv:         "test",
		JWTSecret:      "test-secret-key",
		JWTExpiryHours: 1,
	}

	return setupRouter(cfg, db), db
}

func doJSONRequest(r http.Handler, method, path string, body any, headers map[string]string) *httptest.ResponseRecorder {
	var buf bytes.Buffer
	if body != nil {
		_ = json.NewEncoder(&buf).Encode(body)
	}
	req := httptest.NewRequest(method, path, &buf)
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Accept", "application/json")
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	w := httptest.NewRecorder()
	r.ServeHTTP(w, req)
	return w
}

func TestCoreAuthAndDualPrefixParity(t *testing.T) {
	r, db := setupTestRouter(t)
	defer db.Close()

	// 1. /ping and /health on both / and /laravel/api
	for _, prefix := range []string{"", "/laravel/api"} {
		wPing := doJSONRequest(r, http.MethodGet, prefix+"/ping", nil, nil)
		if wPing.Code != http.StatusOK {
			t.Fatalf("%s/ping expected 200, got %d: %s", prefix, wPing.Code, wPing.Body.String())
		}
		var pingBody map[string]any
		_ = json.Unmarshal(wPing.Body.Bytes(), &pingBody)
		if pingBody["status"] != "ONLINE" || pingBody["app"] != "Koperasi PK Batam API" {
			t.Fatalf("%s/ping unexpected body: %+v", prefix, pingBody)
		}

		wHealth := doJSONRequest(r, http.MethodGet, prefix+"/health", nil, nil)
		if wHealth.Code != http.StatusOK {
			t.Fatalf("%s/health expected 200, got %d", prefix, wHealth.Code)
		}
	}

	// 2. CORS preflight
	wCors := doJSONRequest(r, http.MethodOptions, "/laravel/api/login", nil, nil)
	if wCors.Code != http.StatusNoContent {
		t.Fatalf("OPTIONS expected 204, got %d", wCors.Code)
	}
	if wCors.Header().Get("Access-Control-Allow-Origin") != "*" {
		t.Fatalf("missing CORS Allow-Origin header")
	}

	// 3. Login validation -> 422 with errors map
	wVal := doJSONRequest(r, http.MethodPost, "/laravel/api/login", map[string]string{"username": ""}, nil)
	if wVal.Code != http.StatusUnprocessableEntity {
		t.Fatalf("expected 422 on invalid login payload, got %d: %s", wVal.Code, wVal.Body.String())
	}
	var valBody map[string]any
	_ = json.Unmarshal(wVal.Body.Bytes(), &valBody)
	if _, ok := valBody["errors"].(map[string]any); !ok {
		t.Fatalf("expected errors object in 422 response, got: %s", wVal.Body.String())
	}

	// 4. Login bad credentials -> 401
	wBad := doJSONRequest(r, http.MethodPost, "/login", map[string]string{"username": "budi", "password": "wrong"}, nil)
	if wBad.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401 on wrong password, got %d", wBad.Code)
	}

	// 5. Login with PHP $2y$ hash via full name (case-insensitive) on /laravel/api/login
	wOk := doJSONRequest(r, http.MethodPost, "/laravel/api/login", map[string]string{"username": "budi santoso", "password": "koperasi123"}, nil)
	if wOk.Code != http.StatusOK {
		t.Fatalf("expected 200 login with $2y$ hash, got %d: %s", wOk.Code, wOk.Body.String())
	}
	var loginRes struct {
		Success bool   `json:"success"`
		Token   string `json:"token"`
		User    struct {
			UserID      int      `json:"user_id"`
			ActiveRoles []string `json:"active_roles"`
			IsKasir     bool     `json:"is_kasir"`
			IsAdmin     bool     `json:"is_admin"`
			AnggotaID   int      `json:"anggota_id"`
		} `json:"user"`
	}
	if err := json.Unmarshal(wOk.Body.Bytes(), &loginRes); err != nil {
		t.Fatalf("unmarshal login failed: %v", err)
	}
	if !loginRes.Success || loginRes.Token == "" || !loginRes.User.IsKasir || loginRes.User.IsAdmin || loginRes.User.AnggotaID != 20 {
		t.Fatalf("unexpected login DTO: %+v", loginRes)
	}

	// 6. /me unauthorized without token, authorized with token on both prefixes
	wNoAuth := doJSONRequest(r, http.MethodGet, "/me", nil, nil)
	if wNoAuth.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401 without token, got %d", wNoAuth.Code)
	}

	authHdr := map[string]string{"Authorization": "Bearer " + loginRes.Token}
	wMe := doJSONRequest(r, http.MethodGet, "/laravel/api/me", nil, authHdr)
	if wMe.Code != http.StatusOK {
		t.Fatalf("expected 200 on /laravel/api/me, got %d: %s", wMe.Code, wMe.Body.String())
	}

	// 7. /change-password wrong current -> 400; valid -> 200; then login with new password
	wCpBad := doJSONRequest(r, http.MethodPost, "/change-password", map[string]string{
		"current_password": "wrong",
		"new_password":     "newpass123",
	}, authHdr)
	if wCpBad.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 on wrong current password, got %d", wCpBad.Code)
	}

	wCpOk := doJSONRequest(r, http.MethodPost, "/laravel/api/change-password", map[string]string{
		"current_password": "koperasi123",
		"new_password":     "newpass123",
	}, authHdr)
	if wCpOk.Code != http.StatusOK {
		t.Fatalf("expected 200 on change-password, got %d: %s", wCpOk.Code, wCpOk.Body.String())
	}

	// 8. /reset-password wrong challenge -> 422; valid challenge (hutang=35000 -> "35", shu=12750 -> "750") -> 200
	wRpBad := doJSONRequest(r, http.MethodPost, "/reset-password", map[string]string{
		"username":      "budi",
		"digit_hutang":  "99",
		"digit_shu":     "750",
		"password_baru": "reset123",
	}, nil)
	if wRpBad.Code != http.StatusUnprocessableEntity {
		t.Fatalf("expected 422 on wrong challenge, got %d", wRpBad.Code)
	}

	wRpOk := doJSONRequest(r, http.MethodPost, "/laravel/api/reset-password", map[string]string{
		"username":      "budi",
		"digit_hutang":  "35",
		"digit_shu":     "750",
		"password_baru": "reset123",
	}, nil)
	if wRpOk.Code != http.StatusOK {
		t.Fatalf("expected 200 on reset-password, got %d: %s", wRpOk.Code, wRpOk.Body.String())
	}

	// 9. /logout -> 200
	wOut := doJSONRequest(r, http.MethodPost, "/logout", nil, authHdr)
	if wOut.Code != http.StatusOK {
		t.Fatalf("expected 200 on logout, got %d", wOut.Code)
	}
}
