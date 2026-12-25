"""Walks the installed debug app on an emulator and saves one PNG per screen. Usage: screenshots.py OUT_DIR"""
import re
import subprocess
import sys
import time
from pathlib import Path

PACKAGE = "com.clashprojects.acoustiq"
OUT = Path(sys.argv[1])
missing = []


def adb(*args, check=False):
    return subprocess.run(["adb", *args], check=check, capture_output=True).stdout


def shell(command):
    return adb("shell", command).decode("utf-8", "replace")


def shot(name, wait=1.2):
    time.sleep(wait)
    picture = adb("exec-out", "screencap", "-p")
    if picture:
        (OUT / f"{name}.png").write_bytes(picture)
    else:
        missing.append(f"picture {name}")


def find(label):
    """Centre of the first node whose text or description matches, or None."""
    for _ in range(3):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        xml = shell("cat /sdcard/ui.xml")
        for node in re.findall(r"<node [^>]*>", xml):
            values = re.findall(r'(?:text|content-desc)="([^"]*)"', node)
            if any(re.fullmatch(label, v) for v in values):
                x0, y0, x1, y1 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                if x1 > x0 and y1 > y0:
                    return (x0 + x1) // 2, (y0 + y1) // 2
        time.sleep(0.5)
    return None


def tap(label, hold=False):
    spot = find(label)
    if spot is None:
        missing.append(label)
        print("not found:", label)
        return False
    x, y = spot
    shell(f"input swipe {x} {y} {x} {y} 700" if hold else f"input tap {x} {y}")
    return True


def back():
    shell("input keyevent BACK")
    time.sleep(0.7)


def swipe_up(times=1):
    for _ in range(times):
        shell("input swipe 540 1700 540 700 250")
        time.sleep(0.4)


def swipe_down(times=1):
    for _ in range(times):
        shell("input swipe 540 700 540 1900 200")
        time.sleep(0.3)


def swipe_right_on_tabs():
    """Brings the first library sub-tabs back into view."""
    y = (find("Playlists") or find("Albums") or (540, 420))[1]
    shell(f"input swipe 200 {y} 1000 {y} 200")
    time.sleep(0.6)


def walk():
    shot("home", 4)
    swipe_up()
    shot("home-scrolled")
    swipe_up()
    shot("home-bottom")
    swipe_down(4)
    if tap("Daily Mix"):
        shot("daily-mix")
        back()

    tap("Library")
    shot("library-tracks")
    if tap("Breakwater"):
        # Paused, because uiautomator cannot read a screen that never stops moving.
        time.sleep(2)
        shell("input keyevent KEYCODE_MEDIA_PAUSE")
    shot("library-playing")
    for tab in ["Albums", "Artists", "Genres", "Folders", "Playlists"]:
        if tap(tab):
            shot(f"library-{tab.lower()}")
    swipe_right_on_tabs()
    if tap("Albums") and tap("Glass Coast"):
        shot("album")
        swipe_up()
        shot("album-scrolled")
        back()
    swipe_right_on_tabs()
    if tap("Artists") and tap("Halden"):
        shot("artist")
        back()

    if tap("Search"):
        shot("search-empty")
        shell("input text gl")
        shot("search-results")
        back()
        back()

    tap("Home")
    if tap("Now Playing.*"):
        shot("player", 2)
        if tap("Open Lyrics"):
            shot("player-lyrics", 2)
            tap("Close Lyrics")
        if tap("Open Queue"):
            shot("player-queue")
            back()
        back()

    tap("Inspect")
    shot("inspect")
    tap("Home")
    time.sleep(1)
    shot("home-played")
    if tap("Your Stats"):
        shot("stats")
        back()
    if tap("Settings"):
        shot("settings")
        for page in ["Appearance", "Audio & Playback|Audio &amp; Playback", "Library & Folders|Library &amp; Folders", "About"]:
            if tap(page):
                shot("settings-" + re.split(r"\W", page)[0].lower())
                back()
        back()

    open_from_another_app()
    light_theme()


def open_from_another_app():
    """Opens a song the way a file manager does, and reads its cover the way a car does."""
    rows = shell("content query --uri content://media/external/audio/media --projection _id:title")
    song = re.search(r"_id=(\d+), title=Glass Coast", rows)
    if song is None:
        missing.append("sample song")
        return
    shell(f"am start -W -a android.intent.action.VIEW -t audio/flac --grant-read-uri-permission "
          f"-d content://media/external/audio/media/{song.group(1)} -n {PACKAGE}/.MainActivity")
    time.sleep(3)
    shell("input keyevent KEYCODE_MEDIA_PAUSE")
    if find("Now Playing, Glass Coast.*") is None:
        missing.append("song opened from another app")
    cover = adb("exec-out", "content", "read", "--uri", f"content://{PACKAGE}.artwork/track/{song.group(1)}")
    if not cover.startswith(b"\xff\xd8"):
        missing.append("cover for media browsers")
    shot("opened-file")


def light_theme():
    if tap("Settings") and tap("Appearance") and tap("Light"):
        shot("light-appearance")
        back()
        back()
        shot("light-home")
        tap("Library")
        shot("light-library")
        if tap("Now Playing.*"):
            shot("light-player", 2)
            back()
        tap("Home")


def tablet():
    shell("wm size 800x1280; wm density 160; settings put system accelerometer_rotation 0; settings put system user_rotation 1")
    time.sleep(4)
    shot("tablet-home", 2)
    if tap("Library"):
        shot("tablet-library")
    if tap("Now Playing.*"):
        shot("tablet-player", 2)
        back()


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    shell("settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
    for permission in ["READ_MEDIA_AUDIO", "POST_NOTIFICATIONS", "BLUETOOTH_CONNECT"]:
        shell(f"pm grant {PACKAGE} android.permission.{permission}")
    shell(f"am start -W -n {PACKAGE}/.MainActivity")
    time.sleep(8)
    walk()
    log = shell("logcat -d -v time '*:W'")
    crashed = f"Process: {PACKAGE}" in shell("logcat -d -b crash")
    (OUT / "logcat.txt").write_text(log, encoding="utf-8")
    # Last, because the emulator itself can die when its screen changes size.
    tablet()
    crashed = crashed or f"Process: {PACKAGE}" in shell("logcat -d -b crash")
    print("missing labels:", missing)
    if not log:
        print("the emulator stopped before the crash log could be read")
    sys.exit(1 if crashed or not log else 0)
