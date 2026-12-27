package tidewise.app

import kotlinx.datetime.LocalDate
import tidewise.core.PlannerState
import tidewise.core.STATE_VERSION
import tidewise.core.Task
import tidewise.core.add
import tidewise.core.encodeState
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileStoreTest {
    private val today = LocalDate(2026, 12, 27)
    private val folder: Path = Files.createTempDirectory("tidewise-test")
    private val one = PlannerState(lastDay = today).add(Task("a", "One", today))
    private val two = one.add(Task("b", "Two", today))
    private val file = folder.resolve("tidewise.json")

    private fun store() = FileStore(folder)
    private fun names() = folder.listDirectoryEntries().map { it.name }

    @Test
    fun startsEmptyThenRemembers() {
        assertEquals(Loaded(PlannerState(lastDay = today)), store().load(today))
        assertTrue(store().save(two))
        assertEquals(Loaded(two), store().load(today))
        assertFalse("tidewise.json.tmp" in names())
    }

    @Test
    fun aDamagedFileIsKeptAndThePreviousCopyOpens() {
        store().apply { save(one); save(two) }
        file.writeText("not a planner")
        val loaded = store().load(today)
        assertEquals(one, loaded.state)
        assertNotNull(loaded.notice)
        val aside = names().single { "damaged" in it }
        assertEquals("not a planner", folder.resolve(aside).readText())
    }

    @Test
    fun aCrashBetweenTheTwoMovesLosesNothing() {
        store().apply { save(one); save(two) }
        file.deleteExisting()
        assertEquals(one, store().load(today).state)
    }

    @Test
    fun aNewerFileIsNeverOverwritten() {
        val newer = "{\"version\": 99}"
        file.writeText(newer)
        val store = store()
        assertFalse(store.load(today).canSave)
        assertFalse(store.save(one))
        assertEquals(newer, file.readText())
    }

    @Test
    fun importKeepsACopyOfWhatWasThere() {
        val backup = folder.resolve("mine.json")
        store().export(two, backup)
        assertEquals(two, store().import(backup, one))
        assertTrue(names().any { "before-import" in it })
        backup.writeText("{}")
        assertNull(store().import(backup, one))
    }

    @Test
    fun usesTheLinuxDataFolder() {
        assertEquals(Path.of("/data/tidewise"), FileStore.defaultFolder(mapOf("XDG_DATA_HOME" to "/data")))
        assertEquals(Path.of("/else"), FileStore.defaultFolder(mapOf("XDG_DATA_HOME" to "/data", "TIDEWISE_DATA" to "/else")))
        assertTrue(FileStore.defaultFolder(emptyMap()).endsWith(Path.of(".local", "share", "tidewise")))
    }

    @Test
    fun aVersionOneFileOpensAndACopyIsKept() {
        val old = encodeState(two).replace("\"version\": $STATE_VERSION", "\"version\": 1")
        file.writeText(old)
        val store = store()
        assertEquals(Loaded(two), store.load(today))
        assertTrue(store.save(two))
        assertTrue("\"version\": $STATE_VERSION" in file.readText())
        assertEquals(old, folder.resolve(names().single { "version-1" in it }).readText())
        store().load(today)
        assertEquals(1, names().count { "version-1" in it })
    }
}
