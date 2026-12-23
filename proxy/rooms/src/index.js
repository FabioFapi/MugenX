/**
 * ComposeStream watch-party rooms: a Cloudflare Worker with one Durable Object per room.
 *
 * Nothing about the video passes through here: clients exchange small JSON messages (what is
 * playing, position, play/pause) and each device plays the stream on its own. No accounts: a
 * client is a random clientId plus a nickname, and whoever creates a room gets a secret host
 * token that lets them reconnect as host.
 *
 * Addresses:
 *   POST /rooms                      creates a room → { code, hostToken }
 *   GET  /rooms/CODE  (WebSocket)    joins it; query: clientId, name, token (host only)
 *   GET  /health                     "ok"
 * With the optional secret ACCESS_KEY set, every address starts with /ACCESS_KEY (a private
 * server). The app is open source, so a key built into it would be public anyway: the public
 * server runs without one and relies on the limits below.
 *
 * Relay rules (enforced by the room):
 *   - the host's messages go to every guest; the last "load" and "state" are kept and sent to
 *     whoever joins later, so they start at the right episode and position;
 *   - a guest's messages go to the host only (requests: play, pause, seek...), except "chat"
 *     and "reaction", which go to everyone;
 *   - "ping" is answered by the room with "pong" and the server time (clock synchronization);
 *   - every forwarded message gets "from" (sender clientId) and "serverTime" (epoch ms).
 * Server → client messages: welcome, members, pong, hostLeft, close, error, plus the relayed ones.
 *
 * The room lives as long as its host: when the host leaves ("close", or a connection closed with
 * the reason "Left") everyone gets "close", is disconnected and the room is deleted, so its code
 * stops working. When the host only disconnects (a network blip, the app killed) guests get
 * "hostLeft" and the room closes the same way unless the host is back within HOST_GRACE_MS.
 *
 * A room with nobody connected is deleted after ROOM_IDLE_MS.
 */

import { DurableObject } from "cloudflare:workers";

const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O, 1/I
const CODE_LENGTH = 6;
const MAX_MEMBERS = 12;
const MAX_MESSAGE_BYTES = 16 * 1024;
const MAX_NAME_LENGTH = 32;
const ROOM_IDLE_MS = 6 * 60 * 60 * 1000;
const BROADCAST_FROM_GUEST = new Set(["chat", "reaction"]);
const REMEMBERED_FROM_HOST = new Set(["load", "state"]);
const HOST_GRACE_MS = 30 * 1000;
const ROOM_CLOSED_CODE = 4001;
const LEFT_REASON = "Left";

export default {
  async fetch(request, env) {
    let parts = new URL(request.url).pathname.split("/").filter(Boolean);
    if (env.ACCESS_KEY) {
      if (parts.length < 2 || !safeEqual(parts[0], env.ACCESS_KEY)) return notFound();
      parts = parts.slice(1);
    }

    if (parts.length === 1 && parts[0] === "health") return new Response("ok");

    if (parts[0] !== "rooms") return notFound();

    if (parts.length === 1 && request.method === "POST") return createRoom(env);

    if (parts.length === 2 && request.method === "GET") {
      const code = parts[1].toUpperCase();
      if (!isValidCode(code)) return notFound();
      if (request.headers.get("Upgrade") !== "websocket") {
        return new Response("Expected a WebSocket", { status: 426 });
      }
      return env.ROOMS.get(env.ROOMS.idFromName(code)).fetch(request);
    }
    return notFound();
  },
};

async function createRoom(env) {
  for (let attempt = 0; attempt < 5; attempt++) {
    const code = randomCode();
    const hostToken = randomToken();
    const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
    const res = await stub.fetch("https://room/init", {
      method: "POST",
      body: JSON.stringify({ hostToken }),
    });
    if (res.ok) return json({ code, hostToken }, 201);
    if (res.status !== 409) return new Response("Cannot create room", { status: 500 });
  }
  return new Response("Cannot create room, retry", { status: 503 });
}

export class Room extends DurableObject {
  async fetch(request) {
    const url = new URL(request.url);

    if (url.pathname === "/init" && request.method === "POST") {
      if (await this.ctx.storage.get("hostToken")) return new Response("Exists", { status: 409 });
      const { hostToken } = await request.json();
      await this.ctx.storage.put({ hostToken, createdAt: Date.now() });
      await this.scheduleCleanup();
      return new Response("ok");
    }

    const hostToken = await this.ctx.storage.get("hostToken");
    if (!hostToken) return new Response("Room not found", { status: 404 });

    const clientId = (url.searchParams.get("clientId") || "").slice(0, 64);
    const name = (url.searchParams.get("name") || "Guest").slice(0, MAX_NAME_LENGTH);
    if (!clientId) return new Response("Missing clientId", { status: 400 });
    const isHost = safeEqual(url.searchParams.get("token") || "", hostToken);
    for (const ws of this.ctx.getWebSockets()) {
      if (this.info(ws)?.clientId === clientId) closeQuietly(ws, 4000, "Replaced by a new connection");
    }
    const others = this.ctx.getWebSockets().filter((ws) => this.info(ws)?.clientId !== clientId);
    if (others.length >= MAX_MEMBERS) return new Response("Room full", { status: 403 });

    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server);
    server.serializeAttachment({ clientId, name, isHost, joinedAt: Date.now() });
    if (isHost) await this.ctx.storage.delete("closeAt");
    await this.ctx.storage.delete("cleanupAt");
    await this.updateAlarm();

    const stored = await this.ctx.storage.get(["load", "state"]);
    send(server, {
      type: "welcome",
      clientId,
      isHost,
      members: this.members(),
      load: stored.get("load") ?? null,
      state: stored.get("state") ?? null,
      serverTime: Date.now(),
    });
    this.broadcastMembers();
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws, raw) {
    const sender = this.info(ws);
    if (!sender) return;
    const size = typeof raw === "string" ? raw.length : raw.byteLength;
    if (size > MAX_MESSAGE_BYTES) return send(ws, { type: "error", reason: "too_large" });

    let msg;
    try {
      msg = JSON.parse(typeof raw === "string" ? raw : new TextDecoder().decode(raw));
    } catch {
      return send(ws, { type: "error", reason: "bad_json" });
    }
    if (!msg || typeof msg.type !== "string") return send(ws, { type: "error", reason: "missing_type" });

    if (msg.type === "ping") return send(ws, { type: "pong", t: msg.t ?? null, serverTime: Date.now() });
    if (msg.type === "close") return sender.isHost ? this.closeRoom() : undefined;

    const out = { ...msg, from: sender.clientId, serverTime: Date.now() };
    if (sender.isHost) {
      if (REMEMBERED_FROM_HOST.has(msg.type)) await this.ctx.storage.put(msg.type, out);
      this.broadcast(out, ws);
    } else if (BROADCAST_FROM_GUEST.has(msg.type)) {
      this.broadcast(out, ws);
    } else {
      for (const other of this.ctx.getWebSockets()) {
        if (other !== ws && this.info(other)?.isHost) send(other, out);
      }
    }
  }

  async webSocketClose(ws, code, reason) {
    closeQuietly(ws, 1000, "Bye");
    if (reason === LEFT_REASON && this.info(ws)?.isHost && !this.hostOnline(ws)) return this.closeRoom();
    await this.onLeave(ws);
  }

  async webSocketError(ws) {
    await this.onLeave(ws);
  }

  async alarm() {
    const now = Date.now();
    const sockets = this.ctx.getWebSockets();
    const { closeAt, cleanupAt } = Object.fromEntries(await this.ctx.storage.get(["closeAt", "cleanupAt"]));
    if (sockets.length === 0 && cleanupAt && cleanupAt <= now) {
      await this.ctx.storage.deleteAll();
      return;
    }
    if (closeAt && closeAt <= now) {
      if (!this.hostOnline()) return this.closeRoom();
      await this.ctx.storage.delete("closeAt");
    }
    await this.updateAlarm();
  }

  hostOnline(except) {
    return this.ctx.getWebSockets().some((ws) => ws !== except && this.info(ws)?.isHost);
  }

  async closeRoom() {
    const sockets = this.ctx.getWebSockets();
    await this.ctx.storage.deleteAll();
    await this.ctx.storage.deleteAlarm();
    for (const ws of sockets) {
      send(ws, { type: "close", serverTime: Date.now() });
      closeQuietly(ws, ROOM_CLOSED_CODE, "Room closed");
    }
  }

  async onLeave(ws) {
    if (!(await this.ctx.storage.get("hostToken"))) return;
    const left = this.info(ws);
    const remaining = this.ctx.getWebSockets().filter((other) => other !== ws);
    if (left?.isHost && !this.hostOnline(ws)) {
      this.broadcast({ type: "hostLeft", serverTime: Date.now() }, ws);
      if (remaining.length > 0) await this.ctx.storage.put("closeAt", Date.now() + this.hostGraceMs());
    }
    this.broadcastMembers(ws);
    if (remaining.length === 0) {
      await this.ctx.storage.delete("closeAt");
      await this.ctx.storage.put("cleanupAt", Date.now() + ROOM_IDLE_MS);
    }
    await this.updateAlarm();
  }

  hostGraceMs() {
    const configured = Number(this.env?.HOST_GRACE_MS);
    return Number.isFinite(configured) && configured > 0 ? configured : HOST_GRACE_MS;
  }

  async updateAlarm() {
    const { closeAt, cleanupAt } = Object.fromEntries(await this.ctx.storage.get(["closeAt", "cleanupAt"]));
    const next = Math.min(closeAt ?? Infinity, cleanupAt ?? Infinity);
    if (next === Infinity) await this.ctx.storage.deleteAlarm();
    else await this.ctx.storage.setAlarm(next);
  }

  async scheduleCleanup() {
    await this.ctx.storage.put("cleanupAt", Date.now() + ROOM_IDLE_MS);
    await this.updateAlarm();
  }

  info(ws) {
    try {
      return ws.deserializeAttachment();
    } catch {
      return null;
    }
  }

  members(except) {
    const byId = new Map();
    for (const ws of this.ctx.getWebSockets()) {
      if (ws === except) continue;
      const i = this.info(ws);
      if (i) byId.set(i.clientId, { clientId: i.clientId, name: i.name, isHost: i.isHost });
    }
    return [...byId.values()];
  }

  broadcastMembers(except) {
    this.broadcast({ type: "members", members: this.members(except), serverTime: Date.now() }, except);
  }

  broadcast(msg, except) {
    for (const ws of this.ctx.getWebSockets()) {
      if (ws !== except) send(ws, msg);
    }
  }
}

function send(ws, msg) {
  try {
    ws.send(JSON.stringify(msg));
  } catch {
  }
}

function closeQuietly(ws, code, reason) {
  try {
    ws.close(code, reason);
  } catch {
  }
}

function randomCode() {
  const bytes = crypto.getRandomValues(new Uint8Array(CODE_LENGTH));
  return [...bytes].map((b) => CODE_ALPHABET[b % CODE_ALPHABET.length]).join("");
}

function randomToken() {
  const bytes = crypto.getRandomValues(new Uint8Array(24));
  return [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function isValidCode(code) {
  return code.length === CODE_LENGTH && [...code].every((c) => CODE_ALPHABET.includes(c));
}

function json(body, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
}

function notFound() {
  return new Response("Not found", { status: 404 });
}

function safeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
