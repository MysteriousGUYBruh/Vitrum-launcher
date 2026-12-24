package com.movtery.zalithlauncher.game.version.saves

import java.io.File
import java.io.IOException
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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
class WorldBackupTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var saves: File
    private lateinit var world: File
    private val region = ByteArray(300_000) { (it * 31 % 251).toByte() }

    @Before
    fun setUp() {
        saves = temp.newFolder("saves")
        world = File(saves, "My World_2")
        File(world, "region").mkdirs()
        File(world, "level.dat").writeText("old")
        File(world, "region/r.0.0.mca").writeBytes(region)
        File(world, "session.lock").writeText("x")
    }

    @Test
    fun thereAndBack() = runBlocking {
        val backup = WorldBackups.create(world, Date(1_700_000_000_000L))
        assertEquals(File(temp.root, "backups"), backup.file.parentFile)
        assertTrue(backup.file.name, backup.file.name.endsWith("_My World_2.zip"))
        assertEquals(setOf("My World_2/level.dat", "My World_2/region/r.0.0.mca"), ZipFile(backup.file).use { zip -> zip.entries().asSequence().map { it.name }.toSet() })
        File(world, "level.dat").writeText("new")
        File(world, "region/r.0.0.mca").delete()
        File(world, "extra.txt").writeText("x")

        val listed = WorldBackups.list(saves).single()
        assertEquals("My World_2", listed.world)
        assertEquals(world, WorldBackups.restore(listed, saves))
        assertEquals("old", File(world, "level.dat").readText())
        assertArrayEquals(region, File(world, "region/r.0.0.mca").readBytes())
        assertFalse(File(world, "extra.txt").exists())

        //what was there before is a backup now
        val all = WorldBackups.list(saves)
        assertEquals(2, all.size)
        WorldBackups.restore(all.first(), saves)
        assertEquals("new", File(world, "level.dat").readText())
        assertEquals("nothing is left behind", emptyList<String>(), File(temp.root, "backups").list().orEmpty().filter { !it.endsWith(".zip") })
    }

    @Test
    fun aDeletedWorldComesBack() = runBlocking {
        val backup = WorldBackups.create(world)
        world.deleteRecursively()
        WorldBackups.restore(backup, saves)
        assertEquals("old", File(world, "level.dat").readText())
    }

    private fun zip(vararg files: Pair<String, String>): WorldBackup {
        val file = File(temp.root, "backups").apply { mkdirs() }.resolve("2026-01-01_10-00-00_Evil.zip")
        ZipOutputStream(file.outputStream()).use { zip -> files.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()) } }
        return WorldBackup(file, "Evil", Date(), file.length())
    }

    @Test
    fun badFilesChangeNothing() {
        assertThrows(IOException::class.java) { runBlocking { WorldBackups.restore(zip("readme.txt" to "hi"), saves) } }
        assertThrows(IOException::class.java) { runBlocking { WorldBackups.restore(zip("My World_2/level.dat" to "x", "My World_2/../../../out.txt" to "x"), saves) } }
        assertFalse(File(temp.root.parentFile, "out.txt").exists())
        assertThrows(IOException::class.java) { runBlocking { WorldBackups.create(File(saves, "none")) } }
        assertEquals("old", File(world, "level.dat").readText())
        assertTrue(File(world, "session.lock").exists())
    }
}
