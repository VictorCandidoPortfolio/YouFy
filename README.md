# YouFy

Aplicação desktop local para converter e organizar áudio de vídeos e playlists do
YouTube cujo download seja autorizado.

## Configuração inicial no Windows

Use Windows 11 x64, JDK 21 com `JAVA_HOME` apontando para a instalação, Node.js 24
LTS e npm 11. O Maven Wrapper em `backend/` usa Maven 3.9.16. O workspace npm
fixa Angular e CLI 21.2.28, TypeScript 5.9.3 e Electron 45.8.2.

Da raiz do repositório, em PowerShell:

```powershell
npm.cmd ci --cache .local/npm-cache
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/verify-setup.ps1 -DownloadMedia
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/verify-builds.ps1
```

A opção `-DownloadMedia` baixa as versões previstas para `.local/media/` e
compara o SHA-256 dos artefatos com o valor publicado na release. O diagnóstico
verifica o FFmpeg/ffprobe 9.1 compartilhado LGPL com libmp3lame, o yt-dlp
2026.12.12 com EJS incorporado e o Deno 2.9.9. Para repetir a checagem com os
artefatos existentes, execute `verify-setup.ps1` sem essa opção.

| Comando isolado | Resultado esperado |
| --- | --- |
| `cd backend` e `.\mvnw.cmd verify` | Teste de inicialização e JAR em `backend/target/`. |
| `npm.cmd run build:frontend` | Build Angular em `frontend/dist/youfy/`. |
| `npm.cmd run test:frontend` | Teste de renderização do componente inicial. |
| `npm.cmd run build:electron` | Compilação do Main e do preload em `electron/dist/`. |

Para inspecionar o frontend, execute `npm.cmd run start --workspace @youfy/frontend`
e abra o endereço local exibido. Para testar o processo Electron após a
compilação, execute `npm.cmd exec --offline -- electron electron`. Na primeira
execução, o pacote pode baixar o runtime Electron. O processo inicializa e
encerra com código 0.

Esta fase entrega os três componentes isolados. A abertura da janela desktop,
o servidor HTTP, a comunicação entre processos e a conversão entram nas fases
seguintes. Veja o [plano](specs/001-convert-organize-audio/plan.md) e o
[guia de validação](specs/001-convert-organize-audio/quickstart.md).
