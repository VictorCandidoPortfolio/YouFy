import { Component, inject } from '@angular/core';
import { ActivatedRoute, type Routes } from '@angular/router';

@Component({
  standalone: true,
  template: '<h2>{{ title }}</h2>',
})
class AreaComponent {
  protected readonly title = inject(ActivatedRoute).snapshot.title;
}

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'importacao' },
  { path: 'importacao', title: 'Importação', component: AreaComponent },
  { path: 'fila', title: 'Fila', component: AreaComponent },
  { path: 'historico', title: 'Histórico', component: AreaComponent },
  { path: 'configuracoes', title: 'Configurações', component: AreaComponent },
];
