# 6chan for Android

<img src="img/org-banner.png" alt="banner">
<img src="img/Android.png" width="250px" height="250px" alt="Android"><img src="img/android_banner.png" width="700px" alt="android banner">

> [!WARNING]
> This is an early **beta** project, bugs and crashes can occur, and updates happen alot.

A native Android client for **6chan**. It is a pure API consumer: every board,
thread, post and image is loaded from (and sent to) the main 6chan app over
HTTP. No business logic is duplicated on the device.

## Tech stack

| Layer         |                                    Choice                                    |
|---------------|------------------------------------------------------------------------------|
| UI            | Jetpack Compose + Material 3 Expressive (BOM `2026.11.01`)                   |
| Architecture  | MVVM: `ViewModel` + `StateFlow` + repository                                 |
| DI            | Hilt (`2.60.1`) via KSP                                                      |
| Networking    | Retrofit `3.0.0` + OkHttp `5.5.1` + kotlinx.serialization                    |
| Images        | Coil 3 (`coil-compose` + `coil-network-okhttp`)                              |
| Settings      | Jetpack DataStore (Preferences)                                              |
| Widget        | androidx.glance `1.2.0` (`glance-appwidget` + `glance-material3`)            |
| Build         | AGP `9.5.3` (built-in Kotlin), Gradle `9.9.3`, Kotlin `2.4.21`, KSP `2.3.14` |

Minimum SDK 26 (Android 8.0), target SDK 36, compile SDK 37.2 (Android 17 -
the newest Compose libraries require at least 37.1).

## Project structure

```txt
app/src/main/java/com/sixchan/client/
├── SixChanApp.kt                  # @HiltAndroidApp entry point
├── MainActivity.kt                # single activity + deep links (sixchan://…)
├── data/
│   ├── api/
│   │   ├── Models.kt              # Board / Thread / Post / Poll DTOs (kotlinx.serialization)
│   │   ├── SixChanApi.kt          # Retrofit interface  ← EDIT THIS to match your API
│   │   └── ApiClientHolder.kt     # per-base-URL Retrofit cache
│   ├── repository/
│   │   ├── BoardRepository.kt     # demo/live switch + list sanitization
│   │   └── DemoDataSource.kt      # built-in demo dataset (offline mode)
│   └── settings/SettingsStore.kt  # DataStore: base URL, demo switch, favorites, widget board
├── di/                            # Hilt modules (Json, OkHttp, DataStore)
├── shortcuts/ShortcutsController.kt  # dynamic launcher shortcuts
├── ui/
│   ├── theme/                     # Material 3 Expressive theme + fallback palettes
│   ├── navigation/AppNavHost.kt
│   ├── components/                # composer sheet, poll card, zoom viewer, list states
│   └── screens/                   # boards / threads / thread / settings / license
├── util/                          # formatting, error mapping, content helpers
└── widget/LatestThreadsWidget.kt  # Glance widget + Hilt entry point
```

## The API (v1, `public/api/api.php`)

The client speaks the real REST contract of the 6chan API front controller.
All endpoint paths are relative to the configured base URL (default
`http://10.0.2.2:8080/api/v1/`, i.e. a dev server on the machine hosting the
emulator); every response is an object whose first key is `ok`.

| Method |                Path                  |                        Used by                        |
|--------|--------------------------------------|-------------------------------------------------------|
| GET    | `api/v1/boards`                      | Boards screen                                         |
| GET    | `api/v1/threads?board=&page=&limit=` | Thread list, widget                                   |
| GET    | `api/v1/threads/{id}`                | Thread view (thread + posts + poll + BGM + reactions) |
| GET    | `api/v1/threads/{id}/posts?after=`   | reserved for incremental refresh                      |
| GET    | `api/v1/captcha/new`                 | composer (session cookie required)                    |
| POST   | `api/v1/threads`                     | new thread (JSON, or multipart with `image` field)    |
| POST   | `api/v1/threads/{id}/replies`        | reply (sage honored)                                  |
| POST   | `api/v1/polls/{id}/vote`             | toggle-style poll vote (`{option_id}`)                |

Writes run the full gauntlet (ban check, token bucket, tripcode, captcha,
automod, robot9k, plugin chain), so the composer fetches a captcha first and
sends `captcha_token` / `captcha_answer` with every write; the shared OkHttp
client keeps the session cookie. Error responses carry machine-readable codes
(`captcha_failed`, `blocked_by_automod`, `r9k_duplicate`, `blocked_by_plugin`,
`thread_locked`, `banned`, `rate_limited`, `invalid_poll`, `upload_error`,
...) that the client phrases into human messages.

Media: every v1 media object carries a raw MinIO `url` (often
`localhost:9000`, unreachable from a phone) and an `api_url`
(`/api/v1/media/{key}`, served as a 302 presigned redirect or a byte proxy
with Range pass-through). The client always prefers `api_url` and rewrites
relative paths onto the configured API host. Thumbnails
(`thumb_api_url`), NSFW blur previews (`nsfw_preview_api_url`) and audio
sidecars (`meta_api_url` - title/artist/cover/lyrics/LRC for the future music
player) follow the same pattern.

Polls: `poll` objects carry `voted` (that you voted, never which option -
the check mark is remembered client-side), `closed`, `closes_at` and options
with `{id, label, votes}`.

All model fields are optional/nullable with defaults and unknown JSON keys are
ignored, so small differences in your server's responses degrade gracefully.
**If the contract moves, only `data/api/SixChanApi.kt` and `data/api/Models.kt`
need to change** - the repository, ViewModels and UI are built on top of them.

### Robustness notes

- Lists coming from the API are de-duplicated by id, and list screens use
  composite keys, so a server that echoes a thread summary *and* its OP with
  the same id can never crash the UI with "key was already used" (this was a
  real crash in 0.1.0 when opening a thread).
- Board slugs are URL-encoded when they travel in navigation routes, so
  exotic slugs cannot break route matching.
- Timestamps accept ISO-8601 strings, epoch seconds or epoch milliseconds.

## Getting started

### Android Studio

1. Open the `SixChan` folder (Android Studio Ladybug+ with AGP 9 support).
2. Let it sync - the embedded JetBrains Runtime (JDK 21) is used by default,
   which is all AGP needs (minimum JDK 17).
3. Run the `app` configuration on a device or emulator.

### Command line

```bash
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew installDebug           # install on the connected device
./gradlew assembleRelease        # needs a signing config (see below)
```

### JDK notes (Java 26)

The wrapper pins **Gradle 9.9.3**, which supports running on JDK 17 through 27,
so building directly with your Java 26 installation works out of the box:

```bash
java -version   # 26.x
./gradlew assembleDebug   # fine
```

If you bump versions later, keep two rules of thumb in mind:

- **Gradle**: JDK 26 requires Gradle **9.4.0 or newer** to *run*.
- **AGP**: AGP 9.x requires Gradle **9.6.0+** and JDK 17+; with AGP 9 the
  Kotlin Gradle plugin is built in (declared versions only pin the Compose
  compiler/serialization plugins), and KSP must be **2.3.1+**.

Toolchain versions live in one place: `gradle/libs.versions.toml`.

## Configuration

- **API base URL**: Settings (gear icon) → Connection. `http://` is assumed if
  no scheme is given; a trailing slash is added automatically. "Save and test"
  immediately validates the URL against `/boards`.
- **Demo data**: Settings → Demo data (or the button on the connection error
  screen). Off by default; the client is a pure API consumer.
- **Widget board**: Settings → Home screen widget. Changing it refreshes the
  widget instantly; otherwise it refreshes every 30 minutes and on tap.
- **Favorite boards**: star icon on each board card; favorites become launcher
  shortcuts (up to four).

## Connecting a real phone to a local server (ADB)

The 6chan dev server usually runs on the same machine as your IDE at
`http://localhost:8080`. `localhost` on a phone is the phone itself, so the
device needs a little help to reach your computer. The classic tool for that
is `adb` (Android Debug Bridge). Full guide:

### 1. Install ADB on Windows 11

Either via winget or scoop (PowerShell):

```powershell
winget install Google.PlatformTools

scoop install android-ctl
```

or download the zip from
<https://developer.android.com/tools/releases/platform-tools>, extract it
(e.g. to `C:\platform-tools`) and run `adb` from there. Open a **new**
terminal afterwards so `adb` is on PATH (`adb --version` to verify).

### 2. Prepare your phone

1. Settings -> About device -> tap **Version** 7 times (Developer options
   unlock) - already done if USB debugging is on.
2. Settings -> System -> Developer options: keep **USB debugging** on.
3. Also enable **Install via USB** - ColorOS (or any Android phone) needs it for `adb install`
   (it may ask you to sign in with an Oppo account; that is normal).
4. If installs still fail with `INSTALL_FAILED_USER_RESTRICTED`, turn off
   **Permission monitoring** in Developer options and retry.

### 3. Connect and authorize

Plug the phone in by USB and pick **File transfer / MTP** if a USB-mode popup
appears. Then:

```powershell
adb devices
# first time: the phone shows an "Allow USB debugging?" RSA prompt ->
# tick "Always allow from this computer" and tap Allow
adb devices
# expect:  <serial>  device
```

If the list stays empty: swap the USB cable for a data cable (charge-only
 cables carry no data), try another port, or switch the phone's USB mode to
 PTP and back.

### 4. Reach the server: `adb reverse`

`adb reverse` maps a port on the phone onto the same port on your computer,
so the app can keep using `localhost`:

```powershell
adb reverse tcp:8080 tcp:8080
```

Run this after **every** reconnect (it resets when the cable is unplugged).
Verify on the phone: open Chrome and load
`http://localhost:8080/api/api.php` - if the server answers (its usage/help
JSON or an error page), the tunnel works.

Then in the app: Settings -> Connection -> set the base URL to one of

| Base URL | When to use |
|---|---|
| `http://localhost:8080/api/v1/` | pretty routes (needs the `api-v1.conf` rewrite) |
| `http://localhost:8080/api/api.php/v1/` | PATH_INFO routing - works on stock Apache, zero config |

Hit **Save and test**; it should answer "Connection OK - N boards".

### 5. Install the APK

```powershell
adb -d -r install 6chanDebug.apk
```

`-r` reinstalls/updates over an older build without wiping app data. If you
 get a signature mismatch, uninstall first (`adb uninstall com.sixchan.client`) - that does wipe data (including your saved base URL).

### Alternatives

- **Same Wi-Fi, no cable**: find the PC's LAN IP with `ipconfig` (IPv4 of the
  Wi-Fi adapter, e.g. `192.168.1.20`) and use
  `http://192.168.1.20:8080/api/v1/` as the base URL. The first request may
  trigger a Windows Firewall prompt - allow it for private networks. Some
  routers isolate clients, which blocks this route; `adb reverse` never has
  that problem.
- **Emulator**: no adb reverse needed - the emulator already maps the host
  loopback to `10.0.2.2`, hence the app's default base URL
  `http://10.0.2.2:8080/api/v1/`.
- **Wireless debugging** (Android 11+): Developer options -> Wireless
  debugging -> Pair device with pairing code, then
  `adb pair <ip:pair-port>` and `adb connect <ip:port>`. `adb reverse` works
  over wireless ADB too.

## Release builds

`assembleRelease` is configured with R8 minification and resource shrinking
(`app/proguard-rules.pro` keeps the serialization models and the Retrofit
interface). Create your own signing config, e.g.:

```kotlin
// app/build.gradle.kts → android → buildTypes → release
signingConfigs {
    create("release") {
        storeFile = file("sixchan.jks")
        storePassword = System.getenv("KEYSTORE_PASSWORD")
        keyAlias = "sixchan"
        keyPassword = System.getenv("KEY_PASSWORD")
    }
}
```

## License

The **6chan Android** client is free software under the **GNU Affero General
Public License v3** (see the in-app license page or
<https://www.gnu.org/licenses/agpl-3.0.html>).
