package com.movtery.zalithlauncher.ui

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.movtery.zalithlauncher.ZLApplication
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.DarkMode
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.Background
import com.movtery.zalithlauncher.ui.screens.main.MainScreen
import com.movtery.zalithlauncher.ui.theme.ColorThemeType
import com.movtery.zalithlauncher.ui.theme.ZalithLauncherTheme
import com.movtery.zalithlauncher.ui.theme.glass.SyncGlassWallpaper
import com.movtery.zalithlauncher.utils.device.Architecture
import com.movtery.zalithlauncher.viewmodel.BackgroundViewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.ModifyVersionViewModel
import com.movtery.zalithlauncher.viewmodel.ModpackImportViewModel
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel
import com.tencent.mmkv.MMKV
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper

/** In-memory replacement of the native key-value store */
@Implements(MMKV::class)
class ShadowMMKV {
    companion object {
        private val values = HashMap<String, Any?>()
        private var instance: MMKV? = null

        @JvmStatic
        @Implementation
        fun mmkvWithID(id: String, mode: Int): MMKV =
            instance ?: Shadow.newInstanceOf(MMKV::class.java).also { instance = it }

        @JvmStatic
        @Implementation
        fun mmkvWithID(id: String): MMKV = mmkvWithID(id, 0)

        @JvmStatic
        @Implementation
        fun defaultMMKV(): MMKV = mmkvWithID("", 0)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> get(key: String, def: T): T = if (key in values) values[key] as T else def
    private fun put(key: String, value: Any?) = apply { values[key] = value }.let { instance!! }

    @Implementation fun getString(key: String, def: String?): String? = get(key, def)
    @Implementation fun getInt(key: String, def: Int): Int = get(key, def)
    @Implementation fun getBoolean(key: String, def: Boolean): Boolean = get(key, def)
    @Implementation fun getFloat(key: String, def: Float): Float = get(key, def)
    @Implementation fun getLong(key: String, def: Long): Long = get(key, def)
    @Implementation fun containsKey(key: String): Boolean = key in values
    @Implementation fun contains(key: String): Boolean = key in values
    @Implementation fun decodeString(key: String): String? = get(key, null)
    @Implementation fun decodeString(key: String, def: String?): String? = get(key, def)
    @Implementation fun decodeInt(key: String, def: Int): Int = get(key, def)
    @Implementation fun decodeBool(key: String, def: Boolean): Boolean = get(key, def)
    @Implementation fun putString(key: String, v: String?): android.content.SharedPreferences.Editor = put(key, v)
    @Implementation fun putInt(key: String, v: Int): android.content.SharedPreferences.Editor = put(key, v)
    @Implementation fun putBoolean(key: String, v: Boolean): android.content.SharedPreferences.Editor = put(key, v)
    @Implementation fun putFloat(key: String, v: Float): android.content.SharedPreferences.Editor = put(key, v)
    @Implementation fun putLong(key: String, v: Long): android.content.SharedPreferences.Editor = put(key, v)
    @Implementation fun encode(key: String, v: String?): Boolean { values[key] = v; return true }
    @Implementation fun encode(key: String, v: Int): Boolean { values[key] = v; return true }
    @Implementation fun encode(key: String, v: Boolean): Boolean { values[key] = v; return true }
    @Implementation fun apply() {}
}

/**
 * Renders real launcher screens with the platform's own graphics stack into build/screens.
 * One class per screen: Compose and coroutine dispatchers keep statics, so each needs its own JVM.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class], qualifiers = "w891dp-h411dp-land-420dpi")
abstract class ScreenRender {
    /** The host activity is not part of the manifest */
    @Before
    fun registerActivity() {
        val context = RuntimeEnvironment.getApplication()
        val name = ComponentName(context, ComponentActivity::class.java)
        shadowOf(context.packageManager).addActivityIfNotPresent(name)
    }

    protected fun render(name: String, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val activity = controller.get()
        activity.setTheme(com.movtery.zalithlauncher.R.style.AppTheme_ZalithLauncher)
        controller.create()
        activity.setContent(content = content)
        controller.start().resume().visible()
        repeat(100) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(25)
        }
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(activity.window, bitmap, { result = it }, android.os.Handler(android.os.Looper.getMainLooper()))
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        check(result == PixelCopy.SUCCESS) { "PixelCopy failed: $result" }
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        controller.pause().stop().destroy()
    }

    protected fun prepare(dark: Boolean, glass: GlassMode) {
        val context = RuntimeEnvironment.getApplication()
        GlobalContext = context
        context.applicationInfo.nativeLibraryDir = context.filesDir.absolutePath
        PathManager.refreshPaths(context)
        shadowOf(context.getSystemService(ActivityManager::class.java)).setMemoryInfo(
            ActivityManager.MemoryInfo().apply {
                totalMem = 8L shl 30
                availMem = 4L shl 30
            }
        )
        ZLApplication.DEVICE_ARCHITECTURE = Architecture.ARCH_ARM64
        LauncherSettings.launcherDarkMode.save(if (dark) DarkMode.Enable else DarkMode.Disable)
        LauncherSettings.launcherColorTheme.save(ColorThemeType.GLACIER)
        LauncherSettings.homePlayerModel.save(false)
        LauncherSettings.glassMode.save(glass)
        LauncherSettings.launcherSwapAnimEnabled.save(false)
    }

    @Composable
    private fun App(background: BackgroundViewModel, stack: ScreenBackStackViewModel, events: EventViewModel) {
        ZalithLauncherTheme(backgroundViewModel = background) {
            Box(Modifier.fillMaxSize()) {
                SyncGlassWallpaper(background)
                Background(background, Modifier.fillMaxSize())
                MainScreen(stack, events, ModpackImportViewModel(), ModifyVersionViewModel()) {}
            }
        }
    }

    protected fun home(name: String, dark: Boolean, glass: GlassMode) {
        prepare(dark, glass)
        val background = BackgroundViewModel()
        val stack = ScreenBackStackViewModel()
        render(name) { App(background, stack, EventViewModel()) }
    }

    protected fun settings(name: String, dark: Boolean, glass: GlassMode, page: NormalNavKey = NormalNavKey.Settings.Launcher) {
        prepare(dark, glass)
        val background = BackgroundViewModel()
        val stack = ScreenBackStackViewModel()
        stack.settingsScreen.navigateTo(page)
        stack.mainScreen.navigateTo(stack.settingsScreen)
        render(name) { App(background, stack, EventViewModel()) }
    }
}

class HomeDarkRenderTest : ScreenRender() { @Test fun render() = home("home_dark", true, GlassMode.FULL) }
class HomeLightRenderTest : ScreenRender() { @Test fun render() = home("home_light", false, GlassMode.FULL) }
class HomeOffRenderTest : ScreenRender() { @Test fun render() = home("home_off", true, GlassMode.OFF) }
class HomeLiteRenderTest : ScreenRender() { @Test fun render() = home("home_lite", true, GlassMode.LITE) }
class SettingsDarkRenderTest : ScreenRender() { @Test fun render() = settings("settings_dark", true, GlassMode.FULL) }
class SettingsGameRenderTest : ScreenRender() { @Test fun render() = settings("settings_game", true, GlassMode.FULL, NormalNavKey.Settings.Game) }
class AboutRenderTest : ScreenRender() { @Test fun render() = settings("about", true, GlassMode.FULL, NormalNavKey.Settings.AboutInfo) }
