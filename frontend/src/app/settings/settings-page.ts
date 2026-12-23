import { Component, inject, signal } from '@angular/core';
import { rates } from '../conversion/conversion-form';
import { Destination } from '../storage/destination';
import { SettingsClient } from './settings-client';
import { Icon } from '../ui/icon';

@Component({
  standalone: true,
  imports: [Icon],
  providers: [Destination],
  templateUrl: './settings-page.html',
})
export class SettingsPage {
  protected readonly settings = inject(SettingsClient);
  protected readonly destination = inject(Destination);
  protected readonly rates = rates;
  protected readonly quality = signal(192);
  protected readonly concurrency = signal('2');
  protected readonly busy = signal(false);
  protected readonly ready = signal(false);
  protected readonly error = signal('');
  protected readonly saved = signal(false);

  constructor() { void this.load(); }

  protected async load(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      const current = await this.settings.load();
      this.quality.set(current.quality);
      this.concurrency.set(String(current.maxConcurrent));
      this.ready.set(true);
    } catch (error) { this.error.set(this.message(error)); }
    finally { this.busy.set(false); }
  }

  protected async save(): Promise<void> {
    if (this.busy()) return;
    this.saved.set(false);
    this.error.set('');
    const raw = this.concurrency().trim();
    if (!/^[1-4]$/.test(raw)) {
      this.error.set('O máximo simultâneo deve ser um número inteiro de 1 a 4.');
      return;
    }
    this.busy.set(true);
    try {
      await this.settings.save({ quality: this.quality(), maxConcurrent: Number(raw),
        destinationGrantId: this.destination.state().selection?.grantId });
      this.destination.reset();
      this.saved.set(true);
    } catch (error) { this.error.set(this.message(error)); }
    finally { this.busy.set(false); }
  }

  private message(error: unknown): string {
    return error instanceof Error ? error.message : 'Não foi possível salvar as preferências.';
  }
}
