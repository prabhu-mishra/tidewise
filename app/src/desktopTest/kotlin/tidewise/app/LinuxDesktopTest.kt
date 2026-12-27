@file:Suppress("FunctionName")

package tidewise.app

import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Runs on its own message bus, so nothing reaches the real desktop. */
class LinuxDesktopTest {
    private val folder = Files.createTempDirectory("tidewise-test")
    private val events = LinkedBlockingQueue<DesktopEvent>()
    private lateinit var daemon: Process
    private lateinit var address: String
    private lateinit var shell: DBusConnection

    private class Sent(val title: String, val body: String, val actions: List<String>)
    private val sent = CopyOnWriteArrayList<Sent>()
    private val trays = CopyOnWriteArrayList<String>()

    @Before
    fun startBus() {
        val started = try { ProcessBuilder("dbus-daemon", "--session", "--nofork", "--print-address", "--address=unix:path=$folder/bus").start() } catch (_: IOException) { null }
        assumeTrue("dbus-daemon is needed", started != null)
        daemon = started!!
        address = daemon.inputStream.bufferedReader().readLine()
        shell = DBusConnectionBuilder.forAddress(address).withShared(false).build()
        shell.exportObject("/org/freedesktop/Notifications", object : Notifications {
            override fun getObjectPath() = "/org/freedesktop/Notifications"
            override fun Notify(
                app: String, replaces: UInt32, icon: String, title: String, body: String,
                actions: Array<String>, hints: Map<String, Variant<*>>, timeout: Int,
            ): UInt32 {
                sent += Sent(title, body, actions.toList())
                return UInt32(sent.size.toLong())
            }
        })
        shell.requestBusName("org.freedesktop.Notifications")
    }

    @After
    fun stopBus() {
        if (::shell.isInitialized) shell.disconnect()
        if (::daemon.isInitialized) daemon.destroy()
    }

    private fun startTray() {
        shell.exportObject("/StatusNotifierWatcher", object : TrayWatcher {
            override fun getObjectPath() = "/StatusNotifierWatcher"
            override fun RegisterStatusNotifierItem(service: String) { trays += service }
        })
        shell.requestBusName("org.kde.StatusNotifierWatcher")
    }

    private fun press(id: Long, action: String) =
        shell.sendMessage(Notifications.ActionInvoked("/org/freedesktop/Notifications", UInt32(id), action))

    private fun next() = events.poll(5, TimeUnit.SECONDS)

    private fun startSettings(vararg values: Pair<Pair<String, String>, Any>) {
        shell.exportObject("/org/freedesktop/portal/desktop", object : DesktopSettings {
            override fun getObjectPath() = "/org/freedesktop/portal/desktop"
            override fun ReadAll(namespaces: Array<String>) =
                values.groupBy { it.first.first }.filterKeys { it in namespaces }.mapValues { (_, all) -> all.associate { it.first.second to Variant(it.second) } }
        })
        shell.requestBusName("org.freedesktop.portal.Desktop")
    }

    private fun change(namespace: String, key: String, value: Any) =
        shell.sendMessage(DesktopSettings.SettingChanged("/org/freedesktop/portal/desktop", namespace, key, Variant(value)))

    @Test
    fun theDesktopsWishForLessMotionIsHeardAndFollowed() {
        startSettings(("org.gnome.desktop.interface" to "enable-animations") to false, ("org.freedesktop.appearance" to "color-scheme") to UInt32(1))
        LinuxDesktop.start(folder, address, events::add)!!.use {
            assertEquals(DesktopEvent.Still(true), next())
            change("org.gnome.desktop.interface", "enable-animations", true); assertEquals(DesktopEvent.Still(false), next())
            change("org.kde.kdeglobals.KDE", "AnimationDurationFactor", "0"); assertEquals(DesktopEvent.Still(true), next())
            change("org.kde.kdeglobals.KDE", "AnimationDurationFactor", "1.0"); assertEquals(DesktopEvent.Still(false), next())
            change("org.freedesktop.appearance", "reduced-motion", UInt32(1)); assertEquals(DesktopEvent.Still(true), next())
            change("org.freedesktop.appearance", "color-scheme", UInt32(2)); assertNull(events.poll(300, TimeUnit.MILLISECONDS))
        }
    }

    @Test
    fun notificationButtonsComeBackAsEvents() {
        LinuxDesktop.start(folder, address, events::add)!!.use { desktop ->
            assertTrue(desktop.notify("Doctor", "3 pm <now> & here", "t1"))
            assertEquals("Doctor", sent.single().title)
            assertEquals("3 pm &lt;now&gt; &amp; here", sent.single().body)
            assertEquals(listOf("default", "Open", "done", "Done", "later", "In 10 minutes"), sent.single().actions)
            press(1, "done"); assertEquals(DesktopEvent.Done("t1"), next())
            press(1, "later"); assertEquals(DesktopEvent.Later("t1"), next())
            press(1, "default"); assertEquals(DesktopEvent.Open, next())
            press(99, "done"); assertNull(events.poll(300, TimeUnit.MILLISECONDS))
        }
    }

    @Test
    fun theTrayIsJoinedWhenItAppears() {
        LinuxDesktop.start(folder, address, events::add)!!.use { desktop ->
            assertFalse(desktop.inTray)
            startTray()
            desktop.checkTray(); desktop.checkTray()
            assertTrue(desktop.inTray)
            val owner = trays.single()
            val item = shell.getRemoteObject(owner, "/StatusNotifierItem", Properties::class.java)
            val properties = item.GetAll("org.kde.StatusNotifierItem")
            assertEquals("Tidewise", properties.getValue("Title").value)
            assertNotNull(properties["IconPixmap"])
            val menu = shell.getRemoteObject(owner, "/StatusNotifierItem/Menu", TrayMenu::class.java)
            assertEquals(3, menu.GetLayout(0, -1, emptyArray()).root.children.size)
            menu.Event(3, "clicked", Variant(""), UInt32(0))
            assertEquals(DesktopEvent.Quit, next())
        }
    }

    @Test
    fun aSecondStartReachesTheFirst() {
        assertFalse(LinuxDesktop.tellRunning(folder, add = false, address))
        LinuxDesktop.start(folder, address, events::add)!!.use {
            assertTrue(LinuxDesktop.tellRunning(folder, add = false, address))
            assertEquals(DesktopEvent.Open, next())
            assertTrue(LinuxDesktop.tellRunning(folder, add = true, address))
            assertEquals(DesktopEvent.Add, next())
            assertFalse(LinuxDesktop.tellRunning(folder.resolve("other"), add = true, address))
        }
    }

    @Test
    fun startAtLoginAddsAndRemovesOneFile() {
        val autostart = Autostart(folder, "/opt/tidewise/bin/tidewise")
        assertFalse(autostart.on)
        assertTrue(autostart.set(true) && autostart.on)
        assertTrue("Exec=\"/opt/tidewise/bin/tidewise\" --hidden" in Files.readString(folder.resolve("autostart/tidewise.desktop")))
        assertTrue(autostart.set(false) && !autostart.on)
    }
}
