/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package org.mozilla.fenix.browser.desktopmode

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import mozilla.components.browser.state.action.BrowserAction
import mozilla.components.browser.state.action.DefaultDesktopModeAction
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.state.createTab
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.lib.state.Middleware
import mozilla.components.support.test.middleware.CaptureActionsMiddleware
import mozilla.components.support.test.robolectric.testContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.utils.Settings
import org.robolectric.RuntimeEnvironment

@RunWith(AndroidJUnit4::class)
class FoldDesktopModeTest {

    private val settings = mockk<Settings>()
    private val captor = CaptureActionsMiddleware<BrowserState, BrowserAction>()
    private val desktopTab = createTab("https://mozilla.org", id = "desktop").let {
        it.copy(content = it.content.copy(desktopMode = true))
    }
    private val mobileTab = createTab("https://example.com", id = "mobile")
    private lateinit var store: BrowserStore

    // Stands in for the EngineMiddleware of the app, which handles engine actions instead of passing them on.
    private val consumeEngineActions: Middleware<BrowserState, BrowserAction> = { _, next, action ->
        if (action !is EngineAction) next(action)
    }

    @Before
    fun setup() {
        FoldDesktopMode.reset()
        every { settings.desktopModeFollowsFold } returns true
        store = BrowserStore(
            initialState = BrowserState(tabs = listOf(desktopTab, mobileTab), desktopMode = false),
            middleware = listOf(captor, consumeEngineActions),
        )
    }

    @After
    fun teardown() {
        FoldDesktopMode.reset()
    }

    @Test
    fun `GIVEN the feature is off WHEN syncing THEN nothing changes`() {
        every { settings.desktopModeFollowsFold } returns false
        RuntimeEnvironment.setQualifiers("sw700dp")

        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)

        assertFalse(store.state.desktopMode)
        captor.assertNotDispatched(DefaultDesktopModeAction.DesktopModeUpdated::class)
        captor.assertNotDispatched(EngineAction.ToggleDesktopModeAction::class)
        assertNull(FoldDesktopMode.defaultDesktopModeOverride(settings))
    }

    @Test
    fun `GIVEN a large window WHEN syncing THEN desktop mode is turned on for new tabs and the given tab`() {
        RuntimeEnvironment.setQualifiers("sw700dp")

        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)

        assertTrue(store.state.desktopMode)
        captor.assertLastAction(EngineAction.ToggleDesktopModeAction::class) {
            assertEquals(mobileTab.id, it.tabId)
            assertTrue(it.enable)
        }
        assertEquals(true, FoldDesktopMode.defaultDesktopModeOverride(settings))
    }

    @Test
    fun `GIVEN a small window WHEN syncing THEN desktop mode is turned off for new tabs and the given tab`() {
        store.dispatch(DefaultDesktopModeAction.DesktopModeUpdated(newValue = true))
        RuntimeEnvironment.setQualifiers("sw400dp")

        FoldDesktopMode.sync(testContext, store, settings, desktopTab.id)

        assertFalse(store.state.desktopMode)
        captor.assertLastAction(EngineAction.ToggleDesktopModeAction::class) {
            assertEquals(desktopTab.id, it.tabId)
            assertFalse(it.enable)
        }
        assertEquals(false, FoldDesktopMode.defaultDesktopModeOverride(settings))
    }

    @Test
    fun `GIVEN the tab is already in the right mode WHEN syncing THEN the tab is not reloaded`() {
        RuntimeEnvironment.setQualifiers("sw700dp")

        FoldDesktopMode.sync(testContext, store, settings, desktopTab.id)

        assertTrue(store.state.desktopMode)
        captor.assertNotDispatched(EngineAction.ToggleDesktopModeAction::class)
    }

    @Test
    fun `GIVEN no tab WHEN syncing THEN only the default for new tabs changes`() {
        RuntimeEnvironment.setQualifiers("sw700dp")

        FoldDesktopMode.sync(testContext, store, settings, tabId = null)

        assertTrue(store.state.desktopMode)
        captor.assertNotDispatched(EngineAction.ToggleDesktopModeAction::class)
    }

    @Test
    fun `GIVEN the window size did not change WHEN syncing again THEN a mode the user picked is kept`() {
        RuntimeEnvironment.setQualifiers("sw700dp")
        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)
        // The user turns desktop mode off again by hand.
        store.dispatch(DefaultDesktopModeAction.DesktopModeUpdated(newValue = false))
        captor.reset()

        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)

        assertFalse(store.state.desktopMode)
        captor.assertNotDispatched(DefaultDesktopModeAction.DesktopModeUpdated::class)
        captor.assertNotDispatched(EngineAction.ToggleDesktopModeAction::class)
    }

    @Test
    fun `GIVEN the device is folded after being unfolded WHEN syncing THEN desktop mode is turned off`() {
        RuntimeEnvironment.setQualifiers("sw700dp")
        FoldDesktopMode.sync(testContext, store, settings, desktopTab.id)
        RuntimeEnvironment.setQualifiers("sw400dp")

        FoldDesktopMode.sync(testContext, store, settings, desktopTab.id)

        assertFalse(store.state.desktopMode)
        captor.assertLastAction(EngineAction.ToggleDesktopModeAction::class) {
            assertEquals(desktopTab.id, it.tabId)
            assertFalse(it.enable)
        }
    }

    @Test
    fun `GIVEN the feature was reset WHEN syncing with the same window size THEN it acts again`() {
        RuntimeEnvironment.setQualifiers("sw700dp")
        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)
        store.dispatch(DefaultDesktopModeAction.DesktopModeUpdated(newValue = false))
        FoldDesktopMode.reset()

        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)

        assertTrue(store.state.desktopMode)
    }

    @Test
    fun `GIVEN the feature is turned off after syncing WHEN reading the override THEN there is none`() {
        RuntimeEnvironment.setQualifiers("sw700dp")
        FoldDesktopMode.sync(testContext, store, settings, mobileTab.id)

        every { settings.desktopModeFollowsFold } returns false

        assertNull(FoldDesktopMode.defaultDesktopModeOverride(settings))
    }
}
