package com.movtery.zalithlauncher.game.download

import androidx.core.net.toUri
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSearchFilter
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformSortField
import com.movtery.zalithlauncher.game.download.addon.platform.curseforge.models.CurseForgeModLoader
import com.movtery.zalithlauncher.game.download.website.DownloadKind
import com.movtery.zalithlauncher.game.download.website.WebsiteDownload
import com.movtery.zalithlauncher.game.download.website.WebsiteDownloads
import com.movtery.zalithlauncher.game.download.website.WebsiteStep
import com.movtery.zalithlauncher.game.download.website.curseForgeFilesUrl
import com.movtery.zalithlauncher.game.download.website.curseForgeSearchUrl
import com.movtery.zalithlauncher.game.download.website.websiteStep
import com.movtery.zalithlauncher.path.PathManager
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WebsiteDownloadsTest {
    @get:Rule val temp = TemporaryFolder()
    private val downloads get() = File(temp.root, "Download")
    private val game get() = File(temp.root, "game")

    @Before
    fun paths() {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.nativeLibraryDir = temp.root.absolutePath
        PathManager.refreshPaths(app)
    }

    private fun archive(path: String, vararg entries: String) = File(downloads, path).apply {
        parentFile!!.mkdirs()
        ZipOutputStream(outputStream()).use { zip ->
            entries.forEach {
                zip.putNextEntry(ZipEntry(it))
                if (!it.endsWith("/")) zip.write(it.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun find(since: Long = 0L) = runBlocking { WebsiteDownloads.find(since, downloads, File::lastModified) }

    @Test
    fun searchAddress() {
        val url = curseForgeSearchUrl(
            PlatformClasses.MOD,
            PlatformSearchFilter(searchName = " just enough & more ", gameVersion = "1.20.1", modloader = CurseForgeModLoader.FORGE)
        ).toUri()
        assertEquals("www.curseforge.com", url.host)
        assertEquals("/minecraft/search", url.path)
        assertEquals("mc-mods", url.getQueryParameter("class"))
        assertEquals("just enough & more", url.getQueryParameter("search"))
        assertEquals("1.20.1", url.getQueryParameter("version"))
        assertEquals("1", url.getQueryParameter("gameVersionTypeId"))

        val plain = curseForgeSearchUrl(PlatformClasses.SHADERS, PlatformSearchFilter(modloader = CurseForgeModLoader.ANY)).toUri()
        assertEquals("shaders", plain.getQueryParameter("class"))
        listOf("search", "version", "gameVersionTypeId").forEach { assertNull(plain.getQueryParameter(it)) }
    }

    @Test
    fun sortsTheWebsite() {
        fun sort(field: PlatformSortField) =
            curseForgeSearchUrl(PlatformClasses.MOD, PlatformSearchFilter(sortField = field)).toUri().getQueryParameter("sortBy")
        assertEquals("relevancy", sort(PlatformSortField.RELEVANCE))
        assertEquals("total downloads", sort(PlatformSortField.DOWNLOADS))
        assertEquals(PlatformSortField.entries.size, PlatformSortField.entries.map(::sort).toSet().size)
    }

    @Test
    fun filesOfAProject() {
        val files = curseForgeFilesUrl("https://www.curseforge.com/minecraft/mc-mods/jei?x=1", "1.20.1", CurseForgeModLoader.FORGE)!!.toUri()
        assertEquals("/minecraft/mc-mods/jei/files/all", files.path)
        assertEquals("1.20.1", files.getQueryParameter("version"))
        assertEquals("1", files.getQueryParameter("gameVersionTypeId"))
        //shaders have no loader
        assertNull(curseForgeFilesUrl("https://www.curseforge.com/minecraft/shaders/bsl/gallery", "1.20.1", CurseForgeModLoader.FORGE)!!.toUri().getQueryParameter("gameVersionTypeId"))
        listOf(
            "https://www.curseforge.com/minecraft/search?class=mc-mods",
            "https://www.curseforge.com/minecraft/mc-mods/jei/files/all?page=1",
            "https://www.curseforge.com/members/mezz/projects",
            "https://example.org/minecraft/mc-mods/jei", "", "about:blank"
        ).forEach { assertNull(it, curseForgeFilesUrl(it, "1.20.1", null)) }
        assertNull(curseForgeFilesUrl("https://www.curseforge.com/minecraft/mc-mods/jei", " ", null))
    }

    @Test
    fun stepsOnTheWebsite() {
        fun check(step: WebsiteStep, vararg urls: String) = urls.forEach { assertEquals(it, step, websiteStep(it)) }
        check(
            WebsiteStep.STAY,
            "https://www.curseforge.com/minecraft/search?class=mc-mods&search=download",
            "https://www.curseforge.com/minecraft/mc-mods/jei", "https://www.curseforge.com/minecraft/mc-mods/jei/files/9885462",
            "https://www.curseforge.com/minecraft/mc-mods/download", "https://www.curseforge.com/download/app",
            "https://support.curseforge.com/en/support/home", "https://curseforge.com/"
        )
        check(
            WebsiteStep.DOWNLOAD,
            "https://www.curseforge.com/minecraft/mc-mods/jei/download/9885462",
            "https://www.curseforge.com/api/v1/mods/238222/files/9885462/download",
            "https://edge.forgecdn.net/files/1/2/a.jar", "https://mediafilez.forgecdn.net/files/1/2/a.jar"
        )
        check(WebsiteStep.OTHER_APP, "curseforge://install?addonId=238222&fileId=9885462")
        check(
            WebsiteStep.OUTSIDE,
            "https://discord.gg/curseforge", "http://www.curseforge.com/", "https://notcurseforge.com/",
            "https://curseforge.com.example.org/", "intent://scan/#Intent;scheme=zxing;end", "javascript:alert(1)", "about:blank"
        )
    }

    @Test
    fun recognizesFiles() {
        archive("jei.jar", "META-INF/mods.toml", "mezz/jei/Jei.class")
        archive("both.jar", "fabric.mod.json", "META-INF/neoforge.mods.toml")
        archive("coremod.jar", "some/Tweaker.class")
        archive("old mod.zip", "mcmod.info", "a/B.class")
        archive("assets.jar", "META-INF/MANIFEST.MF")
        archive("faithful.zip", "pack.mcmeta", "assets/minecraft/textures/block/dirt.png")
        archive("folder.zip", "Pack/", "Pack/pack.mcmeta", "Pack/assets/minecraft/lang/en_us.json")
        archive("data.zip", "pack.mcmeta", "data/minecraft/recipe/a.json")
        archive("bsl.zip", "shaders/shaders.properties")
        archive("world.zip", "My World/", "My World/level.dat", "My World/region/", "My World/region/r.0.0.mca")
        archive("pack.zip", "manifest.json", "modlist.html", "overrides/config/a.toml", "overrides/shaderpacks/b.txt")
        archive("Some Browser/inner.jar", "quilt.mod.json")
        archive("a/b/too deep.jar", "quilt.mod.json")
        File(downloads, "half.jar").writeText("PK half a file")
        File(downloads, "photo.png").writeText("x")

        val found = find().associateBy { it.name }
        assertEquals(
            mapOf(
                "jei.jar" to DownloadKind.MOD, "both.jar" to DownloadKind.MOD, "coremod.jar" to DownloadKind.MOD,
                "old mod.zip" to DownloadKind.MOD, "assets.jar" to DownloadKind.UNKNOWN,
                "faithful.zip" to DownloadKind.RESOURCE_PACK, "folder.zip" to DownloadKind.RESOURCE_PACK,
                "data.zip" to DownloadKind.UNKNOWN, "bsl.zip" to DownloadKind.SHADERS, "world.zip" to DownloadKind.WORLD,
                "pack.zip" to DownloadKind.MODPACK, "inner.jar" to DownloadKind.MOD
            ),
            found.mapValues { it.value.kind }
        )
        assertEquals(setOf(ModLoader.FABRIC, ModLoader.NEOFORGE), found.getValue("both.jar").loaders)
        assertTrue(found.getValue("coremod.jar").loaders.isEmpty())
    }

    @Test
    fun onlyNewFiles() {
        val now = System.currentTimeMillis()
        archive("old.jar", "fabric.mod.json").setLastModified(now - 60_000)
        archive("new.jar", "fabric.mod.json").setLastModified(now)
        archive("newer.jar", "fabric.mod.json").setLastModified(now + 5_000)
        assertEquals(listOf("newer.jar", "new.jar"), find(now - 10_000).map { it.name })
        assertTrue(runBlocking { WebsiteDownloads.find(0L, File(temp.root, "missing")) }.isEmpty())
    }

    @Test
    fun loadersOfTheInstance() {
        fun mod(vararg loaders: ModLoader) = WebsiteDownload(File("a.jar"), "a.jar", DownloadKind.MOD, loaders.toSet())
        assertTrue(mod(ModLoader.FABRIC).fits(listOf(ModLoader.FABRIC, ModLoader.FABRIC_API)))
        assertTrue(mod(ModLoader.FABRIC).fits(listOf(ModLoader.QUILT)))
        assertTrue(mod(ModLoader.FORGE).fits(listOf(ModLoader.NEOFORGE)))
        assertTrue(mod().fits(listOf(ModLoader.FORGE)))
        assertFalse(mod(ModLoader.FABRIC).fits(listOf(ModLoader.FORGE, ModLoader.OPTIFINE)))
        assertFalse(mod(ModLoader.NEOFORGE).fits(listOf(ModLoader.FORGE)))
        assertFalse(mod().fits(emptyList()))
        assertTrue(WebsiteDownload(File("a.zip"), "a.zip", DownloadKind.SHADERS).fits(emptyList()))
    }

    @Test
    fun addsEverythingToItsPlace() = runBlocking {
        archive("jei.jar", "META-INF/mods.toml")
        archive("faithful.zip", "pack.mcmeta", "assets/a.png")
        archive("bsl.zip", "shaders/a.fsh")
        archive("world.zip", "My World/", "My World/level.dat", "My World/region/", "My World/region/r.0.0.mca")
        archive("pack.zip", "manifest.json", "modlist.html")
        //a world of the same name that must not be touched
        File(game, "saves/world").mkdirs()
        File(game, "saves/world/level.dat").writeText("precious")

        val failed = WebsiteDownloads.add(find(), game)
        assertEquals(listOf("pack.zip"), failed.map { it.name })
        assertTrue(File(game, "mods/jei.jar").isFile)
        assertTrue(File(game, "resourcepacks/faithful.zip").isFile)
        assertTrue(File(game, "shaderpacks/bsl.zip").isFile)
        assertEquals("precious", File(game, "saves/world/level.dat").readText())
        assertEquals("My World/level.dat", File(game, "saves/world (2)/level.dat").readText())
        assertTrue(File(game, "saves/world (2)/region/r.0.0.mca").isFile)
        assertEquals(setOf("world", "world (2)"), File(game, "saves").list()!!.toSet())
        assertTrue(File(downloads, "world.zip").isFile)
    }

    @Test
    fun pickedFiles() = runBlocking {
        val file = archive("jei.jar", "META-INF/mods.toml")
        val text = File(downloads, "note.txt").apply { writeText("hello") }
        val opened = WebsiteDownloads.open(RuntimeEnvironment.getApplication(), listOf(file.toUri(), text.toUri()))
        assertEquals(listOf(DownloadKind.MOD, DownloadKind.UNKNOWN), opened.map { it.kind })
        assertTrue(WebsiteDownloads.add(opened.take(1), game).isEmpty())
        assertTrue(File(game, "mods/jei.jar").isFile)
        assertFalse(opened[0].file.exists())
    }
}
