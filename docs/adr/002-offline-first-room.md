# ADR-002: Offline-First Cache dengan Room DB

- **Status:** Accepted
- **Tanggal:** 2026-12-01
- **Konteks:** Operasional toko koperasi sering bergantung pada WiFi kantor yang tidak selalu stabil. Jika API backend tidak dapat dijangkau, aplikasi Android tidak boleh menampilkan layar kosong atau error total untuk data master yang sudah pernah dimuat.

## Keputusan

Menggunakan **Room DB** (`KoperasiDatabase`) sebagai local cache layer dengan strategi **Network-First with Cache Fallback**:
1. Saat online & fetch sukses (`ApiResult.Success`), repository menyimpan snapshot terbaru ke Room DB (`replaceAll` dalam transaksi).
2. Saat jaringan gagal (`ApiResult.Error` karena timeout/offline), repository membaca cache terakhir dari Room DB dan mengembalikannya jika tersedia.
3. Cache mencakup data master utama: `CachedBarangEntity` (`BarangDao`) dan `CachedAnggotaEntity` (`AnggotaDao`).

## Konsekuensi

### Positif
- Daftar barang dan anggota tetap tampil meski koneksi WiFi terputus sementara.
- Tidak perlu menambah library eksternal baru karena Room sudah terpasang di proyek.

### Negatif / Trade-off
- Operasi mutasi (create/update/delete) tetap memerlukan koneksi ke server agar konsistensi stok dan keuangan terjaga.
