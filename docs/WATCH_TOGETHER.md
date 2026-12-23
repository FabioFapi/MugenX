# Watch together

Watch the same title in sync with friends. The **host** decides what plays; everyone else follows
play, pause, seeks, speed and episode changes.

Each device plays the video by itself: only small messages (what plays, position, play/pause) go
through a **rooms server**, a Cloudflare Worker that you publish yourself on Cloudflare's free plan.
MugenX has no shared server.

- [Who needs what](#who-needs-what)
- [Host your rooms server](#host-your-rooms-server)
- [Create a room](#create-a-room)
- [Join a room](#join-a-room)
- [During playback](#during-playback)
- [Private server (access key)](#private-server-access-key)
- [Limits](#limits)
- [Troubleshooting](#troubleshooting)

## Who needs what

| You want to… | You need |
| --- | --- |
| **Create** rooms (host) | Your own rooms server, set once in the app |
| **Join** a friend's room | Only the invite they send you |

Everyone in the room should have the **same provider** installed: guests load the title with their
own providers, and fall back to the host's stream when that fails.

## Host your rooms server

Once, about 5 minutes, with a free [Cloudflare](https://dash.cloudflare.com/sign-up) account. The
server is ready-made: you publish your own copy of it, nothing to write.

### The files

Everything is in [`proxy/rooms/`](../proxy/rooms/):

| File | What it is |
| --- | --- |
| [`src/index.js`](../proxy/rooms/src/index.js) | The Worker: one room per Durable Object, relays the sync messages |
| [`wrangler.toml`](../proxy/rooms/wrangler.toml) | Its configuration: name, Durable Object binding, free-plan storage |
| [`test-client.mjs`](../proxy/rooms/test-client.mjs) | Optional check of a published server |

You can change the Worker name in `wrangler.toml` (`name = "composestream-rooms"`); the rest works
as it is.

### Option A: one click

[![Deploy to Cloudflare](https://deploy.workers.cloudflare.com/button)](https://deploy.workers.cloudflare.com/?url=https://github.com/FabioFapi/MugenX/tree/main/proxy/rooms)

Sign in to Cloudflare, confirm, and wait for the deploy: the page shows the address of your server
(`https://composestream-rooms.<your-account>.workers.dev`). Go to the last step below.

### Option B: from a terminal

Needs [Node.js](https://nodejs.org).

1. Download the `proxy/rooms` folder (or the whole repository).
2. In a terminal:

   ```bash
   cd proxy/rooms
   npx wrangler login      # opens the browser to sign in to Cloudflare
   npx wrangler deploy     # prints https://composestream-rooms.<your-account>.workers.dev
   ```

3. Optional check, it must end with `ALL CHECKS PASSED`:

   ```bash
   node test-client.mjs https://composestream-rooms.<your-account>.workers.dev
   ```

### Last step: in the app

*Settings › Watch together › Rooms server*: paste the address, tap **Check**, then save.

To update the server later, deploy again (option A: push to the repository copy Cloudflare created
for you; option B: run `npx wrangler deploy` again).

## Create a room

1. *Settings › Watch together*: enter **Your name**, choose **Create**, tap **Create room**.
   Without a rooms server set, **Create** says so and points to *Rooms server*.
2. Tap **Copy** (puts the invite on the clipboard, the button says *Copied* for a moment) or
   **Share** and send it to your friends (chat, mail…). The invite looks like
   `https://<server>/rooms/K7P2QX`.
3. Start an episode: everyone in the room starts it too.

While you are in a room, a pill with the room code and the number of people appears above the mini
player; tap it to open the room panel. In the player, the people icon in the top bar opens it too.

### The room panel

- **Top**: the connection (*Connected*, or *Reconnecting…* with a spinner), the room code, **Copy**
  and **Share**, and **Leave room**. If you are the host and others are in the room, leaving asks
  for confirmation: the room closes for everyone.
- **Status card**: one line that says what the room is doing: waiting for someone, loading the
  episode, the host is away, what is playing, or, if you are watching something else, a
  **Watch with the room** button.
- **Chat** tab: the messages (consecutive lines from one person show the name once), the reactions
  and the field to write, which stay at the bottom. A badge shows unread messages while the tab is
  not open.
- **People** tab: everyone in the room with an avatar (initials, the same color on every device),
  a star on the host, and, for the host, how each guest is doing. The host also finds here the
  **Guests can control playback** switch; a guest sees whether they can.

## Join a room

1. *Settings › Watch together* (or the people icon in the player).
2. Enter **Your name**, choose **Join**, paste the invite in **Invite or room code** (the clipboard
   icon pastes it for you) and tap **Join**. The field says at once whether it is a valid invite
   (*Room K7P2QX*) or not; **Join** stays off until it is.

No server setup is needed to join. If you type only the code, the app uses the rooms server set in
your own settings.

## During playback

- **The host controls playback.** Position, play/pause and speed are sent at every change and every
  few seconds. A guest that drifts plays slightly faster or slower until it is back in step
  (invisible, no stall); only a large gap (a seek, a late join) makes it jump, once.
- **Everyone starts together.** After the host changes episode or seeks, the room waits paused
  until every guest is ready at the same point (*Waiting for …* at the top), up to 20 s for an
  episode and 8 s for a seek, then everyone starts at the same moment. The host can press play to
  start without waiting.
- **The host sees how each guest is doing** in the *People* tab of the room panel: in sync, how
  many seconds behind or ahead, loading, or watching something else.
- The player's loading indicator is hidden while in a room.
- **Chat and reactions**: the *Chat* tab has the messages and one-tap reactions (👍 😂 😮 😢 ❤️ 🔥),
  which float up on everyone's screen. New messages show briefly at the top and as a badge on the
  room button while the panel is closed.
- **If the host leaves**, the room closes for everyone: guests are taken out of it, the video they
  were watching with the room stops (their progress is saved) and the code no longer works. Closing
  the desktop app counts as leaving. If the host only loses the connection, or the app is killed,
  the room waits 30 s for them and then closes. Needs a rooms server deployed with the current
  `src/index.js`, and the current app on every device (see *Host your rooms server*).
- **Guests can control playback** only if the host turns that option on (*People* tab). Their
  commands then become requests the host applies for everyone; otherwise they are undone with
  *Only the host controls playback*.
- Auto-play of the next episode and automatic intro skip are off for guests: the host decides.
- If a guest opens something else, the room shows *You are not watching what the room is watching*
  with a **Watch with the room** button.
- The connection recovers by itself; if the room no longer exists, the app says so.

## Private server (access key)

Without a key, anyone who knows your server address can create rooms on it. To restrict it, add a
secret named `ACCESS_KEY` with a long random string (for example from `openssl rand -hex 24`):

- **Dashboard**: Cloudflare › *Workers & Pages* › your rooms Worker › *Settings › Variables and
  Secrets* › *Add* › type **Secret**, name `ACCESS_KEY`.
- **Terminal**: `npx wrangler secret put ACCESS_KEY` from `proxy/rooms`.

The address to enter in the app becomes `https://…workers.dev/<ACCESS_KEY>`. Note that invites
contain the server address, so whoever receives an invite can also create rooms on your server.

To remove the key, delete the secret (dashboard, or `npx wrangler secret delete ACCESS_KEY`).

## Limits

- At most **12 people** per room; messages up to 16 KB.
- A room closes with its host; one nobody is connected to is deleted after 6 hours at most.
- On Cloudflare's free plan, going over the daily quota stops the server until the next day, with no
  costs.

## Troubleshooting

| Message | What to do |
| --- | --- |
| *Set your rooms server first* | Only to create rooms: host a server (above) and enter its address |
| *Cannot reach the rooms server* | Check the address (and the access key, if you set one) with **Check** |
| *The server does not answer like a rooms server* | The address is not a rooms Worker, or the key is missing |
| *Room not found: check the code* | The host closed the room or left, or the code/invite is wrong |
| *The room is full* | 12 people already in the room |
| *Cannot play the room's episode* | Install the same provider as the host |
| *Leave the room to change server* | Leave the room first |
