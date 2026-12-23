# Vitrum Launcher

**Unofficial modified version of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2)**, based on release 2.9.3.
Not made, endorsed or supported by the Zalith Launcher team. Please don't report Vitrum bugs to them.

## Changes from upstream (December 2026)

**Liquid glass UI**
- Cards, lists and the top bar refract the launcher background at their edges. Off / Lite / Full in Settings → Launcher.
- Only the edges of a surface run the lens shader, the rest is one tinted copy of a shared pre-blurred image of at most 512 px. Each surface has its own display list, so scrolling does not redraw card contents.
- Full steps down to Lite by itself if the GPU cannot keep up.
- A still wallpaper is generated from the theme colors when no background is set.
- Dialogs, menus and navigation pills are glass as well.
- Cards bend and glow under the finger.
- GIF and animated WebP backgrounds are decoded off the main thread, and the screen is redrawn only when there is a new frame. A picture or GIF can also be put on the home page as a banner.
- The in-game menu shows the running game through its glass. It copies the game as a 256 px thumbnail up to 10 times a second (3 on Lite), less often on slow devices, and only while the menu is open.

**In-game menu**
- Tabs for Game, Music and Booster, with a status strip for FPS, memory, battery and time. It follows the interface style: glass, or a desktop window in the Prism-inspired one.

**Interface styles**
- Settings → Launcher → Interface style switches between liquid glass and a fan-made desktop style with a toolbar, grouped instances and an action sidebar. That style is inspired by the layout of Prism Launcher. It uses none of its code, icons or artwork and is not affiliated with it.

**Booster**
- Power saver, Balanced and Performance set resolution, frame limit, refresh rate and JVM tuning together. Your own values are kept as *Custom*. Also in the in-game menu.
- The frame limit is enforced where frames are presented, so it works with every renderer and game version.
- Clean memory frees the launcher's caches and, up to Android 13, cached apps. Newer versions of Android do not allow the latter.
- Optional helpers: fewer frames while the phone is hot or its battery nearly empty, cleaning memory when it runs short, and light game graphics that give your own values back when turned off.
- The game draws only 10 FPS while it is not on the screen. Can be turned off.
- Average, 1% low and slowest frame in the in-game menu.

**Music**
- Search YouTube, pick a song from the list, and keep songs in a library together with your own files. Works in the launcher and in the game menu.
- Radio stations from the open [Radio Browser](https://www.radio-browser.info) directory, with the current song where the station tells it. No key, and they keep playing in the background.
- Songs from YouTube play in its official embedded player, ads included. The picture stays visible while it plays, as YouTube requires: in the launcher's player card, or in a small movable window above the game. Not affiliated with YouTube.
- The list needs a free [YouTube Data API v3](https://console.cloud.google.com/apis/library/youtube.googleapis.com) key, entered in the music settings or built in.
- A player for your own files.
- Radio and your own files keep playing during the game, with controls in the notification and in the in-game menu.

**Renderer**
- MobileGlues is the default for new installations.

**Accounts**
- Ely.by is built in next to offline accounts, including two-factor codes.
- Microsoft sign-in is turned off, with the reason shown, in builds without `OAUTH_CLIENT_ID`.

**Performance**
- Performance profile in Settings → Game: G1 tuning for Java 8–25 chosen by measuring stalls, skipped if you select your own collector.
- *Performance* also reports render-thread CPU time to Android's performance hint API (Android 13+).
- The launcher frees its image caches while the game runs. Android's performance game mode is supported.

**CurseForge**
- Your own API key can be entered in Settings → Launcher, no custom build needed. It is checked with CurseForge, kept on the device and sent to nobody else.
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
| `YOUTUBE_API_KEY` | `.youtube_api.txt` | Music search without a key of one's own. Google allows 100 searches a day for the key as a whole, shared by everyone who uses the build |

### On GitHub

Actions → *Build APK* → *Run workflow* builds the arm64 APK. Repository secrets it reads:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 fork_release.jks` |
| `STORE_PASSWORD`, `KEY_PASSWORD` | the passwords of that keystore |
| `CURSEFORGE_API_KEY`, `YOUTUBE_API_KEY`, `OAUTH_CLIENT_ID` | optional, see above |

Without `KEYSTORE_BASE64` it builds a debug-signed APK.

`./gradlew ZalithLauncher:testDebugUnitTest --tests '*RenderTest'` draws the real screens into `ZalithLauncher/build/screens`.

## License

[GPL-3.0](LICENSE) with the additional terms of the upstream project. Copyright © 2025–2026 MovTery and contributors; changes © 2026 Meatguy.
Upstream readme and third-party notices: [docs/upstream](docs/upstream/README_EN_US.md).
