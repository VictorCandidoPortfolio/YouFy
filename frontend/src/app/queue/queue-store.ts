import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { reconcile, type QueueEvent, type Snapshot } from './queue-state';

@Injectable({ providedIn: 'root' })
export class QueueStore {
  private readonly state = signal<Snapshot | null>(null);
  readonly snapshot = this.state.asReadonly();
  private readonly online = signal(false);
  readonly connected = this.online.asReadonly();
  private readonly lifetime = new AbortController();
  private started = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.lifetime.abort());
  }

  start(): void {
    if (this.started || !window.youfy) return;
    this.started = true;
    void this.follow();
  }

  async action(id: string, action: 'cancel' | 'retry'): Promise<void> {
    const response = await this.request('/tasks/' + encodeURIComponent(id) + '/' + action, { method: 'POST' });
    await response.body?.cancel();
  }

  private async request(path: string, init: RequestInit = {}): Promise<Response> {
    const connection = await window.youfy?.getConnection();
    if (connection?.status !== 'ready') throw new Error('Backend indisponível.');
    const headers = new Headers(init.headers);
    headers.set('X-YouFy-Session', connection.sessionToken);
    const response = await fetch(connection.baseUrl + path, {
      ...init, headers, signal: AbortSignal.any([this.lifetime.signal, ...(init.signal ? [init.signal] : [])]), redirect: 'error',
    });
    if (!response.ok) throw new Error('A fila não aceitou a operação.');
    return response;
  }

  private async follow(): Promise<void> {
    let delay = 500;
    while (!this.lifetime.signal.aborted) {
      try {
        await this.stream(() => { delay = 500; });
      } catch { /* Rebuild the snapshot on a fresh stream. */ }
      this.online.set(false);
      if (this.lifetime.signal.aborted) return;
      await new Promise(resolve => setTimeout(resolve, delay));
      delay = Math.min(10_000, delay * 2);
    }
  }

  private async stream(verified: () => void): Promise<void> {
    const response = await this.request('/events', { headers: { Accept: 'text/event-stream' } });
    if (!response.body) throw new Error('Fluxo indisponível.');
    const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
    let buffer = '';
    let current: Snapshot | undefined;
    try {
      for (;;) {
        const { value, done } = await reader.read();
        if (done) return;
        buffer += value;
        if (buffer.length > 256 * 1024) throw new Error('Evento muito grande.');
        let separator: RegExpExecArray | null;
        while ((separator = /\r?\n\r?\n/.exec(buffer)) !== null) {
          const frame = buffer.slice(0, separator.index);
          buffer = buffer.slice(separator.index + separator[0].length);
          const lines = frame.split(/\r?\n/);
          const event = lines.find(line => line.startsWith('event:'))?.slice(6).trim();
          const data = lines.filter(line => line.startsWith('data:')).map(line => line.slice(5).trimStart()).join('\n');
          if (!data) continue;
          const message: QueueEvent = JSON.parse(data);
          if (event === 'ready') {
            const snapshot = await this.request('/tasks', { signal: AbortSignal.timeout(10000) });
            current = await snapshot.json() as Snapshot;
            if (current.generation !== message.generation || current.sequence < message.sequence) throw new Error('Cursor inválido.');
            this.state.set(current);
            this.online.set(true);
            verified();
          } else {
            if (!current) throw new Error('Snapshot ausente.');
            current = reconcile(current, message);
            this.state.set(current);
          }
        }
      }
    } finally {
      await reader.cancel().catch(() => undefined);
      reader.releaseLock();
    }
  }
}
