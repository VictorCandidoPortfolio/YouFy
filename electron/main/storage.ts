import { open, statfs } from 'node:fs/promises';
import { randomUUID } from 'node:crypto';
import type { BackendProcess } from './bootstrap';

type Code = 'DESTINATION_NOT_WRITABLE' | 'DESTINATION_VOLUME_UNSUPPORTED' | 'DESTINATION_UNAVAILABLE';
export type DestinationChoice = { status: 'cancelled' } | { status: 'selected'; grantId: string; displayPath: string }
  | { status: 'rejected'; code: Code; message: string };
export type ExportSelection = { fileId: string } | { fileIds: string[] };
type SaveResult = { cancelled: boolean; saved: boolean; message?: string };
type ControlResult = { status?: unknown; code?: unknown; exportId?: unknown; candidate?: unknown; grantId?: unknown; displayPath?: unknown };

const reasons = {
  DESTINATION_NOT_WRITABLE: 'A pasta escolhida não permite gravação. Escolha outra pasta.',
  DESTINATION_VOLUME_UNSUPPORTED: 'O volume escolhido não é compatível com a publicação segura. Escolha uma pasta local em NTFS.',
  DESTINATION_UNAVAILABLE: 'A pasta não pôde ser validada. Escolha outra pasta.',
  OUTPUT_COLLISION: 'Já existe um arquivo com esse nome. Escolha outro nome.',
  INVALID_FILE_NAME: 'O nome escolhido é inválido. Escolha outro nome.',
  INSUFFICIENT_STORAGE: 'O destino não tem espaço disponível suficiente.',
  TEMPORARY_PROTECTION_FAILED: 'Não foi possível proteger o arquivo intermediário.',
  INCOMPLETE_EXPORT: 'A transferência foi interrompida. Tente novamente.',
};
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const isUuid = (value: unknown): value is string => typeof value === 'string' && uuid.test(value);

export function exportSelection(value: unknown): ExportSelection | null {
  if (!value || typeof value !== 'object' || Object.keys(value).length !== 1) return null;
  if ('fileId' in value && isUuid(value.fileId)) return { fileId: value.fileId };
  if ('fileIds' in value && Array.isArray(value.fileIds) && value.fileIds.length > 0 && value.fileIds.length <= 100
      && value.fileIds.every(isUuid) && new Set(value.fileIds.map(id => id.toLowerCase())).size === value.fileIds.length) {
    return { fileIds: value.fileIds };
  }
  return null;
}

export async function chooseDestination(path: string | undefined, register: (path: string) => Promise<unknown>): Promise<DestinationChoice> {
  if (!path) return { status: 'cancelled' };
  let result: ControlResult;
  try { result = await register(path) as ControlResult; } catch { result = {}; }
  if (result?.status === 'selected' && isUuid(result.grantId) && typeof result.displayPath === 'string') {
    return { status: 'selected', grantId: result.grantId, displayPath: result.displayPath };
  }
  const code = result?.code === 'DESTINATION_NOT_WRITABLE' || result?.code === 'DESTINATION_VOLUME_UNSUPPORTED'
    ? result.code : 'DESTINATION_UNAVAILABLE';
  return { status: 'rejected', code, message: reasons[code] };
}

export async function saveExport(backend: BackendProcess, selection: ExportSelection, path: string): Promise<SaveResult> {
  const lifetime = new AbortController();
  let exportId: string | undefined;
  try {
    const signal = AbortSignal.any([lifetime.signal, AbortSignal.timeout(300_000)]);
    const response = await backend.exportResponse('fileId' in selection ? selection.fileId : undefined,
      'fileIds' in selection ? selection.fileIds : undefined, signal);
    if (!response.ok) {
      const problem = await response.json().catch(() => ({})) as { code?: string; detail?: string };
      if (problem.code === 'FILE_MISSING' && typeof problem.detail === 'string') return failed(problem.detail.slice(0, 12_000));
      return failed('Não foi possível obter os arquivos selecionados.');
    }
    const bytes = Number(response.headers.get('Content-Length'));
    if (!Number.isSafeInteger(bytes) || bytes <= 0 || bytes > 2 * 1024 ** 3 || !response.body) return failed(reasons.INCOMPLETE_EXPORT);
    exportId = randomUUID();
    const stage = await backend.control('prepareExport', { path, bytes, exportId }) as ControlResult;
    if (stage.status !== 'prepared' || stage.exportId !== exportId || typeof stage.candidate !== 'string') return rejected(stage);
    const file = await open(stage.candidate, 'r+');
    const reader = response.body.getReader();
    try {
      if ((await file.stat()).size !== 0) return failed(reasons.INCOMPLETE_EXPORT);
      let received = 0;
      let nextSpaceCheck = 16 * 1024 ** 2;
      for (;;) {
        const { done, value } = await reader.read();
        if (done) break;
        received += value.byteLength;
        if (received > bytes) return failed(reasons.INCOMPLETE_EXPORT);
        await file.writeFile(value);
        if (received >= nextSpaceCheck) {
          const space = await statfs(stage.candidate);
          if (space.bavail * space.bsize < 512 * 1024 ** 2) return failed(reasons.INSUFFICIENT_STORAGE);
          nextSpaceCheck = received + 16 * 1024 ** 2;
        }
      }
      if (received !== bytes) return failed(reasons.INCOMPLETE_EXPORT);
      await file.sync();
    } finally {
      reader.releaseLock();
      await file.close();
    }
    const result = await backend.control('commitExport', { exportId }) as ControlResult;
    exportId = undefined;
    return result.status === 'saved' ? { cancelled: false, saved: true } : rejected(result);
  } catch { return failed('Não foi possível salvar a exportação.'); }
  finally {
    lifetime.abort();
    if (exportId) await backend.control('abortExport', { exportId }).catch(() => undefined);
  }
}

function rejected(result: ControlResult): SaveResult {
  const code = result?.code;
  return failed(typeof code === 'string' && Object.hasOwn(reasons, code) ? reasons[code as keyof typeof reasons] : reasons.DESTINATION_UNAVAILABLE);
}

function failed(message: string): SaveResult { return { cancelled: false, saved: false, message }; }
