package io.github.n3d06.saca.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.n3d06.saca.R
import io.github.n3d06.saca.core.PairingStatus
import io.github.n3d06.saca.pairing.PairingService

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { continuePairing() }

    private val appListPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.refresh()
        }

    private val captureConsent =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                PairingService.start(this, result.resultCode, result.data)
                openDeveloperSettings()
            } else {
                startManualPairing()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        val startedAt = SystemClock.elapsedRealtime()
        val minimum = if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SPLASH_MS else 0L
        installSplashScreen().apply {
            // Lets the animation finish and bridges a quick reconnect, but never hides a slow one.
            setKeepOnScreenCondition {
                val shown = SystemClock.elapsedRealtime() - startedAt
                shown < minimum || (viewModel.ui.value.phase == Phase.CONNECTING && shown < SPLASH_MAX_MS)
            }
            setOnExitAnimationListener { splash ->
                splash.view.animate().alpha(0f).setDuration(180).withEndAction(splash::remove).start()
            }
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SacaTheme {
                val state by viewModel.ui.collectAsStateWithLifecycle()
                val pairing by PairingStatus.state.collectAsStateWithLifecycle()
                when (state.phase) {
                    Phase.CONNECTING -> LoadingScreen(R.string.connect_connecting)
                    Phase.LOADING -> LoadingScreen(R.string.connect_loading_apps)
                    Phase.NOT_CONNECTED -> ConnectScreen(
                        state = state,
                        pairing = pairing,
                        actions = ConnectActions(
                            pair = ::startPairing,
                            retry = { viewModel.connect() },
                            cancelPairing = { PairingService.stop(this) },
                            openDeveloperSettings = ::openDeveloperSettings,
                            openAboutPhone = {
                                openFirst(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                            },
                            openWifi = {
                                openFirst(Intent(Settings.ACTION_WIFI_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                            },
                            openNotifications = {
                                openFirst(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                                    Intent(Settings.ACTION_SETTINGS),
                                )
                            },
                        ),
                    )
                    Phase.LIST -> {
                        var asked by rememberSaveable { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                            if (!asked) {
                                asked = true
                                askForAppList()
                            }
                        }
                        AppListScreen(state, viewModel)
                    }
                }
                state.run?.let { RunDialog(it, viewModel::cancelRun, viewModel::dismissRun) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    /** Some Chinese ROMs hide app names and icons behind a runtime permission of their own. */
    private fun askForAppList() {
        val exists = runCatching { packageManager.getPermissionInfo(GET_INSTALLED_APPS, 0) }.isSuccess
        if (exists && ContextCompat.checkSelfPermission(this, GET_INSTALLED_APPS) != PackageManager.PERMISSION_GRANTED) {
            appListPermission.launch(GET_INSTALLED_APPS)
        }
    }

    private fun startPairing(manual: Boolean) {
        viewModel.onPairingRequested(manual)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            continuePairing()
        }
    }

    // Reading the code from the screen also works when notifications were refused.
    private fun continuePairing() {
        if (viewModel.manualPairing) {
            startManualPairing()
            return
        }
        val manager = getSystemService(MediaProjectionManager::class.java)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        try {
            captureConsent.launch(intent)
        } catch (_: ActivityNotFoundException) {
            startManualPairing()
        }
    }

    private fun startManualPairing() {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            viewModel.onNotificationsNeeded()
            return
        }
        PairingService.startManual(this)
        Toast.makeText(this, R.string.connect_manual_toast, Toast.LENGTH_LONG).show()
        openDeveloperSettings()
    }

    private fun openDeveloperSettings() {
        // Undocumented extras: AOSP-based Settings scrolls to this row, others ignore them.
        val key = "toggle_adb_wireless"
        val developer = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", bundleOf(":settings:fragment_args_key" to key))
        openFirst(developer, Intent(Settings.ACTION_SETTINGS))
    }

    /** Starts the first screen this phone has. */
    private fun openFirst(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        Toast.makeText(this, R.string.connect_settings_failed, Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val SPLASH_MS = 700L
        const val SPLASH_MAX_MS = 900L
        const val GET_INSTALLED_APPS = "com.android.permission.GET_INSTALLED_APPS"
    }
}
