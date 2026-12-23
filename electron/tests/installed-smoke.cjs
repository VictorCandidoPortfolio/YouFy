const assert = require('node:assert/strict');
const { spawn, execFileSync } = require('node:child_process');
const { existsSync, mkdirSync, readFileSync, rmSync } = require('node:fs');
const { dirname, join, resolve } = require('node:path');
const { once } = require('node:events');
const { setTimeout: delay } = require('node:timers/promises');

const [exeArg, profileArg, stage] = process.argv.slice(2);
const exe = resolve(exeArg), profile = resolve(profileArg);
const resources = join(dirname(exe), 'resources');
const stagedResources = ['app.asar', 'manifest.json', 'backend/youfy-backend.jar', 'java/bin/java.exe',
  'media/ffmpeg/bin/ffmpeg.exe', 'media/ffmpeg/bin/ffprobe.exe', 'media/yt-dlp.exe', 'media/deno/deno.exe'];
for (const file of stagedResources) assert.ok(existsSync(join(resources, file)), file);
mkdirSync(profile, { recursive: true });
const portPath = join(profile, 'DevToolsActivePort');
rmSync(portPath, { force: true });

async function until(read, description, timeout = 45_000) {
  const until = Date.now() + timeout;
  while (Date.now() < until) {
    const found = await read();
    if (found) return found;
    await delay(200);
  }
  throw new Error(description);
}

async function connect(port) {
  const tabs = await (await fetch('http://127.0.0.1:' + port + '/json/list')).json();
  const window = tabs.find(tab => tab.url.startsWith('app://youfy/'));
  if (!window) return;
  const socket = new WebSocket(window.webSocketDebuggerUrl);
  await once(socket, 'open');
  const pending = new Map();
  let id = 0;
  socket.addEventListener('message', event => {
    const message = JSON.parse(event.data);
    pending.get(message.id)?.(message);
    pending.delete(message.id);
  });
  const send = (method, params = {}) => {
    const key = ++id;
    socket.send(JSON.stringify({ id: key, method, params }));
    return new Promise((done, reject) => {
      const timer = setTimeout(() => { pending.delete(key); reject(new Error('Comando de teste sem resposta: ' + method)); }, 10_000);
      pending.set(key, reply => { clearTimeout(timer); done(reply); });
    });
  };
  return {
    close: () => socket.close(),
    shutdown: () => socket.send(JSON.stringify({ id: ++id, method: 'Browser.close' })),
    async evaluate(expression) {
      const reply = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
      if (reply.error || reply.result.exceptionDetails) {
        const reason = reply.error?.message ?? reply.result.exceptionDetails.exception?.description ?? reply.result.exceptionDetails.text;
        throw new Error('Falha ao executar cenário da interface: ' + reason);
      }
      return reply.result.result.value;
    },
  };
}

(async () => {
  const system = process.env.SystemRoot || 'C:\\Windows';
  const env = Object.fromEntries(Object.entries(process.env).filter(([key]) =>
    !['PATH', 'JAVA_HOME', 'YOUFY_JAVA', 'YOUFY_DATA_DIR'].includes(key.toUpperCase())));
  env.Path = join(system, 'System32');
  const tools = [
    ['java/bin/java.exe', '-version'], ['media/ffmpeg/bin/ffmpeg.exe', '-version'],
    ['media/ffmpeg/bin/ffprobe.exe', '-version'], ['media/yt-dlp.exe', '--version'], ['media/deno/deno.exe', '--version'],
  ];
  for (const [file, arg] of tools) execFileSync(join(resources, file), [arg], { env, timeout: 20_000, windowsHide: true, stdio: 'ignore' });
  const child = spawn(exe, ['--user-data-dir=' + profile, '--remote-debugging-port=0', '--remote-debugging-address=127.0.0.1'],
    { env, windowsHide: true, stdio: 'ignore' });
  const exit = once(child, 'exit');
  let browser;
  try {
    const port = await until(() => {
      if (!existsSync(portPath)) return null;
      const port = Number(readFileSync(portPath, 'utf8').split(/\r?\n/)[0]);
      return port > 0 && port < 65536 ? port : null;
    }, 'Janela empacotada não anunciou o canal de teste.');
    browser = await until(() => connect(port).catch(() => null), 'A interface empacotada não abriu.');
    await until(() => browser.evaluate("document.body?.textContent?.includes('Backend local conectado')").catch(() => false),
      'Backend empacotado indisponível.');
    const childPids = execFileSync(join(system, 'System32/WindowsPowerShell/v1.0/powershell.exe'),
      ['-NoProfile', '-Command', `(Get-CimInstance Win32_Process -Filter "ParentProcessId=${child.pid} AND Name='java.exe'").ProcessId`],
      { encoding: 'utf8', windowsHide: true, timeout: 10_000 });
    const backendPid = Number(childPids.trim());
    assert.ok(backendPid > 0, 'Processo Java empacotado não encontrado.');
    const [base, prefs] = await browser.evaluate(`(async () => {
      const current = await window.youfy.getConnection();
      const result = await fetch(current.baseUrl + '/settings', { headers: { 'X-YouFy-Session': current.sessionToken } });
      return [current.baseUrl, await result.json()];
    })()`);
    if (stage === 'install') {
      assert.equal(prefs.quality, 192);
      assert.equal(await browser.evaluate(`(async () => {
        const current = await window.youfy.getConnection();
        const result = await fetch(current.baseUrl + '/settings', { method:'PUT',
          headers: { 'X-YouFy-Session': current.sessionToken, 'Content-Type':'application/json' },
          body: JSON.stringify({quality:256,maxConcurrent:3}) });
        return result.status;
      })()`), 200);
    } else {
      assert.equal(prefs.quality, 256);
      assert.equal(prefs.maxConcurrent, 3);
    }
    assert.ok(existsSync(join(profile, 'db', 'youfy.sqlite')));
    browser.shutdown();
    const [code] = await Promise.race([exit, delay(15_000, undefined, { ref: false }).then(() => [null])]);
    assert.equal(code, 0);
    await assert.rejects(fetch(base + '/ready', { signal: AbortSignal.timeout(2_000) }));
    assert.throws(() => process.kill(backendPid, 0), { code: 'ESRCH' });
    console.log('Pacote instalado pronto, preferências verificadas e API encerrada.');
  } finally {
    browser?.close();
    if (child.exitCode === null) child.kill();
  }
})().catch(error => { console.error(error.message); process.exitCode = 1; });
