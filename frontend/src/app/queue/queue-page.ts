import { Component, inject, signal } from '@angular/core';
import { QueueStore } from './queue-store';
import type { Status, Task } from './queue-state';
import type { ExportSelection } from '../desktop-connection';
import { ExportState } from './export-state';
import { Icon } from '../ui/icon';

@Component({
  standalone: true,
  imports: [Icon],
  templateUrl: './queue-page.html',
})
export class QueuePage {
  protected readonly queue = inject(QueueStore);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly exports = inject(ExportState);
  protected readonly exporting = this.exports.busy;
  protected readonly saved = this.exports.saved;
  protected readonly selected = signal<ReadonlySet<string>>(new Set());
  protected readonly hasFile = (task: Task) => Boolean(task.fileId);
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

  protected select(id: string, checked: boolean): void {
    this.selected.update(selection => {
      const next = new Set(selection);
      if (checked && next.size < 100) next.add(id);
      if (!checked) next.delete(id);
      return next;
    });
  }

  protected selectedIds(): string[] {
    return [...this.selected()];
  }

  protected async save(selection: ExportSelection): Promise<void> {
    await this.exports.save(selection);
  }
}
