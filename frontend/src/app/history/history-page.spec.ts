import { TestBed } from '@angular/core/testing';
import { afterEach, expect, it, vi } from 'vitest';
import { HistoryPage } from './history-page';

const original = window.youfy;
afterEach(() => { window.youfy = original; vi.unstubAllGlobals(); });

it('aplica filtros e só remove o registro depois da confirmação', async () => {
  const requests: { url: URL; method: string }[] = [];
  window.youfy = {
    getConnection: async () => ({ status: 'ready', baseUrl: 'http://127.0.0.1:4300/api/v1', sessionToken: 'test' }),
    chooseDestination: async () => ({ status: 'cancelled' }), chooseCover: async () => ({ cancelled: true }),
    saveExport: async () => ({ cancelled: true, saved: false }), onBackendStatus: () => () => undefined,
  };
  let removed = false;
  vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit) => {
    const method = init.method ?? 'GET';
    requests.push({ url: new URL(url), method });
    if (method === 'DELETE') { removed = true; return new Response(null, { status: 204 }); }
    return Response.json({ total: removed ? 0 : 1, items: removed ? [] : [{
      id: 'item', title: 'Faixa antiga', sourceUrl: 'https://youtu.be/abcdefghijk', createdAt: '2026-01-05T12:00:00Z',
      status: 'COMPLETED', configuration: { quality: 192, metadata: {}, organizeByArtistAlbum: false },
      filePath: 'C:\\Music\\faixa.mp3', fileAvailable: false,
    }] });
  }));
  const fixture = TestBed.createComponent(HistoryPage);
  fixture.detectChanges();
  const root = fixture.nativeElement as HTMLElement;
  const button = (label: string) => [...root.querySelectorAll('button')].find(item => item.textContent?.trim() === label)!;
  await vi.waitFor(() => {
    fixture.detectChanges();
    expect(root.textContent).toContain('Arquivo indisponível');
  });
  root.querySelector<HTMLInputElement>('input[name=q]')!.value = 'Faixa';
  root.querySelector<HTMLSelectElement>('select[name=status]')!.value = 'COMPLETED';
  button('Pesquisar').click();
  await vi.waitFor(() => {
    fixture.detectChanges();
    expect(requests.at(-1)?.url.searchParams.get('q')).toBe('Faixa');
    expect(requests.at(-1)?.url.searchParams.get('status')).toBe('COMPLETED');
    expect(button('Remover registro')?.disabled).toBe(false);
  });
  button('Remover registro').click();
  fixture.detectChanges();
  button('Cancelar').click();
  fixture.detectChanges();
  expect(requests.some(request => request.method === 'DELETE')).toBe(false);
  button('Remover registro').click();
  fixture.detectChanges();
  button('Confirmar remoção').click();
  await vi.waitFor(() => {
    fixture.detectChanges();
    expect(requests.find(request => request.method === 'DELETE')?.url.pathname).toBe('/api/v1/history/item');
    expect(root.textContent).toContain('Nenhum registro encontrado.');
  });
});
