package tidewise.app

import android.app.Application
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toKotlinLocalDateTime
import tidewise.core.Meanwhile
import tidewise.core.PlannerState
import tidewise.core.decodeMeanwhile
import tidewise.core.encodeMeanwhile
import java.io.File
import java.io.IOException

internal fun systemTime(): LocalDateTime = java.time.LocalDateTime.now().toKotlinLocalDateTime()

/** Lives as long as the process, so the screen and the reminders share one planner. */
class Tidewise : Application() {
    lateinit var store: FileStore
        private set
    lateinit var model: AppModel
        private set
    lateinit var bell: Bell
        private set
    var canSave = true
        private set

    /** True while the user can see the app. */
    var seen = false

    private val between by lazy { File(filesDir, "meanwhile.json") }

    override fun onCreate() {
        super.onCreate()
        tidewise.app.assets = assets
        store = FileStore(filesDir.toPath())
        val today = systemTime().date
        val loaded = store.load(today)
        canSave = loaded.canSave
        val meanwhile = try { if (between.exists()) decodeMeanwhile(between.readText()) else Meanwhile() } catch (_: IOException) { Meanwhile() }
        model = AppModel(loaded.state, today, loaded.notice, meanwhile)
        bell = Bell(this)
    }

    /** False when the planner could not be saved. Safe from any thread. */
    @Synchronized
    fun save(state: PlannerState = model.state, meanwhile: Meanwhile = model.meanwhile): Boolean {
        try { between.writeText(encodeMeanwhile(meanwhile)) } catch (_: IOException) { }
        return store.save(state)
    }
}
