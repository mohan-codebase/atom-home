'use strict';
const { app, BrowserWindow, ipcMain, nativeImage, nativeTheme, screen, shell, Tray } = require('electron');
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
const USER_SETTINGS = ['appearance', 'accent', 'customAccent', 'animationPace', 'lightBrightness', 'shareDeviceName', 'manualIP'];
const ACCENTS = ['gold', 'rose', 'sage', 'lavender', 'silver', 'custom'];

const firstInstance = app.requestSingleInstanceLock();
if (!firstInstance) { app.quit(); }

let window = null, core = null, settings = null, tray = null, trayWindow = null, quitting = false;
// Development only: a folder to save screenshots of every screen into. The screens are fed pretend states,
// so in this mode the app never listens for, or sends anything to, a real fan.
const SHOTS = process.env.ATOM_CONTROL_SHOTS;

function applyTheme() {
  const choice = settings.get('appearance', 'system');
  nativeTheme.themeSource = ['light', 'dark'].includes(choice) ? choice : 'system';
  if (window) window.setBackgroundColor(nativeTheme.shouldUseDarkColors ? '#0C0E11' : '#F1ECE4');
}

function push() {
  if (SHOTS) return;
  const userSettings = {};
  for (const key of USER_SETTINGS) userSettings[key] = settings.get(key, undefined);
  const state = { ...core.snapshot(), settings: userSettings, dark: nativeTheme.shouldUseDarkColors, version: app.getVersion() };
  for (const w of [window, trayWindow]) if (w && !w.isDestroyed()) w.webContents.send('state', state);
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
  if (SHOTS) require('./shots')(window, SHOTS, () => trayWindow);
  // Links never open inside the app.
  window.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  window.webContents.on('will-navigate', event => event.preventDefault());
  // Closing the window keeps Atom Control in the tray, like the Mac app in the menu bar. Quit is in the tray panel.
  window.on('close', event => { if (!quitting && tray && !SHOTS) { event.preventDefault(); window.hide(); } });
  window.on('closed', () => { window = null; });
}

function showMain(openSettings) {
  if (!window) createWindow();
  if (window.isMinimized()) window.restore();
  window.show(); window.focus();
  if (openSettings) window.webContents.send('command', 'settings');
}

// MARK: Tray: the fan icon by the clock opens a small panel with the dial, like the Mac app's menu-bar panel.

const TRAY_SIZE = { width: 244, height: 300 };
function createTray() {
  const icon = nativeImage.createFromPath(path.join(__dirname, 'renderer', 'icon.png')).resize({ width: 16, height: 16 });
  tray = new Tray(icon);
  tray.setToolTip('Atom Control');
  trayWindow = new BrowserWindow({
    ...TRAY_SIZE, useContentSize: true, show: false, frame: false, resizable: false, movable: false, minimizable: false,
    maximizable: false, fullscreenable: false, skipTaskbar: true, alwaysOnTop: true, transparent: true,
    backgroundColor: '#00000000', title: 'Atom Control',
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true },
  });
  trayWindow.loadFile(path.join(__dirname, 'renderer', 'index.html'), { query: { view: 'tray' } });
  trayWindow.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  trayWindow.webContents.on('will-navigate', event => event.preventDefault());
  trayWindow.on('blur', () => { if (!SHOTS) trayWindow.hide(); });
  tray.on('click', () => { if (trayWindow.isVisible()) trayWindow.hide(); else showTray(); });
}
/** Opens the panel next to the tray icon: above it on a bottom taskbar, below it on a top one, inside the screen. */
function showTray() {
  const icon = tray.getBounds();
  const area = screen.getDisplayNearestPoint({ x: icon.x, y: icon.y }).workArea;
  let x = Math.round(icon.x + icon.width / 2 - TRAY_SIZE.width / 2);
  let y = icon.y > area.y + area.height / 2 ? icon.y - TRAY_SIZE.height - 8 : icon.y + icon.height + 8;
  x = Math.min(Math.max(x, area.x + 8), area.x + area.width - TRAY_SIZE.width - 8);
  y = Math.min(Math.max(y, area.y + 8), area.y + area.height - TRAY_SIZE.height - 8);
  trayWindow.setPosition(x, y);
  trayWindow.show(); trayWindow.focus();
  push();
}

app.whenReady().then(() => {
  if (!firstInstance) return;   // a second copy only brings the first one forward
  settings = new Settings(path.join(app.getPath('userData'), 'settings.json'));
  core = new FanCore(settings, { allowLoopback: process.env.ATOM_CONTROL_PREVIEW === '1' });
  applyTheme();
  createWindow();
  createTray();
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
      case 'open': if (trayWindow) trayWindow.hide(); showMain(!!action.settings); break;
      case 'quit': quitting = true; app.quit(); return;
      case 'setting':
        if (action.key === 'accent' && !ACCENTS.includes(action.value)) break;
        if (action.key === 'customAccent' && !/^#[0-9A-Fa-f]{6}$/.test(String(action.value))) break;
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

app.on('second-instance', () => { if (app.isReady() && core) showMain(false); });
app.on('before-quit', () => { quitting = true; });
app.on('will-quit', () => { if (core) core.stop(); if (settings) settings.flush(); });
app.on('window-all-closed', () => app.quit());
