# 019: Android

The same Tidewise on phones and tablets with Android 8 or newer. It has every screen, design and rule of the desktop. The two do not talk to each other: a backup saved on one opens on the other.

## On a small screen

| Situation | Result |
|---|---|
| Narrower than 600 | The tabs stand at the lower edge, where the thumb is. The name and Search stay on top |
| 600 or wider, such as a tablet | The tabs stand beside the name, like on the desktop |
| Turning the device | Nothing that was typed or opened is lost |
| The keyboard opens | The box being typed in stays in view |
| Buttons and choices | At least 40 high, so a finger finds them |
| Opening a task, a bill or a note | The keyboard stays away until a box is tapped. For something new it comes at once |
| Calm water | Ten pictures a second, which is enough for it and easy on the battery |

## Touching the sea

| Touch | Result |
|---|---|
| Swiping up or down over the sky or the water | The page scrolls. The tide stays |
| Dragging the buoy | The tide follows |
| Tapping the otter | It says hello |
| Pulling the kelp sideways | Says how the night was. Swiping over it up or down scrolls |

A mouse works like on the desktop.

## Back

| On | Back goes to |
|---|---|
| An open sheet | The screen below it |
| An open note in a narrow window | The list of notes |
| Good night, or choosing what to focus on | Today |
| Focusing | Leaves the app, while the time goes on |
| Any other screen | Today |
| Today | Leaves the app |

## Reminders

They come at the same moments as in [004](../004-reminders/spec.md), also while the app is closed and after the device was started again.

| Situation | Result |
|---|---|
| The next reminder is on Friday at 14:50 | The device wakes Tidewise then, and not before |
| A task is moved, finished or deleted | The next time is worked out again |
| **Done** or **In 10 minutes** on the notification | The same as on the desktop, without opening the app |
| Nothing with a time was ever added | Android is not asked for permission |
| The first thing with a reminder is added | Android asks once |
| It was refused | Settings says so, with a button to Android's own settings |
| A focus time ends while the app is not in view | A notification says so |

Sounds for focusing are silent while the app is not in view.

## Private

- The app has no permission to use the network, so nothing can be sent.
- Android does not copy the planner to a cloud. Removing the app removes the planner, and Settings says so beside **Save a backup**.
- Names of tasks are hidden on the lock screen when Android is set to hide them.
