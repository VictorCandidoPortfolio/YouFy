const { test } = require('node:test');
const assert = require('node:assert/strict');
const { mkdtemp, writeFile, truncate, rm } = require('node:fs/promises');
const { join } = require('node:path');
const { tmpdir } = require('node:os');
const { readCover } = require('../dist/main/cover');

test('native cover cancellation and bounded regular file selection', async () => {
  const root = await mkdtemp(join(tmpdir(), 'youfy-cover-'));
  try {
    assert.deepEqual(await readCover(), { cancelled: true });
    const path = join(root, 'cover.png');
    await writeFile(path, Buffer.from([1, 2, 3]));
    assert.deepEqual(await readCover(path), { cancelled: false, name: 'cover.png', bytes: new Uint8Array([1, 2, 3]) });
    await truncate(path, 10 * 1024 * 1024 + 1);
    await assert.rejects(readCover(path), /10 MiB/);
    await assert.rejects(readCover(root), /10 MiB/);
  } finally { await rm(root, { recursive: true }); }
});
