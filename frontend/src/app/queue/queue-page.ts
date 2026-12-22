import { Component, inject, signal } from '@angular/core';
import { QueueStore } from './queue-store';
import type { Status, Task } from './queue-state';
import type { ExportSelection } from '../desktop-connection';

@Component({
  standalone: true,
  template: `
    <h2>Fila</h2>
    @if (!queue.connected()) { <p role="status">Aguardando conexão com a fila.</p> }
    @if (error()) { <p role="alert">{{ error() }}</p> }
    @if (saved()) { <p role="status">Exportação salva.</p> }
    @if (queue.snapshot()?.tasks; as tasks) {
      @if (!tasks.length) { <p>Nenhuma tarefa na fila.</p> }
      @if (tasks.some(hasFile)) {
        <button type="button" [disabled]="!selected().size || exporting()" (click)="save({fileIds: selectedIds()})">Exportar ZIP</button>
      }
      <ul>
        @for (task of tasks; track task.id) {
          <li>
            <strong>{{ task.title || task.sourceUrl }}</strong>
            <span> · {{ labels[task.status] }} {{ task.progress ?? 0 }}%</span>
            @if (task.cancelRequested && task.status === 'PROCESSING') { <span> · Cancelando…</span> }
            @if (task.errorMessage) { <p>{{ task.errorMessage }}</p> }
            @if (task.fileId; as fileId) {
              <button type="button" [disabled]="exporting()" (click)="save({fileId})">Salvar MP3</button>
              <label><input type="checkbox" [checked]="selected().has(fileId)" [disabled]="exporting()"
                            (change)="select(fileId, $any($event.target).checked)"> Incluir no ZIP</label>
            }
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
  protected readonly exporting = signal(false);
  protected readonly saved = signal(false);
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
    if (this.exporting()) return;
    this.exporting.set(true);
    this.error.set('');
    this.saved.set(false);
    try {
      const result = await window.youfy?.saveExport(selection);
      if (!result) throw new Error();
      if (!result.cancelled && !result.saved) this.error.set(result.message ?? 'Não foi possível salvar a exportação.');
      this.saved.set(result.saved);
    } catch { this.error.set('Não foi possível salvar a exportação.'); }
    finally { this.exporting.set(false); }
  }
}
