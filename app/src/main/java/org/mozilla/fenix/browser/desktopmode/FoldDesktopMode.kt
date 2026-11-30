/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.browser.desktopmode

import android.content.Context
import mozilla.components.browser.state.action.DefaultDesktopModeAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.selector.findTabOrCustomTab
import mozilla.components.browser.state.store.BrowserStore
import org.mozilla.fenix.ext.isLargeWindow
import org.mozilla.fenix.utils.Settings

/**
 * Makes desktop mode follow the window size when [Settings.desktopModeFollowsFold] is on: desktop sites
 * for a large window, such as a foldable that is unfolded, and mobile sites for a small one, such as its
 * cover screen. A window counts as large from 600dp on its shortest side, like elsewhere in the app.
 *
 * It acts only when the window changes between small and large, so a desktop site setting the user picks
 * by hand stays until the next fold or unfold. The user's saved "desktop mode by default" preference is not
 * changed: only the in-memory default for new tabs and the given tab are switched.
 */
object FoldDesktopMode {

    /** Whether the window was large the last time [sync] acted, or null if it has not acted yet. */
    @Volatile
    private var lastLargeWindow: Boolean? = null

    /**
     * The desktop mode new tabs should use, or null to use the saved preference: the feature is off or the
     * window size is not known yet.
     */
    fun defaultDesktopModeOverride(settings: Settings): Boolean? =
        if (settings.desktopModeFollowsFold) lastLargeWindow else null

    /**
     * Switches desktop mode if the feature is on and the window changed between small and large since the
     * last call.
     *
     * @param context Context of the activity whose window is measured.
     * @param store [BrowserStore] holding the default desktop mode and the tabs.
     * @param settings [Settings] telling whether the feature is on.
     * @param tabId The tab the user is looking at, which is reloaded in the new mode if needed.
     */
    fun sync(context: Context, store: BrowserStore, settings: Settings, tabId: String?) {
        if (!settings.desktopModeFollowsFold) return

        val largeWindow = context.isLargeWindow()
        if (largeWindow == lastLargeWindow) return
        lastLargeWindow = largeWindow

        store.dispatch(DefaultDesktopModeAction.DesktopModeUpdated(newValue = largeWindow))

        val tab = tabId?.let { store.state.findTabOrCustomTab(it) } ?: return
        if (tab.content.desktopMode != largeWindow) {
            store.dispatch(EngineAction.ToggleDesktopModeAction(tab.id, largeWindow))
        }
    }

    /** Forgets the last window size, so the next [sync] acts. Called when the feature is turned off. */
    fun reset() {
        lastLargeWindow = null
    }
}
