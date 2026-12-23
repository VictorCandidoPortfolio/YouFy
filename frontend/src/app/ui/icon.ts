import { Component, input } from '@angular/core';

@Component({
  selector: 'youfy-icon',
  standalone: true,
  templateUrl: './icon.html',
})
export class Icon {
  readonly name = input.required<string>();
}
