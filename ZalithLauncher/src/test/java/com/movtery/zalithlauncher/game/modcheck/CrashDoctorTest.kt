package com.movtery.zalithlauncher.game.modcheck

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class CrashDoctorTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var mods: List<File>

    @Before
    fun setUp() {
        fun jar(name: String, vararg files: Pair<String, String>) = temp.newFile(name).apply {
            ZipOutputStream(outputStream()).use { zip -> files.forEach { (file, text) -> zip.putNextEntry(ZipEntry(file)); zip.write(text.toByteArray()) } }
        }
        mods = listOf(
            jar("rockets.jar", "mcmod.info" to """[{"modid":"rockets","name":"Rockets","version":"1"}]""", "org/rockets/Engine.class" to ""),
            jar("lights.jar", "fabric.mod.json" to """{"id":"lights","version":"1","name":"Lights"}""", "lights.mixins.json" to "{}"),
        )
    }

    private fun read(log: String, report: String? = null) = CrashDoctor.diagnose(log.trimIndent(), report?.trimIndent(), mods)

    @Test
    fun missingMods() {
        with(read("""
            net.fabricmc.loader.impl.FormattedException: Some of your mods are incompatible with the game or each other!
            A potential solution has been determined, this may resolve your problem:
            	 - Install fabric-api, any version.
            More details:
            	 - Mod 'Mod Menu' (modmenu) 7.2.2 requires any version of fabric-api, which is missing!
            	 - Mod 'Zoom' (zoom) 5 requires version 0.90 or later of fabric-api, which is missing!
        """)) {
            assertEquals(CrashCause.MISSING_MOD, cause)
            assertEquals(listOf("fabric-api", "modmenu, zoom"), details)
            assertEquals(listOf("modmenu" to "fabric-api", "zoom" to "fabric-api"), missing)
        }
        with(read("""
            [main/ERROR] [net.minecraftforge.fml.loading.ModSorter/LOADING]: Missing or unsupported mandatory dependencies:
            	Mod ID: 'geckolib', Requested by: 'mobs', Expected range: '[4.2,)', Actual version: '[MISSING]'
        """)) { assertEquals(listOf("mobs" to "geckolib"), missing) }
        with(read("""
            [Client thread/ERROR] [FML]: Fatal errors were detected
            net.minecraftforge.fml.common.MissingModsException: Mod jeid (JustEnoughIDs) requires [mixinbooter@[7.0,), corelib]
            	at net.minecraftforge.fml.common.Loader.sortModList(Loader.java:265)
        """)) { assertEquals(listOf("jeid" to "mixinbooter", "jeid" to "corelib"), missing) }
    }

    @Test
    fun wrongVersions() {
        with(read("	 - Mod 'Sodium' (sodium) 0.5.3 requires version 1.20.1 of 'Minecraft' (minecraft), but only the wrong version is present: 1.20.4!")) {
            assertEquals(CrashCause.WRONG_MOD_VERSION, cause)
            assertEquals(listOf("Sodium", "Minecraft", "version 1.20.1", "1.20.4"), details)
        }
        assertEquals(
            listOf("mobs", "geckolib", "[4.2,)", "3.1"),
            read("	Mod ID: 'geckolib', Requested by: 'mobs', Expected range: '[4.2,)', Actual version: '3.1'").details
        )
        assertEquals(listOf("21", "17"), read("""
            Error: LinkageError occurred while loading main class net.minecraft.client.main.Main
            	java.lang.UnsupportedClassVersionError: net/minecraft/client/main/Main has been compiled by a more recent version of the Java Runtime (class file version 65.0), this version of the Java Runtime only recognizes class file versions up to 61.0
        """).also { assertEquals(CrashCause.WRONG_JAVA, it.cause) }.details)
    }

    @Test
    fun thePhone() {
        assertEquals(CrashCause.OUT_OF_MEMORY, read("java.lang.OutOfMemoryError: Java heap space\n	at org.rockets.Engine.run(Engine.java:5)").cause)
        assertEquals(CrashCause.TOO_MUCH_MEMORY, read("Error occurred during initialization of VM\nCould not reserve enough space for 8388608KB object heap").cause)
        assertEquals(CrashCause.NO_SPACE, read("java.io.IOException: No space left on device").cause)
        assertEquals(listOf("UseMagicGC"), read("Unrecognized VM option 'UseMagicGC'\nError: Could not create the Java Virtual Machine.").details)
        assertEquals(listOf("libmobileglues.so"), read("# Problematic frame:\n# C  [libmobileglues.so+0x1a2b3c]").also { assertEquals(CrashCause.RENDERER, it.cause) }.details)
    }

    private val report = """
        ---- Minecraft Crash Report ----
        Description: Ticking player

        java.lang.NullPointerException: Ticking player
        	at net.minecraft.entity.Entity.func_70071_h_(Entity.java:460)
        	at org.rockets.Engine.run(Engine.java:77)
        	at net.minecraft.server.MinecraftServer.run(MinecraftServer.java:486)

        -- System Details --
        	Suspected Mods: NONE
    """

    @Test
    fun theModThatWasRunning() {
        with(read("[main/INFO]: hello", report)) {
            assertEquals(CrashCause.MOD, cause)
            assertEquals(listOf("Rockets"), details)
            assertEquals(listOf("rockets.jar"), files)
        }
        assertEquals("without a report", listOf("Rockets"), read("""
            [main/INFO]: hello
            Exception in thread "main" java.lang.RuntimeException: no
            	at org.lwjgl.Something.x(Something.java:1)
            Caused by: java.lang.IllegalStateException
            	at org.rockets.Engine.<init>(Engine.java:3)
            	... 12 more
            [main/INFO]: bye
        """).details)
        assertEquals("changed a method of the game", listOf("Lights"), read("", report.replace("org.rockets.Engine.run(Engine.java:77)", "net.minecraft.class_310.handler${'$'}zzb000${'$'}lights${'$'}render(class_310.java:9000)")).details)
        assertEquals(listOf("Lights"), read("org.spongepowered.asm.mixin.transformer.throwables.MixinTransformerError: An unexpected critical error was encountered\nCaused by: org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException: Critical injection failure: @Inject annotation on x could not find any targets matching 'y' in z. [PREPARE Applicator Phase -> lights.mixins.json:RenderMixin -> Apply Injections]").details)
        assertEquals("nobody to blame", CrashCause.WORLD, read("", report.replace("org.rockets.Engine", "net.minecraft.Other")).cause)
        assertEquals(CrashCause.UNKNOWN, read("all is well").cause)
    }

    @Test
    fun onlyClosed() {
        val quit = "[Client thread/INFO]: Stopping!\n[Client thread/INFO]: SoundSystem shutting down...\n# SIGSEGV"
        assertEquals(CrashCause.CLOSED, read(quit).cause)
        assertEquals(CrashCause.MOD, read(quit, report).cause)
        assertEquals("too long ago", CrashCause.UNKNOWN, read("java.lang.Error\n\tat org.rockets.Engine.run(Engine.java:77)\n" + "line\n".repeat(400)).cause)
        assertEquals(listOf("8", "17"), read("Java Runtime: Internal-17\njava.lang.ClassCastException: class jdk.internal.loader.ClassLoaders cannot be cast to class java.net.URLClassLoader").details)
        assertEquals(listOf("zone/rong/mixinbooter/ILateMixinLoader.class"), CrashDoctor.lostClasses("java.lang.NoClassDefFoundError: zone/rong/mixinbooter/ILateMixinLoader"))
    }

    @Test
    fun brokenDownload() {
        val broken = temp.newFile("half.jar").apply { writeText("PK half of it") }
        mods = mods + broken
        with(read("java.util.zip.ZipException: zip END header not found\n	at java.util.zip.ZipFile.open\nCould not read mods/half.jar")) {
            assertEquals(CrashCause.BROKEN_FILE, cause)
            assertEquals(listOf("half.jar"), files)
        }
        broken.delete()
        mods = mods - broken
        assertTrue("some library, and the game went on", read("ZipException: x\n nothing else").cause == CrashCause.UNKNOWN)
    }
}
