/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.browser.desktopmode

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.DefaultDesktopModeAction
import mozilla.components.browser.state.action.InitAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.lib.state.Middleware
import mozilla.components.lib.state.Store
import mozilla.telemetry.glean.private.NoExtras
import org.mozilla.fenix.GleanMetrics.DesktopMode

/**
 * [Middleware] for handling side effects related to the Desktop Mode feature.
 *
 * @param scope [CoroutineScope] used for writing settings changes to disk.
 * @param repository [DesktopModeRepository] used to interact with the desktop mode preference. feature is enabled.
 * @param defaultDesktopModeOverride Returns the desktop mode to start with instead of the saved preference,
 * or null to use the preference. Used by [FoldDesktopMode] so that loading the preference at startup does not
 * undo the desktop mode it picked for the window size.
 */
class DesktopModeMiddleware(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO),
    private val repository: DesktopModeRepository,
    private val defaultDesktopModeOverride: () -> Boolean? = { null },
) : Middleware<BrowserState, BrowserAction> {

    override fun invoke(
        store: Store<BrowserState, BrowserAction>,
        next: (BrowserAction) -> Unit,
        action: BrowserAction,
    ) {
        next(action)

        when (action) {
            InitAction -> {
                scope.launch {
                    store.dispatch(
                        DefaultDesktopModeAction.DesktopModeUpdated(
                            newValue = defaultDesktopModeOverride() ?: repository.getDesktopBrowsingEnabled(),
                        ),
                    )
                }
            }

            DefaultDesktopModeAction.ToggleDesktopMode -> {
                scope.launch {
                    val updatedDesktopMode = store.state.desktopMode
                    val preferenceWriteSucceeded = repository.setDesktopBrowsingEnabled(updatedDesktopMode)

                    if (!preferenceWriteSucceeded) {
                        // If the preference write fails, revert the state change.
                        store.dispatch(DefaultDesktopModeAction.DesktopModeUpdated(newValue = !updatedDesktopMode))
                    } else if (updatedDesktopMode) {
                        DesktopMode.settingsAlwaysRequestDesktopSite.record(NoExtras())
                    }
                }
            }
            else -> {
                // no-op
            }
        }
    }
}
