package tidewise.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.window.singleWindowApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.IOException
import java.nio.file.Path

private fun systemDay(): LocalDate = java.time.LocalDate.now().toKotlinLocalDate()

private val icon by lazy {
    val bytes = FileStore::class.java.getResourceAsStream("/tidewise.png")!!.use { it.readBytes() }
    BitmapPainter(Image.makeFromEncoded(bytes).toComposeImageBitmap())
}

fun main() {
    val store = FileStore(FileStore.defaultFolder())
    if (!store.claim()) {
        singleWindowApplication(title = "Tidewise") { Text("Tidewise is already open.", Modifier.padding(32.dp)) }
        return
    }
    val loaded = store.load(systemDay())
    val model = AppModel(loaded.state, systemDay(), loaded.notice)
    if (loaded.canSave) Runtime.getRuntime().addShutdownHook(Thread { store.save(model.state) })

    application {
        Window(
            onCloseRequest = { store.save(model.state); exitApplication() },
            title = "Tidewise",
            icon = icon,
            state = rememberWindowState(size = DpSize(1240.dp, 860.dp)),
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(420, 560) }
            LaunchedEffect(Unit) { while (true) { delay(20_000); model.dayIs(systemDay()) } }
            LaunchedEffect(Unit) {
                snapshotFlow { model.state }.collectLatest {
                    delay(300)
                    val fine = withContext(Dispatchers.IO) { store.save(model.state) }
                    if (!fine && loaded.canSave) model.note = Note("The last change could not be saved. Check the space on your disk.")
                }
            }
            App(model, FileBackups(window, store, model))
        }
    }
}

private class FileBackups(private val window: Frame, private val store: FileStore, private val model: AppModel) : Backups {
    override val place = store.folder.toString()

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
