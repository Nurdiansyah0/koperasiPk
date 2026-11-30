package id.koperasipk.app.feature.kasir

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import id.koperasipk.app.core.designsystem.KoperasiTheme
import id.koperasipk.app.feature.kasir.components.KasirLiveBanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OrderAlertBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun livePopupBanner_displaysAllAlertTypes_andHandlesClickAndDismiss() {
        var alertState by mutableStateOf<KasirLiveAlert?>(null)
        val openedTypes = mutableListOf<KasirAlertType>()
        var dismissCount = 0

        composeRule.setContent {
            KoperasiTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    KasirLiveBanner(
                        alert = alertState,
                        onDismiss = {
                            dismissCount++
                            alertState = null
                        },
                        onOpen = {
                            alertState?.let { openedTypes.add(it.type) }
                            alertState = null
                        },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }

        // 1. Pesanan Masuk
        composeRule.runOnUiThread {
            alertState = KasirLiveAlert(
                type = KasirAlertType.PESANAN,
                refId = 888,
                title = "Budi Santoso",
                subtitle = "2x Indomie Goreng, 1x Aqua 600ml",
                amount = 15000.0,
            )
        }
        composeRule.onNodeWithText("PESANAN BARU").assertIsDisplayed()
        composeRule.onNodeWithText("#TRX-888").assertIsDisplayed()
        Thread.sleep(1500)
        composeRule.onNodeWithText("Lihat").performClick()

        // 2. Pembayaran Hutang
        composeRule.runOnUiThread {
            alertState = KasirLiveAlert(
                type = KasirAlertType.HUTANG,
                refId = 45,
                title = "Siti Aminah",
                subtitle = "Konfirmasi pembayaran hutang",
                amount = 100000.0,
            )
        }
        composeRule.onNodeWithText("BAYAR HUTANG").assertIsDisplayed()
        composeRule.onNodeWithText("#HTG-45").assertIsDisplayed()
        Thread.sleep(1500)
        composeRule.onNodeWithText("Lihat").performClick()

        // 3. Serah Terima Shift
        composeRule.runOnUiThread {
            alertState = KasirLiveAlert(
                type = KasirAlertType.SERAH_TERIMA,
                refId = 12,
                title = "Andi Pratama",
                subtitle = "Pengajuan serah terima shift masuk",
                amount = 0.0,
            )
        }
        composeRule.onNodeWithText("SERAH TERIMA").assertIsDisplayed()
        composeRule.onNodeWithText("#ST-12").assertIsDisplayed()
        Thread.sleep(1500)
        composeRule.onNodeWithText("Lihat").performClick()

        // 4. Tarik Tunai + uji tombol Tutup (X)
        composeRule.runOnUiThread {
            alertState = KasirLiveAlert(
                type = KasirAlertType.TARIK_TUNAI,
                refId = 77,
                title = "Rina Wijaya",
                subtitle = "Tiket #TT-077",
                amount = 200000.0,
            )
        }
        composeRule.onNodeWithText("TARIK TUNAI").assertIsDisplayed()
        composeRule.onNodeWithText("#TT-77").assertIsDisplayed()
        Thread.sleep(1500)
        composeRule.onNodeWithContentDescription("Tutup notifikasi").performClick()

        assertEquals(
            listOf(KasirAlertType.PESANAN, KasirAlertType.HUTANG, KasirAlertType.SERAH_TERIMA),
            openedTypes,
        )
        assertTrue("onDismiss should be triggered", dismissCount == 1)
    }
}
