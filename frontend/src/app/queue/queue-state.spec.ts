import { describe, expect, it } from 'vitest';
import { reconcile, type Snapshot } from './queue-state';
describe('queue reconciliation', () => {
  const initial: Snapshot = { generation: 'g', sequence: 5, tasks: [] };
  it('accepts progress and ignores events already present in snapshot', () => {
    const task = { id: '1', version: 1, status: 'PROCESSING', cancelRequested: false, progress: 30, sourceUrl: 'fixture', createdAt: '' } as const;
    expect(reconcile(initial, { generation: 'g', sequence: 5, task })).toBe(initial);
    expect(reconcile(initial, { generation: 'g', sequence: 6, task }).tasks).toEqual([task]);
  });
  it('requires reconnection after a sequence gap or restart', () => {
    expect(() => reconcile(initial, { generation: 'g', sequence: 7 })).toThrow();
    expect(() => reconcile(initial, { generation: 'restart', sequence: 6 })).toThrow();
  });
});
