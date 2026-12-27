@file:Suppress("FunctionName", "PropertyName")

package tidewise.app

import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

// The desktop's own interfaces, as other programs know them. Names must stay exactly like this.

@DBusInterfaceName("org.freedesktop.Notifications")
interface Notifications : DBusInterface {
    fun Notify(
        app: String, replaces: UInt32, icon: String, title: String, body: String,
        actions: Array<String>, hints: Map<String, @JvmSuppressWildcards Variant<*>>, timeout: Int,
    ): UInt32

    class ActionInvoked(path: String, val id: UInt32, val action: String) : DBusSignal(path, id, action)
}

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface TrayWatcher : DBusInterface {
    fun RegisterStatusNotifierItem(service: String)
}

@DBusInterfaceName("org.kde.StatusNotifierItem")
interface TrayItem : DBusInterface, Properties {
    fun Activate(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun ContextMenu(x: Int, y: Int)
    fun Scroll(delta: Int, orientation: String)
}

class Pixels(@field:Position(0) val width: Int, @field:Position(1) val height: Int, @field:Position(2) val argb: ByteArray) : Struct()

@DBusInterfaceName("com.canonical.dbusmenu")
interface TrayMenu : DBusInterface, Properties {
    fun GetLayout(parent: Int, depth: Int, names: Array<String>): MenuLayout<UInt32, MenuEntry>
    fun GetGroupProperties(ids: List<@JvmSuppressWildcards Int>, names: Array<String>): List<MenuEntryProperties>
    fun GetProperty(id: Int, name: String): Variant<*>
    fun Event(id: Int, kind: String, data: Variant<*>, time: UInt32)
    fun AboutToShow(id: Int): Boolean
}

class MenuLayout<A, B>(@field:Position(0) val revision: A, @field:Position(1) val root: B) : Tuple()

class MenuEntry(
    @field:Position(0) val id: Int,
    @field:Position(1) val properties: Map<String, @JvmSuppressWildcards Variant<*>>,
    @field:Position(2) val children: List<@JvmSuppressWildcards Variant<*>>,
) : Struct()

class MenuEntryProperties(
    @field:Position(0) val id: Int,
    @field:Position(1) val properties: Map<String, @JvmSuppressWildcards Variant<*>>,
) : Struct()

@DBusInterfaceName("org.freedesktop.portal.Settings")
interface DesktopSettings : DBusInterface {
    fun ReadAll(namespaces: Array<String>): Map<String, @JvmSuppressWildcards Map<String, @JvmSuppressWildcards Variant<*>>>

    class SettingChanged(path: String, val namespace: String, val key: String, val value: Variant<*>) : DBusSignal(path, namespace, key, value)
}

/** How a second Tidewise talks to the one that is already open. */
@DBusInterfaceName("io.github.prabhu_mishra.Tidewise")
interface RunningApp : DBusInterface {
    fun Show()
    fun Add()
}
