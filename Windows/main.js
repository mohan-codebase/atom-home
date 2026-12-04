'use strict';
const { app, BrowserWindow, ipcMain, nativeTheme, screen, shell } = require('electron');
const path = require('path');
const fs = require('fs');
const { FanCore } = require('./core');

// Settings live in one small JSON file in the app's own folder (%APPDATA%\Atom Control on Windows).
class Settings {
  constructor(file) {
    this.file = file;
    try { this.values = JSON.parse(fs.readFileSync(file, 'utf8')); } catch { this.values = {}; }
  }
  get(key, fallback) { return Object.prototype.hasOwnProperty.call(this.values, key) ? this.values[key] : fallback; }
  set(key, value) {
    this.values[key] = value;
    clearTimeout(this.saveTimer);
    this.saveTimer = setTimeout(() => {
      try { fs.mkdirSync(path.dirname(this.file), { recursive: true }); fs.writeFileSync(this.file, JSON.stringify(this.values)); } catch {}
    }, 300);
  }
  /** Writes any change still waiting, so a setting changed just before quitting isn't lost. */
  flush() {
    if (!this.saveTimer) return;
    clearTimeout(this.saveTimer); this.saveTimer = null;
    try { fs.mkdirSync(path.dirname(this.file), { recursive: true }); fs.writeFileSync(this.file, JSON.stringify(this.values)); } catch {}
  }
}

const SUPPORT_EMAIL = 'mohanavenkatesh.a@icloud.com';
const USER_SETTINGS = ['appearance', 'animationPace', 'lightBrightness', 'shareDeviceName', 'manualIP'];

const firstInstance = app.requestSingleInstanceLock();
if (!firstInstance) { app.quit(); }

let window = null, core = null, settings = null;
// Development only: a folder to save screenshots of every screen into. The screens are fed pretend states,
// so in this mode the app never listens for, or sends anything to, a real fan.
const SHOTS = process.env.ATOM_CONTROL_SHOTS;

function applyTheme() {
  const choice = settings.get('appearance', 'system');
  nativeTheme.themeSource = ['light', 'dark'].includes(choice) ? choice : 'system';
  if (window) window.setBackgroundColor(nativeTheme.shouldUseDarkColors ? '#0C0E11' : '#F1ECE4');
}

function push() {
  if (SHOTS || !window || window.isDestroyed()) return;
  const userSettings = {};
  for (const key of USER_SETTINGS) userSettings[key] = settings.get(key, undefined);
  window.webContents.send('state', { ...core.snapshot(), settings: userSettings, dark: nativeTheme.shouldUseDarkColors,
                                     version: app.getVersion() });
}

function createWindow() {
  // As tall as the phone design where the screen allows; the layout shrinks the ring on a short laptop screen.
  const height = Math.max(640, Math.min(820, screen.getPrimaryDisplay().workAreaSize.height - 60));
  window = new BrowserWindow({
    width: 400, height, useContentSize: true, resizable: false, maximizable: false, fullscreenable: false,
    title: 'Atom Control', autoHideMenuBar: true, show: false,
    backgroundColor: nativeTheme.shouldUseDarkColors ? '#0C0E11' : '#F1ECE4',
    icon: path.join(__dirname, 'renderer', 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true },
  });
  window.setMenu(null);
  window.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  window.once('ready-to-show', () => window.show());
  if (SHOTS) require('./shots')(window, SHOTS);
  // Links never open inside the app.
  window.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  window.webContents.on('will-navigate', event => event.preventDefault());
  window.on('closed', () => { window = null; });
}

app.whenReady().then(() => {
  if (!firstInstance) return;   // a second copy only brings the first one forward
  settings = new Settings(path.join(app.getPath('userData'), 'settings.json'));
  core = new FanCore(settings, { allowLoopback: process.env.ATOM_CONTROL_PREVIEW === '1' });
  applyTheme();
  createWindow();
  core.on('change', push);
  nativeTheme.on('updated', push);
  if (!SHOTS) core.start();

  ipcMain.on('action', (_event, action) => {
    if (!action || typeof action !== 'object') return;
    switch (action.type) {
      case 'speed': core.send({ kind: 'speed', value: Number(action.value) }); break;
      case 'power': core.send({ kind: 'power', value: core.nextPower() }); break;   // decided here, where an unknown state is handled
      case 'sleep': core.send({ kind: 'sleep', value: !!action.value }); break;
      case 'light': core.toggleLight(); break;
      case 'brightness': {
        const value = Math.round(Number(action.value) / 10) * 10;
        if (value >= 10 && value <= 100) { settings.set('lightBrightness', value); core.send({ kind: 'brightness', value }); }
        break;
      }
      case 'timer': core.send({ kind: 'timer', value: Number(action.value) }); break;
      case 'connect': if (core.selected) core.reconnect(); break;
      case 'sync': core.sync(); break;
      case 'select': if (typeof action.value === 'string') core.select(action.value); break;
      case 'manual': core.connectManually(String(action.value || '')); break;
      case 'setting':
        if (USER_SETTINGS.includes(action.key)) {
          settings.set(action.key, action.value);
          if (action.key === 'appearance') applyTheme();
        }
        break;
      case 'support': shell.openExternal(`mailto:${SUPPORT_EMAIL}?subject=Atom%20Control%20${app.getVersion()}%20support`); break;
    }
    push();
  });
  ipcMain.on('ready', push);
});

app.on('second-instance', () => { if (window) { if (window.isMinimized()) window.restore(); window.focus(); } });
app.on('window-all-closed', () => { if (core) core.stop(); if (settings) settings.flush(); app.quit(); });
