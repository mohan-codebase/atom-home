'use strict';
// Preview helper (development only): when ATOM_CONTROL_SHOTS is a folder, saves a screenshot of every screen in
// dark and light, then quits. The screens are shown pretend states; nothing is heard from or sent to a real fan.
const fs = require('fs');
const path = require('path');
const { app, nativeTheme } = require('electron');
const { stateFromBits } = require('./core');

const fan = (bits, extra = {}) => ({
  id: 'aabbccddeeff', series: 'S2', ip: '192.168.1.50', manual: false, relayed: false, online: true, supported: true,
  state: bits == null ? null : stateFromBits(bits), changed: 'Changed just now', lastReport: 'just now', lastSeen: 'just now', ...extra,
});
const base = {
  fan: fan(0x13), fans: [{ id: 'aabbccddeeff', label: 'S2 · eeff' }], pending: null, ready: true, live: true, starting: false, freshOpen: false,
  connectionSummary: 'Connected · 2 devices', statusLine: null, stateDetail: 'Reported just now', message: null,
  needsSync: false, syncing: false, reconnecting: false, presenceError: null, deviceName: 'Desk PC',
  peers: [{ name: 'iPhone', platform: 'iPhone' }],
  settings: { appearance: 'system', animationPace: 1, lightBrightness: 80, shareDeviceName: true, manualIP: '' },
};
const gone = { ready: false, live: false };

/** Each screen: a file name, the pretend state, and what to open on top of it. */
const SCENES = [
  ['01-connecting', { fan: fan(0x13, { lastReport: '2h ago' }), live: false, starting: true, freshOpen: true }],
  ['02-main', {}],
  ['03-off', { fan: fan(0x03) }],
  ['04-boost', { fan: fan(0x16) }],
  ['05-changing-speed', { pending: { kind: 'speed', value: 5 } }],
  ['06-last-known', { fan: fan(0x14, { lastReport: '2m ago' }), live: false }],
  ['07-speed-card', {}, "openCard('speed')"],
  ['08-timer-card', {}, "timerChoice = 2; openCard('timer')"],
  ['09-devices', {}, "openCard('devices')"],
  ['10-connect-by-ip', {}, "openCard('connect')"],
  ['11-settings', { fan: fan(0x33) }, 'openSettings()'],
  ['12-settings-more', { fan: fan(0x33) }, "openSettings(); document.getElementById('settingsBody').scrollTop = 900"],
  ['12b-settings-custom', { fan: fan(0x33), settings: { ...base.settings, accent: 'custom', customAccent: '#E0763C' } }, "openSettings(); document.getElementById('settingsBody').scrollTop = 900"],
  ['13-searching', { ...gone, fan: null, fans: [], connectionSummary: 'Searching for fan' }],
  ['14-offline', { ...gone, fan: fan(0x13, { online: false, lastSeen: '40s ago' }), connectionSummary: 'Offline · seen 40s ago' }],
  ['15-unsupported', { ...gone, fan: fan(null, { series: 'I1', supported: false }), connectionSummary: 'Series I1 not supported' }],
];

module.exports = function takeShots(window, folder, getTray) {
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
  const run = code => window.webContents.executeJavaScript(code);
  const save = async name => fs.writeFileSync(path.join(folder, `${name}.png`), (await window.webContents.capturePage()).toPNG());
  window.webContents.once('did-finish-load', async () => {
    for (const theme of ['dark', 'light']) {
      nativeTheme.themeSource = theme;
      await wait(500);
      for (const [name, changes, open] of SCENES) {
        await run('closeAll(); timerChoice = 0');
        window.webContents.send('state', { ...base, ...changes, dark: theme === 'dark', version: app.getVersion() });
        await wait(250);
        if (open) await run(open);
        await wait(900);   // let cards rise and the fan reach its speed
        await save(`${name}-${theme}`);
      }
      // The tray panel, in every accent.
      const tray = getTray && getTray();
      if (tray) {
        tray.setPosition(40, 40); tray.showInactive();
        for (const accent of ['gold', 'rose', 'sage', 'lavender', 'silver', 'custom']) {
          tray.webContents.send('state', { ...base, settings: { ...base.settings, accent, customAccent: '#E0763C' }, dark: theme === 'dark', version: app.getVersion() });
          await wait(700);
          fs.writeFileSync(path.join(folder, `tray-${accent}-${theme}.png`), (await tray.webContents.capturePage()).toPNG());
        }
        tray.hide();
      }
    }
    app.quit();
  });
};
