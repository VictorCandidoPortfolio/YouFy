import { app, BrowserWindow, dialog, ipcMain, protocol, session } from 'electron';
import { watchFile, unwatchFile } from 'node:fs';
import { readFile, realpath } from 'node:fs/promises';
import { extname, isAbsolute, join, relative, resolve, sep } from 'node:path';
import { BackendProcess, validSender } from './bootstrap';
import { chooseDestination, exportSelection, saveExport } from './storage';
import { readCover } from './cover';

const url = 'app://youfy';
const windowsAppId = 'io.youfy.desktop'; // Matches appId in electron-builder.cjs.
const routes = new Set(['/', '/importacao', '/fila', '/historico', '/configuracoes']);
const contentTypes: Record<string, string> = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
};
let window: BrowserWindow | null = null;
let stopping = false;
let stopped = false;
const backend = new BackendProcess((status) => {
  const connection = backend.getConnection();
  if (window && !window.isDestroyed()) {
    window.webContents.send('youfy:backend-status', {
      status, message: connection.status === 'unavailable' ? connection.message : undefined,
    });
  }
});

protocol.registerSchemesAsPrivileged([{
  scheme: 'app',
  privileges: { standard: true, secure: true, supportFetchAPI: true, corsEnabled: true },
}]);

const profile = app.commandLine.getSwitchValue('user-data-dir');
if (profile && isAbsolute(profile)) app.setPath('userData', profile);
if (process.platform === 'win32') app.setAppUserModelId(windowsAppId);

if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => window?.focus());
  app.on('window-all-closed', () => app.quit());
  app.on('before-quit', (event) => {
    if (stopped) return;
    event.preventDefault();
    if (stopping) return;
    stopping = true;
    void backend.stop().finally(() => {
      stopped = true;
      app.quit();
    });
  });
  void app.whenReady().then(start).catch(() => app.quit());
}

async function start(): Promise<void> {
  const project = resolve(__dirname, '..', '..', '..');
  const windowsIcon = process.platform === 'win32'
    ? join(app.isPackaged ? process.resourcesPath : join(project, 'electron'), 'assets', 'youfy.ico')
    : undefined;
  const development = !app.isPackaged && process.env['YOUFY_DEVELOPMENT'] === '1';
  const rendererRoot = await realpath(app.isPackaged
    ? join(app.getAppPath(), 'renderer')
    : join(project, 'frontend', 'dist', 'youfy', 'browser'));
  const java = app.isPackaged ? join(process.resourcesPath, 'java', 'bin', 'java.exe')
    : process.env['YOUFY_JAVA'] ?? join(process.env['JAVA_HOME'] ?? '', 'bin', 'java.exe');
  const jar = app.isPackaged ? join(process.resourcesPath, 'backend', 'youfy-backend.jar')
    : join(project, 'backend', 'target', 'youfy-backend-0.1.2.jar');
  if (development) {
    app.setName('YouFy Development');
  }
  const data = !app.isPackaged && process.env['YOUFY_DATA_DIR']
    ? resolve(process.env['YOUFY_DATA_DIR']) : app.getPath('userData');
  try {
    const media = app.isPackaged ? join(process.resourcesPath, 'media') : join(project, '.local', 'media');
    let musicDirectory: string | undefined;
    try { if (!profile) musicDirectory = app.getPath('music'); } catch { /* The user can choose a destination. */ }
    await backend.start(java, jar, data, development, media, musicDirectory);
  } catch (error) {
    backend.unavailable(error);
    const connection = backend.getConnection();
    if (connection.status === 'unavailable') {
      console.error('[YouFy] %s Log do backend: %s', connection.message, join(data, 'logs', 'backend.log'));
    }
  }
  if (stopping) {
    await backend.stop();
    return;
  }

  session.defaultSession.setPermissionRequestHandler((_contents, _permission, callback) => callback(false));
  session.defaultSession.setPermissionCheckHandler(() => false);
  protocol.handle('app', async (request) => {
    const requestUrl = new URL(request.url);
    if (request.method !== 'GET' || requestUrl.host !== 'youfy' || requestUrl.username || requestUrl.password) {
      return new Response(null, { status: 403 });
    }
    let pathname: string;
    try {
      pathname = decodeURIComponent(requestUrl.pathname);
    } catch {
      return new Response(null, { status: 404 });
    }
    if (!/^\/[\w./-]*$/.test(pathname) || pathname.split('/').includes('..')) {
      return new Response(null, { status: 404 });
    }
    const name = routes.has(pathname) ? 'index.html' : pathname.slice(1);
    const type = contentTypes[extname(name)];
    if (!type) return new Response(null, { status: 404 });
    try {
      const path = await realpath(join(rendererRoot, name));
      const fromRoot = relative(rendererRoot, path);
      if (!fromRoot || isAbsolute(fromRoot) || fromRoot === '..' || fromRoot.startsWith('..' + sep)) {
        return new Response(null, { status: 404 });
      }
      const connection = backend.getConnection();
      const target = connection.status === 'ready' ? new URL(connection.baseUrl).origin : "'none'";
      const policy = "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' blob:; "
        + "font-src 'self'; base-uri 'self'; frame-ancestors 'none'; connect-src " + target;
      const headers = { 'Content-Type': type, 'Content-Security-Policy': policy, 'X-Content-Type-Options': 'nosniff' };
      return new Response(new Uint8Array(await readFile(path)), { headers });
    } catch {
      return new Response(null, { status: 404 });
    }
  });

  ipcMain.handle('youfy:connection', (event, ...args: unknown[]) => {
    if (args.length || !validSender(window, event)) throw new Error('IPC negado.');
    return backend.getConnection();
  });
  ipcMain.handle('youfy:destination', async (event, ...args: unknown[]) => {
    if (args.length || !window || !validSender(window, event)) throw new Error('IPC negado.');
    const result = await dialog.showOpenDialog(window, { title: 'Escolher pasta de destino', properties: ['openDirectory'] });
    return chooseDestination(result.canceled ? undefined : result.filePaths[0], path => backend.control('chooseDestination', { path }));
  });
  ipcMain.handle('youfy:cover', async (event, ...args: unknown[]) => {
    if (args.length || !window || !validSender(window, event)) throw new Error('IPC negado.');
    const result = await dialog.showOpenDialog(window, { title: 'Escolher imagem de capa',
      properties: ['openFile'], filters: [{ name: 'PNG e JPEG', extensions: ['png', 'jpg', 'jpeg'] }] });
    return readCover(result.canceled ? undefined : result.filePaths[0]);
  });
  ipcMain.handle('youfy:save-export', async (event, ...args: unknown[]) => {
    if (args.length !== 1 || !window || !validSender(window, event)) throw new Error('IPC negado.');
    const selection = exportSelection(args[0]);
    if (!selection) throw new Error('Seleção inválida.');
    const extension = 'fileId' in selection ? 'mp3' : 'zip';
    const result = await dialog.showSaveDialog(window, {
      title: 'Salvar exportação', defaultPath: 'youfy.' + extension,
      filters: [{ name: extension.toUpperCase(), extensions: [extension] }],
    });
    if (result.canceled || !result.filePath) return { cancelled: true, saved: false };
    if (extname(result.filePath).toLowerCase() !== '.' + extension) {
      return { cancelled: false, saved: false, message: 'Use a extensão .' + extension + ' para salvar a exportação.' };
    }
    return saveExport(backend, selection, result.filePath);
  });
  const mainWindow = new BrowserWindow({
    icon: windowsIcon,
    show: false,
    width: 1024,
    height: 720,
    webPreferences: {
      preload: join(__dirname, '..', 'preload', 'index.js'),
      contextIsolation: true,
      sandbox: true,
      nodeIntegration: false,
    },
  });
  if (windowsIcon) {
    mainWindow.setAppDetails({ appId: windowsAppId, appIconPath: windowsIcon });
  }
  window = mainWindow;
  mainWindow.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  mainWindow.webContents.on('will-navigate', (event) => event.preventDefault());
  mainWindow.webContents.on('will-attach-webview', (event) => event.preventDefault());
  mainWindow.once('ready-to-show', () => mainWindow.show());
  mainWindow.once('closed', () => { window = null; });
  if (development) {
    const index = join(rendererRoot, 'index.html');
    const reload = () => { if (!mainWindow.isDestroyed()) mainWindow.webContents.reload(); };
    watchFile(index, { interval: 700, persistent: false }, reload);
    mainWindow.once('closed', () => unwatchFile(index, reload));
  }
  await mainWindow.loadURL(url + '/');
}
