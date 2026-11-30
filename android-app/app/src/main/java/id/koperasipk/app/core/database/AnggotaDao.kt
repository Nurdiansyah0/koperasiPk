package id.koperasipk.app.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface AnggotaDao {

    @Upsert
    suspend fun upsertAll(items: List<CachedAnggotaEntity>)

    @Query("SELECT * FROM cached_anggota ORDER BY nama_lengkap ASC")
    suspend fun getAll(): List<CachedAnggotaEntity>

    @Query("DELETE FROM cached_anggota")
    suspend fun clear()

    @Transaction
    suspend fun replaceAll(items: List<CachedAnggotaEntity>) {
        clear()
        upsertAll(items)
    }
}
