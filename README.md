# MugenX

A multiplatform media app for **Android** (phones, tablets, TV) and **desktop** (Linux, Windows,
macOS). It aggregates content from extensible sources, plays it with a full-featured player and
keeps your library in one place, built in Kotlin with Compose Multiplatform and Material 3
Expressive.

**MugenX ships no scraper providers.** The bundled example source uses a legitimate
public API (archive.org); everything else comes from plugins you choose to install. Descriptions,
cast and episode details of every title come from TMDB; covers are the provider's own, with
TMDB's as the fallback for a title that has none. See the legal notes
in *Settings › About › Legal notes*.

## What it does

| Area | In short | Guide |
| --- | --- | --- |
| **Extensions** | Add repositories, install provider plugins, keep them updated, turn sources on or off and set their options | [docs/EXTENSIONS.md](docs/EXTENSIONS.md) |
| **Player** | Gestures, sources and quality, subtitles, skip intro, auto-play, PiP and Cast, mini player | [docs/PLAYER.md](docs/PLAYER.md) |
| **Library** | Saved titles and categories, new-episode updates, downloads, history and stats (in Settings), AniList, MyAnimeList, Kitsu and Simkl, backups | [docs/LIBRARY.md](docs/LIBRARY.md) |
| **Watch together** | Rooms to watch in sync with friends, through a free Cloudflare Worker you host | [docs/WATCH_TOGETHER.md](docs/WATCH_TOGETHER.md) |
| **Cloud sync** | Library, progress, settings and plugins in sync across devices, through your own Google Drive, WebDAV server or Supabase project | [docs/CLOUD_SYNC.md](docs/CLOUD_SYNC.md) |

Also included:

- **Home** with a featured banner, the sections of the selected source and your own rows: *Continue
  watching*, *New episodes*, *Airing today* and *Plan to watch*. Rows can be
  reordered, hidden, renamed and added.
- **Search** across every enabled source at once, with suggestions, recent searches, voice search
  (Android) and filters by source and content type. It also finds people: directors, actors, voice
  actors and writers, with the titles they worked on ([guide](docs/EXTENSIONS.md#search-by-person)).
- **Release calendar** with the week's episodes, airing times and countdowns.
- **Home screen widgets** on Android: Continue watching, New episodes and Release calendar.
- **Title details**: plot, cast, score, recommendations, seasons and episodes with watched state,
  dubbed/original versions, and *Migrate to another provider* when a source stops working.
- **Personalization**: dynamic color, theme color, dark mode and pure black (OLED), grid or rows,
  poster size, expressive shapes for the photos of people; English, Italian, German, Spanish and French; DNS over HTTPS.
- **Profiles**: everyone at home gets their own library, progress and history, with or without
  Cloud sync ([guide](docs/CLOUD_SYNC.md#profiles)).
- **Keyboard shortcuts** on desktop, listed in *Settings › Keyboard shortcuts* (or press F1).
- **App updates**: when a newer version is out, the app offers it at startup and in *Settings › App
  updates*, shows what is new and installs it. The check can be turned off there. Android phones and
  tablets can also share the installed app as an APK.
- **App log viewer** in *Settings › Advanced*.

## Your data stays yours

There are no MugenX accounts and no shared servers. Library, progress and settings live on the
device. The two online features, *Watch together* and *Cloud sync*, run on services **you** create
on free plans (Cloudflare for the rooms; Supabase, a WebDAV server or Google Drive for the sync), and both are optional.

## Getting started

1. **Install** the app from the [latest release](https://github.com/FabioFapi/MugenX/releases/latest):
   the APK on Android, or the package for your OS on desktop (`.msi`/`.exe`
   on Windows, `.dmg` on macOS, `.AppImage` on Linux). On Linux make the AppImage executable
   (`chmod +x mugenx-linux-x86_64.AppImage`), keep it in a folder you can write to so that it can
   update itself, and open it once: it adds itself to the applications menu, and does so again if you
   move it. Install `libmpv2` (or VLC) from your distribution to play videos. Windows and
   macOS packages already include the player library.
2. **Add sources**: *Settings › Extensions › Add repository*, paste a repository URL and install the
   providers you want ([guide](docs/EXTENSIONS.md)).
3. **Optional**:
   - connect **AniList**, **MyAnimeList**, **Kitsu** or **Simkl** in *Settings › Account*
     ([guide](docs/LIBRARY.md#anilist-myanimelist-kitsu-and-simkl));
   - set up **Cloud sync** in *Settings › Account › Cloud sync* ([guide](docs/CLOUD_SYNC.md));
   - set your **rooms server** in *Settings › Watch together* ([guide](docs/WATCH_TOGETHER.md));
   - choose a folder for **automatic backups** in *Settings › Backup and restore*.

The ⓘ button at the top of *Settings › Account* and *Settings › Watch together* opens the same
setup guides inside the app.

## Platforms

| | Android | Desktop |
| --- | --- | --- |
| Player | Media3 ExoPlayer, Cast, picture-in-picture, media notification | libmpv (VLC as fallback), mini player across tabs |
| Downloads | Progressive, HLS and DASH | Progressive files (mp4, mkv…) and HLS |
| Background jobs | Run even with the app closed | Run while the app is open |
| Input | Touch, D-pad on Android TV | Mouse and keyboard |

## Build from source

Requires JDK 17+ and the Android SDK.

```bash
./gradlew :androidApp:assembleDebug     # Android APK
./gradlew :desktopApp:run               # run the desktop app
./gradlew desktopTest :desktopApp:test  # tests
```

A few optional keys in `local.properties` turn on features in your own builds: a TMDB key
(`tmdb.apiKey=…`) for descriptions, cast and episode details, a MyAnimeList client ID
(`mal.clientId=…`, an app without secret and with redirect URL `mugenx://myanimelist`) to connect
MyAnimeList, a Simkl client ID (`simkl.clientId=…`, an AUTH V2 app of type *Mobile, desktop & browser
apps*) to connect Simkl. Google Drive needs `google.clientId=…` and `google.clientSecret=…`, an OAuth client of
type *TVs and Limited Input devices* in a project with the Google Drive API enabled. That file is never committed.

## Create a provider

Anyone can write a provider for MugenX. [MugenX-SampleProvider](https://github.com/FabioFapi/MugenX-SampleProvider) is a complete, working one to
read, run and copy: it uses every part of the provider API and comes with tests and a workflow that
publishes the plugin for Android and desktop. Its
[step-by-step guide](https://github.com/FabioFapi/MugenX-SampleProvider/blob/main/docs/CREATE_A_PROVIDER.md) goes from a provider that plays one
video to a published one. To try it in the app, add this repository in *Settings › Extensions*:

```
https://raw.githubusercontent.com/FabioFapi/MugenX-SampleProvider/builds/repo.json
```

## Changelog

Every version has its own [release](https://github.com/FabioFapi/MugenX/releases) with notes and
packages; the notes of all of them are in [CHANGELOG.md](CHANGELOG.md).

## Privacy

No ads, no analytics, no server of the app: the [privacy policy](docs/privacy/en.md) says what stays
on your device and which services the app talks to.

## License

MugenX is free software under the [GNU General Public License v3.0](LICENSE): you can use, study,
change and share it, and what you distribute must stay under the same license, with its source code.
It comes with no warranty.
