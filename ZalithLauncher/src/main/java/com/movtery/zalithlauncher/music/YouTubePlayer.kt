/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.music

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.serialization.Serializable

private const val TAG = "YouTubePlayer"

/** The player wants to know which app shows it, in the form of an address */
private const val ORIGIN = "https://${BuildConfig.APPLICATION_ID}"

/** Going back restarts a video that has played for longer than this */
private const val RESTART_AFTER_SECONDS = 3.0

fun isWebViewAvailable(): Boolean = runCatching { WebView.getCurrentWebViewPackage() != null }.getOrDefault(false)

private var dataDirectoryChosen = false

/** Launcher and game run side by side for a moment, and two processes must not share the data of a web view */
internal fun chooseWebDataDirectory() {
    if (dataDirectoryChosen || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    dataDirectoryChosen = true
    val process = Application.getProcessName().substringAfter(':', "")
    if (process.isEmpty()) return
    runCatching { WebView.setDataDirectorySuffix(process) }
        .onFailure { Logger.warning(TAG, "Failed to choose the web view's folder", it) }
}

@Serializable
internal class PlayerMessage(
    val type: String,
    val state: Int = -1,
    val code: Int = 0,
    val position: Double = 0.0,
    val duration: Double = 0.0
)

/**
 * YouTube's embedded player, for watching videos: https://developers.google.com/youtube/iframe_api_reference
 * In the launcher it brings its own controls, above a game there are small buttons next to it.
 *
 * Unlike [MusicService] it plays only while its picture is on the screen, which is what YouTube asks for.
 * For the main thread only. Launcher and game have one each.
 */
object YouTubePlayer {
    private val mainThread = Handler(Looper.getMainLooper())
    private val queue = PlayQueue()
    private var view: WebView? = null
    private var ready = false
    private var playWhenReady = false
    private var position = 0.0
    private var state = MusicState()
    private var pausedByLeaving = false

    /** What was on when the page with the videos was closed, and where */
    private var left: Pair<Track, Double>? = null

    /** Changes when a new view is needed because the system stopped the old one */
    var generation by mutableIntStateOf(0)
        private set

    /** The system has stopped the page. Its view is of no use any more and only takes up memory */
    var isGone by mutableStateOf(false)
        private set

    val isActive: Boolean get() = queue.current != null
    val positionMs: Long get() = (position * 1000).toLong()

    internal fun play(tracks: List<Track>, index: Int, fromMs: Long = 0L) {
        queue.set(tracks, index, shuffle = false)
        start(from = fromMs / 1000.0)
    }

    /** Begins with the current video of the queue */
    private fun start(from: Double = 0.0, play: Boolean = true) {
        val track = queue.current ?: return
        position = from
        playWhenReady = play
        pausedByLeaving = false
        publish(MusicState(track = track, loading = play, durationMs = track.durationMs))
        if (view == null) {
            isGone = false
            generation++
        } else if (ready) load()
    }

    private fun load() {
        val id = queue.current?.youTubeId ?: return
        run("${if (playWhenReady) "load" else "cue"}VideoById({videoId:'$id',startSeconds:$position})")
    }

    private fun publish(state: MusicState) {
        this.state = state
        MusicPlayer.onYouTubeState(state)
    }

    private fun run(call: String) {
        view?.evaluateJavascript("player.$call", null)
    }

    internal fun toggle() {
        when {
            state.playing || state.loading -> pause()
            //the view is let go while a video is paused for long
            view == null || state.failed -> start(from = position)
            else -> {
                playWhenReady = true
                if (ready) run("playVideo()")
                //shows the picture before the music begins
                publish(state.copy(loading = true))
            }
        }
    }

    internal fun pause() {
        playWhenReady = false
        pausedByLeaving = false
        if (ready) run("pauseVideo()")
        if (state.playing || state.loading) publish(state.copy(playing = false, loading = false))
    }

    /**
     * The picture is not on the screen any more, so the sound has to stop as well
     * @return whether there was any
     */
    internal fun onLeave(): Boolean {
        if (!state.playing && !state.loading) return false
        pause()
        pausedByLeaving = true
        return true
    }

    internal fun onReturn() {
        if (pausedByLeaving && !state.playing && !state.loading) toggle()
        pausedByLeaving = false
    }

    internal fun next() {
        if (queue.next(wrap = true) != null) start()
    }

    internal fun previous() {
        if (position <= RESTART_AFTER_SECONDS) queue.previous() ?: return
        start()
    }

    internal fun seekTo(positionMs: Long) {
        position = positionMs / 1000.0
        if (ready) run("seekTo($position,true)")
    }

    internal fun setVolume(volume: Int) {
        if (ready) run("setVolume(${volume.coerceIn(0, 100)})")
    }

    internal fun remove(trackId: String) {
        if (!queue.remove(trackId)) return
        if (isActive) start() else close()
    }

    /** Ends the playback like [close], but [comeBack] shows the video again where it was */
    internal fun leavePage() {
        left = queue.current?.let { it to position }
        close()
    }

    internal fun comeBack() {
        val (track, position) = left ?: return
        left = null
        if (isActive) return
        queue.set(listOf(track), 0, shuffle = false)
        start(from = position, play = false)
    }

    /** Ends the playback for good, the picture disappears */
    fun close() {
        if (!isActive) return
        queue.clear()
        playWhenReady = false
        if (ready) run("stopVideo()")
        state = MusicState()
        MusicPlayer.onYouTubeState(null)
    }

    /**
     * @param controls YouTube's own controls, with the button for the whole screen
     * @return null if there is no web view to be had right now, for example while the system updates it
     * or as long as a game that has just been closed still holds its files
     */
    internal fun createView(context: Context, controls: Boolean = false): WebView? = runCatching {
        chooseWebDataDirectory()
        newView(context, controls)
    }.onFailure {
        Logger.warning(TAG, "Failed to open the player", it)
        view = null
        ready = false
        //not while the view is being asked for
        mainThread.post { if (view == null) fail() }
    }.getOrNull()

    private fun fail() {
        playWhenReady = false
        if (!isActive) return
        publish(state.copy(playing = false, loading = false, failed = true))
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newView(context: Context, controls: Boolean): WebView {
        return WebView(context).apply {
            //with the default of a new view, wrap content, a page is told that it has no height at all
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            //if the phone runs out of memory, the music has to go before the game does
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            //the finger was on the launcher's own play button, not on the page
            settings.mediaPlaybackRequiresUserGesture = false
            //there is nothing to type, and keys belong to the game
            isFocusable = false
            isFocusableInTouchMode = false
            webViewClient = Client
            //only offers the button if there is something that shows the video on the whole screen
            if (controls) context.findActivity()?.let { webChromeClient = FullScreenVideo(it) }
            addJavascriptInterface(Bridge(this), "Vitrum")
            loadDataWithBaseURL(ORIGIN, playerPage(ORIGIN, controls), "text/html", "utf-8", null)
            view = this
            ready = false
        }
    }

    internal fun releaseView(released: WebView) {
        if (view === released) {
            view = null
            ready = false
            playWhenReady = false
            if (state.playing || state.loading) publish(state.copy(playing = false, loading = false))
        }
        (released.webChromeClient as? FullScreenVideo)?.close()
        released.stopLoading()
        released.destroy()
    }

    private fun onMessage(message: PlayerMessage) {
        when (message.type) {
            "ready" -> {
                ready = true
                setVolume(MusicSettings.volume.getValue())
                load()
            }
            "time" -> {
                position = message.position
                val duration = (message.duration * 1000).toLong()
                if (duration > 0 && duration != state.durationMs) publish(state.copy(durationMs = duration))
            }
            "state" -> onPlayerState(message.state)
            "error" -> onPlayerError(message.code)
            "offline" -> {
                //the page could not even load the player, the next attempt needs a new one
                view = null
                fail()
            }
        }
    }

    private fun onPlayerState(value: Int) {
        if (!isActive) return
        when (value) {
            0 -> onEnded()
            1 -> {
                playWhenReady = true
                publish(state.copy(playing = true, loading = false, failed = false))
            }
            2 -> publish(state.copy(playing = false, loading = false))
            3 -> publish(state.copy(loading = true, playing = false))
            5 -> publish(state.copy(playing = false, loading = false))
        }
    }

    /** Nothing starts by itself that nobody asked for */
    private fun onEnded() {
        position = 0.0
        playWhenReady = false
        publish(state.copy(playing = false, loading = false))
    }

    private fun onPlayerError(code: Int) {
        Logger.warning(TAG, "${queue.current?.id} cannot be played: error $code")
        fail()
    }

    @Keep
    private class Bridge(private val view: WebView) {
        @JavascriptInterface
        fun post(json: String) {
            val message = runCatching { GLOBAL_JSON.decodeFromString<PlayerMessage>(json) }.getOrNull() ?: return
            mainThread.post { if (YouTubePlayer.view === view) onMessage(message) }
        }
    }

    private object Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame) return false
            //the logo and the title in the player lead to YouTube
            val url = request.url
            if (request.hasGesture() && (url.scheme == "https" || url.scheme == "http")) runCatching {
                view.context.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return true
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Logger.warning(TAG, "The player was stopped, crashed: ${detail.didCrash()}")
            if (YouTubePlayer.view === view) {
                YouTubePlayer.view = null
                ready = false
                fail()
                isGone = true
            }
            //otherwise the system ends the whole app, and with it the game
            return true
        }
    }
}

internal fun playerPage(origin: String, controls: Boolean): String = """
<!doctype html>
<html>
<head>
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;background:#000;overflow:hidden}iframe{position:fixed;left:0;top:0;width:100%;height:100%;border:0}</style>
</head>
<body>
<div id="player"></div>
<script>
var player;
function post(message) { Vitrum.post(JSON.stringify(message)); }
function tell() {
  if (player && player.getDuration) {
    post({type: 'time', position: player.getCurrentTime() || 0, duration: player.getDuration() || 0});
  }
}
function onYouTubeIframeAPIReady() {
  player = new YT.Player('player', {
    width: '100%',
    height: '100%',
    playerVars: {playsinline: 1, controls: ${if (controls) 1 else 0}, fs: ${if (controls) 1 else 0}, disablekb: 1, rel: 0, origin: '$origin'},
    events: {
      onReady: function () { post({type: 'ready'}); setInterval(tell, 500); },
      onStateChange: function (event) { tell(); post({type: 'state', state: event.data}); },
      onError: function (event) { post({type: 'error', code: event.data}); }
    }
  });
}
</script>
<script src="https://www.youtube.com/iframe_api" onerror="post({type: 'offline'})"></script>
</body>
</html>
""".trim()
