package middleware

import (
	"net/http"
	"sync"
	"time"

	"github.com/gin-gonic/gin"
	"github.com/koperasipk/backend-go/internal/model"
)

// SecurityHeaders menambahkan header keamanan HTTP standar pada setiap response.
func SecurityHeaders() gin.HandlerFunc {
	return func(c *gin.Context) {
		c.Header("X-Content-Type-Options", "nosniff")
		c.Header("X-Frame-Options", "DENY")
		c.Header("X-XSS-Protection", "1; mode=block")
		c.Header("Referrer-Policy", "strict-origin-when-cross-origin")
		c.Next()
	}
}

type ipBucket struct {
	tokens     float64
	lastRefill time.Time
}

// RateLimiter membatasi jumlah request per IP menggunakan token-bucket sederhana.
// maxPerMinute menentukan laju isi ulang token per menit, dan burst menentukan kapasitas maksimum.
func RateLimiter(maxPerMinute int, burst int) gin.HandlerFunc {
	var (
		mu      sync.Mutex
		buckets = make(map[string]*ipBucket)
		rate    = float64(maxPerMinute) / 60.0
		maxCap  = float64(burst)
		lastGC  = time.Now()
	)

	return func(c *gin.Context) {
		ip := c.ClientIP()
		now := time.Now()

		mu.Lock()
		// Bersihkan bucket yang tidak aktif > 10 menit agar memori tidak bocor
		if now.Sub(lastGC) > 5*time.Minute {
			for k, b := range buckets {
				if now.Sub(b.lastRefill) > 10*time.Minute {
					delete(buckets, k)
				}
			}
			lastGC = now
		}

		b, exists := buckets[ip]
		if !exists {
			b = &ipBucket{
				tokens:     maxCap,
				lastRefill: now,
			}
			buckets[ip] = b
		}

		elapsed := now.Sub(b.lastRefill).Seconds()
		if elapsed > 0 {
			b.tokens += elapsed * rate
			if b.tokens > maxCap {
				b.tokens = maxCap
			}
			b.lastRefill = now
		}

		allowed := b.tokens >= 1.0
		if allowed {
			b.tokens -= 1.0
		}
		mu.Unlock()

		if !allowed {
			c.AbortWithStatusJSON(http.StatusTooManyRequests, model.ErrResponse("Terlalu banyak permintaan. Coba lagi beberapa saat."))
			return
		}

		c.Next()
	}
}
