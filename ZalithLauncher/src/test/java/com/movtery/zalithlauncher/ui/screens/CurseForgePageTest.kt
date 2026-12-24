package com.movtery.zalithlauncher.ui.screens

import android.net.Uri
import android.os.SystemClock
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.CurseForgePageState
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

/** The website's side is played by the test, as there is no real page here */
@RunWith(RobolectricTestRunner::class)
class CurseForgePageTest {
    private val site = "https://www.curseforge.com"
    private val state = CurseForgePageState("$site/minecraft/search?class=mc-mods")
    private lateinit var view: WebView
    private val client: WebViewClient get() = shadowOf(view).webViewClient
    private val events = mutableListOf<String>()

    private class Request(private val address: String, private val main: Boolean, private val touched: Boolean) : WebResourceRequest {
        override fun getUrl(): Uri = address.toUri()
        override fun isForMainFrame() = main
        override fun isRedirect() = false
        override fun hasGesture() = touched
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    private fun go(address: String, main: Boolean = true, touched: Boolean = true) =
        client.shouldOverrideUrlLoading(view, Request(address, main, touched))

    @Before
    fun open() {
        SystemClock.setCurrentTimeMillis(1_000_000)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        state.onDownload = { events += "download $it" }
        state.onOutside = { events += "outside $it" }
        state.onOtherApp = { events += "app" }
        view = state.createView(activity) as WebView
    }

    @Test
    fun opensTheSearch() {
        assertEquals("$site/minecraft/search?class=mc-mods", shadowOf(view).lastLoadedUrl)
        state.load("$site/minecraft/mc-mods/jei/files/all")
        assertEquals("$site/minecraft/mc-mods/jei/files/all", shadowOf(view).lastLoadedUrl)
    }

    @Test
    fun staysOnTheWebsite() {
        assertFalse(go("$site/minecraft/mc-mods/jei"))
        client.doUpdateVisitedHistory(view, "$site/minecraft/mc-mods/jei", false)
        assertEquals("$site/minecraft/mc-mods/jei", state.url)
        assertTrue(events.isEmpty())
    }

    /** The website changes its address without loading anything, then its countdown asks for the file */
    @Test
    fun handsOverEachDownloadOnce() {
        val page = "$site/minecraft/mc-mods/jei/download/9885462"
        client.doUpdateVisitedHistory(view, "$site/minecraft/mc-mods/jei/files/all", false)
        client.doUpdateVisitedHistory(view, page, false)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        assertTrue(go("$site/api/v1/mods/238222/files/9885462/download", touched = false))
        assertTrue(go("https://edge.forgecdn.net/files/9885/462/jei.jar", main = false, touched = false))
        shadowOf(view).downloadListener.onDownloadStart("https://edge.forgecdn.net/a.jar", "", "", "", 1L)
        assertEquals(listOf("download $page"), events)
        //the page itself stays where files are chosen
        assertEquals("$site/minecraft/mc-mods/jei/files/all", state.url)

        ShadowSystemClock.advanceBy(Duration.ofSeconds(9))
        client.doUpdateVisitedHistory(view, page, false)
        assertEquals(2, events.size)
    }

    @Test
    fun otherAddresses() {
        assertTrue(go("https://ads.example.org/", touched = false))
        assertTrue(go("intent://scan/#Intent;end"))
        assertTrue(events.isEmpty())
        //frames belong to the page
        assertFalse(go("https://ads.example.org/", main = false))
        assertTrue(go("https://discord.gg/curseforge"))
        assertTrue(go("curseforge://install?addonId=1&fileId=2"))
        assertEquals(listOf("outside https://discord.gg/curseforge", "app"), events)
    }

    @Test
    fun getsOverACrash() {
        val before = state.generation
        val detail = object : RenderProcessGoneDetail() {
            override fun didCrash() = true
            override fun rendererPriorityAtExit() = 0
        }
        assertTrue(client.onRenderProcessGone(view, detail))
        assertEquals(before + 1, state.generation)
        //nothing touches the dead view any more
        state.load("$site/minecraft")
        assertEquals("$site/minecraft/search?class=mc-mods", shadowOf(view).lastLoadedUrl)
        assertEquals("$site/minecraft", state.url)
    }
}
