const assert = require('node:assert/strict');
const { mkdirSync, existsSync, readFileSync } = require('node:fs');
const { join, resolve } = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const childProcess = require('node:child_process');
const { app, dialog } = require('electron');

const root = resolve(process.env.YOUFY_STORAGE_FIXTURE);
const output = join(root, 'output');
const data = join(root, 'data');
const music = join(root, 'music');
mkdirSync(output, { recursive: true });
mkdirSync(music, { recursive: true });
process.env.YOUFY_DATA_DIR = data;
process.env.YOUFY_DEVELOPMENT = '1';
app.setPath('userData', data);
app.setPath('music', music);
const spawn = childProcess.spawn;
childProcess.spawn = (command, args, options) => spawn(command, args, { ...options, env: { ...options.env, YOUFY_MEDIA_DIR: root } });

let savePath;
let cancelDialog = false;
dialog.showOpenDialog = async (_window, options) => cancelDialog ? { canceled: true, filePaths: [] }
  : { canceled: false, filePaths: [options.properties.includes('openFile') ? join(root, 'cover.png') : output] };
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
        const [settingsStatus, preferences] = await request('GET', '/settings');
        assert.equal(settingsStatus, 200);
        assert.deepEqual(preferences, { quality: 256, maxConcurrent: 3, destinationDisplayPath: output });
        await run("document.querySelector('a[href=\"/configuracoes\"]').click()");
        await poll(() => run("document.querySelector('select[name=quality]')?.value === '256' && document.querySelector('input[name=maxConcurrent]')?.value === '3'"), Boolean);
        const [, snapshot] = await request('GET', '/tasks');
        assert.equal(snapshot.tasks.filter(task => task.status === 'COMPLETED' && task.fileId).length, 3);
        assert.equal(snapshot.tasks.filter(task => task.status === 'CANCELLED').length, 1);
        assert.equal(snapshot.tasks.filter(task => task.errorCode === 'OUTPUT_COLLISION').length, 1);
        const published = join(output, 'Artist', 'Album', 'track-0.mp3');
        assert.ok(existsSync(published));
        const [historyStatus, history] = await request('GET', '/history?status=COMPLETED&q=' + encodeURIComponent('TÍTULO EDITADO'));
        assert.equal(historyStatus, 200, JSON.stringify(history));
        assert.equal(history.total, 1);
        assert.equal(history.items[0].filePath, published);
        await run("document.querySelector('a[href=\"/historico\"]').click()");
        await poll(() => run("document.body.textContent.includes('Título editado')"), Boolean);
        await run(`(() => {
          const form = document.querySelector('form');
          form.querySelector('input[name=q]').value = 'TÍTULO EDITADO';
          form.querySelector('select[name=status]').value = 'COMPLETED';
          form.querySelector('button[type=submit]').click();
        })()`);
        await poll(() => run("document.querySelectorAll('[data-history-entry]').length === 1 && document.body.textContent.includes('Arquivo disponível')"), Boolean);
        const button = label => run(`[...document.querySelectorAll('button')].find(button => button.textContent.trim() === ${JSON.stringify(label)})?.click()`);
        await button('Remover registro');
        await button('Confirmar remoção');
        await poll(() => run("document.body.textContent.includes('Registro removido do histórico.')"), Boolean);
        assert.ok(existsSync(published));
        assert.equal((await request('GET', '/history?status=COMPLETED'))[1].total, 2);
        result = 0;
        console.log('Desktop restart: persisted queue, history and removal preserving the MP3 verified.');
        return;
      }
      await assert.rejects(run("window.youfy.saveExport({fileId:'../../outside'})"));
      const destination = await run('window.youfy.chooseDestination()');
      assert.equal(destination.status, 'selected', JSON.stringify(destination));
      const [, initialPrefs] = await request('GET', '/settings');
      assert.equal(initialPrefs.destinationDisplayPath, join(music, 'YouFy'));
      const [saved] = await request('PUT', '/settings', { quality: 256, maxConcurrent: 3, destinationGrantId: destination.grantId });
      assert.equal(saved, 200);
      cancelDialog = true;
      assert.deepEqual(await run('window.youfy.chooseDestination()'), { status: 'cancelled' });
      const urls = ['aaaaaaaaaaa', 'bbbbbbbbbbb', 'ccccccccccc', 'slowfixture'].map(id => 'https://www.youtube.com/watch?v=' + id);
      urls.push('https://youtu.be/aaaaaaaaaaa', 'https://youtu.be/unavailable', 'invalida');
      const [importStatus, session] = await request('POST', '/imports', { urls });
      assert.equal(importStatus, 202);
      const [, imported] = await poll(() => request('GET', '/imports/' + session.id), ([, body]) => body.status === 'completed');
      assert.deepEqual(imported.items.filter(item => item.issue).map(item => item.issue), ['DUPLICATE', 'UNAVAILABLE', 'INVALID_URL']);
      const items = imported.items.filter(item => !item.issue).map((item, index) => ({ importItemId: item.id, destinationGrantId: destination.grantId,
        quality: 128, qualityWarningAcknowledged: true, fileName: 'track-' + index,
        organizeByArtistAlbum: index === 0, metadata: item.suggestedMetadata }));
      delete items[1].quality;
      delete items[1].destinationGrantId;
      assert.deepEqual(await run('window.youfy.chooseCover()'), { cancelled: true });
      cancelDialog = false;
      const [coverStatus, cover] = await run(`(async () => {
        const connection = await window.youfy.getConnection();
        const choice = await window.youfy.chooseCover();
        const response = await fetch(connection.baseUrl + '/covers', {
          method: 'POST', headers: { 'Content-Type': 'application/octet-stream', 'X-YouFy-Session': connection.sessionToken },
          body: choice.bytes,
        });
        return [response.status, await response.json()];
      })()`);
      assert.equal(coverStatus, 201, JSON.stringify(cover));
      Object.assign(items[0], { coverId: cover.id, coverSource: 'local', startMs: 500, endMs: 1500 });
      Object.assign(items[0].metadata, { title: 'Título editado', genre: 'Jazz', year: 2024, trackNumber: 8 });
      const submit = async items => {
        const [status, batch] = await request('POST', '/tasks', { items }, true);
        assert.equal(status, 202, JSON.stringify(batch));
        assert.equal(batch.accepted.length, items.length, JSON.stringify(batch));
        return batch.accepted;
      };
      const task = id => async () => (await request('GET', '/tasks'))[1].tasks.find(task => task.id === id);
      const [single, ...batch] = await submit(items.slice(0, 3));
      const done = await poll(task(single.id), value => value?.status === 'COMPLETED' || value?.status === 'FAILED');
      assert.equal(done.status, 'COMPLETED', JSON.stringify(done));
      const original = join(output, 'Artist', 'Album', 'track-0.mp3');
      const bytes = readFileSync(original);
      assert.ok(bytes.length > 1000);
      const probe = JSON.parse(childProcess.execFileSync(process.env.YOUFY_STORAGE_FFPROBE,
        ['-v', 'error', '-show_streams', '-show_format', '-of', 'json', original], { encoding: 'utf8' }));
      for (const [tag, value] of Object.entries({ title: 'Título editado', artist: 'Artist', album: 'Album', genre: 'Jazz', date: '2024', track: '8' })) {
        assert.equal(probe.format.tags[tag], value);
      }
      assert.equal(probe.streams.find(stream => stream.disposition.attached_pic === 1)?.width, 16);
      const files = await Promise.all(batch.map(entry => poll(task(entry.id), value => value?.status === 'COMPLETED')));
      const [slow] = await submit([items[3]]);
      await poll(task(slow.id), value => value?.status === 'PROCESSING');
      await run("document.querySelector('a[href=\"/configuracoes\"]').click()");
      await poll(() => run("document.querySelector('input[name=maxConcurrent]')?.value === '3'"), Boolean);
      await run("document.querySelector('a[href=\"/fila\"]').click()");
      await poll(() => run("document.body.textContent.includes('Processando')"), Boolean);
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
