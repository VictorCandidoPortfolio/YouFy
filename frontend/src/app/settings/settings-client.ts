import { Injectable, signal } from '@angular/core';

export interface Preferences { quality: number; maxConcurrent: number; destinationDisplayPath?: string; }
export interface SettingsUpdate { quality: number; maxConcurrent: number; destinationGrantId?: string; }

@Injectable({ providedIn: 'root' })
export class SettingsClient {
  private readonly value = signal<Preferences | null>(null);
  readonly current = this.value.asReadonly();
  private loading?: Promise<Preferences>;

  load(): Promise<Preferences> {
    if (!this.loading) {
      this.loading = this.request().then(prefs => { this.value.set(prefs); return prefs; })
        .finally(() => { this.loading = undefined; });
    }
    return this.loading;
  }

  async save(update: SettingsUpdate): Promise<Preferences> {
    const prefs = await this.request(update);
    this.value.set(prefs);
    return prefs;
  }

  private async request(update?: SettingsUpdate): Promise<Preferences> {
    const connection = await window.youfy?.getConnection();
    if (connection?.status !== 'ready') throw new Error('Backend local indisponível.');
    const headers = new Headers({ 'X-YouFy-Session': connection.sessionToken });
    if (update) headers.set('Content-Type', 'application/json');
    const response = await fetch(connection.baseUrl + '/settings', { method: update ? 'PUT' : 'GET', headers,
      body: update ? JSON.stringify(update) : undefined, redirect: 'error', signal: AbortSignal.timeout(15_000) });
    if (!response.ok) {
      const problem = await response.json().catch(() => ({})) as { detail?: string };
      throw new Error(problem.detail ?? 'Não foi possível acessar as preferências.');
    }
    return response.json() as Promise<Preferences>;
  }
}
