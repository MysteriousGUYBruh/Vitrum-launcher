package com.movtery.zalithlauncher.ui

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.ZLApplication
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.account.auth_server.ElyByServer
import com.movtery.zalithlauncher.game.account.auth_server.data.AuthServer
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.booster.BoosterMode
import com.movtery.zalithlauncher.game.booster.SpeedTestState
import com.movtery.zalithlauncher.game.booster.TestAdvice
import com.movtery.zalithlauncher.game.booster.TestReport
import com.movtery.zalithlauncher.game.booster.TestResult
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.game.download.website.DownloadKind
import com.movtery.zalithlauncher.game.download.website.WebsiteDownload
import com.movtery.zalithlauncher.game.download.website.curseForgeFilesUrl
import com.movtery.zalithlauncher.game.modcheck.CrashCause
import com.movtery.zalithlauncher.game.modcheck.CrashFinding
import com.movtery.zalithlauncher.game.modcheck.GameSetup
import com.movtery.zalithlauncher.game.modcheck.ModChange
import com.movtery.zalithlauncher.game.modcheck.ModFacts
import com.movtery.zalithlauncher.game.modcheck.ModHunt
import com.movtery.zalithlauncher.game.modcheck.ModIssue
import com.movtery.zalithlauncher.game.modcheck.ModKind
import com.movtery.zalithlauncher.game.modcheck.ModPart
import com.movtery.zalithlauncher.game.modcheck.VersionRule
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionConfig
import com.movtery.zalithlauncher.game.version.installed.VersionInfo
import com.movtery.zalithlauncher.game.version.installed.VersionType
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.game.version.saves.WorldBackup
import com.movtery.zalithlauncher.game.versioninfo.MinecraftVersion
import com.movtery.zalithlauncher.music.AUDIUS_PREFIX
import com.movtery.zalithlauncher.music.MusicSearchViewModel
import com.movtery.zalithlauncher.music.MusicState
import com.movtery.zalithlauncher.music.RADIO_PREFIX
import com.movtery.zalithlauncher.music.Track
import com.movtery.zalithlauncher.music.YouTubeException
import com.movtery.zalithlauncher.music.youTubeTrack
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.MiscSettings
import com.movtery.zalithlauncher.setting.MusicSettings
import com.movtery.zalithlauncher.setting.enums.DarkMode
import com.movtery.zalithlauncher.setting.enums.FpsDisplayMode
import com.movtery.zalithlauncher.setting.enums.GlassMode
import com.movtery.zalithlauncher.setting.enums.UiStyle
import com.movtery.zalithlauncher.ui.activities.CrashType
import com.movtery.zalithlauncher.ui.components.DialogSurface
import com.movtery.zalithlauncher.ui.components.DropdownMenu
import com.movtery.zalithlauncher.ui.components.MenuState
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.AddDownloadsDialog
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.CurseForgeKeyDialog
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.CurseForgeKeyNotice
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.CurseForgePageLayout
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.CurseForgePageState
import com.movtery.zalithlauncher.ui.screens.content.elements.Background
import com.movtery.zalithlauncher.ui.screens.content.elements.BeforeHuntDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.HuntOverDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.HuntingDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.LoginMenuDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.ModCheckDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.OtherServerLoginDialog
import com.movtery.zalithlauncher.ui.screens.content.home.banner.BannerCardManager
import com.movtery.zalithlauncher.ui.screens.content.settings.MusicContent
import com.movtery.zalithlauncher.ui.screens.content.settings.VideoContent
import com.movtery.zalithlauncher.ui.screens.content.versions.elements.WorldBackupsDialog
import com.movtery.zalithlauncher.ui.screens.game.elements.DraggableGameBall
import com.movtery.zalithlauncher.ui.screens.game.elements.GameMenuSubscreen
import com.movtery.zalithlauncher.ui.screens.game.elements.GameMusicBar
import com.movtery.zalithlauncher.ui.screens.game.elements.GameMusicContent
import com.movtery.zalithlauncher.ui.screens.game.elements.GameVideoContent
import com.movtery.zalithlauncher.ui.screens.game.elements.SpeedTestCard
import com.movtery.zalithlauncher.ui.screens.game.elements.YouTubePlayerWindow
import com.movtery.zalithlauncher.ui.screens.game.elements.hudPlace
import com.movtery.zalithlauncher.ui.screens.main.CrashFix
import com.movtery.zalithlauncher.ui.screens.main.CrashHelp
import com.movtery.zalithlauncher.ui.screens.main.CrashHelpContent
import com.movtery.zalithlauncher.ui.screens.main.ErrorScreen
import com.movtery.zalithlauncher.ui.screens.main.MainScreen
import com.movtery.zalithlauncher.ui.theme.ColorThemeType
import com.movtery.zalithlauncher.ui.theme.ZalithLauncherTheme
import com.movtery.zalithlauncher.ui.theme.glass.GlassBackdrop
import com.movtery.zalithlauncher.ui.theme.glass.LocalGameBackdrop
import com.movtery.zalithlauncher.ui.theme.glass.SyncGlassWallpaper
import com.movtery.zalithlauncher.ui.theme.glass.blurGameSample
import com.movtery.zalithlauncher.ui.theme.glass.isGlassEnabled
import com.movtery.zalithlauncher.ui.theme.prism.PrismColors
import com.movtery.zalithlauncher.ui.theme.prism.PrismPreset
import com.movtery.zalithlauncher.utils.device.Architecture
import com.movtery.zalithlauncher.viewmodel.BackgroundViewModel
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel
import com.movtery.zalithlauncher.viewmodel.ModDoctorState
import com.movtery.zalithlauncher.viewmodel.ModifyVersionViewModel
import com.movtery.zalithlauncher.viewmodel.ModpackImportViewModel
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel
import com.tencent.mmkv.MMKV
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.robolectric.shadows.ShadowDialog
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

    private fun copy(window: Window): Bitmap {
        val view = window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, bitmap, { result = it }, android.os.Handler(android.os.Looper.getMainLooper()))
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        check(result == PixelCopy.SUCCESS) { "PixelCopy failed: $result" }
        return bitmap
    }

    /** Popups have no [Window], only a root view and its surface */
    private fun popups(activity: ComponentActivity): List<Pair<Bitmap, WindowManager.LayoutParams>> {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
        return views.filterIsInstance<View>()
            .filter { it !== activity.window.decorView && it.javaClass.name.contains("Popup") && it.width > 0 }
            .map { view ->
                val root = View::class.java.getMethod("getViewRootImpl").invoke(view)!!
                val surface = root.javaClass.getDeclaredField("mSurface").apply { isAccessible = true }.get(root) as Surface
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(surface, bitmap, {}, android.os.Handler(android.os.Looper.getMainLooper()))
                ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
                bitmap to (view.layoutParams as WindowManager.LayoutParams)
            }
    }

    /**
     * @param pressAt where a finger rests while the picture is taken, as fractions of the screen
     * @param tap the finger has left again
     */
    @OptIn(ExperimentalComposeUiApi::class)
    /** More of the real time that a delay waits for, in 25 ms */
    protected var patience = 0

    /** Where the finger comes down if [render] is not told, and where it goes from there without letting go */
    protected var hold: Pair<Float, Float>? = null
    protected var dragTo: Pair<Float, Float>? = null

    protected fun render(name: String, pressAt: Pair<Float, Float>? = null, tap: Boolean = false, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val activity = controller.get()
        activity.setTheme(com.movtery.zalithlauncher.R.style.AppTheme_ZalithLauncher)
        controller.create()
        //popups poll their position in every frame, which never lets the test clock come to rest
        val policy = object : InfiniteAnimationPolicy {
            override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = awaitCancellation()
        }
        val recomposer = activity.window.decorView.createLifecycleAwareWindowRecomposer(policy, activity.lifecycle)
        activity.setContent(parent = recomposer, content = content)
        controller.start().resume().visible()
        repeat(100 + patience) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(25)
        }
        (pressAt ?: hold)?.let { (x, y) ->
            val decor = activity.window.decorView
            val now = SystemClock.uptimeMillis()
            activity.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x * decor.width, y * decor.height, 0))
            dragTo?.let { (toX, toY) ->
                repeat(16) { step ->
                    val part = (step + 1) / 16f
                    ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
                    activity.dispatchTouchEvent(MotionEvent.obtain(now, now + 16L * (step + 1), MotionEvent.ACTION_MOVE, (x + (toX - x) * part) * decor.width, (y + (toY - y) * part) * decor.height, 0))
                }
            }
            if (tap && dragTo == null) activity.dispatchTouchEvent(MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, x * decor.width, y * decor.height, 0))
            repeat(40) { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS) }
        }
        //there is no draw pass here for what only changes the drawing, like the next frame of a GIF
        val record = View::class.java.getMethod("updateDisplayListIfDirty")
        repeat(4) {
            record.invoke(activity.window.decorView)
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            Thread.sleep(25)
        }
        val bitmap = copy(activity.window)
        popups(activity).forEach { (popup, params) ->
            println("$name: popup ${popup.width}x${popup.height} at ${params.x},${params.y}")
            android.graphics.Canvas(bitmap).drawBitmap(popup, params.x.toFloat(), params.y.toFloat(), null)
        }
        //dialogs live in a window of their own, stack it like the system would
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.let { window ->
            val dialog = copy(window)
            android.graphics.Canvas(bitmap).apply {
                drawColor(android.graphics.Color.argb(110, 0, 0, 0))
                drawBitmap(dialog, (bitmap.width - dialog.width) / 2f, (bitmap.height - dialog.height) / 2f, null)
            }
        }
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        controller.pause().stop().destroy()
    }

    /** Main thread time per frame while a finger scrolls up and down */
    protected fun bench(name: String, content: @Composable () -> Unit) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val activity = controller.get()
        activity.setTheme(com.movtery.zalithlauncher.R.style.AppTheme_ZalithLauncher)
        controller.create()
        val policy = object : InfiniteAnimationPolicy {
            override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = awaitCancellation()
        }
        val recomposer = activity.window.decorView.createLifecycleAwareWindowRecomposer(policy, activity.lifecycle)
        activity.setContent(parent = recomposer, content = content)
        controller.start().resume().visible()
        repeat(100) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(15)
        }
        val decor = activity.window.decorView
        val x = decor.width * 0.6f
        fun touch(action: Int, y: Float) {
            val now = SystemClock.uptimeMillis()
            activity.dispatchTouchEvent(MotionEvent.obtain(now, now, action, x, y, 0))
        }
        //what a frame does on the UI thread: layout and callbacks, then recording everything that is dirty
        val record = View::class.java.getMethod("updateDisplayListIfDirty")
        fun frame() {
            ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS)
            record.invoke(decor)
        }
        val times = ArrayList<Long>()
        repeat(12) { round ->
            val up = round % 2 == 0
            var y = decor.height * if (up) 0.9f else 0.2f
            touch(MotionEvent.ACTION_DOWN, y)
            repeat(40) {
                y += decor.height * if (up) -0.017f else 0.017f
                touch(MotionEvent.ACTION_MOVE, y)
                val start = System.nanoTime()
                frame()
                if (round >= 4) times += System.nanoTime() - start
            }
            touch(MotionEvent.ACTION_UP, y)
            ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS)
        }
        times.sort()
        touch(MotionEvent.ACTION_DOWN, decor.height * 0.9f)
        repeat(20) { touch(MotionEvent.ACTION_MOVE, decor.height * (0.9f - 0.03f * it)); frame() }
        repeat(20) { touch(MotionEvent.ACTION_MOVE, decor.height * (0.3f + 0.02f * it)); frame() }
        File("build/screens").mkdirs()
        File("build/screens/bench_$name.png").outputStream().use { copy(activity.window).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val line = "$name median=${times[times.size / 2] / 1000}us p90=${times[times.size * 9 / 10] / 1000}us"
        File("build/screens").mkdirs()
        File("build/screens/bench.txt").appendText(line + "\n")
        controller.pause().stop().destroy()
    }

    /** Installs some made-up versions, two of them in a group */
    protected fun fakeVersions() {
        val home = File(RuntimeEnvironment.getApplication().filesDir, ".minecraft")
        fun version(name: String, minecraft: String, loader: ModLoader?, group: String = ""): Version {
            val folder = File(home, "versions/$name").apply { mkdirs() }
            return Version(
                versionName = name,
                gameHome = home.absolutePath,
                versionConfig = VersionConfig(folder),
                versionInfo = VersionInfo(
                    minecraftVersion = minecraft,
                    quickPlay = VersionInfo.QuickPlay(false, false, false),
                    loaderInfos = listOfNotNull(loader?.let { VersionInfo.LoaderInfo(it, "1.0") }),
                    type = if (name.startsWith("Snapshot")) MinecraftVersion.Type.Snapshot else MinecraftVersion.Type.Release
                ),
                isValid = true,
                versionType = if (loader == null) VersionType.VANILLA else VersionType.MODLOADERS
            ).apply { setGroupAndSave(group) }
        }
        val versions = listOf(
            version("Vanilla 1.21.11", "1.21.11", null),
            version("Fabric 1.16.5", "1.16.5", ModLoader.FABRIC),
            version("Forge 1.12.2", "1.12.2", ModLoader.FORGE),
            version("NeoForge 1.21.1", "1.21.1", ModLoader.NEOFORGE),
            version("Quilt 1.18.2", "1.18.2", ModLoader.QUILT),
            version("Snapshot 26.1", "26.1", null),
            version("Survival with friends", "1.20.1", ModLoader.FORGE, "Modpack"),
            version("HMI test", "1.12.2", ModLoader.FORGE, "Modpack")
        )
        fun <T> flow(field: String): MutableStateFlow<T> {
            @Suppress("UNCHECKED_CAST")
            return VersionsManager::class.java.getDeclaredField(field).apply { isAccessible = true }.get(VersionsManager) as MutableStateFlow<T>
        }
        flow<List<Version>>("_versions").value = versions
        flow<Version?>("_currentVersion").value = versions[2]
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
        LauncherSettings.uiStyle.save(UiStyle.GLASS)
    }

    @Composable
    protected fun App(
        background: BackgroundViewModel,
        stack: ScreenBackStackViewModel,
        events: EventViewModel,
        overlay: @Composable () -> Unit = {}
    ) {
        ZalithLauncherTheme(backgroundViewModel = background) {
            Box(Modifier.fillMaxSize()) {
                SyncGlassWallpaper(background)
                Background(background, Modifier.fillMaxSize())
                MainScreen(stack, events, ModpackImportViewModel(), ModifyVersionViewModel()) {}
                overlay()
            }
        }
    }

    protected fun home(name: String, dark: Boolean, glass: GlassMode, pressAt: Pair<Float, Float>? = null, overlay: @Composable () -> Unit = {}) {
        prepare(dark, glass)
        val background = BackgroundViewModel()
        val stack = ScreenBackStackViewModel()
        render(name, pressAt) { App(background, stack, EventViewModel(), overlay) }
    }

    protected fun prism(name: String, dark: Boolean, page: NormalNavKey.Settings? = null, pressAt: Pair<Float, Float>? = null) {
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(UiStyle.PRISM)
        fakeVersions()
        val stack = ScreenBackStackViewModel()
        page?.let {
            stack.settingsScreen.clearWith(it)
            stack.mainScreen.navigateTo(stack.settingsScreen)
        }
        render(name, pressAt) { App(BackgroundViewModel(), stack, EventViewModel()) }
    }

    protected fun prismColors(name: String, colors: PrismColors, dark: Boolean = true, page: NormalNavKey.Settings? = null, tapAt: Pair<Float, Float>? = null, overlay: @Composable () -> Unit = {}) {
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(UiStyle.PRISM)
        colors.save()
        fakeVersions()
        val stack = ScreenBackStackViewModel()
        page?.let {
            stack.settingsScreen.clearWith(it)
            stack.mainScreen.navigateTo(stack.settingsScreen)
        }
        render(name, tapAt, tap = true) { App(BackgroundViewModel(), stack, EventViewModel(), overlay) }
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

private val customServer = AuthServer("https://skins.example.org/api/", "Example Skins")

class LoginMenuRenderTest : ScreenRender() {
    @Test fun render() = home("login_menu", true, GlassMode.FULL) {
        LoginMenuDialog({}, {}, {}, listOf(ElyByServer.copy(), customServer), {}, {}, {})
    }
}
/** A moving banner on the home page, above a moving background */
class HomeBannerRenderTest : ScreenRender() {
    @Test fun render() {
        val gif = java.io.File(checkNotNull(javaClass.classLoader).getResource("banner.gif").toURI())
        prepare(true, GlassMode.FULL)
        kotlinx.coroutines.runBlocking {
            BannerCardManager.import(RuntimeEnvironment.getApplication(), android.net.Uri.fromFile(gif))
        }
        org.junit.Assert.assertTrue(checkNotNull(BannerCardManager.banner.value).animated)
        gif.copyTo(PathManager.FILE_LAUNCHER_BACKGROUND, overwrite = true)
        home("home_banner", true, GlassMode.FULL)
        PathManager.FILE_LAUNCHER_BACKGROUND.delete()
        BannerCardManager.delete()
        org.junit.Assert.assertNull(BannerCardManager.banner.value)
    }
}
class ElyByLoginRenderTest : ScreenRender() {
    @Test fun render() = home("login_elyby", true, GlassMode.FULL) { OtherServerLoginDialog(ElyByServer) }
}
class AlertRenderTest : ScreenRender() {
    @Test fun render() = home("alert_light", false, GlassMode.FULL) {
        SimpleAlertDialog(title = "Delete Forge 1.12.2?", text = "Worlds and mods of this version are removed as well.", onDismiss = {})
    }
}
class PressRenderTest : ScreenRender() { @Test fun render() = home("press", true, GlassMode.FULL, pressAt = 0.86f to 0.76f) }
class PressLiteRenderTest : ScreenRender() { @Test fun render() = home("press_lite", true, GlassMode.LITE, pressAt = 0.86f to 0.76f) }
class MenuRenderTest : ScreenRender() {
    @Test fun render() = home("menu", true, GlassMode.FULL) {
        Box(Modifier.padding(start = 200.dp, top = 220.dp)) {
            DropdownMenu(expanded = true, onDismissRequest = {}, shape = MaterialTheme.shapes.large, shadowElevation = 3.dp) {
                listOf("Rename", "Copy", "Delete").forEach { DropdownMenuItem(text = { Text(it) }, onClick = {}) }
            }
        }
    }
}
class PrismLightRenderTest : ScreenRender() { @Test fun render() = prism("prism_light", false) }
class PrismDarkRenderTest : ScreenRender() { @Test fun render() = prism("prism_dark", true) }
class PrismSettingsRenderTest : ScreenRender() { @Test fun render() = prism("prism_settings", false, NormalNavKey.Settings.Launcher) }
class PrismMenuRenderTest : ScreenRender() { @Test fun render() = prism("prism_booster", true, NormalNavKey.Settings.Booster) }
class PrismSakuraRenderTest : ScreenRender() { @Test fun render() = prismColors("prism_sakura", PrismPreset.SAKURA.colors) }
class PrismMidnightRenderTest : ScreenRender() { @Test fun render() = prismColors("prism_midnight", PrismPreset.MIDNIGHT.colors, dark = false) }
class PrismCustomRenderTest : ScreenRender() { @Test fun render() = prismColors("prism_custom", PrismColors(0xFFFF5722.toInt(), 0xFF1B5E20.toInt(), 0, 0xFFFFF59D.toInt())) }
class PrismColorsRenderTest : ScreenRender() {
    @Config(qualifiers = "w891dp-h1100dp-420dpi") @Test fun render() =
        prismColors("prism_colors", PrismPreset.CRIMSON.colors.copy(text = 0xFF2A1D1F.toInt()), page = NormalNavKey.Settings.Launcher)
}
class PrismHexRenderTest : ScreenRender() {
    @Config(qualifiers = "w891dp-h1100dp-420dpi") @Test fun render() =
        prismColors("prism_hex", PrismPreset.OCEAN.colors, page = NormalNavKey.Settings.Launcher, tapAt = 0.812f to 0.67f)
}
class PrismPickerRenderTest : ScreenRender() {
    @Config(qualifiers = "w891dp-h1100dp-420dpi") @Test fun render() =
        prismColors("prism_picker", PrismPreset.AMBER.colors, page = NormalNavKey.Settings.Launcher, tapAt = 0.892f to 0.67f)
}
class PrismColorsDefaultRenderTest : ScreenRender() {
    @Config(qualifiers = "in-w800dp-h1100dp-420dpi") @Test fun render() =
        prismColors("prism_colors_default", PrismColors(), dark = false, page = NormalNavKey.Settings.Launcher)
}
class HudSettingsRenderTest : ScreenRender() {
    @Config(qualifiers = "w891dp-h1100dp-420dpi") @Test fun render() {
        com.movtery.zalithlauncher.setting.GameUiSettings.hudMode.save(com.movtery.zalithlauncher.setting.enums.HudMode.ADVANCED)
        settings("hud_settings", true, GlassMode.FULL)
    }
}
class HudSettingsIndonesianRenderTest : ScreenRender() {
    @Config(qualifiers = "in-w800dp-h1700dp-420dpi") @Test fun render() {
        com.movtery.zalithlauncher.setting.GameUiSettings.hudMode.save(com.movtery.zalithlauncher.setting.enums.HudMode.ADVANCED)
        prism("hud_settings_in", false, NormalNavKey.Settings.Launcher)
    }
}
class BoosterReportRenderTest : ScreenRender() {
    @Config(qualifiers = "w891dp-h1500dp-420dpi") @Test fun render() {
        com.movtery.zalithlauncher.setting.GameSettings.frameGen.save(com.movtery.zalithlauncher.setting.enums.FrameGenMode.SMOOTH)
        RuntimeEnvironment.getApplication().let { it.applicationInfo.nativeLibraryDir = it.filesDir.absolutePath; PathManager.refreshPaths(it) }
        com.movtery.zalithlauncher.game.booster.LastGameStore.write(com.movtery.zalithlauncher.game.booster.LastGame("Fabric 1.21.1", 4_320_000, 58, 41, 12, 41.3f))
        settings("booster_report", true, GlassMode.FULL, NormalNavKey.Settings.Booster)
    }
}
class BoosterRenderTest : ScreenRender() { @Test fun render() = settings("booster", true, GlassMode.FULL, NormalNavKey.Settings.Booster) }

/** The player with songs but without its service or network */
abstract class MusicRender : ScreenRender() {
    protected val videos = listOf(
        "Morning in the Village (Official Video)" to "Example Artist", "Redstone Lullaby" to "Another Artist",
        "Deep Below" to "Example Artist", "Nether Sunrise" to "Somebody Else", "Rain on Oak Leaves" to "Another Artist"
    ).mapIndexed { index, (title, artist) -> youTubeTrack("video000000$index".takeLast(11), title, artist, 120_000L + index * 17_000L, null) }
    protected val stations = listOf("Example FM" to "pop, hits", "Night Radio" to "jazz", "Village Radio" to "", "Rock 101" to "rock, metal, 80s")
        .mapIndexed { index, (name, tags) -> Track("radio:$index", name, tags, 0L, "https://example.org/$index") }
    protected open val load: suspend (String) -> List<Track> = { songs }
    protected open val page = "AUDIUS"

    protected val songs = listOf(
        "Morning in the Village" to "Example Artist", "Redstone Lullaby" to "Another Artist",
        "Deep Below" to "Example Artist", "Nether Sunrise" to "Somebody Else", "Rain on Oak Leaves" to "Another Artist",
        "Long Way Home" to "Example Artist"
    ).mapIndexed { index, (title, artist) ->
        Track("$index", title, artist, 120_000L + index * 17_000L, "file:///$index.mp3")
    }

    @Composable
    protected fun Page(library: List<Track>, player: MusicState) {
        val search = remember { MusicSearchViewModel(load) }
        MusicSettings.page.save(page)
        val radio = remember { MusicSearchViewModel { stations } }
        val phone = remember { MusicSearchViewModel { songs } }
        MusicContent(true, search, radio, phone, player, library, { _, _ -> }, {}, {}, {})
    }

    protected fun music(name: String, dark: Boolean, style: UiStyle, library: List<Track>, player: MusicState, tapAt: Pair<Float, Float>? = null) {
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        val background = BackgroundViewModel()
        render(name, tapAt, tap = true) {
            ZalithLauncherTheme(backgroundViewModel = background) {
                Box(Modifier.fillMaxSize()) {
                    SyncGlassWallpaper(background)
                    Background(background, Modifier.fillMaxSize())
                    Page(library, player)
                }
            }
        }
    }
}
class MusicSearchRenderTest : MusicRender() {
    @Test fun render() = music("music_search", true, UiStyle.GLASS, emptyList(), MusicState())
}
class MusicRadioRenderTest : MusicRender() {
    override val page = "RADIO"
    @Test fun render() = music("music_radio", true, UiStyle.GLASS, stations.take(1), MusicState(track = stations[0].copy(title = "Somebody - Some Song", artist = "Example FM")))
}
class MusicRadioPrismRenderTest : MusicRender() {
    override val page = "RADIO"
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi") @Test fun render() = music("music_radio_prism", false, UiStyle.PRISM, emptyList(), MusicState())
}
class MusicPhoneRenderTest : MusicRender() {
    override val page = "PHONE"
    @Test fun render() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.READ_EXTERNAL_STORAGE)
        music("music_phone", true, UiStyle.GLASS, emptyList(), MusicState(track = songs[2], playing = false, durationMs = songs[2].durationMs))
    }
}
class MusicPhoneAccessRenderTest : MusicRender() {
    override val page = "PHONE"
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi") @Test fun render() = music("music_phone_access", false, UiStyle.PRISM, emptyList(), MusicState())
}
abstract class VideoRender : MusicRender() {
    protected fun videos(name: String, dark: Boolean, style: UiStyle, player: MusicState, saved: List<Track> = videos.take(2), page: Int = 0) {
        org.robolectric.shadows.ShadowWebView.setCurrentWebViewPackage(android.content.pm.PackageInfo())
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        val background = BackgroundViewModel()
        render(name) {
            ZalithLauncherTheme(backgroundViewModel = background) {
                Box(Modifier.fillMaxSize()) {
                    SyncGlassWallpaper(background)
                    Background(background, Modifier.fillMaxSize())
                    //the bar on top and the rails on the left
                    Box(Modifier.padding(top = 48.dp, start = 88.dp)) {
                        VideoContent(true, remember { MusicSearchViewModel(load) }, player, saved, {}, { _, _ -> }, {}, page)
                    }
                }
            }
        }
    }
    protected val watching get() = MusicState(track = videos[1], playing = true, durationMs = videos[1].durationMs)
}
class VideoWatchRenderTest : VideoRender() {
    override val load: suspend (String) -> List<Track> = { videos }
    @Test fun render() = videos("video_watch", true, UiStyle.GLASS, watching)
}
class VideoEmptyRenderTest : VideoRender() {
    override val load: suspend (String) -> List<Track> = { throw YouTubeException(YouTubeException.Reason.LIMIT_REACHED, "") }
    @Test fun render() = videos("video_limit", false, UiStyle.GLASS, MusicState(track = songs[0], playing = true))
}
class VideoFailedPrismRenderTest : VideoRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi")
    @Test fun render() = videos("video_failed", false, UiStyle.PRISM, watching.copy(playing = false, failed = true), page = 1)
}
class VideoSettingsRenderTest : VideoRender() {
    @Test fun render() = videos("video_settings", true, UiStyle.GLASS, MusicState(), page = 2)
}
class TurboOnRenderTest : ScreenRender() {
    @Test fun render() {
        com.movtery.zalithlauncher.setting.GameSettings.turboMode.save(true)
        settings("turbo_on", true, GlassMode.FULL, NormalNavKey.Settings.Booster)
    }
}
class GameSettingsRenderTest : ScreenRender() { @Test fun render() = settings("game", false, GlassMode.FULL, NormalNavKey.Settings.Game) }
class MusicSettingsRenderTest : MusicRender() {
    override val page = "SETTINGS"
    @Config(qualifiers = "in-w890dp-h411dp-land-420dpi") @Test fun render() =
        music("music_settings", true, UiStyle.GLASS, songs.take(1), MusicState())
}
class MusicLibraryRenderTest : MusicRender() {
    override val page = "LIBRARY"
    @Test fun render() = music(
        "music_library", true, UiStyle.GLASS, songs,
        MusicState(track = songs[1], playing = false, durationMs = songs[1].durationMs, shuffle = true)
    )
}

/** The in-game menu above a drawn stand-in for the game */
abstract class GameMenuRender : ScreenRender() {
    private fun scene(width: Int, height: Int, night: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        fun rect(x: Float, y: Float, w: Float, h: Float, color: Long) {
            paint.color = color.toInt()
            canvas.drawRect(x * width, y * height, (x + w) * width, (y + h) * height, paint)
        }
        rect(0f, 0f, 1f, 1f, if (night) 0xFF0B1026 else 0xFF8EC5FF)
        rect(0.78f, 0.10f, 0.06f, 0.13f, if (night) 0xFFE6E9F5 else 0xFFFFF3B0)
        listOf(0.08f to 0.16f, 0.42f to 0.10f, 0.63f to 0.22f).forEach { (x, y) ->
            rect(x, y, 0.16f, 0.05f, if (night) 0xFF1B2140 else 0xFFFFFFFF)
        }
        for (column in 0 until 24) {
            val top = 0.52f + 0.05f * ((column * 7 % 5) - 2)
            rect(column / 24f, top, 1f / 24f, 1f, if (night) 0xFF24361F else 0xFF6AAE43)
            rect(column / 24f, top + 0.07f, 1f / 24f, 1f, if (night) 0xFF2D2118 else 0xFF8A6242)
            if (column % 6 == 2) {
                rect(column / 24f, top - 0.22f, 1f / 24f, 0.22f, if (night) 0xFF2A1F14 else 0xFF6B4B2A)
                rect((column - 1) / 24f, top - 0.38f, 3f / 24f, 0.18f, if (night) 0xFF16301A else 0xFF3F8F35)
            }
        }
        rect(0.30f, 0.90f, 0.40f, 0.09f, 0xCC2B2B2B)
        return bitmap
    }

    private class StillBackdrop(override val backgroundBounds: Rect, picture: Bitmap) : GlassBackdrop {
        override val isValid = true
        override val glassLayer: GraphicsLayer? = null
        override val blurredBackgroundFrame = blurGameSample(picture, 2.3f)
    }

    /** Songs in a panel as wide as the one of the menu */
    protected fun songs(name: String, style: UiStyle, dark: Boolean, library: List<Track>, searching: Boolean = false, player: MusicState = MusicState(track = library[1], playing = false, durationMs = library[1].durationMs, shuffle = true), watching: Boolean = false) {
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        render(name) {
            ZalithLauncherTheme {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val picture = remember { scene(constraints.maxWidth, constraints.maxHeight, false) }
                    val backdrop = remember {
                        StillBackdrop(
                            Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
                            Bitmap.createScaledBitmap(picture, 256, 256 * constraints.maxHeight / constraints.maxWidth, true)
                        )
                    }
                    androidx.compose.foundation.Image(picture.asImageBitmap(), null, Modifier.fillMaxSize())
                    CompositionLocalProvider(LocalGameBackdrop provides backdrop.takeIf { isGlassEnabled() }) {
                        DialogSurface(modifier = Modifier.padding(12.dp).size(284.dp, 387.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
                            val search = remember { MusicSearchViewModel { library }.apply { if (searching) search() } }
                            if (watching) GameVideoContent(search, player, library.take(1), { _, _ -> }, { _, _ -> })
                            else GameMusicContent(search, player, library, { _, _ -> }, {})
                        }
                    }
                }
            }
        }
    }

    protected fun menu(name: String, tab: Int, style: UiStyle, glass: GlassMode = GlassMode.FULL, night: Boolean = false, dark: Boolean = true, controls: Int = 0, menu: MenuState = MenuState.SHOW, tapAt: Pair<Float, Float>? = null, above: @Composable () -> Unit = {}) {
        prepare(dark, glass)
        LauncherSettings.uiStyle.save(style)
        render(name, tapAt, tap = true) {
            ZalithLauncherTheme {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val picture = remember { scene(constraints.maxWidth, constraints.maxHeight, night) }
                    val backdrop = remember {
                        StillBackdrop(
                            Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
                            Bitmap.createScaledBitmap(picture, 256, 256 * constraints.maxHeight / constraints.maxWidth, true)
                        )
                    }
                    androidx.compose.foundation.Image(picture.asImageBitmap(), null, Modifier.fillMaxSize())
                    CompositionLocalProvider(LocalGameBackdrop provides backdrop.takeIf { isGlassEnabled() }) {
                        GameMenuSubscreen(
                            state = menu, controlMenuTabIndex = controls, onControlMenuTabChange = {},
                            gameMenuTabIndex = tab, onGameMenuTabChange = {}, fps = { 57 },
                            gamepadViewModel = GamepadViewModel(), closeScreen = {}, onForceClose = {}, onSwitchLog = {},
                            onOpenNoteWeaver = {}, enableTerracotta = true, onOpenTerracottaMenu = {}, onRefreshWindowSize = {},
                            version = remember { packVersion() }, canAddMouseKey = true, onAddMouseKey = {},
                            onInputMethod = {}, onSendKeycode = {}, onReplacementControl = {}, onEditLayout = {},
                            onShowToast = { _, _ -> }
                        )
                        above()
                        DraggableGameBall(Offset(1000f, 20f), {}, {}, { 57 }, FpsDisplayMode.NUMBER, { emptyList() }, { 0 }, { 0 }, false, true)
                    }
                }
            }
        }
    }
}
class GameMenuDayRenderTest : GameMenuRender() { @Test fun render() = menu("menu_game", 0, UiStyle.GLASS) }
class GameHudRenderTest : GameMenuRender() {
    @Test fun render() = menu("hud_game", 0, UiStyle.GLASS, menu = MenuState.HIDE) {
        val readings = com.movtery.zalithlauncher.game.booster.HudReadings(
            gpuModel = "Adreno 740", cpuPercent = 38, gpuPercent = 71, watts = 5.4f, usedMemory = 5_600_000_000, totalMemory = 8_200_000_000,
            cpuCelsius = 63, battery = com.movtery.zalithlauncher.game.booster.DeviceStatus(82, false, 38.2f, 0), shownFps = 60
        )
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            com.movtery.zalithlauncher.ui.screens.game.elements.HudBar(
                items = com.movtery.zalithlauncher.setting.enums.HudItem.entries, readings = readings, engine = "MobileGlues", fps = 30,
                frames = IntArray(60) { if (it == 22) 71_000 else 32_000 + it * 7 % 5 * 700 }, opacity = 0.55f,
                modifier = hudPlace(com.movtery.zalithlauncher.setting.enums.HudPlace.CENTER, androidx.compose.ui.geometry.Offset.Zero)
            )
        }
    }
}
class GameMenuFrameGenRenderTest : GameMenuRender() {
    @Config(qualifiers = "w891dp-h1200dp-420dpi") @Test fun render() {
        com.movtery.zalithlauncher.setting.GameSettings.frameGen.save(com.movtery.zalithlauncher.setting.enums.FrameGenMode.SMOOTH)
        com.movtery.zalithlauncher.setting.GameSettings.frameGenFactor.save(com.movtery.zalithlauncher.setting.enums.FrameGenFactor.ONE_AND_A_HALF)
        menu("menu_frame_gen", 3, UiStyle.GLASS)
    }
}
class GameMenuHudRenderTest : GameMenuRender() {
    @Config(qualifiers = "w891dp-h1200dp-420dpi") @Test fun render() = menu("menu_hud", 0, UiStyle.GLASS)
}
class GameMenuBoostRenderTest : GameMenuRender() { @Test fun render() = menu("menu_boost", 3, UiStyle.GLASS, night = true, controls = 1) }
class GameMenuMusicRenderTest : GameMenuRender() { @Test fun render() = menu("menu_music", 1, UiStyle.GLASS) }
class GameMenuLightRenderTest : GameMenuRender() { @Test fun render() = menu("menu_light", 0, UiStyle.GLASS, dark = false, night = true) }
class GameMenuLiteRenderTest : GameMenuRender() { @Test fun render() = menu("menu_lite", 3, UiStyle.GLASS, GlassMode.LITE) }
class GameMenuOffRenderTest : GameMenuRender() { @Test fun render() = menu("menu_off", 0, UiStyle.GLASS, GlassMode.OFF) }
class GameMenuPrismRenderTest : GameMenuRender() { @Test fun render() = menu("menu_prism", 0, UiStyle.PRISM, dark = false) }
class GameMenuPrismBoostRenderTest : GameMenuRender() { @Test fun render() = menu("menu_prism_boost", 3, UiStyle.PRISM, night = true) }
private val menuSongs = listOf("Morning in the Village" to "Example Artist", "Redstone Lullaby" to "Another Artist", "Deep Below" to "Example Artist", "Nether Sunrise" to "Somebody Else")
    .mapIndexed { index, (title, artist) -> Track("$index", title, artist, 120_000L + index * 17_000L, "file:///$index.mp3") }
class GameMenuSongsRenderTest : GameMenuRender() { @Test fun render() = songs("menu_songs", UiStyle.GLASS, true, menuSongs) }
class GameMenuPrismSongsRenderTest : GameMenuRender() { @Test fun render() = songs("menu_prism_songs", UiStyle.PRISM, true, menuSongs, searching = true) }
class GameMenuTallBoostRenderTest : GameMenuRender() {
    @Config(qualifiers = "w891dp-h900dp-420dpi") @Test fun render() = menu("menu_tall_boost", 3, UiStyle.GLASS)
}
class GameMenuTallGameRenderTest : GameMenuRender() {
    @Config(qualifiers = "w891dp-h900dp-420dpi") @Test fun render() = menu("menu_tall_game", 0, UiStyle.PRISM, controls = 2)
}

abstract class CurseForgeKeyRender : ScreenRender() {
    protected fun page(name: String, style: UiStyle, dark: Boolean, dialog: Boolean) {
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        val background = BackgroundViewModel()
        render(name) {
            ZalithLauncherTheme(backgroundViewModel = background) {
                Box(Modifier.fillMaxSize()) {
                    SyncGlassWallpaper(background)
                    Background(background, Modifier.fillMaxSize())
                    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        CurseForgeKeyNotice(androidText(com.movtery.zalithlauncher.R.string.curseforge_key_missing), {})
                        if (dialog) CurseForgeKeyDialog({})
                    }
                }
            }
        }
    }
}
class KeyNoticeRenderTest : CurseForgeKeyRender() { @Test fun render() = page("key_notice", UiStyle.GLASS, true, false) }
class KeyDialogRenderTest : CurseForgeKeyRender() { @Test fun render() = page("key_dialog", UiStyle.GLASS, true, true) }
class KeyPrismDialogRenderTest : CurseForgeKeyRender() { @Test fun render() = page("key_prism_dialog", UiStyle.PRISM, false, true) }

abstract class WebsiteRender : ScreenRender() {
    protected fun page(name: String, style: UiStyle, dark: Boolean, modpack: Boolean = false, dialog: Boolean = false) {
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        fakeVersions()
        val background = BackgroundViewModel()
        fun file(name: String, kind: DownloadKind, vararg loaders: ModLoader) = WebsiteDownload(File(name), name, kind, loaders.toSet())
        val files = listOf(
            file("example-mod-1.12.2-4.16.1.jar", DownloadKind.MOD, ModLoader.FORGE),
            file("another-mod-fabric-1.12.2.jar", DownloadKind.MOD, ModLoader.FABRIC),
            file("Example Shaders v8.zip", DownloadKind.SHADERS), file("Example Pack 32x.zip", DownloadKind.RESOURCE_PACK),
            file("Example Modpack-1.0.zip", DownloadKind.MODPACK), file("Sky Island.zip", DownloadKind.WORLD)
        )
        render(name) {
            ZalithLauncherTheme(backgroundViewModel = background) {
                Box(Modifier.fillMaxSize()) {
                    SyncGlassWallpaper(background)
                    Background(background, Modifier.fillMaxSize())
                    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        //the room that is left beside the filters and below the tabs
                        Box(Modifier.padding(top = 50.dp, end = 240.dp)) {
                            CurseForgeKeyNotice(
                                androidText(com.movtery.zalithlauncher.R.string.curseforge_key_missing), {},
                                websiteUrl = "https://example.org".takeIf { !modpack }, isModpack = modpack
                            )
                        }
                        if (dialog) AddDownloadsDialog(files, {}, { _, _ -> }, {})
                    }
                }
            }
        }
    }
}
class WebsiteNoticeRenderTest : WebsiteRender() { @Test fun render() = page("website_notice", UiStyle.GLASS, true) }
class WebsiteNoticeSmallRenderTest : WebsiteRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi") @Test fun render() = page("website_notice_small", UiStyle.PRISM, false)
}
class WebsiteModpackRenderTest : WebsiteRender() { @Test fun render() = page("website_modpack", UiStyle.GLASS, true, modpack = true) }
class WebsiteDialogRenderTest : WebsiteRender() { @Test fun render() = page("website_dialog", UiStyle.GLASS, true, dialog = true) }
class WebsiteDialogSmallRenderTest : WebsiteRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi") @Test fun render() = page("website_dialog_small", UiStyle.PRISM, false, dialog = true)
}

/** Web views stay empty here, only what is around them is drawn */
abstract class WebsitePageRender : ScreenRender() {
    protected fun screen(name: String, style: UiStyle, dark: Boolean, page: String? = null, waiting: Boolean = false) {
        org.robolectric.shadows.ShadowWebView.setCurrentWebViewPackage(android.content.pm.PackageInfo())
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        MiscSettings.searchModPlatform.save(Platform.CURSEFORGE)
        fakeVersions()
        val background = BackgroundViewModel()
        if (page == null) {
            val stack = ScreenBackStackViewModel()
            stack.downloadScreen.clearWith(stack.downloadModScreen)
            stack.mainScreen.navigateTo(stack.downloadScreen)
            render(name) { App(background, stack, EventViewModel()) }
        } else render(name) {
            ZalithLauncherTheme(backgroundViewModel = background) {
                Box(Modifier.fillMaxSize()) {
                    SyncGlassWallpaper(background)
                    Background(background, Modifier.fillMaxSize())
                    CurseForgePageLayout(
                        modifier = Modifier.fillMaxSize().padding(top = 44.dp, end = 240.dp),
                        state = remember { CurseForgePageState(page) },
                        filesUrl = curseForgeFilesUrl(page, "1.12.2", null), gameVersion = "1.12.2", hasDownloads = waiting,
                        onAddDownloads = {}, onOpenBrowser = {}, onKeySaved = {}, onAllowFinding = {}.takeIf { waiting }
                    ) { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF0D0D0D))) }
                }
            }
        }
    }
}
class WebsiteScreenRenderTest : WebsitePageRender() { @Test fun render() = screen("page_screen", UiStyle.GLASS, true) }
class WebsiteScreenPrismRenderTest : WebsitePageRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi") @Test fun render() = screen("page_screen_prism", UiStyle.PRISM, false)
}
class WebsiteProjectRenderTest : WebsitePageRender() {
    @Test fun render() = screen("page_project", UiStyle.GLASS, true, "https://www.curseforge.com/minecraft/mc-mods/jei")
}
class WebsiteWaitingRenderTest : WebsitePageRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi") @Test fun render() =
        screen("page_waiting", UiStyle.GLASS, true, "https://www.curseforge.com/minecraft/mc-mods/jei/files/all", waiting = true)
}

/** Scrolls a long settings page, writes the time per frame to build/screens/bench.txt */
abstract class ScrollBench : ScreenRender() {
    protected fun scroll(name: String, style: UiStyle, glass: GlassMode) {
        prepare(true, glass)
        LauncherSettings.uiStyle.save(style)
        val background = BackgroundViewModel()
        val stack = ScreenBackStackViewModel()
        stack.settingsScreen.navigateTo(NormalNavKey.Settings.Launcher)
        stack.mainScreen.navigateTo(stack.settingsScreen)
        bench(name) { App(background, stack, EventViewModel()) }
    }
}
class GlassScrollBenchTest : ScrollBench() { @Test fun bench() = scroll("glass", UiStyle.GLASS, GlassMode.FULL) }
class LiteScrollBenchTest : ScrollBench() { @Test fun bench() = scroll("lite", UiStyle.GLASS, GlassMode.LITE) }
class PrismScrollBenchTest : ScrollBench() { @Test fun bench() = scroll("prism", UiStyle.PRISM, GlassMode.FULL) }

abstract class YouTubeWindowRender : GameMenuRender() {
    protected fun window(name: String, style: UiStyle, menu: MenuState, tapAt: Pair<Float, Float>? = null, content: @Composable () -> Unit) {
        //pages stay blank here, only their surroundings are drawn
        org.robolectric.shadows.ShadowWebView.setCurrentWebViewPackage(android.content.pm.PackageInfo())
        menu(name, 2, style, menu = menu, tapAt = tapAt, above = content)
    }
    protected val videos = listOf("How to Build a Starter Iron Farm" to "Example Channel", "Redstone Lullaby" to "Another Artist", "100 Days on a Tiny Island" to "Somebody Else")
        .mapIndexed { index, (title, channel) -> youTubeTrack("video00000$index", title, channel, 420_000L + index * 61_000L, null) }
    protected val playing = MusicState(track = youTubeTrack("video000001", "Redstone Lullaby", "Another Artist", 137_000L, null), loading = true, durationMs = 137_000L)
}
class YouTubePlayerRenderTest : YouTubeWindowRender() {
    @Test fun render() = window("youtube_player", UiStyle.GLASS, MenuState.HIDE.also { patience = 120 }) { YouTubePlayerWindow(menuOpen = false, player = playing) }
}
class YouTubePlayerButtonsRenderTest : YouTubeWindowRender() {
    @Test fun render() = window("youtube_player_buttons", UiStyle.GLASS, MenuState.HIDE) { YouTubePlayerWindow(menuOpen = false, player = playing) }
}
class MusicBarRenderTest : YouTubeWindowRender() {
    private val song = Track("phone:1", "Morning in the Village", "Example Artist", 120_000L, "content://1")
    @Test fun render() = window("music_bar", UiStyle.GLASS, MenuState.HIDE) { GameMusicBar(menuOpen = false, player = MusicState(track = song, playing = true, durationMs = 120_000L)) }
}
class MusicBarPrismRenderTest : YouTubeWindowRender() {
    private val station = Track(RADIO_PREFIX + "1", "Example FM", "", 0L, "https://example.org")
    @Test fun render() = window("music_bar_prism", UiStyle.PRISM, MenuState.HIDE) { GameMusicBar(menuOpen = false, player = MusicState(track = station, loading = true)) }
}
class AudiusMenuRenderTest : YouTubeWindowRender() {
    private val songs = menuSongs.map { it.copy(id = AUDIUS_PREFIX + it.id) }
    @Test fun render() = songs("menu_audius", UiStyle.GLASS, true, songs, searching = true, player = MusicState(track = songs[1], playing = false, durationMs = songs[1].durationMs))
}
class YouTubeHasNoBarRenderTest : YouTubeWindowRender() {
    @Test fun render() = window("music_bar_youtube", UiStyle.GLASS, MenuState.HIDE) { GameMusicBar(menuOpen = false, player = playing) }
}
class YouTubeFailedRenderTest : YouTubeWindowRender() {
    @Test fun render() = window("youtube_failed", UiStyle.PRISM, MenuState.HIDE) { YouTubePlayerWindow(menuOpen = false, player = playing.copy(loading = false, failed = true)) }
}
class YouTubeSmallRenderTest : YouTubeWindowRender() {
    @Test fun render() {
        MusicSettings.windowBig.save(false)
        window("youtube_small", UiStyle.PRISM, MenuState.HIDE) { YouTubePlayerWindow(menuOpen = false, player = playing) }
    }
}
class VideoMenuRenderTest : YouTubeWindowRender() {
    @Test fun render() = songs("menu_videos", UiStyle.GLASS, true, videos, searching = true, player = playing, watching = true)
}
class GameMenuVideosRenderTest : YouTubeWindowRender() { @Test fun render() = menu("menu_videos_tab", 2, UiStyle.GLASS, night = true) }
class GameMenuVideosPrismRenderTest : YouTubeWindowRender() {
    @Config(qualifiers = "in-w891dp-h411dp-land-420dpi") @Test fun render() = menu("menu_videos_prism", 2, UiStyle.PRISM, dark = false)
}
class MusicWhileWatchingRenderTest : YouTubeWindowRender() {
    @Test fun render() = songs("menu_music_watching", UiStyle.GLASS, true, menuSongs, searching = true, player = playing)
}
class YouTubePlayerMenuRenderTest : YouTubeWindowRender() {
    @Test fun render() = window("youtube_player_menu", UiStyle.GLASS, MenuState.SHOW) { YouTubePlayerWindow(menuOpen = true, player = playing) }
}

abstract class DoctorRender : ScreenRender() {
    protected fun facts(id: String, name: String, kind: ModKind = ModKind.FABRIC, version: String = "1.0") =
        ModFacts("$id.jar", id, name, version, mapOf(kind to ModPart()), mapOf(id to version))
    private fun rule(text: String) = VersionRule(VersionRule.Style.FABRIC, listOf(text))
    protected fun version() = packVersion()
    private val zoom = facts("zoom", "Zoomify")
    private val lib = facts("lib", "Cloth Config API", version = "8.2")
    protected val issues = listOf(
        ModIssue.WrongLoader(facts("jei", "Just Enough Items", ModKind.FORGE)),
        ModIssue.WrongGame(facts("sodium", "Sodium"), "1.20.4", certain = true),
        ModIssue.Missing("fabric-api", rule(">=0.92.0"), listOf(zoom, lib, facts("a", "Mod Menu"), facts("b", "Lithium"), facts("c", "Iris"))),
        ModIssue.WrongDependency(zoom, lib, "lib", "8.2", rule(">=11 <12-")),
        ModIssue.Duplicate(lib, listOf(facts("lib-old", "Cloth Config API"))),
        ModIssue.OldLoader(listOf(zoom), ">=0.18"),
        ModIssue.WrongGame(facts("old", "Old Minimap", ModKind.OLD_FORGE), "1.7.10", certain = false)
    )
    protected val state get() = ModDoctorState.Checked(version(), GameSetup("1.20.1", ModLoader.FABRIC, "0.16.10"), null, issues)
    protected fun doctor(name: String, style: UiStyle, dark: Boolean = true, content: @Composable () -> Unit) {
        if (style == UiStyle.GLASS) return home(name, dark, GlassMode.FULL, overlay = content)
        prepare(dark, GlassMode.FULL)
        LauncherSettings.uiStyle.save(style)
        fakeVersions()
        val stack = ScreenBackStackViewModel()
        render(name) { App(BackgroundViewModel(), stack, EventViewModel(), content) }
    }
    protected fun crash(name: String, finding: CrashFinding, fixes: List<CrashFix>, hunt: ModHunt? = null, dark: Boolean = true) {
        prepare(dark, GlassMode.FULL)
        val help = CrashHelp(version(), finding, fixes, 2048, "MobileGlues", hunt, File.createTempFile("crash", ".log"))
        render(name) {
            ZalithLauncherTheme {
                ErrorScreen(crashType = CrashType.GAME_CRASH, canUpload = true) {
                    CrashHelpContent(help, onFix = {}, onHuntNext = {}, onHuntAnswer = {}, onHuntStop = {})
                    Text(text = "JVM exited with code 255.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
class ModCheckRenderTest : DoctorRender() { @Test fun render() = doctor("mod_check", UiStyle.GLASS) { ModCheckDialog(state, {}, {}, {}, {}, {}) } }
class ModCheckPrismRenderTest : DoctorRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi")
    @Test fun render() = doctor("mod_check_prism", UiStyle.PRISM, dark = false) {
        ModCheckDialog(state.copy(issues = issues.drop(5), changes = listOf(ModChange(ModChange.Kind.ADDED, "Fabric API"), ModChange(ModChange.Kind.TURNED_OFF, "Sodium"))), {}, {}, {}, {}, {})
    }
}
class ModCheckFineRenderTest : DoctorRender() { @Test fun render() = doctor("mod_check_fine", UiStyle.GLASS) { ModCheckDialog(state.copy(issues = emptyList()), {}, {}, {}, {}, {}) } }
class BeforeHuntRenderTest : DoctorRender() { @Test fun render() = doctor("mod_hunt", UiStyle.GLASS) { BeforeHuntDialog(ModDoctorState.BeforeHunt(version(), 64), {}, {}) } }
class HuntingRenderTest : DoctorRender() {
    @Test fun render() = doctor("mod_hunting", UiStyle.GLASS) { HuntingDialog(ModHunt("v", List(64) { "$it" }).next().result(false).next(), {}, {}, {}) }
}
class HuntOverRenderTest : DoctorRender() {
    @Test fun render() = doctor("mod_hunt_over", UiStyle.GLASS) { HuntOverDialog(ModDoctorState.HuntOver(ModHunt("v", listOf("a"), outcome = ModHunt.Outcome.FOUND), listOf("Rockets")), {}) }
}
class CrashModRenderTest : DoctorRender() {
    @Test fun render() = crash("crash_mod", CrashFinding(CrashCause.MOD, listOf("Rockets"), listOf("rockets.jar")), listOf(CrashFix.TurnOff(listOf("rockets.jar"), "Rockets"), CrashFix.FindMod))
}
class CrashTurboRenderTest : DoctorRender() {
    @Test fun render() = crash("crash_turbo", CrashFinding(CrashCause.UNKNOWN), listOf(CrashFix.TurboOff, CrashFix.CheckMods, CrashFix.FindMod))
}
class CrashMemoryRenderTest : DoctorRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi")
    @Test fun render() = crash("crash_memory", CrashFinding(CrashCause.OUT_OF_MEMORY), listOf(CrashFix.Memory(3072)), dark = false)
}
class CrashHuntRenderTest : DoctorRender() {
    @Test fun render() = crash("crash_hunt", CrashFinding(CrashCause.MOD), emptyList(), hunt = ModHunt("v", List(64) { "$it" }).next().result(false).next().result(true))
}

private fun packVersion(): Version {
    val path = File(System.getProperty("java.io.tmpdir"), "v")
    val info = VersionInfo(
        minecraftVersion = "1.20.1",
        quickPlay = VersionInfo.QuickPlay(false, false, false),
        loaderInfos = listOf(VersionInfo.LoaderInfo(ModLoader.FABRIC, "0.16.10")),
        type = MinecraftVersion.Type.Release
    )
    return Version("Cozy Pack", path.path, VersionConfig(path), info, true, VersionType.MODLOADERS)
}

class TabDragRenderTest : GameMenuRender() {
    @Test fun render() {
        hold = 0.72f to 0.075f
        dragTo = 0.835f to 0.08f
        menu("glass_tab_drag", 0, UiStyle.GLASS, tapAt = hold)
    }
}
class RailDragRenderTest : ScreenRender() {
    @Test fun render() {
        hold = 0.053f to 0.32f
        dragTo = 0.053f to 0.46f
        settings("glass_rail_drag", true, GlassMode.FULL, NormalNavKey.Settings.Game)
    }
}
class SwitchHoldRenderTest : ScreenRender() {
    @Test fun render() {
        hold = 0.945f to 0.222f
        dragTo = 0.931f to 0.222f
        settings("glass_switch_hold", true, GlassMode.FULL, NormalNavKey.Settings.Game)
    }
}
class BoosterTallRenderTest : ScreenRender() {
    @Config(qualifiers = "w891dp-h1100dp-420dpi") @Test fun render() = settings("booster_tall", true, GlassMode.FULL, NormalNavKey.Settings.Booster)
}
class SpeedTestDoneRenderTest : YouTubeWindowRender() {
    private val report = TestReport(
        listOf(TestResult(BoosterMode.BALANCED, 34, 21), TestResult(BoosterMode.PERFORMANCE, 49, 31), TestResult(BoosterMode.POWER_SAVER, 54, 36)),
        BoosterMode.PERFORMANCE, TestAdvice.GRAPHICS
    )
    @Test fun render() = window("speed_test_done", UiStyle.GLASS, MenuState.HIDE) { Box(Modifier.padding(start = 260.dp, top = 40.dp)) { SpeedTestCard(SpeedTestState.Done(report), {}, {}) } }
}
class SpeedTestRunningRenderTest : YouTubeWindowRender() {
    @Config(qualifiers = "in-w800dp-h360dp-land-420dpi")
    @Test fun render() = window("speed_test_running", UiStyle.PRISM, MenuState.HIDE) { Box(Modifier.padding(start = 230.dp, top = 40.dp)) { SpeedTestCard(SpeedTestState.Running(BoosterMode.PERFORMANCE, 2, 3, 6), {}, {}) } }
}
class WorldBackupsRenderTest : ScreenRender() {
    @Test fun render() = home("world_backups", true, GlassMode.FULL) {
        WorldBackupsDialog(
            listOf("Home" to 12_400_000L, "Skyblock with friends" to 3_100_000L).mapIndexed { index, (name, size) ->
                WorldBackup(File("b$index.zip"), name, java.util.Date(1_798_000_000_000L - index * 90_000_000L), size)
            }, {}, {}, {}
        )
    }
}
