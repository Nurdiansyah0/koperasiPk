package id.koperasipk.app.core.update

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun `cleanVersion strips v prefix and dev suffix`() {
        assertEquals("1.0.2", AppUpdateManager.cleanVersion("v1.0.2"))
        assertEquals("1.0.2", AppUpdateManager.cleanVersion("1.0.2-dev"))
        assertEquals("1.2.0", AppUpdateManager.cleanVersion("v1.2.0-beta"))
    }

    @Test
    fun `isRemoteNewer compares semantic versions accurately`() {
        assertTrue(AppUpdateManager.isRemoteNewer(current = "1.0.1", remote = "1.0.2"))
        assertTrue(AppUpdateManager.isRemoteNewer(current = "1.0.9", remote = "1.0.10"))
        assertTrue(AppUpdateManager.isRemoteNewer(current = "1.0.2", remote = "1.1.0"))
        assertFalse(AppUpdateManager.isRemoteNewer(current = "1.0.2", remote = "1.0.2"))
        assertFalse(AppUpdateManager.isRemoteNewer(current = "1.1.0", remote = "1.0.9"))
    }
}
