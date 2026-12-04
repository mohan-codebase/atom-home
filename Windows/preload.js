'use strict';
const { contextBridge, ipcRenderer } = require('electron');

// The screen can only send these small action messages and receive state snapshots; it has no Node access.
contextBridge.exposeInMainWorld('atom', {
  send: action => ipcRenderer.send('action', action),
  onState: callback => ipcRenderer.on('state', (_event, state) => callback(state)),
  ready: () => ipcRenderer.send('ready'),
  onCommand: callback => ipcRenderer.on('command', (_event, command) => callback(command)),
});
