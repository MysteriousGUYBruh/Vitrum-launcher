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

package com.movtery.zalithlauncher.bridge;

import android.content.Context;

import androidx.annotation.Keep;

@Keep
public final class ZLBridge {
    //AWT
    public static final int EVENT_TYPE_CHAR = 1000;
    public static final int EVENT_TYPE_CURSOR_POS = 1003;
    public static final int EVENT_TYPE_KEY = 1005;
    public static final int EVENT_TYPE_MOUSE_BUTTON = 1006;

    public static void sendKey(char keychar, int keycode) {
        // TODO: Android -> AWT keycode mapping
        sendInputData(EVENT_TYPE_KEY, (int) keychar, keycode, 1, 0);
        sendInputData(EVENT_TYPE_KEY, (int) keychar, keycode, 0, 0);
    }

    public static void sendKey(char keychar, int keycode, int state) {
        // TODO: Android -> AWT keycode mapping
        sendInputData(EVENT_TYPE_KEY, (int) keychar, keycode, state, 0);
    }

    public static void sendChar(char keychar){
        sendInputData(EVENT_TYPE_CHAR, (int) keychar, 0, 0, 0);
    }

    public static void sendMousePress(int awtButtons, boolean isDown) {
        sendInputData(EVENT_TYPE_MOUSE_BUTTON, awtButtons, isDown ? 1 : 0, 0, 0);
    }

    public static void sendMousePress(int awtButtons) {
        sendMousePress(awtButtons, true);
        sendMousePress(awtButtons, false);
    }

    public static void sendMousePos(int x, int y) {
        sendInputData(EVENT_TYPE_CURSOR_POS, x, y, 0, 0);
    }

    //Game
    @Keep public static native void initializeGameExitHook();
    @Keep public static native void setupExitMethod(Context context);

    //Launch
    @Keep public static native void setLdLibraryPath(String ldLibraryPath);
    @Keep public static native boolean dlopen(String libPath);

    //Render
    @Keep public static native void setupBridgeWindow(Object surface);
    @Keep public static native void releaseBridgeWindow();
    /** Limits every renderer to the given frame rate, 0 removes the limit */
    @Keep public static native void setFrameLimit(int fps);
    // Pictures between the frames of the game: 0 for none, 1 light, 2 smooth. Factor: pictures for 100 frames, 0 to fill up the screen
    @Keep public static native void setFrameGen(int mode, int factor);
    // Pictures a second that the screen can show while it runs, 0 while it is off, -1 if the renderer does not allow it
    @Keep public static native int getFrameGenRate();
    // Pictures presented so far while frames are generated
    @Keep public static native int getShownFrames();
    /** Fills in the times of the latest frames in microseconds and returns how many there are */
    @Keep public static native int getFrameTimes(int[] outTimes);
    /** The thread that presents the frames, 0 before the first one */
    @Keep public static native int getRenderThread();
    /** Percent of a frame that this thread computes instead of waiting for the graphics chip, -1 if unknown */
    @Keep public static native int getRenderLoad();
    @Keep public static native void moveWindow(int xOffset, int yOffset);
    @Keep public static native int renderAWTScreenFrame(int[] outArray);

    //Input
    @Keep public static native void sendInputData(int type, int i1, int i2, int i3, int i4);
    @Keep public static native void clipboardReceived(String data, String mimeTypeSub);

    //Utils
    @Keep public static native int chdir(String path);

    //Narrator (flite)
    /**
     * 返回当前（Dalvik/ART）JavaVM 指针，供游戏 JVM 侧原生代码经环境变量 attach 回安卓运行时
     */
    @Keep
    public static native long getJavaVMPointer();

    /**
     * 为对象创建全局引用并以十六进制字符串返回其地址，配合 {@link #getJavaVMPointer()} 注入环境变量
     */
    @Keep
    public static native String jObjectToString(Object object);

    static {
        NativeLibraryLoader.loadExitHookLib();
        NativeLibraryLoader.loadPojavLib();
        NativeLibraryLoader.loadPojavAWTLib();
    }
}
