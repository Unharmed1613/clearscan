package eu.clearscan.app.viewer

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import eu.clearscan.app.R
import eu.clearscan.app.appContext
import eu.clearscan.app.asset
import eu.clearscan.app.freshDir
import eu.clearscan.app.scans.ScanStore
import eu.clearscan.app.scansDir
import eu.clearscan.app.share.PdfExport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** What is started here must arrive although the phone is turned: nobody listens for a moment then. */
class ViewerViewModelTest {
    private val dir = freshDir("viewer-model")
    // The real folder, because only from there other apps may read.
    private val store = ScanStore(scansDir(appContext))
    private val scan = runBlocking {
        val work = File(dir, "work").apply { mkdirs() }; asset("three.pdf", work).renameTo(File(work, "scan.pdf"))
        store.add(work, "Brief", 1000, 3)
    }
    private val own = OwnScan(appContext, store, scan.id)
    private val kept = ViewModelStore()
    private val model = ViewerViewModel(own.source(), PdfExport(appContext), own).also { kept.put("model", it) }

    @After fun clean() { kept.clear(); runBlocking { store.delete(scan.id) } }

    private fun run(start: ViewerViewModel.() -> Unit): ViewerEvent = runBlocking {
        withContext(Dispatchers.Main) { model.start() }
        Thread.sleep(500)
        withTimeout(10_000) { model.events.first() }
    }

    @Test fun failedExportIsToldLater() =
        assertEquals(ViewerEvent.Tell(R.string.export_failed), run { export(Uri.fromFile(File(dir, "missing/target.pdf"))) })

    @Test fun finishedExportIsToldLater() {
        val target = File(dir, "target.pdf").apply { createNewFile() }
        assertEquals(ViewerEvent.Tell(R.string.exported), run { export(Uri.fromFile(target)) })
        assertEquals(store.pdf(scan.id).length(), target.length())
    }

    @Test fun sharingWaitsForTheScreen() =
        assertEquals(ViewerEvent.Share(runBlocking { own.source()!!.shareable() }), run { share() })

    @Test fun renamingReachesTheNextShare() {
        runBlocking { withContext(Dispatchers.Main) { model.rename("Neu") }; withTimeout(10_000) { model.name.first { it == "Neu" } } }
        assertEquals("Neu", model.source!!.name)
    }

    @Test fun deletingEndsTheViewer() {
        assertEquals(ViewerEvent.Deleted, run { delete() })
        assertNull(store.find(scan.id))
    }
}
