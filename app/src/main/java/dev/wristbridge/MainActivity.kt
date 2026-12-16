package dev.wristbridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import dev.wristbridge.service.BridgeService
import dev.wristbridge.ui.diagnostics.DiagnosticsScreen
import dev.wristbridge.ui.home.HomeScreen
import dev.wristbridge.ui.media.NowPlayingScreen
import dev.wristbridge.ui.theme.WristBridgeTheme

class MainActivity : ComponentActivity() {
    private val permissions = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)

    private val requestPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        BridgeService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            BridgeService.start(this)
        } else {
            requestPermissions.launch(permissions)
        }
        setContent {
            WristBridgeTheme {
                AppScaffold {
                    val nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(navController = nav, startDestination = "home") {
                        composable("home") { HomeScreen(onSetUp = { nav.navigate("media") }) }
                        composable("diagnostics") { DiagnosticsScreen() }
                        composable("media") { NowPlayingScreen() }
                    }
                }
            }
        }
    }
}
