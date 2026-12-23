import { open } from 'node:fs/promises';
import { constants } from 'node:fs';
import { basename } from 'node:path';

const limit = 10 * 1024 * 1024;
export type CoverChoice = { cancelled: true } | { cancelled: false; name: string; bytes: Uint8Array };

export async function readCover(path?: string): Promise<CoverChoice> {
  if (!path) return { cancelled: true };
  try {
    const file = await open(path, constants.O_RDONLY | (constants.O_NOFOLLOW ?? 0));
    try {
      const status = await file.stat();
      if (!status.isFile() || status.size < 1 || status.size > limit) throw new Error();
      const bytes = new Uint8Array(status.size);
      let offset = 0;
      while (offset < bytes.length) {
        const read = await file.read(bytes, offset, bytes.length - offset, offset);
        if (!read.bytesRead) throw new Error();
        offset += read.bytesRead;
      }
      const tail = await file.read(new Uint8Array(1), 0, 1, offset);
      if (tail.bytesRead) throw new Error();
      return { cancelled: false, name: basename(path), bytes };
    } finally { await file.close(); }
  } catch { throw new Error('Escolha um arquivo de imagem legível de até 10 MiB.'); }
}
