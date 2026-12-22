# Plano de implementação — YouFy

**Branch da funcionalidade** — `001-convert-organize-audio`

**Data** — 2026-12-22

**Especificação** — [spec.md](./spec.md)

## Resumo

O YouFy será instalado como aplicativo desktop. A interface web definida na especificação será executada no Renderer do Electron, e o Spring Boot será iniciado como servidor de loopback privado. Os fluxos permanecem locais, com acesso ao YouTube para obter conteúdo cujo download seja autorizado. A entrega inicial cobre Windows 11 x64 e mantém contratos portáveis para Linux. A especificação e a constituição são as referências de aceite.

## Contexto técnico

- **Stack** — Java 21, Spring Boot, Spring Data JPA, SQLite JDBC e Hibernate SQLiteDialect, Flyway, Maven, ProcessBuilder, ExecutorService, FFmpeg/ffprobe, yt-dlp, Angular standalone, TypeScript, SCSS, Signals, RxJS, Electron, IPC, npm, electron-builder/NSIS, REST, SSE e OpenAPI/Swagger. Matriz, dependências transitivas relevantes e gates de compatibilidade em [research.md](./research.md).
- **Persistência** — SQLite em disco local. Preferências, fila e histórico persistem. MP3, capas e exportações são arquivos. Nenhuma transação envolve rede, processo externo, compactação ou I/O de mídia.
- **Testes** — JUnit 5, Mockito, integração com SQLite real e temporários isolados, testes Angular e testes desktop com artefato Electron. Fluxos em [quickstart.md](./quickstart.md).
- **Escala** — Um usuário e um processo Java por perfil. Instância única; por padrão, duas conversões, com faixa inicial de 1–4. Fila persistida com até 1.000 pendências; limite inicial de 100 URLs por submissão e 500 entradas por playlist, com indicação quando atingido. Valores de engenharia propostos, calibrados com arquivos de referência antes da distribuição.
- **Orçamentos iniciais** — Inspeções com até dois processos independentes da fila; até 90 s por resolução de URL, até 30 min por conversão, até 1 GiB de entrada e 10 MiB/16 megapixels de capa. Verificar espaço disponível antes e durante a escrita, com orçamento agregado inicial de 4 GiB gerenciados por operações temporárias e margem de espaço livre de 512 MiB por volume. Aplicar limites também em downloads de miniaturas, saídas de processos e ZIP temporário; ajustar com medições. Progresso SSE até 2 atualizações/s por tarefa, com estados terminais imediatos.
- **Padrões de uso** — MP3 em 192 kb/s, opções 128, 192, 256 e 320 kb/s; pasta inicial YouFy na pasta Música reconhecida pelo SO, criada quando autorizada; se indisponível, pedir seleção. Comparar a taxa de bits escolhida com a taxa de origem quando comparável. Avisar sobre possível perda se for inferior, sobre ausência de recuperação de qualidade se for igual ou superior e sobre comparação indisponível se faltarem dados. Permitir rever ou manter a escolha. A taxa de bits é uma indicação e não mede qualidade perceptual. Provar os critérios CS-001–006 no produto.

## Verificação da Constituição

| Princípio | Antes da pesquisa e após o desenho |
| --- | --- |
| I. Qualidade | Aprovado. Nomes de código em inglês, Java como referência para cada regra, abstrações nas fronteiras reais. |
| II. Arquitetura | Aprovado. Monólito por funcionalidade, domínio independente de HTTP e Electron, integrações isoladas. Justificativas na pesquisa. |
| III. Testes | Aprovado no desenho. Cobertura de regras e casos extremos com testes unitários, SQLite real e fluxos desktop. Evidência de execução pertence à implementação. |
| IV. Segurança | Aprovado no desenho. Validação por fronteira, segredo por execução, escrita sem sobrescrita, limpeza e controle de recursos. Gates na instalação. |
| V. Documentação | Aprovado. Artefatos e justificativas em português brasileiro, com contratos rastreáveis. |
| VI. Desenvolvimento | Aprovado. Escopo restrito à especificação e decisões do usuário. Limites operacionais propostos serão validados; mudanças de regras exigem consulta. |

## Estrutura do projeto

### Documentação da funcionalidade

- [Pesquisa](./research.md), [modelo de dados](./data-model.md), [contratos](./contracts/) e [guia de validação](./quickstart.md).
- A decomposição em tarefas será feita em uma etapa posterior.

### Código-fonte no repositório

| Diretório previsto | Conteúdo |
| --- | --- |
| `backend/` | Projeto Maven, `src/main/java` por funcionalidade, migrations Flyway em recursos, testes unitários e integração. |
| `frontend/` | Projeto Angular, páginas e componentes por área, contratos, estado e clientes REST/SSE. |
| `electron/` | Main, preload, configuração de empacotamento e testes desktop. |
| `scripts/` | Rotinas de desenvolvimento integrado, verificação de ferramentas e distribuição. |
| `specs/` e `.specify/` | Artefatos e configuração existentes do Spec Kit. |

Usar um workspace npm para `frontend` e `electron` com lockfile único. Manter Maven independente. No desenvolvimento integrado, Main serve o build Angular com observação de alterações pela mesma origem local do pacote instalado; o modo Angular separado serve a interface para testes com substitutos. Ignorar bancos e sidecars, arquivos pessoais, temporários, logs, dependências e builds.

## Arquitetura e contratos

### Backend por funcionalidade

| Módulo | Responsabilidade e comunicação |
| --- | --- |
| Importação | Normalizar URLs do YouTube, resolver vídeos e playlists no adaptador yt-dlp e produzir prévias com erros por item. Consulta histórico por identidade canônica para o aviso de conversão anterior. |
| Metadados | Propor valores a partir da prévia e validar edição/capa, produzindo configuração pronta para conversão. Assets são referências gerenciadas pelo armazenamento. |
| Conversão | Validar qualidade, disponibilidade e recorte, executar os adaptadores e produzir MP3 temporário validado com capa e tags. Retorna progresso e resultado à fila via callbacks internos tipados. |
| Fila | Receber lote, congelar configurações, persistir tentativas e transições, coordenar concorrência, cancelamento, SSE e retomada de pendências. Chama Conversão e Armazenamento. |
| Armazenamento | Autorizar destinos, normalizar caminhos, publicar arquivos sem sobrescrita, reconciliar intenções de publicação, conferir disponibilidade e preparar exportações. |
| Histórico | Expor projeção persistida das tentativas, busca e filtros. Ocultar registros sob demanda sem apagar arquivos nem alterar o estado da fila. |
| Configurações | Persistir preferências e fornecer padrões na configuração de lotes; informar ao agendador o limite efetivo. |

Controllers validam DTOs e delegam; casos de uso orquestram; domínio concentra regras; repos e adaptadores ficam na infraestrutura. A projeção de histórico decorre de dados já persistidos, evitando uma dependência circular com a fila. Usar mapeamento explícito onde API, domínio e persistência divergem. Erros centralizados com códigos estáveis, mensagens em português e correlação por identificador; stack traces em logs internos redigidos.

### Desktop e frontend

- **Main** — Instância única; janela, protocolo local seguro `app://youfy`, diálogos nativos, configuração privada, ciclo do processo Java e contenção de descendentes. Restringir remetente/frame IPC, navegação, novas janelas e permissões.
- **Preload** — `contextBridge` com capacidades nomeadas e tipadas. Argumentos validados dos dois lados, sem canal IPC genérico e sem acesso irrestrito a Node ou ao disco.
- **Renderer** — Páginas standalone de Importação (prévia, seleção, recorte, qualidade e metadados), Fila (progresso, motivo, cancelar/repetir), Histórico (busca/filtros, caminhos e disponibilidade) e Configurações. Tratar carregamento, vazio, resultados parciais, sucesso e perda de comunicação. Componentes SCSS com tema escuro, foco visível, acesso por teclado e estados com texto.
- **Estado** — Signals para formulários e estado compartilhado da fila; RxJS para operações HTTP e streaming com descarte no ciclo de vida. Uma conexão de eventos por janela, mantida na navegação. Ao reconectar, estado REST e cursor substituem a projeção antiga, com buffering para fechar a janela entre snapshot e stream conforme o contrato. Identificar geração do backend e ignorar revisões antigas.
- **API** — REST versionada e SSE no loopback. O bootstrap entrega ao Main uma porta escolhida pelo SO e credenciais efêmeras separadas de controle e de interface, passadas por canal privado. A interface usa cabeçalho via fetch também para SSE, com CORS explícito para a única origem autorizada. Origem, Host, autenticação da instância e tamanho de entrada são validados independentemente. Swagger UI local de desenvolvimento, com dados de teste e sem publicar documentação remotamente. [Orientações oficiais do Electron](https://www.electronjs.org/docs/latest/tutorial/security).

### Ciclo de vida e ferramentas

1. Main obtém o lock de instância, resolve recursos, valida manifesto e executáveis e inicia o Java com argumentos fixos e ambiente mínimo. O servidor escuta em `127.0.0.1` com porta zero; stdout estruturado anuncia geração e porta efetiva após migrations e reconciliação. Main confirma readiness autenticado com tempo limite antes de liberar a interface.
2. ProcessBuilder usa argumentos discretos, caminhos absolutos aprovados, diretório de trabalho privado e ambiente previsível. Desabilitar configuração externa, plugins ou flags do usuário, instalação dinâmica de componentes e carregamento de credenciais de navegador. Consumir stdout/stderr em paralelo com limites, analisar JSON e eventos estruturados, interpretar exit codes, medir timeout e encerrar a árvore.
3. Importação reconstrói URLs a partir de IDs validados em origens previstas. A rede do extrator usa proxy de saída local restrito a conexões HTTPS para famílias de hosts YouTube/CDN necessárias; o proxy valida cada destino, resolve apenas endereços públicos e conecta ao endereço já validado. Miniaturas passam pela mesma política. O adaptador de rede deve ser validado contra conexões fora da política, inclusive em redirecionamentos, novas conexões e miniaturas; o FFmpeg recebe somente arquivos locais e protocolos indispensáveis. Sem cookies, login ou execução de entradas como argumentos livres.
4. FFmpeg aplica recorte, codificação MP3 e ID3; ffprobe confere formato, duração e metadados. Atualizações de ferramentas passam por manifesto versionado, procedência, verificação de integridade, licença e smoke tests. Distribuição pela próxima versão do instalador com reversão da combinação de versões. [Documentação oficial do yt-dlp sobre EJS](https://github.com/yt-dlp/yt-dlp/wiki/EJS).
5. Saída normal fecha admissão, cancela ativos de forma controlada, mantém pendentes, conclui commits já iniciados, limpa temporários e encerra backend. No Windows, validar contenção de árvore com Job Object ligado ao Main e associação antes de o backend poder criar filhos. A opção de integração nativa mínima só entra se demonstrar a garantia necessária; ProcessHandle auxilia o encerramento cooperativo. Processo Java inesperadamente encerrado invalida a sessão, bloqueia comandos e informa a recuperação. Nova sessão reconcilia saídas, restaura pendências e deixa tentativas ativas interrompidas disponíveis para nova tentativa manual. Linux futuro qualifica contenção e permissões equivalentes.

### Fila, concorrência e arquivos

- A fila durável contém os itens pendentes; despachar para ExecutorService apenas com capacidade disponível, sem fila ilimitada em memória. A reivindicação altera estado e versão em transação curta e protege contra dupla execução. Redução do limite suspende novas admissões aos workers até o nível ativo baixar, sem interromper tarefas já iniciadas.
- Progresso volátil e coalescido; estados, configurações e vínculos com saída persistidos. Usar chaves de repetição de comandos mutáveis conforme contrato; repetir uma falha cria nova tentativa rastreável. Mudanças publicadas após commit.
- Cancelamento e publicação competem pela mesma decisão de finalização. Cancelamento aceito antes do ponto de publicação impede resultado definitivo; após a decisão de publicação, a solicitação recebe o estado corrente e não desfaz um arquivo concluído. Investigar e reconciliar intenções pendentes antes de publicar estado terminal. [Modelo de dados](./data-model.md).
- Para publicar, gerar staging exclusivo e fechado, no volume do destino, e criar nome final com primitiva sem substituição. Qualificar primeiro NTFS, usando hard link para staging e identidade verificável; registrar intenção antes e concluir estado antes de remover evidência. Validar volume e capacidade logo na escolha do destino. Permitir destino gravável e qualificado. Para volume gravável sem publicação segura qualificada, explicar a incompatibilidade e permitir outra escolha. Para destino sem escrita, bloquear e informar erro de permissão. Qualificar outros sistemas de arquivos somente após demonstração de garantias equivalentes. O banco não presume atomicidade conjunta com o disco. [API Java NIO](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html).
- Instalação e artefatos do pacote são somente leitura. Criar subdiretórios separados para banco, configurações operacionais, logs, cache/temporários e capas gerenciadas na área de dados do usuário. Preferências da aplicação vivem no SQLite. Saídas permanecem na pasta escolhida. Vincular autorização de destino à escolha nativa ou à preferência validada, revalidar contenção, nomes reservados, tamanho, caminhos absolutos indevidos, symlinks/junções e permissões na escrita. Não usar comparações por prefixo de string.
- Proteger diretórios temporários e arquivos intermediários desde sua criação, incluindo staging no destino e intermediários de exportação. No Windows, aplicar e verificar ACL restritiva em diretório privado, considerando a herança efetiva. Em Linux, ao qualificar a plataforma, aplicar permissões POSIX equivalentes, como 0700 para diretórios e 0600 para arquivos quando apenas o proprietário precisa de acesso. Se não for possível aplicar ou verificar a proteção exigida, falhar de forma controlada antes de gravar conteúdo e limpar resíduos próprios.
- ZIP preparado em área controlada, com arquivos selecionados validados na origem, nomes internos relativos e únicos, e orçamento de espaço. Ausência de item impede entregar um ZIP parcial. Downloads e ZIP passam pelos fluxos autorizados do contrato. Remover temporários próprios ao terminar, com revarredura de resíduos de crash; jamais remover por varredura ampla de pasta musical.
- Banco local com WAL em versão corrigida, chaves estrangeiras em cada conexão, timeout curto e escrita serializada; consultas paginadas e transações sem streams abertos durante envio de arquivos. Verificar migração limpa e upgrade. [SQLite WAL](https://www.sqlite.org/wal.html).

## Segurança, empacotamento e diagnóstico

- Electron com `contextIsolation`, `sandbox`, `nodeIntegration: false` e CSP restrita a recursos empacotados e ao loopback da sessão. Miniaturas são bytes validados e apresentados localmente. A prévia REST fornece metadados disponíveis como sugestões opcionais, aplicadas na primeira abertura do editor e sem substituir edições do usuário em atualizações. Nenhuma credencial em URL, argumentos, logs ou repositório. O segredo da instância não representa conta de usuário; protege a API de chamadas sem a capacidade, sem presumir isolamento contra software executado com os mesmos privilégios administrativos.
- Instalador Windows via NSIS. Angular e scripts Electron empacotados; runtime Java, JAR e executáveis externos em `extraResources` fora do ASAR, localizados por caminhos absolutos. Avaliar jlink em Windows limpo incluindo reflexão, SQLite nativo, HTTPS e processo filho. Manter como alternativa o runtime Java 21 redistribuível completo. Inventário e avisos de licença por artefato, origem e configuração do FFmpeg, bibliotecas de terceiros e runtime. Validar instalação, atualização e desinstalação, preservando dados do usuário.
- Logs por componente com data, nível, operação, ID da tentativa e categoria de erro. Rotação por tamanho, proposta de 5 arquivos de 5 MiB por componente. Limitar stderr, remover segredos e dados de entrada desnecessários, e separar mensagem da UI de diagnóstico interno. Sem telemetria remota.

## Rastreabilidade e validação

| Requisitos | Responsáveis | Evidência esperada |
| --- | --- | --- |
| RF-001–003 | Importação, histórico | HU-01, CS-001; casos de playlists, duplicação por ID e indisponibilidade por item. |
| RF-004–006 | Conversão, fila | HU-02, CS-002; FFmpeg em arquivos controlados e aviso antes do envio. |
| RF-007–008 | Metadados, armazenamento, conversão | HU-05; tags, capa e entrada inválida com amostras locais. |
| RF-009–010, RNF-003 | Fila e SSE | HU-03, CS-003; reconexão, concorrência, cancelamento, falha e retry, com testes de corrida e crash. |
| RF-011–014, RNF-004 | Armazenamento | HU-04, CS-004; colisão, remoção de temporários, ZIP, permissões e reconciliação. |
| RF-015–016 | Histórico | HU-06, CS-005; reinício, busca, filtros e exclusão lógica. |
| RF-017–018, RNF-001 | Configurações, Electron, Angular | HU-07, CS-005–006; instalação e reinício, navegação e aceite de usabilidade. |
| RNF-002 | Fronteiras HTTP, IPC, importação e arquivos | Testes negativos para URLs, origem, argumentos, imagens, caminhos, tamanho e autorização de destino. |

## Riscos e marcos

1. **Qualificar stack e plataforma** — Confirmar árvore de dependências, importação de mídia autorizada, migrations e versão SQLite embarcada, processo Job Object, rede controlada e publicação NTFS sem sobrescrita. Qualificar também instalação em máquina limpa. Falha bloqueia a adoção da combinação afetada e exige rever a decisão em pesquisa. Na fundação, validar a estrutura do OpenAPI e a resolução de referências antes de iniciar histórias que dependem da API. Repetir a validação formal e a regressão dos contratos completos na entrega final.
2. **Entregar fluxo P1** — Bootstrap, importação, conversão, fila e arquivos. Incluir testes de encerramento, perda de energia simulada por interrupção, concorrência e ausência de espaço desde o início.
3. **Completar P2 e distribuição** — Metadados, histórico, preferências e acabamento. Validar licença, acessibilidade básica, estabilidade SSE, regressão no instalador e critérios de sucesso. Mudanças do YouTube e da cadeia FFmpeg/yt-dlp serão tratadas por smoke tests fora dos testes determinísticos.
4. **Decisões de planejamento** — A solicitação desktop concretiza o ambiente da interface web da especificação. Escopo Windows 11 x64, volumes NTFS iniciais, limites e padrões são escolhas documentadas aqui. Recuperação retoma somente itens ainda pendentes; itens iniciados e interrompidos são registrados para nova tentativa consciente. Quaisquer alterações de regra funcional serão consultadas antes da implementação.

## Controle de complexidade

Não há desvios constitucionais. As fronteiras nativas, a proteção da API local, a contenção de processos e a reconciliação de arquivos atendem a requisitos explícitos e possuem testes de qualificação.
