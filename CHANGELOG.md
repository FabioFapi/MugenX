# Changelog

## 1.1.0

- Settings, General: the new Show 18+ extensions switch. It is off by default: extensions marked 18+ and their titles are hidden from Home, search, library and history, without deleting anything, until you turn it on. Each profile has its own choice.
- Player: the new camera button saves the frame on screen as a picture, with its subtitles and without the controls, in the gallery on phones and tablets and in the pictures folder on computers (Shift+S).
- Settings, Account: the new Kitsu account, next to AniList and MyAnimeList. Its list is in the library, the title page edits status, episodes and score, and episodes are marked there once watched.
- Settings, Account: the new Simkl account, which follows films and series as well as anime. Connect it by approving a code on simkl.com, also from a TV with the QR code. Its list is in the library, the title page edits it, and films and episodes are marked there once watched.
- Settings, Account: cloud sync can also use Google Drive. Approve a code with your Google account, also from a TV: the data goes to a MugenX folder, and the app cannot see your other files.
- Settings, Account: cloud sync can also use a WebDAV server, such as Nextcloud, ownCloud or a NAS, instead of a Supabase project. Enter address, username and password: there is nothing to set up.
- Title page: Share now sends a MugenX link. Whoever opens it finds the title in their own sources, or can get the app.
- Computers: the switch that keeps the app running after closing the window is now in Settings, General, with a clearer name: Keep running in the background.
- Linux: on Wayland the app now uses native Wayland windows instead of XWayland. GNOME stays on XWayland, where picture-in-picture can follow you between workspaces.
- Linux: on KDE Plasma, full screen no longer turns itself off after two seconds.
- Linux: on Wayland, picture-in-picture opens in the corner, above the other windows and on every workspace, on KDE Plasma and Hyprland, and can be resized from every edge.
- Linux: the AppImage adds itself to the applications menu the first time it is opened, with its icon also in the taskbar of KDE Plasma. If you move the file, open it once from the new place to update the menu.
- Linux: opening and saving files uses the file window of your desktop.
- Android: three widgets for the home screen, in the colors of the app. Continue watching resumes a video with a tap, New episodes lists the series you follow that have some, and Release calendar shows day by day what comes out in the next two weeks.
- Android: new episodes are also found by the background check when the app is closed. Before, it could run before the extensions were ready and find nothing.
- Android: the Cast button in the player no longer closes the app.
- Android: scanning the QR code to connect a TV no longer closes the app.
- Calendar: anime sources that publish no calendar now show the anime of the week found in their catalog, not only the ones you follow or on their Home, with the airing time.
- Settings, About: the new What's new page lists the changes of every version, and the privacy policy says what stays on the device and which services the app talks to.
- Settings, About: who created the app, with links to the source code on GitHub, the contributors and the license.
- Title data: what the app keeps from TMDB takes less than half the space.
- Title page: when the TMDB reviews do not arrive, they are asked again instead of staying hidden until the app is restarted.
- Title data: backgrounds and missing covers in lists are checked again once a month, and a title whose TMDB page was deleted is matched again by itself.
- Ratings: a title now has the same score everywhere, so it no longer changes after opening its page.
- Android extensions: films and series are no longer all labeled Anime. The type comes from what the extension says and, on the title page, from TMDB, so the search filters, scores, reviews and Simkl also work for them.
- Settings, Appearance: choose whether anime use the AniList score, the MyAnimeList score or the average of both. The page of an anime starts from that choice and can switch to the others. Anime no longer use the score and the reviews of TMDB, which only gives the scores of their single episodes, and films and series only use that one.

## 1.0.1

- Search: type the name of a director, an actor, a voice actor or a writer to find them, for films, series and anime. Their page lists their titles, by role and starting from the best known; choose one and the app looks for it in your sources.
- Title page: who directed or created the title is shown, and directors, cast and voice actors open their own page.
- The photos of people (search, cast, reviews, rooms) have expressive shapes, one for each person. Settings, Appearance, Expressive photo shapes turns them back into circles.
- Home: the new Customize Home page, opened from the source button or from Settings, Appearance, reorders, hides and renames the rows and adds any category of the source as a section. The choices are kept for each source and are part of Cloud sync and backups.
- Catalog: on phones and computers, a category can be added to Home from its own page.
- Home: new rows with your own titles, from every source: New episodes, Airing today and Plan to watch.
- Home: Android extensions show more sections, up to six genres, also when the extension lists its genres in a menu. Popular is now a top 10 on phones, tablets and computers.
- Home: only the selected source is loaded, and the lower sections load as you scroll.
- Home: the sections of Android extensions no longer repeat the name of the source.
- Calendar: when nothing has been found after 25 seconds, a message says so and offers to try again. What arrives later is still shown. An empty week can be tried again too.
- Desktop: opening the app while it is still running in the background shows that window again, instead of starting another copy.
- Linux: on Wayland, picture-in-picture plays smoothly, shows its buttons and can be moved and resized.
- Linux: with mpv installed, HDR videos keep their colors instead of looking washed out, and play in 4K up to 60 fps with less work for the processor.
- Linux: with the AppImage, links that open the app (repositories, logins) also work while it is closed.
- Cloud sync and backups: picture-in-picture is now a choice of each device, no longer shared between phone and computer.

## 1.0.0

First public release, for Android phones, tablets and TV, and for Windows, macOS and Linux.

- Extensions: add repositories, install providers and keep them up to date.
- Player: source and quality selection, subtitles, skip intro and auto-play, plus Cast and picture-in-picture on Android.
- Library: a redesigned page on phones and tablets, with categories, filters, downloads, history and new-episode updates.
- Search, catalog and release calendar across your sources.
- Watch together: watch in sync with friends. The room closes for everyone when the host leaves.
- Profiles and Cloud sync: a separate library for everyone at home, synced through your own Supabase project.
- AniList and MyAnimeList support.
- App updates: a notice at startup when a new version is out, and a check in the settings.
- Available in English, Italian, German, Spanish and French.

## 0.1.0

- First version with in-app updates, full and automatic backups, and a splash screen.
