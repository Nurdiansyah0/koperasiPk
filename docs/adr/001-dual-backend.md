# ADR-001: Dual Backend (Go + Laravel)

- **Status:** Accepted
- **Tanggal:** 2026-11-01
- **Konteks:** Sistem Koperasi PK Batam membutuhkan API performa tinggi untuk transaksi kasir/inventaris serta ekosistem migrasi database & web admin yang mudah di-deploy di shared cPanel hosting.

## Keputusan

Menggunakan **dua backend** yang berbagi database yang sama:
1. **Go (`backend-go`, Gin + sqlx):** Menangani endpoint performa tinggi, autentikasi JWT, API Gateway eksternal, dan endpoint mobile Android.
2. **Laravel (`backend-laravel`, Laravel 12):** Menangani schema migrations, seeder, Eloquent model, dan compatibility endpoint `/laravel/api/*`.

## Konsekuensi

### Positif
- Perubahan skema database tetap terpusat di Laravel migrations (`php artisan migrate`).
- Endpoint mobile berjalan cepat dengan binary Go tunggal dan footprint memori rendah.
- Parity endpoint diuji via `AdminHandlerTest` (Go) dan `AdminSopAuditTest` (Laravel).

### Negatif / Trade-off
- Perubahan DTO atau kolom tabel baru harus disinkronkan di Go (`model/` + `repository/`) dan Laravel (`Models/` + `Controllers/` + migration).
