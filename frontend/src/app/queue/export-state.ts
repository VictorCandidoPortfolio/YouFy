import { Injectable, signal } from '@angular/core';
import type { ExportSelection } from '../desktop-connection';

@Injectable({ providedIn: 'root' })
export class ExportState {
  readonly busy = signal(false);
  readonly saved = signal(false);
  readonly error = signal('');

  async save(selection: ExportSelection): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.saved.set(false);
    try {
      const result = await window.youfy?.saveExport(selection);
      if (!result) throw new Error();
      if (!result.cancelled && !result.saved) this.error.set(result.message ?? 'Não foi possível salvar a exportação.');
      this.saved.set(result.saved);
    } catch { this.error.set('Não foi possível salvar a exportação.'); }
    finally { this.busy.set(false); }
  }
}
