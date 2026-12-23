import { Component, DestroyRef, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import type { BackendStatus } from './desktop-connection';
import { QueueStore } from './queue/queue-store';
import { ExportState } from './queue/export-state';
import { ImportState } from './import/import-state';
import { SettingsClient } from './settings/settings-client';
import { Icon } from './ui/icon';

@Component({
  selector: 'youfy-root',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, RouterOutlet, Icon],
  templateUrl: './app.component.html',
})
export class AppComponent {
  private readonly destroyRef = inject(DestroyRef);
  private readonly queue = inject(QueueStore);
  private readonly settings = inject(SettingsClient);
  protected readonly imports = inject(ImportState);
  protected readonly exports = inject(ExportState);
  protected readonly status = signal<BackendStatus>('starting');
  protected readonly diagnostic = signal<string | undefined>(undefined);
  protected readonly statusText: Record<BackendStatus, string> = {
    starting: 'Conectando ao backend local.',
    ready: 'Backend local conectado.',
    unavailable: 'Backend local indisponível. Abra o aplicativo desktop para tentar novamente.',
    stopping: 'Encerrando o backend local.',
  };

  constructor() {
    const bridge = window.youfy;
    if (!bridge) {
      this.status.set('unavailable');
      return;
    }
    let revision = 0;
    const unsubscribe = bridge.onBackendStatus(({ status, message }) => {
      revision += 1;
      this.status.set(status);
      this.diagnostic.set(message);
    });
    const checkpoint = revision;
    this.destroyRef.onDestroy(() => { revision += 1; unsubscribe(); });
    void bridge.getConnection().then(async (connection) => {
      if (connection.status === 'ready') {
        const response = await fetch(connection.baseUrl + '/ready', {
          headers: { 'X-YouFy-Session': connection.sessionToken },
          signal: AbortSignal.timeout(5_000),
          redirect: 'error',
        });
        if (!response.ok || !(await response.json() as { ready?: boolean }).ready) {
          throw new Error('Backend indisponível.');
        }
      }
      if (revision === checkpoint) {
        this.status.set(connection.status);
        if (connection.status === 'ready') {
          this.queue.start();
          void this.settings.load().catch(() => undefined);
        }
        this.diagnostic.set(connection.status === 'unavailable' ? connection.message : undefined);
      }
    }).catch(() => {
      if (revision === checkpoint) {
        this.status.set('unavailable');
        this.diagnostic.set('A interface não conseguiu confirmar a conexão com a API local.');
      }
    });
  }
}
