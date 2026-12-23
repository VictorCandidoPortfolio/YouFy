import { TestBed } from '@angular/core/testing';
import { afterEach, expect, it, vi } from 'vitest';
import { SettingsPage } from './settings-page';

const original = window.youfy;
afterEach(() => { window.youfy = original; vi.unstubAllGlobals(); });

it('valida o limite e salva com a concessão escolhida no diálogo', async () => {
  window.youfy = {
    getConnection: async () => ({ status: 'ready', baseUrl: 'http://127.0.0.1:1/api/v1', sessionToken: 'test' }),
    chooseDestination: async () => ({ status: 'selected', grantId: 'grant', displayPath: 'C:\\Áudio' }),
    chooseCover: async () => ({ cancelled: true }), saveExport: async () => ({ cancelled: true, saved: false }),
    onBackendStatus: () => () => undefined,
  };
  const updates: unknown[] = [];
  vi.stubGlobal('fetch', vi.fn(async (_url: string, init: RequestInit) => {
    if (init.method === 'PUT') updates.push(JSON.parse(String(init.body)));
    return Response.json({ quality: 192, maxConcurrent: 2,
      destinationDisplayPath: updates.length ? 'C:\\Áudio' : 'C:\\Música' });
  }));
  const fixture = TestBed.createComponent(SettingsPage);
  fixture.detectChanges();
  const root = fixture.nativeElement as HTMLElement;
  const waitFor = async (label: string) => vi.waitFor(() => { fixture.detectChanges(); expect(root.textContent).toContain(label); });
  const button = (label: string) => [...root.querySelectorAll('button')].find(item => item.textContent?.trim() === label)!;
  const limit = (value: string) => {
    const input = root.querySelector<HTMLInputElement>('input[name=maxConcurrent]')!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };
  await waitFor('C:\\Música');
  limit('2.5');
  button('Salvar preferências').click();
  await waitFor('número inteiro');
  expect(updates).toHaveLength(0);
  button('Escolher pasta padrão').click();
  await waitFor('C:\\Áudio');
  limit('3');
  button('Salvar preferências').click();
  await waitFor('Preferências salvas');
  expect(updates).toEqual([{ quality: 192, maxConcurrent: 3, destinationGrantId: 'grant' }]);
});
