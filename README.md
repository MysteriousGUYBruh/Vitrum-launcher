# Vitrum Launcher

**Unofficial modified version of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2)**, based on release 2.9.3.
Not made, endorsed or supported by the Zalith Launcher team. Please don't report Vitrum bugs to them.

## Changes from upstream (December 2026)

**Liquid glass UI**
- Cards, lists and the top bar refract the launcher background at their edges. Off / Lite / Full in Settings → Launcher.
- One shader pass per surface, reading one shared pre-blurred image of at most 512 px. No live blur.
- A still wallpaper is generated from the theme colors when no background is set.

**Performance**
- Performance profile in Settings → Game: G1 tuning for Java 8–25 chosen by measuring stalls, skipped if you select your own collector.
- *Performance* also reports render-thread CPU time to Android's performance hint API (Android 13+).
- The launcher frees its image caches while the game runs. Android's performance game mode is supported.

**CurseForge**
- Files whose authors disabled third-party distribution are never downloaded. The launcher opens their CurseForge page instead, also for mods inside modpacks.

**Removed**
- Sponsor pop-ups, sponsor list and effects, and the updater, which would have offered the official APK.
- Unused charset tables. Festival effects are off by default. The 3D player model can be turned off.

## Building

JDK 21, Android SDK 37.2, NDK 25.2.9519653 and 27, Rust with `cargo-ndk`.

```bash
# your own signing key
keytool -genkeypair -keystore ZalithLauncher/fork_release.jks -alias fork -keyalg RSA -keysize 3072 -validity 10950
echo -n PASSWORD > .store_password.txt
echo -n PASSWORD > .key_password.txt

./gradlew ZalithLauncher:assembleRelease -Darch=arm64
```

Optional keys, as environment variables or files in the project root:

| Variable | File | Needed for |
|---|---|---|
| `OAUTH_CLIENT_ID` | `.oauth_client_id.txt` | Microsoft sign-in |
| `CURSEFORGE_API_KEY` | `.curseforge_api.txt` | CurseForge downloads |

### On GitHub

Actions → *Build APK* → *Run workflow* builds the arm64 APK. Repository secrets it reads:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 fork_release.jks` |
| `STORE_PASSWORD`, `KEY_PASSWORD` | the passwords of that keystore |
| `CURSEFORGE_API_KEY`, `OAUTH_CLIENT_ID` | optional, see above |

Without `KEYSTORE_BASE64` it builds a debug-signed APK.

`./gradlew ZalithLauncher:testDebugUnitTest --tests '*RenderTest'` draws the real screens into `ZalithLauncher/build/screens`.

## License

[GPL-3.0](LICENSE) with the additional terms of the upstream project. Copyright © 2025–2026 MovTery and contributors; changes © 2026 Meatguy.
Upstream readme and third-party notices: [docs/upstream](docs/upstream/README_EN_US.md).
