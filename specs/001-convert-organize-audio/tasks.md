---
description: "Tarefas incrementais de implementação do YouFy"
---

# Tarefas — Conversão e organização de áudio no YouFy

**Entradas** — [Especificação](./spec.md), [plano](./plan.md), [pesquisa](./research.md), [modelo de dados](./data-model.md), [contratos](./contracts/README.md), [guia de validação](./quickstart.md) e [constituição](../../.specify/memory/constitution.md).

**Testes** — Escrever os testes do incremento antes dos componentes que eles verificam, observar a falha esperada e executar novamente no checkpoint. Usar mídia sintética, processos controlados e SQLite real temporário.

## Formato e caminhos

`[P]` permite trabalhar em paralelo após concluir as dependências, desde que os arquivos alterados sejam distintos. `[USn]` corresponde à história `HU-0n`. Os caminhos são relativos à raiz do repositório e os pacotes indicados ficam dentro do namespace Java escolhido no setup. As citações `Entidade.campo` usam os nomes lógicos do modelo, com identificadores de código em inglês.

## Fase 1 — Configuração inicial

**Checkpoint e teste independente** — Três projetos compilam e os lockfiles resolvem a stack pesquisada.

- [X] T001 [P] Inicializar Spring Boot no Java 21, Maven Wrapper e BOMs com JUnit 5 e Mockito em `backend/`. **Dependências** — nenhuma.
- [X] T002 [P] Inicializar workspace npm, Angular standalone e Electron em `package.json`, `frontend/` e `electron/`. **Dependências** — nenhuma.
- [X] T003 [P] Excluir bancos, logs, arquivos pessoais, builds e dependências do Git em `.gitignore`. **Dependências** — nenhuma.
- [X] T004 Verificar árvore Maven, lockfile e procedência e capacidades de Java, FFmpeg/ffprobe, yt-dlp/EJS e Deno em `scripts/`. **Dependências** — T001, T002.
- [X] T005 Documentar o bootstrap e confirmar builds isolados em `README.md` e `scripts/`. **Dependências** — T001, T002, T003, T004.

## Fase 2 — Fundação e inicialização integrada

**Checkpoint e teste independente** — Electron abre o Angular após a prontidão autenticada; fechar encerra o backend e a árvore de processos de teste.

- [X] T006 [P] Criar testes de migrations limpas e upgrade, SQLite temporário, dialeto, WAL corrigido, FKs e contenção em `backend/src/test/`. **Dependências** — T005.
- [X] T007 [P] Validar estruturalmente o contrato de `specs/001-convert-organize-audio/contracts/openapi.yaml`, incluindo referências e esquema OpenAPI, antes das histórias. Criar testes de API local, bootstrap, autenticação da instância, IPC e ciclo de vida em `backend/src/test/` e `electron/tests/`. **Dependências** — T005.
- [X] T008 [P] Criar fixtures e testes de subprocessos para saída estruturada, timeout e encerramento de descendentes em `backend/src/test/`. **Dependências** — T005.
- [X] T009 Configurar Flyway, JPA, SQLite JDBC, WAL/FULL, timeout, pool, serialização de escrita, restrições por conexão e lock da área de dados em `backend/src/main/resources/` e `backend/src/main/java/`. **Dependências** — T006.
- [X] T010 Implementar servidor de loopback com porta dinâmica, readiness, Origin/Host e credenciais separadas, erros Problem, Swagger local e logs redigidos com rotação em `backend/src/main/java/`. **Dependências** — T007, T009.
- [X] T011 Implementar ProcessBuilder com argumentos fixados e validados, ambiente restrito, drenagem de streams limitada, códigos de saída, timeout e cancelamento em `backend/src/main/java/`. **Dependências** — T008, T009.
- [X] T012 Implementar instância única, bootstrap privado, protocolo app://youfy, CSP, IPC restrito e contenção da árvore por Job Object qualificado em `electron/main/` e `electron/preload/`. **Dependências** — T007, T010, T011.
- [X] T013 Criar shell Angular com rotas de importação, fila, histórico e configurações, feedback de bootstrap e execução integrada em `frontend/src/app/` e `scripts/`. **Dependências** — T002, T010, T012.

## Fase 3 — US1 · Importar e revisar vídeos (P1)

**Checkpoint e teste independente** — Com substituto da origem, importar vídeo individual e lote misto com playlist, conferir duplicatas, dados e erros e alterar a seleção sem converter.

- [X] T014 [P] [US1] Escrever testes REST de importação, consulta de sessão e miniatura, entradas inválidas, playlist vazia/parcial, duplicação e restrições de rede em `backend/src/test/`. **Dependências** — T013.
- [X] T015 [P] [US1] Testar seleção, ausência de campos e feedback visual em `frontend/src/app/import/`. **Dependências** — T013.
- [X] T016 [US1] Implementar identidade, sessão e deduplicação por vídeo, ordenação, expiração e erros por entrada em `backend/src/main/java/` no pacote importing. Aplicar as definições de `Conteúdo de origem.Identidade canônica do vídeo do YouTube`, `Conteúdo de origem.URL canônica`, `Conteúdo de origem.imagem de prévia`, `Conteúdo de origem.duração em milissegundos`, `Sessão de importação.Identificador temporário`, `Sessão de importação.itens encontrados`, `Sessão de importação.playlist e posição quando aplicável`, `Sessão de importação.diagnósticos por entrada`, `Sessão de importação.conjunto de selecionáveis` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T014.
- [X] T017 [US1] Integrar yt-dlp para vídeo individual e evoluir para múltiplas URLs e playlists, com proxy de saída restrito, limites e validação de miniaturas em `backend/src/main/java/` no pacote importing. Materializar na prévia `Conteúdo de origem.informações disponíveis de qualidade e metadados`, preservando ausências conforme [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T011, T016.
- [X] T018 [US1] Integrar os endpoints de importação, consulta e miniatura ao adaptador em `backend/src/main/java/` no pacote importing. **Dependências** — T014, T017.
- [X] T019 [US1] Ligar URLs, prévia, seleção e diagnósticos à tela em `frontend/src/app/import/`. **Dependências** — T015, T018.

## Fase 4 — US2 · Converter vídeos e trechos (P1)

**Checkpoint e teste independente** — Com entradas de teste, gerar MP3 integral e recorte de 10–30 s, verificar o aviso e rejeitar intervalo inválido. O envio em lote é integrado em T032.

- [X] T020 [P] [US2] Escrever testes de contrato da prévia e submissão, cenários de seleção, recorte, avisos para taxas inferior, igual, superior e comparação indisponível e saída MP3 com mídia sintética em `backend/src/test/`. **Dependências** — T013.
- [X] T021 [P] [US2] Testar formulário de qualidade, intervalo, confirmação do aviso e envio em `frontend/src/app/conversion/`. **Dependências** — T013.
- [X] T022 [US2] Implementar configuração imutável, validação de recorte, qualidade e aviso comparativo em `backend/src/main/java/` no pacote conversion. Aplicar as definições de `Configuração de conversão.Qualidade de saída`, `Configuração de conversão.início`, `Configuração de conversão.fim` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T016, T020.
- [X] T023 [US2] Execução individual: extrair pelo adaptador, codificar com FFmpeg, conferir com ffprobe e retornar progresso e falhas em `backend/src/main/java/` no pacote conversion. **Dependências** — T011, T022.
- [X] T024 [US2] Implementar POST /tasks/preview com erros e avisos por item, e preparar o cliente de envio do lote em `backend/src/main/java/` no pacote conversion e `frontend/src/app/conversion/`. **Dependências** — T018, T020, T022.
- [X] T025 [US2] Integrar seleção e formulário à prévia em `frontend/src/app/conversion/`. **Dependências** — T019, T021, T024.

## Fase 5 — US3 · Fila assíncrona e SSE (P1)

**Checkpoint e teste independente** — Com publicação substituída por fixture, comprovar limite, cancelamento, retry, falha isolada, reconexão e processamento durante a navegação.

- [X] T026 [P] [US3] Escrever testes de contrato REST da fila e SSE para lote parcial, idempotência, snapshot, geração, sequência e reconexão em `backend/src/test/`. **Dependências** — T013.
- [X] T027 [P] [US3] Testar executor, aquisição única, corrida de estados, cancelamento, retry, reinício e desligamento em `backend/src/test/` em arquivos separados dos testes de contrato. **Dependências** — T013.
- [X] T028 [P] [US3] Testar fila Angular com estado simulado, progresso e reconexão em `frontend/src/app/queue/`. **Dependências** — T013.
- [X] T029 [US3] Criar migration e repositório de tentativas com índices e transições condicionais em `backend/src/main/resources/db/migration/` e `backend/src/main/java/` no pacote queue. Aplicar as definições de `Tarefa de conversão.Identificador`, `Tarefa de conversão.retratos de origem e parâmetros`, `Tarefa de conversão.estado`, `Tarefa de conversão.progresso`, `Tarefa de conversão.versão monotônica`, `Tarefa de conversão.datas de criação/início/fim`, `Tarefa de conversão.erro público opcional`, `Tarefa de conversão.vínculo opcional à tentativa anterior e ao resultado` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T009, T022, T027.
- [X] T030 [US3] Implementar ExecutorService limitado, reivindicação, estados, cancelamento, nova tentativa, proteção contra execução duplicada e recuperação das pendências em `backend/src/main/java/` no pacote queue. **Dependências** — T023, T029.
- [X] T031 [US3] Expor snapshot, submissão individual ou parcial em lote, cancelamento e retry com idempotência conforme OpenAPI em `backend/src/main/java/` no pacote queue. **Dependências** — T026, T030.
- [X] T032 [US3] Integrar envio individual e em lote no Angular com feedback de aceites e rejeições em `frontend/src/app/conversion/` e `frontend/src/app/queue/`. **Dependências** — T025, T028, T031.
- [X] T033 [US3] Emitir SSE pós-commit, com cursor coerente, heartbeat, coalescência de progresso e descarte de assinante lento em `backend/src/main/java/` no pacote queue. **Dependências** — T026, T031.
- [X] T034 [US3] Ligar stream único à fila, preservar reatividade na navegação, reconciliar snapshot e mostrar estados, progresso e ações em `frontend/src/app/queue/`. **Dependências** — T028, T032, T033.

## Fase 6 — US4 · Salvar e exportar arquivos (P1 · MVP)

**Checkpoint e teste independente** — Converter no desktop vídeo individual e lote, obter MP3 e ZIP, comprovar proteção contra colisão e conferir ambas as ordens da corrida entre conclusão e cancelamento.

- [X] T035 [P] [US4] Escrever testes REST binários, de ZIP e dos casos de destino gravável compatível, gravável incompatível e sem escrita, além de contenção NTFS, colisão, identidade física, falta de espaço e recuperação. Verificar permissões na criação de diretórios temporários e intermediários, ACLs no Windows e permissões POSIX quando o Linux for qualificado. Cobrir falha controlada se a proteção não puder ser estabelecida. Manter os testes em `backend/src/test/`. **Dependências** — T013.
- [X] T036 [P] [US4] Testar a união discriminada de chooseDestination em `electron/tests/`, incluindo sucesso, cancelamento e rejeições com códigos distintos para falta de permissão de escrita e volume incompatível. Verificar mensagens sanitizadas, ausência de concessão quando rejeitado e tratamento dos resultados no Angular em `frontend/src/app/storage/`. Cobrir também saveExport e acesso indevido. **Dependências** — T013.
- [X] T037 [US4] Persistir intenção de publicação e resultado único por tentativa em `backend/src/main/resources/db/migration/` e `backend/src/main/java/` no pacote storage. Aplicar as definições de `Publicação pendente.Tarefa`, `Publicação pendente.fase interna`, `Publicação pendente.local de preparação`, `Publicação pendente.destino`, `Publicação pendente.identificador do arquivo preparado`, `Publicação pendente.evidência de propriedade`, `Publicação pendente.datas`, `Resultado de áudio.Identificador`, `Resultado de áudio.tarefa`, `Resultado de áudio.caminho final`, `Resultado de áudio.data`, `Resultado de áudio.tamanho`, `Resultado de áudio.referência de verificação` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T009, T029, T035.
- [X] T038 [US4] Distinguir volume gravável compatível, gravável incompatível e destino sem escrita. Criar staging e intermediários privados com permissões verificadas antes de gravar dados e falhar de forma controlada se indisponíveis. Validar pasta e nome autorizados, organizar por artista/álbum e publicar candidato fechado em NTFS com hard link sem substituir em `backend/src/main/java/` no pacote storage. Aplicar as definições de `Configuração de conversão.destino validado`, `Configuração de conversão.nome personalizado`, `Configuração de conversão.organização por artista/álbum` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T030, T037.
- [X] T039 [US4] Integrar decisão concorrente entre cancelamento e publicação, reconciliar antes de liberar workers e limpar resíduos próprios em `backend/src/main/java/` nos pacotes storage e queue. **Dependências** — T030, T038.
- [X] T040 [US4] Implementar download e ZIP por IDs, validando seleção integral, espaço, limites, nomes internos e arquivos ausentes em `backend/src/main/java/` no pacote storage. **Dependências** — T037, T038.
- [X] T041 [US4] Integrar chooseDestination em `electron/main/`, `electron/preload/` e `frontend/src/app/storage/` com a união discriminada do contrato. No Angular, aplicar a concessão no sucesso e preservar o destino anterior no cancelamento ou na rejeição. Exibir mensagem sanitizada e permitir nova escolha nas rejeições, distinguindo falta de escrita e volume incompatível. Manter a gravação por stream sem sobrescrita, com proteção do intermediário e erro controlado se a proteção falhar. **Dependências** — T012, T036, T038, T040.
- [X] T042 [US4] Executar teste desktop de importação até exportação e regressões de reinício, colisão e corrida de cancelamento em `electron/tests/` e `scripts/`. **Dependências** — T034, T039, T041.

## Fase 7 — US5 · Editar metadados e capas (P2)

**Checkpoint e teste independente** — Editar os seis campos e aplicar capa original e local a conversões de teste; inspecionar o MP3 e confirmar rejeição de imagem inválida.

- [X] T043 [P] [US5] Testar sugestões parciais em GET /imports/{id} e escrever testes de POST /covers, vínculos, validação de imagem e leitura de tags e capa com ffprobe em `backend/src/test/`. **Dependências** — T042.
- [X] T044 [P] [US5] Testar sugestões iniciais, campos ausentes editáveis, preservação das edições após atualizar a prévia e escolha nativa de capa em `frontend/src/app/metadata/` e `electron/tests/`. **Dependências** — T042.
- [X] T045 [US5] Persistir referências de capas e vínculos com tentativas, mantendo binários fora do SQLite e limpando prévias expiradas em `backend/src/main/resources/db/migration/` e `backend/src/main/java/` no pacote metadata. Aplicar as definições de `Capa preparada.Identificador opaco`, `Capa preparada.tipo identificado`, `Capa preparada.dimensões`, `Capa preparada.referência local ou imagem original autorizada`, `Capa preparada.data`, `Capa preparada.vínculos às tentativas`, `Configuração de conversão.referência à capa` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T029, T043.
- [X] T046 [US5] Expor sugestões opcionais em GET /imports/{id} e implementar validação, endpoint de capa e incorporação de tags ID3 e imagem ao MP3 em `backend/src/main/java/` nos pacotes metadata e conversion. Aplicar as definições de `Configuração de conversão.título`, `Configuração de conversão.artista`, `Configuração de conversão.álbum`, `Configuração de conversão.gênero`, `Configuração de conversão.ano`, `Configuração de conversão.número da faixa` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T023, T045.
- [X] T047 [US5] Integrar diálogo nativo de imagem e aplicar sugestões na primeira abertura e preservar edições ao atualizar a prévia; integrar campos e capa à conversão em `electron/main/`, `electron/preload/` e `frontend/src/app/metadata/`. **Dependências** — T044, T046.

## Fase 8 — US6 · Consultar e organizar o histórico (P2)

**Checkpoint e teste independente** — Após reiniciar, buscar e filtrar, sinalizar item já convertido, identificar saída ausente e remover registro preservando o arquivo.

- [X] T048 [P] [US6] Testar contrato do histórico, persistência, filtros, arquivo ausente, remoção lógica e aviso de conversão anterior em `backend/src/test/`. **Dependências** — T042.
- [X] T049 [P] [US6] Testar filtros, resultados e remoção do registro na `frontend/src/app/` em `frontend/src/app/history/`. **Dependências** — T042.
- [X] T050 [US6] Criar visibilidade persistente e índices por identidade, estado e data, projetando origem e resultado em `backend/src/main/resources/db/migration/` e `backend/src/main/java/` no pacote history. Aplicar as definições de `Registro de histórico.Visibilidade do registro da tentativa`, `Registro de histórico.origem`, `Registro de histórico.data`, `Registro de histórico.configuração`, `Registro de histórico.estado`, `Registro de histórico.localização opcional do resultado` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T037, T048.
- [X] T051 [US6] Implementar busca paginada, disponibilidade, remoção lógica e consulta por identidade na importação em `backend/src/main/java/` nos pacotes history e importing. **Dependências** — T018, T040, T050.
- [X] T052 [US6] Integrar filtros, resultados e remoção confirmada em `frontend/src/app/history/`. **Dependências** — T049, T051.

## Fase 9 — US7 · Configurar preferências e navegar (P2)

**Checkpoint e teste independente** — Salvar os três ajustes, reiniciar e comprovar persistência, rejeição de limite inválido e navegação com fila ativa.

- [ ] T053 [P] [US7] Testar contrato /settings, reinício, limites e preservação dos parâmetros de tentativas existentes em `backend/src/test/`. **Dependências** — T042.
- [ ] T054 [P] [US7] Testar formulário, feedback e navegação com fila ativa em `frontend/src/app/settings/`. **Dependências** — T042.
- [ ] T055 [US7] Persistir registro único com validação e expor API das preferências em `backend/src/main/resources/db/migration/` e `backend/src/main/java/` no pacote settings. Aplicar as definições de `Preferências.Linha única`, `Preferências.qualidade padrão`, `Preferências.pasta padrão`, `Preferências.máximo simultâneo` em [data-model.md](./data-model.md#entidades-e-relações). **Dependências** — T041, T053.
- [ ] T056 [US7] Aplicar padrões aos novos pedidos e conectar o limite ao despachante em `backend/src/main/java/` nos pacotes settings, conversion e queue. **Dependências** — T030, T038, T055.
- [ ] T057 [US7] Conectar formulário ao diálogo de pasta e completar tema escuro, foco de teclado e feedback em `frontend/src/app/settings/` e `frontend/src/styles.scss`. **Dependências** — T054, T056.

## Fase 10 — Empacotamento e revisão

**Checkpoint e teste independente** — Instalador aprovado em Windows limpo, critérios CS-001–006 registrados e documentação atualizada.

- [ ] T058 [P] Preparar manifesto de binários e licenças, recursos fora do ASAR e avaliar Java completo versus jlink em `electron/` e `scripts/`. **Dependências** — T012.
- [ ] T059 Configurar electron-builder/NSIS com Angular, JAR, Java e ferramentas empacotadas e gerar o instalador em `electron/` e `scripts/`. **Dependências** — T042, T047, T052, T057, T058.
- [ ] T060 Validar instalação, atualização e desinstalação em Windows limpo, persistência de dados e encerramento dos processos em `electron/tests/` e `scripts/`. **Dependências** — T059.
- [ ] T061 [P] Revalidar formalmente a estrutura do OpenAPI e rodar regressão do contrato completo REST/SSE/IPC, limites e hardening em `backend/src/test/`, `electron/tests/` e `frontend/src/app/`. **Dependências** — T042, T047, T052, T057.
- [ ] T062 [P] Revisar comandos reais de desenvolvimento, testes, build, instalador e atualização em `README.md` e `specs/001-convert-organize-audio/quickstart.md`. **Dependências** — T042, T047, T052, T057.
- [ ] T063 Registrar CS-001–006, resultados de usabilidade e revisão constitucional em `specs/001-convert-organize-audio/quickstart.md`. **Dependências** — T060, T061, T062.

## Dependências e ordem de execução

| Etapa | Ordem de integração |
| --- | --- |
| Base | Configuração → fundação → inicialização integrada em T013. |
| P1 | US1 → US2 → US3 → US4. US2 testa conversão isolada, US3 usa publicação controlada e US4 integra a publicação NTFS real. |
| P2 | US5, US6 e US7 partem do MVP T042. Ordenar migrations e edições no mesmo arquivo mesmo quando as histórias estiverem abertas em paralelo. |
| Distribuição | T058 pode começar após o bootstrap. O instalador e o aceite final dependem dos checkpoints funcionais. |

### Rastreabilidade de aceite

| História | Requisitos e sinais de aceite |
| --- | --- |
| US1 | RF-001–003, RNF-002, CS-001. |
| US2 | RF-004–006, CS-002. |
| US3 | RF-009–010, RNF-003, CS-003. |
| US4 | RF-011–014, RNF-004, CS-004. |
| US5 | RF-007–008. |
| US6 | RF-015–016, RNF-001, CS-005. |
| US7 | RF-017–018, RNF-001, CS-005–006. |

### Exemplos de execução paralela

| História | Tarefas |
| --- | --- |
| US1 | T014 e T015, contratos REST e interface de importação. |
| US2 | T020 e T021, conversão/contratos e formulário. |
| US3 | T026, T027 e T028, contratos, executor e fila Angular. |
| US4 | T035 e T036, armazenamento/REST e integração nativa. |
| US5 | T043 e T044, mídia e edição de metadados. |
| US6 | T048 e T049, contrato do histórico e interface. |
| US7 | T053 e T054, preferências persistentes e interface. |

## Estratégia de implementação

1. Qualificar versões, executáveis e ciclo desktop. Resolver falhas de compatibilidade nos gates previstos no plano antes de integrar o fluxo afetado.
2. Demonstrar a prévia individual, depois testar a conversão individual com fixtures, e integrar fila e SSE. O suporte a playlists é validado em US1 e a conversão em lote no desktop entra com US3.
3. Validar o **MVP em T042**. O primeiro fluxo utilizável é importar conteúdo autorizado, converter, acompanhar e receber o MP3 sem sobrescrever arquivos. O checkpoint P1 inclui também playlists, lote, recorte e ZIP.
4. Entregar os incrementos P2 e qualificar o instalador em Windows limpo. A revisão final consolida evidências produzidas ao longo das fases.
