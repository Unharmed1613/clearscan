package eu.clearscan.app.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import eu.clearscan.app.R

/** Opens the info page, top right on camera and list. */
@Composable
fun InfoButton(onClick: () -> Unit, tint: Color, modifier: Modifier = Modifier, enabled: Boolean = true) =
    IconButton(onClick, modifier, enabled) {
        Icon(painterResource(R.drawable.info_page_info), stringResource(R.string.info_page_title), tint = if (enabled) tint else tint.copy(alpha = 0.5f))
    }
