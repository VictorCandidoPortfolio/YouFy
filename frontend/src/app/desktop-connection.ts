export type BackendStatus = 'starting' | 'ready' | 'unavailable' | 'stopping';
export type Connection =
  | { status: 'ready'; baseUrl: string; sessionToken: string }
  | { status: Exclude<BackendStatus, 'ready'>; message?: string };

export type DestinationChoice = { status: 'selected'; grantId: string; displayPath: string } | { status: 'cancelled' }
  | { status: 'rejected'; code: 'DESTINATION_NOT_WRITABLE' | 'DESTINATION_VOLUME_UNSUPPORTED' | 'DESTINATION_UNAVAILABLE'; message: string };
export type ExportSelection = { fileId: string } | { fileIds: string[] };

declare global {
  interface Window {
    youfy?: {
      getConnection(): Promise<Connection>;
      chooseDestination(): Promise<DestinationChoice>;
      saveExport(input: ExportSelection): Promise<{ cancelled: boolean; saved: boolean; message?: string }>;
      onBackendStatus(callback: (update: { status: BackendStatus; message?: string }) => void): () => void;
    };
  }
}
