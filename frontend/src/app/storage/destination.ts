import { Injectable, signal } from '@angular/core';
import type { DestinationChoice } from '../desktop-connection';

type Selection = Extract<DestinationChoice, { status: 'selected' }>;
type Rejection = Extract<DestinationChoice, { status: 'rejected' }>;
interface State { selection?: Selection; rejection?: Rejection; }

export function applyDestination(current: State, choice: DestinationChoice): State {
  switch (choice.status) {
    case 'selected': return { selection: choice };
    case 'cancelled': return { selection: current.selection };
    case 'rejected': return { selection: current.selection, rejection: choice };
  }
}

@Injectable({ providedIn: 'root' })
export class Destination {
  private readonly value = signal<State>({});
  readonly state = this.value.asReadonly();
  readonly busy = signal(false);
  reset(): void { this.value.set({}); }

  async choose(): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    try {
      const choice = await window.youfy?.chooseDestination();
      if (!choice) throw new Error();
      this.value.update(state => applyDestination(state, choice));
    } catch {
      this.value.update(state => applyDestination(state, { status: 'rejected', code: 'DESTINATION_UNAVAILABLE',
        message: 'Não foi possível abrir a seleção de destino.' }));
    } finally { this.busy.set(false); }
  }
}
