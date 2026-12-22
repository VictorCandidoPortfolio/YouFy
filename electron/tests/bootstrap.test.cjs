const assert = require('node:assert/strict');
const { test } = require('node:test');
const { validSender, parseHandshake } = require('../dist/main/bootstrap');

test('accepts only the main frame from the expected local origin', () => {
  const frame = { url: 'app://youfy/importacao' };
  const window = { webContents: { mainFrame: frame } };
  assert.equal(validSender(window, { sender: window.webContents, senderFrame: frame }), true);
  assert.equal(validSender(window, { sender: window.webContents, senderFrame: { ...frame } }), false);
  frame.url = 'https://youfy/importacao';
  assert.equal(validSender(window, { sender: window.webContents, senderFrame: frame }), false);
});

test('validates readiness announcements before addressing the loopback server', () => {
  const ready = { type: 'ready', port: 18765, apiVersion: '1', generation: 'id' };
  assert.deepEqual(parseHandshake(JSON.stringify(ready)), ready);
  for (const invalid of ['not JSON', JSON.stringify({ ...ready, port: 65536 }), JSON.stringify({ ...ready, apiVersion: '2' })]) {
    assert.throws(() => parseHandshake(invalid));
  }
});

test('reports a dependency failure without forwarding private child output', () => {
  assert.throws(() => parseHandshake(JSON.stringify({
    type: 'failed', code: 'BACKEND_DEPENDENCY_FAILED', detail: 'private child output',
  })), { message: 'O backend encontrou uma dependência incompatível.' });
});
