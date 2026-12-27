package tidewise.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tidewise.core.Ambience
import tidewise.core.encodeState
import tidewise.core.nextReminder
import java.io.IOException

private const val ASKED = "asked for notifications"

class MainActivity : ComponentActivity(), CoroutineScope by MainScope() {
    private val app get() = application as Tidewise
    private val speaker = Speaker()
    private var canRemind by mutableStateOf(false)
    private val asked by lazy { getSharedPreferences("device", MODE_PRIVATE) }

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { canRemind = app.bell.allowed; app.bell.ring() }
    private val saveTo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(::export) }
    private val openFrom = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::import) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val model = app.model
        setContent {
            LaunchedEffect(Unit) { while (true) { app.bell.ring(); delay(10_000) } }
            LaunchedEffect(Unit) {
                snapshotFlow { model.state to model.meanwhile }.collectLatest { (state, meanwhile) ->
                    delay(300)
                    app.bell.ring()
                    askOnce()
                    val fine = withContext(Dispatchers.IO) { app.save(state, meanwhile) }
                    if (!fine && app.canSave) model.note = Note("The last change could not be saved. Check the space on this device.")
                }
            }
            App(model, computer)
        }
    }

    override fun onStart() {
        super.onStart()
        app.seen = true
        app.bell.answered("focus")
        canRemind = app.bell.allowed
        app.model.desktopStill = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        speaker.hush(false)
    }

    override fun onStop() {
        app.seen = false
        speaker.hush(true)
        // Android may end the app at any moment after this.
        app.bell.ring()
        app.save()
        super.onStop()
    }

    override fun onDestroy() {
        speaker.play(Ambience.NONE)
        cancel()
        super.onDestroy()
    }

    /** Only when there is something to remind about, and never again after an answer. */
    private fun askOnce() {
        if (canRemind || Build.VERSION.SDK_INT < 33 || asked.getBoolean(ASKED, false)) return
        if (app.model.state.nextReminder(systemTime(), app.model.reminders) == null && app.model.focus == null) return
        asked.edit().putBoolean(ASKED, true).apply()
        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun export(target: Uri) {
        val text = encodeState(app.model.state)
        launch {
            app.model.note = try {
                withContext(Dispatchers.IO) { (contentResolver.openOutputStream(target, "wt") ?: throw IOException("it cannot be opened")).use { it.write(text.encodeToByteArray()) } }
                Note("Backup saved.")
            } catch (error: IOException) {
                Note("The backup could not be saved: ${error.message}")
            } catch (_: SecurityException) {
                Note("The backup could not be saved: this place does not allow it.")
            }
        }
    }

    private fun import(source: Uri) {
        launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    val text = (contentResolver.openInputStream(source) ?: throw IOException("it cannot be opened")).use { it.readBytes().decodeToString() }
                    app.store.import(text, app.model.state)
                }
                if (found == null) app.model.note = Note("That file is not a Tidewise backup. Nothing was changed.") else app.model.replaceAll(found)
            } catch (error: IOException) {
                app.model.note = Note("The backup could not be opened: ${error.message}")
            } catch (_: SecurityException) {
                app.model.note = Note("The backup could not be opened: this place does not allow it.")
            }
        }
    }

    private val computer = object : Computer {
        override val place = "the app"
        override val touch = true
        override val canRemind get() = this@MainActivity.canRemind
        override fun time() = systemTime()
        override fun millis() = System.currentTimeMillis()
        override fun isSeen() = app.seen
        override fun play(ambience: Ambience) = speaker.play(ambience)
        override fun drop() = speaker.drop()
        override fun export() = pick { saveTo.launch("tidewise-${app.model.today}.json") }
        // Not every place for files knows what kind of file this is.
        override fun import() = pick { openFrom.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }

        private fun pick(open: () -> Unit) = try { open() } catch (_: ActivityNotFoundException) { app.model.note = Note("This device has no app for choosing files.") }

        override fun allowReminders() {
            if (Build.VERSION.SDK_INT >= 33 && !asked.getBoolean(ASKED, false)) {
                asked.edit().putBoolean(ASKED, true).apply()
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }

        @Composable
        override fun Back(on: Boolean, go: () -> Unit) = BackHandler(on, go)

        @Composable
        override fun Bars(top: Color, bottom: Color) = SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = top.luminance() < 0.4f
                isAppearanceLightNavigationBars = bottom.luminance() < 0.4f
            }
        }
    }
}
