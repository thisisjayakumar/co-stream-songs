package com.syncplay.app.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.syncplay.app.app.theme.SyncPlayTheme
import com.syncplay.app.core.logging.DebugLogManager
import com.syncplay.app.core.media.BtLatencyManager
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.library.LibraryScreen
import com.syncplay.app.feature.library.LibraryViewModel
import com.syncplay.app.feature.nowplaying.NowPlayingScreen
import com.syncplay.app.feature.nowplaying.NowPlayingViewModel
import com.syncplay.app.feature.pairing.PairingScreen
import com.syncplay.app.feature.pairing.PairingViewModel
import com.syncplay.app.feature.queue.QueueScreen
import com.syncplay.app.feature.queue.QueueViewModel
import com.syncplay.app.feature.settings.SettingsScreen
import com.syncplay.app.service.PlaybackForegroundService
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Library : Screen("library", "Library", Icons.Default.LibraryMusic)
    object NowPlaying : Screen("now_playing", "Playing", Icons.Default.GraphicEq)
    object Queue : Screen("queue", "Queue", Icons.AutoMirrored.Filled.QueueMusic)
    object Pairing : Screen("pairing", "Sync P2P", Icons.Default.WifiTethering)
    object Settings : Screen("settings", "Settings", Icons.Default.Tune)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var btLatencyManager: BtLatencyManager

    @Inject
    lateinit var debugLogManager: DebugLogManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissions.entries.forEach {
            Timber.d("Permission ${it.key} granted: ${it.value}")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestPermissions()
        startPlaybackService()

        setContent {
            SyncPlayTheme {
                MainAppShell(btLatencyManager, debugLogManager)
            }
        }
    }

    private fun requestPermissions() {
        val permissionsToRequest = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            permissionsToRequest.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            permissionsToRequest.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionsToRequest.add(Manifest.permission.BLUETOOTH_SCAN)
            permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        permissionLauncher.launch(permissionsToRequest.toTypedArray())
    }

    private fun startPlaybackService() {
        try {
            val serviceIntent = Intent(this, PlaybackForegroundService::class.java)
            startService(serviceIntent)
            Timber.i("Started PlaybackForegroundService")
        } catch (e: Exception) {
            Timber.e(e, "Failed to start PlaybackForegroundService")
        }
    }
}

@Composable
fun MainAppShell(
    btLatencyManager: BtLatencyManager,
    debugLogManager: DebugLogManager
) {
    val navController = rememberNavController()
    val queueViewModel: QueueViewModel = hiltViewModel()
    val queueUiState by queueViewModel.uiState.collectAsState()

    // Show Queue and Sync P2P tabs ONLY in P2P_GROUP mode
    val items = if (queueUiState.appMode == AppMode.LOCAL) {
        listOf(
            Screen.Library,
            Screen.NowPlaying,
            Screen.Settings
        )
    } else {
        listOf(
            Screen.Library,
            Screen.NowPlaying,
            Screen.Queue,
            Screen.Pairing,
            Screen.Settings
        )
    }

    // Auto-redirect to Library if currently on a P2P tab and user switches to Local mode
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(queueUiState.appMode) {
        if (queueUiState.appMode == AppMode.LOCAL && (currentRoute == Screen.Queue.route || currentRoute == Screen.Pairing.route)) {
            navController.navigate(Screen.Library.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        topBar = {
            AppModeHeader(
                currentMode = queueUiState.appMode,
                activeSessionTitle = queueUiState.currentSessionTitle,
                onModeSelected = { newMode ->
                    queueViewModel.setAppMode(newMode)
                    if (newMode == AppMode.P2P_GROUP && navController.currentDestination?.route != Screen.Pairing.route && queueUiState.currentSessionTitle == null) {
                        navController.navigate(Screen.Pairing.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0F172A),
                contentColor = Color.White
            ) {
                items.forEach { screen ->
                    NavigationBarItem(
                        icon = { Icon(screen.icon, contentDescription = screen.title) },
                        label = { Text(screen.title) },
                        selected = currentRoute == screen.route,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = if (queueUiState.appMode == AppMode.P2P_GROUP) Color(0xFF6366F1) else Color(0xFF10B981),
                            selectedTextColor = if (queueUiState.appMode == AppMode.P2P_GROUP) Color(0xFF6366F1) else Color(0xFF10B981),
                            indicatorColor = Color(0xFF1E293B),
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray
                        ),
                        onClick = {
                            if (currentRoute != screen.route) {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Library.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(Screen.Library.route) {
                val viewModel: LibraryViewModel = hiltViewModel()
                LibraryScreen(
                    viewModel = viewModel,
                    onTrackSelected = {
                        if (navController.currentDestination?.route != Screen.NowPlaying.route) {
                            navController.navigate(Screen.NowPlaying.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
            composable(Screen.NowPlaying.route) {
                val viewModel: NowPlayingViewModel = hiltViewModel()
                NowPlayingScreen(viewModel = viewModel)
            }
            composable(Screen.Queue.route) {
                QueueScreen(viewModel = queueViewModel)
            }
            composable(Screen.Pairing.route) {
                val viewModel: PairingViewModel = hiltViewModel()
                PairingScreen(viewModel = viewModel)
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    appMode = queueUiState.appMode,
                    btLatencyManager = btLatencyManager,
                    debugLogManager = debugLogManager
                )
            }
        }
    }
}
