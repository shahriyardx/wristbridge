package dev.wristbridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import dev.wristbridge.link.Frame
import dev.wristbridge.link.FrameType
import dev.wristbridge.link.WatchGattServer
import kotlinx.coroutines.launch
import org.json.JSONObject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import dev.wristbridge.service.BridgeService
import dev.wristbridge.tile.NowPlayingTileService
import androidx.navigation.NavType
import androidx.navigation.navArgument
import dev.wristbridge.pbap.ContactsRepository
import dev.wristbridge.pbap.Phone
import dev.wristbridge.ui.contacts.ContactDetailScreen
import dev.wristbridge.ui.contacts.ContactsScreen
import dev.wristbridge.ui.camera.CameraScreen
import dev.wristbridge.ui.health.HealthScreen
import dev.wristbridge.ui.diagnostics.DiagnosticsScreen
import dev.wristbridge.ui.onboarding.OnboardingScreen
import dev.wristbridge.ui.settings.SettingsScreen
import dev.wristbridge.pairing.bondedIphone
import android.bluetooth.BluetoothManager
import dev.wristbridge.ui.home.HomeScreen
import dev.wristbridge.ui.media.NowPlayingScreen
import dev.wristbridge.ui.theme.WristBridgeTheme

class MainActivity : ComponentActivity() {
    private fun isPaired(): Boolean =
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
            getSystemService(BluetoothManager::class.java).adapter?.bondedIphone() != null

    private val permissions = arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS)

    private val requestPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        BridgeService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NowPlayingTileService.requestUpdate(this) // the tile host caches layouts across app updates
        if (permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
            BridgeService.start(this)
        } else if (isPaired()) {
            requestPermissions.launch(permissions)
        }
        setContent {
            WristBridgeTheme {
                AppScaffold {
                    val nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(navController = nav, startDestination = when {
                            !isPaired() -> "onboarding"
                            intent.getStringExtra(EXTRA_ROUTE) == "camera" -> "camera"
                            intent.getStringExtra(EXTRA_ROUTE) == "health" -> "health"
                            else -> "home"
                        }) {
                        composable("home") {
                            HomeScreen(
                                onMusic = { nav.navigate("media") },
                                onContacts = { nav.navigate("contacts") },
                                onCamera = { nav.navigate("camera") },
                                onFindPhone = { findPhone() },
                                onHealth = { nav.navigate("health") },
                                onSettings = { nav.navigate("settings") },
                            )
                        }
                        composable("contacts") {
                            ContactsScreen(
                                onContact = { nav.navigate("contact/$it") },
                                onRecent = { nav.navigate("recent/$it") },
                            )
                        }
                        composable("contact/{i}", arguments = listOf(navArgument("i") { type = NavType.IntType })) { entry ->
                            val contacts by ContactsRepository.get(this@MainActivity).contacts.collectAsStateWithLifecycle()
                            val contact = contacts.getOrNull(entry.arguments?.getInt("i") ?: -1)
                            if (contact != null) ContactDetailScreen(contact.name, contact.numbers)
                        }
                        composable("recent/{i}", arguments = listOf(navArgument("i") { type = NavType.IntType })) { entry ->
                            val recent by ContactsRepository.get(this@MainActivity).recent.collectAsStateWithLifecycle()
                            val call = recent.getOrNull(entry.arguments?.getInt("i") ?: -1)
                            if (call != null) ContactDetailScreen(call.name ?: call.number, listOf(Phone("Phone", call.number)))
                        }
                        composable("diagnostics") { DiagnosticsScreen() }
                        composable("camera") { CameraScreen() }
                        composable("health") { HealthScreen() }
                        composable("settings") {
                            SettingsScreen(onPairAgain = { nav.navigate("pair-again") }, onDiagnostics = { nav.navigate("diagnostics") })
                        }
                        composable("pair-again") {
                            OnboardingScreen(restart = true, onDone = { nav.navigate("home") { popUpTo(0) } })
                        }
                        composable("onboarding") {
                            OnboardingScreen(onDone = {
                                nav.navigate("home") { popUpTo(0) }
                            })
                        }
                        composable("media") { NowPlayingScreen() }
                    }
                }
            }
        }
    }

    /** Asks the iPhone app to post a loud notification; needs the app installed (it can be in the background). */
    private fun findPhone() {
        lifecycleScope.launch {
            val sent = WatchGattServer.active?.send(Frame.json(FrameType.FIND_PHONE, JSONObject())) == true
            Toast.makeText(
                this@MainActivity,
                if (sent) "Ringing your iPhone" else "Open WristBridge on iPhone once",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
    }
}
