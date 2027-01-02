package eu.clearscan.app.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import eu.clearscan.app.R

enum class MainTab { CAMERA, SCANS }

/** Switches between camera and list. Black below the camera, like everything around the picture. */
@Composable
fun MainTabs(selected: MainTab, enabled: Boolean = true, open: (MainTab) -> Unit) {
    val dark = selected == MainTab.CAMERA
    val colors = if (!dark) NavigationBarItemDefaults.colors(
        indicatorColor = MaterialTheme.colorScheme.tertiaryContainer, selectedIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) else NavigationBarItemDefaults.colors(
        selectedIconColor = Color.Black, selectedTextColor = Color.White, indicatorColor = Color.White,
        unselectedIconColor = Color.White, unselectedTextColor = Color.White,
        disabledIconColor = Color.White.copy(alpha = 0.5f), disabledTextColor = Color.White.copy(alpha = 0.5f),
    )
    NavigationBar(containerColor = if (dark) Color.Black else MaterialTheme.colorScheme.surfaceContainer, tonalElevation = NavigationBarDefaults.Elevation) {
        for ((tab, icon, label) in listOf(Triple(MainTab.CAMERA, R.drawable.ic_scan, R.string.tab_scan), Triple(MainTab.SCANS, R.drawable.ic_scans, R.string.tab_scans))) {
            NavigationBarItem(
                tab == selected, { if (tab != selected) open(tab) }, { Icon(painterResource(icon), null) },
                enabled = enabled, label = { Text(stringResource(label)) }, colors = colors,
            )
        }
    }
}
