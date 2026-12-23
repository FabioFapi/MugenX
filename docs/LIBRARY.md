# Library

The **Library** tab keeps everything you watch: the titles you save, new episodes of your series
and your downloads. Optionally it follows your AniList and MyAnimeList lists, and everything can be
backed up. On a computer, a tablet and a TV the sections, statuses and categories are in a column on
the left.

- [Saved](#saved)
- [Updates](#updates)
- [History and stats](#history-and-stats)
- [Downloads](#downloads)
- [Continue watching and watched episodes](#continue-watching-and-watched-episodes)
- [AniList and MyAnimeList](#anilist-and-myanimelist)
- [Backup and restore](#backup-and-restore)

## Saved

- **Add to library** from a title's page and pick a status: *Watching*, *Plan to watch*, *On hold*,
  *Completed*, *Dropped*.
- **Categories**: create, rename and delete your own categories from the library, then add titles to
  them from their page.
- **Search in library**, and **Random title** when you cannot choose.
- **Change a title** without opening it: long press its poster (or right click on desktop) for its
  status, its categories and *Remove from library*.

On a phone everything scrolls together: the sections, **New episodes** of your series, then your
titles with a chip for each status and how many titles it has. Scrolling back up brings a small bar
with the current filter, search and random title. **Filters and order** (the sliders icon, or the
name of the filter in the small bar) has everything else in one place:

- **Sort** by recently added, title or status;
- **Status** and **Categories**, with *Manage categories*;
- **List**: your **Local** library, or the list of a linked AniList or MyAnimeList account;
- **View**: grid or rows, for the library only.

## Updates

Saved series you are watching, planning or holding are checked for new episodes every few hours
(**Check for new episodes**), with a notification. The **Updates** tab lists them; **Check now**
runs the check immediately, **Mark all as seen** clears the list.

On Android the check also runs with the app closed; on desktop, while the app is open.

## History and stats

*Settings › Stats and history* has two tabs:

- **Statistics**: total time watched (with how many episodes, movies and titles), episodes and
  movies finished, titles in progress, what you played in the last 7 days; then your activity:
  time watched each day of the last 30 days, days in a row with something watched (and your
  best streak), the last 7 days against the 7 before, your favourite day and time of day; and
  the five most watched titles with their share of the time (a row opens the title).
  Time counts what you actually watch, rewatches included, not skipped parts. Before this version
  only positions were saved: that earlier time is estimated from them, on the day each title was
  last played.
- **History**: the **Incognito mode** switch (no positions, history or *Continue watching* are
  saved while it is on), then what you watched by day. Episodes of a series watched back to back
  are one row: expand it to see each episode. A row opens the title. Remove a row with a swipe
  (Android) or its cross (desktop, TV), with *Undo*; **Clear history** is in the ⋮ menu. Watched
  episodes stay marked either way.

## Downloads

- **Download episode** or **Download season** from the title's page; downloaded episodes play
  offline.
- The **Downloads** tab shows progress, pause/resume, multiple selection and deletion, plus the
  storage used and free.
- *Settings › Downloads and storage* sets the number of parallel downloads, Wi-Fi only, the automatic
  download of new episodes and the removal of watched ones.

| | Android | Desktop |
| --- | --- | --- |
| Formats | Progressive, HLS and DASH | Progressive files (mp4, mkv…) and HLS (best quality with its audio tracks; AES-128 streams included); no DASH |

## Continue watching and watched episodes

- The player saves the position every few seconds: *Continue watching* on Home resumes from there.
  Removing a title from *Continue watching* keeps its progress and watched episodes.
- On a title's page, mark an episode **as watched / unwatched**, or **Mark previous as watched**.
- Episodes show runtime, *Filler* marks, watched state and resume position.

## AniList and MyAnimeList

Connect your [AniList](https://anilist.co) or [MyAnimeList](https://myanimelist.net) account in
*Settings › Account*:

- **Android**: sign in in the browser tab that opens, and you are back in the app.
- **Desktop**: sign in in the browser, then copy the address of the page it redirects to (it starts
  with `mugenx://`) and paste it in the app.

Then:

- **Update progress on AniList** / **on MyAnimeList** marks each episode there after you watch it
  (titles with an id of that site).
- From a title's page, edit status, episodes watched and score, or remove it from your list.
- Browse the list from the Library.

## Backup and restore

*Settings › Backup and restore*:

- **Backup** exports library, progress, settings, extensions and search history to a JSON file.
  **Restore** imports it; missing plugins are downloaded again.
- **Automatic backup**: choose a frequency (daily or weekly) and a folder; the last 10 backups are
  kept. **Back up now** runs one immediately.
- The player volume and the AniList account belong to the device and are not in backups.

To keep devices in sync continuously instead, use [Cloud sync](CLOUD_SYNC.md).
