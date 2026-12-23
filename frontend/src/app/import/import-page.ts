import { Component, inject } from '@angular/core';
import { ConversionPreview } from '../conversion/conversion-preview';
import { Icon } from '../ui/icon';
import { ImportState } from './import-state';

@Component({
  standalone: true,
  imports: [ConversionPreview, Icon],
  templateUrl: './import-page.html',
})
export class ImportPage {
  protected readonly state = inject(ImportState);
  readonly selected = this.state.selected;
  readonly toggle = this.state.toggle.bind(this.state);
}
