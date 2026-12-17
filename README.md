# FireflyFrp Android Client

[English](README.md) | [简体中文](README_zh.md)

Native Android client for FireflyFrp (萤火内网穿透), built with Kotlin and Jetpack Compose (Material 3). Feature parity with the desktop clients:

- Login / registration / auto-login / remembered session / logout
- Username, remaining traffic, quota, rate limit, and concurrent tunnel limit
- Tunnel list (TCP / UDP / HTTP / HTTPS) with state (online, closed, connecting, running in another client, quota exhausted, disconnected)
- Start / stop / take over / create / edit (name, local IP, port) / delete tunnels
- Quota exhaustion stops local tunnels with a clear message; a disabled account (403) logs out with a message
- HTTPS certificate validation: untrusted (e.g. self-signed) certificates prompt for confirmation and are remembered by SHA-256 fingerprint; certificates can also be pre-trusted in config
- Tapping the public address while online copies it to the clipboard
- Light / dark / follow-system theme
- Built-in modified `frpc` (FireflyFrp-Core) running as a foreground service, so tunnels keep running in the background
- Foreground notification shows remaining / total traffic, session traffic and real-time bandwidth; includes a “stop all tunnels” action
- Android 16+ Live Updates (“灵动岛”): when supported, the status bar shows real-time bandwidth and tapping/expanding it shows remaining / total traffic, session traffic and real-time bandwidth. Can be toggled in Settings → 我的 → 灵动岛 (on by default)

## Repositories

- Server: <https://github.com/qin45/FireflyFrp-Server>
- Windows client: <https://github.com/qin45/FireflyFrp-Client>
- Linux client: <https://github.com/qin45/FireflyFrp-Linux-Client>
- Android client: <https://github.com/qin45/FireflyFrp-Andriod-Client>
- Modified frp core (frps/frpc source): <https://github.com/qin45/FireflyFrp-Core>

## Configuration

The server URL is configured in `app/src/main/assets/client.config.json`, with the same fields as the desktop clients:

```json
{
  "serverUrl": "",
  "lockServerUrl": false,
  "pollIntervalSeconds": 3,
  "requestTimeoutSeconds": 10,
  "trustedCertificates": []
}
```

- `lockServerUrl = true` hides the server address field on the login screen and always uses `serverUrl`.
- `trustedCertificates` accepts SHA-256 fingerprints (with or without `:`), or certificate PEM/DER file names placed in `app/src/main/assets/`.
- HTTP (`http://`) servers are supported; HTTPS is recommended.

## Build

Requirements:

- JDK 25 (set `JAVA_HOME` or `org.gradle.java.home`)
- Android SDK with platform 37 and build-tools 36+
- Gradle dependencies are fetched from Aliyun mirrors first, with official repositories as fallback (`settings.gradle.kts`)

Two product flavors are provided:

- `standard`: generic build; server URL is configured in `app/src/main/assets/client.config.json`
- `personal`: build preconfigured for a specific server by overriding `app/src/personal/assets/client.config.json` and `app/src/personal/assets/certs/server.crt` (both gitignored so private server details never enter the repository; copy `client.config.example.json` in the same directory and fill in your own values)

```bash
./gradlew testStandardDebugUnitTest testPersonalDebugUnitTest
./gradlew assembleStandardRelease   # app/build/outputs/apk/standard/release/app-standard-release.apk (signed)
./gradlew assemblePersonalRelease   # app/build/outputs/apk/personal/release/app-personal-release.apk (signed)
./gradlew assembleDebug             # both flavors, debug-signed
```

The native `frpc` binaries (`libfrpc.so`) are bundled per ABI (arm64-v8a and x86_64) and extracted to `nativeLibraryDir` at install time so they can be executed. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for how to rebuild them.

Release builds are signed automatically when the repository root contains `keystore.properties` (kept out of git):

```properties
storeFile=signing/fireflyfrp-release.jks
storePassword=...
keyAlias=fireflyfrp
keyPassword=...
```

`assembleStandardRelease` / `assemblePersonalRelease` then output signed APKs that can be installed directly. Back up the keystore and its passwords: every future update must be signed with the same key. Without `keystore.properties` the build falls back to an unsigned release APK. Debug builds use the debug key.

## Permissions

- `INTERNET`, `ACCESS_NETWORK_STATE` — API and tunnel traffic
- `ACCESS_LOCAL_NETWORK` — Android 17+ runtime permission required to reach LAN / loopback servers (including emulator host `10.0.2.2`)
- `POST_NOTIFICATIONS` — foreground service notification
- `POST_PROMOTED_NOTIFICATIONS` — Android 16+ Live Updates (“灵动岛”)
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` — keep tunnels running in the background
- `WAKE_LOCK` — keep the CPU awake while tunnels are running

Some vendor ROMs aggressively clear background services. If tunnels disconnect in the background, disable battery optimization for FireflyFrp in system settings (shortcut available under 我的 → 电池优化).

## License

Client code is licensed under the MIT License (see [LICENSE](LICENSE)). The bundled modified `frpc` is licensed under Apache License 2.0 — see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).
