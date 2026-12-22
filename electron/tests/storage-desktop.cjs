const assert = require('node:assert/strict');
const { mkdirSync, existsSync, readFileSync } = require('node:fs');
const { join, resolve } = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const childProcess = require('node:child_process');
const { app, dialog } = require('electron');

const root = resolve(process.env.YOUFY_STORAGE_FIXTURE);
const output = join(root, 'output');
const data = join(root, 'data');
mkdirSync(output, { recursive: true });
process.env.YOUFY_DATA_DIR = data;
process.env.YOUFY_DEVELOPMENT = '1';
app.setPath('userData', data);
const spawn = childProcess.spawn;
childProcess.spawn = (command, args, options) => spawn(command, args, { ...options, env: { ...options.env, YOUFY_MEDIA_DIR: root } });

let savePath;
let cancelDialog = false;
dialog.showOpenDialog = async () => cancelDialog ? { canceled: true, filePaths: [] } : { canceled: false, filePaths: [output] };
dialog.showSaveDialog = async () => ({ canceled: false, filePath: savePath });
let result = 1;
const watchdog = setTimeout(() => { console.error('Storage desktop smoke timed out.'); app.quit(); }, 100_000);

app.on('browser-window-created', (_event, window) => {
  window.webContents.once('did-finish-load', async () => {
    const run = code => window.webContents.executeJavaScript(code);
    const request = (method, path, body, idempotent = false) => run(`(async () => {
      const connection = await window.youfy.getConnection();
      const response = await fetch(connection.baseUrl + ${JSON.stringify(path)}, {
        method: ${JSON.stringify(method)}, headers: { 'X-YouFy-Session': connection.sessionToken,
        ${body ? "'Content-Type':'application/json'," : ''}
        ${idempotent ? "'Idempotency-Key':crypto.randomUUID()," : ''} }, body: ${body ? JSON.stringify(JSON.stringify(body)) : 'undefined'} });
      return [response.status, await response.json()];
    })()`);
    async function poll(read, matches) {
      for (let attempt = 0; attempt < 100; attempt += 1) {
        const value = await read();
        if (matches(value)) return value;
        await delay(200);
      }
      throw new Error('Estado esperado não apareceu.');
    }
    try {
      const connection = await run('window.youfy.getConnection()');
      assert.equal(connection.status, 'ready', connection.message);
      assert.equal(await run('typeof window.require'), 'undefined');
      if (process.env.YOUFY_STORAGE_REOPEN === '1') {
        const [, snapshot] = await request('GET', '/tasks');
        assert.equal(snapshot.tasks.filter(task => task.status === 'COMPLETED' && task.fileId).length, 3);
        assert.equal(snapshot.tasks.filter(task => task.status === 'CANCELLED').length, 1);
        assert.equal(snapshot.tasks.filter(task => task.errorCode === 'OUTPUT_COLLISION').length, 1);
        assert.ok(existsSync(join(output, 'Artist', 'Album', 'track-0.mp3')));
        result = 0;
        console.log('Desktop restart: persisted queue and published file verified.');
        return;
      }
      await assert.rejects(run("window.youfy.saveExport({fileId:'../../outside'})"));
      const destination = await run('window.youfy.chooseDestination()');
      assert.equal(destination.status, 'selected', JSON.stringify(destination));
      cancelDialog = true;
      assert.deepEqual(await run('window.youfy.chooseDestination()'), { status: 'cancelled' });
      const urls = ['aaaaaaaaaaa', 'bbbbbbbbbbb', 'ccccccccccc', 'slowfixture'].map(id => 'https://www.youtube.com/watch?v=' + id);
      const [importStatus, session] = await request('POST', '/imports', { urls });
      assert.equal(importStatus, 202);
      const [, imported] = await poll(() => request('GET', '/imports/' + session.id), ([, body]) => body.status === 'completed');
      const items = imported.items.map((item, index) => ({ importItemId: item.id, destinationGrantId: destination.grantId,
        quality: 128, qualityWarningAcknowledged: true, fileName: 'track-' + index,
        organizeByArtistAlbum: index === 0, metadata: item.suggestedMetadata }));
      const submit = async items => {
        const [status, batch] = await request('POST', '/tasks', { items }, true);
        assert.equal(status, 202, JSON.stringify(batch));
        assert.equal(batch.accepted.length, items.length, JSON.stringify(batch));
        return batch.accepted;
      };
      const task = id => async () => (await request('GET', '/tasks'))[1].tasks.find(task => task.id === id);
      const [single] = await submit([items[0]]);
      const done = await poll(task(single.id), value => value?.status === 'COMPLETED' || value?.status === 'FAILED');
      assert.equal(done.status, 'COMPLETED', JSON.stringify(done));
      const original = join(output, 'Artist', 'Album', 'track-0.mp3');
      const bytes = readFileSync(original);
      assert.ok(bytes.length > 1000);
      const batch = await submit(items.slice(1, 3));
      const files = await Promise.all(batch.map(entry => poll(task(entry.id), value => value?.status === 'COMPLETED')));
      const [slow] = await submit([items[3]]);
      await poll(task(slow.id), value => value?.status === 'PROCESSING');
      await request('POST', '/tasks/' + slow.id + '/cancel');
      await poll(task(slow.id), value => value?.status === 'CANCELLED');
      assert.ok(!existsSync(join(output, 'track-3.mp3')));
      assert.equal((await request('POST', '/tasks/' + single.id + '/cancel'))[0], 409);
      const [collision] = await submit([items[0]]);
      const failed = await poll(task(collision.id), value => value?.status === 'FAILED');
      assert.equal(failed.errorCode, 'OUTPUT_COLLISION');
      assert.deepEqual(readFileSync(original), bytes);
      savePath = join(output, 'copy.mp3');
      const exportResult = await run(`window.youfy.saveExport({fileId:'${done.fileId}'})`);
      assert.equal(exportResult.saved, true, JSON.stringify(exportResult));
      assert.deepEqual(readFileSync(savePath), bytes);
      const blocked = await run(`window.youfy.saveExport({fileId:'${done.fileId}'})`);
      assert.equal(blocked.saved, false);
      assert.match(blocked.message, /já existe/i);
      savePath = join(output, 'batch.zip');
      const zipResult = await run(`window.youfy.saveExport({fileIds:${JSON.stringify(files.map(file => file.fileId))}})`);
      assert.equal(zipResult.saved, true, JSON.stringify(zipResult));
      const zip = readFileSync(savePath);
      assert.equal(zip.readUInt32LE(0), 0x04034b50);
      assert.ok(zip.includes('track-1.mp3') && zip.includes('track-2.mp3'));
      await run("document.querySelector('a[href=\"/fila\"]').click()");
      await poll(() => run("[...document.querySelectorAll('button')].filter(button => button.textContent.trim() === 'Salvar MP3').length"), count => count === 3);
      result = 0;
      console.log('Desktop: importação controlada, MP3 individual e em lote, cancelamento, colisão, download e ZIP verificados.');
    } catch (error) { console.error(error); }
    finally { window.close(); }
  });
});

app.once('will-quit', event => { event.preventDefault(); clearTimeout(watchdog); app.exit(result); });
require('../dist/main/index');
