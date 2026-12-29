<p align="center">
  <img src="ZalithLauncher/src/main/ic_launcher-playstore.png" width="120" alt="Vitrum Launcher">
</p>

# Vitrum Launcher

**Unofficial modified version of [Zalith Launcher 2](https://github.com/ZalithLauncher/ZalithLauncher2)**, based on release 2.9.3.
Not made, endorsed or supported by the Zalith Launcher team. Please don't report Vitrum bugs to them.

## Alpha

Vitrum is in early testing, so expect bugs. Not in yet:

- **Microsoft accounts** are off. Offline and Ely.by accounts work, but most big servers only let Microsoft accounts in.
- **YouTube searches** are limited to 100 a day for everyone together. The Minecraft topics do not count as searches, and your own free key in Settings → Videos lifts the limit.
- **AI crash analysis** shares a Gemini free-tier daily limit across everyone. Your own free key in Settings → Launcher lifts that.

Please report bugs in the [issues](https://github.com/MysteriousGUYBruh/Vitrum-launcher/issues), with your phone, Android version, Minecraft version and the log.

## Changes from upstream (December 2026)

**Liquid glass UI**
- Cards, lists and the top bar refract the launcher background at their edges. Off / Lite / Full in Settings → Launcher.
- Only the edges of a surface run the lens shader, the rest is one tinted copy of a shared pre-blurred image of at most 512 px. Each surface has its own display list, so scrolling does not redraw card contents.
- Full steps down to Lite by itself if the GPU cannot keep up.
- A still wallpaper is generated from the theme colors when no background is set.
- Dialogs, menus and navigation pills are glass as well.
- Cards bend and glow under the finger, and buttons give way like jelly: they stretch towards the finger and spring back.
- The pill of a tab bar or page list can be pulled along as a lens. It magnifies what is below and bends it at the edge, with a shader on Android 13 and newer. Switches and sliders have knobs that turn into glass while they are held.
- GIF and animated WebP backgrounds are decoded off the main thread, and the screen is redrawn only when there is a new frame. A picture or GIF can also be put on the home page as a banner.
- The in-game menu shows the running game through its glass. It copies the game as a 256 px thumbnail up to 10 times a second (3 on Lite), less often on slow devices, and only while the menu is open.

**In-game menu**
- Tabs for Game, Music and Booster, with a status strip for FPS, memory, battery and time. It follows the interface style: glass, or a desktop window in the Prism-inspired one.

**Interface styles**
- Below Android 12, where there are no colors from the wallpaper, the first start draws Urban Ash or Mistwave at random. A color picked by hand is never touched.
- Settings → Launcher → Interface style switches between liquid glass and a fan-made desktop style with a toolbar, grouped instances and an action sidebar. That style is inspired by the layout of Prism Launcher. It uses none of its code, icons or artwork and is not affiliated with it.
- The desktop style can be recolored: ten themes, and accent, window, instance list and text on their own, with a picker or a hex code. Colors that would make something unreadable are corrected.

**Weather**
- A snow or rain effect can be turned on over the launcher at any time of year, apart from the festival calendar: Settings → Launcher → Weather effect. It uses the same particle engine as the festival snow.

**Turbo mode** (experimental, Settings → Booster)
- The stutter of Minecraft comes mostly from Java stopping the game to tidy up its memory. With Java 17 or newer and at least 2 GB for the game, Turbo uses Shenandoah, which does that while the game goes on. If the game fails to start with it twice in a row, the usual G1 is taken again by itself.
- The thread that draws goes before those that build chunks.
- Game files that have not changed since the last check are not read again, and Java loads classes without verifying them, which takes about a fifth less time.
- Asks for higher clocks earlier, the fastest refresh rate and Android's loading boost, frees memory before the start, and keeps more translated shaders.
- Lies on top of the other settings: turned off, everything is as before. After an unexplained crash the crash page offers to play without it.

Measured with Minecraft 1.20.1 on a 2-core PC without a graphics chip, limited to 60 FPS, flying over new land, average of two runs. A phone will show other numbers:

| | Performance profile | Turbo |
|---|---|---|
| 1% low | 20 FPS | 48 FPS |
| Slowest frame | 83 ms | 30 ms |
| Frames over 50 ms in 85 s | 25 | 0 |

**Frame generation**
- Shows generated pictures between the frames of the game, for example 60 on the screen with 30 drawn. No mod needed, so it works with vanilla and every loader. Off by default, in Settings → Booster and in the in-game menu. The idea comes from [Mine Frame Gen](https://modrinth.com/project/rGvQvLJm), the code is Vitrum's own.
- *Light* blends two frames, which costs little and leaves a shadow behind fast movement. *Smooth* looks for where each part of the picture has moved to and shifts it halfway, so the picture stays sharp and the hotbar stands still. It needs more of the graphics chip.
- The multiplier is *1.5×*, *2×*, *3×* or *Auto*. On a 60 Hz screen the first three make 60 out of 40, 30 or 20 drawn frames. The game draws no more than that, so the pace is even and the phone stays cooler. *Auto* draws up to half and fills up the screen with up to four pictures for each frame.
- The controls react a little later, least with 1.5× and most with 3×. It is worth it below about 45 FPS, not above.
- Needs a renderer that draws with OpenGL ES through EGL, like MobileGlues, and Minecraft older than 26.3. Vulkan mods and Zink through OSMesa are not supported. Where it cannot work, the game is presented as usual.

**In-game display**
- *Normal* shows FPS and memory in the menu button. *Advanced* is a bar with GPU model, renderer, CPU and GPU usage, power, frame rate, frame graph, memory, CPU temperature and battery. Each of them can be switched off, and the bar can be moved and made more or less transparent, in Settings → Launcher below the interface style. Touches go through it.
- CPU usage is that of the game. Many phones do not let apps read GPU usage or CPU temperature, the settings say so.

**Performance mods**
- One tap in Settings → Booster adds what exists on Modrinth for the chosen version: Sodium or Embeddium, ImmediatelyFast, Entity Culling, More Culling, FerriteCore and Lithium, with everything they need. A launcher cannot change how the game talks to OpenGL or Vulkan, these mods can: in the same test they cut the draw calls from about 64 to 14 per frame.
- Mods that are there already stay as they are, a second renderer is never added, and a new mod that would keep the game from starting is taken out again.

**Booster**
- Power saver, Balanced and Performance set resolution, frame limit, refresh rate and JVM tuning together. Your own values are kept as *Custom*. Also in the in-game menu.
- The frame limit is enforced where frames are presented, so it works with every renderer and game version.
- Clean memory frees the launcher's caches and, up to Android 13, cached apps. Newer versions of Android do not allow the latter.
- Optional helpers: fewer frames while the phone is hot or its battery nearly empty, cleaning memory when it runs short, and light game graphics that give your own values back when turned off.
- The game draws only 10 FPS while it is not on the screen. Can be turned off.
- Average, 1% low and slowest frame in the in-game menu, and what holds the game back: the processor or the graphics chip. It is read from how much of a frame the drawing thread computes itself, with OpenGL and Vulkan alike.
- *Auto resolution* lowers the resolution while the game is slow. Every step has to prove itself: if it does not bring more frames, it is taken back. While the processor is known to be the limit, it does not even try.
- The *speed test* measures the modes one after the other in the player's own world and recommends one, or says that the processor is the limit.
- A mode can belong to a single version. The shared one comes back afterwards.
- How long the battery lasts at the current pace, when the phone gets hot, and a warning before it does.
- *Last game*: average and 1% low FPS, battery used and highest temperature of the latest game, to see what a changed setting did.

**Mod check, crash helper and bad mod finder**
- Off by default, in Settings → Launcher. Leave it off with Sinytra Connector or Kilt, where mods for another loader or version are there on purpose. Without it the launcher neither checks the mods nor offers to look for a bad one, and the crash page still explains what happened.
- Before the game starts, the mods are read and compared: missing or outdated dependencies, mods for another loader or Minecraft version, doubled mods, mods that exclude each other. What was read is remembered, so this takes no time when nothing has changed.
- *Fix it for me* gets the right files from Modrinth. A file is only installed if its hash is right and it really is the mod that was asked for. Replaced mods are turned off, not deleted.
- After a crash, the log and the crash report are read, and the page says in plain words what happened, with a button for the fix: missing mods, memory, Java version, broken files, renderer, or the mod whose code was running.
- The bad mod finder does what is otherwise done by hand: it starts the game with half of the mods until the broken one is left, keeps mods together with what they need, and turns everything back on afterwards. Worlds are moved out of the way while it runs, because a world loses what came from a mod if it is opened without it.
- An optional *Analyze crash with AI* button on the crash page sends the log to Google Gemini and shows the cause and a fix in plain words. It runs only on a tap, the offline helper still works without it, and your own Gemini key can be entered in Settings → Launcher.

**Videos**
- A page of its own in Settings → Videos and a tab in the in-game menu, for YouTube.
- Minecraft by default, in topics: movies, hardcore, mods and builds, from channels that make them all the time. Everything else can be searched for, or opened by its link.
- Videos play in YouTube's official embedded player, ads included, with its own controls and full screen in the launcher. Above the game they have a movable window in two sizes. The picture stays visible while a video plays, and it pauses when leaving, as YouTube requires. Not affiliated with YouTube.
- The lists need a free [YouTube Data API v3](https://console.cloud.google.com/apis/library/youtube.googleapis.com) key, built in or entered on the page. A topic is kept for twelve hours, so it costs next to nothing.

**Music**
- Songs from [Audius](https://audius.co), where artists publish music for free streaming: search, tap, and they play without a window. No key needed. Songs that an artist does not offer to every app are left out. Not affiliated with Audius.
- Pick songs from the list and keep them in a library together with your own files. Works in the launcher and in the game menu.
- Radio stations from the open [Radio Browser](https://www.radio-browser.info) directory, with the current song where the station tells it. No key, and they keep playing in the background.
- A player for your own files.
- Songs stored on the phone, listed without copying them.
- Music without a picture (Audius, radio, songs from the phone and own files) has a slim movable bar above the game. Closing it does not stop the music.
- Audius, radio and songs from the phone keep playing during the game, behind other apps, with the screen off and after the launcher was closed, with controls in the notification and in the in-game menu. Stations that drop out are reconnected.

**Controls**
- The default control layout is a beginner-friendly Pojav-style set by Farzx (modified), with the mouse key added. The original Zalith layout is bundled as *Vitrum (Classic)* and can be picked in Settings → Controls.
- A mouse key for control layouts switches between moving a pointer and touching directly, as in Zalith Launcher 1. The default layout has one, and the in-game menu adds it to others.
- A tap on a hotbar slot is held for a moment before release, so a single tap selects the slot every time. A zero-length press was sometimes dropped by the game, which is why switching a slot used to take several taps.

**Worlds**
- One tap saves a world as a zip file, in the folder and format of Minecraft's own backups. Restoring saves the current state first.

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
- Search, downloads and modpacks work out of the box. Mods, resource packs, shaders, worlds and modpacks are found and installed in the launcher, with a warning if a mod is made for another loader.
- Files whose authors turned off third-party distribution come straight from CurseForge's file servers, also for mods inside modpacks.
- You can enter your own CurseForge API key in Settings → Launcher to use instead of the built-in one. It is checked with CurseForge, kept on the device and sent to nobody else.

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
| `YOUTUBE_API_KEY` | `.youtube_api.txt` | Videos without a key of one's own. Google allows 100 searches a day for the key as a whole, shared by everyone who uses the build |
| `GEMINI_API_KEY` | `.gemini_api.txt` | AI crash analysis. A Gemini free-tier key, shared by everyone who uses the build |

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
