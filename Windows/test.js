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
const finish = core => { clearTimeout(core.expiry); try { core.sendSocket && core.sendSocket.close(); } catch {} };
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
  core.send({ kind: 'power', value: true }); clearTimeout(core.expiry); core.pending = null;   // no reply ever arrives
  assert.strictEqual(core.nextPower(), false);
  core.send({ kind: 'power', value: false }); clearTimeout(core.expiry); core.pending = null;
  assert.strictEqual(core.nextPower(), true);
  core.send({ kind: 'light', value: true }); clearTimeout(core.expiry); core.pending = null;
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
console.log(`PASS: ${count} Windows protocol and store checks`);
