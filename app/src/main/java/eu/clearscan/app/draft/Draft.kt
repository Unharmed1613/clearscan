package eu.clearscan.app.draft

import eu.clearscan.app.core.geometry.PageFormat
import eu.clearscan.app.core.geometry.Quad
import kotlinx.serialization.Serializable

enum class PageFilter { COLOR, GRAY, BLACK_WHITE, NONE }

/**
 * One photographed page that is not saved yet. [width], [height] and [quad] refer to the upright photo,
 * [rotation] (0, 90, 180, 270, clockwise) is applied after the sheet has been cut out.
 * [freeQuad] is the free cut-out to return to while the A4 frame has not been touched.
 */
@Serializable
data class DraftPage(
    val id: String,
    val photo: String,
    val width: Int,
    val height: Int,
    val quad: Quad,
    val rotation: Int = 0,
    val filter: PageFilter = PageFilter.COLOR,
    val format: PageFormat = PageFormat.ORIGINAL,
    val freeQuad: Quad? = null,
)
