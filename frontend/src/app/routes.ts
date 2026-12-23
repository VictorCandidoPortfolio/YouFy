import type { Routes } from '@angular/router';
import { ImportPage } from './import/import-page';
import { QueuePage } from './queue/queue-page';
import { HistoryPage } from './history/history-page';
import { SettingsPage } from './settings/settings-page';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'importacao' },
  { path: 'importacao', title: 'Importação', component: ImportPage },
  { path: 'fila', title: 'Fila', component: QueuePage },
  { path: 'historico', title: 'Histórico', component: HistoryPage },
  { path: 'configuracoes', title: 'Configurações', component: SettingsPage },
];
