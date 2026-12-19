package eu.clearscan.app

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Test

class ManifestTest {
    @Test fun onlyTheCameraIsRequested() {
        val asked = appContext.packageManager.getPackageInfo(appContext.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertEquals(listOf("android.permission.CAMERA"), asked.filter { it.startsWith("android.permission.") && it != "android.permission.REORDER_TASKS" })
    }
}
