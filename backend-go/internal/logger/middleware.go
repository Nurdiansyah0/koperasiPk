package logger

import (
	"fmt"
	"net/http"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/rs/zerolog/log"
)

// RequestLogger adalah Gin middleware yang mencatat setiap request
// dalam format structured JSON (atau pretty di development).
//
// Output per request:
//   - method, path, status, latency_ms
//   - client_ip, user_agent
//   - user_id, username, role (jika sudah login via JWT)
//   - request_id (dari header X-Request-ID atau auto-generate)
//   - error (jika ada Gin error)
func RequestLogger() gin.HandlerFunc {
	return func(c *gin.Context) {
		start := time.Now()

		// Tangkap request_id untuk tracing
		requestID := c.GetHeader("X-Request-ID")
		if requestID == "" {
			requestID = fmt.Sprintf("%d", start.UnixNano())
		}
		c.Set("request_id", requestID)
		c.Header("X-Request-ID", requestID)

		// Proses request
		c.Next()

		// Hitung durasi
		latency := time.Since(start)
		status := c.Writer.Status()
		path := c.FullPath()
		if path == "" {
			path = c.Request.URL.Path
		}

		// Ambil identitas user kalau sudah login
		userID, _ := c.Get("user_id")
		username, _ := c.Get("username")
		role, _ := c.Get("role")

		// Pilih level log berdasarkan status code
		event := log.Info()
		if status >= http.StatusInternalServerError {
			event = log.Error()
		} else if status >= http.StatusBadRequest {
			event = log.Warn()
		}

		event = event.
			Str("request_id", requestID).
			Str("method", c.Request.Method).
			Str("path", path).
			Int("status", status).
			Int64("latency_ms", latency.Milliseconds()).
			Str("client_ip", c.ClientIP())

		// Tambah info user kalau ada
		if userID != nil {
			event = event.
				Int("user_id", userID.(int)).
				Str("username", fmt.Sprintf("%v", username)).
				Str("role", fmt.Sprintf("%v", role))
		}

		// Tambah error Gin kalau ada
		if len(c.Errors) > 0 {
			event = event.Str("gin_errors", c.Errors.String())
		}

		event.Msg("http_request")
	}
}

// RecoveryLogger adalah Gin recovery middleware yang me-log panic
// sebagai structured error (bukan fmt.Println default Gin).
func RecoveryLogger() gin.HandlerFunc {
	return gin.RecoveryWithWriter(nil, func(c *gin.Context, err any) {
		log.Error().
			Interface("panic", err).
			Str("method", c.Request.Method).
			Str("path", c.Request.URL.Path).
			Str("client_ip", c.ClientIP()).
			Msg("PANIC recovered")

		c.AbortWithStatusJSON(http.StatusInternalServerError, gin.H{
			"message": "Terjadi kesalahan internal server. Tim teknis telah diberitahu.",
		})
	})
}
