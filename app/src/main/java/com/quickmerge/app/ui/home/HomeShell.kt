package com.quickmerge.app.ui.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quickmerge.app.data.PullRequest
import com.quickmerge.app.data.Repository
import com.quickmerge.app.ui.components.appContainer
import com.quickmerge.app.ui.repos.ReposScreen
import com.quickmerge.app.ui.settings.SettingsScreen
import com.quickmerge.app.ui.theme.LocalStatusColors
import com.quickmerge.app.ui.vpn.NetworkScreen

private data class Destination(val label: String, val selected: ImageVector, val icon: ImageVector)

private val destinations = listOf(
    Destination("Gelen kutusu", Icons.Filled.Inbox, Icons.Outlined.Inbox),
    Destination("Repolar", Icons.Filled.Source, Icons.Outlined.Source),
    Destination("Ağ", Icons.Filled.VpnLock, Icons.Outlined.VpnLock),
    Destination("Ayarlar", Icons.Filled.Settings, Icons.Outlined.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeShell(
    onOpenPr: (PullRequest) -> Unit,
    onOpenRepo: (Repository) -> Unit,
    onCreatePr: () -> Unit,
) {
    val container = appContainer()
    val network by container.vpnMonitor.status.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var refreshKey by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selected == 0) "QuickMerge" else destinations[selected].label) },
                actions = {
                    if (selected == 0) IconButton(onClick = { refreshKey++ }) { Icon(Icons.Default.Refresh, "Yenile") }
                    IconButton(onClick = { selected = 2 }) {
                        Icon(
                            Icons.Default.VpnLock,
                            "Ağ durumu",
                            tint = if (network.vpnActive) LocalStatusColors.current.success else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (selected == 0) FloatingActionButton(onClick = onCreatePr) { Icon(Icons.Default.Add, "Yeni PR") }
        },
        bottomBar = {
            NavigationBar {
                destinations.forEachIndexed { index, d ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = {
                            if (index == 2) {
                                BadgedBox(badge = { if (network.vpnActive) Badge(containerColor = LocalStatusColors.current.success) }) {
                                    Icon(if (selected == index) d.selected else d.icon, null)
                                }
                            } else Icon(if (selected == index) d.selected else d.icon, null)
                        },
                        label = { Text(d.label) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (selected) {
            0 -> InboxScreen(refreshKey, onOpenPr, onOpenNetwork = { selected = 2 }, modifier = modifier)
            1 -> ReposScreen(onOpenRepo, onOpenNetwork = { selected = 2 }, modifier = modifier)
            2 -> NetworkScreen(modifier)
            else -> SettingsScreen(modifier)
        }
    }
}
