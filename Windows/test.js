'use strict';
// Checks for the Windows app's protocol code. Run with: node test.js  (no fan or network traffic needed)
const assert = require('assert');
const { parseFanPacket, commandData, confirmedBy, parsePeer, peerData, isLocalAddress, stateFromBits, age } = require('./core');
let count = 0;
const check = (name, fn) => { fn(); count += 1; };

check('beacon', () => assert.deepStrictEqual(parseFanPacket(Buffer.from('a1b2c3d4e5f6_S2')), { type: 'beacon', id: 'a1b2c3d4e5f6', series: 'S2' }));
check('bad beacon', () => assert.strictEqual(parseFanPacket(Buffer.from('10b41dab6da_S2')), null));
const report = JSON.stringify({ device_id: 'A1B2C3D4E5F6', message_id: '42', state_string: '50,0,0' });
check('json state', () => { const p = parseFanPacket(Buffer.from(report)); assert.strictEqual(p.id, 'a1b2c3d4e5f6'); assert.strictEqual(p.state.speed, 2); assert.ok(p.state.power && p.state.light && !p.state.sleep); });
check('hex state', () => assert.strictEqual(parseFanPacket(Buffer.from(Buffer.from(report).toString('hex'))).state.raw, 50));
check('number message id rejected', () => assert.strictEqual(parseFanPacket(Buffer.from(JSON.stringify({ device_id: 'a1b2c3d4e5f6', message_id: 1, state_string: '50' }))), null));
check('oversized', () => assert.strictEqual(parseFanPacket(Buffer.alloc(9000, 65)), null));
check('state bits', () => { const s = stateFromBits(0x0300B6); assert.deepStrictEqual([s.power, s.speed, s.light, s.sleep, s.timer], [true, 6, true, true, 3]); });
check('commands', () => {
  assert.strictEqual(commandData({ kind: 'speed', value: 3 }), '{"power":true,"speed":3}');
  assert.strictEqual(commandData({ kind: 'light', value: true }), '{"led":true}');
  assert.strictEqual(commandData({ kind: 'brightness', value: 100 }), '{"brightness":100}');
  for (const bad of [{ kind: 'speed', value: 7 }, { kind: 'speed', value: 0 }, { kind: 'timer', value: 5 }, { kind: 'brightness', value: 5 }]) assert.throws(() => commandData(bad));
});
check('confirmations', () => {
  assert.ok(confirmedBy({ kind: 'speed', value: 2 }, stateFromBits(50)));
  assert.ok(!confirmedBy({ kind: 'speed', value: 3 }, stateFromBits(50)));
  assert.ok(!confirmedBy({ kind: 'timer', value: 1 }, stateFromBits(50)));
});
check('peer round trip', () => {
  const a = { id: 'abcdef12-3456', name: 'Desk PC', platform: 'Windows', fan: 'a1b2c3d4e5f6', fanIP: '192.168.1.50', state: 50, stateAt: 1790000000, stateAge: 2.34, sync: true, direct: true, series: 'S2' };
  const p = parsePeer(peerData(a));
  assert.strictEqual(p.platform, 'Windows'); assert.strictEqual(p.stateAge, 2.3); assert.strictEqual(p.state, 50); assert.ok(p.sync && p.direct);
  assert.ok(peerData(a).toString().startsWith('{"app":"atomcontrol","direct":true'));   // sorted keys, like the other apps
});
check('peer validation', () => {
  assert.strictEqual(parsePeer(Buffer.from('{"app":"atomcontrol","v":1,"id":"abcdef12","platform":"Linux"}')), null);
  const p = parsePeer(Buffer.from(JSON.stringify({ app: 'atomcontrol', v: 1, id: 'abcdef12', platform: 'Mac', name: 'Evil‮eman', fan: 'nothex', state: 50 })));
  assert.strictEqual(p.name, 'Evileman'); assert.strictEqual(p.fan, null); assert.strictEqual(p.state, undefined);
});
check('local addresses', () => {
  for (const ip of ['192.168.1.50', '10.0.0.5', '172.20.1.1', '127.0.0.1', '169.254.2.2']) assert.ok(isLocalAddress(ip), ip);
  for (const ip of ['8.8.8.8', '192.168.0.255', '172.32.0.1', 'x.1.2.3']) assert.ok(!isLocalAddress(ip), ip);
});
check('ages', () => assert.deepStrictEqual([age(1), age(30), age(125), age(7300)], ['just now', '30s ago', '2m ago', '2h ago']));

// Store behaviour. The listeners are never opened; commands go to this PC's own loopback address only.
const { FanCore } = require('./core');
const makeCore = (saved = {}) => {
  const core = new FanCore({ get: (k, f) => (k in saved ? saved[k] : f), set: (k, v) => { saved[k] = v; } }, { allowLoopback: true });
  core.saved = saved;
  return core;
};
const finish = core => { core.clearPending(); try { core.sendSocket && core.sendSocket.close(); } catch {} };
const stateOf = (id, bits, message) => parseFanPacket(Buffer.from(JSON.stringify({ device_id: id, message_id: message, state_string: `${bits},0` })));
const manualFan = core => { core.fans.push({ id: 'manual-127.0.0.1', series: 'S2', ip: '127.0.0.1', lastSeen: Date.now(), manual: true }); core.selectedID = 'manual-127.0.0.1'; };

check('a fan connected by IP confirms its command', () => {
  const core = makeCore(); manualFan(core);
  assert.ok(core.send({ kind: 'speed', value: 3 }));
  core.accept(stateOf('a0764e5aee98', 0x13, 'm1'), '127.0.0.1');   // the fan answers under its real id
  assert.strictEqual(core.pending, null); assert.strictEqual(core.notice, null);
  assert.strictEqual(core.selected.id, 'a0764e5aee98'); assert.strictEqual(core.saved.selectedFan, 'a0764e5aee98');
  finish(core);
});
check('power and light can be turned off while the state is unknown', () => {
  const core = makeCore(); manualFan(core);
  assert.strictEqual(core.nextPower(), true); assert.strictEqual(core.nextLight(), true);
  core.send({ kind: 'power', value: true }); core.clearPending();   // no reply ever arrives
  assert.strictEqual(core.nextPower(), false);
  core.send({ kind: 'power', value: false }); core.clearPending();
  assert.strictEqual(core.nextPower(), true);
  core.send({ kind: 'light', value: true }); core.clearPending();
  assert.strictEqual(core.nextLight(), false);
  core.accept(stateOf('a0764e5aee98', 0x10, 'm2'), '127.0.0.1');   // a real report always wins: on, light off
  assert.strictEqual(core.nextPower(), false); assert.strictEqual(core.nextLight(), true);
  finish(core);
});
check('the remembered fan survives another fan answering first', () => {
  const core = makeCore({ selectedFan: 'bbbbbbbbbbbb' });
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  assert.strictEqual(core.selected.id, 'aaaaaaaaaaaa');            // shown meanwhile
  assert.strictEqual(core.saved.selectedFan, 'bbbbbbbbbbbb');      // but not remembered instead
  core.accept(parseFanPacket(Buffer.from('bbbbbbbbbbbb_S2')), '127.0.0.2');
  assert.strictEqual(core.selected.id, 'bbbbbbbbbbbb');
  const fresh = makeCore();
  fresh.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  assert.strictEqual(fresh.saved.selectedFan, 'aaaaaaaaaaaa');     // nothing remembered: the first fan is chosen
});
check('turning the light on keeps the chosen brightness', () => {
  assert.strictEqual(makeCore().chosenBrightness(), 100);
  assert.strictEqual(makeCore({ lightBrightness: 40 }).chosenBrightness(), 40);
  assert.strictEqual(makeCore({ lightBrightness: 'x' }).chosenBrightness(), 100);
  const core = makeCore({ lightBrightness: 40 }); manualFan(core);
  core.send({ kind: 'power', value: true });
  assert.strictEqual(core.saved.lightBrightness, 40);
  finish(core);
});
check('a second press replaces one still waiting', () => {
  const core = makeCore(); manualFan(core);
  assert.ok(core.send({ kind: 'speed', value: 2 }));
  assert.ok(core.send({ kind: 'speed', value: 5 }));
  assert.strictEqual(core.pending.value, 5);
  core.accept(stateOf('a0764e5aee98', 0x12, 'm1'), '127.0.0.1');   // the first press's report doesn't confirm the second
  assert.strictEqual(core.pending.value, 5);
  core.accept(stateOf('a0764e5aee98', 0x15, 'm2'), '127.0.0.1');
  assert.strictEqual(core.pending, null);
  finish(core);
});
check('a repeated report still confirms', () => {
  const core = makeCore();
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  core.accept(stateOf('aaaaaaaaaaaa', 0x13, 'm1'), '127.0.0.1');
  assert.ok(core.send({ kind: 'speed', value: 3 }));
  core.accept(stateOf('aaaaaaaaaaaa', 0x13, 'm1'), '127.0.0.1');   // word for word the same report
  assert.strictEqual(core.pending, null);
  finish(core);
});
check('the remembered fan is shown at once and is last known until it reports', () => {
  const now = Math.floor(Date.now() / 1000) - 60;
  const core = makeCore({ selectedFan: 'aaaaaaaaaaaa', 'fanAddress.aaaaaaaaaaaa': '127.0.0.1', 'fanSeries.aaaaaaaaaaaa': 'S2', 'lastReport.aaaaaaaaaaaa': [0x13, now] });
  core.restoreRemembered();
  assert.strictEqual(core.selected.id, 'aaaaaaaaaaaa'); assert.strictEqual(core.selected.state.speed, 3);
  assert.ok(!core.isLive(core.selected));
  core.accept(stateOf('aaaaaaaaaaaa', 0x15, 'm9'), '127.0.0.1');
  assert.ok(core.isLive(core.selected)); assert.strictEqual(core.selected.state.speed, 5);
  assert.strictEqual(commandData({ kind: 'requestState' }), '{"timer":0}');
  finish(core);
});
check('only plain local addresses count as local', () => {
  for (const ip of ['010.0.0.1', '0x0a.0.0.1', '1e1.0.0.1', '10...1', '+10.0.0.1', '10.0.0.1.5', ' 10.0.0.1']) assert.ok(!isLocalAddress(ip), ip);
  assert.strictEqual(parsePeer(Buffer.from(JSON.stringify({ app: 'atomcontrol', v: 1, id: 'abcdef12', platform: 'Mac', fanIP: 'a.b.c.d' }))).fanIP, null);
});
const peerSays = extra => parsePeer(peerData({ id: 'peer-0001-abcd', name: 'Other device', platform: 'Mac', ...extra }));
check('a fan that is only remembered is not announced', () => {
  const core = makeCore({ selectedFan: 'aaaaaaaaaaaa', 'fanAddress.aaaaaaaaaaaa': '127.0.0.1', 'fanSeries.aaaaaaaaaaaa': 'S2',
                          'lastReport.aaaaaaaaaaaa': [0x13, Math.floor(Date.now() / 1000) - 60] });
  core.restoreRemembered();
  let own = core.ownAnnouncement();   // as on another Wi-Fi: the fan has not been heard
  assert.strictEqual(own.fan, null); assert.strictEqual(own.fanIP, null); assert.strictEqual(own.name, 'Windows');
  assert.strictEqual(own.state, null); assert.strictEqual(own.direct, false);
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  own = core.ownAnnouncement();       // heard: this is the fan's network
  assert.strictEqual(own.fan, 'aaaaaaaaaaaa'); assert.strictEqual(own.fanIP, '127.0.0.1'); assert.notStrictEqual(own.name, 'Windows');
  core.selected.heardAt = Date.now() - 31000;   // silent for a while (or this PC moved to another network)
  assert.strictEqual(core.ownAnnouncement().fan, null);
  const typed = makeCore(); typed.started = true; typed.connectManually('127.0.0.1');
  assert.strictEqual(typed.ownAnnouncement().fan, 'manual-127.0.0.1');   // the user connected to it just now
  const restored = makeCore({ manualIP: '127.0.0.1' }); restored.restoreManual('127.0.0.1');
  assert.strictEqual(restored.ownAnnouncement().fan, null);              // only remembered from last time
  restored.acceptPeer(peerSays({ fan: 'aaaaaaaaaaaa', fanIP: '127.0.0.1', direct: true, series: 'S2' }), '127.0.0.5');
  assert.strictEqual(restored.ownAnnouncement().fan, 'manual-127.0.0.1'); // a device that hears a fan there vouches for it
  finish(core); finish(typed); finish(restored);
});
check('a fan that is still answering cannot be moved to another address', () => {
  const core = makeCore();
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.9');
  assert.strictEqual(core.selected.ip, '127.0.0.1'); assert.strictEqual(core.saved['fanAddress.aaaaaaaaaaaa'], '127.0.0.1');
  core.selected.lastSeen = Date.now() - 4000;   // quiet at the old address: its address really changed
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.9');
  assert.strictEqual(core.selected.ip, '127.0.0.9');
  finish(core);
});
check("the fan's own word beats another device's report", () => {
  const core = makeCore();
  core.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  core.accept(stateOf('aaaaaaaaaaaa', 0x13, 'm1'), '127.0.0.1');
  const other = bits => peerSays({ fan: 'aaaaaaaaaaaa', fanIP: '127.0.0.1', state: bits, stateAt: Date.now() / 1000, stateAge: 0, series: 'S2', direct: true });
  const fan = core.selected;
  const earlier = (target, ms) => { target.listeningSince -= 60000; const f = target.selected; f.stateDate -= ms; f.directAt -= ms; };
  earlier(core, 2000);                                                     // the fan reported two seconds ago
  core.acceptPeer(other(0x15), '127.0.0.5');
  assert.strictEqual(fan.state.speed, 3); assert.ok(fan.verifyAt);         // not believed: the fan is asked instead
  core.acceptPeer(other(0x15), '127.0.0.5');
  assert.strictEqual(fan.state.speed, 3);                                  // still waiting for its answer
  core.accept(stateOf('aaaaaaaaaaaa', 0x13, 'm2'), '127.0.0.1');           // the fan answers: nothing changed
  core.acceptPeer(other(0x15), '127.0.0.5');
  assert.strictEqual(fan.state.speed, 3); assert.strictEqual(fan.stateVia, null);
  fan.verifyAt = Date.now() - 6000; fan.directAt = fan.stateDate = Date.now() - 5500;   // later: the same claim again
  core.acceptPeer(other(0x15), '127.0.0.5');
  assert.strictEqual(fan.state.speed, 3); assert.ok(Date.now() - fan.verifyAt < 1000);   // the fan is asked again
  fan.verifyAt = Date.now() - 1500;                                        // this time it stays silent: this PC can't hear it
  core.acceptPeer(other(0x15), '127.0.0.5');
  assert.strictEqual(fan.state.speed, 5); assert.strictEqual(fan.stateVia, 'Other device');
  const fresh = makeCore();                                                // nothing heard from the fan yet: shown at once
  fresh.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  fresh.acceptPeer(other(0x15), '127.0.0.5');
  assert.strictEqual(fresh.selected.state.speed, 5);
  const timed = makeCore();                                                // a timer may be running: never asked "no timer"
  timed.accept(parseFanPacket(Buffer.from('aaaaaaaaaaaa_S2')), '127.0.0.1');
  timed.accept(stateOf('aaaaaaaaaaaa', 0x010013, 'm1'), '127.0.0.1');
  earlier(timed, 2000);
  timed.acceptPeer(other(0x010015), '127.0.0.5');
  assert.strictEqual(timed.selected.verifyAt, undefined); assert.strictEqual(timed.selected.state.speed, 5);
  finish(core); finish(fresh); finish(timed);
});
check('silent fans make room when the list is full', () => {
  const core = makeCore();
  for (let i = 0; i < 32; i++) core.accept(parseFanPacket(Buffer.from(`${(0xa00000000000 + i).toString(16)}_S2`)), '127.0.0.1');
  core.accept(parseFanPacket(Buffer.from('bbbbbbbbbbbb_S2')), '127.0.0.1');
  assert.ok(!core.fans.some(f => f.id === 'bbbbbbbbbbbb'));                // full, and every fan is still answering
  for (const f of core.fans) f.lastSeen = Date.now() - 31000;
  core.accept(parseFanPacket(Buffer.from('bbbbbbbbbbbb_S2')), '127.0.0.1');
  assert.ok(core.fans.some(f => f.id === 'bbbbbbbbbbbb')); assert.ok(core.fans.some(f => f.id === core.selectedID));
  finish(core);
});
console.log(`PASS: ${count} Windows protocol and store checks`);
