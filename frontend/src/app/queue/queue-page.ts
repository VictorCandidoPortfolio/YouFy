import { Component, inject, signal } from '@angular/core';
import { QueueStore } from './queue-store';
import type { Status, Task } from './queue-state';

@Component({
  standalone: true,
  template: `
    <h2>Fila</h2>
    @if (!queue.connected()) { <p role="status">Aguardando conexão com a fila.</p> }
    @if (error()) { <p role="alert">{{ error() }}</p> }
    @if (queue.snapshot()?.tasks; as tasks) {
      @if (!tasks.length) { <p>Nenhuma tarefa na fila.</p> }
      <ul>
        @for (task of tasks; track task.id) {
          <li>
            <strong>{{ task.title || task.sourceUrl }}</strong>
            <span> · {{ labels[task.status] }} {{ task.progress ?? 0 }}%</span>
            @if (task.cancelRequested && task.status === 'PROCESSING') { <span> · Cancelando…</span> }
            @if (task.errorMessage) { <p>{{ task.errorMessage }}</p> }
            @if ((task.status === 'PENDING' || task.status === 'PROCESSING') && !task.cancelRequested) {
              <button type="button" [disabled]="!queue.connected() || busy()" (click)="action(task, 'cancel')">Cancelar</button>
            }
            @if (task.status === 'FAILED' && !retried(tasks, task.id)) {
              <button type="button" [disabled]="!queue.connected() || busy()" (click)="action(task, 'retry')">Tentar novamente</button>
            }
          </li>
        }
      </ul>
    }
  `,
})
export class QueuePage {
  protected readonly queue = inject(QueueStore);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly labels: Record<Status, string> = {
    PENDING: 'Pendente', PROCESSING: 'Processando', COMPLETED: 'Conversão concluída',
    FAILED: 'Falhou', CANCELLED: 'Cancelada',
  };

  protected retried(tasks: Task[], id: string): boolean {
    return tasks.some(task => task.retryOfTaskId === id);
  }

  protected async action(task: Task, action: 'cancel' | 'retry'): Promise<void> {
    this.error.set('');
    this.busy.set(true);
    try { await this.queue.action(task.id, action); }
    catch { this.error.set('A fila não aceitou a operação. Confira o estado atual.'); }
    finally { this.busy.set(false); }
  }
}
