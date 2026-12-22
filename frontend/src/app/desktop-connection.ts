export type BackendStatus = 'starting' | 'ready' | 'unavailable' | 'stopping';
export type Connection =
  | { status: 'ready'; baseUrl: string; sessionToken: string }
  | { status: Exclude<BackendStatus, 'ready'>; message?: string };

declare global {
  interface Window {
    youfy?: {
      getConnection(): Promise<Connection>;
      onBackendStatus(callback: (update: { status: BackendStatus; message?: string }) => void): () => void;
    };
  }
}
