import { expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { ConversionPreview } from '../conversion/conversion-preview';
import { metadataDraft, metadataPayload } from './metadata';

it('mantém sugestões parciais, campos editados e remoções explícitas', () => {
  const initial = metadataDraft({ title: 'Origem', year: 2024 });
  expect(initial.artist).toBe('');
  expect(metadataPayload({ ...initial, title: '', artist: 'Editado' })).toEqual({ artist: 'Editado', year: 2024 });
  expect(() => metadataPayload({ ...initial, trackNumber: '2.5' })).toThrow(/faixa/i);
});

it('preserva a edição no formulário ao receber sugestões atualizadas', async () => {
  const fixture = TestBed.createComponent(ConversionPreview);
  const selection = { id: 'item', title: 'Vídeo', url: 'https://youtu.be/abcdefghijk', suggestedMetadata: { title: 'Inicial' } };
  fixture.componentRef.setInput('selection', [selection]);
  fixture.detectChanges();
  await fixture.whenStable();
  const inputFor = (label: string): HTMLInputElement => {
    const fields = [...fixture.nativeElement.querySelectorAll('label')] as HTMLLabelElement[];
    return fields.find(field => field.textContent?.trim() === label)!.querySelector('input')!;
  };
  expect(inputFor('Título').value).toBe('Inicial');
  const artist = inputFor('Artista');
  expect(artist.value).toBe('');
  artist.value = 'Meu artista';
  artist.dispatchEvent(new Event('input'));
  fixture.componentRef.setInput('selection', [{ ...selection, suggestedMetadata: { title: 'Atualizado', artist: 'Sugestão' } }]);
  fixture.detectChanges();
  expect(inputFor('Título').value).toBe('Inicial');
  expect(inputFor('Artista').value).toBe('Meu artista');
});
