import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { ConversionPreview } from '../conversion/conversion-preview';
import type { Metadata } from '../metadata/metadata';

interface Item {
  id: string; url: string; videoId?: string; playlistId?: string; title?: string; channel?: string;
  durationMs?: number; thumbnailAvailable?: boolean; issue?: string;
  suggestedMetadata?: Metadata;
  previouslyConverted?: boolean;
}
interface ImportResult { id: string; status: string; items: Item[]; }

@Component({
  standalone: true,
  imports: [ConversionPreview],
  templateUrl: './import-page.html',
})
export class ImportPage {
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly items = signal<Item[]>([]);
  protected readonly images = signal<Record<string, string>>({});
  readonly selected = signal<ReadonlySet<string>>(new Set());
  protected readonly conversionSelection = computed(() => this.items().filter(item => this.selected().has(item.id)));
  private readonly abort = new AbortController();

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.abort.abort();
      this.clearImages();
    });
  }

  toggle(item: Item, checked: boolean): void {
    if (item.issue) return;
    this.selected.update(current => {
      const updated = new Set(current);
      if (checked) updated.add(item.id);
      else updated.delete(item.id);
      return updated;
    });
  }

  protected async submit(input: string): Promise<void> {
    if (this.busy()) return;
    const urls = input.split(/\r?\n/).map(url => url.trim()).filter(Boolean);
    if (!urls.length || urls.length > 100 || urls.some(url => url.length > 2048)) {
      this.error.set('Informe de 1 a 100 URLs, uma por linha, com até 2.048 caracteres cada.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.clearImages();
    this.items.set([]);
    this.selected.set(new Set());
    try {
      const connection = await window.youfy?.getConnection();
      if (connection?.status !== 'ready') throw new Error('Backend local indisponível.');
      const request = async (path: string, init: RequestInit = {}): Promise<Response> => {
        const headers = new Headers(init.headers);
        headers.set('X-YouFy-Session', connection.sessionToken);
        const response = await fetch(connection.baseUrl + path, {
          ...init, headers, signal: AbortSignal.any([this.abort.signal, AbortSignal.timeout(15_000)]), redirect: 'error',
        });
        if (!response.ok) throw new Error(response.status === 503 ? 'Limite de importações atingido.' : 'A prévia está indisponível.');
        return response;
      };
      let result: ImportResult = await (await request('/imports', {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ urls }),
      })).json();
      while (['pending', 'processing'].includes(result.status)) {
        await new Promise(resolve => setTimeout(resolve, 650));
        result = await (await request('/imports/' + encodeURIComponent(result.id))).json();
      }
      this.items.set(result.items);
      this.selected.set(new Set(result.items.filter(item => !item.issue).map(item => item.id)));
      const thumbnails = result.items.filter(item => item.thumbnailAvailable);
      const loadImage = async () => {
        for (let item = thumbnails.shift(); item && !this.abort.signal.aborted; item = thumbnails.shift()) {
          try {
            const response = await request('/imports/items/' + encodeURIComponent(item.id) + '/thumbnail');
            const image = await response.blob();
            if (!this.abort.signal.aborted) {
              const url = URL.createObjectURL(image);
              const id = item.id;
              this.images.update(current => ({ ...current, [id]: url }));
            }
          } catch { /* Missing thumbnails leave the text preview available. */ }
        }
      };
      await Promise.all([loadImage(), loadImage()]);
    } catch (failure) {
      if (!this.abort.signal.aborted) this.error.set(failure instanceof Error ? failure.message : 'Falha na importação.');
    } finally {
      this.busy.set(false);
    }
  }

  private clearImages(): void {
    for (const url of Object.values(this.images())) URL.revokeObjectURL(url);
    this.images.set({});
  }

  protected label(issue: string): string {
    return ({
      DUPLICATE: 'Vídeo duplicado', INVALID_URL: 'URL inválida', UNSUPPORTED_SOURCE: 'Origem incompatível',
      UNAVAILABLE: 'Conteúdo indisponível', PLAYLIST_EMPTY: 'Playlist sem vídeos disponíveis',
      PLAYLIST_PARTIAL: 'Playlist carregada parcialmente', IMPORT_LIMIT: 'Limite de itens atingido',
    } as Record<string, string>)[issue] ?? 'Prévia indisponível';
  }
}
