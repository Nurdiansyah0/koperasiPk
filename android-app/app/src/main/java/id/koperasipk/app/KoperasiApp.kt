package id.koperasipk.app

import android.app.Application
import android.content.Context
import android.os.StrictMode
import id.koperasipk.app.core.database.KoperasiDatabase
import id.koperasipk.app.core.database.OfflineJsonCache
import id.koperasipk.app.core.datastore.SessionManager
import id.koperasipk.app.core.datastore.TokenStore
import id.koperasipk.app.core.network.KoperasiApi
import id.koperasipk.app.core.network.NetworkModule
import id.koperasipk.app.core.update.AppUpdateManager
import id.koperasipk.app.feature.auth.AuthRepository
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import retrofit2.Retrofit

class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext
    private val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val json: Json = NetworkModule.json
    val tokenStore: TokenStore = TokenStore(appContext)
    val sessionManager: SessionManager = SessionManager(tokenStore, appScope)
    val okHttpClient: OkHttpClient = NetworkModule.createOkHttpClient(sessionManager)
    val retrofit: Retrofit = NetworkModule.createRetrofit(
        okHttpClient = okHttpClient,
        baseUrl = BuildConfig.API_BASE_URL,
        json = json,
    )
    val database: KoperasiDatabase = KoperasiDatabase.getInstance(appContext)
    val offlineCache: OfflineJsonCache = OfflineJsonCache(
        dao = database.jsonSnapshotDao(),
        json = json,
    )
    val koperasiApi: KoperasiApi = retrofit.create(KoperasiApi::class.java)
    val authRepository: AuthRepository = AuthRepository(
        api = koperasiApi,
        sessionManager = sessionManager,
        json = json,
        offlineCache = offlineCache,
    )
    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        appContext = appContext,
        json = json,
    )

    inline fun <reified T> createService(): T = retrofit.create(T::class.java)
}

class KoperasiApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // ── Sentry: crash & error tracking ─────────────────────────────────
        // DSN dibaca dari BuildConfig (di-inject via local.properties / CI secret)
        // Jika DSN kosong → Sentry otomatis dinonaktifkan, tidak ada efek
        val sentryDsn = BuildConfig.SENTRY_DSN
        if (sentryDsn.isNotBlank()) {
            SentryAndroid.init(this) { options ->
                options.dsn = sentryDsn
                options.environment = if (BuildConfig.DEBUG) "development" else "production"
                options.release = "koperasi-pk@${BuildConfig.VERSION_NAME}"
                // Capture 10% request untuk performance tracing (cukup untuk free tier)
                options.tracesSampleRate = if (BuildConfig.DEBUG) 0.0 else 0.1
                // Jangan kirim data sensitif (saldo, password, token) ke Sentry
                options.isSendDefaultPii = false
            }
        }
        // ───────────────────────────────────────────────────────────────────

        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectActivityLeaks()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .penaltyLog()
                    .build()
            )
        }
    }
}
