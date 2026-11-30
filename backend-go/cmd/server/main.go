package main

import (
	"log"

	"github.com/gin-gonic/gin"
	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/config"
	"github.com/koperasipk/backend-go/internal/database"
	"github.com/koperasipk/backend-go/internal/handler"
	applogger "github.com/koperasipk/backend-go/internal/logger"
	"github.com/koperasipk/backend-go/internal/middleware"
	"github.com/koperasipk/backend-go/internal/repository"
	"github.com/koperasipk/backend-go/internal/sentrypkg"
	"github.com/koperasipk/backend-go/internal/service"
	zlog "github.com/rs/zerolog/log"
)

func setupRouter(cfg *config.Config, db *sqlx.DB) *gin.Engine {
	// Wire dependencies
	userRepo := repository.NewUserRepo(db)
	authSvc := service.NewAuthService(userRepo, cfg.JWTSecret, cfg.JWTExpiryHours)
	authHandler := handler.NewAuthHandler(authSvc)

	anggotaRepo := repository.NewAnggotaRepo(db)
	anggotaSvc := service.NewAnggotaService(anggotaRepo)
	anggotaHandler := handler.NewAnggotaHandler(anggotaSvc)

	kasirRepo := repository.NewKasirRepo(db)
	kasirSvc := service.NewKasirService(kasirRepo)
	kasirHandler := handler.NewKasirHandler(kasirSvc)

	adminRepo := repository.NewAdminRepo(db)
	adminSvc := service.NewAdminService(adminRepo)
	adminHandler := handler.NewAdminHandler(adminSvc)
	externalHandler := handler.NewExternalGatewayHandler(adminSvc)

	qrisRepo := repository.NewQrisRepo(db)
	qrisSvc := service.NewQrisService(qrisRepo)
	qrisHandler := handler.NewQrisHandler(qrisSvc)

	// Setup router — gunakan engine kosong, bukan Default()
	// supaya kita bisa pasang middleware kita sendiri
	if cfg.AppEnv == "production" {
		gin.SetMode(gin.ReleaseMode)
	}

	r := gin.New() // ← bukan gin.Default() agar kita kontrol middleware

	// Global middleware stack (urutan penting!)
	r.Use(middleware.SecurityHeaders()) // 1. Security headers
	r.Use(middleware.CORS())            // 2. CORS
	r.Use(applogger.RequestLogger())    // 3. Log setiap request
	r.Use(sentrypkg.GinMiddleware())    // 4. Sentry: tangkap panic + set user context
	r.Use(applogger.RecoveryLogger())   // 5. Recovery fallback (kalau Sentry middleware gagal)

	authLimiter := middleware.RateLimiter(20, 10)
	apiLimiter := middleware.RateLimiter(240, 60)
	r.Use(apiLimiter)

	mountAPI := func(base *gin.RouterGroup) {
		// Health check & ping (public)
		base.GET("/health", func(c *gin.Context) {
			c.JSON(200, gin.H{"status": "ok", "service": "koperasi-go-backend", "version": cfg.AppVersion})
		})
		base.GET("/ping", authHandler.Ping)

		// Public auth routes (strict rate limit anti brute-force)
		base.POST("/login", authLimiter, authHandler.Login)
		base.POST("/reset-password", authLimiter, authHandler.ResetPassword)

		// External API Gateway v1 (authenticated via X-API-KEY)
		externalHandler.RegisterRoutes(base)

		// Protected routes (butuh Bearer token)
		protected := base.Group("")
		protected.Use(middleware.AuthRequired(cfg.JWTSecret))
		{
			// 1. Auth & User Profile
			protected.GET("/me", authHandler.Me)
			protected.POST("/me/update-contact", authHandler.UpdateContact)
			protected.POST("/logout", authHandler.Logout)
			protected.POST("/change-password", authHandler.ChangePassword)

			// 2. Domain routes (delegated to domain handlers)
			anggotaHandler.RegisterRoutes(protected)
			kasirHandler.RegisterRoutes(protected)
			adminHandler.RegisterRoutes(protected)
			qrisHandler.RegisterRoutes(protected)
		}
	}

	// Mount both root (/) and Laravel-compatible (/laravel/api) prefixes
	mountAPI(r.Group(""))
	mountAPI(r.Group("/laravel/api"))

	return r
}

func main() {
	// 1. Load config
	cfg := config.Load()

	// 2. Setup structured logger (zerolog)
	applogger.Setup(cfg.AppEnv)

	// 3. Init Sentry (non-blocking — jika DSN kosong, langsung skip)
	sentrypkg.Init(cfg.SentryDSN, cfg.AppEnv, cfg.AppVersion)
	defer sentrypkg.Flush()

	// 4. Connect DB
	db := database.Connect(cfg)
	defer db.Close()

	// 5. Setup & jalankan router
	r := setupRouter(cfg, db)

	addr := ":" + cfg.AppPort
	zlog.Info().
		Str("addr", "http://localhost"+addr).
		Str("env", cfg.AppEnv).
		Str("version", cfg.AppVersion).
		Msg("🚀 Koperasi Go Backend berjalan")

	if err := r.Run(addr); err != nil {
		log.Fatalf("❌ Gagal menjalankan server: %v", err)
	}
}
