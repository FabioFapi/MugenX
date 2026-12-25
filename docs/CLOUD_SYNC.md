# Cloud sync (Supabase)

Keep library, *Continue watching*, history, settings, extension repositories and plugins the same on
all your devices (Android and desktop) signed in to the same account.

MugenX has no shared server: you use **your own Supabase project** on the free plan, and enter its
address and public key in the app. Your data stays in your project.

- [Set up the Supabase project](#set-up-the-supabase-project)
- [Connect your devices](#connect-your-devices)
- [Profiles](#profiles)
- [Multiple accounts](#multiple-accounts)
- [What is synced](#what-is-synced)
- [When it syncs](#when-it-syncs)
- [Known limits](#known-limits)
- [Troubleshooting](#troubleshooting)

## Set up the Supabase project

Once, a few minutes.

The setup script is ready-made: you run it in your own project, nothing to write.

| File | What it is |
| --- | --- |
| [`proxy/supabase/schema.sql`](../proxy/supabase/schema.sql) ([raw](https://raw.githubusercontent.com/FabioFapi/MugenX/main/proxy/supabase/schema.sql)) | Creates the sync table, its security rules (every user sees only their own rows) and the "last change wins" trigger |

1. Create a free project on [supabase.com](https://supabase.com).
2. Open the [SQL Editor](https://supabase.com/dashboard/project/_/sql/new) (pick your project), paste
   the whole script and press **Run**. The in-app guide (ⓘ in *Settings › Account*) also has a
   button to copy it. Running it again is harmless.
3. **Authentication › Sign In / Providers › Email**: keep email and password sign-in on.
   - With **Confirm email** on, new accounts must be confirmed from the email before signing in. If
     the project is only for you (and your family) you can turn it off.
   - To keep strangers out: create the users from **Authentication › Users › Add user** and turn off
     **Allow new users to sign up**.
4. **Project Settings › API** (or *API Keys*): copy the **Project URL** (`https://<ref>.supabase.co`)
   and the **anon** / **publishable** key. It is a public key: without signing in it gives no access
   to any data.

> **Never use the `service_role` / secret key in the app.**

## Connect your devices

*Settings › Account › Cloud sync (Supabase)*:

1. **Connect Supabase** → enter **Project URL** and **Anon key** → **Continue** (the app checks the
   project).
2. Enter email and password → **Sign in**, or **Create account** the first time.
3. On every other device (for example the PC after the phone), repeat the same steps with the same
   project and account: its data is downloaded and merged with the local one.

### A TV, from the phone

Nothing to type with the remote, with MugenX on an Android phone on the same Wi-Fi:

1. On the TV choose **Sign in with Supabase** (first start) or *Settings › Account › Connect
   Supabase*: a QR code appears.
2. On the phone: *Settings › Account › Connect a TV*, scan the code. Project and email are already
   filled in if the phone is signed in. The first use downloads the scanner of Google Play services.
3. Check that both show the same **check code**, type the password, **Connect**.

The password goes straight to the TV over the home network, encrypted (AES-256-GCM) with a key that
exists only in that QR code and changes at every code; the phone does not keep it. The TV signs in
on its own, so signing out on one device leaves the other alone. On Android 17 both devices ask for
access to the local network. A phone without Google Play services can use **Type with the remote**
on the TV instead.

If the TV is *not reachable*: same Wi-Fi on both (not the guest network, which often isolates
devices), and the code still on the screen.

## Profiles

One account is enough for the whole home: it holds every **profile**, each with its own library and
categories, *Continue watching*, history, stats and searches. Extensions, repositories and settings
are shared.

- Profiles work without Supabase too, on the device only. Once an account is connected they appear
  on every device signed in to it.
- **TV**: *Who's watching?* is shown every time the app opens. On the first start you can create a
  profile or sign in with Supabase, which downloads the ones you already have.
- **Phone and PC**: the app opens on the last profile used; change it from the top of *Settings*.
- What was on the device before profiles belongs to the first one. It can be renamed, not deleted.
- Deleting a profile deletes its data on every device of the account.
- The setup script does not need to be run again. Update the app on every device: versions without
  profiles only see and sync the first one.

## Multiple accounts

You can save several accounts, even on different projects; only one is **active** at a time.

- **First account** on a device: the local data is **merged** into the account. On conflicts the
  most recent change wins; for data without its own date (settings, categories) the account wins.
- **Switching account**: the current account is synced first, then library, progress, history,
  searches, profiles, repositories and plugins on the device are **replaced** with those of the new account.
  Settings stay and are updated with the new account's. If the current account cannot be synced
  (offline), the switch is cancelled so unsent changes are not lost.
- **Use only on this device**: stops syncing; the data stays on the device.
- **Remove account**: signs out on this device; the data stays in your project.
- When a session expires, the account shows *Signed out: tap to sign in again*.

## What is synced

| Synced | Not synced |
| --- | --- |
| Profiles, with name and picture | AniList and MyAnimeList logins and release reminders (each profile has its own, on each device) |
| Library (status, date added) and categories | |
| Playback positions, *Continue watching*, history, watch stats (time per day) | Downloads and cache |
| Enabled/disabled providers | New-episode check state |
| Settings (except device ones: player volume and picture-in-picture) | Watch together settings |
| Extension repositories | |
| Installed plugins, per platform: other devices download them from their repository | |
| Recent searches and titles opened from search | |

## When it syncs

- When an account becomes active and when the app opens.
- Every 5 minutes while the app is open, to fetch changes from other devices.
- About 10 seconds after a local change (only changed records are sent). During playback the
  position is sent when you pause or stop.
- When you tap **Sync now**.

No connection stays open, so it uses very little of the free quota and of the battery.

## Known limits

- **Categories** created on two devices while offline, before they sync, can overlap: create them on
  one device and wait for the sync.
- A setting brought back to its default value is not reset on the other devices.
- Desktop installs a synced plugin only if its repository also publishes a desktop build.

## Troubleshooting

| Message | What to do |
| --- | --- |
| *Supabase project not reachable* | Check the Project URL and the anon key |
| *The sync table is missing* | Run the setup script in the project's SQL Editor |
| *Wrong email or password* | Check the credentials, or create the account |
| *Confirm your email before signing in* | Open the confirmation email from Supabase |
| *Password too weak* | At least 6 characters |
| *Too many attempts* | Wait a few minutes |
| *The current account could not be synced, so the account was not switched* | Go online, sync, then switch |

**Quick check:** add a title to the library on the phone, then open the library on the PC signed in
to the same account: the title is there. In the Supabase dashboard, **Table Editor ›
composestream_sync** shows one row per synced record.
