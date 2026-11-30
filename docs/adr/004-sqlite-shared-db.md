# ADR-004: SQLite sebagai Shared Database Development & Testing

- **Status:** Accepted
- **Tanggal:** 2026-11-01
- **Konteks:** Developer menjalankan Go backend dan Laravel backend secara lokal tanpa harus selalu menyalakan MySQL server terpisah, namun tetap menggunakan MySQL di production.

## Keputusan

Menggunakan file SQLite tunggal (`backend-laravel/database/database.sqlite`) untuk development dan automated test (`go test` & `php artisan test`), sementara production menggunakan MySQL (`DB_DRIVER=mysql`).

## Konsekuensi

### Positif
- Setup lokal sangat cepat (zero-config database).
- CI/CD GitHub Actions dapat menjalankan seluruh test suite Go dan Laravel tanpa service container MySQL.

### Negatif / Trade-off
- Perlu menjaga kompatibilitas query SQL antara SQLite dan MySQL (misal tipe kolom `TEXT` vs `LONGTEXT` saat auto-migration di Go).
