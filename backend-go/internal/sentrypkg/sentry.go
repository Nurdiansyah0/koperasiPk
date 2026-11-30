package sentrypkg

import (
	"fmt"
	"net/http"
	"time"

	"github.com/getsentry/sentry-go"
	"github.com/gin-gonic/gin"
	"github.com/rs/zerolog/log"
)

// Init menginisialisasi Sentry SDK.
// Panggil di awal main() sebelum r.Run().
// Jika SENTRY_DSN kosong, Sentry dinonaktifkan (aman untuk development).
func Init(dsn, appEnv, release string) {
	if dsn == "" {
		log.Info().Msg("Sentry DSN tidak dikonfigurasi — error tracking dinonaktifkan")
		return
	}

	err := sentry.Init(sentry.ClientOptions{
		Dsn:              dsn,
		Environment:      appEnv,
		Release:          release,
		TracesSampleRate: 0.1, // 10% request di-trace (cukup untuk free tier)
		BeforeSend: func(event *sentry.Event, hint *sentry.EventHint) *sentry.Event {
			// Jangan kirim error 4xx ke Sentry (itu error user, bukan bug)
			if hint != nil && hint.Response != nil {
				if hint.Response.StatusCode < http.StatusInternalServerError {
					return nil
				}
			}
			return event
		},
	})
	if err != nil {
		log.Error().Err(err).Msg("Gagal menginisialisasi Sentry")
		return
	}

	log.Info().
		Str("environment", appEnv).
		Str("release", release).
		Msg("✅ Sentry error tracking aktif")
}

// Flush memastikan semua event terkirim ke Sentry sebelum program berhenti.
// Panggil dengan defer di main().
func Flush() {
	sentry.Flush(2 * time.Second)
}

// GinMiddleware adalah Gin middleware yang:
//  1. Menangkap panic dan melaporkannya ke Sentry
//  2. Menambahkan request context ke setiap Sentry event
//  3. Meneruskan user ID ke Sentry untuk identifikasi siapa yang kena error
func GinMiddleware() gin.HandlerFunc {
	return func(c *gin.Context) {
		// Buat Sentry hub per-request (isolasi antar goroutine)
		hub := sentry.CurrentHub().Clone()
		hub.Scope().SetRequest(c.Request)

		// Tambah info user ke scope jika sudah login
		if userID, exists := c.Get("user_id"); exists {
			username, _ := c.Get("username")
			role, _ := c.Get("role")
			hub.Scope().SetUser(sentry.User{
				ID:       formatInt(userID),
				Username: formatStr(username),
				Data:     map[string]string{"role": formatStr(role)},
			})
		}

		// Tambah request_id ke Sentry tags
		if reqID, exists := c.Get("request_id"); exists {
			hub.Scope().SetTag("request_id", formatStr(reqID))
		}

		// Simpan hub ke context supaya handler bisa akses
		c.Set("sentry_hub", hub)

		defer func() {
			if r := recover(); r != nil {
				hub.RecoverWithContext(c.Request.Context(), r)
				hub.Flush(2 * time.Second)

				log.Error().
					Interface("panic", r).
					Str("path", c.Request.URL.Path).
					Msg("PANIC — dilaporkan ke Sentry")

				c.AbortWithStatusJSON(http.StatusInternalServerError, gin.H{
					"message": "Terjadi kesalahan internal. Tim teknis telah diberitahu.",
				})
			}
		}()

		c.Next()

		// Laporkan 5xx errors ke Sentry (bukan panic, tapi response error)
		if c.Writer.Status() >= http.StatusInternalServerError {
			if len(c.Errors) > 0 {
				for _, ginErr := range c.Errors {
					hub.CaptureException(ginErr.Err)
				}
			}
		}
	}
}

// CaptureError mengirim error ke Sentry dari dalam handler.
// Gunakan ini di tempat error penting yang ingin di-track.
//
//	sentrypkg.CaptureError(c, err, "gagal submit restock", map[string]string{"barang_id": "123"})
func CaptureError(c *gin.Context, err error, msg string, tags map[string]string) {
	hub := getHub(c)
	hub.WithScope(func(scope *sentry.Scope) {
		scope.SetTag("context", msg)
		for k, v := range tags {
			scope.SetTag(k, v)
		}
		hub.CaptureException(err)
	})
	log.Error().Err(err).Str("context", msg).Msg("error captured to Sentry")
}

func getHub(c *gin.Context) *sentry.Hub {
	if hub, exists := c.Get("sentry_hub"); exists {
		if h, ok := hub.(*sentry.Hub); ok {
			return h
		}
	}
	return sentry.CurrentHub()
}

func formatInt(v any) string {
	if v == nil {
		return ""
	}
	return fmt.Sprintf("%d", v)
}

func formatStr(v any) string {
	if v == nil {
		return ""
	}
	return fmt.Sprintf("%v", v)
}
