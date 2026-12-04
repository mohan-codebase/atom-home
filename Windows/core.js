'use strict';
// Fan and device-sync logic for Atom Control on Windows. A port of src/Protocol.swift, src/Peers.swift and
// src/FanStore.swift, so Windows speaks exactly the same local protocol as the Mac, iPhone and Android apps.
//   Fan:   broadcasts beacons and state on UDP 5625, takes commands on UDP 5600.
//   Peers: Atom Control apps announce themselves on UDP 5627 and share the fan's last report.
// Nothing here talks to the internet.

const dgram = require('dgram');
const crypto = require('crypto');
const os = require('os');
const { EventEmitter } = require('events');

const FAN_PORT = 5625, COMMAND_PORT = 5600, PEER_PORT = 5627;
const PLATFORMS = new Set(['Mac', 'iPhone', 'iPad', 'Android', 'Windows']);
const PLATFORM = 'Windows';
/** How long a fan must be silent at its address before a packet from another address may move it. */
const ADDRESS_HOLD = 3000;

// MARK: Fan protocol

function stateFromBits(bits) {
  bits = bits >>> 0;
  return { raw: bits, power: (bits & 0x10) !== 0, speed: bits & 0x07, light: (bits & 0x20) !== 0,
           sleep: (bits & 0x80) !== 0, timer: (bits & 0x0F0000) >> 16 };
}

const validID = id => typeof id === 'string' && /^[0-9a-fA-F]{12}$/.test(id);

/** A beacon ("<12 hex id>_<series>") or a state report (JSON, sometimes sent as ASCII hex). */
function parseFanPacket(buffer) {
  if (!buffer || buffer.length > 8192) return null;
  const text = buffer.toString('utf8').trim();
  const parts = text.split('_');
  if (parts.length === 2 && validID(parts[0]) && parts[1].length <= 3 && /^[A-Za-z0-9]*$/.test(parts[1])) {
    return { type: 'beacon', id: parts[0].toLowerCase(), series: parts[1] };
  }
  // Some S2 firmware broadcasts ASCII hex rather than raw JSON bytes. Decode exactly one bounded layer.
  const json = text.length >= 2 && text.length % 2 === 0 && /^[0-9A-Fa-f]+$/.test(text)
    ? Buffer.from(text, 'hex').toString('utf8') : text;
  let report;
  try { report = JSON.parse(json); } catch { return null; }
  if (!report || typeof report !== 'object' || !validID(report.device_id) ||
      typeof report.message_id !== 'string' || typeof report.state_string !== 'string') return null;
  const field = report.state_string.split(',')[0];
  if (!/^\d{1,10}$/.test(field) || Number(field) > 0xFFFFFFFF) return null;
  return { type: 'state', id: report.device_id.toLowerCase(), messageID: report.message_id, state: stateFromBits(Number(field)) };
}

/** Commands: { kind: 'power'|'speed'|'light'|'sleep'|'timer'|'brightness', value }. */
function commandData(command) {
  const v = command.value;
  switch (command.kind) {
    case 'power': return JSON.stringify({ power: !!v });
    case 'speed':
      if (!Number.isInteger(v) || v < 1 || v > 6) throw new Error('This command is outside the fan’s supported range.');
      return JSON.stringify({ power: true, speed: v });
    case 'light': return JSON.stringify({ led: !!v });
    case 'sleep': return JSON.stringify({ sleep: !!v });
    case 'timer':
      if (!Number.isInteger(v) || v < 0 || v > 4) throw new Error('This command is outside the fan’s supported range.');
      return JSON.stringify({ timer: v });
    case 'brightness':
      if (!Number.isInteger(v) || v < 10 || v > 100) throw new Error('This command is outside the fan’s supported range.');
      return JSON.stringify({ brightness: v });
    // Asks the fan to report its state. "No timer" changes nothing on a fan without one, never changes power, and the
    // fan answers it. Tested on a Renesa Elite S2 (15 Nov 2026): nothing else does the job. {"speedDelta":0} is answered
    // and keeps a timer, but turns a fan that is off back on; {"brightnessDelta":0} and {} get no answer; an unknown key
    // gets an error message. So never replace this with speedDelta.
    case 'requestState': return JSON.stringify({ timer: 0 });
    default: throw new Error('Unknown command.');
  }
}

function commandLabel(c) {
  switch (c.kind) {
    case 'power': return c.value ? 'Turning on' : 'Turning off';
    case 'speed': return c.value === 6 ? 'Setting Boost' : `Setting speed ${c.value}`;
    case 'light': return c.value ? 'Turning light on' : 'Turning light off';
    case 'sleep': return c.value ? 'Enabling sleep' : 'Disabling sleep';
    case 'timer': return c.value === 0 ? 'Cancelling timer' : 'Setting timer';
    case 'requestState': return 'Checking the fan';
    default: return 'Setting brightness';
  }
}

/** Only power, speed, light and sleep come back in the fan's reports; timer and brightness can't be confirmed. */
const hasFeedback = c => !['timer', 'brightness', 'requestState'].includes(c.kind);

function confirmedBy(c, state) {
  switch (c.kind) {
    case 'power': return state.power === !!c.value;
    case 'speed': return state.power && state.speed === c.value;
    case 'light': return state.light === !!c.value;
    case 'sleep': return state.sleep === !!c.value;
    default: return false;
  }
}

// MARK: Device presence (peer) protocol

function peerData(a) {
  const o = { app: 'atomcontrol', v: 1, id: a.id, name: a.name, platform: a.platform };
  if (a.fan) o.fan = a.fan;
  if (a.fanIP) o.fanIP = a.fanIP;
  if (a.bye) o.bye = true;
  if (a.reply) o.reply = true;
  if (a.state != null && a.stateAt != null) { o.state = a.state; o.stateAt = Math.floor(a.stateAt); }
  if (a.state != null && a.stateAge != null) o.stateAge = Math.round(Math.max(0, a.stateAge) * 10) / 10;
  if (a.sync) o.sync = true;
  if (a.series) o.series = a.series;
  if (a.direct) o.direct = true;
  const sorted = {};
  for (const key of Object.keys(o).sort()) sorted[key] = o[key];
  return Buffer.from(JSON.stringify(sorted));
}

function cleanName(raw, platform) {
  // Drop control, format (including bidi overrides), separator, private-use and unassigned characters.
  const cleaned = String(raw).replace(/[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Co}\p{Cs}\p{Cn}]/gu, '').trim();
  return Array.from(cleaned || platform).slice(0, 40).join('');
}

function parsePeer(buffer) {
  if (!buffer || buffer.length > 1024) return null;
  let o;
  try { o = JSON.parse(buffer.toString('utf8')); } catch { return null; }
  if (!o || o.app !== 'atomcontrol' || o.v !== 1 || typeof o.id !== 'string' || o.id.length < 8 || o.id.length > 64 ||
      !/^[\p{L}\p{N}-]+$/u.test(o.id) || !PLATFORMS.has(o.platform)) return null;
  const a = { id: o.id, platform: o.platform, name: cleanName(typeof o.name === 'string' ? o.name : o.platform, o.platform),
              bye: o.bye === true, reply: o.reply === true, direct: o.direct === true, sync: o.sync === true };
  let fan = typeof o.fan === 'string' ? o.fan.toLowerCase() : null;
  if (fan && !(fan.length === 12 && /^[0-9a-f]+$/.test(fan)) && !fan.startsWith('manual-')) fan = null;
  a.fan = fan;
  a.fanIP = typeof o.fanIP === 'string' && /^\d{1,3}(\.\d{1,3}){3}$/.test(o.fanIP) ? o.fanIP : null;
  if (Number.isInteger(o.state) && o.state >= 0 && o.state <= 0xFFFFFFFF) {
    const at = typeof o.stateAt === 'number' && o.stateAt > 1.6e9 && o.stateAt < 4e9 ? Math.floor(o.stateAt) : null;
    const age = typeof o.stateAge === 'number' && Number.isFinite(o.stateAge) && o.stateAge >= 0 && o.stateAge < 7 * 86400 ? o.stateAge : null;
    if (at != null || age != null) { a.state = o.state; a.stateAt = at; a.stateAge = age; }
  }
  a.series = typeof o.series === 'string' && /^[A-Za-z0-9]{1,4}$/.test(o.series) ? o.series : null;
  return a;
}

/** Private, link-local or loopback IPv4 only: fans and Atom Control devices live on the local network. */
function isLocalAddress(ip) {
  // Plain numbers only: no empty parts, signs, hex or leading zeros, which the system can read as another address.
  if (!/^(0|[1-9]\d{0,2})(\.(0|[1-9]\d{0,2})){3}$/.test(String(ip))) return false;
  const p = String(ip).split('.').map(Number);
  if (p.length !== 4 || p.some(n => !Number.isInteger(n) || n < 0 || n > 255)) return false;
  if (p[3] === 255) return false;
  return p[0] === 10 || p[0] === 127 || (p[0] === 192 && p[1] === 168) || (p[0] === 169 && p[1] === 254) ||
         (p[0] === 172 && p[1] >= 16 && p[1] <= 31);
}

function age(seconds) {
  const s = Math.max(0, Math.floor(seconds));
  if (s < 3) return 'just now';
  if (s < 60) return `${s}s ago`;
  if (s < 3600) return `${Math.floor(s / 60)}m ago`;
  return `${Math.floor(s / 3600)}h ago`;
}

// MARK: Store

class FanCore extends EventEmitter {
  /**
   * @param settings  object with get(key, fallback) / set(key, value), persisted by the caller
   * @param options   { allowLoopback } lets a preview hear a pretend fan on 127.0.0.1
   */
  constructor(settings, options = {}) {
    super();
    this.settings = settings;
    this.allowLoopback = !!options.allowLoopback;
    this.deviceID = crypto.randomUUID();        // new each launch, so this PC can't be followed across networks
    this.fans = [];
    this.selectedID = settings.get('selectedFan', null);
    this.notice = null; this.pending = null; this.pendingDeviceID = null;
    this.discoveryError = null; this.presenceError = null;
    this.peers = []; this.reconnecting = false; this.syncing = false;
    this.lastReply = new Map(); this.ticks = 0; this.failedStarts = 0;
    this.fanSocket = null; this.peerSocket = null; this.sendSocket = null;
    this.started = false; this.expiry = null; this.timer = null;
    // What this PC last asked each fan for ("<fan id>.power" / ".light"). Only used to choose the next Power or
    // Light toggle while the fan's state is unknown, so a second click can turn it off again. Never shown as state.
    this.asked = new Map();
    this.launchedAt = Date.now();          // when the app was opened
    this.listeningSince = Date.now();      // when it last started listening; a report since then is live
    this.askedForState = new Set();        // fans already asked for their state since listening began
    this.resends = [];
  }

  get selected() { return this.fans.find(f => f.id === this.selectedID) || this.fans[0] || null; }
  static online(fan) { return !!fan && (fan.manual || Date.now() - fan.lastSeen < 8000); }
  static supported(fan) { return !!fan && ['S1', 'S2', 'S3'].includes(fan.series); }
  changed() { this.emit('change'); }

  /** True when the fan's state was heard since this app started listening (or came from another device just now). */
  isLive(fan) { return !!fan && !!fan.state && (!!fan.stateVia || (fan.stateDate || 0) >= this.listeningSince); }

  /** Asks a fan whose state is only "last known" to report, up to three times. Skipped while a timer runs, so it is never cancelled. */
  requestStateIfNeeded(fan) {
    if (!fan || fan.manual || !FanCore.supported(fan) || this.isLive(fan) || this.askedForState.has(fan.id)) return;
    if (fan.state && fan.state.timer > 0) return;
    this.askedForState.add(fan.id);
    for (const delay of [0, 700, 1500]) {
      const t = setTimeout(() => {
        const now = this.fans.find(f => f.id === fan.id);
        if (this.started && now && !this.isLive(now)) this.transmit({ kind: 'requestState' }, now.ip);
      }, delay);
      if (t.unref) t.unref();
    }
  }

  /**
   * True once the fan is proven to be on the network this PC is on now, and recently: the fan's own packet, another
   * device that hears it, or the user connecting to it by address (fan.heardAt). A fan that is only remembered from an
   * earlier session is not: on another Wi-Fi it must not be mentioned at all.
   */
  isPresent(fan) {
    return !!fan && !!fan.heardAt && fan.heardAt >= this.listeningSince && Date.now() - fan.heardAt < 30000;
  }

  /** Fans that have been silent for a while make room when the list is full, so pretend fans can't block a real one. */
  makeRoom() {
    if (this.fans.length < 32) return;
    const now = Date.now();
    this.fans = this.fans.filter(f => f.id === this.selectedID || f.manual || now - f.lastSeen <= 30000);
  }

  /** Shows the remembered fan at once, with its last known state, instead of waiting for its next beacon. */
  restoreRemembered() {
    const id = this.selectedID;
    if (!id || !validID(id) || this.fans.some(f => f.id === id)) return;
    const ip = this.settings.get(`fanAddress.${id}`, null), series = this.settings.get(`fanSeries.${id}`, null);
    if (!ip || !isLocalAddress(ip) || !series) return;
    const fan = { id, series, ip, lastSeen: Date.now() };
    const saved = this.savedReport(id);
    if (saved) { fan.state = saved.state; fan.stateDate = saved.date; }
    this.fans.push(fan);
  }

  start() {
    if (this.started) return;
    this.listeningSince = Date.now(); this.askedForState = new Set();
    this.restoreRemembered();
    this.startPresence();
    const saved = this.settings.get('manualIP', '');
    if (this.fans.length === 0 && saved.trim()) this.restoreManual(saved);
    this.startTransport();
    this.started = true;
    clearInterval(this.timer);
    this.timer = setInterval(() => this.heartbeat(), 1000);
    this.requestStateIfNeeded(this.selected);
    this.changed();
  }

  stop() {
    const peer = this.peerSocket;
    this.announce({ bye: true });
    clearInterval(this.timer); this.timer = null;
    for (const s of [this.fanSocket, this.sendSocket]) { try { s && s.close(); } catch {} }
    // Give the goodbye a moment to leave before closing, so other devices don't keep showing this PC.
    if (peer) { peer.removeAllListeners('message'); setTimeout(() => { try { peer.close(); } catch {} }, 150).unref(); }
    this.fanSocket = this.peerSocket = this.sendSocket = null;
    this.started = false; this.peers = [];
    this.clearPending();
  }

  clearPending() {
    clearTimeout(this.expiry); for (const t of this.resends) clearTimeout(t);
    this.resends = []; this.pending = null; this.pendingDeviceID = null;
  }

  /** Opens the fan listener. On failure the heartbeat retries, so a briefly busy port recovers by itself. */
  startTransport() {
    if (this.fanSocket) return;
    const socket = dgram.createSocket({ type: 'udp4', reuseAddr: true });
    this.fanSocket = socket;
    socket.on('message', (msg, rinfo) => {
      const packet = parseFanPacket(msg);
      if (packet) this.accept(packet, rinfo.address);
    });
    socket.on('error', error => {
      try { socket.close(); } catch {}
      if (this.fanSocket === socket) this.fanSocket = null;
      this.failedStarts += 1;
      if (this.failedStarts >= 3 && !FanCore.online(this.selected)) {
        this.discoveryError = error.code === 'EADDRINUSE'
          ? 'Another app is using the fan connection, often Atomberg Home. Close it; Atom Control reconnects by itself.'
          : `Couldn’t listen for fans on port ${FAN_PORT}: ${error.message}.`;
      }
      this.changed();
    });
    socket.bind(FAN_PORT, () => { this.discoveryError = null; this.failedStarts = 0; this.changed(); });
  }

  startPresence() {
    if (this.peerSocket) return;
    const socket = dgram.createSocket({ type: 'udp4', reuseAddr: true });
    this.peerSocket = socket;
    this.peerReady = false;
    socket.on('message', (msg, rinfo) => {
      const announcement = parsePeer(msg);
      if (announcement) this.acceptPeer(announcement, rinfo.address);
    });
    socket.on('error', error => {
      try { socket.close(); } catch {}
      if (this.peerSocket === socket) this.peerSocket = null;
      this.presenceError = `Other devices can’t be counted: ${error.message}`;
      this.changed();
    });
    socket.bind(PEER_PORT, () => {
      try { socket.setBroadcast(true); } catch {}
      this.peerReady = true; this.presenceError = null;
      this.announce({ sync: true });   // ask for the latest reports at once
    });
  }

  heartbeat() {
    this.ticks += 1;
    if (this.started && !this.fanSocket && (this.failedStarts < 3 || this.ticks % 3 === 0)) this.startTransport();
    if (this.started && !this.peerSocket && this.ticks % 5 === 0) this.startPresence();
    if (this.ticks % 3 === 0) this.announce();
    const now = Date.now();
    this.peers = this.peers.filter(p => now - p.lastSeen <= 30000);
    this.changed();
  }

  /** Restarts discovery and presence without sending anything to the fan. */
  reconnect() {
    if (this.reconnecting) return;
    this.reconnecting = true; this.notice = null; this.discoveryError = null;
    this.clearPending();
    this.stop();
    this.start();
    setTimeout(() => { this.reconnecting = false; this.changed(); }, 2500);
    this.changed();
  }

  /** Asks every Atom Control device on this Wi-Fi for its latest report. Nothing is sent to the fan. */
  sync() {
    if (this.syncing) return;
    this.syncing = true; this.notice = null;
    if (!this.peerSocket) this.startPresence();
    if (!this.fanSocket && this.started) this.startTransport();
    const before = this.selected && this.selected.stateDate;
    this.announce({ sync: true });
    setTimeout(() => this.announce({ sync: true }), 700);   // once more, in case the first was lost
    setTimeout(() => {
      this.syncing = false;
      const fan = this.selected, others = this.peersFor(fan).length;
      if (fan && fan.stateDate && fan.stateDate !== before && fan.stateVia) this.notice = `Updated from ${fan.stateVia}`;
      else if (others === 0) this.notice = fan && fan.stateDate ? 'No other devices to sync with' : 'No report yet · use any control once';
      else this.notice = `In sync with ${others} other device${others === 1 ? '' : 's'}`;
      const shown = this.notice;
      this.changed();
      setTimeout(() => { if (this.notice === shown) { this.notice = null; this.changed(); } }, 4000);
    }, 1800);
    this.changed();
  }

  select(id) {
    const changed = this.selectedID !== id;
    this.selectedID = id; this.settings.set('selectedFan', id);
    if (changed) this.announce();
    this.changed();
  }

  restoreManual(address) {
    const ip = address.trim();
    if (!/^(\d{1,3}\.){3}\d{1,3}$/.test(ip) || ip.split('.').some(n => Number(n) > 255)) return;
    this.fans.push({ id: `manual-${ip}`, series: 'S2', ip, lastSeen: Date.now(), manual: true });
    if (!this.selectedID || this.selectedID.startsWith('manual-')) this.selectedID = `manual-${ip}`;
  }

  connectManually(address) {
    const ip = String(address).trim();
    if (!/^(\d{1,3}\.){3}\d{1,3}$/.test(ip) || ip.split('.').some(n => Number(n) > 255)) {
      this.notice = 'Enter a valid IPv4 address, such as 192.168.1.50.'; this.changed(); return false;
    }
    this.settings.set('manualIP', ip);
    this.start();
    const id = `manual-${ip}`;
    this.fans = this.fans.filter(f => f.id !== id);
    this.fans.push({ id, series: 'S2', ip, lastSeen: Date.now(), manual: true, heardAt: Date.now() });   // the user says the fan is on this network
    this.select(id);
    this.notice = 'Manual connection · state awaits a fan reply';
    this.changed();
    return true;
  }

  accept(packet, ip) {
    // A real fan is never this PC itself; loopback packets come from local test tools.
    if (ip.startsWith('127.') && !this.allowLoopback) return;
    const id = packet.id;
    const manual = this.fans.find(f => f.manual && f.ip === ip);
    if (manual) {
      // The fan answered under its real id: carry the selection and any waiting command over to it,
      // so its reply can still confirm a command sent to the address typed by hand.
      if (this.selectedID === manual.id) { this.selectedID = id; this.settings.set('selectedFan', id); }
      if (this.pendingDeviceID === manual.id) this.pendingDeviceID = id;
      for (const key of ['power', 'light']) {
        if (this.asked.has(`${manual.id}.${key}`)) this.asked.set(`${id}.${key}`, this.asked.get(`${manual.id}.${key}`));
        this.asked.delete(`${manual.id}.${key}`);
      }
      this.fans = this.fans.filter(f => f.id !== manual.id);
    }
    let fan = this.fans.find(f => f.id === id);
    // A fan that is still answering from its address can't be moved to another address by a different sender.
    // A fan whose address really changed goes quiet at the old one, and is followed after a few seconds.
    if (fan && fan.ip !== ip && !fan.relayed && Date.now() - fan.lastSeen < ADDRESS_HOLD) return;
    if (!fan) {
      this.makeRoom();
      if (this.fans.length >= 32) return;
      fan = { id, series: '', ip, lastSeen: Date.now() };
      const saved = this.savedReport(id);
      if (saved) { fan.state = saved.state; fan.stateDate = saved.date; }
      this.fans.push(fan);
    }
    fan.ip = ip; fan.lastSeen = Date.now(); fan.relayed = false; fan.heardAt = Date.now();
    if (this.settings.get(`fanAddress.${id}`) !== ip) this.settings.set(`fanAddress.${id}`, ip);
    if (packet.type === 'beacon') {
      fan.series = packet.series;
      if (packet.series && this.settings.get(`fanSeries.${id}`) !== packet.series) this.settings.set(`fanSeries.${id}`, packet.series);
      this.requestStateIfNeeded(fan);
    } else {
      fan.directAt = Date.now();
      // A report that matches what was asked confirms it, even when it repeats the last one word for word.
      if (this.pending && this.pendingDeviceID === id && confirmedBy(this.pending, packet.state)) {
        this.clearPending(); this.notice = null;
        this.emit('confirmed');
      }
      // The fan repeats each report; skip only an exact repeat, never a changed state that reuses an id.
      if (fan.messageID === packet.messageID && fan.state && fan.state.raw === packet.state.raw && this.isLive(fan)) { this.changed(); return; }
      fan.messageID = packet.messageID;
      fan.state = packet.state; fan.stateDate = Date.now(); fan.stateVia = null;
      this.settings.set(`lastReport.${id}`, [packet.state.raw, Math.floor(Date.now() / 1000)]);
      this.announce();   // share the fresh report with other devices right away
    }
    // Only choose a fan when none is remembered. A remembered fan that hasn't been heard yet keeps its place
    // (the first fan is shown meanwhile), so another fan answering first can't replace it.
    if (!this.selectedID) this.select(id);
    this.changed();
  }

  /** The value Power should send next: the opposite of the fan's report, or of what this PC last asked for while the state is unknown. */
  nextPower() {
    const fan = this.selected;
    if (!fan) return true;
    return !(fan.state ? fan.state.power : this.asked.get(`${fan.id}.power`) || false);
  }

  /** The value Light should send next (see nextPower). */
  nextLight() {
    const fan = this.selected;
    if (!fan) return true;
    return !(fan.state ? fan.state.light : this.asked.get(`${fan.id}.light`) || false);
  }

  /** Puts one command on the wire. */
  transmit(command, ip) {
    let data;
    try { data = Buffer.from(commandData(command)); } catch (error) { this.notice = error.message; this.changed(); return false; }
    if (!this.sendSocket) {
      this.sendSocket = dgram.createSocket('udp4');
      this.sendSocket.on('error', () => { try { this.sendSocket.close(); } catch {} this.sendSocket = null; });
    }
    this.sendSocket.send(data, COMMAND_PORT, ip, error => {
      if (error) { this.notice = 'Couldn’t reach the fan. Check that Windows allows Atom Control on private networks.'; this.changed(); }
    });
    return true;
  }

  /** Sends a command. A new press replaces one still waiting for the fan, and a command the fan didn't answer is sent again. */
  send(command) {
    const fan = this.selected;
    if (!fan || !FanCore.online(fan) || !FanCore.supported(fan)) return false;
    if (!this.transmit(command, fan.ip)) return false;
    if (command.kind === 'power') this.asked.set(`${fan.id}.power`, !!command.value);
    else if (command.kind === 'speed') this.asked.set(`${fan.id}.power`, true);
    else if (command.kind === 'light') this.asked.set(`${fan.id}.light`, !!command.value);
    if (!hasFeedback(command)) {
      this.notice = command.kind === 'brightness' ? 'Brightness sent · check the light on your fan' : 'Timer sent · not independently confirmed';
      this.changed();
      return true;
    }
    this.clearPending();
    this.pending = command; this.pendingDeviceID = fan.id; this.notice = null;
    for (const delay of [600, 1500]) {
      const t = setTimeout(() => {
        const now = this.fans.find(f => f.id === this.pendingDeviceID);
        if (this.pending === command && now) this.transmit(command, now.ip);
      }, delay);
      if (t.unref) t.unref();
      this.resends.push(t);
    }
    this.expiry = setTimeout(() => {
      if (this.pending !== command) return;
      this.clearPending();
      this.notice = 'No confirmation yet. Check the fan or try again.';
      this.changed();
    }, 4000);
    this.changed();
    return true;
  }

  /** The brightness chosen in Settings (100% until changed), as a value the fan accepts. */
  chosenBrightness() {
    const value = Math.round(Number(this.settings.get('lightBrightness', 100)) / 10) * 10;
    return value >= 10 && value <= 100 ? value : 100;
  }

  /** Turning the light on also applies the brightness chosen in Settings, once the fan confirms the light is on. */
  toggleLight() {
    const on = this.nextLight();
    if (!this.send({ kind: 'light', value: on }) || !on) return;
    const level = this.chosenBrightness();
    let tries = 0;
    const wait = setInterval(() => {
      tries += 1;
      if (this.pending && tries < 20) return;
      clearInterval(wait);
      const now = this.selected;
      if (now && now.state && now.state.light) this.send({ kind: 'brightness', value: level });
    }, 200);
  }

  // MARK: Presence

  ownAnnouncement({ bye = false, reply = false, sync = false } = {}) {
    // The fan, its address and this PC's name are only announced on the fan's own network: after the fan has been
    // heard there. Until then (and on any other Wi-Fi) this PC says nothing that identifies the user.
    const fan = this.isPresent(this.selected) ? this.selected : null;
    const online = FanCore.online(fan);
    const shareName = online && this.settings.get('shareDeviceName', true);
    return {
      id: this.deviceID, name: shareName ? os.hostname() : PLATFORM, platform: PLATFORM,
      fan: fan ? fan.id.toLowerCase() : null, fanIP: fan ? fan.ip : null, bye, reply, sync,
      state: fan && fan.state ? fan.state.raw : null,
      stateAt: fan && fan.stateDate ? Math.floor(fan.stateDate / 1000) : null,
      stateAge: fan && fan.state && fan.stateDate ? Math.max(0, (Date.now() - fan.stateDate) / 1000) : null,
      series: fan && fan.series ? fan.series : null,
      direct: !!this.fanSocket && !!fan && online && !fan.relayed && !fan.manual,
    };
  }

  announce(options = {}) {
    const socket = this.peerSocket;
    if (!socket || !this.peerReady) return;
    const data = peerData(this.ownAnnouncement(options));
    const targets = ['255.255.255.255', ...this.peers.filter(p => Date.now() - p.lastSeen < 30000).slice(0, 16).map(p => p.ip)];
    // Also tell known devices directly: some phones can't receive broadcasts but always receive unicast.
    for (const host of targets) socket.send(data, PEER_PORT, host, () => {});
  }

  acceptPeer(a, ip) {
    if (a.id === this.deviceID || !isLocalAddress(ip)) return;   // only devices on this network
    this.presenceError = null;
    // Answer directly at most once per address every few seconds (once a second for Sync), so this app can't flood others.
    const last = this.lastReply.get(ip) || 0;
    if (!a.bye && !a.reply && Date.now() - last > (a.sync ? 1000 : 4000) && this.peerSocket && this.peerReady) {
      this.lastReply.set(ip, Date.now());
      if (this.lastReply.size > 128) for (const [key, at] of this.lastReply) if (Date.now() - at > 10000) this.lastReply.delete(key);
      this.peerSocket.send(peerData(this.ownAnnouncement({ reply: true })), PEER_PORT, ip, () => {});
    }
    this.peers = this.peers.filter(p => p.announcement.id !== a.id);
    if (!a.bye && this.peers.length < 64) this.peers.push({ announcement: a, ip, lastSeen: Date.now() });
    if (!a.bye) { this.relayFan(a); this.adoptReport(a); }
    this.peers.sort((x, y) => x.announcement.name.localeCompare(y.announcement.name, undefined, { sensitivity: 'base' }));
    this.changed();
  }

  /** Adopts a newer report heard by another device using the same fan. Shown and labelled, never saved, never confirms. */
  adoptReport(a) {
    if (a.state == null) return;
    const fan = this.fans.find(f => a.fan === f.id.toLowerCase() || (a.fanIP && a.fanIP === f.ip));
    if (!fan) return;
    let date;
    if (a.stateAge != null) date = Date.now() - a.stateAge * 1000;
    else if (a.stateAt != null) date = Math.min(a.stateAt * 1000, Date.now());   // never trust a clock that runs ahead
    else return;
    if (fan.state && fan.stateDate) {
      if (fan.state.raw === a.state) return;
      if (date <= fan.stateDate) return;
    }
    // The fan's own word wins. When this PC has heard the fan itself since it started listening, a different report
    // from another device is not believed: the fan is asked instead, and its answer is the truth. Only when the fan
    // doesn't answer (this PC can't hear it right now) is the other device's report shown.
    // Not asked while a timer may be running: the question is "no timer", which would cancel it.
    const now = Date.now();
    if (fan.directAt && fan.directAt >= this.listeningSince && FanCore.online(fan) && FanCore.supported(fan) && !fan.manual &&
        fan.state && fan.state.timer === 0 && stateFromBits(a.state).timer === 0) {
      if (fan.verifyAt && fan.verifyAt > fan.directAt) {
        if (now - fan.verifyAt < 1200) return;                 // still waiting for the fan's answer
      } else if (!fan.verifyAt || now - fan.verifyAt >= 5000) {
        fan.verifyAt = now; this.transmit({ kind: 'requestState' }, fan.ip);
        return;
      } else return;                                           // asked a moment ago and the fan answered: its word stands
    }
    fan.state = stateFromBits(a.state); fan.stateDate = date; fan.stateVia = a.name;
  }

  /** When this PC can't hear the fan, another device that hears it directly vouches for it. Commands still go to the fan. */
  relayFan(a) {
    if (!a.direct || !a.fan || !validID(a.fan) || !a.fanIP || !isLocalAddress(a.fanIP)) return;
    const existing = this.fans.find(f => f.id === a.fan);
    if (existing) {
      if (!existing.relayed || existing.ip !== a.fanIP) return;   // our own data wins; a relay can't move the fan
      existing.lastSeen = Date.now(); existing.heardAt = Date.now();
      if (a.series) existing.series = a.series;
      return;
    }
    const known = this.settings.get(`fanAddress.${a.fan}`, null);
    if (known && known !== a.fanIP) return;
    // A fan connected by address stays as it is; a device that hears a fan there proves it is on this network.
    const manual = this.fans.find(f => f.manual && f.ip === a.fanIP);
    if (manual) { manual.heardAt = Date.now(); return; }
    this.makeRoom();
    if (this.fans.length >= 32) return;
    const fan = { id: a.fan, series: a.series || '', ip: a.fanIP, lastSeen: Date.now(), relayed: true, heardAt: Date.now() };
    const saved = this.savedReport(a.fan);
    if (saved) { fan.state = saved.state; fan.stateDate = saved.date; }
    this.fans.push(fan);
    this.discoveryError = null;
    if (!this.selectedID) this.select(a.fan);
  }

  savedReport(id) {
    const v = this.settings.get(`lastReport.${id}`, null);
    if (!Array.isArray(v) || v.length !== 2 || !(v[0] >= 0 && v[0] <= 0xFFFFFFFF)) return null;
    const date = Math.min(v[1] * 1000, Date.now());
    if (Date.now() - date >= 7 * 86400000) return null;
    return { state: stateFromBits(v[0]), date };
  }

  peersFor(fan) {
    if (!fan) return [];
    return this.peers.filter(p => Date.now() - p.lastSeen < 10000 &&
      (p.announcement.fan === fan.id.toLowerCase() || (p.announcement.fanIP && p.announcement.fanIP === fan.ip)));
  }

  // MARK: Text shared by the screens (same wording as the other apps)

  get connectionSummary() {
    const fan = this.selected;
    if (!fan) return 'Searching for fan';
    if (!FanCore.supported(fan) && !fan.manual) return `Series ${fan.series || '?'} not supported`;
    if (!FanCore.online(fan)) return `Offline · seen ${age((Date.now() - fan.lastSeen) / 1000)}`;
    const count = this.peersFor(fan).length + 1;
    return `${fan.manual ? 'Manual' : 'Connected'} · ${count} device${count === 1 ? '' : 's'}`;
  }

  get needsSync() {
    const fan = this.selected;
    if (!fan || !FanCore.online(fan)) return false;
    const settled = (fan.stateDate || 0) + 4000;
    return this.peersFor(fan).some(p => p.announcement.state != null && p.lastSeen > settled &&
      (!fan.state || p.announcement.state !== fan.state.raw));
  }

  get stateDetail() {
    if (this.pending) return `${commandLabel(this.pending)}… waiting for the fan`;
    const fan = this.selected;
    if (!fan) return this.discoveryError || 'No fan found on this Wi-Fi yet';
    if (!fan.state || !fan.stateDate) return 'State unknown · use any control to sync';
    const via = fan.stateVia ? ` · via ${fan.stateVia}` : '';
    return `${FanCore.online(fan) ? 'Reported' : 'Last reported'} ${age((Date.now() - fan.stateDate) / 1000)}${via}`;
  }

  get statusLine() {
    if (this.pending) return this.stateDetail;
    const fan = this.selected;
    if (!fan || !fan.state || !fan.stateDate) return this.stateDetail;
    return null;
  }

  /** Everything the screen needs, as plain data. */
  snapshot() {
    const fan = this.selected;
    const message = this.pending ? null : [this.discoveryError || this.notice].filter(Boolean).find(m => m !== this.stateDetail) || null;
    return {
      fan: fan && {
        id: fan.id, series: fan.series, ip: fan.ip, manual: !!fan.manual, relayed: !!fan.relayed,
        online: FanCore.online(fan), supported: FanCore.supported(fan), state: fan.state || null,
        changed: fan.stateDate ? `Changed ${age((Date.now() - fan.stateDate) / 1000)}${fan.stateVia ? ` · from ${fan.stateVia}` : ''}` : null,
        lastReport: fan.stateDate ? age((Date.now() - fan.stateDate) / 1000) : null,
        lastSeen: age((Date.now() - fan.lastSeen) / 1000),
      },
      fans: this.fans.map(f => ({ id: f.id, label: `${f.series || '?'} · ${f.id.slice(-4)}` })),
      pending: this.pending, ready: !!fan && FanCore.online(fan) && FanCore.supported(fan),
      live: this.isLive(fan), starting: Date.now() - this.listeningSince < 3000,
      freshOpen: Date.now() - this.listeningSince < 3000 && this.listeningSince - this.launchedAt < 1000,
      connectionSummary: this.connectionSummary, statusLine: this.statusLine, stateDetail: this.stateDetail,
      message, needsSync: this.needsSync, syncing: this.syncing, reconnecting: this.reconnecting,
      presenceError: this.presenceError, deviceName: os.hostname(),
      peers: this.peersFor(fan).map(p => ({ name: p.announcement.name, platform: p.announcement.platform })),
    };
  }
}

module.exports = { FanCore, parseFanPacket, commandData, confirmedBy, parsePeer, peerData, isLocalAddress, stateFromBits, age, PLATFORMS };
