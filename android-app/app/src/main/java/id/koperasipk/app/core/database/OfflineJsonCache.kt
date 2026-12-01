package id.koperasipk.app.core.database

import id.koperasipk.app.core.common.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.io.IOException

/**
 * Helper offline-first berbasis Network-First dengan Room JSON Snapshot Fallback.
 *
 * - Ketika jaringan sukses (`ApiResult.Success`), payload diserialisasi dan disimpan ke Room DB.
 * - Ketika gagal karena koneksi/jaringan (`IOException` / server down / HTTP 5xx), membaca snapshot
 *   terakhir dari Room DB apabila tersedia sehingga layar tidak menampilkan "Gagal Memuat Data".
 */
class OfflineJsonCache(
    val dao: JsonSnapshotDao,
    val json: Json,
) {
    suspend fun <T> save(key: String, serializer: KSerializer<T>, value: T) {
        try {
            val encoded = json.encodeToString(serializer, value)
            dao.upsert(
                CachedJsonSnapshotEntity(
                    cacheKey = key,
                    payloadJson = encoded,
                    updatedAt = System.currentTimeMillis(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Abaikan kegagalan penulisan cache agar tidak mengganggu alur utama
        }
    }

    suspend fun <T> read(key: String, serializer: KSerializer<T>): T? {
        return try {
            val entity = dao.getByKey(key) ?: return null
            json.decodeFromString(serializer, entity.payloadJson)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend inline fun <reified T> fetchWithFallback(
        key: String,
        noinline fallbackBuilder: (suspend () -> T?)? = null,
        crossinline networkCall: suspend () -> ApiResult<T>,
    ): ApiResult<T> {
        val serializer = json.serializersModule.serializer<T>()
        return when (val result = networkCall()) {
            is ApiResult.Success -> {
                save(key, serializer, result.data)
                result
            }
            is ApiResult.Error -> {
                if (shouldFallbackToCache(result)) {
                    val cached = read(key, serializer) ?: fallbackBuilder?.invoke()
                    if (cached != null) {
                        ApiResult.Success(cached)
                    } else {
                        result
                    }
                } else {
                    result
                }
            }
        }
    }

    fun shouldFallbackToCache(error: ApiResult.Error): Boolean {
        // Jangan gunakan cache jika sesi tidak valid (401/403) atau validasi input salah (422)
        val code = error.code
        if (code != null && code in listOf(401, 403, 422)) {
            return false
        }
        return error.cause is IOException || code == null || code >= 500
    }
}
