import { contextBridge, ipcRenderer, type IpcRendererEvent } from 'electron';
import type { BackendStatus } from '../main/bootstrap';
import type { ExportSelection } from '../main/storage';

contextBridge.exposeInMainWorld('youfy', {
  getConnection: () => ipcRenderer.invoke('youfy:connection'),
  chooseDestination: () => ipcRenderer.invoke('youfy:destination'),
  chooseCover: () => ipcRenderer.invoke('youfy:cover'),
  saveExport: (selection: ExportSelection) => ipcRenderer.invoke('youfy:save-export', selection),
  onBackendStatus(callback: (status: { status: BackendStatus; message?: string }) => void): () => void {
    if (typeof callback !== 'function') throw new TypeError('Callback inválido.');
    const listener = (_event: IpcRendererEvent, status: { status: BackendStatus; message?: string }) => callback(status);
    ipcRenderer.on('youfy:backend-status', listener);
    return () => ipcRenderer.removeListener('youfy:backend-status', listener);
  },
});
