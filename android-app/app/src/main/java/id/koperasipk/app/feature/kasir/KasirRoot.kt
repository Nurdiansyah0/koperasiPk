package id.koperasipk.app.feature.kasir

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.koperasipk.app.AppContainer
import id.koperasipk.app.KasirDeepLink
import id.koperasipk.app.core.datastore.UserSession
import id.koperasipk.app.core.designsystem.BottomNavItem
import id.koperasipk.app.core.designsystem.KoperasiBottomBar
import id.koperasipk.app.core.notification.OrderNotificationHelper
import id.koperasipk.app.feature.akun.AkunSayaScreen
import id.koperasipk.app.feature.anggota.HistoriShuScreen
import id.koperasipk.app.feature.anggota.HistoriShuViewModel
import id.koperasipk.app.feature.anggota.KeuanganScreen
import id.koperasipk.app.feature.anggota.KeuanganViewModel
import id.koperasipk.app.feature.anggota.createAnggotaRepository
import id.koperasipk.app.feature.kasir.components.KasirLiveBanner
import id.koperasipk.app.feature.kasir.data.KasirApi
import id.koperasipk.app.feature.kasir.data.NetworkKasirRepository
import id.koperasipk.app.feature.kasir.notification.KasirOrderMonitorService
import id.koperasipk.app.feature.kasir.ui.dashboard.KasirDashboardScreen
import id.koperasipk.app.feature.kasir.ui.dashboard.KasirDashboardViewModel
import id.koperasipk.app.feature.kasir.ui.hutang.PembayaranHutangScreen
import id.koperasipk.app.feature.kasir.ui.hutang.PembayaranHutangViewModel
import id.koperasipk.app.feature.kasir.ui.pesanan.PesananAnggotaScreen
import id.koperasipk.app.feature.kasir.ui.pesanan.PesananAnggotaViewModel
import id.koperasipk.app.feature.kasir.ui.pos.PosScreen
import id.koperasipk.app.feature.kasir.ui.pos.PosViewModel
import id.koperasipk.app.feature.kasir.ui.riwayat.RiwayatTransaksiScreen
import id.koperasipk.app.feature.kasir.ui.riwayat.RiwayatTransaksiViewModel
import id.koperasipk.app.feature.kasir.ui.riwayatkasir.RiwayatKasirScreen
import id.koperasipk.app.feature.kasir.ui.riwayatkasir.RiwayatKasirViewModel
import id.koperasipk.app.feature.kasir.ui.serahterima.BuatSerahTerimaScreen
import id.koperasipk.app.feature.kasir.ui.serahterima.BuatSerahTerimaViewModel
import id.koperasipk.app.feature.kasir.ui.serahterima.SerahTerimaScreen
import id.koperasipk.app.feature.kasir.ui.serahterima.SerahTerimaViewModel
import id.koperasipk.app.feature.kasir.ui.setoran.SetoranKasirScreen
import id.koperasipk.app.feature.kasir.ui.setoran.SetoranKasirViewModel
import id.koperasipk.app.feature.kasir.ui.tariktunai.TarikTunaiScreen
import id.koperasipk.app.feature.kasir.ui.tariktunai.TarikTunaiViewModel

private object KasirRoutes {
    const val DASHBOARD = "kasir/dashboard"
    const val POS = "kasir/pos"
    const val PESANAN = "kasir/pesanan"
    const val LAINNYA = "kasir/lainnya"
    const val AKUN = "kasir/akun"

    const val HUTANG = "kasir/hutang"
    const val RIWAYAT = "kasir/riwayat"
    const val RIWAYAT_KASIR = "kasir/riwayat-kasir"
    const val SETORAN = "kasir/setoran"
    const val TARIK_TUNAI = "kasir/tarik-tunai"
    const val SERAH_TERIMA = "kasir/serah-terima"
    const val BUAT_SERAH_TERIMA = "kasir/serah-terima/buat"
    const val HISTORI_SHU = "kasir/histori-shu"
}

@Composable
fun KasirRoot(
    container: AppContainer,
    session: UserSession,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    pendingDeepLink: KasirDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val repository = remember(container) {
        NetworkKasirRepository(
            api = container.createService<KasirApi>(),
            json = container.json,
            barangDao = container.database.barangDao(),
            anggotaDao = container.database.anggotaDao(),
            offlineCache = container.offlineCache,
        )
    }
    val shellViewModel: KasirShellViewModel = viewModel(
        key = "kasir_shell_${session.userId}_${session.username}",
        factory = KasirShellViewModel.factory(repository),
    )
    val shellState by shellViewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // 1. Request Runtime Permission POST_NOTIFICATIONS untuk Android 13+ (API 33+)
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            KasirOrderMonitorService.start(context)
        }
    }

    LaunchedEffect(Unit) {
        OrderNotificationHelper.createNotificationChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val isGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!isGranted) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                KasirOrderMonitorService.start(context)
            }
        } else {
            KasirOrderMonitorService.start(context)
        }
    }

    // 2. Memicu Heads-Up System Notification dari status bar atas layar & bangunkan layar ponsel
    LaunchedEffect(shellState.activeOrderAlert) {
        shellState.activeOrderAlert?.let { order ->
            OrderNotificationHelper.notifyIncomingOrder(context, order)
        }
    }

    // Lifecycle-aware polling /kasir/latest-pending-orders setiap 15 detik hanya saat STARTED
    LaunchedEffect(lifecycleOwner, shellViewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            shellViewModel.runPollingLoop()
        }
    }

    val navigateToTopLevel: (String) -> Unit = remember(navController) {
        { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(shellViewModel) {
        shellViewModel.effects.collect { effect ->
            when (effect) {
                KasirShellEffect.NavigateToPesanan -> navController.navigate(KasirRoutes.PESANAN) {
                    launchSingleTop = true
                }
                KasirShellEffect.NavigateToHutang -> navController.navigate(KasirRoutes.HUTANG) {
                    launchSingleTop = true
                }
                KasirShellEffect.NavigateToSerahTerima -> navController.navigate(KasirRoutes.SERAH_TERIMA) {
                    launchSingleTop = true
                }
                KasirShellEffect.NavigateToTarikTunai -> navController.navigate(KasirRoutes.TARIK_TUNAI) {
                    launchSingleTop = true
                }
                is KasirShellEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }

    LaunchedEffect(pendingDeepLink) {
        val deepLink = pendingDeepLink ?: return@LaunchedEffect
        when (deepLink.route) {
            KasirRoutes.PESANAN -> {
                shellViewModel.onEvent(KasirShellEvent.DismissOrderAlert)
                navController.navigate(KasirRoutes.PESANAN) {
                    launchSingleTop = true
                }
                shellViewModel.onEvent(KasirShellEvent.PollNow)
            }
        }
        onDeepLinkConsumed()
    }

    val bottomItems = remember {
        listOf(
            BottomNavItem(
                route = KasirRoutes.DASHBOARD,
                label = "Home",
                icon = Icons.Rounded.Home,
            ),
            BottomNavItem(
                route = KasirRoutes.RIWAYAT_KASIR,
                label = "Riwayat",
                icon = Icons.Rounded.History,
            ),
            BottomNavItem(
                route = KasirRoutes.LAINNYA,
                label = "Keuangan",
                icon = Icons.Rounded.AccountBalanceWallet,
            ),
            BottomNavItem(
                route = KasirRoutes.AKUN,
                label = "Akun",
                icon = Icons.Rounded.AccountCircle,
            ),
        )
    }

    val showBottomBar = currentRoute in setOf(
        KasirRoutes.DASHBOARD,
        KasirRoutes.RIWAYAT_KASIR,
        KasirRoutes.LAINNYA,
        KasirRoutes.AKUN,
    )

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                KoperasiBottomBar(
                    items = bottomItems,
                    currentRoute = currentRoute,
                    onItemClick = { item -> navigateToTopLevel(item.route) },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            val posVm: PosViewModel = viewModel(
                factory = PosViewModel.factory(repository),
            )

            NavHost(
                navController = navController,
                startDestination = KasirRoutes.DASHBOARD,
            ) {
                composable(KasirRoutes.DASHBOARD) {
                    val vm: KasirDashboardViewModel = viewModel(
                        factory = KasirDashboardViewModel.factory(repository),
                    )
                    KasirDashboardScreen(
                        viewModel = vm,
                        posViewModel = posVm,
                        onOpenPos = { navController.navigate(KasirRoutes.POS) },
                        onOpenPesanan = { navController.navigate(KasirRoutes.PESANAN) },
                        onOpenHutang = { navController.navigate(KasirRoutes.HUTANG) },
                        onOpenSetoran = { navController.navigate(KasirRoutes.SETORAN) },
                        onOpenSerahTerima = { navController.navigate(KasirRoutes.SERAH_TERIMA) },
                        onOpenRiwayat = { navController.navigate(KasirRoutes.RIWAYAT) },
                        onOpenHistoriShu = { navController.navigate(KasirRoutes.HISTORI_SHU) },
                    )
                }

                composable(KasirRoutes.POS) {
                    PosScreen(
                        viewModel = posVm,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(KasirRoutes.PESANAN) {
                    val vm: PesananAnggotaViewModel = viewModel(
                        factory = PesananAnggotaViewModel.factory(repository),
                    )
                    PesananAnggotaScreen(
                        viewModel = vm,
                        orderRefreshTick = shellState.orderRefreshTick,
                        onBack = { navController.popBackStack() },
                        onOrdersMutated = {
                            shellViewModel.onEvent(KasirShellEvent.PollNow)
                        },
                    )
                }

                composable(KasirRoutes.LAINNYA) {
                    val anggotaRepo = remember(container) { createAnggotaRepository(container) }
                    val vm: KeuanganViewModel = viewModel(
                        factory = KeuanganViewModel.factory(anggotaRepo),
                    )
                    KeuanganScreen(viewModel = vm)
                }

                composable(KasirRoutes.AKUN) {
                    AkunSayaScreen(
                        container = container,
                        session = session,
                        onLogout = {
                            KasirOrderMonitorService.stop(context)
                            onLogout()
                        },
                    )
                }

                composable(KasirRoutes.HUTANG) {
                    val vm: PembayaranHutangViewModel = viewModel(
                        factory = PembayaranHutangViewModel.factory(repository),
                    )
                    PembayaranHutangScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(KasirRoutes.RIWAYAT) {
                    val vm: RiwayatTransaksiViewModel = viewModel(
                        factory = RiwayatTransaksiViewModel.factory(repository),
                    )
                    RiwayatTransaksiScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(KasirRoutes.RIWAYAT_KASIR) {
                    val vm: RiwayatKasirViewModel = viewModel(
                        factory = RiwayatKasirViewModel.factory(repository),
                    )
                    RiwayatKasirScreen(viewModel = vm)
                }

                composable(KasirRoutes.SETORAN) {
                    val vm: SetoranKasirViewModel = viewModel(
                        factory = SetoranKasirViewModel.factory(repository),
                    )
                    SetoranKasirScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(KasirRoutes.TARIK_TUNAI) {
                    val vm: TarikTunaiViewModel = viewModel(
                        factory = TarikTunaiViewModel.factory(repository),
                    )
                    TarikTunaiScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(KasirRoutes.SERAH_TERIMA) {
                    val vm: SerahTerimaViewModel = viewModel(
                        factory = SerahTerimaViewModel.factory(repository),
                    )
                    SerahTerimaScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenCreate = { navController.navigate(KasirRoutes.BUAT_SERAH_TERIMA) },
                        onOpenSetoran = { navController.navigate(KasirRoutes.SETORAN) },
                    )
                }

                composable(KasirRoutes.BUAT_SERAH_TERIMA) {
                    val vm: BuatSerahTerimaViewModel = viewModel(
                        factory = BuatSerahTerimaViewModel.factory(repository),
                    )
                    BuatSerahTerimaScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onSuccess = {
                            navController.popBackStack()
                        },
                    )
                }

                composable(KasirRoutes.HISTORI_SHU) {
                    val anggotaRepo = remember(container) { createAnggotaRepository(container) }
                    val vm: HistoriShuViewModel = viewModel(
                        factory = HistoriShuViewModel.factory(anggotaRepo),
                    )
                    HistoriShuScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
        }

        KasirLiveBanner(
            alert = shellState.activeLiveAlert,
            onDismiss = { shellViewModel.onEvent(KasirShellEvent.DismissLiveAlert) },
            onOpen = { shellViewModel.onEvent(KasirShellEvent.OpenFromLiveAlert) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
