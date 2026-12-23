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
desenvolvimento. O `npm ci` prepara o Electron usado no desenvolvimento.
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
segundos para cada recorte. Escolha uma pasta local em NTFS e, se quiser,
informe o nome de cada MP3 ou ative a organização pelos campos de artista e álbum
disponíveis na origem. Deixe os dois campos de recorte vazios para usar o áudio
integral. Clique em **Validar prévia** e confira o aviso de qualidade. Você
pode manter a escolha marcando a confirmação do item ou ajustar os valores e
validar novamente. Clique em **Confirmar prévia** e depois em **Enviar à fila**.
Se houver itens inválidos, revise os diagnósticos da prévia: o envio inclui
apenas os itens válidos e confirmados.

### Metadados e capa

Na prévia, edite título, artista, álbum, gênero, ano e número da faixa. Os
campos disponíveis na origem aparecem como sugestões. Você pode alterar ou
limpar cada campo e validar novamente a prévia mantendo as edições. O nome do
MP3 continua independente do título gravado na tag.

Use **Usar imagem original** quando houver imagem da origem, ou **Escolher
capa local** para importar PNG ou JPEG de até 10 MiB e 16 megapixels. A capa
preparada fica na área de dados local e permanece disponível enquanto uma
tentativa ainda precisar dela, inclusive para repetir uma falha. Após a
conversão, confira as tags e a capa no seu reprodutor ou com
`ffprobe -v error -show_format -show_streams caminho.mp3`.

### Fila

A área **Fila** mostra o estado e o progresso atualizados por SSE. Você pode
navegar para outra área durante o processamento, cancelar uma tarefa pendente
ou ativa e tentar novamente uma tarefa com falha. Cada nova tentativa preserva
o registro anterior. O executor admite até duas conversões simultâneas.

Ao fechar o aplicativo normalmente, as tarefas ativas são canceladas e as
pendentes ficam no SQLite para a próxima inicialização. Depois de uma
interrupção inesperada, uma conversão ativa aparece como falha recuperável,
salvo quando já havia um pedido de cancelamento ou a publicação puder ser
confirmada pelo arquivo no destino. A conclusão registra o MP3 publicado na
pasta escolhida. Em **Fila**, use **Salvar MP3** para gravar uma cópia ou marque
**Incluir no ZIP** nas linhas desejadas e clique em **Exportar ZIP**. Um nome
já ocupado é preservado e a operação informa a colisão.

### Histórico

Em **Histórico**, pesquise por título ou URL e filtre por estado ou período.
As datas do seletor seguem o horário local e incluem os dois dias escolhidos.
Abra **Configuração da conversão** para conferir os parâmetros usados. Se o
arquivo for movido ou excluído, a tela mantém o caminho registrado e indica
que ele está indisponível.

**Remover registro** pede confirmação e oculta o item do histórico, preservando
a tarefa da fila e o MP3. Ao importar um vídeo novamente, o aviso de conversão
anterior considera as conversões concluídas que continuam visíveis no histórico.

### Configurações

Salve a qualidade padrão, a pasta de destino e o máximo de 1 a 4 conversões
simultâneas. O YouFy começa com 192 kb/s e duas conversões simultâneas. Quando
puder usar a pasta Música do sistema, cria nela a subpasta YouFy. Se o destino
inicial estiver indisponível, escolha uma pasta em **Configurações** ou na prévia.

As novas conversões usam os padrões salvos na ausência de uma escolha na prévia.
Tarefas já criadas conservam a qualidade e o destino. Ao reduzir o limite, as
conversões em andamento terminam e a fila aguarda capacidade para iniciar outras.

### Publicação segura

A publicação cria um intermediário privado no mesmo volume e usa um hard link
no NTFS para criar o nome definitivo sem substituir. A intenção no SQLite, a
identidade física e o checksum permitem reconciliar uma interrupção sem atribuir
à tarefa um arquivo de terceiros. A reserva de espaço limita o uso temporário
agregado a 4 GiB, com margem de 512 MiB por volume. Conversões anteriores que
terminaram antes desta migration podem aparecer na fila sem um arquivo exportável.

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
Execute `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-desktop-storage.ps1`
para verificar, com material sintético, importação, armazenamento individual e em
lote, cancelamento, colisão e exportação MP3/ZIP. O teste usa um diretório isolado
em `.local/` e o FFmpeg instalado pelo script de preparação.

Veja o [plano](specs/001-convert-organize-audio/plan.md) e o
[guia de validação](specs/001-convert-organize-audio/quickstart.md).

## Instalador do Windows

Com os pré-requisitos de desenvolvimento preparados, execute na raiz:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build-installer.ps1
```

O build grava `dist/YouFy-Setup-0.1.0-x64.exe` e o SHA-256 ao lado. A
preparação pode baixar insumos com versões fixadas. O instalador contém o
Angular, o backend, o Java e os binários de mídia; a instalação é offline e
dispensa Java, Node e ferramentas de mídia pré-instalados. O acesso ao YouTube
continua dependendo de rede.

Para atualizar, feche o YouFy e execute o instalador da versão seguinte com
o mesmo identificador de aplicativo. A desinstalação padrão preserva a área
de dados do usuário e os arquivos de áudio. Consulte o inventário de
componentes e a situação da validação antes de distribuir o pacote.
[Avisos de terceiros](electron/THIRD-PARTY.md) · [Guia de validação](specs/001-convert-organize-audio/quickstart.md)

## Download

[Baixar YouFy para Windows] [https://github.com/VictorCandidoPortfolio/YouFy/releases]
