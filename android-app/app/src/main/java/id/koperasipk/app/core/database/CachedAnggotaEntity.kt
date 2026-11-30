package id.koperasipk.app.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_anggota",
    indices = [
        Index(value = ["nama_lengkap"]),
        Index(value = ["username"]),
    ],
)
data class CachedAnggotaEntity(
    @PrimaryKey
    @ColumnInfo(name = "user_id")
    val userId: Int,
    @ColumnInfo(name = "anggota_id")
    val anggotaId: Int = 0,
    @ColumnInfo(name = "username")
    val username: String = "",
    @ColumnInfo(name = "nama_lengkap")
    val namaLengkap: String = "",
    @ColumnInfo(name = "role")
    val role: String = "anggota",
    @ColumnInfo(name = "saldo")
    val saldo: Double = 0.0,
    @ColumnInfo(name = "hutang")
    val hutang: Double = 0.0,
    @ColumnInfo(name = "shu")
    val shu: Double = 0.0,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis(),
)
