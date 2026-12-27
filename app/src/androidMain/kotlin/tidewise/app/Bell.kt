package tidewise.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.PendingIntent.FLAG_IMMUTABLE
import android.app.PendingIntent.FLAG_NO_CREATE
import android.app.PendingIntent.FLAG_UPDATE_CURRENT
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import kotlinx.datetime.toJavaLocalDateTime
import tidewise.core.nextReminder
import java.time.ZoneId

private const val CHANNEL = "reminders"
private const val WAKE = "tidewise.WAKE"
private const val TIME_UP = "tidewise.TIME_UP"
private const val DONE = "tidewise.DONE"
private const val LATER = "tidewise.LATER"
private const val TASK = "task"
private const val TEXT = "text"

/** Says what is due, and asks Android to wake Tidewise for the next time. */
class Bell(private val app: Tidewise) {
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val notices = app.getSystemService(NotificationManager::class.java)

    init {
        notices.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply { description = "Before tasks, habits, medicine, bills and birthdays, and when a focus time is over." })
    }

    val allowed: Boolean get() = notices.areNotificationsEnabled() && notices.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    /** Called often. Everything is said once, however often this runs. */
    fun ring() {
        val now = systemTime()
        val model = app.model
        model.timeIs(now)
        // Without permission nothing counts as said.
        if (allowed) {
            for (task in model.takeReminders(now)) say(task.id, task.title, task.startLabel(now), task.id)
            for (reminder in model.dayReminders(now)) {
                val (title, text) = reminder.words(now.date)
                say("day $title", title, text)
                model.told(reminder, true, now)
            }
        }
        plan()
    }

    private fun plan() {
        val next = app.model.state.nextReminder(systemTime(), app.model.reminders)
        wakeAt(WAKE, next?.toJavaLocalDateTime()?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli())
        val focus = app.model.focus?.takeIf { !it.paused && !it.over(System.currentTimeMillis()) }
        wakeAt(TIME_UP, focus?.endsAt, focus?.let { "${minutesLabel(it.minutes)} of ${it.title}." })
    }

    private fun wakeAt(action: String, millis: Long?, text: String? = null) {
        val intent = Intent(app, Waker::class.java).setAction(action).putExtra(TEXT, text)
        if (millis == null) {
            PendingIntent.getBroadcast(app, 0, intent, FLAG_NO_CREATE or FLAG_IMMUTABLE)?.let { alarms.cancel(it); it.cancel() }
            return
        }
        val then = PendingIntent.getBroadcast(app, 0, intent, FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, then)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, then)
    }

    fun say(tag: String, title: String, text: String, taskId: String? = null) {
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAG_IMMUTABLE)
        val boat = Icon.createWithResource(app, app.resources.getIdentifier("boat_small", "drawable", app.packageName))
        fun answer(action: String, name: String) = Notification.Action.Builder(boat, name, PendingIntent.getBroadcast(
            // The address keeps the answers of two reminders apart.
            app, 0, Intent(app, Waker::class.java).setAction(action).setData(android.net.Uri.fromParts("task", tag, null)).putExtra(TASK, taskId), FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE,
        )).build()
        // Private, so Android hides the words on the lock screen when it is told to.
        val notice = Notification.Builder(app, CHANNEL).setSmallIcon(boat).setColor(0xFF2F8F88.toInt()).setContentTitle(title).setContentText(text)
            .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true)
        if (taskId != null) notice.addAction(answer(DONE, "Done")).addAction(answer(LATER, "In 10 minutes"))
        notices.notify(tag, 1, notice.build())
    }

    fun answered(tag: String) = notices.cancel(tag, 1)
}

/** Android calls this for a reminder, for an answer to one, after a start and when the clock was changed. */
class Waker : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as Tidewise
        val task = intent.getStringExtra(TASK)
        when (intent.action) {
            TIME_UP -> if (!app.seen && app.bell.allowed) app.bell.say("focus", "Time is up", intent.getStringExtra(TEXT).orEmpty())
            DONE, LATER -> if (task != null) {
                app.model.timeIs(systemTime())
                if (intent.action == DONE) app.model.finish(task) else app.model.remindLater(task, systemTime())
                app.bell.answered(task)
            }
        }
        app.bell.ring()
        app.save()
    }
}
