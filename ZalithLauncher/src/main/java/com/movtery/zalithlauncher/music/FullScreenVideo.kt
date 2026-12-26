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

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

internal fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

/** Puts the video above everything else when the button in YouTube's controls asks for the whole screen */
internal class FullScreenVideo(private val activity: Activity) : WebChromeClient() {
    private var shown: View? = null
    private var callback: CustomViewCallback? = null
    private var back: OnBackPressedCallback? = null

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        if (shown != null) return callback.onCustomViewHidden()
        shown = view
        this.callback = callback
        view.setBackgroundColor(Color.BLACK)
        (activity.window.decorView as ViewGroup).addView(
            view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        //back leaves the whole screen first, and only then the page
        back = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        }.also { (activity as? ComponentActivity)?.onBackPressedDispatcher?.addCallback(it) }
    }

    override fun onHideCustomView() = close()

    fun close() {
        val view = shown ?: return
        shown = null
        back?.remove()
        back = null
        (view.parent as? ViewGroup)?.removeView(view)
        callback?.onCustomViewHidden()
        callback = null
    }
}
