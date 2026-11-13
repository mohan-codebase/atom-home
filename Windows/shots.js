'use strict';
// Preview helper (development only): when ATOM_CONTROL_SHOTS is a folder, saves screenshots of the main screen
// and the Settings sheet in dark and light, then quits. Never sends anything to the fan.
const fs = require('fs');
const path = require('path');
const { app, nativeTheme } = require('electron');

module.exports = function takeShots(window, folder) {
  const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
  const save = async name => fs.writeFileSync(path.join(folder, `${name}.png`), (await window.webContents.capturePage()).toPNG());
  window.webContents.once('did-finish-load', async () => {
    await wait(5000);
    for (const theme of ['dark', 'light']) {
      nativeTheme.themeSource = theme;
      await wait(600);
      await window.webContents.executeJavaScript('closeSheet()');
      await wait(300); await save(`main-${theme}`);
      await window.webContents.executeJavaScript("openSheet('settings')");
      await wait(500); await save(`settings-${theme}`);
      await window.webContents.executeJavaScript("document.getElementById('sheetBody').scrollTop = 900");
      await wait(300); await save(`settings2-${theme}`);
    }
    app.quit();
  });
};
