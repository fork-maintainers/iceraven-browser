/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.e2e

import android.app.Activity
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES
import android.view.View
import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat.Type.displayCutout
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import androidx.core.view.setPadding
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks
import mozilla.components.support.ktx.android.view.setupPersistentInsets
import org.mozilla.fenix.utils.Settings

/**
 * Hides or shows the status bar of this activity, following [Settings.shouldHideStatusBar].
 *
 * While hidden, the window is also laid out in the display cutout so that no empty band is left where the status bar
 * was. Swiping down from the top edge of the screen temporarily shows the status bar over the content.
 *
 * The system can show the status bar again without being asked to, so hiding has to be repeated when this activity is
 * resumed, regains window focus or leaves fullscreen.
 */
fun Activity.setStatusBarHidden(hidden: Boolean) {
    window.setStatusBarHidden(hidden)

    if (SDK_INT < VERSION_CODES.P) return

    val cutoutMode =
        when {
            // The window is edge-to-edge from Android 13, see EdgeToEdgeFragmentLifecycleCallbacks.register().
            SDK_INT >= VERSION_CODES.TIRAMISU -> LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            hidden -> LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            else -> LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
        }
    if (window.attributes.layoutInDisplayCutoutMode != cutoutMode) {
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = cutoutMode }
    }
}

/** Hides or shows the status bar of this window. The navigation bar is left as it is. */
fun Window.setStatusBarHidden(hidden: Boolean) {
    WindowCompat.getInsetsController(this, decorView).apply {
        if (hidden) {
            systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(statusBars())
        } else {
            show(statusBars())
        }
    }
}

/**
 * Same as [setupPersistentInsets] but for a screen shown with the status bar hidden: the content is kept clear of the
 * display cutout on all edges but the top one, where only a status bar that is showing is avoided. This lets the
 * content reach the top of the screen instead of leaving an empty band the height of the cutout.
 *
 * Like [setupPersistentInsets] this is only meant for Android 13 and above.
 */
fun Window.setupPersistentInsetsBelowHiddenStatusBar() {
    val rootView = decorView.findViewById<View>(android.R.id.content)

    ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, windowInsets ->
        if (attributes.flags and FLAG_LAYOUT_NO_LIMITS != 0) {
            // In immersive mode, used for fullscreen websites, nothing is padded.
            rootView.setPadding(0)
        } else {
            val insets = windowInsets.getInsets(systemBars() or displayCutout())
            rootView.setPadding(insets.left, windowInsets.getInsets(systemBars()).top, insets.right, insets.bottom)
        }

        windowInsets
    }
    ViewCompat.requestApplyInsets(rootView)
}

/**
 * Keeps the status bar hidden while dialogs are shown.
 *
 * A dialog has its own window. One that fills the screen, like a bottom sheet, decides whether the system bars are
 * shown for as long as it has focus, so the status bar has to be hidden for it as well.
 *
 * @param settings [Settings] to check whether the user asked for the status bar to be hidden.
 */
class HiddenStatusBarDialogCallbacks(private val settings: Settings) : FragmentLifecycleCallbacks() {
    override fun onFragmentStarted(fm: FragmentManager, f: Fragment) {
        if (f is DialogFragment && settings.shouldHideStatusBar) {
            f.dialog?.window?.setStatusBarHidden(true)
        }
    }
}
