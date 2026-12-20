package com.iporadar.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.iporadar.app.ui.MainViewModel
import com.iporadar.app.ui.screens.DetailScreen
import com.iporadar.app.ui.screens.HomeScreen
import com.iporadar.app.ui.screens.SettingsScreen
import com.iporadar.app.ui.theme.IpoRadarTheme
import com.iporadar.app.worker.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val deepLinkIpoId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureDeepLink(intent)

        setContent {
            IpoRadarTheme {
                val navController = rememberNavController()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val pendingIpoId by deepLinkIpoId.collectAsStateWithLifecycle()

                var notificationsAllowed by remember {
                    mutableStateOf(NotificationHelper.hasPermission(this))
                }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    notificationsAllowed = granted || NotificationHelper.hasPermission(this)
                }

                val requestPermission: () -> Unit = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        notificationsAllowed = NotificationHelper.hasPermission(this)
                    }
                }

                LaunchedEffect(pendingIpoId) {
                    val target = pendingIpoId ?: return@LaunchedEffect
                    navController.navigate("detail/${Uri.encode(target)}") {
                        launchSingleTop = true
                    }
                    deepLinkIpoId.value = null
                }

                NavHost(navController = navController, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            state = uiState,
                            notificationsAllowed = notificationsAllowed,
                            onRequestNotificationPermission = requestPermission,
                            onScanNow = viewModel::scanNow,
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenDetail = { id ->
                                navController.navigate("detail/${Uri.encode(id)}")
                            },
                            onPreviewSample = {
                                navController.navigate("detail/${Uri.encode(NotificationHelper.SAMPLE_TEST_ID)}")
                            },
                            onDismissBanner = viewModel::dismissBanner
                        )
                    }

                    composable(
                        route = "detail/{ipoId}",
                        arguments = listOf(navArgument("ipoId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val encoded = backStackEntry.arguments?.getString("ipoId").orEmpty()
                        val id = Uri.decode(encoded)
                        val ipo by remember(id) { viewModel.observeIpo(id) }
                            .collectAsStateWithLifecycle(initialValue = null)
                        DetailScreen(
                            ipo = ipo,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            currentSettings = uiState.settings,
                            onBack = { navController.popBackStack() },
                            onSave = { updated ->
                                viewModel.saveSettings(updated) {
                                    navController.popBackStack()
                                }
                            },
                            onTestNotification = viewModel::sendTestNotification,
                            onRequestNotificationPermission = requestPermission,
                            onClearHistory = viewModel::clearHistory
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLink(intent)
    }

    private fun captureDeepLink(intent: Intent?) {
        val ipoId = intent?.getStringExtra(NotificationHelper.EXTRA_IPO_ID)
        if (!ipoId.isNullOrBlank()) {
            deepLinkIpoId.value = ipoId
        }
    }
}
