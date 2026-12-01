package id.koperasipk.app.core.crash

import io.sentry.Sentry
import io.sentry.SentryLevel

/**
 * CrashReporter — wrapper tipis di atas Sentry untuk error reporting
 * yang terasa natural di Kotlin.
 *
 * Kenapa wrapper? Supaya kalau suatu hari ganti SDK (Firebase Crashlytics,
 * Bugsnag, dsb.), cukup ubah satu file ini — tidak perlu refactor semua handler.
 *
 * Usage di ViewModel / Repository:
 *
 *   try {
 *       val res = repository.submitRestock(request)
 *   } catch (e: Exception) {
 *       CrashReporter.capture(e, "gagal submit restock") {
 *           setTag("barang_id", barangId.toString())
 *           setTag("jumlah", jumlah.toString())
 *       }
 *       // ... handle error ke UI
 *   }
 */
object CrashReporter {

    /**
     * Kirim exception ke Sentry dengan konteks opsional.
     * Jika Sentry tidak aktif (DSN kosong), tidak ada efek sama sekali.
     */
    fun capture(
        throwable: Throwable,
        context: String? = null,
        level: SentryLevel = SentryLevel.ERROR,
        extras: (io.sentry.IScope.() -> Unit)? = null,
    ) {
        Sentry.withScope { scope ->
            scope.level = level
            if (context != null) {
                scope.setTag("context", context)
            }
            extras?.invoke(scope)
            Sentry.captureException(throwable)
        }
    }

    /**
     * Kirim pesan (non-exception) ke Sentry.
     * Berguna untuk warning bisnis yang tidak throw exception.
     *
     * Contoh: stok negatif terdeteksi, perhitungan SHU anomali, dsb.
     */
    fun captureMessage(
        message: String,
        level: SentryLevel = SentryLevel.WARNING,
        extras: (io.sentry.IScope.() -> Unit)? = null,
    ) {
        Sentry.withScope { scope ->
            scope.level = level
            extras?.invoke(scope)
            Sentry.captureMessage(message)
        }
    }

    /**
     * Set identitas user aktif ke Sentry session.
     * Panggil setelah login berhasil di AuthRepository / SessionManager.
     */
    fun setUser(userId: Int, username: String, role: String) {
        Sentry.setUser(
            io.sentry.protocol.User().apply {
                id = userId.toString()
                this.username = username
                data = mapOf("role" to role)
            }
        )
    }

    /**
     * Hapus identitas user saat logout.
     */
    fun clearUser() {
        Sentry.setUser(null)
    }
}
