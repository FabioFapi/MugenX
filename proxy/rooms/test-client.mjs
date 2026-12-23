// Checks a deployed (or local) rooms Worker end to end: creates a room, connects a host and a
// guest, and verifies that the host's state reaches the guest and the guest's request reaches
// the host, then that the room closes with its host. Needs Node 22+ (built-in WebSocket).
//
//   node test-client.mjs https://composestream-rooms.<account>.workers.dev
//   node test-client.mjs https://composestream-rooms.<account>.workers.dev/<ACCESS_KEY>   (private server)
//   node test-client.mjs http://127.0.0.1:8787                       (with `wrangler dev`)
//   node test-client.mjs http://127.0.0.1:8787 --grace               (with `wrangler dev --var HOST_GRACE_MS:1500`)

const base = process.argv[2]?.replace(/\/$/, "");
if (!base) {
  console.error("Usage: node test-client.mjs <BASE_URL, plus /ACCESS_KEY on a private server>");
  process.exit(1);
}
const wsBase = base.replace(/^http/, "ws");

function connect(code, params) {
  const ws = new WebSocket(`${wsBase}/rooms/${code}?${new URLSearchParams(params)}`);
  const inbox = [];
  const waiters = [];
  ws.addEventListener("message", (e) => {
    const msg = JSON.parse(e.data);
    const i = waiters.findIndex((w) => w.type === msg.type);
    if (i >= 0) waiters.splice(i, 1)[0].resolve(msg);
    else inbox.push(msg);
  });
  const next = (type) => {
    const i = inbox.findIndex((m) => m.type === type);
    if (i >= 0) return Promise.resolve(inbox.splice(i, 1)[0]);
    return new Promise((resolve, reject) => {
      waiters.push({ type, resolve });
      setTimeout(() => reject(new Error(`Timed out waiting for "${type}"`)), 5000);
    });
  };
  const opened = new Promise((resolve, reject) => {
    ws.addEventListener("open", resolve);
    ws.addEventListener("error", () => reject(new Error("WebSocket connection failed")));
  });
  return { ws, next, opened, send: (m) => ws.send(JSON.stringify(m)) };
}

const health = await fetch(`${base}/health`);
console.log("health:", health.status, await health.text());

const created = await fetch(`${base}/rooms`, { method: "POST" });
if (created.status !== 201) throw new Error(`Room creation failed: ${created.status} ${await created.text()}`);
const { code, hostToken } = await created.json();
console.log("room created:", code);

const host = connect(code, { clientId: "host-1", name: "Host", token: hostToken });
await host.opened;
const hostWelcome = await host.next("welcome");
console.log("host welcome, isHost =", hostWelcome.isHost);

host.send({ type: "load", providerId: "demo", itemId: "ep-1" });
host.send({ type: "state", positionMs: 12_000, playing: true, speed: 1 });

const guest = connect(code, { clientId: "guest-1", name: "Guest" });
await guest.opened;
const guestWelcome = await guest.next("welcome");
console.log("guest welcome, isHost =", guestWelcome.isHost, "| stored load:", guestWelcome.load?.itemId, "| stored state:", guestWelcome.state?.positionMs);

const t = Date.now();
guest.send({ type: "ping", t });
const pong = await guest.next("pong");
console.log("ping round trip:", Date.now() - t, "ms, server time offset ≈", pong.serverTime - (t + Date.now()) / 2, "ms");

host.send({ type: "state", positionMs: 15_000, playing: false, speed: 1 });
const relayed = await guest.next("state");
console.log("guest received host state:", relayed.positionMs, "playing =", relayed.playing);

guest.send({ type: "request", action: "play" });
const request = await host.next("request");
console.log("host received guest request:", request.action, "from", request.from);
guest.send({ type: "chat", text: "ciao", name: "Guest" });
const chat = await host.next("chat");
console.log("host received guest chat:", chat.text, "from", chat.from);
guest.send({ type: "status", itemKey: "demo/ep-1", positionMs: 15_000, playing: false, buffering: false, ready: true });
const status = await host.next("status");
console.log("host received guest status: ready =", status.ready);

const closedFor = (peer) => new Promise((resolve) => peer.ws.addEventListener("close", (e) => resolve(e.code)));
const rejoin = async (roomCode) => {
  const late = connect(roomCode, { clientId: "late-1", name: "Late" });
  return late.opened.then(() => { late.ws.close(); return true; }, () => false);
};

let grace = true;
if (process.argv.includes("--grace")) {
  const room = await (await fetch(`${base}/rooms`, { method: "POST" })).json();
  const join = async (params) => {
    const peer = connect(room.code, params);
    await peer.opened;
    await peer.next("welcome");
    return peer;
  };
  const firstHost = await join({ clientId: "h", name: "Host", token: room.hostToken });
  const waiting = await join({ clientId: "g", name: "Guest" });
  firstHost.ws.close();
  await waiting.next("hostLeft");
  const backHost = await join({ clientId: "h", name: "Host", token: room.hostToken });
  const early = await Promise.race([waiting.next("close").then(() => true, () => false), new Promise((r) => setTimeout(() => r(false), 2500))]);
  const gone = closedFor(waiting);
  backHost.ws.close();
  await gone;
  const reopened = await rejoin(room.code);
  console.log("host back in time keeps the room:", !early, "| host gone closes it:", !reopened);
  grace = !early && !reopened;
}

guest.send({ type: "close" });
guest.send({ type: "ping", t: 1 });
await guest.next("pong");
const guestClosed = closedFor(guest);
host.send({ type: "close" });
await guest.next("close");
const closeCode = await guestClosed;
const stillOpen = await rejoin(code);
console.log("host closes the room: guest disconnected with", closeCode, "| code still works:", stillOpen);

const leaveRoom = await (await fetch(`${base}/rooms`, { method: "POST" })).json();
const leaver = connect(leaveRoom.code, { clientId: "h", name: "Host", token: leaveRoom.hostToken });
await leaver.opened;
const left = connect(leaveRoom.code, { clientId: "g", name: "Guest" });
await left.opened;
leaver.ws.close(1000, "Left");
await left.next("close");
console.log("host leaving closes the room too");

const ok =
  hostWelcome.isHost && !guestWelcome.isHost && guestWelcome.load?.itemId === "ep-1" &&
  relayed.positionMs === 15_000 && request.from === "guest-1" && chat.text === "ciao" && status.ready && grace &&
  closeCode === 4001 && !stillOpen;
console.log(ok ? "\nALL CHECKS PASSED ✅" : "\nSOMETHING IS WRONG ❌");
process.exit(ok ? 0 : 1);
