package tidewise.app

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.writeText

/** The entry that starts Tidewise in the tray after login. */
class Autostart(config: Path, private val program: String) {
    private val entry = config.resolve("autostart/tidewise.desktop")

    val on: Boolean get() = entry.exists()

    fun set(on: Boolean): Boolean = try {
        if (on) {
            Files.createDirectories(entry.parent)
            entry.writeText("[Desktop Entry]\nType=Application\nName=Tidewise\nExec=\"$program\" --hidden\nIcon=tidewise\nX-GNOME-Autostart-enabled=true\n")
        } else Files.deleteIfExists(entry)
        true
    } catch (_: IOException) {
        false
    }

    companion object {
        /** Null when Tidewise runs from its source code, where there is no program to start. */
        fun find(environment: Map<String, String> = System.getenv(), program: String? = System.getProperty("jpackage.app-path")): Autostart? {
            val config = environment["XDG_CONFIG_HOME"]?.takeIf { it.startsWith("/") }?.let(Path::of) ?: Path.of(System.getProperty("user.home"), ".config")
            return program?.let { Autostart(config, it) }
        }
    }
}
