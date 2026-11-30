# Koperasi PK Batam — Sistem Manajemen Digital

Sistem manajemen koperasi terintegrasi untuk **Koperasi PK Batam**, mencakup inventaris barang, keuangan anggota, distribusi SHU, dan laporan kasir — diakses melalui aplikasi Android native.

---

## Arsitektur Sistem

```
┌─────────────────────────────────────────────────────────┐
│                   Android App (Kotlin/Compose)          │
│  ┌──────────┐  ┌──────────┐  ┌──────────┐  ┌────────┐  │
│  │  Kasir   │  │  Admin   │  │ Anggota  │  │  Auth  │  │
│  └────┬─────┘  └────┬─────┘  └────┬─────┘  └───┬────┘  │
│       │             │              │             │       │
│  ┌────▼─────────────▼──────────────▼─────────────▼────┐ │
│  │        Room DB (SQLite) — Offline Cache             │ │
│  │        NetworkAdminRepository (Retrofit)            │ │
│  └────────────────────────┬────────────────────────────┘ │
└───────────────────────────┼─────────────────────────────┘
                            │ HTTPS
          ┌─────────────────┴──────────────────┐
          │                                    │
   ┌──────▼──────┐                    ┌────────▼────────┐
   │  Go Backend │                    │ Laravel Backend │
   │  Gin + sqlx │                    │  Laravel 12     │
   │  Port 8081  │◄──────────────────►│  Port 8000      │
   └──────┬──────┘   shared SQLite    └────────┬────────┘
          │          (dev) / MySQL             │
          └─────────────────┬──────────────────┘
                     ┌──────▼──────┐
                     │  Database   │
                     │ SQLite(dev) │
                     │ MySQL(prod) │
                     └─────────────┘
```

### Kenapa Dua Backend? (Go + Laravel)

Lihat [ADR-001](docs/adr/001-dual-backend.md) untuk keputusan lengkap. Singkatnya:
- **Go** → performa tinggi, JWT auth, endpoint real-time kasir & inventaris
- **Laravel** → migrasi database, Eloquent ORM, ekosistem PHP hosting (cPanel shared)
- Keduanya berbagi **database yang sama**

---

## Stack Teknologi

| Layer | Teknologi | Versi |
|-------|-----------|-------|
| Android | Kotlin + Jetpack Compose | API 24+ |
| UI System | Material3 + custom design system | Compose BOM 2025.02 |
| State | ViewModel + StateFlow + UDF | - |
| Offline Cache | Room DB (SQLite) | 2.7.x |
| Network | Retrofit2 + OkHttp + kotlinx.serialization | - |
| Go Backend | Gin + sqlx | Go 1.23, Gin 1.12 |
| PHP Backend | Laravel | 12.x, PHP 8.2 |
| Auth | JWT (golang-jwt v5) + Laravel Sanctum | - |
| Logging | zerolog (Go) | structured JSON |
| Error Tracking | Sentry (opsional, free tier) | - |
| CI/CD | GitHub Actions | - |

---

## Struktur Monorepo

```
koperasi-pk-main/
├── android-app/          # Android (Kotlin/Compose)
│   └── app/src/main/java/id/koperasipk/app/
│       ├── core/         # Shared: network, database, design system, common
│       └── feature/      # Fitur per domain: auth, admin, kasir, anggota
│
├── backend-go/           # Go backend (Gin)
│   ├── cmd/server/       # Entrypoint
│   └── internal/
│       ├── config/       # Environment config
│       ├── database/     # DB connection
│       ├── handler/      # HTTP handlers (Gin)
│       ├── logger/       # zerolog + request middleware
│       ├── middleware/   # Auth JWT, CORS
│       ├── model/        # DTOs & response structs
│       ├── repository/   # SQL queries (sqlx)
│       ├── sentrypkg/    # Sentry integration
│       └── service/      # Business logic
│
├── backend-laravel/      # Laravel backend
│   ├── app/
│   │   ├── Http/Controllers/
│   │   └── Models/
│   ├── database/migrations/
│   └── tests/Feature/   # Integration tests (AdminSopAuditTest)
│
├── docs/
│   └── adr/             # Architecture Decision Records
│
└── .github/workflows/
    ├── ci.yml            # Test suite (Go + Laravel + Android)
    ├── cd-backend.yml    # Auto-deploy ke production
    └── release-apk.yml  # Build & release APK
```

---

## Setup Development

### Prasyarat

```bash
# Wajib
- Go 1.23+
- PHP 8.2+ + Composer
- Android Studio (Hedgehog+) / JDK 17
- Git

# Opsional
- Docker (untuk self-host monitoring)
```

### 1. Clone & Setup

```bash
git clone https://github.com/Nurdiansyah0/Koperasi_PK_Batam-V1.1.0
cd Koperasi_PK_Batam-V1.1.0
```

### 2. Backend Laravel (Database)

```bash
cd backend-laravel
composer install
cp .env.example .env
php artisan key:generate
php artisan migrate
php artisan serve --port=8000
```

### 3. Backend Go

```bash
cd backend-go
cp .env.example .env     # edit DB_PATH sesuai path SQLite
go run ./cmd/server      # berjalan di :8081
```

### 4. Android App

```bash
cd android-app
# Edit local.properties:
# API_BASE_URL=http://10.0.2.2:8000/laravel/api/   ← emulator
# API_BASE_URL=http://192.168.x.x:8000/laravel/api/ ← device fisik
./gradlew assembleDebug
```

---

## Konfigurasi Environment

### Go Backend (`backend-go/.env`)

| Variable | Default | Keterangan |
|----------|---------|------------|
| `APP_PORT` | `8081` | Port server |
| `APP_ENV` | `development` | `development` / `production` |
| `APP_VERSION` | `dev` | Diisi CI otomatis saat deploy |
| `SENTRY_DSN` | `` | Kosong = Sentry off |
| `DB_DRIVER` | `sqlite` | `sqlite` / `mysql` |
| `DB_PATH` | `../backend-laravel/database/database.sqlite` | Path SQLite |
| `JWT_SECRET` | *(ephemeral)* | **Wajib diset di production** |
| `JWT_EXPIRY_HOURS` | `24` | Masa berlaku token |

### Android (`android-app/local.properties`)

| Variable | Contoh | Keterangan |
|----------|--------|------------|
| `API_BASE_URL` | `http://10.0.2.2:8000/laravel/api/` | URL backend |
| `SENTRY_DSN` | `` | Kosong = Sentry off |

---

## Menjalankan Test

```bash
# Go backend
cd backend-go
go test -race -count=1 ./internal/handler/

# Laravel backend
cd backend-laravel
php artisan test

# Android unit tests
cd android-app
./gradlew testDebugUnitTest
```

---

## Deploy ke Production

Deploy dilakukan otomatis via **GitHub Actions** saat push ke `main`:

```bash
# Manual deploy jika diperlukan
DEPLOY_SSH_KEY=~/.ssh/koperasi_deploy_ed25519 bash deploy.sh all

# Hanya backend
bash deploy.sh backend

# Hanya frontend
bash deploy.sh frontend
```

### Release APK

```bash
git tag v1.2.0
git push --tags
# → GitHub Actions otomatis build & upload APK ke GitHub Releases
```

---

## GitHub Actions Secrets yang Diperlukan

| Secret | Digunakan di | Keterangan |
|--------|-------------|------------|
| `DEPLOY_SSH_KEY` | `cd-backend.yml` | Private key SSH ke cPanel |
| `SENTRY_DSN_GO` | `cd-backend.yml` | Sentry DSN untuk Go backend |
| `SENTRY_DSN_ANDROID` | `release-apk.yml` | Sentry DSN untuk Android |
| `KEYSTORE_BASE64` | `release-apk.yml` | Keystore Android (base64) |
| `KEYSTORE_PASSWORD` | `release-apk.yml` | Password keystore |
| `KEY_ALIAS` | `release-apk.yml` | Key alias |
| `KEY_PASSWORD` | `release-apk.yml` | Key password |

---

## Architecture Decision Records

| ADR | Judul | Status |
|-----|-------|--------|
| [ADR-001](docs/adr/001-dual-backend.md) | Dual Backend: Go + Laravel | ✅ Accepted |
| [ADR-002](docs/adr/002-offline-first-room.md) | Offline-first dengan Room DB | ✅ Accepted |
| [ADR-003](docs/adr/003-no-image-library.md) | Tidak pakai Coil/Glide untuk foto barang | ✅ Accepted |
| [ADR-004](docs/adr/004-sqlite-shared-db.md) | SQLite sebagai shared database dev | ✅ Accepted |

---

## Konvensi Git

```
feat:     fitur baru
fix:      bugfix
ci:       perubahan CI/CD
refactor: refactoring tanpa perubahan fitur
test:     penambahan/perbaikan test
docs:     dokumentasi
chore:    dependency update, konfigurasi
```

**Branch naming:**
- `feature/<nama>` → fitur baru
- `fix/<nama>` → bugfix
- `phase<N>/<nama>` → milestone besar

---

## Lisensi

Proprietary — Koperasi PK Batam. Tidak untuk didistribusikan.
