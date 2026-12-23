export interface Metadata {
  title?: string;
  artist?: string;
  album?: string;
  genre?: string;
  year?: number;
  trackNumber?: number;
}

export const metadataFields = [
  { key: 'title', label: 'Título' }, { key: 'artist', label: 'Artista' }, { key: 'album', label: 'Álbum' },
  { key: 'genre', label: 'Gênero' }, { key: 'year', label: 'Ano' }, { key: 'trackNumber', label: 'Número da faixa' },
] as const;
export type MetadataDraft = Record<keyof Metadata, string>;

export function metadataDraft(value?: Metadata): MetadataDraft {
  return { title: value?.title ?? '', artist: value?.artist ?? '', album: value?.album ?? '', genre: value?.genre ?? '',
    year: value?.year === undefined ? '' : String(value.year), trackNumber: value?.trackNumber === undefined ? '' : String(value.trackNumber) };
}

export function metadataPayload(draft: MetadataDraft): Metadata {
  const result: Metadata = {};
  for (const { key, label } of metadataFields) {
    const value = draft[key].trim();
    if (!value) continue;
    if (key === 'year' || key === 'trackNumber') {
      const number = Number(value);
      if (!/^\d+$/.test(value) || number < 1 || number > (key === 'year' ? 9999 : 2147483647)) {
        throw new Error(label + ' deve ser um número inteiro positivo dentro do limite.');
      }
      result[key] = number;
    } else result[key] = value;
  }
  return result;
}

export async function prepareCover(signal: AbortSignal, itemId?: string, bytes?: Uint8Array): Promise<string> {
  const connection = await window.youfy?.getConnection();
  if (connection?.status !== 'ready') throw new Error('Backend local indisponível.');
  const headers = new Headers({ 'X-YouFy-Session': connection.sessionToken });
  if (bytes) headers.set('Content-Type', 'application/octet-stream');
  const path = itemId ? '/covers?importItemId=' + encodeURIComponent(itemId) : '/covers';
  const response = await fetch(connection.baseUrl + path, { method: 'POST', headers,
    body: bytes ? new Uint8Array(bytes) : undefined, redirect: 'error', signal: AbortSignal.any([signal, AbortSignal.timeout(30_000)]) });
  if (!response.ok) {
    const problem = await response.json().catch(() => ({})) as { detail?: unknown };
    throw new Error(typeof problem.detail === 'string' ? problem.detail : 'Não foi possível preparar a capa.');
  }
  const result = await response.json() as { id: string };
  return result.id;
}
