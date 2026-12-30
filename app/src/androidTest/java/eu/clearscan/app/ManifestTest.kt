package eu.clearscan.app

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Test

class ManifestTest {
    /** The camera to scan; the others for uploads to the cloud service the user connects. */
    @Test fun onlyTheseRightsAreRequested() {
        val asked = appContext.packageManager.getPackageInfo(appContext.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertEquals(
            setOf("CAMERA", "INTERNET", "ACCESS_NETWORK_STATE", "RECEIVE_BOOT_COMPLETED").map { "android.permission.$it" }.toSet(),
            asked.filter { it.startsWith("android.permission.") && it != "android.permission.REORDER_TASKS" }.toSet(),
        )
    }
}
