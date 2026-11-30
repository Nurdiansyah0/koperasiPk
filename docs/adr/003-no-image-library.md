# ADR-003: Built-in Image Handling Tanpa Coil/Glide

- **Status:** Accepted
- **Tanggal:** 2026-12-01
- **Konteks:** Fitur katalog barang membutuhkan pengambilan foto produk lewat kamera dan galeri, lalu menampilkannya di daftar barang dan form edit.

## Keputusan

Tidak menambahkan library eksternal (Coil/Glide) dan menggunakan API bawaan Android (`BitmapFactory`, `ExifInterface`, `Base64`, `ImageBitmap`, `ActivityResultContracts.TakePicture` dengan `FileProvider`). Foto dikompresi ke JPEG (maksimal 512px, kualitas 78%) dan disimpan sebagai Data URI `data:image/jpeg;base64,...` di kolom `gambar` tabel `barang`.

## Konsekuensi

### Positif
- Ukuran APK tetap kecil dan tidak ada tambahan dependency Gradle.
- Tidak memerlukan konfigurasi storage publik/CDN terpisah di shared hosting.

### Negatif / Trade-off
- Ukuran payload list barang meningkat jika semua item memiliki foto resolusi besar; dibatasi dengan resize 512px dan kompresi 78%.
