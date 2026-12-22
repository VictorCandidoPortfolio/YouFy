export type Status = 'PENDING' | 'PROCESSING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
export interface Task {
  id: string; title?: string; sourceUrl: string; createdAt: string; status: Status;
  version: number; progress?: number; errorMessage?: string; cancelRequested: boolean; retryOfTaskId?: string; fileId?: string;
}
export interface Snapshot { generation: string; sequence: number; tasks: Task[]; }
export interface QueueEvent { generation: string; sequence: number; task?: Task; }

export function reconcile(snapshot: Snapshot, event: QueueEvent): Snapshot {
  if (snapshot.generation !== event.generation) throw new Error('Geração diferente.');
  if (event.sequence <= snapshot.sequence) return snapshot;
  if (event.sequence !== snapshot.sequence + 1 || !event.task) throw new Error('Sequência interrompida.');
  const task = event.task;
  const old = snapshot.tasks.find(entry => entry.id === task.id);
  const tasks = old && old.version < task.version
    ? snapshot.tasks.map(entry => entry.id === task.id ? task : entry)
    : old ? snapshot.tasks : [...snapshot.tasks, task];
  return { ...snapshot, sequence: event.sequence, tasks };
}
