package com.movtery.zalithlauncher.game.modcheck

import android.app.Application
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.ShadowMMKV
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [ShadowMMKV::class])
class ModCheckTest {
    @get:Rule val temp = TemporaryFolder()

    private fun jar(vararg files: Pair<String, Any>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(if (content is ByteArray) content else content.toString().toByteArray())
            }
        }
    }.toByteArray()

    private fun mod(name: String, vararg files: Pair<String, Any>): ModFacts =
        checkNotNull(ModFactsReader.read(File(temp.root, name).apply { writeBytes(jar(*files)) }))

    private fun fabric(id: String, version: String = "1.0.0", depends: String = "", more: String = "") =
        """{"schemaVersion":1,"id":"$id","version":"$version","name":"${id.uppercase()}","depends":{$depends}$more}"""

    private fun rule(text: String) = VersionRule(VersionRule.Style.FABRIC, listOf(text))
    private fun range(text: String) = VersionRule(VersionRule.Style.MAVEN, listOf(text))

    @Test
    fun rulesOfFabric() {
        for ((text, version, allowed) in listOf(
            Triple("*", "1.20.1", true), Triple(">=1.20", "1.20.1", true), Triple(">=1.20 <1.21", "1.21", false), Triple(">= 1.20", "1.19.4", false),
            Triple("~1.20.1", "1.20.4", true), Triple("~1.20.1", "1.21", false), Triple("~1.20", "1.20.6", true), Triple("^1.2.3", "1.9", true),
            Triple("^1.2.3", "2.0", false), Triple("1.20.x", "1.20.4", true), Triple("1.20.x", "1.21.1", false), Triple("1.20.1", "1.20.1", true),
            Triple("1.20.1", "1.20.2", false), Triple(">=1.20-", "1.20-rc.1", true), Triple("<1.21-", "1.21-rc.1", false), Triple(">=0.90.0", "0.92.2+1.20.1", true)
        )) assertEquals("$version for $text", allowed, rule(text).allows(version))
        assertNull("a snapshot", rule(">=1.20").allows("23w31a"))
        assertNull("two versions in one", rule(">=5").allows("1.20.1-5.0"))
        assertEquals(true, VersionRule(VersionRule.Style.FABRIC, listOf("1.20.1", "1.20.4")).allows("1.20.4"))
        assertEquals("26 is after 1.21", true, rule(">=1.21").allows("26.1"))
    }

    @Test
    fun rangesOfForge() {
        for ((text, version, allowed) in listOf(
            Triple("[1.20.1]", "1.20.1", true), Triple("[1.20.1]", "1.20.2", false), Triple("[1.20,1.21)", "1.20.6", true), Triple("[1.20,1.21)", "1.21", false),
            Triple("(,1.12.2]", "1.12.2", true), Triple("[1.18,1.19),[1.20,)", "1.19.2", false), Triple("[1.18,1.19),[1.20,)", "1.20.1", true), Triple("", "1.0", true)
        )) assertEquals("$version for $text", allowed, range(text).allows(version))
        val old = VersionRule(VersionRule.Style.FAMILY, listOf("1.12"))
        assertEquals(true, old.allows("1.12.2"))
        assertEquals(false, old.allows("1.7.10"))
    }

    private val setup = GameSetup("1.20.1", ModLoader.FABRIC, "0.15.0")

    @Test
    fun everythingFits() {
        val api = mod("api.jar",
            "fabric.mod.json" to fabric("fabric-api", "0.92.0+1.20.1", more = ""","provides":["fabric"],"jars":[{"file":"META-INF/jars/part.jar"}]"""),
            "META-INF/jars/part.jar" to jar("fabric.mod.json" to fabric("fabric-events-v1", "1.2.0"))
        )
        val user = mod("user.jar", "fabric.mod.json" to fabric("user", depends = """"minecraft":"1.20.x","fabricloader":">=0.14","java":">=17","fabric":"*","fabric-events-v1":">=1.0""""))
        assertEquals(emptyList<ModIssue>(), ModCheck.check(setup, listOf(api, user)))
    }

    @Test
    fun findsWhatIsWrong() {
        val wrongGame = mod("a.jar", "fabric.mod.json" to fabric("a", depends = """"minecraft":["1.19.2","1.19.4"],"missing-too":"*""""))
        val wrongLoader = mod("b.jar", "META-INF/mods.toml" to "[[mods]]\nmodId=\"b\"\nversion=\"1\"\ndisplayName=\"Bee\"\n")
        val missing = mod("c.jar", "fabric.mod.json" to fabric("c", depends = """"fabric-api":"*","fabricloader":">=0.16""""))
        val missingToo = mod("d.jar", "fabric.mod.json" to fabric("d", depends = """"fabric-api":">=0.90""""))
        val old = mod("lib-1.jar", "fabric.mod.json" to fabric("lib", "1.0.0"))
        val new = mod("lib-2.jar", "fabric.mod.json" to fabric("lib", "2.0.0"))
        val picky = mod("e.jar", "fabric.mod.json" to fabric("e", depends = """"lib":">=3"""", more = ""","breaks":{"d":"*"}"""))
        val issues = ModCheck.check(setup, listOf(wrongGame, wrongLoader, missing, missingToo, old, new, picky))
        assertEquals("1.19.2 / 1.19.4", issues.filterIsInstance<ModIssue.WrongGame>().single().wants)
        assertEquals("Bee", issues.filterIsInstance<ModIssue.WrongLoader>().single().mod.name)
        with(issues.filterIsInstance<ModIssue.Missing>().single()) {
            assertEquals("fabric-api", id)
            assertEquals(listOf("c", "d"), mods.map { it.id })
            assertEquals(">=0.90", wants.toString())
        }
        assertEquals(">=0.16", issues.filterIsInstance<ModIssue.OldLoader>().single().wants)
        with(issues.filterIsInstance<ModIssue.Duplicate>().single()) {
            assertEquals("lib-2.jar", keep.fileName)
            assertEquals(listOf("lib-1.jar"), files)
        }
        assertEquals("E" to "LIB", issues.filterIsInstance<ModIssue.WrongDependency>().single().let { it.mod.name to it.other.name })
        assertEquals("d", issues.filterIsInstance<ModIssue.Conflict>().single().other.id)
        assertEquals(7, issues.size)
        assertEquals("nothing is known about this loader", emptyList<ModIssue>(), ModCheck.check(GameSetup("1.20.1", ModLoader.LITE_LOADER, null), listOf(wrongGame)))
    }

    private val toml = """
        modLoader="javafml"
        loaderVersion="[47,)"
        [[mods]]
        modId="big"
        version="${'$'}{file.jarVersion}"
        displayName="Big Mod"
        [[dependencies.big]]
        modId="forge"
        mandatory=true
        versionRange="[47.1,)"
        side="BOTH"
        [[dependencies.big]]
        modId="minecraft"
        mandatory=true
        versionRange="[1.20.1,1.21)"
        side="BOTH"
        [[dependencies.big]]
        modId="geckolib"
        mandatory=true
        versionRange="[4.2,)"
        side="BOTH"
        [[dependencies.big]]
        modId="jei"
        mandatory=false
        versionRange="[15,)"
        side="BOTH"
        [[dependencies.big]]
        modId="servermod"
        mandatory=true
        versionRange="*"
        side="SERVER"
    """.trimIndent()

    @Test
    fun forge() {
        val big = mod("big.jar", "META-INF/mods.toml" to toml, "META-INF/MANIFEST.MF" to "Manifest-Version: 1.0\nImplementation-Version: 3.1\n")
        assertEquals("3.1", big.version)
        val issues = ModCheck.check(GameSetup("1.20.1", ModLoader.FORGE, "47.2.0"), listOf(big))
        assertEquals("geckolib", (issues.single() as ModIssue.Missing).id)
        assertEquals("[47.1,)", (ModCheck.check(GameSetup("1.20.1", ModLoader.FORGE, "47.0.1"), listOf(big)).first { it is ModIssue.OldLoader } as ModIssue.OldLoader).wants)
        assertTrue(ModCheck.check(GameSetup("1.21.1", ModLoader.FORGE, "52.0.1"), listOf(big)).single() is ModIssue.WrongGame)
        assertTrue("reads the file of its own", ModCheck.check(GameSetup("1.21.1", ModLoader.NEOFORGE, "21.1.1"), listOf(big)).single() is ModIssue.WrongLoader)
        assertTrue("NeoForge began as Forge", ModCheck.check(GameSetup("1.20.1", ModLoader.NEOFORGE, "47.1.100"), listOf(big)).none { it is ModIssue.WrongLoader })
        //old and new Forge read different files
        val wrong = ModCheck.check(GameSetup("1.12.2", ModLoader.FORGE, "14.23.5.2860"), listOf(big)).single() as ModIssue.WrongGame
        assertEquals("[1.20.1,1.21)", wrong.wants)
    }

    @Test
    fun oldForge() {
        val setup = GameSetup("1.12.2", ModLoader.FORGE, "14.23.5.2860")
        val good = mod("good.jar", "mcmod.info" to """[{"modid":"good","name":"Good","version":"1.0","mcversion":"1.12","requiredMods":["whatever"]}]""")
        val old = mod("old.jar", "mcmod.info" to """{"modListVersion":2,"modList":[{"modid":"old","name":"Old","version":"${'$'}{version}","mcversion":"1.7.10"}]}""")
        val broken = mod("broken.jar", "mcmod.info" to "[{ this is not json")
        val fabric = mod("fabric.jar", "fabric.mod.json" to fabric("fab"))
        val issues = ModCheck.check(setup, listOf(good, old, broken, fabric))
        assertEquals(2, issues.size)
        assertTrue(issues[0] is ModIssue.WrongLoader)
        assertFalse("what these files say is often wrong", (issues[1] as ModIssue.WrongGame).certain)
        assertTrue("a bridge may need it", issues.none { it.certain })
        assertNull(old.version)
        val copy = mod("addon.jar", "mcmod.info" to """[{"modid":"good","name":"Good","version":"1.0"}]""")
        val newer = mod("good2.jar", "mcmod.info" to """[{"modid":"good","name":"Good","version":"1.1"}]""")
        assertFalse(ModCheck.check(setup, listOf(good, copy)).single().certain)
        assertEquals(listOf("good.jar"), ModCheck.check(setup, listOf(good, newer)).single { it.certain }.files)
        assertNull("a file without any information", ModFactsReader.read(File(temp.root, "plain.jar").apply { writeBytes(jar("a/B.class" to "x")) }))
        assertNull(ModFactsReader.read(File(temp.root, "nozip.jar").apply { writeText("not a zip") }))
    }

    @Test
    fun bridgesRunModsOfOthers() {
        val connector = mod("connector.jar", "META-INF/mods.toml" to "[[mods]]\nmodId=\"connector\"\nversion=\"1\"\ndisplayName=\"C\"\n")
        val fabric = mod("f.jar", "fabric.mod.json" to fabric("f"))
        val setup = GameSetup("1.20.1", ModLoader.FORGE, "47.2.0")
        assertEquals(1, ModCheck.check(setup, listOf(fabric)).size)
        assertTrue(ModCheck.check(setup, listOf(connector, fabric)).isEmpty())
    }

    @Test
    fun remembersFiles() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.nativeLibraryDir = temp.newFolder("lib").absolutePath
        PathManager.refreshPaths(app)
        val mods = temp.newFolder("mods")
        File(mods, "a.jar").writeBytes(jar("fabric.mod.json" to fabric("a")))
        File(mods, "off.jar.disabled").writeBytes(jar("fabric.mod.json" to fabric("off")))
        assertEquals(listOf("a"), ModCheck.read(mods)!!.map { it.id })
        assertEquals(listOf("a"), ModCheck.read(mods)!!.map { it.id })
        File(mods, "a.jar").writeBytes(jar("fabric.mod.json" to fabric("changed")))
        assertNull("no time for the changed one", ModCheck.read(mods, -1))
        assertEquals(listOf("changed"), ModCheck.read(mods)!!.map { it.id })
        assertEquals("known by now", listOf("changed"), ModCheck.read(mods, -1)!!.map { it.id })
    }

    /** Asks the real Modrinth, only while this is being worked on */
    @Test
    fun repairsWithModrinth() = runBlocking {
        val samples = File("/tmp/modrinth")
        assumeTrue(samples.isDirectory)
        val app = RuntimeEnvironment.getApplication()
        app.applicationInfo.nativeLibraryDir = temp.newFolder("lib").absolutePath
        PathManager.refreshPaths(app)
        val mods = temp.newFolder("mods")
        samples.listFiles().orEmpty().forEach { it.copyTo(File(mods, it.name)) }
        var issues = ModCheck.check(setup.copy(loaderVersion = "0.16.10"), ModCheck.read(mods)!!)
        println("BEFORE " + issues.joinToString("\n") { it.toString().take(200) })
        val fixer = ModFixer(setup, mods)
        repeat(3) {
            issues.forEach { println("FIX ${it.key}: ${fixer.fix(it)}") }
            issues = ModCheck.check(setup.copy(loaderVersion = "0.16.10"), ModCheck.read(mods)!!)
        }
        println("AFTER " + issues.joinToString("\n") { it.toString().take(300) })
        println(mods.list().orEmpty().sorted().joinToString("\n"))
    }
}
