# Cloud sync

Keep library, *Continue watching*, history, settings, extension repositories and plugins the same on
all your devices (Android and desktop) signed in to the same account.

MugenX has no shared server: your data stays in a service of yours. Choose one and use it on all your
devices. Google Drive is the simplest; the same steps are in the app, with ⓘ in *Settings › Account*.

| | Google Drive | WebDAV | Supabase |
| --- | --- | --- | --- |
| What you need | A Google account | A Nextcloud or ownCloud account, a NAS, or any WebDAV server | A free project, set up once |
| Setup | A code to approve | Address, username and password | A script to run, address and key to copy |
| On a TV | Scan the QR code and enter the code on the phone | Type them with the remote | Scan the QR code with MugenX on the phone |

- [Google Drive](#google-drive)
- [WebDAV](#webdav)
- [Supabase](#supabase)
- [Moving from one service to another](#moving-from-one-service-to-another)
- [Profiles](#profiles)
- [Multiple accounts](#multiple-accounts)
- [What is synced](#what-is-synced)
- [When it syncs](#when-it-syncs)
- [Known limits](#known-limits)
- [Troubleshooting](#troubleshooting)

## Google Drive

On every device: *Settings › Account › Connect Google Drive*. The app shows a code: open
`google.com/device` (from a TV or a computer you can scan the QR code with the phone), sign in with your
Google account, enter the code and allow the access. The app connects by itself.

- The data goes to a `MugenX` folder, with one small file for each device. Do not edit those files; you
  can move the folder. The app can only use the files it creates: it cannot see the others.
- **Remove account** signs out that device only. To sign out all of them, remove MugenX from the
  [connections of your Google account](https://myaccount.google.com/connections).
- To delete the data, remove the devices first, then delete the folder: a device still connected writes
  its file again at the next sync.
- After six months without a sync Google asks to sign in again.
- If the item says *Not available in this version*, the app was built without the keys of Google.

## WebDAV

On every device: *Settings › Account › Connect WebDAV*, then enter:

- **Server address**: for Nextcloud and ownCloud the address of the site (`https://cloud.example.com`).
  For other servers the WebDAV address of an existing folder (`https://nas.example.com:5006/home`).
- **Username** and **password**. With two-step verification, create an app password in the settings
  of your server: it can also be revoked on its own.

The app creates a `MugenX` folder there, with one small file for each device. Do not edit those files.
Deleting the folder does not delete anything on your devices: they write it again at the next sync.

- The password is saved on the device, because the server asks for it at every sync.
- Use an `https://` address: with `http://` the password can be read on the network. It is
  acceptable only for a server at home.
- The server needs basic authentication (almost all have it) and, for `https://`, a valid certificate.
- On Android 17 a server at home needs the access to the local network, which the app asks for.

## Supabase

### Set up the project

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

### Connect your devices

*Settings › Account › Cloud sync*:

1. **Connect Supabase** → enter **Project URL** and **Anon key** → **Continue** (the app checks the
   project).
2. Enter email and password → **Sign in**, or **Create account** the first time.
3. On every other device (for example the PC after the phone), repeat the same steps with the same
   project and account: its data is downloaded and merged with the local one.

### Connect a TV from the phone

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

## Moving from one service to another

1. Tap **Use only on this device**: the current account is synced one last time and the data stays here.
2. Connect the new service: what is on the device is copied there.
3. On the other devices do the same: their data is merged.

Connecting the new service while another account is active switches account instead, and replaces the
data on the device ([Multiple accounts](#multiple-accounts)). What is in the old service is not deleted.

## Profiles

One account is enough for the whole home: it holds every **profile**, each with its own library and
categories, *Continue watching*, history, stats and searches. Extensions, repositories and settings
are shared, except [18+ extensions](EXTENSIONS.md#18-extensions), which each profile turns on for itself.

- Profiles work without an account too, on the device only. Once an account is connected they appear
  on every device signed in to it.
- **TV**: *Who's watching?* is shown every time the app opens. On the first start you can create a
  profile or sign in with Supabase, which downloads the ones you already have. With Google Drive or WebDAV
  create one, then connect the service in *Settings › Account*.
- **Phone and PC**: the app opens on the last profile used; change it from the top of *Settings*.
- What was on the device before profiles belongs to the first one. It can be renamed, not deleted.
- Deleting a profile deletes its data on every device of the account.
- Update the app on every device: versions without
  profiles only see and sync the first one.

## Multiple accounts

You can save several accounts, even on different projects and servers; only one is **active** at a time.

- **First account** on a device: the local data is **merged** into the account. On conflicts the
  most recent change wins; for data without its own date (settings, categories) the account wins.
- **Switching account**: the current account is synced first, then library, progress, history,
  searches, profiles, repositories and plugins on the device are **replaced** with those of the new account.
  Settings stay and are updated with the new account's. If the current account cannot be synced
  (offline), the switch is cancelled so unsent changes are not lost.
- **Use only on this device**: stops syncing; the data stays on the device.
- **Remove account**: signs out on this device; the data stays in your project, on your server or in your Drive.
- When a session expires, the account shows *Signed out: tap to sign in again*.

## What is synced

| Synced | Not synced |
| --- | --- |
| Profiles, with name, picture and the 18+ extensions choice | AniList, MyAnimeList, Kitsu and Simkl logins and release reminders (each profile has its own, on each device) |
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

No connection stays open, so it uses very little data and battery, and very little of the free quota of Supabase.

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
| *WebDAV server not reachable* | Check the address: it must be the WebDAV one, not the page you open in the browser (except for Nextcloud and ownCloud) |
| *Wrong username or password* | With two-step verification use an app password |
| *The access was not allowed* | Start again and, on the page of Google, allow the access to the files of the app |
| *No space left on the server* | Free some space: the app needs very little |
| *The current account could not be synced, so the account was not switched* | Go online, sync, then switch |

**Quick check:** add a title to the library on the phone, then open the library on the PC signed in
to the same account: the title is there. On Google Drive and WebDAV the `MugenX` folder has one file per
device; in the Supabase dashboard, **Table Editor › composestream_sync** shows one row per synced record.
