package com.mrboora.plate.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.mrboora.plate.ui.theme.Plate

/**
 * A dialog that really covers the screen. Compose's own one is as tall as the screen but starts
 * below the status bar, so whatever is pinned to the bottom ("Save and add") is pushed off it
 * (2.16.5 test). The content pads for the status and navigation bars itself.
 */
@Composable
fun FullScreenDialog(onDismiss: () -> Unit, dark: Boolean = false, content: @Composable () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val light = !dark && Plate.colors.ground.luminance() > 0.5f
        SideEffect {
            window?.apply {
                // Dark clock and icons on the light theme; they were white on cream.
                WindowCompat.getInsetsController(this, decorView).apply { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                setDimAmount(0f)
                attributes = attributes.apply {
                    if (Build.VERSION.SDK_INT >= 30) fitInsetsTypes = 0
                    if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode =
                        if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        content()
    }
}
