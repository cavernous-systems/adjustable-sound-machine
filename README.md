# Adjustable Sound Machine

A sleep sound machine for Android. Every sound is generated on the phone, so nothing loops and nothing is downloaded.

Adjustable Sound Machine is a new app built on the sound engine from [ChromaDoze](https://github.com/pmarks-net/chromadoze) by Paul Marks.

## Install

[Download the newest version](https://github.com/cavernous-systems/adjustable-sound-machine/releases/latest/download/sound-machine.apk) on your phone and open it. Android will ask you to allow installs from your browser. New versions install over the old one and keep your sounds.

## What it does

- **Named presets and favorites.** Ten sounds are built in, and you can save as many of your own as you like.
- **Cycling.** Pick several sounds. The app rests on each one for 1 minute to 2 hours, then blends into the next over 5 seconds to 5 minutes.
- **Node editor.** Drag 32 nodes to shape a sound, from 100 Hz at the bottom of the screen to 20 kHz at the top. A drag can move one node or pull its neighbors along.
- **Volume swell.** Makes a sound rise and fall like waves.
- **Media controls** in the notification shade and on the lock screen, plus a home screen widget and a quick settings tile.
- **Gradual on and off.** Sound fades in and out over 2 seconds, or anywhere from 1 second to 1 minute.
- **Steady volume.** Notification sounds play over the noise and don't turn it down. It still goes silent for calls and alarms.

It needs Android 8.0 or newer.

## Building

You need JDK 17 or newer and the Android SDK.

    ./gradlew testDebugUnitTest assembleDebug

The app is written to `app/build/outputs/apk/debug/app-debug.apk`. The GitHub workflow in `.github/workflows/build.yml` tests and builds the app on every push and attaches the APK to the run.

### Releasing

Raise `versionCode` and `versionName` in `app/build.gradle`, add a section for the new version to `CHANGELOG.md`, and push to `main`. The workflow publishes the signed app as a GitHub release.

### Signing

Android only installs an update if it is signed with the same key as the installed app. The workflow signs the app when the repository has two secrets:

- `KEYSTORE_BASE64`: a PKCS12 key file, encoded with `base64 -w0`. The key's alias must be `sound-machine`.
- `KEYSTORE_PASSWORD`: the password for that file.

Without them, it builds a debug app with a temporary key.

## Where things are

| Path | Contents |
| --- | --- |
| `net/pmarks/chromadoze` | ChromaDoze's sound engine, nearly unchanged. `NoiseEngine` is the way in. |
| `adjustablesoundmachine/Mixer.kt` | Blends between sounds by running two engines at once |
| `adjustablesoundmachine/PlaybackService.kt` | Background playback, media controls, and the cycle timer |
| `adjustablesoundmachine/SoundStore.kt` | All app state and saving |
| `adjustablesoundmachine/Presets.kt` | The built-in sounds |
| `adjustablesoundmachine/ui` | The screens |

On the phone the app is called Sound Machine.

## License

GNU General Public License v3. See `LICENSE` and `NOTICE`.
