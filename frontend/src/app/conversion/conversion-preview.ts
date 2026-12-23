import { Component, DestroyRef, computed, effect, inject, input, signal } from '@angular/core';
import { confirmedBatch, conversionItem, previewBatch, submitBatch, rates, type ConversionItem, type Validation } from './conversion-form';
import { Destination } from '../storage/destination';
import { SettingsClient } from '../settings/settings-client';
import { Icon } from '../ui/icon';
import { metadataDraft, metadataFields, metadataPayload, prepareCover, type Metadata, type MetadataDraft } from '../metadata/metadata';

interface Selection { id: string; title?: string; url: string; durationMs?: number; suggestedMetadata?: Metadata; thumbnailAvailable?: boolean; }
interface PreparedCover { coverId: string; coverSource: 'original' | 'local'; name: string; }
interface Draft { quality?: number; start: string; end: string; fileName: string; organize: boolean; }
const defaultDraft: Draft = { start: '', end: '', fileName: '', organize: false };

@Component({
  selector: 'youfy-conversion-preview',
  standalone: true,
  imports: [Icon],
  templateUrl: './conversion-preview.html',
})
export class ConversionPreview {
  readonly selection = input.required<Selection[]>();
  protected readonly rates = rates;
  protected readonly destination = inject(Destination);
  protected readonly settings = inject(SettingsClient);
  protected readonly metadataFields = metadataFields;
  private readonly metadata = signal<Record<string, MetadataDraft>>({});
  protected readonly covers = signal<Record<string, PreparedCover | undefined>>({});
  protected readonly preparingCover = signal(false);
  protected readonly coverError = signal<Record<string, string>>({});
  private readonly drafts = signal<Record<string, Draft>>({});
  private readonly result = signal<{ signature: string; input: ConversionItem[]; items: Validation[] } | null>(null);
  private readonly acknowledged = signal<ReadonlySet<string>>(new Set());
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly confirmed = signal(false);
  protected readonly sending = signal(false);
  protected readonly submissionFeedback = signal('');
  private submission?: { body: string; key: string };
  private readonly abort = new AbortController();
  private readonly signature = computed(() => JSON.stringify([this.destination.state().selection?.grantId,
    this.settings.current()?.destinationDisplayPath,
    this.selection().map(item => [item.id, this.draft(item.id), this.quality(item.id), this.fields(item), this.covers()[item.id]])]));
  protected readonly current = computed(() => {
    const result = this.result();
    return result?.signature === this.signature() ? result : null;
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.abort.abort());
    effect(() => {
      const selection = this.selection();
      this.metadata.update(existing => {
        const defaults = selection.filter(item => !existing[item.id]).map(item => [item.id, metadataDraft(item.suggestedMetadata)]);
        return defaults.length ? { ...existing, ...Object.fromEntries(defaults) } : existing;
      });
    });
  }

  protected fields(item: Selection): MetadataDraft {
    return this.metadata()[item.id] ?? metadataDraft(item.suggestedMetadata);
  }

  protected editField(item: Selection, field: keyof MetadataDraft, value: string): void {
    this.metadata.update(entries => ({ ...entries, [item.id]: { ...this.fields(item), [field]: value } }));
    this.invalidate();
  }

  protected clearCover(id: string): void {
    this.covers.update(covers => ({ ...covers, [id]: undefined }));
    this.coverError.update(errors => ({ ...errors, [id]: '' }));
    this.invalidate();
  }

  protected async chooseCover(item: Selection, coverSource: 'original' | 'local'): Promise<void> {
    if (this.preparingCover()) return;
    this.preparingCover.set(true);
    this.coverError.update(errors => ({ ...errors, [item.id]: '' }));
    try {
      let name = 'Imagem original';
      let bytes: Uint8Array | undefined;
      if (coverSource === 'local') {
        const choice = await window.youfy?.chooseCover();
        if (!choice) throw new Error('Seleção de imagem indisponível.');
        if (choice.cancelled) return;
        name = choice.name;
        bytes = choice.bytes;
      }
      const coverId = await prepareCover(this.abort.signal, coverSource === 'original' ? item.id : undefined, bytes);
      this.covers.update(covers => ({ ...covers, [item.id]: { coverId, coverSource, name } }));
      this.invalidate();
    } catch (error) {
      if (!this.abort.signal.aborted) this.coverError.update(errors => ({ ...errors, [item.id]:
        error instanceof Error ? error.message.replace(/^.*Error: /, '') : 'Não foi possível preparar a capa.' }));
    } finally { this.preparingCover.set(false); }
  }

  protected draft(id: string): Draft { return this.drafts()[id] ?? defaultDraft; }
  protected quality(id: string): number { return this.draft(id).quality ?? this.settings.current()?.quality ?? 192; }

  protected update(id: string, patch: Partial<Draft>): void {
    this.drafts.update(values => ({ ...values, [id]: { ...this.draft(id), ...patch } }));
    this.invalidate();
  }

  private invalidate(): void {
    this.result.set(null);
    this.confirmed.set(false);
    this.error.set('');
    this.submissionFeedback.set('');
  }

  protected async preview(): Promise<void> {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    this.result.set(null);
    this.acknowledged.set(new Set());
    this.confirmed.set(false);
    try {
      const preferences = this.settings.current() ?? await this.settings.load();
      const signature = this.signature();
      const grant = this.destination.state().selection;
      if (!grant && !preferences.destinationDisplayPath) throw new Error('Escolha uma pasta de destino.');
      const input = this.selection().map(item => {
        const { id } = item;
        const draft = this.draft(id);
        const cover = this.covers()[id];
        return { ...conversionItem(id, this.quality(id), draft.start, draft.end), destinationGrantId: grant?.grantId,
          fileName: draft.fileName || undefined, organizeByArtistAlbum: draft.organize,
          metadata: metadataPayload(this.fields(item)), coverId: cover?.coverId, coverSource: cover?.coverSource };
      });
      const { items } = await previewBatch({ items: input }, this.abort.signal);
      if (signature === this.signature()) this.result.set({ signature, input, items });
    } catch (error) {
      if (!this.abort.signal.aborted) this.error.set(error instanceof Error ? error.message : 'Falha na prévia.');
    } finally { this.busy.set(false); }
  }

  protected acknowledge(id: string, checked: boolean): void {
    this.confirmed.set(false);
    this.acknowledged.update(current => {
      const next = new Set(current);
      if (checked) next.add(id);
      else next.delete(id);
      return next;
    });
  }

  protected confirm(): void {
    const result = this.current();
    if (!result) return;
    this.confirmed.set(false);
    this.error.set('');
    try {
      confirmedBatch(result.input, result.items, this.acknowledged());
      this.confirmed.set(true);
    } catch (error) {
      this.error.set(error instanceof Error ? error.message : 'Falha na confirmação.');
    }
  }

  protected async send(): Promise<void> {
    const result = this.current();
    if (!result || !this.confirmed() || this.sending()) return;
    this.sending.set(true);
    this.error.set('');
    try {
      const batch = confirmedBatch(result.input, result.items, this.acknowledged());
      const body = JSON.stringify(batch);
      if (this.submission?.body !== body) this.submission = { body, key: crypto.randomUUID() };
      const response = await submitBatch(batch, this.submission.key, this.abort.signal);
      this.submission = undefined;
      this.confirmed.set(false);
      this.submissionFeedback.set(response.accepted.length + ' aceita(s), ' + response.rejected.length + ' rejeitada(s).');
      if (response.rejected.length) this.error.set(response.rejected.flatMap(item => item.errors.map(code =>
        this.title(item.importItemId) + ': ' + this.label(code))).join(' '));
    } catch {
      if (!this.abort.signal.aborted) this.error.set('Não foi possível confirmar o envio. Tente novamente.');
    } finally { this.sending.set(false); }
  }

  protected label(code: string): string {
    const field = this.metadataFields.find(entry => code === 'INVALID_METADATA_' + entry.key);
    if (field) return 'Revise o campo ' + field.label + '.';
    return ({
      QUALITY_LOSS: 'A taxa escolhida pode reduzir a qualidade do áudio.',
      QUALITY_NO_GAIN: 'Uma taxa igual ou superior não recupera a qualidade da fonte.',
      QUALITY_UNKNOWN: 'Comparação de qualidade indisponível para a fonte.',
      INVALID_RANGE: 'O intervalo está fora da duração do vídeo ou a duração é desconhecida.',
      INVALID_QUALITY: 'Taxa de bits inválida.',
      IMPORT_ITEM_UNAVAILABLE: 'O item está indisponível. Importe novamente.',
      DUPLICATE_ITEM: 'Item repetido no lote.',
      INVALID_CONFIGURATION: 'Configuração inválida.',
      QUALITY_CONFIRMATION_REQUIRED: 'Confirme o aviso de qualidade.',
      QUEUE_LIMIT: 'Limite de tarefas pendentes atingido.',
      DESTINATION_REQUIRED: 'Escolha uma pasta de destino.',
      DESTINATION_UNAVAILABLE: 'O destino ficou indisponível. Escolha a pasta novamente.',
      INVALID_FILE_NAME: 'Use um nome de arquivo válido, sem caminhos ou nomes reservados.',
      INVALID_COVER_SOURCE: 'Escolha novamente a origem da capa.',
      COVER_UNAVAILABLE: 'A capa expirou ou está indisponível. Escolha-a novamente.',
    } as Record<string, string>)[code] ?? code;
  }

  protected title(id: string): string {
    const item = this.selection().find(entry => entry.id === id);
    return item?.title || item?.url || '';
  }
}
