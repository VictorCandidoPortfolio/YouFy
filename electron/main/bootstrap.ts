import { spawn, type ChildProcessWithoutNullStreams } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { mkdir, stat } from 'node:fs/promises';
import { join, resolve } from 'node:path';
import { createInterface } from 'node:readline';

export type BackendStatus = 'starting' | 'ready' | 'unavailable' | 'stopping';
export type Connection =
  | { status: 'ready'; baseUrl: string; sessionToken: string }
  | { status: Exclude<BackendStatus, 'ready'>; message?: string };

export type Announcement = { type: 'ready'; apiVersion: '1'; generation: string; port: number };
type Frame = { url: string };
type WindowSender = { webContents: { mainFrame: Frame } };
type SenderEvent = { sender: unknown; senderFrame: Frame | null };

class BackendStartupError extends Error {}

export function validSender(window: WindowSender | null, event: SenderEvent): boolean {
  if (!window || event.sender !== window.webContents || !event.senderFrame ||
      event.senderFrame !== window.webContents.mainFrame) return false;
  try {
    const url = new URL(event.senderFrame.url);
    return url.protocol === 'app:' && url.host === 'youfy' && !url.username && !url.password;
  } catch {
    return false;
  }
}

export function parseHandshake(line: string): Announcement {
  let value: (Partial<Omit<Announcement, 'type'>> & { type?: string; code?: string }) | null;
  try {
    value = JSON.parse(line) as typeof value;
  } catch {
    throw new BackendStartupError('O anúncio de prontidão é inválido.');
  }
  if (value?.type === 'failed') {
    throw new BackendStartupError(value.code === 'BACKEND_DEPENDENCY_FAILED'
      ? 'O backend encontrou uma dependência incompatível.'
      : 'O backend falhou antes de concluir a inicialização.');
  }
  if (!value || value.type !== 'ready' || value.apiVersion !== '1' ||
      typeof value.generation !== 'string' || !value.generation ||
      typeof value.port !== 'number' || !Number.isInteger(value.port) || value.port < 1 || value.port > 65_535) {
    throw new BackendStartupError('O anúncio de prontidão é inválido.');
  }
  return { type: value.type, apiVersion: value.apiVersion, generation: value.generation, port: value.port };
}

export class BackendProcess {
  private child?: ChildProcessWithoutNullStreams;
  private exited?: Promise<void>;
  private connection: Connection = { status: 'starting' };

  constructor(private readonly changed: (status: BackendStatus) => void) {}

  getConnection(): Connection {
    return this.connection;
  }

  async start(java: string, jar: string, dataDirectory: string, development: boolean, media: string): Promise<void> {
    const temporary = join(dataDirectory, 'tmp');
    await mkdir(temporary, { recursive: true });
    const executable = resolve(java);
    const archive = resolve(jar);
    if (!(await stat(executable).catch(() => undefined))?.isFile()) {
      throw new BackendStartupError('Java não encontrado. Verifique JAVA_HOME ou YOUFY_JAVA.');
    }
    if (!(await stat(archive).catch(() => undefined))?.isFile()) {
      throw new BackendStartupError('JAR do backend não encontrado. Execute o build do backend.');
    }
    if (this.connection.status === 'stopping') return;
    const controlToken = randomBytes(32).toString('hex');
    const sessionToken = randomBytes(32).toString('hex');
    const child = spawn(executable, ['-Dfile.encoding=UTF-8', '-jar', archive], {
      cwd: dataDirectory,
      env: { SystemRoot: process.env['SystemRoot'], TEMP: temporary, TMP: temporary, YOUFY_MEDIA_DIR: media },
      windowsHide: true,
      stdio: ['pipe', 'pipe', 'pipe'],
    });
    this.child = child;
    child.stdin.on('error', () => undefined);
    child.stderr.resume();
    this.exited = new Promise((done) => {
      child.once('close', () => {
        if (this.connection.status !== 'stopping') this.unavailable();
        done();
      });
    });
    const lines = createInterface({ input: child.stdout, crlfDelay: Infinity });
    try {
      const handshake = new Promise<Announcement>((accept, reject) => {
        const timer = setTimeout(() => reject(new BackendStartupError('O backend excedeu o prazo para anunciar a porta.')), 60_000);
        const fail = (message: string) => {
          clearTimeout(timer);
          reject(new BackendStartupError(message));
        };
        child.once('error', () => fail('O Electron não conseguiu executar o Java.'));
        lines.once('close', () => fail('O Java encerrou antes de anunciar a porta da API.'));
        lines.once('line', (line) => {
          clearTimeout(timer);
          try {
            if (line.length > 8192) throw new BackendStartupError('O anúncio de prontidão excedeu o limite.');
            accept(parseHandshake(line));
          } catch (error) {
            reject(error);
          }
        });
      });
      child.stdin.write(JSON.stringify({ type: 'bootstrap', controlToken, sessionToken, dataDirectory, development }) + '\n');
      const { port } = await handshake;
      const address = 'http://127.0.0.1:' + port;
      const response = await fetch(address + '/api/v1/ready', {
        headers: { 'X-YouFy-Session': controlToken },
        signal: AbortSignal.timeout(5_000),
        redirect: 'error',
      });
      if (!response.ok || !(await response.json() as { ready?: boolean }).ready) {
        throw new BackendStartupError('A API não confirmou a prontidão autenticada.');
      }
      this.connection = { status: 'ready', baseUrl: address + '/api/v1', sessionToken };
      this.changed('ready');
    } catch (error) {
      await this.stop();
      if (!(error instanceof BackendStartupError)) {
        throw new BackendStartupError('A API local não respondeu à verificação de prontidão.');
      }
      throw error;
    } finally {
      lines.close();
      child.stdout.resume();
    }
  }

  unavailable(error?: unknown): void {
    const message = error instanceof BackendStartupError ? error.message : 'O backend local está indisponível.';
    this.connection = { status: 'unavailable', message };
    this.changed('unavailable');
  }

  async stop(): Promise<void> {
    this.connection = { status: 'stopping' };
    this.changed('stopping');
    const child = this.child;
    if (!child || !this.exited) return;
    child.stdin.end();
    const timer = setTimeout(() => child.kill(), 6_000);
    try {
      await this.exited;
    } finally {
      clearTimeout(timer);
      this.child = undefined;
    }
  }
}
