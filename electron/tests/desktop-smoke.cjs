const assert = require('node:assert/strict');
const { mkdtempSync, mkdirSync } = require('node:fs');
const { join, resolve } = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const { app } = require('electron');

const local = resolve(__dirname, '..', '..', '.local');
mkdirSync(local, { recursive: true });
const data = mkdtempSync(join(local, 'desktop-smoke-'));
process.env.YOUFY_DATA_DIR = data;
process.env.YOUFY_DEVELOPMENT = '1';
app.setPath('userData', data);
const music = join(data, 'music');
mkdirSync(music, { recursive: true });
app.setPath('music', music);

let baseUrl;
let result = 1;
const watchdog = setTimeout(() => {
  console.error('Desktop smoke did not complete.');
  app.quit();
}, 70_000);

app.on('browser-window-created', (_event, window) => {
  window.webContents.once('did-finish-load', async () => {
    try {
      const state = await window.webContents.executeJavaScript('window.youfy.getConnection()');
      assert.equal(state.status, 'ready', state.message);
      baseUrl = state.baseUrl;
      assert.equal(await window.webContents.executeJavaScript('typeof window.require'), 'undefined');

      let connected = false;
      for (let attempt = 0; attempt < 50 && !connected; attempt += 1) {
        connected = await window.webContents.executeJavaScript(
          "document.querySelector('[role=status]')?.textContent?.includes('conectado') ?? false",
        );
        if (!connected) await delay(200);
      }
      assert.ok(connected, 'Angular did not confirm authenticated readiness');
      await window.webContents.executeJavaScript("document.querySelector('a[href=\"/fila\"]').click()");
      for (let attempt = 0; attempt < 20 && !window.webContents.getURL().endsWith('/fila'); attempt += 1) {
        await delay(100);
      }
      assert.match(window.webContents.getURL(), /\/fila$/);
      result = 0;
    } catch (error) {
      console.error(error.message);
    } finally {
      window.close();
    }
  });
});

app.once('will-quit', (event) => {
  event.preventDefault();
  clearTimeout(watchdog);
  void (async () => {
    try {
      if (baseUrl) {
        await assert.rejects(fetch(baseUrl + '/ready', { signal: AbortSignal.timeout(2_000) }));
      }
      if (result === 0) console.log('Desktop: authenticated startup, Angular navigation and backend shutdown verified.');
    } catch (error) {
      console.error(error.message);
      result = 1;
    } finally {
      app.exit(result);
    }
  })();
});

require('../dist/main/index');
