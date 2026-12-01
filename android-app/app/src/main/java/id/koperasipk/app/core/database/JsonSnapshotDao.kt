package id.koperasipk.app.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface JsonSnapshotDao {

    @Upsert
    suspend fun upsert(snapshot: CachedJsonSnapshotEntity)

    @Query("SELECT * FROM cached_json_snapshot WHERE cache_key = :key LIMIT 1")
    suspend fun getByKey(key: String): CachedJsonSnapshotEntity?

    @Query("DELETE FROM cached_json_snapshot WHERE cache_key = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM cached_json_snapshot")
    suspend fun clearAll()
}
