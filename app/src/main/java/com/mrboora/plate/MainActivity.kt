package com.mrboora.plate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mrboora.plate.ui.PlateApp
import com.mrboora.plate.ui.theme.PlateTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.mrboora.plate.data.MenuUpdates.schedule(this)
        takeUpdateRequest(intent)
        takeShortcut(intent)
        takeOrder(intent)
        takeInstallStatus(intent)
        com.mrboora.plate.widget.Shortcuts.publish(this)
        // Plate's words are English, so the layout stays left-to-right on Arabic, Hebrew and Urdu phones.
        setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) { PlateTheme { PlateApp() } }
        }
    }

    /**
     * Turning the phone or going dark redraws the screen in place (see configChanges in the manifest),
     * so a half-made dish or a half-typed form stays. Only the clock and icon colours need setting again.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeUpdateRequest(intent)
        takeShortcut(intent)
        takeOrder(intent)
        takeInstallStatus(intent)
    }

    /** Android's installer answering: show its confirm screen, or why the update didn't install. */
    private fun takeInstallStatus(intent: android.content.Intent?) {
        if (intent?.action == com.mrboora.plate.data.AppUpdates.ACTION_STATUS) {
            com.mrboora.plate.data.AppUpdates.onStatus(this, intent)
            intent.action = android.content.Intent.ACTION_MAIN
        }
    }

    /** Opened from a long-press shortcut: the app acts on it once it's ready. */
    private fun takeShortcut(intent: android.content.Intent?) {
        val a = intent?.action ?: return
        if (a.startsWith("com.mrboora.plate.shortcut.")) {
            shortcut.value = a
            intent.action = android.content.Intent.ACTION_MAIN
        }
    }

    /** Opened from the update notification: the app starts the download as soon as it knows the version. */
    private fun takeUpdateRequest(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(com.mrboora.plate.data.AppUpdates.EXTRA_START_UPDATE, false) == true) {
            updateRequested.value = true
            intent.removeExtra(com.mrboora.plate.data.AppUpdates.EXTRA_START_UPDATE)
        }
    }

    /** A picture shared to Plate: an order screenshot or a photo of a bill. Only another app's content, never a file path. */
    private fun takeOrder(intent: android.content.Intent?) {
        if (intent?.action == android.content.Intent.ACTION_VIEW && intent.data?.scheme == "content") {
            if (intent.data?.authority?.startsWith(packageName) == false) sharedDish.value = intent.data
            intent.action = android.content.Intent.ACTION_MAIN
            intent.data = null
            return
        }
        if (intent?.action != android.content.Intent.ACTION_SEND) return
        val uri = androidx.core.content.IntentCompat.getParcelableExtra(intent, android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
        if (uri?.scheme == "content" && uri.authority?.startsWith(packageName) == false) (if (intent.type?.startsWith("image/") == true) sharedOrder else sharedDish).value = uri
        intent.action = android.content.Intent.ACTION_MAIN
        intent.removeExtra(android.content.Intent.EXTRA_STREAM)
    }

    companion object {
        val sharedOrder = androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)
        /** A dish file opened with Plate, or shared to it. */
        val sharedDish = androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)
        val updateRequested = androidx.compose.runtime.mutableStateOf(false)
        val shortcut = androidx.compose.runtime.mutableStateOf<String?>(null)
    }
}
