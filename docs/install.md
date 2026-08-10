# Install

[← Documentation index](README.md)

## Requirements

**On the phone**

- A Galaxy Z Flip 3 (or another foldable whose cover screen is display 1)
- Android 12+ (`minSdk 31`); tested on Android 15 / One UI 7
- **Root (Magisk)** — needed to place the app on display 1, switch screen modes, and read a few sysfs
  files. Without root the dashboard cannot claim the cover screen at all.
- adb enabled (USB or wireless)

**On your computer**

- JDK 17
- The Android SDK (`compileSdk 35`, build-tools 35)
- Gradle 8.14.5 · AGP 8.13.2 · Kotlin 2.2.0 — invoked through the wrapper, downloaded automatically

## Install from scratch

```bash
git clone <repo> flipdash && cd flipdash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties     # adjust to taste
cp .fdrc.example .fdrc                     # adb serial & phone IP, or leave both blank
./fd deploy                                # build + install + launch on the cover screen
./fd ui                                    # open the settings page in a browser
```

`.fdrc` holds machine-specific settings and is never committed. Both values may be left blank: with an
empty `FLIPDASH_SERIAL` the script uses the only connected adb device, and with an empty `FLIPDASH_HOST`
it asks the phone for its own IP. Fill them in when several devices are attached, or when you reach the
phone over a VPN/tailnet. The same values also work as plain environment variables.

## What `./fd deploy` does

Four things, three of which are easy to miss if you install by hand:

1. `./gradlew :app:assembleDebug`
2. `adb install -r -g --user 0` — **`--user 0` is mandatory.** Without it the APK also lands in Samsung's
   *Dual App* user (95), and that second copy quietly polls for data and holds a wakelock of its own. The
   script also runs `pm uninstall --user 95` as a safety net.
3. Pre-granting root in `magisk.db` (`policy=2, logging=0`) — **without this the Magisk permission dialog
   appears on the broken main screen** and `su` hangs forever. `logging=0` because Magisk's log helper
   crashes on this ROM every time `su` is called.
4. `dumpsys deviceidle whitelist +id.zero.flipdash` so doze doesn't kill it.

## Autostart

`"startOnBoot": true` relies on `BOOT_COMPLETED`, which Android only sends **after the phone is
unlocked** — this app is not `directBootAware` and its storage is still encrypted before that. If your
phone auto-unlocks, that's enough; otherwise `./fd autostart install` drops in a Magisk `service.d`
script that waits for `RUNNING_UNLOCKED` as a backstop.

## Shortcut

On macOS, a `.webloc` file pointing at the settings page can sit on your Desktop for one double-click
access.

---

Next: [the settings page](settings-page.md) · [configuration](configuration.md)
