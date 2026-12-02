PRAGMA synchronous = OFF;
PRAGMA journal_mode = MEMORY;
BEGIN TRANSACTION;
CREATE TABLE `anggota` (
  `anggota_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `user_id` integer DEFAULT NULL
,  `nama_lengkap` varchar(100) DEFAULT NULL
,  `email` varchar(100) DEFAULT NULL
,  `saldo` decimal(15,2) DEFAULT 0.00
,  `simpanan_pokok` decimal(15,2) NOT NULL DEFAULT 0.00
,  `simpanan_wajib` decimal(15,2) NOT NULL DEFAULT 0.00
,  `hutang` decimal(15,2) DEFAULT 0.00
,  `shu` decimal(15,2) DEFAULT 0.00
,  `persetujuan_shu_master_at` timestamp NULL DEFAULT NULL
,  `persetujuan_shu_version` varchar(255) DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  `updated_at` timestamp NULL DEFAULT current_timestamp 
,  CONSTRAINT `anggota_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`) ON DELETE CASCADE
);
CREATE TABLE `api_keys` (
  `id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `name` varchar(255) NOT NULL
,  `key` varchar(64) NOT NULL
,  `secret` varchar(128) DEFAULT NULL
,  `permissions` longtext DEFAULT NULL CHECK (json_valid(`permissions`))
,  `allowed_origins` text DEFAULT NULL
,  `is_active` integer NOT NULL DEFAULT 1
,  `last_used_at` timestamp NULL DEFAULT NULL
,  `expires_at` timestamp NULL DEFAULT NULL
,  `created_by` integer  DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
,  UNIQUE (`key`)
);
CREATE TABLE `backup_goodtime_anggota_shu` (
  `anggota_id` integer NOT NULL DEFAULT 0
,  `user_id` integer DEFAULT NULL
,  `nama_lengkap` varchar(100) DEFAULT NULL
,  `email` varchar(100) DEFAULT NULL
,  `saldo` decimal(15,2) DEFAULT 0.00
,  `hutang` decimal(15,2) DEFAULT 0.00
,  `shu` decimal(15,2) DEFAULT 0.00
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
);
CREATE TABLE `backup_goodtime_shu` (
  `shu_id` integer NOT NULL DEFAULT 0
,  `anggota_id` integer DEFAULT NULL
,  `tahun` year(4) DEFAULT NULL
,  `shu_60_percent` decimal(15,2) DEFAULT NULL
,  `shu_10_percent` decimal(15,2) DEFAULT NULL
,  `shu_30_percent` decimal(15,2) DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
);
CREATE TABLE `backup_goodtime_transaksi` (
  `transaksi_id` integer NOT NULL DEFAULT 0
,  `anggota_id` integer DEFAULT NULL
,  `kasir_id` integer DEFAULT NULL
,  `total_harga` decimal(15,2) DEFAULT NULL
,  `total_keuntungan` decimal(15,2) DEFAULT NULL
,  `metode_pembayaran` text  DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
);
CREATE TABLE `backup_goodtime_transaksi_detail` (
  `detail_id` integer NOT NULL DEFAULT 0
,  `transaksi_id` integer DEFAULT NULL
,  `barang_id` integer DEFAULT NULL
,  `jumlah` integer DEFAULT NULL
,  `harga_satuan` decimal(15,2) DEFAULT NULL
,  `subtotal` decimal(15,2) DEFAULT NULL
,  `keuntungan` decimal(15,2) DEFAULT NULL
);
CREATE TABLE `barang` (
  `barang_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `nama_barang` varchar(100) DEFAULT NULL
,  `gambar` longtext DEFAULT NULL
,  `stok` integer DEFAULT 0
,  `stok_toko` integer NOT NULL DEFAULT 0
,  `stok_gudang` integer NOT NULL DEFAULT 0
,  `tgl_kadaluarsa_toko` date DEFAULT NULL
,  `tgl_kadaluarsa_gudang` date DEFAULT NULL
,  `pkm` integer NOT NULL DEFAULT 1
,  `harga_modal` decimal(15,2) DEFAULT NULL
,  `harga_jual` decimal(15,2) DEFAULT NULL
,  `keuntungan` decimal(15,2) 
,  `updated_at` timestamp NOT NULL DEFAULT current_timestamp 
);
CREATE TABLE `cache` (
  `key` varchar(255) NOT NULL
,  `value` mediumtext NOT NULL
,  `expiration` integer NOT NULL
,  PRIMARY KEY (`key`)
);
CREATE TABLE `cache_locks` (
  `key` varchar(255) NOT NULL
,  `owner` varchar(255) NOT NULL
,  `expiration` integer NOT NULL
,  PRIMARY KEY (`key`)
);
CREATE TABLE `excel_data_import` (
  `Waktu` varchar(50) DEFAULT NULL
,  `Kasir` varchar(50) DEFAULT NULL
,  `Nama_Member` varchar(100) DEFAULT NULL
,  `Barang` varchar(100) DEFAULT NULL
,  `Jumlah` integer DEFAULT NULL
,  `Total` decimal(15,2) DEFAULT NULL
,  `Jenis_Transaksi` varchar(20) DEFAULT NULL
,  `Laba_Barang` decimal(15,2) DEFAULT NULL
);
CREATE TABLE `jabatan_anggota` (
  `jabatan_id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `user_id` integer NOT NULL
,  `role` varchar(30) NOT NULL
,  `status` varchar(20) NOT NULL DEFAULT 'aktif'
,  `ditugaskan_oleh` integer DEFAULT NULL
,  `catatan` text DEFAULT NULL
,  `assigned_at` timestamp NOT NULL DEFAULT current_timestamp
,  `revoked_at` timestamp NULL DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
);
CREATE TABLE `konversi_shu` (
  `konversi_id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `anggota_id` integer  NOT NULL
,  `admin_id` integer  DEFAULT NULL
,  `nominal` decimal(15,2) NOT NULL
,  `tipe_konversi` varchar(255) NOT NULL DEFAULT 'ke_saldo_belanja'
,  `keterangan` varchar(255) DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
);
CREATE TABLE `migrations` (
  `id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `migration` varchar(255) NOT NULL
,  `batch` integer NOT NULL
);
CREATE TABLE `pembayaran_hutang` (
  `pembayaran_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `anggota_id` integer DEFAULT NULL
,  `kasir_id` integer DEFAULT NULL
,  `nominal` decimal(15,2) DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `approved_at` timestamp NULL DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  `metode_pembayaran` text  NOT NULL DEFAULT 'cash'
,  CONSTRAINT `pembayaran_hutang_ibfk_1` FOREIGN KEY (`anggota_id`) REFERENCES `anggota` (`anggota_id`)
,  CONSTRAINT `pembayaran_hutang_ibfk_2` FOREIGN KEY (`kasir_id`) REFERENCES `users` (`user_id`)
);
CREATE TABLE `pengeluaran_operasional` (
  `pengeluaran_id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `nama_pengeluaran` varchar(255) NOT NULL
,  `nominal` decimal(15,2) NOT NULL
,  `kategori` varchar(255) DEFAULT 'Operasional'
,  `tanggal` date NOT NULL
,  `keterangan` text DEFAULT NULL
,  `created_by` integer  DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
);
CREATE TABLE `personal_access_tokens` (
  `id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `tokenable_type` varchar(255) NOT NULL
,  `tokenable_id` integer  NOT NULL
,  `name` text NOT NULL
,  `token` varchar(64) NOT NULL
,  `abilities` text DEFAULT NULL
,  `last_used_at` timestamp NULL DEFAULT NULL
,  `expires_at` timestamp NULL DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
,  UNIQUE (`token`)
);
CREATE TABLE `push_subscriptions` (
  `id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `subscribable_type` varchar(255) NOT NULL
,  `subscribable_id` integer  NOT NULL
,  `endpoint` varchar(1024) NOT NULL
,  `public_key` varchar(255) DEFAULT NULL
,  `auth_token` varchar(255) DEFAULT NULL
,  `content_encoding` varchar(255) DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
,  UNIQUE (`endpoint`)
);
CREATE TABLE `riwayat_restock` (
  `restock_id` integer  NOT NULL PRIMARY KEY AUTOINCREMENT
,  `barang_id` integer NOT NULL
,  `admin_id` integer NOT NULL
,  `jumlah_tambah` integer NOT NULL
,  `harga_beli_satuan` decimal(15,2) NOT NULL
,  `total_biaya` decimal(15,2) NOT NULL
,  `sumber_dana` varchar(255) NOT NULL DEFAULT 'kas_koperasi'
,  `tanggal_kadaluarsa` date DEFAULT NULL
,  `catatan` text DEFAULT NULL
,  `created_at` timestamp NULL DEFAULT NULL
,  `updated_at` timestamp NULL DEFAULT NULL
);
CREATE TABLE `serah_terima_kasir` (
  `serah_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `kasir_from` integer DEFAULT NULL
,  `kasir_to` integer DEFAULT NULL
,  `hasil_opname` longtext DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `alasan_penolakan` varchar(225) DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  `updated_at` timestamp NOT NULL DEFAULT current_timestamp 
,  CONSTRAINT `serah_terima_kasir_ibfk_1` FOREIGN KEY (`kasir_from`) REFERENCES `users` (`user_id`)
,  CONSTRAINT `serah_terima_kasir_ibfk_2` FOREIGN KEY (`kasir_to`) REFERENCES `users` (`user_id`)
,  CONSTRAINT `serah_terima_kasir_ibfk_3` FOREIGN KEY (`kasir_from`) REFERENCES `users` (`user_id`)
,  CONSTRAINT `serah_terima_kasir_ibfk_4` FOREIGN KEY (`kasir_to`) REFERENCES `users` (`user_id`)
);
CREATE TABLE `sessions` (
  `id` varchar(255) NOT NULL
,  `user_id` integer  DEFAULT NULL
,  `ip_address` varchar(45) DEFAULT NULL
,  `user_agent` text DEFAULT NULL
,  `payload` longtext NOT NULL
,  `last_activity` integer NOT NULL
,  PRIMARY KEY (`id`)
);
CREATE TABLE `setoran_kasir` (
  `setoran_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `kasir_id` integer DEFAULT NULL
,  `nominal` decimal(15,2) DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `approved_by` integer DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  CONSTRAINT `setoran_kasir_ibfk_1` FOREIGN KEY (`kasir_id`) REFERENCES `users` (`user_id`)
,  CONSTRAINT `setoran_kasir_ibfk_2` FOREIGN KEY (`approved_by`) REFERENCES `users` (`user_id`)
);
CREATE TABLE `shu_distribusi` (
  `shu_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `anggota_id` integer DEFAULT NULL
,  `tahun` year(4) DEFAULT NULL
,  `shu_60_percent` decimal(15,2) DEFAULT NULL
,  `shu_10_percent` decimal(15,2) DEFAULT NULL
,  `shu_30_percent` decimal(15,2) DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  CONSTRAINT `shu_distribusi_ibfk_1` FOREIGN KEY (`anggota_id`) REFERENCES `anggota` (`anggota_id`)
);
CREATE TABLE `tarik_tunai` (
  `tarik_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `kode_penarikan` varchar(255) DEFAULT NULL
,  `anggota_id` integer DEFAULT NULL
,  `kasir_id` integer DEFAULT NULL
,  `nominal` decimal(15,2) DEFAULT NULL
,  `status` varchar(255) NOT NULL DEFAULT 'completed'
,  `sumber_dana` varchar(255) NOT NULL DEFAULT 'shu'
,  `transaksi_id` integer  DEFAULT NULL
,  `persetujuan_shu` integer NOT NULL DEFAULT 1
,  `approved_at` timestamp NULL DEFAULT NULL
,  `alasan_tolak` varchar(255) DEFAULT NULL
,  `keterangan` varchar(255) DEFAULT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  `updated_at` timestamp NULL DEFAULT NULL
,  CONSTRAINT `tarik_tunai_ibfk_1` FOREIGN KEY (`anggota_id`) REFERENCES `anggota` (`anggota_id`)
,  CONSTRAINT `tarik_tunai_ibfk_2` FOREIGN KEY (`kasir_id`) REFERENCES `users` (`user_id`)
);
CREATE TABLE `transaksi` (
  `transaksi_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `anggota_id` integer DEFAULT NULL
,  `kasir_id` integer DEFAULT NULL
,  `total_harga` decimal(15,2) DEFAULT NULL
,  `total_keuntungan` decimal(15,2) DEFAULT NULL
,  `metode_pembayaran` text  DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  CONSTRAINT `transaksi_ibfk_1` FOREIGN KEY (`anggota_id`) REFERENCES `anggota` (`anggota_id`)
,  CONSTRAINT `transaksi_ibfk_2` FOREIGN KEY (`kasir_id`) REFERENCES `users` (`user_id`)
);
CREATE TABLE `transaksi_backup` (
  `transaksi_id` integer NOT NULL DEFAULT 0
,  `anggota_id` integer DEFAULT NULL
,  `kasir_id` integer DEFAULT NULL
,  `total_harga` decimal(15,2) DEFAULT NULL
,  `total_keuntungan` decimal(15,2) DEFAULT NULL
,  `metode_pembayaran` text  DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
);
CREATE TABLE `transaksi_backup_cleanup` (
  `transaksi_id` integer NOT NULL DEFAULT 0
,  `anggota_id` integer DEFAULT NULL
,  `kasir_id` integer DEFAULT NULL
,  `total_harga` decimal(15,2) DEFAULT NULL
,  `total_keuntungan` decimal(15,2) DEFAULT NULL
,  `metode_pembayaran` text  DEFAULT NULL
,  `status` text  DEFAULT 'pending'
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
);
CREATE TABLE `transaksi_detail` (
  `detail_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `transaksi_id` integer DEFAULT NULL
,  `barang_id` integer DEFAULT NULL
,  `jumlah` integer DEFAULT NULL
,  `harga_satuan` decimal(15,2) DEFAULT NULL
,  `subtotal` decimal(15,2) DEFAULT NULL
,  `keuntungan` decimal(15,2) DEFAULT NULL
,  CONSTRAINT `transaksi_detail_ibfk_1` FOREIGN KEY (`transaksi_id`) REFERENCES `transaksi` (`transaksi_id`)
,  CONSTRAINT `transaksi_detail_ibfk_2` FOREIGN KEY (`barang_id`) REFERENCES `barang` (`barang_id`)
);
CREATE TABLE `transaksi_detail_backup` (
  `detail_id` integer NOT NULL DEFAULT 0
,  `transaksi_id` integer DEFAULT NULL
,  `barang_id` integer DEFAULT NULL
,  `jumlah` integer DEFAULT NULL
,  `harga_satuan` decimal(15,2) DEFAULT NULL
,  `subtotal` decimal(15,2) DEFAULT NULL
,  `keuntungan` decimal(15,2) DEFAULT NULL
);
CREATE TABLE `transaksi_detail_backup_cleanup` (
  `detail_id` integer NOT NULL DEFAULT 0
,  `transaksi_id` integer DEFAULT NULL
,  `barang_id` integer DEFAULT NULL
,  `jumlah` integer DEFAULT NULL
,  `harga_satuan` decimal(15,2) DEFAULT NULL
,  `subtotal` decimal(15,2) DEFAULT NULL
,  `keuntungan` decimal(15,2) DEFAULT NULL
);
CREATE TABLE `users` (
  `user_id` integer NOT NULL PRIMARY KEY AUTOINCREMENT
,  `username` varchar(50) DEFAULT NULL
,  `password_hash` varchar(255) DEFAULT NULL
,  `role` text  NOT NULL
,  `created_at` timestamp NOT NULL DEFAULT current_timestamp
,  UNIQUE (`username`)
);
CREATE INDEX "idx_tarik_tunai_idx_tarik_kasir_status" ON "tarik_tunai" (`kasir_id`,`status`);
CREATE INDEX "idx_tarik_tunai_idx_tarik_anggota_status" ON "tarik_tunai" (`anggota_id`,`status`);
CREATE INDEX "idx_shu_distribusi_idx_shu_anggota" ON "shu_distribusi" (`anggota_id`);
CREATE INDEX "idx_setoran_kasir_approved_by" ON "setoran_kasir" (`approved_by`);
CREATE INDEX "idx_setoran_kasir_idx_setor_kasir_status" ON "setoran_kasir" (`kasir_id`,`status`);
CREATE INDEX "idx_sessions_sessions_user_id_index" ON "sessions" (`user_id`);
CREATE INDEX "idx_sessions_sessions_last_activity_index" ON "sessions" (`last_activity`);
CREATE INDEX "idx_serah_terima_kasir_idx_st_to_status" ON "serah_terima_kasir" (`kasir_to`,`status`);
CREATE INDEX "idx_serah_terima_kasir_idx_st_from_status" ON "serah_terima_kasir" (`kasir_from`,`status`);
CREATE INDEX "idx_api_keys_api_keys_is_active_index" ON "api_keys" (`is_active`);
CREATE INDEX "idx_jabatan_anggota_jabatan_anggota_user_id_index" ON "jabatan_anggota" (`user_id`);
CREATE INDEX "idx_jabatan_anggota_jabatan_anggota_ditugaskan_oleh_index" ON "jabatan_anggota" (`ditugaskan_oleh`);
CREATE INDEX "idx_anggota_user_id" ON "anggota" (`user_id`);
CREATE INDEX "idx_riwayat_restock_riwayat_restock_barang_id_index" ON "riwayat_restock" (`barang_id`);
CREATE INDEX "idx_riwayat_restock_riwayat_restock_admin_id_index" ON "riwayat_restock" (`admin_id`);
CREATE INDEX "idx_pengeluaran_operasional_pengeluaran_operasional_tanggal_created_at_index" ON "pengeluaran_operasional" (`tanggal`,`created_at`);
CREATE INDEX "idx_transaksi_idx_transaksi_anggota" ON "transaksi" (`anggota_id`);
CREATE INDEX "idx_transaksi_idx_transaksi_kasir" ON "transaksi" (`kasir_id`);
CREATE INDEX "idx_transaksi_idx_trx_kasir_status_date" ON "transaksi" (`kasir_id`,`status`,`created_at`);
CREATE INDEX "idx_transaksi_idx_trx_anggota_date" ON "transaksi" (`anggota_id`,`created_at`);
CREATE INDEX "idx_transaksi_idx_trx_status_date" ON "transaksi" (`status`,`created_at`);
CREATE INDEX "idx_transaksi_idx_trx_metode" ON "transaksi" (`metode_pembayaran`);
CREATE INDEX "idx_pembayaran_hutang_idx_ph_kasir_status" ON "pembayaran_hutang" (`kasir_id`,`status`);
CREATE INDEX "idx_pembayaran_hutang_idx_ph_anggota_status" ON "pembayaran_hutang" (`anggota_id`,`status`);
CREATE INDEX "idx_transaksi_detail_barang_id" ON "transaksi_detail" (`barang_id`);
CREATE INDEX "idx_transaksi_detail_idx_detail_transaksi" ON "transaksi_detail" (`transaksi_id`,`barang_id`);
CREATE INDEX "idx_transaksi_detail_idx_trx_detail_composite" ON "transaksi_detail" (`transaksi_id`,`barang_id`);
CREATE INDEX "idx_push_subscriptions_push_subscriptions_subscribable_morph_idx" ON "push_subscriptions" (`subscribable_type`,`subscribable_id`);
CREATE INDEX "idx_personal_access_tokens_personal_access_tokens_tokenable_type_tokenable_id_index" ON "personal_access_tokens" (`tokenable_type`,`tokenable_id`);
CREATE INDEX "idx_personal_access_tokens_personal_access_tokens_expires_at_index" ON "personal_access_tokens" (`expires_at`);
END TRANSACTION;
