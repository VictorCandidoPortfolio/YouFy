import { expect, it } from 'vitest';
import { applyDestination } from './destination';

it('adota a concessão e preserva o destino em cancelamento e rejeições', () => {
  const selected = { status: 'selected', grantId: 'id', displayPath: 'C:\\Audio' } as const;
  const previous = applyDestination({}, selected);
  for (const code of ['DESTINATION_NOT_WRITABLE', 'DESTINATION_VOLUME_UNSUPPORTED'] as const) {
    const rejected = { status: 'rejected', code, message: 'Escolha outra pasta.' } as const;
    const result = applyDestination(previous, rejected);
    expect(result).toEqual({ selection: selected, rejection: rejected });
    expect(applyDestination(result, { status: 'cancelled' })).toEqual(previous);
  }
});
