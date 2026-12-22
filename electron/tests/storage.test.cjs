const { test } = require('node:test');
const assert = require('node:assert/strict');
const { chooseDestination, exportSelection } = require('../dist/main/storage');

test('destination picker distinguishes cancellation, success and sanitized rejections', async () => {
  assert.deepEqual(await chooseDestination(undefined, () => assert.fail()), { status: 'cancelled' });
  const selected = { status: 'selected', grantId: 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', displayPath: 'C:\\Music' };
  assert.deepEqual(await chooseDestination('C:\\Music', async () => selected), selected);
  for (const code of ['DESTINATION_NOT_WRITABLE', 'DESTINATION_VOLUME_UNSUPPORTED']) {
    const result = await chooseDestination('secret', async () => ({ status: 'rejected', code, message: 'secret' }));
    assert.equal(result.code, code);
    assert.equal(result.status, 'rejected');
    assert.equal(result.grantId, undefined);
    assert.doesNotMatch(result.message, /secret/);
  }
});

test('native export accepts only bounded UUID selections', () => {
  const id = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa';
  assert.deepEqual(exportSelection({ fileId: id }), { fileId: id });
  assert.deepEqual(exportSelection({ fileIds: [id] }), { fileIds: [id] });
  for (const input of [{}, { fileId: '../' }, { fileId: id, path: 'C:\\secret' }, { fileIds: [id, id] }]) {
    assert.equal(exportSelection(input), null);
  }
});
