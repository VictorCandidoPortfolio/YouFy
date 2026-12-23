import { DatePipe } from '@angular/common';
import { Icon } from '../ui/icon';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import type { Metadata } from '../metadata/metadata';

const labels = {
  PENDING: 'Pendente', PROCESSING: 'Processando', COMPLETED: 'Concluída', FAILED: 'Falhou', CANCELLED: 'Cancelada',
};
type Status = keyof typeof labels;
interface HistoryEntry {
  id: string;
  title?: string;
  sourceUrl: string;
  createdAt: string;
  status: Status;
  filePath?: string;
  fileAvailable: boolean;
  configuration: {
    quality: number; metadata: Metadata; startMs?: number; endMs?: number; coverSource?: string;
    destinationDisplayPath?: string; fileName?: string; organizeByArtistAlbum: boolean;
  };
}
interface HistoryPageResult { items: HistoryEntry[]; total: number; }

@Component({
  standalone: true,
  imports: [DatePipe, Icon],
  templateUrl: './history-page.html',
})
export class HistoryPage {
  protected readonly states = Object.keys(labels) as Status[];
  protected readonly labels = labels;
  protected readonly size = 20;
  protected readonly page = signal(0);
  protected readonly result = signal<HistoryPageResult | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly feedback = signal('');
  protected readonly pendingRemoval = signal<HistoryEntry | null>(null);
  private readonly lifetime = new AbortController();
  private filters = new URLSearchParams();

  constructor() {
    inject(DestroyRef).onDestroy(() => this.lifetime.abort());
    void this.load(0);
  }

  protected search(q: string, status: string, from: string, to: string): void {
    if (this.busy()) return;
    if (from && to && from > to) {
      this.error.set('A data final deve ser igual ou posterior à data inicial.');
      return;
    }
    const filters = new URLSearchParams();
    if (q.trim()) filters.set('q', q.trim());
    if (status) filters.set('status', status);
    if (from) filters.set('from', new Date(from + 'T00:00:00').toISOString());
    if (to) filters.set('to', new Date(to + 'T23:59:59.999').toISOString().replace('.999Z', '.999999999Z'));
    this.filters = filters;
    this.result.set(null);
    this.feedback.set('');
    this.pendingRemoval.set(null);
    void this.load(0);
  }

  protected async load(page: number): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.pendingRemoval.set(null);
    try {
      const result = await this.readPage(page);
      const last = Math.max(0, Math.ceil(result.total / this.size) - 1);
      this.page.set(Math.min(page, last));
      this.result.set(page > last && result.total ? await this.readPage(last) : result);
    } catch (error) {
      if (!this.lifetime.signal.aborted) this.error.set(error instanceof Error ? error.message : 'Falha ao consultar o histórico.');
    } finally { this.busy.set(false); }
  }

  protected async remove(): Promise<void> {
    const entry = this.pendingRemoval();
    if (this.busy() || !entry) return;
    this.busy.set(true);
    this.error.set('');
    this.feedback.set('');
    let removed = false;
    try {
      await this.request('/history/' + encodeURIComponent(entry.id), 'DELETE');
      this.pendingRemoval.set(null);
      this.feedback.set('Registro removido do histórico.');
      this.result.update(result => result ? { items: result.items.filter(item => item.id !== entry.id), total: result.total - 1 } : null);
      removed = true;
    } catch (error) {
      if (!this.lifetime.signal.aborted) this.error.set(error instanceof Error ? error.message : 'Falha ao remover o registro.');
    } finally { this.busy.set(false); }
    if (removed) await this.load(this.page());
  }

  private async readPage(page: number): Promise<HistoryPageResult> {
    const params = new URLSearchParams(this.filters);
    params.set('page', String(page));
    params.set('size', String(this.size));
    return (await this.request('/history?' + params, 'GET')).json() as Promise<HistoryPageResult>;
  }

  private async request(path: string, method: 'GET' | 'DELETE'): Promise<Response> {
    const connection = await window.youfy?.getConnection();
    if (connection?.status !== 'ready') throw new Error('Backend local indisponível.');
    const response = await fetch(connection.baseUrl + path, { method, headers: { 'X-YouFy-Session': connection.sessionToken },
      signal: AbortSignal.any([this.lifetime.signal, AbortSignal.timeout(15_000)]), redirect: 'error' });
    if (!response.ok) {
      const problem = await response.json().catch(() => ({})) as { detail?: string };
      throw new Error(problem.detail ?? 'O histórico está indisponível.');
    }
    return response;
  }
}
