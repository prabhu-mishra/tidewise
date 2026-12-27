package tidewise.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberDialogState
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.singleWindowApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toKotlinLocalDate
import kotlinx.datetime.toKotlinLocalDateTime
import org.jetbrains.skia.Image
import tidewise.core.Ambience
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.IOException
import java.nio.file.Path

private fun systemDay(): LocalDate = java.time.LocalDate.now().toKotlinLocalDate()

fun FileStore.Companion.defaultFolder(environment: Map<String, String> = System.getenv()): Path {
    environment["TIDEWISE_DATA"]?.takeIf { it.isNotBlank() }?.let { return Path.of(it) }
    val base = environment["XDG_DATA_HOME"]?.takeIf { it.startsWith("/") }?.let(Path::of)
        ?: Path.of(System.getProperty("user.home"), ".local", "share")
    return base.resolve("tidewise")
}

private val speaker = Speaker()
private val autostart = Autostart.find()
private var login by mutableStateOf(autostart?.on)

private val icon by lazy {
    val bytes = FileStore::class.java.getResourceAsStream("/tidewise.png")!!.use { it.readBytes() }
    BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

private fun systemTime(): LocalDateTime = java.time.LocalDateTime.now().toKotlinLocalDateTime()

fun main(arguments: Array<String>) {
    // The D-Bus library would otherwise print a warning about missing logging.
    System.setProperty("slf4j.internal.verbosity", "ERROR")
    val store = FileStore(FileStore.defaultFolder())
    val adding = "--add" in arguments
    if (!store.claim()) {
        if (LinuxDesktop.tellRunning(store.folder, adding)) return
        singleWindowApplication(title = "Tidewise") { Text("Tidewise is already open.", Modifier.padding(32.dp)) }
        return
    }
    val loaded = store.load(systemDay())
    val model = AppModel(loaded.state, systemDay(), loaded.notice)
    if (loaded.canSave) Runtime.getRuntime().addShutdownHook(Thread { store.save(model.state) })

    val events = Channel<DesktopEvent>(Channel.UNLIMITED)
    val desktop = LinuxDesktop.start(store.folder, onEvent = events::trySend)
    fun staysInTray() = desktop?.inTray == true && model.state.settings.reminders

    application {
        // Hidden start only makes sense when the tray can bring the window back.
        var open by remember { mutableStateOf(!adding && !("--hidden" in arguments && staysInTray())) }
        var quickAdd by remember { mutableStateOf(adding) }
        var raise by remember { mutableStateOf(0) }

        fun quit() {
            store.save(model.state)
            desktop?.close()
            exitApplication()
        }

        fun closeWindow() {
            if (!staysInTray()) return quit()
            open = false
            if (!model.state.settings.knowsTray && desktop?.notify("Tidewise is still here", "It waits in the tray to remind you. Quit from the tray menu, or turn reminders off in Settings.") == true) {
                model.settings { it.copy(knowsTray = true) }
            }
        }

        LaunchedEffect(Unit) {
            for (event in events) when (event) {
                DesktopEvent.Open -> { open = true; raise++ }
                DesktopEvent.Add -> quickAdd = true
                DesktopEvent.Quit -> quit()
                is DesktopEvent.Done -> model.finish(event.taskId)
                is DesktopEvent.Still -> model.desktopStill = event.on
                is DesktopEvent.Later -> model.remindLater(event.taskId, systemTime())
            }
        }
        LaunchedEffect(Unit) {
            while (true) {
                model.timeIs(systemTime())
                if (desktop != null) {
                    val now = systemTime()
                    for (task in model.takeReminders(now)) {
                        val sent = withContext(Dispatchers.IO) { desktop.notify(task.title, task.startLabel(now), task.id) }
                        if (!sent) model.remindLater(task.id, now)
                    }
                    for (reminder in model.dayReminders(now)) {
                        val (title, text) = reminder.words(now.date)
                        model.told(reminder, withContext(Dispatchers.IO) { desktop.notify(title, text) }, now)
                    }
                    // A tray that disappears must not leave Tidewise running where nobody can reach it.
                    withContext(Dispatchers.IO) { desktop.checkTray() }
                    if (!open && !quickAdd && !staysInTray()) open = true
                }
                delay(10_000)
            }
        }
        LaunchedEffect(Unit) {
            snapshotFlow { model.state }.collectLatest {
                delay(300)
                val fine = withContext(Dispatchers.IO) { store.save(model.state) }
                if (!fine && loaded.canSave) model.note = Note("The last change could not be saved. Check the space on your disk.")
            }
        }

        Window(
            onCloseRequest = ::closeWindow,
            visible = open,
            title = "Tidewise",
            icon = icon,
            state = rememberWindowState(size = DpSize(1240.dp, 860.dp)),
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(420, 560) }
            LaunchedEffect(raise) { if (raise > 0) { window.toFront(); window.requestFocus() } }
            App(model, DesktopComputer(window, store, model, desktop))
        }
        if (quickAdd) DialogWindow(
            onCloseRequest = { quickAdd = false; if (!open && !staysInTray()) quit() },
            title = "Add a task",
            icon = icon,
            resizable = false,
            alwaysOnTop = true,
            state = rememberDialogState(size = DpSize(620.dp, 170.dp)),
        ) {
            QuickAddWindow(model) { quickAdd = false; if (!open && !staysInTray()) quit() }
        }
    }
}

private class DesktopComputer(
    private val window: Frame, private val store: FileStore, private val model: AppModel, private val desktop: LinuxDesktop?,
) : Computer {
    override val place = store.folder.toString()
    override fun isSeen() = window.isVisible && window.extendedState and Frame.ICONIFIED == 0
    override val canRemind = desktop != null
    override fun time() = systemTime()
    override fun millis() = System.currentTimeMillis()
    override fun play(ambience: Ambience) = speaker.play(ambience)
    override fun drop() = speaker.drop()
    override fun tell(title: String, text: String) { if (!window.isFocused) desktop?.notify(title, text) }

    override val startsAtLogin: Boolean? get() = login
    override fun startAtLogin(on: Boolean) {
        if (autostart?.set(on) == false) model.note = Note("Starting at login could not be changed.")
        login = autostart?.on
    }

    override fun export() {
        val target = choose("Save a backup", FileDialog.SAVE, "tidewise-${model.today}.json") ?: return
        model.note = try {
            store.export(model.state, target)
            Note("Backup saved.")
        } catch (error: IOException) {
            Note("The backup could not be saved: ${error.message}")
        }
    }

    override fun import() {
        val source = choose("Open a backup", FileDialog.LOAD, null) ?: return
        try {
            val found = store.import(source, model.state)
            if (found == null) model.note = Note("That file is not a Tidewise backup. Nothing was changed.") else model.replaceAll(found)
        } catch (error: IOException) {
            model.note = Note("The backup could not be opened: ${error.message}")
        }
    }

    private fun choose(title: String, mode: Int, name: String?): Path? {
        val dialog = FileDialog(window, title, mode).apply { file = name; isVisible = true }
        return dialog.file?.let { Path.of(dialog.directory, it) }
    }
}
