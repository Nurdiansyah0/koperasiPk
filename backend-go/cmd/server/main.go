package main

import (
	"log"

	"github.com/gin-gonic/gin"
	"github.com/jmoiron/sqlx"
	"github.com/koperasipk/backend-go/internal/config"
	"github.com/koperasipk/backend-go/internal/database"
	"github.com/koperasipk/backend-go/internal/handler"
	"github.com/koperasipk/backend-go/internal/middleware"
	"github.com/koperasipk/backend-go/internal/repository"
	"github.com/koperasipk/backend-go/internal/service"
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

	// Setup router
	if cfg.AppEnv == "production" {
		gin.SetMode(gin.ReleaseMode)
	}

	r := gin.Default()
	r.Use(middleware.CORS())

	mountAPI := func(base *gin.RouterGroup) {
		// Health check & ping (public)
		base.GET("/health", func(c *gin.Context) {
			c.JSON(200, gin.H{"status": "ok", "service": "koperasi-go-backend"})
		})
		base.GET("/ping", authHandler.Ping)

		// Public auth routes
		base.POST("/login", authHandler.Login)
		base.POST("/reset-password", authHandler.ResetPassword)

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
		}
	}

	// Mount both root (/) and Laravel-compatible (/laravel/api) prefixes
	mountAPI(r.Group(""))
	mountAPI(r.Group("/laravel/api"))

	return r
}

func main() {
	// Load config
	cfg := config.Load()

	// Connect DB
	db := database.Connect(cfg)
	defer db.Close()

	r := setupRouter(cfg, db)

	addr := ":" + cfg.AppPort
	log.Printf("🚀 Koperasi Go Backend berjalan di http://localhost%s", addr)
	if err := r.Run(addr); err != nil {
		log.Fatalf("❌ Gagal menjalankan server: %v", err)
	}
}
