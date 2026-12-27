# 004: Reminders, tray and quick add from anywhere

## Reminders

| Situation | Result |
|---|---|
| A task at 15:00, reminder set to 10 minutes | One notification at 14:50 |
| A task at 00:05 tomorrow | One notification at 23:55 today |
| The task is done, deleted, or shown on another day | No notification |
| The computer wakes at 15:08 | The notification still comes, until 15 minutes after the start |
| The task is moved to 17:00 after its reminder | A new one at 16:50 |
| **Done** on the notification | The task is finished |
| **In 10 minutes** on the notification | It comes back 10 minutes later, unless the task is done by then |
| A click on the notification | Tidewise opens |

- Times follow the clock on the wall, so a clock change does not shift them.
- Tasks without a time never remind.
- Reminders can be turned off, or set to the start time, 5, 10, 30 or 60 minutes before.

## Tray

- While reminders are on, closing the window keeps Tidewise in the tray. The first time, it says so.
- With reminders off, or on a desktop without a tray, closing quits.
- The tray menu has Open, Add a task and Quit. A click opens the window.

## One Tidewise at a time

| Command | Result |
|---|---|
| `tidewise` while it is running | The open window comes forward |
| `tidewise --add` | A small window to add one task. Enter saves and closes it, Escape closes it |
| `tidewise --hidden` | Starts in the tray, or with its window when there is no tray |

**Start at login** is off until it is turned on. Removing Tidewise removes it too.

## Saving

The file format is now version 2. A version 1 file opens as before, and a copy of it is kept. A version 1 Tidewise refuses a version 2 file and leaves it alone.
