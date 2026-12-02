package id.koperasipk.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import id.koperasipk.app.core.designsystem.KoperasiTheme
import id.koperasipk.app.core.designsystem.LoadingState
import id.koperasipk.app.core.update.AppUpdateDialog
import id.koperasipk.app.feature.admin.AdminRoot
import id.koperasipk.app.feature.anggota.AnggotaRoot
import id.koperasipk.app.feature.auth.AuthViewModel
import id.koperasipk.app.feature.auth.LoginScreen
import id.koperasipk.app.feature.auth.ResetPasswordScreen
import id.koperasipk.app.feature.auth.ResetPasswordViewModel
import id.koperasipk.app.feature.kasir.KasirRoot
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.launch

private object AuthRoutes {
    const val LOGIN = "login"
    const val RESET_PASSWORD = "reset-password"
}

data class KasirDeepLink(
    val route: String,
    val transaksiId: Int? = null,
    val nonce: Long = 0L,
)

object DeepLinkIntentParser {
    const val EXTRA_NAVIGATE_TO = "NAVIGATE_TO"
    const val EXTRA_TRANSAKSI_ID = "TRANSAKSI_ID"
    const val ROUTE_KASIR_PESANAN = "kasir/pesanan"

    private val sequence = AtomicLong(0L)

    fun parse(
        navigateTo: String?,
        transaksiId: Int? = null,
        nonce: Long = nextNonce(),
    ): KasirDeepLink? {
        val normalizedRoute = navigateTo?.trim()?.removePrefix("/")?.lowercase()
        if (normalizedRoute != ROUTE_KASIR_PESANAN) return null
        val validTransaksiId = transaksiId?.takeIf { it > 0 }
        return KasirDeepLink(
            route = ROUTE_KASIR_PESANAN,
            transaksiId = validTransaksiId,
            nonce = nonce,
        )
    }

    fun parseRaw(
        navigateTo: String?,
        transaksiIdRaw: String?,
        nonce: Long = nextNonce(),
    ): KasirDeepLink? {
        return parse(
            navigateTo = navigateTo,
            transaksiId = transaksiIdRaw?.trim()?.toIntOrNull(),
            nonce = nonce,
        )
    }

    fun fromIntent(intent: Intent?, nonce: Long = nextNonce()): KasirDeepLink? {
        if (intent == null) return null
        val navigateTo = intent.getStringExtra(EXTRA_NAVIGATE_TO)
        val intExtra = if (intent.hasExtra(EXTRA_TRANSAKSI_ID)) {
            intent.getIntExtra(EXTRA_TRANSAKSI_ID, -1)
        } else {
            -1
        }
        val resolvedId = if (intExtra > 0) {
            intExtra
        } else {
            intent.getStringExtra(EXTRA_TRANSAKSI_ID)?.trim()?.toIntOrNull()
        }
        return parse(
            navigateTo = navigateTo,
            transaksiId = resolvedId,
            nonce = nonce,
        )
    }

    fun clearExtras(intent: Intent?) {
        intent?.removeExtra(EXTRA_NAVIGATE_TO)
        intent?.removeExtra(EXTRA_TRANSAKSI_ID)
    }

    private fun nextNonce(): Long = sequence.incrementAndGet()
}

class MainActivity : ComponentActivity() {

    private var pendingDeepLink by mutableStateOf<KasirDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        enableEdgeToEdge()

        pendingDeepLink = if (savedInstanceState == null) {
            consumeDeepLinkFromIntent(intent)
        } else {
            val savedRoute = savedInstanceState.getString(KEY_PENDING_DEEP_LINK_ROUTE)
            val savedTransaksiId = savedInstanceState.getInt(KEY_PENDING_DEEP_LINK_TRANSAKSI_ID, -1)
                .takeIf { it > 0 }
            val savedNonce = savedInstanceState.getLong(KEY_PENDING_DEEP_LINK_NONCE, 0L)
            if (savedRoute != null) {
                DeepLinkIntentParser.parse(
                    navigateTo = savedRoute,
                    transaksiId = savedTransaksiId,
                    nonce = savedNonce,
                )
            } else {
                null
            }
        }

        val container = (application as KoperasiApp).container

        setContent {
            KoperasiTheme {
                val isInitialized by container.sessionManager.isInitialized.collectAsStateWithLifecycle()
                val session by container.sessionManager.sessionFlow.collectAsStateWithLifecycle()
                val updateState by container.appUpdateManager.state.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                val activityContext = LocalContext.current

                LaunchedEffect(Unit) {
                    container.appUpdateManager.autoCheckOnce()
                }

                AppUpdateDialog(
                    state = updateState,
                    onUpdateClick = {
                        scope.launch { container.appUpdateManager.downloadAndInstall(activityContext) }
                    },
                    onDismiss = { container.appUpdateManager.dismissDialog() },
                )

                val currentSession = session
                LaunchedEffect(currentSession?.role) {
                    val role = currentSession?.role
                    if (role != null && !role.equals("kasir", ignoreCase = true)) {
                        pendingDeepLink = null
                    }
                }

                when {
                    !isInitialized -> {
                        LoadingState(message = "Menyiapkan sesi...")
                    }
                    currentSession == null -> {
                        val authNavController = rememberNavController()
                        NavHost(
                            navController = authNavController,
                            startDestination = AuthRoutes.LOGIN,
                        ) {
                            composable(AuthRoutes.LOGIN) {
                                val authViewModel: AuthViewModel = viewModel(
                                    factory = AuthViewModel.factory(container.authRepository),
                                )
                                LoginScreen(
                                    viewModel = authViewModel,
                                    onForgotPassword = {
                                        authNavController.navigate(AuthRoutes.RESET_PASSWORD) {
                                            launchSingleTop = true
                                        }
                                    },
                                )
                            }
                            composable(AuthRoutes.RESET_PASSWORD) {
                                val resetViewModel: ResetPasswordViewModel = viewModel(
                                    factory = ResetPasswordViewModel.factory(container.authRepository),
                                )
                                ResetPasswordScreen(
                                    viewModel = resetViewModel,
                                    onBackToLogin = {
                                        authNavController.popBackStack()
                                    },
                                )
                            }
                        }
                    }
                    else -> {
                        val onLogout: () -> Unit = {
                            pendingDeepLink = null
                            scope.launch { container.authRepository.logout() }
                        }
                        when (currentSession.role.lowercase()) {
                            "admin" -> AdminRoot(
                                container = container,
                                session = currentSession,
                                onLogout = onLogout,
                            )
                            "kasir" -> KasirRoot(
                                container = container,
                                session = currentSession,
                                onLogout = onLogout,
                                pendingDeepLink = pendingDeepLink,
                                onDeepLinkConsumed = { pendingDeepLink = null },
                            )
                            else -> AnggotaRoot(
                                container = container,
                                session = currentSession,
                                onLogout = onLogout,
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDeepLinkFromIntent(intent)?.let { deepLink ->
            pendingDeepLink = deepLink
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingDeepLink?.let { deepLink ->
            outState.putString(KEY_PENDING_DEEP_LINK_ROUTE, deepLink.route)
            deepLink.transaksiId?.let { outState.putInt(KEY_PENDING_DEEP_LINK_TRANSAKSI_ID, it) }
            outState.putLong(KEY_PENDING_DEEP_LINK_NONCE, deepLink.nonce)
        }
    }

    private fun consumeDeepLinkFromIntent(intent: Intent?): KasirDeepLink? {
        val parsed = DeepLinkIntentParser.fromIntent(intent)
        if (parsed != null) {
            DeepLinkIntentParser.clearExtras(intent)
        }
        return parsed
    }

    private companion object {
        const val KEY_PENDING_DEEP_LINK_ROUTE = "pending_deep_link_route"
        const val KEY_PENDING_DEEP_LINK_TRANSAKSI_ID = "pending_deep_link_transaksi_id"
        const val KEY_PENDING_DEEP_LINK_NONCE = "pending_deep_link_nonce"
    }
}
