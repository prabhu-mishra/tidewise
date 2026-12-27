<img src="packaging/tidewise.svg" width="96" alt="">

# Tidewise

A calm planner for your desktop and your phone that follows your energy.

Some days you have plenty of energy, some days you don't. Set your tide, and Tidewise keeps what matters today and suggests lighter days for the rest. Raise it again and everything comes back.

<img src="docs/today.png" width="820" alt="Today in Tidewise: an otter in a paper boat on the sea, and below it each day as a deeper layer of water with its tasks">

> **Status:** early development. Linux comes first. Android can be built from source and is being tried out. Other systems will follow.

## What it does

- Shows your days as layers of water. Lower the tide and tasks sink to a later day, raise it and they float back. No task is ever lost
- Keeps timed tasks where they are, so appointments stay put
- Understands plain text such as `dentist tue 9am`, `pay rent jan 5` and `standup every monday 9am`
- Gives you a sea otter for company. It drinks when you drink, works while you focus and sleeps when you say good night
- Has a My day screen for habits, a morning and an evening routine, workouts, trackers and what is coming up. A low day asks for less, and every part can be turned off
- Shows what is left of the year, the month, the week and the day, down to the second
- Shows a week or a whole month. Every past day keeps the water of its tide, and birthdays have a cake
- Has a Home screen for the shopping list, bills and spending in rupees. It only writes things down and never moves money. Turn it on in Settings
- Reminds you of medicine at the times you choose, on low days too. It gives no medical advice. Turn it on in Settings
- Keeps notes, and turns a line such as `dentist tue 9am` into a task
- Finds anything you wrote with Ctrl+F: tasks, notes, bills, birthdays and more
- Looks back at a week in words. It says what happened, never what did not, and has room for a line of your own
- Has its own icons that fill with water, four choices of letters and four sizes of text
- Comes in three designs, full glass, clay and paper, with corners as round as you like them
- Notices water, sleep, mood and movement without targets or streaks. Dip a shell to drink, or pull the kelp over the otter to say how you slept
- Breathes with you for a minute, while the sea rises and falls
- Has a sky that follows your clock, from sunrise to stars
- Sails the two of you to new islands as you finish things. Small tasks go further on low days, and a day off never costs anything
- Holds small steps inside a task, takes a whole list at once, and carries messages to your later self
- Reminds you before timed tasks, with Done and In 10 minutes on the notification
- Works offline, with no account and no tracking

<img src="docs/calendar.png" width="820" alt="A month in which every past day holds as much water as its tide was high">

<img src="docs/myday.png" width="820" alt="My day, with the time that is left, habits as small pools, self-care, fitness and trackers">

<img src="docs/home.png" width="820" alt="Home, with a shopping list, bills and what was spent this month">

<img src="docs/lookback.png" width="820" alt="A week in Logbook, with what was done on each day and a line to remember it by">

<img src="docs/designs.png" width="820" alt="The same month made of glass, of clay and of paper">

## Install on Linux

For 64-bit Intel and AMD computers. It needs no administrator rights and no Java.

```sh
curl -fsSL https://raw.githubusercontent.com/prabhu-mishra/tidewise/main/install.sh | sh
```

Run it again to update. To remove Tidewise and keep your tasks:

```sh
curl -fsSL https://raw.githubusercontent.com/prabhu-mishra/tidewise/main/install.sh | sh -s -- --uninstall
```

Everything you write is in `~/.local/share/tidewise`, and nowhere else. The file is not encrypted, so anyone who can open your files can read it.

## Add a task from anywhere

`tidewise --add` opens a small window for one task. Give it a keyboard shortcut in your desktop's settings. In Hyprland, for example:

```lua
hl.bind("SUPER + T", hl.dsp.exec_cmd("tidewise --add"))
```

`tidewise --hidden` starts Tidewise in the tray, so it can remind you. You can also turn on **Start at login** in Settings.

## Build from source

You need Git and Java 17 or newer to start the build. Gradle downloads the exact Java version it needs.

```sh
git clone https://github.com/prabhu-mishra/tidewise.git
cd tidewise
./gradlew :app:run
```

To see changes live while you edit, use `./gradlew :app:hotRunDesktop --auto`. Set `TIDEWISE_DATA` to a test folder to keep your own tasks out of it.

Run the tests with `./gradlew allTests`.

### Android

For Android 8 or newer. You also need the Android SDK, with its folder in `ANDROID_HOME` or in `local.properties` as `sdk.dir`.

```sh
./gradlew :android:assembleTrial
adb install -r android/build/outputs/apk/trial/android-trial.apk
```

The app has no permission to use the network. Your planner stays inside it, so **Save a backup** in Settings is the way to keep a copy or to bring your tasks over from the desktop. Reminders come while the app is closed too.

## How it is developed

Features start as a written spec in [`specs/`](specs), then become tests, then code. See [`AGENTS.md`](AGENTS.md).

## License

[MIT](LICENSE)

The letters are [Baloo 2](https://github.com/EkType/Baloo2), [Anek](https://github.com/EkType/Anek), [Figtree](https://github.com/erikdkennedy/figtree), [Mali](https://github.com/cadsondemak/Mali) and [Atkinson Hyperlegible Next](https://github.com/googlefonts/atkinson-hyperlegible-next), under the SIL Open Font License. Their licences are next to the font files.
