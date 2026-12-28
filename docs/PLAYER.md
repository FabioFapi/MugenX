# Player

The built-in player plays what the providers return (HLS, DASH and progressive files) on phones,
tablets, Android TV and desktop.

| Platform | Engine |
| --- | --- |
| Android | Media3 ExoPlayer |
| Desktop | libmpv; VLC is used when libmpv is not installed |

On Linux install `libmpv2` (or VLC) from your distribution; the Windows and macOS packages already
include libmpv.

- [Controls and gestures](#controls-and-gestures)
- [Sources, quality, audio and subtitles](#sources-quality-audio-and-subtitles)
- [Screenshots](#screenshots)
- [Episodes and auto-play](#episodes-and-auto-play)
- [Skip intro, ending and recap](#skip-intro-ending-and-recap)
- [Volume](#volume)
- [Platform extras](#platform-extras)
- [Settings](#settings)

## Controls and gestures

| Gesture | Action |
| --- | --- |
| Tap | Show or hide the controls |
| Double tap left / right | Seek back / forward; more taps on the same side add time |
| Double tap in the middle | Play / pause |
| Long press | Play at 2× until released |
| Horizontal drag | Scrub |
| Vertical drag, left / right | Brightness / volume, each with its own bar |

The controls show title and episode, previous/next episode, a seek bar with the remaining time and
the intro/ending segments, a quick **+85 s** skip and a **lock** that ignores touches until you
tap *Unlock*.

On Android TV and desktop the player is driven with the D-pad or the keyboard (Space to play/pause,
arrows to seek, Esc to go back). On desktop *Settings › Keyboard shortcuts* (or F1) lists every key.

## Sources, quality, audio and subtitles

- **Source**: pick another server of the same title. If a source does not respond, the player moves
  to the next one by itself (*X is not responding: trying Y*).
- **Quality**: *Auto* or a fixed resolution.
- **Subtitles and audio**: choose the audio track and the subtitles from the source, or
  **Load from file…**. **Subtitle delay** shifts them (positive = subtitles appear later).
- **Resize**: fit, fill or zoom. **Speed**: slower or faster, with a default in the settings.
- **Screenshot**: see [Screenshots](#screenshots).
- **Sleep timer**: pause after some minutes or at the end of the episode.

## Screenshots

The camera button saves the frame on screen as a PNG, at the size of the video, with the subtitles
and without the controls. The file name has the title, the episode and the position.

- **Android phones and tablets**: in the gallery, folder `Pictures/MugenX`. Android 9 and earlier ask
  for the storage permission the first time.
- **Desktop**: in the `MugenX` folder of your pictures folder, also with **Shift+S**.

Android TV does not have the button. Protected videos and videos playing on a Cast device cannot be
captured.

## Episodes and auto-play

- The **Episodes** panel lists the season to jump to another episode.
- Near the end, a *Next episode* prompt appears with a countdown; with **Auto-play next episode**
  on, the next one starts by itself, and the next season after the last episode.
- The position is saved every few seconds: it feeds *Continue watching*, history, the watched marks
  and AniList (see [Library](LIBRARY.md)).

## Skip intro, ending and recap

For anime with data on AniSkip, **Skip intro**, **Skip ending** and **Skip recap** buttons appear at
the right time. With **Skip automatically** on, they are skipped without pressing anything.

## Volume

The volume goes past 100%, up to a boost of the player's own audio.

- **Android phones and tablets**: up to 100% the player's volume *is* the system media volume, and
  the volume keys move it in small steps without the system panel; past 100% the boost applies and
  ends when the player closes. Android TV keeps the system volume keys.
- **Desktop**: the app's own volume, saved between sessions, never the system mixer. A volume
  slider and a mute button are in the controls.

## Platform extras

**Android**

- **Picture-in-picture**: leaving the app while a video plays keeps it in a small window.
- **Google Cast** to a TV or speaker.
- Media notification and headset controls.
- **External player**: open videos in another app instead of the built-in player.
- Closing the player stops playback; the position is saved.

**Desktop**

- **Mini player**: the video keeps playing while you browse other tabs; expand it again from the
  mini player.
- **Full screen** with the button or the keyboard.
- **Picture-in-picture**: going to another workspace while a video plays keeps it in a small window
  above the others. Drag it to move it, drag its edges to resize it.

**Linux and Wayland**

In a Wayland session the app uses native Wayland windows, except on GNOME: there a Wayland app cannot
know its workspace nor stay above the other windows, so it runs on XWayland. To choose yourself,
start the app with `MUGENX_WAYLAND=1` (always Wayland) or `MUGENX_WAYLAND=0` (always XWayland). On
Plasma and Hyprland the app asks the desktop to put picture-in-picture in the corner, above the
other windows and on every workspace; the other Wayland desktops (Sway, niri...) have no way to do
it, so picture-in-picture does not open there.

## Settings

*Settings › Player*:

| Section | Options |
| --- | --- |
| Video | Resize mode, default playback speed, software decoding |
| Controls | Auto-play next episode, picture-in-picture, gestures, double tap to seek, seek seconds, skip automatically |
| Languages | Preferred audio and subtitle languages |
| Buffer | Buffer size (applies from the next video) |
| Subtitles | Text size and color, bold, edge, background |
| External player | Use another app (Android) |
