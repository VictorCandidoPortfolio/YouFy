import { describe, expect, it, vi } from 'vitest';
import { conversionItem, confirmedBatch, submitBatch } from './conversion-form';

describe('conversion form', () => {
  it('uses milliseconds and refuses invalid quality or incomplete ranges', () => {
    expect(conversionItem('id', 192, '10', '30')).toMatchObject({ quality: 192, startMs: 10000, endMs: 30000 });
    expect(() => conversionItem('id', 100, '', '')).toThrow();
    expect(() => conversionItem('id', 192, '', '30')).toThrow();
    expect(() => conversionItem('id', 192, '30', '10')).toThrow();
  });
  it('requires explicit confirmation and refuses a rejected item', () => {
    const item = conversionItem('id', 192, '', '');
    const preview = [{ importItemId: 'id', errors: [], warnings: ['QUALITY_UNKNOWN'] }];
    expect(() => confirmedBatch([item], preview, new Set())).toThrow();
    expect(confirmedBatch([item], preview, new Set(['id'])).items[0].qualityWarningAcknowledged).toBe(true);
    expect(() => confirmedBatch([item], [{ ...preview[0], errors: ['INVALID_RANGE'] }], new Set(['id']))).toThrow();
  });
  it('sends the confirmed batch and idempotency key through the prepared client', async () => {
    const original = window.youfy;
    const fetch = vi.fn().mockResolvedValue(new Response('{"accepted":[],"rejected":[]}'));
    vi.stubGlobal('fetch', fetch);
    window.youfy = {
      chooseDestination: async () => ({ status: 'cancelled' }),
      chooseCover: async () => ({ cancelled: true }),
      saveExport: async () => ({ cancelled: true, saved: false }),
      getConnection: async () => ({ status: 'ready', baseUrl: 'http://127.0.0.1:1/api/v1', sessionToken: 'fixture' }),
      onBackendStatus: () => () => undefined,
    };
    try {
      const batch = confirmedBatch([conversionItem('id', 192, '', '')],
        [{ importItemId: 'id', errors: [], warnings: ['QUALITY_UNKNOWN'] }], new Set(['id']));
      await submitBatch(batch, '00000000-0000-0000-0000-000000000001', new AbortController().signal);
      const [url, request] = fetch.mock.calls[0];
      expect(url).toBe('http://127.0.0.1:1/api/v1/tasks');
      expect(request.headers.get('Idempotency-Key')).toBe('00000000-0000-0000-0000-000000000001');
      expect(JSON.parse(request.body)).toEqual(batch);
    } finally {
      window.youfy = original;
      vi.unstubAllGlobals();
    }
  });
});
