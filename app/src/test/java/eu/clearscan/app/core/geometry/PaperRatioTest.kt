package eu.clearscan.app.core.geometry

import eu.clearscan.app.testing.projectA4
import eu.clearscan.app.testing.projectSheet
import org.junit.Assert.assertEquals
import org.junit.Test

class PaperRatioTest {
    @Test fun frontalA4() = assertEquals(0.707f, paperRatio(projectA4(tiltX = 0f, tiltY = 0f), 3000, 4000), 0.01f)
    @Test fun tiltedA4() = assertEquals(0.707f, paperRatio(projectA4(tiltX = 25f, tiltY = 10f), 3000, 4000), 0.015f)
    @Test fun landscapeA4InLandscapePhoto() = assertEquals(
        1.414f, paperRatio(projectSheet(0f, 20f, 5f, 4000, 3000, paperWidth = 297f, paperHeight = 210f), 4000, 3000), 0.03f,
    )
    @Test fun fullImageIsTheImageRatio() = assertEquals(0.75f, paperRatio(Quad.FULL, 3000, 4000), 0.001f)
}
