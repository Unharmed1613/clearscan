package eu.clearscan.app.cloud

import android.app.job.JobInfo
import android.content.Intent
import android.net.Uri
import eu.clearscan.app.R
import eu.clearscan.app.Screen
import eu.clearscan.app.appContext
import eu.clearscan.app.freshDir
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UploadJobTest {
    @Test fun jobWaitsForANetworkAndSurvivesARestart() {
        val job = UploadJob.jobInfo(appContext, onlyWifi = false)
        assertEquals(JobInfo.NETWORK_TYPE_ANY, job.networkType)
        assertTrue(job.isPersisted)
        // Throws if a right is missing.
        UploadJob.schedule(appContext, onlyWifi = false)
        UploadJob.cancel(appContext)
    }

    @Test fun onlyWifiAsksForAnUnmeteredNetwork() = assertEquals(JobInfo.NETWORK_TYPE_UNMETERED, UploadJob.jobInfo(appContext, onlyWifi = true).networkType)

    @Test fun theKeystoreGivesBackWhatItSealed() {
        val file = File(freshDir("link-test"), "link")
        val link = CloudLink(CloudService.KOOFR, accessToken = "secret-token")
        LinkStore(file, KeystoreSealer).connect(link)
        assertFalse(file.readBytes().decodeToString().contains("secret-token"))
        assertEquals(link, LinkStore(file, KeystoreSealer).link.value)
        file.writeBytes(ByteArray(40))
        assertNull(LinkStore(file, KeystoreSealer).link.value)
    }
}

class SignInReturnTest {
    @After fun leave() { Screen.leave(); Screen.leave() }

    /** An answer nobody waits for changes nothing, but the browser still leads back to the app. */
    @Test fun theBrowserLeadsToTheCloudPage() {
        appContext.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("${appContext.packageName}://oauth/koofr?state=unknown&code=x"))
                .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(appContext.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        Screen.waitFor(appContext.getString(R.string.cloud_hint))
    }
}
