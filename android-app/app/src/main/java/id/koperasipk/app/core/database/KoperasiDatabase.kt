package id.koperasipk.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.concurrent.Executors

@Database(
    entities = [
        CachedBarangEntity::class,
        CachedAnggotaEntity::class,
        CachedJsonSnapshotEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class KoperasiDatabase : RoomDatabase() {

    abstract fun barangDao(): BarangDao
    abstract fun anggotaDao(): AnggotaDao
    abstract fun jsonSnapshotDao(): JsonSnapshotDao

    companion object {
        private const val DB_NAME = "koperasi_pk_cache.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_anggota` (
                        `user_id` INTEGER NOT NULL,
                        `anggota_id` INTEGER NOT NULL,
                        `username` TEXT NOT NULL,
                        `nama_lengkap` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `saldo` REAL NOT NULL,
                        `hutang` REAL NOT NULL,
                        `shu` REAL NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`user_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_anggota_nama_lengkap` ON `cached_anggota` (`nama_lengkap`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_anggota_username` ON `cached_anggota` (`username`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_barang_new` (
                        `barang_id` INTEGER NOT NULL,
                        `nama_barang` TEXT NOT NULL,
                        `gambar` TEXT,
                        `kategori` TEXT,
                        `stok` INTEGER NOT NULL,
                        `stok_toko` INTEGER NOT NULL,
                        `stok_gudang` INTEGER NOT NULL,
                        `harga_jual` REAL NOT NULL,
                        `harga_modal` REAL NOT NULL,
                        `pkm` INTEGER NOT NULL,
                        `satuan` TEXT,
                        `tgl_kadaluarsa_toko` TEXT,
                        `tgl_kadaluarsa_gudang` TEXT,
                        `status_kadaluarsa_toko` TEXT,
                        `status_kadaluarsa_gudang` TEXT,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`barang_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `cached_barang_new` (
                        `barang_id`, `nama_barang`, `gambar`, `kategori`, `stok`, `stok_toko`, `stok_gudang`,
                        `harga_jual`, `harga_modal`, `pkm`, `satuan`, `tgl_kadaluarsa_toko`,
                        `tgl_kadaluarsa_gudang`, `status_kadaluarsa_toko`, `status_kadaluarsa_gudang`, `updated_at`
                    )
                    SELECT
                        `barang_id`, `nama_barang`, NULL, `kategori`, `stok`, `stok_toko`, `stok_gudang`,
                        `harga_jual`, `harga_modal`, `pkm`, `satuan`, `tgl_kadaluarsa_toko`,
                        `tgl_kadaluarsa_gudang`, `status_kadaluarsa_toko`, `status_kadaluarsa_gudang`, `updated_at`
                    FROM `cached_barang`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cached_barang`")
                db.execSQL("ALTER TABLE `cached_barang_new` RENAME TO `cached_barang`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_barang_nama_barang` ON `cached_barang` (`nama_barang`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_barang_kategori` ON `cached_barang` (`kategori`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_json_snapshot` (
                        `cache_key` TEXT NOT NULL,
                        `payload_json` TEXT NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`cache_key`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: KoperasiDatabase? = null

        fun getInstance(context: Context): KoperasiDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(appContext: Context): KoperasiDatabase {
            return Room.databaseBuilder(
                appContext,
                KoperasiDatabase::class.java,
                DB_NAME,
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .setQueryExecutor(Executors.newFixedThreadPool(4))
                .setTransactionExecutor(Executors.newSingleThreadExecutor())
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration()
                .build()
        }
    }
}
