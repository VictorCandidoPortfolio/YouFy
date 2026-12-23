import type { Metadata } from '../metadata/metadata';

export const rates = [128, 192, 256, 320] as const;
export interface ConversionItem {
  importItemId: string;
  quality: number;
  startMs?: number;
  endMs?: number;
  metadata: Metadata;
  organizeByArtistAlbum: boolean;
  destinationGrantId?: string;
  fileName?: string;
  coverSource?: 'local' | 'original';
  coverId?: string;
  qualityWarningAcknowledged?: boolean;
}
export interface Validation { importItemId: string; errors: string[]; warnings: string[]; }
export interface Batch { items: ConversionItem[]; }
export interface BatchResult { accepted: { id: string }[]; rejected: Validation[]; }

export function conversionItem(importItemId: string, quality: number, start: string, end: string): ConversionItem {
  if (!rates.some(rate => rate === quality)) throw new Error('Selecione uma taxa de bits válida.');
  const item = { importItemId, quality, metadata: {}, organizeByArtistAlbum: false };
  if (start === '' && end === '') return item;
  const valid = (value: string) => /^\d+(?:\.\d{1,3})?$/.test(value);
  const startMs = Math.round(Number(start) * 1000);
  const endMs = Math.round(Number(end) * 1000);
  if (!valid(start) || !valid(end) || !Number.isSafeInteger(startMs) || !Number.isSafeInteger(endMs) || endMs <= startMs) {
    throw new Error('Informe início e fim em segundos, com início anterior ao fim, ou deixe ambos vazios.');
  }
  return { ...item, startMs, endMs };
}

export function confirmedBatch(items: ConversionItem[], preview: Validation[], acknowledged: ReadonlySet<string>): Batch {
  if (!items.length || preview.length !== items.length) throw new Error('Revise a prévia atual.');
  const byId = new Map(preview.map(entry => [entry.importItemId, entry]));
  const eligible = items.filter(item => byId.get(item.importItemId)?.errors.length === 0);
  if (!eligible.length) throw new Error('Corrija os itens inválidos.');
  return { items: eligible.map(item => {
    const result = byId.get(item.importItemId);
    if (!result || result.errors.length) throw new Error('Corrija os itens inválidos.');
    if (result.warnings.length && !acknowledged.has(item.importItemId)) throw new Error('Confirme os avisos.');
    return { ...item, qualityWarningAcknowledged: acknowledged.has(item.importItemId) };
  }) };
}

async function post<T>(path: string, batch: Batch, signal: AbortSignal, key?: string): Promise<T> {
  const connection = await window.youfy?.getConnection();
  if (connection?.status !== 'ready') throw new Error('Backend local indisponível.');
  const headers = new Headers({ 'X-YouFy-Session': connection.sessionToken, 'Content-Type': 'application/json' });
  if (key) headers.set('Idempotency-Key', key);
  const result = await fetch(connection.baseUrl + path, {
    method: 'POST', headers, body: JSON.stringify(batch), signal: AbortSignal.any([signal, AbortSignal.timeout(15000)]),
    redirect: 'error',
  });
  if (!result.ok) throw new Error('A API local recusou o lote.');
  return result.json() as Promise<T>;
}

export function previewBatch(batch: Batch, signal: AbortSignal): Promise<{ items: Validation[] }> {
  return post('/tasks/preview', batch, signal);
}

export function submitBatch(batch: Batch, idempotencyKey: string, signal: AbortSignal): Promise<BatchResult> {
  return post('/tasks', batch, signal, idempotencyKey);
}
