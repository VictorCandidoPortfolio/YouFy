import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi } from 'vitest';
import { ImportPage } from './import-page';

describe('ImportPage', () => {
  it('shows the empty state and ignores selection of unavailable entries', () => {
    const fixture = TestBed.createComponent(ImportPage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Nenhum vídeo');
    fixture.componentInstance.toggle({ id: 'missing', url: 'invalid', issue: 'UNAVAILABLE' }, true);
    expect(fixture.componentInstance.selected().size).toBe(0);
    fixture.componentInstance.toggle({ id: 'video', url: 'https://youtu.be/abcdefghijk' }, true);
    expect(fixture.componentInstance.selected().has('video')).toBe(true);
  });

  it('shows feedback and reviews a result without optional fields', async () => {
    const original = window.youfy;
    window.youfy = {
      chooseDestination: async () => ({ status: 'cancelled' }),
      chooseCover: async () => ({ cancelled: true }),
      saveExport: async () => ({ cancelled: true, saved: false }),
      getConnection: async () => ({ status: 'ready', baseUrl: 'http://127.0.0.1:1/api/v1', sessionToken: 'fixture' }),
      onBackendStatus: () => () => undefined,
    };
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      id: 'session', status: 'completed', items: [
        { id: 'video', url: 'https://youtu.be/abcdefghijk' },
        { id: 'duplicate', url: 'https://youtu.be/abcdefghijk', issue: 'DUPLICATE' },
      ],
    }))));
    try {
      const fixture = TestBed.createComponent(ImportPage);
      fixture.detectChanges();
      const root = fixture.nativeElement as HTMLElement;
      root.querySelector('textarea')!.value = 'https://youtu.be/abcdefghijk';
      root.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
      fixture.detectChanges();
      expect(root.querySelector('[role=status]')?.textContent).toContain('Carregando');
      await vi.waitFor(() => {
        fixture.detectChanges();
        expect(root.textContent).toContain('Vídeo duplicado');
      });
      expect(root.querySelector('img')).toBeNull();
      expect(root.querySelectorAll('input:checked')).toHaveLength(1);
      expect(root.querySelectorAll('input:disabled')).toHaveLength(1);
    } finally {
      window.youfy = original;
      vi.unstubAllGlobals();
    }
  });
});
