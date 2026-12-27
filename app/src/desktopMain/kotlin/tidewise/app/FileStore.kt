package tidewise.app

import kotlinx.datetime.LocalDate
import tidewise.core.Decoded
import tidewise.core.PlannerState
import tidewise.core.STATE_VERSION
import tidewise.core.decodeState
import tidewise.core.encodeState
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.io.path.exists
import kotlin.io.path.readText

data class Loaded(val state: PlannerState, val notice: String? = null, val canSave: Boolean = true)

class FileStore(val folder: Path) {
    private val file = folder.resolve("tidewise.json")
    private val previous = folder.resolve("tidewise.previous.json")
    private var canSave = true
    private var saved: PlannerState? = null
    private var lock: FileLock? = null

    /** False when another window already uses this folder. */
    fun claim(): Boolean {
        Files.createDirectories(folder)
        lock = FileChannel.open(folder.resolve("tidewise.lock"), CREATE, WRITE).tryLock()
        return lock != null
    }

    @Synchronized
    fun load(today: LocalDate): Loaded {
        val result = try {
            read(today)
        } catch (error: IOException) {
            Loaded(PlannerState(lastDay = today), "Your planner could not be opened, so nothing will be saved: ${error.message}", canSave = false)
        }
        canSave = result.canSave
        return result
    }

    private fun read(today: LocalDate): Loaded {
        val fresh = PlannerState(lastDay = today)
        var damaged = false
        for (source in listOf(file, previous)) {
            if (!source.exists()) continue
            when (val found = decodeState(source.readText())) {
                is Decoded.Ok -> {
                    val older = found.version < STATE_VERSION
                    if (older) Files.copy(source, unusedName("version-${found.version}"))
                    saved = found.state.takeIf { source == file && !older }
                    return Loaded(found.state, "Your planner file was damaged. It was set aside and the previous copy is open.".takeIf { damaged })
                }
                Decoded.Newer -> return Loaded(fresh, "This planner was saved by a newer Tidewise. Update the app to open it. Nothing will be saved here.", canSave = false)
                Decoded.Damaged -> {
                    damaged = true
                    Files.move(source, unusedName("damaged"))
                }
            }
        }
        return Loaded(fresh, "Your planner file was damaged and could not be read. It was kept in $folder.".takeIf { damaged })
    }

    /** Returns false when the planner could not be saved. */
    @Synchronized
    fun save(state: PlannerState): Boolean {
        if (!canSave) return false
        if (state == saved) return true
        return try {
            val temporary = folder.resolve("tidewise.json.tmp")
            writeFully(temporary, encodeState(state))
            if (file.exists()) Files.move(file, previous, REPLACE_EXISTING)
            Files.move(temporary, file, ATOMIC_MOVE)
            saved = state
            true
        } catch (_: IOException) {
            false
        }
    }

    fun export(state: PlannerState, target: Path) = writeFully(target, encodeState(state))

    /** Reads a backup, keeping a copy of [current] first. Returns null when the file is not usable. */
    fun import(source: Path, current: PlannerState): PlannerState? {
        val found = decodeState(source.readText()) as? Decoded.Ok ?: return null
        writeFully(unusedName("before-import"), encodeState(current))
        return found.state
    }

    private fun writeFully(target: Path, text: String) {
        FileChannel.open(target, CREATE, WRITE, TRUNCATE_EXISTING).use { channel ->
            val bytes = java.nio.ByteBuffer.wrap(text.encodeToByteArray())
            while (bytes.hasRemaining()) channel.write(bytes)
            channel.force(true)
        }
    }

    private fun unusedName(label: String): Path {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        return generateSequence(1) { it + 1 }
            .map { folder.resolve(if (it == 1) "tidewise.$label-$stamp.json" else "tidewise.$label-$stamp-$it.json") }
            .first { !it.exists() }
    }

    companion object {
        fun defaultFolder(environment: Map<String, String> = System.getenv()): Path {
            environment["TIDEWISE_DATA"]?.takeIf { it.isNotBlank() }?.let { return Path.of(it) }
            val base = environment["XDG_DATA_HOME"]?.takeIf { it.startsWith("/") }?.let(Path::of)
                ?: Path.of(System.getProperty("user.home"), ".local", "share")
            return base.resolve("tidewise")
        }
    }
}
