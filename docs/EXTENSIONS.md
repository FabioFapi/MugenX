# Extensions

MugenX does not include content sources of its own: you add them as **providers**. A provider
searches a site or service, lists its titles and episodes and returns the videos to play. Providers
come from **repositories**: a repository is a URL that lists the plugins it publishes.

Providers decide which titles exist and play them; what you see about a title (background, title,
description, genres, cast, seasons and episode names, pictures and plots) comes from
[TMDB](https://www.themoviedb.org) in the app language, whichever provider it is from. The cover is
the provider's own: TMDB's only stands in for a title whose provider gives none. TMDB never
adds titles: lists show only what your providers return, except the
[titles of a person](#search-by-person). Ratings and reviews of anime stay those of
AniList and MyAnimeList. If a title is tied to the wrong TMDB page, open it and choose
**⋮ › Change TMDB match**: search TMDB and pick the right one, or keep the source's own data. Without
a TMDB key (builds made from source without `tmdb.apiKey`) the providers' data is shown.

- [Add a repository](#add-a-repository)
- [Browse a repository and install providers](#browse-a-repository-and-install-providers)
- [Filters](#filters)
- [Updates](#updates)
- [Manage providers](#manage-providers)
- [Compatibility](#compatibility)
- [Safety](#safety)
- [Create your own provider](#create-your-own-provider)

## Add a repository

*Settings › Extensions* → **Add repository** (the + button):

1. Paste the repository **Manifest URL** (`https://…`).
2. Optionally give it a **Name**, then confirm.

You can also open a `mugenx://repo?url=…` link: the app opens *Extensions* and asks *Add this
repository?*.

On Android TV, typing a URL is slow: add the repository from the phone or the computer with
[Cloud sync](CLOUD_SYNC.md) on, and it appears on the TV too.

## Browse a repository and install providers

*Settings › Extensions* opens on the list of your **Repositories**: for each one you see how many
plugins it offers, how many of them are installed and how many have an update (a repository that
cannot be read says so). Tap a repository to open its page:

- **Installed**: the plugins installed from this repository, with their switch, options and
  update/uninstall buttons (see [Manage providers](#manage-providers)).
- **Available**: the plugins the repository offers that are not installed yet. Tap the download
  button to install one, or tap the row to see version, author, size, language, content types and
  the provider API version it targets, then install it.

On the page of a repository you can search by name, author or description, refresh the repository
(↻) and remove it (🗑: plugins already installed stay installed, but no longer get updates from it).
Above the repositories, **Installed plugins** gathers every installed plugin whatever repository it
came from, which is also where a plugin of a repository you removed stays reachable.

Installed providers immediately feed Home, Search, Calendar and the details screens.

When a source publishes no calendar, the app builds one from the series you follow and the ones on the
source's Home. For an anime source it also takes from AniList what airs in the week and looks for it in
the source: the first time the week fills up over some seconds, then what was found is remembered. The
times are those of the original broadcast, so the source may add the episode later, and dubbed versions
are not listed.

## Search by person

Search also finds **people** by name or surname: directors, actors, voice actors and writers.

- Open a person to see all their titles, the best known first. The chips show one role at a time
  (directing, acting, voice acting, writing…), and the page opens on what they are known for.
- The same page opens from the title details: tap a director, a member of the cast or, for anime, a
  character to see their Japanese voice actor.
- This list comes from TMDB (films and series) and AniList (anime), not from your providers, so it can
  include titles that none of them has. When you choose one, the app looks for it in every enabled
  source: with one match it opens straight away, with more you choose where, with none you can search
  by hand under another title.

Every person has a photo shape of their own, the same on every page. For round photos turn off
**Settings → Appearance → Expressive photo shapes**.

Without a TMDB key only the people and titles of AniList are found.

## Filters

The filter button next to the search field opens a sheet with the filters of the page:

- **Status**: all, installed, not installed or with updates (not on *Installed plugins*).
- **Language**: one or more languages ("Multilingual" is for extensions that cover several).
- **Type**: one or more content types (movies, series, anime…).
- **Format**: MugenX plugins or Android extensions (APK), when the repository has both.
- **Show 18+ plugins**: turn it off to hide the plugins marked as adult. It is there only when
  [18+ extensions](#18-extensions) are on.

Filters apply while the sheet is open and the button at the bottom shows how many plugins are left.
The filters that are on appear as chips under the search field: tap one to remove it. Search and
filters start empty every time a page is opened.

## 18+ extensions

Extensions marked as adult by their repository, or by the extension itself, are hidden until you turn on
**Settings → General → Show 18+ extensions**. While it is off:

- their sources are not used by Home, search, the catalog and the calendar;
- the titles saved or watched from them are left out of the library, history, stats and *Continue
  watching*, and new episodes are not announced. Nothing is deleted: they come back when you turn it on;
- the plugins are not listed in *Extensions*, where a note says how many are hidden.

Each profile has its own choice, which is part of backups and Cloud sync. It is not protected by a
password. The mark belongs to the whole extension: a source that mixes adult and other titles is hidden
entirely if it is marked, and adult titles of a source that is not marked are still shown. Downloaded
videos stay in the downloads list.

## Updates

- An installed plugin shows *Update available* when a repository publishes a newer version:
  **Update** one plugin or **Update all** (on a repository page it updates the plugins of that page).
- **Update plugins automatically** checks the repositories periodically and installs compatible new
  versions, with a notification.
- After restoring a backup, or on a new device with [Cloud sync](CLOUD_SYNC.md), missing plugins
  are downloaded again from their repository.

## Manage providers

On each row of **Installed** (in a repository page or in *Installed plugins*):

- **Switch**: turns the source on or off without uninstalling it.
- **Options** (⚙, when the provider has some): settings it exposes, for example a preferred server
  or language.
- **Update** / **Uninstall**: the button shown when a newer version is available, or the bin.
- **Check providers** (next to *Update all*): runs a quick test on each source and shows under its
  name how many results it returned, to find the ones that stopped working.

A plugin that could not be loaded at startup (for example after an app update) shows the reason under
its name.

The Home source is picked from the source button on Home. When a title's source stops working,
open the title and use **Migrate to another provider** to find it on another source while keeping
it in your library.

### What Home shows

Home shows the sections of the source you picked, and only that source is asked for them. The first
ones load at once, the others as you scroll down. Around them are rows made of your own titles, from
every source; each one appears only when it has something in it:

- **Continue watching**: what you started.
- **New episodes**: saved series with episodes released since you last opened them. They come from the
  periodic check (*Library › Updates*), and leave the row when you open the title.
- **Airing today**: today's episodes of the series you are watching, from the source's calendar or, when
  it has none, from AniList or TMDB. It covers up to 20 series.
- **Plan to watch**: the last titles you saved with that status.

### Customize Home

Open the source button on Home and choose **Customize Home** (also in *Settings › Appearance*). There you
can:

- **Reorder** the rows by dragging their handle; on TV, with the up and down arrows.
- **Hide** a row with its switch, and **rename** the sections of the source with the pencil.
- **Add section**: pick any category of the source's catalog, for example a genre or a year. On phones and
  computers a category open in the catalog also has its own **Add to Home** button.
- **Reset to defaults** with the button at the top.

Order, names and added sections are kept for each source. Hiding one of your own rows (*Continue
watching*, *New episodes*, *Airing today*, *Plan to watch*) applies to every source. The choices belong to
the profile, and are part of backups and Cloud sync.

If an extension update removes a category you added, its row disappears from Home and the page says that
the source no longer offers it.

### What Home shows for an Android extension

An Android extension only tells the app a title, a link and a cover for each entry, and usually has
just two lists (*popular* and *latest*). To give Home more than that, the app reads the filters the
extension already has and adds a few shelves of its own, up to six genres (**Action**, **Comedy**...)
and **Movie**, each one ordered by the extension's *popularity* option (or *most viewed*) when it has
one. Year, score and banner images come from the usual metadata lookup, like for any other source.

- Shelves are picked by name from the extension's genre and format filters, in the language the
  extension uses; if it has none that match, Home just shows *Popular* and *Latest*.
- On phones, tablets and computers, *Popular* is shown as a top 10. Its **See all** arrow, like the one
  of every other shelf, opens the full list and keeps loading more pages.
- Home shows the shelves as they load, in the same order, so a slow source does not hold back the
  others.

## Compatibility

| Message | Meaning |
| --- | --- |
| *Not installable: plugin for provider version X, this app uses Y* | The plugin and the app target different provider API versions: update the plugin or the app |
| *Not available on PC* | The repository publishes the plugin only for Android; it can be installed once the repository adds a desktop build |
| *Not installable: the repository provides no executable file* | The entry lists no file to download |
| *Plugin in a format this app cannot run* | The repository lists plugins made for another format: they cannot be installed |

A plugin that was installed and becomes incompatible after an app update is set aside at startup,
with the reason shown in *Extensions*.

## Safety

Installing a provider **downloads and runs its code** with the same permissions as the app. MugenX
cannot verify what that code does: install only from repositories you trust. The app asks for
confirmation before every installation.

Which providers you install, and what content you access through them, is your responsibility: see
*Settings › About › Legal notes*.

## Create your own provider

[MugenX-SampleProvider](https://github.com/FabioFapi/MugenX-SampleProvider) is a working provider to copy, with a
[step-by-step guide](https://github.com/FabioFapi/MugenX-SampleProvider/blob/main/docs/CREATE_A_PROVIDER.md) from the first
lines to publishing it.
