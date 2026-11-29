package id.koperasipk.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkIntentParserTest {

    @Test
    fun `parse returns KasirDeepLink for kasir pesanan route with positive transaksiId`() {
        val result = DeepLinkIntentParser.parse(
            navigateTo = "kasir/pesanan",
            transaksiId = 42,
        )

        assertNotNull(result)
        assertEquals(DeepLinkIntentParser.ROUTE_KASIR_PESANAN, result?.route)
        assertEquals(42, result?.transaksiId)
    }

    @Test
    fun `parse allows monitor notification deep link without transaksiId`() {
        val result = DeepLinkIntentParser.parse(
            navigateTo = "kasir/pesanan",
            transaksiId = null,
        )

        assertNotNull(result)
        assertEquals(DeepLinkIntentParser.ROUTE_KASIR_PESANAN, result?.route)
        assertNull(result?.transaksiId)
    }

    @Test
    fun `parse normalizes whitespace leading slash and casing`() {
        val result = DeepLinkIntentParser.parse(
            navigateTo = "  /Kasir/Pesanan  ",
            transaksiId = 7,
        )

        assertNotNull(result)
        assertEquals("kasir/pesanan", result?.route)
        assertEquals(7, result?.transaksiId)
    }

    @Test
    fun `parse drops non positive transaksiId`() {
        val zeroId = DeepLinkIntentParser.parse(navigateTo = "kasir/pesanan", transaksiId = 0)
        val negativeId = DeepLinkIntentParser.parse(navigateTo = "kasir/pesanan", transaksiId = -1)

        assertNotNull(zeroId)
        assertNull(zeroId?.transaksiId)
        assertNotNull(negativeId)
        assertNull(negativeId?.transaksiId)
    }

    @Test
    fun `parseRaw extracts numeric string transaksiId and ignores invalid string`() {
        val valid = DeepLinkIntentParser.parseRaw(
            navigateTo = "kasir/pesanan",
            transaksiIdRaw = " 108 ",
        )
        val invalid = DeepLinkIntentParser.parseRaw(
            navigateTo = "kasir/pesanan",
            transaksiIdRaw = "abc",
        )
        val nonPositive = DeepLinkIntentParser.parseRaw(
            navigateTo = "kasir/pesanan",
            transaksiIdRaw = "0",
        )

        assertEquals(108, valid?.transaksiId)
        assertNotNull(invalid)
        assertNull(invalid?.transaksiId)
        assertNotNull(nonPositive)
        assertNull(nonPositive?.transaksiId)
    }

    @Test
    fun `parse returns null for null blank or unsupported routes`() {
        assertNull(DeepLinkIntentParser.parse(navigateTo = null, transaksiId = 1))
        assertNull(DeepLinkIntentParser.parse(navigateTo = "", transaksiId = 1))
        assertNull(DeepLinkIntentParser.parse(navigateTo = "   ", transaksiId = 1))
        assertNull(DeepLinkIntentParser.parse(navigateTo = "kasir/pos", transaksiId = 1))
        assertNull(DeepLinkIntentParser.parse(navigateTo = "admin/dashboard", transaksiId = 1))
    }

    @Test
    fun `fromIntent and clearExtras safely handle null intent`() {
        assertNull(DeepLinkIntentParser.fromIntent(null))
        DeepLinkIntentParser.clearExtras(null)
    }

    @Test
    fun `consecutive parses produce distinct nonces so repeated notifications retrigger`() {
        val first = DeepLinkIntentParser.parse(navigateTo = "kasir/pesanan", transaksiId = 55)
        val second = DeepLinkIntentParser.parse(navigateTo = "kasir/pesanan", transaksiId = 55)

        assertNotNull(first)
        assertNotNull(second)
        assertNotEquals(first?.nonce, second?.nonce)
    }
}
