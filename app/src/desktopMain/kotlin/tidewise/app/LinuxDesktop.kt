@file:Suppress("FunctionName", "UNCHECKED_CAST")

package tidewise.app

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

sealed interface DesktopEvent {
    data object Open : DesktopEvent
    data object Add : DesktopEvent
    data object Quit : DesktopEvent
    data class Done(val taskId: String) : DesktopEvent
    data class Later(val taskId: String) : DesktopEvent
    /** The desktop asks for less motion, or no longer does. */
    data class Still(val on: Boolean) : DesktopEvent
}

private const val APP = "io.github.prabhu_mishra.Tidewise"
private const val APP_PATH = "/io/github/prabhu_mishra/Tidewise"
private const val TRAY_PATH = "/StatusNotifierItem"
private const val MENU_PATH = "/StatusNotifierItem/Menu"
private const val PORTAL = "org.freedesktop.portal.Desktop"
private const val WATCHER = "org.kde.StatusNotifierWatcher"

/** Where desktops keep "less motion": the common place, GNOME and KDE. Each one says it in its own way. */
private val STILL = mapOf<Pair<String, String>, (Any?) -> Boolean>(
    ("org.freedesktop.appearance" to "reduced-motion") to { it is Number && it.toInt() == 1 },
    ("org.gnome.desktop.interface" to "enable-animations") to { it == false },
    ("org.kde.kdeglobals.KDE" to "AnimationDurationFactor") to { it.toString().toFloatOrNull() == 0f },
)

/** Tray, notifications and "already open", over the session bus. [onEvent] is called on a background thread. */
class LinuxDesktop private constructor(private val bus: DBusConnection, private val onEvent: (DesktopEvent) -> Unit) : AutoCloseable {
    private val shown = ConcurrentHashMap<UInt32, String>()
    private val notifications by lazy {
        bus.getRemoteObject("org.freedesktop.Notifications", "/org/freedesktop/Notifications", Notifications::class.java)
    }
    private val names = bus.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus::class.java)
    private var registeredWith: String? = null

    /** True while a tray shows our icon. */
    @Volatile
    var inTray = false
        private set

    private fun start(name: String) {
        bus.exportObject(APP_PATH, object : RunningApp {
            override fun getObjectPath() = APP_PATH
            override fun Show() = onEvent(DesktopEvent.Open)
            override fun Add() = onEvent(DesktopEvent.Add)
        })
        bus.requestBusName(name)
        bus.addSigHandler(Notifications.ActionInvoked::class.java) { signal ->
            val task = shown[signal.id] ?: return@addSigHandler
            onEvent(when (signal.action) {
                "done" -> DesktopEvent.Done(task)
                "later" -> DesktopEvent.Later(task)
                else -> DesktopEvent.Open
            })
        }
        bus.exportObject(TRAY_PATH, Item())
        bus.exportObject(MENU_PATH, Menu())
        checkTray()
        // The answer can take a moment, and the window should not wait for it.
        Thread({ watchMotion() }, "desktop-settings").apply { isDaemon = true }.start()
    }

    private fun watchMotion() {
        val asking = ConcurrentHashMap<Pair<String, String>, Boolean>()
        fun note(place: Pair<String, String>, value: Variant<*>) { STILL[place]?.let { asking[place] = it(value.value) } }
        fun tell() = onEvent(DesktopEvent.Still(asking.containsValue(true)))
        attempt {
            bus.addSigHandler(DesktopSettings.SettingChanged::class.java) { signal ->
                val place = signal.namespace to signal.key
                if (place in STILL) { note(place, signal.value); tell() }
            }
            // Small desktops have no such place. That is fine, and nothing to complain about.
            if (!names.NameHasOwner(PORTAL) && PORTAL !in names.ListActivatableNames()) return@attempt
            bus.getRemoteObject(PORTAL, "/org/freedesktop/portal/desktop", DesktopSettings::class.java)
                .ReadAll(STILL.keys.map { it.first }.toTypedArray())
                .forEach { (namespace, values) -> values.forEach { (key, value) -> note(namespace to key, value) } }
            if (asking.containsValue(true)) tell()
        }
    }

    /** Joins the tray when one appears, for example after the bar restarts. */
    fun checkTray() {
        inTray = attempt {
            val owner = if (names.NameHasOwner(WATCHER)) names.GetNameOwner(WATCHER) else null
            if (owner != null && owner != registeredWith) {
                bus.getRemoteObject(WATCHER, "/StatusNotifierWatcher", TrayWatcher::class.java).RegisterStatusNotifierItem(bus.uniqueName)
            }
            registeredWith = owner
            owner != null
        } ?: false
    }

    /** Returns false when the desktop did not take it. [taskId] adds the two buttons. */
    fun notify(title: String, body: String, taskId: String? = null): Boolean = attempt {
        val actions = listOf("default", "Open") + if (taskId == null) emptyList() else listOf("done", "Done", "later", "In 10 minutes")
        val hints = mapOf<String, Variant<*>>("desktop-entry" to Variant("tidewise"), "urgency" to Variant(1.toByte()))
        val id = notifications.Notify("Tidewise", UInt32(0), "tidewise", title, escape(body), actions.toTypedArray(), hints, -1)
        shown[id] = taskId.orEmpty()
        true
    } ?: false

    override fun close() { attempt { bus.disconnect() } }

    private inner class Item : TrayItem {
        private val picture = listOf(22, 32, 48).map(::pixels)
        override fun getObjectPath() = TRAY_PATH
        override fun Activate(x: Int, y: Int) = onEvent(DesktopEvent.Open)
        override fun SecondaryActivate(x: Int, y: Int) = onEvent(DesktopEvent.Add)
        override fun ContextMenu(x: Int, y: Int) = Unit
        override fun Scroll(delta: Int, orientation: String) = Unit

        private val properties = mapOf<String, Variant<*>>(
            "Category" to Variant("ApplicationStatus"), "Id" to Variant("tidewise"), "Title" to Variant("Tidewise"),
            "Status" to Variant("Active"), "IconName" to Variant(""), "IconPixmap" to Variant(picture, "a(iiay)"),
            "ItemIsMenu" to Variant(false), "Menu" to Variant(DBusPath(MENU_PATH)),
        )
        override fun <A> Get(owner: String, name: String): A = properties[name] as A
        override fun <A> Set(owner: String, name: String, value: A) = Unit
        override fun GetAll(owner: String) = properties
    }

    private inner class Menu : TrayMenu {
        private val entries = listOf("Open" to DesktopEvent.Open, "Add a task" to DesktopEvent.Add, "Quit" to DesktopEvent.Quit)
        override fun getObjectPath() = MENU_PATH

        private fun propertiesOf(id: Int): Map<String, Variant<*>> =
            if (id == 0) mapOf("children-display" to Variant("submenu"))
            else mapOf("label" to Variant(entries[id - 1].first), "enabled" to Variant(true), "visible" to Variant(true))

        override fun GetLayout(parent: Int, depth: Int, names: Array<String>): MenuLayout<UInt32, MenuEntry> {
            val children = if (parent == 0 && depth != 0) entries.indices.map { Variant(MenuEntry(it + 1, propertiesOf(it + 1), emptyList()), "(ia{sv}av)") } else emptyList()
            return MenuLayout(UInt32(1), MenuEntry(parent, propertiesOf(parent), children))
        }

        override fun GetGroupProperties(ids: List<Int>, names: Array<String>) =
            ids.ifEmpty { (0..entries.size).toList() }.filter { it in 0..entries.size }.map { MenuEntryProperties(it, propertiesOf(it)) }

        override fun GetProperty(id: Int, name: String): Variant<*> = propertiesOf(id)[name] ?: Variant("")
        override fun Event(id: Int, kind: String, data: Variant<*>, time: UInt32) {
            if (kind == "clicked") entries.getOrNull(id - 1)?.let { onEvent(it.second) }
        }
        override fun AboutToShow(id: Int) = false

        private val properties = mapOf<String, Variant<*>>("Version" to Variant(UInt32(3)), "Status" to Variant("normal"), "TextDirection" to Variant("ltr"))
        override fun <A> Get(owner: String, name: String): A = properties[name] as A
        override fun <A> Set(owner: String, name: String, value: A) = Unit
        override fun GetAll(owner: String) = properties
    }

    companion object {
        private fun connect(address: String?): DBusConnection =
            (if (address == null) DBusConnectionBuilder.forSessionBus() else DBusConnectionBuilder.forAddress(address)).withShared(false).build()

        /** Each data folder has its own name, so a test copy never answers for the real one. */
        private fun nameFor(folder: Path): String {
            val usual = FileStore.defaultFolder(System.getenv() - "TIDEWISE_DATA")
            return if (folder.toAbsolutePath() == usual.toAbsolutePath()) APP else "$APP.at${Integer.toHexString(folder.toAbsolutePath().hashCode())}"
        }

        /** Null when there is no session bus. Tidewise then works without tray and reminders. */
        fun start(folder: Path, address: String? = null, onEvent: (DesktopEvent) -> Unit): LinuxDesktop? = attempt {
            val bus = connect(address)
            LinuxDesktop(bus, onEvent).also { desktop ->
                try { desktop.start(nameFor(folder)) } catch (error: Exception) { bus.disconnect(); throw error }
            }
        }

        /** Asks the Tidewise that is already open to come forward, or to add a task. */
        fun tellRunning(folder: Path, add: Boolean, address: String? = null): Boolean = attempt {
            connect(address).use { bus ->
                val app = bus.getRemoteObject(nameFor(folder), APP_PATH, RunningApp::class.java)
                if (add) app.Add() else app.Show()
            }
            true
        } ?: false
    }
}

private fun <T> attempt(work: () -> T): T? = try {
    work()
} catch (error: Exception) {
    unanswered(error)
} catch (error: LinkageError) {
    unanswered(error)
}

/** Tidewise must open even when nothing here works. */
private fun unanswered(error: Throwable): Nothing? {
    System.err.println("Tidewise: the desktop did not answer: ${error.message}")
    return null
}

/** Notification text may contain simple markup, so a task's own signs must not count as such. */
private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

private fun pixels(size: Int): Pixels {
    val source = LinuxDesktop::class.java.getResourceAsStream("/tidewise.png")!!.use(ImageIO::read)
    val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    image.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        drawImage(source.getScaledInstance(size, size, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
        dispose()
    }
    val bytes = ByteBuffer.allocate(size * size * 4)
    image.getRGB(0, 0, size, size, null, 0, size).forEach(bytes::putInt)
    return Pixels(size, size, bytes.array())
}
