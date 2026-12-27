# 003: Install from GitHub on Linux

One command installs Tidewise for the current user. It needs no administrator rights and no Java.

| Action | Result |
|---|---|
| Run `install.sh` | The latest release is downloaded, checked and installed. `tidewise` works, and the app is in the menu with its icon |
| Run it again | The app is replaced by the latest release. Tasks stay as they are |
| The download is damaged or incomplete | Nothing is installed or changed |
| Another program called `tidewise` is in the way | It is left alone, and the installer says so |
| Run it on another system or processor | It says what is supported and changes nothing |
| Run `install.sh --uninstall` | App, command, menu entry and icon are removed. Tasks stay, and their folder is named |

## Places

| What | Where |
|---|---|
| App | `~/.local/opt/tidewise` |
| Command | `~/.local/bin/tidewise` |
| Tasks, never touched | `~/.local/share/tidewise` |

## Making a release

1. Set the version in `app/build.gradle.kts` and push a tag such as `v0.1.0`.
2. The Release workflow runs the tests and builds `tidewise-linux-x64.tar.gz` with its checksum.
3. Publish a GitHub release for the tag with those two files.
