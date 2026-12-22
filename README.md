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

## Inicialização integrada

Com o ambiente verificado, execute `npm.cmd run dev` na raiz. A rotina compila
o backend e a interface, inicia o desktop e recompila a interface durante o
desenvolvimento. Na primeira execução, o pacote pode baixar o runtime Electron.
O Electron confirma a prontidão autenticada do backend antes de abrir a janela.
Confira a mensagem “Backend local conectado” e navegue pelas quatro áreas. Ao
fechar a janela, o backend encerra e libera a porta e o lock da área de dados.

O ambiente de desenvolvimento usa `.local/dev-desktop/` para o banco,
configurações, logs, temporários e capas. O log do backend fica em
`.local/dev-desktop/logs/backend.log`. Os testes usam bancos temporários separados,
mesmo quando `YOUFY_DATA_DIR` aponta para a pasta de desenvolvimento.
Se um banco antigo contém a migração de teste `V2__upgrade_fixture.sql`,
preserve a pasta antiga e defina `$env:YOUFY_DATA_DIR = Join-Path (Get-Location) '.local/dev-desktop-clean'`
antes de executar `npm.cmd run dev` para criar um banco de desenvolvimento limpo.
Na área **Importação**, cole uma URL por linha e clique em **Importar**. Use
um vídeo e uma playlist do YouTube cujo download você tenha autorização para
realizar. Inclua a URL de um vídeo já presente no lote e uma URL de outra
origem para verificar os diagnósticos. Confira os metadados disponíveis e
marque ou desmarque os vídeos válidos. A lista mantém a ordem de entrada e
indica duplicatas, itens indisponíveis e playlists parciais ou vazias.
O yt-dlp consulta somente metadados nessa etapa. A seleção fica na tela
durante a revisão.

### Prévia e conversão individual

Selecione os vídeos válidos, ajuste a taxa de bits e informe início e fim em
segundos para cada recorte. Deixe os dois campos vazios para usar o áudio
integral. Clique em **Validar prévia** e confira o aviso de qualidade. Você
pode manter a escolha marcando a confirmação do item ou ajustar os valores e
validar novamente. Clique em **Confirmar prévia** e depois em **Enviar à fila**.
Se houver itens inválidos, revise os diagnósticos da prévia: o envio inclui
apenas os itens válidos e confirmados.

### Fila

A área **Fila** mostra o estado e o progresso atualizados por SSE. Você pode
navegar para outra área durante o processamento, cancelar uma tarefa pendente
ou ativa e tentar novamente uma tarefa com falha. Cada nova tentativa preserva
o registro anterior. O executor admite até duas conversões simultâneas.

Ao fechar o aplicativo normalmente, as tarefas ativas são canceladas e as
pendentes ficam no SQLite para a próxima inicialização. Depois de uma
interrupção inesperada, uma conversão ativa aparece como falha recuperável,
salvo quando já havia um pedido de cancelamento. Nesta fase, a conclusão indica
que o MP3 temporário foi verificado. Publicação, download e ZIP são da Fase 6.

Para verificar a codificação individual com mídia sintética, execute
`.\mvnw.cmd -Dtest=Mp3EncoderTest test` em `backend/` depois de instalar os
binários de mídia com `scripts/verify-setup.ps1 -DownloadMedia`. O teste gera
um áudio de 40 segundos, codifica o MP3 integral e o recorte de 10 a 30 segundos,
e confere os dois arquivos com ffprobe.

Para validar separadamente o contrato, a prontidão e a persistência, rode
`.\mvnw.cmd verify` em `backend/`. Na raiz, compile com
`npm.cmd run build:electron` e rode `npm.cmd run test:electron` para verificar
seleção do emissor IPC e validação do anúncio de prontidão. Com os três builds
prontos e Java 21 configurado, execute
`npm.cmd exec --offline -- electron electron/tests/desktop-smoke.cjs` para
verificar a janela, a navegação e o encerramento com a API real.

Veja o [plano](specs/001-convert-organize-audio/plan.md) e o
[guia de validação](specs/001-convert-organize-audio/quickstart.md).
