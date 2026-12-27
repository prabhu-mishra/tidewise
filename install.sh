#!/bin/sh
# Installs Tidewise for the current user, or removes it with --uninstall.
set -eu

repo=https://github.com/prabhu-mishra/tidewise
file=tidewise-linux-x64.tar.gz
opt="$HOME/.local/opt"
app="$opt/tidewise"
command="$HOME/.local/bin/tidewise"
share="${XDG_DATA_HOME:-$HOME/.local/share}"
entry="$share/applications/tidewise.desktop"
autostart="${XDG_CONFIG_HOME:-$HOME/.config}/autostart/tidewise.desktop"
icon="$share/icons/hicolor/scalable/apps/tidewise.svg"

say() { printf '%s\n' "$*"; }
stop() { printf 'Tidewise: %s\n' "$*" >&2; exit 1; }

# Only these are ever replaced or removed.
is_our_app() { [ -x "$app/bin/tidewise" ] && [ -f "$app/tidewise.desktop" ]; }
is_our_command() { [ -L "$command" ] && [ "$(readlink "$command")" = "$app/bin/tidewise" ]; }

refresh_menu() {
    if command -v update-desktop-database >/dev/null 2>&1; then update-desktop-database "$share/applications" >/dev/null 2>&1 || true; fi
}

uninstall() {
    if is_our_command; then rm -f "$command"; fi
    if is_our_app; then
        rm -rf "$app"
        rm -f "$entry" "$icon"
        if grep -qsF "Exec=\"$app/" "$autostart"; then rm -f "$autostart"; fi
        refresh_menu
        say "Tidewise was removed."
    else
        say "Tidewise is not installed."
    fi
    if [ -d "$share/tidewise" ]; then say "Your tasks are still in $share/tidewise"; fi
}

install_app() {
    [ "$(uname -s)-$(uname -m)" = Linux-x86_64 ] || stop "this installer supports Linux on 64-bit Intel and AMD computers only."
    for tool in tar sha256sum; do command -v "$tool" >/dev/null 2>&1 || stop "$tool is needed. Install it and try again."; done
    if [ -e "$app" ] && ! is_our_app; then stop "$app is in the way and was not made by this installer. Nothing was changed."; fi
    if { [ -e "$command" ] || [ -L "$command" ]; } && ! is_our_command; then stop "$command already exists and is something else. Nothing was changed."; fi

    mkdir -p "$opt"
    work=$(mktemp -d "$opt/.tidewise.XXXXXX")
    trap 'rm -rf "$work"' EXIT
    trap 'exit 1' HUP INT TERM

    # TIDEWISE_RELEASE can name a folder with the two release files, for installing without a download.
    if [ -n "${TIDEWISE_RELEASE:-}" ]; then
        cp "$TIDEWISE_RELEASE/$file" "$TIDEWISE_RELEASE/$file.sha256" "$work/"
    else
        command -v curl >/dev/null 2>&1 || stop "curl is needed. Install it and try again."
        say "Downloading Tidewise..."
        for name in "$file" "$file.sha256"; do
            curl -fL --proto '=https' --retry 3 --progress-bar -o "$work/$name" "$repo/releases/latest/download/$name" || stop "the download failed. Nothing was changed."
        done
    fi
    (cd "$work" && sha256sum -c "$file.sha256" >/dev/null 2>&1) || stop "the download is damaged. Nothing was changed. Try again."
    tar -C "$work" -xzf "$work/$file"
    [ -x "$work/tidewise/bin/tidewise" ] || stop "the release is incomplete. Nothing was changed."

    if [ -e "$app" ]; then mv "$app" "$work/old"; fi
    mv "$work/tidewise" "$app" || { [ ! -e "$work/old" ] || mv "$work/old" "$app"; stop "the app could not be put in place."; }

    mkdir -p "$(dirname "$command")" "$(dirname "$entry")" "$(dirname "$icon")"
    ln -sfn "$app/bin/tidewise" "$command"
    cp "$app/tidewise.svg" "$icon"
    sed "s|^Exec=tidewise|Exec=\"$app/bin/tidewise\"|" "$app/tidewise.desktop" > "$entry"
    refresh_menu

    say "Tidewise is installed. Open it from your menu, or run: tidewise"
    case ":$PATH:" in *":$HOME/.local/bin:"*) ;; *) say "Note: $HOME/.local/bin is not in your PATH, so use the menu or $command" ;; esac
}

case "${1:-}" in
    "") install_app ;;
    --uninstall) uninstall ;;
    *) stop "unknown option $1. Use no option to install, or --uninstall." ;;
esac
