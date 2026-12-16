package dev.wristbridge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import dev.wristbridge.ui.diagnostics.DiagnosticsScreen
import dev.wristbridge.ui.home.HomeScreen
import dev.wristbridge.ui.theme.WristBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WristBridgeTheme {
                AppScaffold {
                    val nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(navController = nav, startDestination = "home") {
                        composable("home") { HomeScreen(onSetUp = { nav.navigate("diagnostics") }) }
                        composable("diagnostics") { DiagnosticsScreen() }
                    }
                }
            }
        }
    }
}
