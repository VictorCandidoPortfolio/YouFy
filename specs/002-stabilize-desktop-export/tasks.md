# Tarefas — YouFy v0.1.3

**Entradas** — [spec.md](./spec.md), [plan.md](./plan.md), [research.md](./research.md), [data-model.md](./data-model.md), [contratos](./contracts/rest.md) e [quickstart.md](./quickstart.md).

**Organização** — Incremento sobre o código v0.1.2, sem reinicializar projetos ou reestruturar domínios não afetados. Testes são obrigatórios pela especificação e constituição. Todas as tarefas começam pendentes. Uma tarefa de teste primeiro escreve os casos e demonstra falha relevante antes da implementação, e sua execução final é repetida no checkpoint correspondente.

## Formato e caminhos

- Formato obrigatório de tarefa usa checkbox, Tnnn, [P] opcional, [USn] nas fases de história e ação com caminhos relativos à raiz do repositório.
- [P] permite paralelismo somente depois de concluídas as dependências explícitas e sem edição simultânea dos mesmos arquivos. A ausência de [P] exige execução sequencial dentro da fase.
- Dep. identifica dependências por ID. Quando uma fase depende da fundação, isso significa T001–T011 concluídas, além das dependências específicas indicadas.
- Nomes novos de classes e testes são destinos propostos no domínio existente. Verificar o arquivo antes de criar e reaproveitar o equivalente existente quando houver.
- Referências `data-model.md — Entidade.campo` em tarefas implementadoras vinculam cada campo à definição canônica e às suas restrições, sem reproduzir valores divergentes. Migrations anteriormente aplicadas permanecem intactas.

| Rótulo | História da especificação | Prioridade | Fase |
| --- | --- | --- | --- |
| US1 | HU-013-01 — Instalação e execução protegida | P1 | 3 |
| US2 | HU-013-02 — Diagnóstico e recuperação de falhas | P1 | 4 |
| US5 | HU-013-05 — Individuais automáticos | P1 | 5 |
| US6 | HU-013-06 — ZIP e recuperação de exportação | P1 | 6 |
| US8 | HU-013-08 — Resultados e dados anteriores | P1 | 7 |
| US3 | HU-013-03 — Recortes independentes | P2 | 8 |
| US4 | HU-013-04 — Confirmação coletiva de qualidade | P2 | 9 |
| US7 | HU-013-07 — Fila e limpeza persistente | P2 | 10 |
| US9 | HU-013-09 — Atualização independente do yt-dlp | P2 | 11 |

A numeração dos rótulos mantém a identidade das histórias, enquanto as fases seguem prioridade e dependências. O gate externo da US1 não bloqueia trabalho funcional que não precise de sua conclusão.

## Fase 1 — Preparação incremental

**Objetivo** — Fixar a linha de base, preparar dados controlados e formalizar o contrato antes dos novos endpoints.

- [ ] T001 Registrar versões reais, baseline de testes, diretórios isolados e hashes das migrations V1–V6 em `specs/002-stabilize-desktop-export/quickstart.md`, conferindo `backend/pom.xml`, `frontend/package.json`, `electron/package.json` e `electron/release-inputs.json`. Dep. nenhuma.
- [ ] T002 [P] Preparar fixture sintética reproduzível de perfil v0.1.2 com preferências, histórico, tarefas interrompidas, MP3 existente/ausente e configuração antiga em `backend/src/test/resources/fixtures/v012-profile.sql`, com arquivos controlados em diretório temporário de teste, sem versionar banco pessoal. Dep. nenhuma.
- [ ] T003 Compor o contrato OpenAPI completo do incremento em `specs/002-stabilize-desktop-export/contracts/openapi.yaml`, referenciando os deltas REST/erros/SSE/IPC e preservando os endpoints não afetados, e validar estrutura e referências com validador compatível com OpenAPI 3.0.3 disponível no projeto ou na ferramenta de validação existente. Registrar resultado ou impedimento real em `specs/002-stabilize-desktop-export/quickstart.md`. Dep. T001.

**Checkpoint** — Baseline registrada, fixture isolada e contrato estruturalmente validado. Sem iniciar controllers novos com referências de contrato inválidas.

## Fase 2 — Fundação compartilhada

**Objetivo** — Criar a evolução aditiva de dados e os contratos de segurança comuns às histórias. Esta fase bloqueia o início da implementação das histórias.

- [ ] T004 Escrever os testes de migrations e de estrutura do contrato em `backend/src/test/java/io/youfy/foundation/V013SchemaTest.java` e `backend/src/test/java/io/youfy/foundation/V013ContractTest.java`, cobrindo índices, FKs, unicidades, rollback, leitura do perfil antigo e ausência de lotes retroativos. Dep. T002, T003.
- [ ] T005 Implementar `backend/src/main/resources/db/migration/V7__operation_diagnostics.sql` conforme `data-model.md` para `operation_diagnostic.id`, `operation_diagnostic.operation_id`, `operation_diagnostic.import_item_id`, `operation_diagnostic.task_id`, `operation_diagnostic.batch_id`, `operation_diagnostic.stage`, `operation_diagnostic.code`, `operation_diagnostic.retryability`, `operation_diagnostic.tool`, `operation_diagnostic.tool_version`, `operation_diagnostic.exit_code`, `operation_diagnostic.outcome`, `operation_diagnostic.truncated`, `operation_diagnostic.tool_installation_id`, `operation_diagnostic.tool_digest`, `operation_diagnostic.tool_generation`, `operation_diagnostic.occurred_at` e `operation_diagnostic.safe_summary`, incluindo os índices e referências lógicas rotacionáveis definidos. Dep. T004.
- [ ] T006 Iniciar `backend/src/main/resources/db/migration/V8__durable_export_batches.sql` com lotes e participantes conforme `data-model.md` para `export_batch.id`, `export_batch.requested_mode`, `export_batch.effective_mode`, `export_batch.state`, `export_batch.version`, `export_batch.created_at`, `export_batch.updated_at`, `export_batch.finished_at`, `export_batch.destination_root`, `export_batch.destination_identity`, `export_batch.authorization_source`, `export_batch.authorized_generation`, `export_batch.zip_name`, `export_batch.partial_approved_at`, `export_batch.recovery_approved_at`, `export_batch.last_error_code`, `export_batch.last_diagnostic_id`, `export_member.id`, `export_member.batch_id`, `export_member.ordinal`, `export_member.original_attempt_id`, `export_member.current_attempt_id`, `export_member.exported_attempt_id`, `export_member.decision`, `export_member.export_state`, `export_member.version`, `export_member.archive_entry_name`, `export_member.last_error_code` e `export_member.last_diagnostic_id`. Dep. T005.
- [ ] T007 Completar retenção e publicação em `backend/src/main/resources/db/migration/V8__durable_export_batches.sql` conforme `data-model.md` para `retained_audio.id`, `retained_audio.attempt_id`, `retained_audio.state`, `retained_audio.private_directory`, `retained_audio.path`, `retained_audio.transfer_source_path`, `retained_audio.transfer_source_identity`, `retained_audio.directory_identity`, `retained_audio.file_identity`, `retained_audio.size_bytes`, `retained_audio.content_digest`, `retained_audio.created_at`, `retained_audio.verified_at`, `export_result.id`, `export_result.batch_id`, `export_result.final_path`, `export_result.file_identity`, `export_result.size_bytes`, `export_result.content_digest`, `export_result.created_at`, `export_result.partial`, `export_publication.id`, `export_publication.batch_id`, `export_publication.phase`, `export_publication.staging_directory`, `export_publication.staging_identity`, `export_publication.candidate_identity`, `export_publication.destination_root`, `export_publication.destination_identity`, `export_publication.final_path`, `export_publication.size_bytes`, `export_publication.content_digest`, `export_publication.selection_fingerprint`, `export_publication.created_at` e `export_publication.confirmed_at`. Dep. T006.
- [ ] T008 Concluir `backend/src/main/resources/db/migration/V8__durable_export_batches.sql` com `export_submission` e vínculo de tentativa, conforme `data-model.md` para `export_submission.idempotency_key`, `export_submission.fingerprint`, `export_submission.batch_id`, `export_submission.created_at`, `export_submission.response_payload` e `conversion_attempt.export_member_id`, persistindo o status e o corpo originais versionados/sanitizados conforme a definição canônica, com verificação do teto UTF-8 antes do commit e rollback integral em excesso, sem tokens de sessão. Dep. T007.
- [ ] T009 Implementar `backend/src/main/resources/db/migration/V9__queue_visibility.sql` conforme `data-model.md` para `conversion_attempt.queue_hidden_at`, mantendo sua independência de `conversion_attempt.history_visible` e os índices de apresentação e de agendamento definidos. Dep. T008.
- [ ] T010 Estender a allowlist explícita e o preflight dos contratos novos em `backend/src/main/java/io/youfy/foundation/LocalApi.java` e cobrir em `backend/src/test/java/io/youfy/foundation/V013ContractTest.java` métodos, cabeçalhos, tamanhos, Origin/Host, sessão e rejeição de caminhos arbitrários, sem liberar rotas ou headers genéricos. Executar T004 após V7–V9. Dep. T009.
- [ ] T011 Implementar o catálogo de ferramentas e a negociação `protocolVersion=2` em `backend/src/main/java/io/youfy/foundation/ToolCatalog.java`, nos componentes de bootstrap em `backend/src/main/java/io/youfy/foundation/`, em `electron/main/bootstrap.ts`, `electron/preload/index.ts` e nos modelos de conexão em `frontend/src/app/`, preservando `apiVersion='1'`, sondando versões pelo ambiente mínimo e testando mistura incompatível em `electron/tests/bootstrap.test.cjs`. Dep. T010.

**Checkpoint** — V7–V9 aplicam em perfil novo e v0.1.2 sem alterar checksums anteriores. Contratos, rotas e bootstrap têm testes. A fundação não remove arquivos nem exporta tarefas antigas.

## Fase 3 — US1 — Distribuição e execução protegida (P1)

**Objetivo** — Preparar uma cadeia verificável e distinguir falhas de inicialização. A história só recebe aceite Windows completo com a validação real.

**Teste independente** — Instalar e executar um fluxo autorizado nos Windows protegidos qualificados, conferir biblioteca carregada e atualizar perfil conhecido. A matriz final reaparece em T097 após integração de todas as histórias.

### Testes

- [ ] T012 [P] [US1] Escrever testes de ausência, arquitetura incorreta, assinatura rejeitada, versão incompatível e fallback proibido em `electron/tests/native-dependencies.test.cjs` e `backend/src/test/java/io/youfy/foundation/NativeSqliteTest.java`, distinguindo erro comprovado de segurança de causa desconhecida. Dep. fundação.

### Implementação e qualificação

- [ ] T013 [US1] Preparar payload SQLite JNI correspondente ao JAR x64 e inventário completo de executáveis/DLLs carregados ou extraídos em `scripts/build-installer.ps1`, `scripts/package-notices.ps1` e `electron/release-inputs.json`, registrando procedência, hashes upstream/pós-assinatura e versões observadas sem presumir disponibilidade de DLL assinada. Dep. T012.
- [ ] T014 [P] [US1] Registrar a decisão de provedor/certificado, elegibilidade OSS, restrições a binários upstream, custos e aprovação externa em `specs/002-stabilize-desktop-export/research.md`, sem inscrever o projeto, contratar serviço ou alterar sua licença sem autorização. Se o recurso não existir, registrar o bloqueio e manter esta tarefa pendente quanto à obtenção da cobertura necessária. Dep. fundação.
- [ ] T015 [US1] Implementar pré-validação e carga explícita da JNI em `electron/main/bootstrap.ts`, `backend/src/main/java/io/youfy/foundation/NativeSqlite.java` e `backend/src/main/java/io/youfy/foundation/PersistenceConfiguration.java`, provando o módulo carregado e falhando antes do datasource quando não houver biblioteca aprovada, sem fallback não qualificado ou banco substituto. Dep. T013.
- [ ] T016 [US1] Configurar o perfil de release e a integração com a estratégia aprovada em `electron/electron-builder.cjs` e `scripts/build-installer.ps1`, incluindo instalador/desinstalador, executável e dependências afetadas, com credenciais externas e falha explícita se faltar cobertura. Não marcar concluída com pacote de desenvolvimento sem assinatura. Dep. T013, T014, T015. Dependência externa de certificado/serviço e direitos de assinatura.
- [ ] T017 [US1] Diferenciar inicialização, dependência indisponível, bloqueio comprovado e causa indeterminada em `electron/main/bootstrap.ts`, nos componentes de inicialização em `backend/src/main/java/io/youfy/foundation/` e em `frontend/src/app/app.component.ts`, com diagnóstico sanitizado anterior ao banco em logs existentes e orientação documentada para bloqueios anteriores à interface em `specs/002-stabilize-desktop-export/quickstart.md`. Dep. T015.
- [ ] T018 [US1] Executar testes T012, sondas de ferramentas no ambiente reduzido e validação negativa de carga SQLite, registrando resultados em `specs/002-stabilize-desktop-export/quickstart.md` e corrigindo os componentes em `electron/main/` e `backend/src/main/java/io/youfy/foundation/` quando falharem. Dep. T017.
- [ ] T019 [US1] Validar o pacote inicial com cadeia aprovada em Windows limpo com Smart App Control ativo, correlacionando eventos com arquivo/processo e verificando preservação do banco na falha, e registrar evidências sanitizadas em `specs/002-stabilize-desktop-export/quickstart.md`. Manter pendente se o ambiente ou certificado não estiver disponível. Dep. T016, T018. Validação Windows real.

**Checkpoint** — Diagnóstico e carga têm prova automatizada. Confiança Windows permanece bloqueada se T014/T016/T019 não puderem ser concluídas. Esse bloqueio não permite declarar CS-013-001 aprovado nem impede histórias funcionais independentes.

## Fase 4 — US2 — Diagnóstico e recuperação de falhas (P1)

**Objetivo** — Preservar causa e contexto desde inspeção até publicação, com mensagens e diagnósticos persistentes.

**Teste independente** — Induzir cada categoria exigida e conferir classificação, sanitização, persistência após reinício e recuperação sem duplicação.

### Testes

- [ ] T020 [P] [US2] Escrever matriz de resultados de processo, proxy, extração e conversão em `backend/src/test/java/io/youfy/importing/ImportDiagnosticsTest.java`, `backend/src/test/java/io/youfy/foundation/ProcessDiagnosticsTest.java` e `backend/src/test/java/io/youfy/queue/QueueDiagnosticsTest.java`, usando executáveis controlados e causas encadeadas. Dep. fundação.
- [ ] T021 [P] [US2] Escrever testes de redação, truncamento, expiração e consulta em `backend/src/test/java/io/youfy/foundation/DiagnosticStoreTest.java`, cobrindo credenciais, URLs assinadas, caminhos, indisponibilidade do banco e preservação do código final após rotação. Dep. fundação.

### Implementação

- [ ] T022 [US2] Implementar falha tipada e contexto por operação em `backend/src/main/java/io/youfy/foundation/OperationFailure.java` e `ProcessRunner.java`, preservando cause/suppressed, outcome/código de saída e motivos USER/SHUTDOWN/RESOURCE_LIMIT sem alterar contenção, ambiente ou limites. Capturar por execução installationId, toolVersion, digest e geração da aquisição imutável quando disponíveis, mantendo-os até a persistência do diagnóstico sem reler a seleção atual. Dep. T020, T021.
- [ ] T023 [US2] Propagar evidências locais do proxy e falhas específicas do extrator em `backend/src/main/java/io/youfy/importing/RestrictedProxy.java` e `YtDlpImportSource.java`, com classificadores testados por versão, sem transformar erro de processo em lote vazio indisponível e sem reduzir restrições de origem ou habilitar componentes remotos. Dep. T022.
- [ ] T024 [US2] Criar operationId e itemId antes da inspeção e preservar erro/correlação no polling em `backend/src/main/java/io/youfy/importing/ImportSessions.java` e `ImportController.java`, mantendo itens válidos, limites e isolamento de falhas. Dep. T023.
- [ ] T025 [US2] Implementar persistência e sanitização em `backend/src/main/java/io/youfy/foundation/DiagnosticStore.java`, aplicando o schema canônico `data-model.md — operation_diagnostic` implementado em T005 e a retenção de `research.md — R04`, com índices de consulta, resumo limitado, rotação e referências que possam expirar sem quebrar tarefa/lote. Dep. T024.
- [ ] T026 [US2] Preservar categorias e diagnóstico em `backend/src/main/java/io/youfy/queue/ConversionQueue.java`, `QueueRepository.java`, `QueueWork.java` e `backend/src/main/java/io/youfy/conversion/Mp3Encoder.java`, conforme `data-model.md` para `conversion_attempt.status` e `conversion_attempt.retry_of`, mantendo cadeia e regras de nova tentativa e deixando códigos genéricos apenas para causas não determinadas. Dep. T025.
- [ ] T027 [US2] Expor GET de diagnóstico sanitizado e mensagens de ação em `backend/src/main/java/io/youfy/foundation/DiagnosticController.java`, `frontend/src/app/import/import-page.ts` e `frontend/src/app/queue/queue-page.ts`, respeitando o catálogo de códigos e a autorização local existente. Dep. T026.
- [ ] T028 [US2] Executar os testes T020/T021 e integração de polling/fila em `backend/src/test/java/io/youfy/importing/ImportHttpTest.java`, `backend/src/test/java/io/youfy/queue/QueueIntegrationTest.java` e testes das páginas em `frontend/src/app/`, conferindo diagnóstico após reinício e ausência de regressão de novas tentativas. Dep. T027.
- [ ] T029 [US2] Reproduzir as falhas relatadas com amostra autorizada e pacote real restrito, comparar versão/fatos de proxy/ferramenta e registrar causas confirmadas ou hipóteses ainda abertas em `specs/002-stabilize-desktop-export/research.md`. Ajustar somente adaptadores comprovadamente afetados em `backend/src/main/java/io/youfy/importing/`, sem alegar solução por mera atualização. Dep. T028. Se não houver amostra reproduzível ou ambiente, registrar o impedimento sem marcar investigação como resolvida.

**Checkpoint** — RF-013-005–008 e CS-013-002 verificáveis com cenários controlados. Evidência de origem real fica distinguida das simulações e não enfraquece política de segurança.

## Fase 5 — US5 — Publicação individual automática e recuperável (P1)

**Objetivo** — Publicar um único MP3 definitivo por tentativa e repetir somente a exportação quando houver falha de destino.

**Teste independente** — Converter três faixas controladas, falhar uma conversão e uma publicação, corrigir o destino e comprovar que áudios concluídos não foram reconvertidos.

### Testes

- [ ] T030 [P] [US5] Escrever testes de transferência de ownership, queda durante PREPARING, reserva de publicação, colisão e repetição sem conversão em `backend/src/test/java/io/youfy/storage/RetainedAudioTest.java` e `IndividualExportTest.java`. Cobrir também áudio retido perdido ou adulterado após COMPLETED e confirmação de reconversão sem alterar a tentativa histórica. Dep. fundação e T026.

### Implementação

- [ ] T031 [US5] Implementar modelos/repositórios de lote, participante, áudio retido e submissão em `backend/src/main/java/io/youfy/storage/ExportBatch.java`, `ExportBatchRepository.java` e `RetainedAudioRepository.java`, aplicando as definições `data-model.md — export_batch`, `export_member`, `retained_audio` e `export_submission`, com atualizações versionadas e referências circulares preenchidas sem desativar FKs. Dep. T030.
- [ ] T032 [US5] Estender `backend/src/main/java/io/youfy/storage/StorageBudget.java` para transferir/reduzir leases, restaurar bytes persistidos e reservar para processos ativos antes de despachar, mantendo a previsão futura de ZIP sem lease exclusivo durante conversões, mantendo limites agregados, margem por volume e sinalização de pressão sem worker bloqueado. Dep. T031.
- [ ] T033 [US5] Transferir o MP3 validado para retenção durável antes de Output.close em `backend/src/main/java/io/youfy/conversion/IndividualConversion.java`, `backend/src/main/java/io/youfy/queue/QueueWork.java` e `backend/src/main/java/io/youfy/storage/RetainedAudio.java`, persistindo intenção de origem/destino e protegendo as permissões desde a criação. Dep. T032.
- [ ] T034 [US5] Reordenar startup/reaper em `backend/src/main/java/io/youfy/queue/ConversionQueue.java` e `backend/src/main/java/io/youfy/storage/Publications.java`, reconciliando transferências/publicações, verificando integridade/ACL e restaurando orçamento antes de limpar órfãos próprios e despachar. Dep. T033.
- [ ] T035 [US5] Adaptar reserva/confirmação individual em `backend/src/main/java/io/youfy/storage/Publications.java` e `PublicationStore.java` para tarefa nova COMPLETED com áudio retido e intenção aprovada, preservando a condição legada e o ponto de decisão entre cancelamento e publicação, conforme `data-model.md` para `audio_result.task_id` e `conversion_attempt.file_id`, sem associar ZIP ao identificador de MP3. Dep. T034.
- [ ] T036 [US5] Implementar admissão individual e replay durável em `backend/src/main/java/io/youfy/queue/QueueController.java`, `ConversionQueue.java` e `backend/src/main/java/io/youfy/storage/ExportSubmissionRepository.java`, com configuração aprovada, aceitação parcial existente, lote somente de tarefas novas aceitas e replay sem revalidar concessão expirada de submissão já confirmada. Persistir response_payload com status/corpo originais e versão do formato, verificar o teto canônico antes do commit e testar resposta de replay mesmo após mudança de estado das tarefas. Dep. T035.
- [ ] T037 [US5] Integrar configuração de exportação individual à prévia e ao envio em `backend/src/main/java/io/youfy/conversion/ConversionPreviewController.java`, `frontend/src/app/conversion/conversion-form.ts` e `conversion-preview.ts`, preservando nome/organização e o contrato legado quando export estiver ausente. Dep. T036.
- [ ] T038 [US5] Implementar coordenação e comandos individuais de retry/destination/cancel em `backend/src/main/java/io/youfy/storage/ExportCoordinator.java` e `ExportBatchController.java` e `backend/src/main/java/io/youfy/queue/ConversionQueue.java`, sem I/O longo em transação, mantendo o áudio retido em falha e não repetindo conversão enquanto houver áudio íntegro. Implementar agregação individual e finished_at conforme `data-model.md — export_batch.state` e `export_batch.finished_at`. Admitir retry explícito de COMPLETED com áudio necessário comprovadamente MISSING, sem sucessor ou publicação comprometida, preservando a tentativa original e substituindo somente o participante do lote aberto. Dep. T037.
- [ ] T039 [US5] Estender snapshot, projeção Task e eventos de lote em `backend/src/main/java/io/youfy/queue/QueueRepository.java`, `ConversionQueue.java`, `QueueEvents.java` e nos contratos de store em `frontend/src/app/queue/`, com sequência única, versões por entidade e ressincronização coerente. Dep. T038.
- [ ] T040 [US5] Executar T030 e integração de admissão/replay após reinício, falha de exportação, cancelamento concorrente e lease transferido em `backend/src/test/java/io/youfy/storage/IndividualExportTest.java` e `backend/src/test/java/io/youfy/queue/QueuePublicationTest.java`. Verificar nova tentativa explícita de COMPLETED com áudio MISSING, rejeição com áudio íntegro/publicação comprometida, pedidos concorrentes e fechamento individual em COMPLETED, PARTIALLY_COMPLETED ou CANCELLED terminal. Dep. T039.
- [ ] T041 [US5] Validar o fluxo individual completo no Angular/Electron e ajustar feedback de conversão/exportação em `frontend/src/app/queue/queue-page.ts`, `queue-page.html` e `electron/tests/storage-desktop.cjs`, sem gerar cópia adicional do MP3. Apresentar confirmação explícita de reconversão de áudio necessário perdido e distinguir cancelamento terminal do lote de exportação cancelada recuperável. Dep. T040.

**Checkpoint funcional** — Primeiro MVP de exportação da v0.1.3. Três tarefas independentes, publicação automática, colisão segura, reinício e repetição sem conversão. Esse MVP não equivale à liberação Windows qualificada.

## Fase 6 — US6 — ZIP automático e recuperação (P1)

**Objetivo** — Exportar lote integral ou parcial aprovado, recuperável após falha e reinício, respeitando limites e decisões do clarify.

**Teste independente** — Lote controlado integral/parcial, falha de destino, cancelamento, excesso de tamanho e queda antes/depois da publicação, sem MP3 definitivo adicional.

### Testes

- [ ] T042 [P] [US6] Escrever testes do gerador compartilhado, nomes internos, limites e concorrência em `backend/src/test/java/io/youfy/storage/AutomaticZipTest.java`, incluindo competição com /exports/zip manual. Dep. T040.
- [ ] T043 [P] [US6] Escrever testes de estados, parcialidade, cancelamento/reserva e crash em `backend/src/test/java/io/youfy/storage/ExportRecoveryTest.java`, cobrindo participantes incluídos/excluídos e retomada sem duplicação. Cobrir conjunto parcial obrigatório de todas as faixas disponíveis, áudio COMPLETED perdido em lote aberto/fechado e recuperação concorrente. Dep. T040.

### Implementação

- [ ] T044 [US6] Extrair o gerador seguro e o único limitador global para `backend/src/main/java/io/youfy/storage/ZipExporter.java`, adaptando `ExportController.java` para reutilizá-los sem alterar o download manual, com seleção validada e ZIP automático construído diretamente em staging privado no volume final. Dep. T042, T043.
- [ ] T045 [US6] Implementar os estados de lote/participante no coordenador em `backend/src/main/java/io/youfy/storage/ExportCoordinator.java` e `ExportBatchRepository.java`, aguardando conversões, isolando falhas e congelando a seleção parcial explícita sem gerar ZIP vazio. Dep. T044.
- [ ] T046 [US6] Implementar intenção/reserva/resultado ZIP em `backend/src/main/java/io/youfy/storage/ExportPublicationRepository.java` e `ExportCoordinator.java`, conforme `data-model.md — export_publication` e `export_result`, com CAS, identidade/digest, resultado único e reconciliação do link final antes de retentar ou limpar. Dep. T045.
- [ ] T047 [US6] Integrar previsão de capacidade sem lease exclusivo durante conversões, reserva de geração somente no READY, prioridade de exportações prontas e WAITING_RESOURCES em `backend/src/main/java/io/youfy/storage/StorageBudget.java`, `ExportCoordinator.java` e `backend/src/main/java/io/youfy/queue/ConversionQueue.java`, sem exceder orçamento nem reordenar arbitrariamente o processamento das conversões. Dep. T046.
- [ ] T048 [US6] Implementar admissão ZIP atômica, validação antecipada e rotas de consulta/partial/retry/destination/cancel em `backend/src/main/java/io/youfy/queue/QueueController.java`, `ConversionQueue.java`, `backend/src/main/java/io/youfy/conversion/ConversionPreviewController.java` e `backend/src/main/java/io/youfy/storage/ExportBatchController.java`, com versão esperada e erros do contrato. Na aprovação parcial, exigir exatamente todas as faixas disponíveis e íntegras e devolver PARTIAL_SELECTION_MISMATCH em omissão ou mudança concorrente que exija revisão. Dep. T047.
- [ ] T049 [US6] Adicionar seleção antecipada de modo, pasta e nome ZIP em `frontend/src/app/conversion/conversion-preview.ts`, `conversion-preview.html` e `conversion-form.ts`, preservando o modo individual inicial, avisos de estimativa e limites conhecidos antes de enviar. Dep. T048.
- [ ] T050 [US6] Apresentar estado de lote, inclusões/exclusões, autorização pendente e ações contextuais de recuperação em `frontend/src/app/queue/queue-page.ts`, `queue-page.html` e serviços existentes de `frontend/src/app/storage/`, mantendo a identidade visual e a assinatura SSE global. Dep. T049.
- [ ] T051 [US6] Implementar recuperação ZIP_SIZE_LIMIT para individuais em `backend/src/main/java/io/youfy/storage/ExportCoordinator.java`, `ExportBatchController.java` e `frontend/src/app/queue/queue-page.ts`, exigindo destino aprovado, registrando requested/effective mode e reutilizando áudios sem reconversão. Dep. T050.
- [ ] T052 [US6] Fechar lote parcial após publicação e impedir retry no lote fechado em `backend/src/main/java/io/youfy/storage/ExportCoordinator.java` e `backend/src/main/java/io/youfy/queue/ConversionQueue.java`, conservando exported_attempt_id/decisões e liberando apenas temporários dispensáveis. Incluir todas as faixas disponíveis e íntegras apresentadas na confirmação, excluindo somente falhas, cancelamentos ou áudios inutilizáveis. Dep. T051.
- [ ] T053 [US6] Implementar originalTaskId exclusivo a importItemId na prévia e no envio em `backend/src/main/java/io/youfy/conversion/ConversionPreviewController.java`, `backend/src/main/java/io/youfy/queue/QueueController.java`, `ConversionQueue.java` e `frontend/src/app/conversion/conversion-preview.ts`, criando novo envio de excluídas após lote fechado, com nova escolha de modo, retry_of e correlação de erros correta. Admitir também COMPLETED excluída com áudio necessário comprovadamente perdido/inválido, exigindo confirmReconversion na prévia/envio e revalidando ausência de áudio íntegro, sucessor ou publicação comprometida. Dep. T052.
- [ ] T054 [US6] Executar T042/T043 e testes de admissão ZIP/replay, estados concorrentes e pressão após reinício em `backend/src/test/java/io/youfy/storage/AutomaticZipTest.java`, `ExportRecoveryTest.java` e `backend/src/test/java/io/youfy/queue/QueueIntegrationTest.java`, verificando que uma falha não impede outros lotes. Demonstrar progresso sem reserva circular com 1.400 MiB retidos, entrada restante de 1.024 MiB, nova saída de 400 MiB e ZIP aproximado de 1.800 MiB, respeitando orçamento e margens. Dep. T053.
- [ ] T055 [US6] Validar ZIP ponta a ponta no Electron com origem controlada, recuperação de destino, parcialidade e excesso de tamanho em `electron/tests/storage-desktop.cjs` e testes de interface em `frontend/src/app/conversion/` e `frontend/src/app/queue/`, registrando o resultado em `specs/002-stabilize-desktop-export/quickstart.md`. Dep. T054.

**Checkpoint funcional** — ZIP automático integral e parcial, limites, cancelamento, recuperação e novo envio após parcial têm evidência. Resultado ZIP nunca é representado como audio_result de MP3.

## Fase 7 — US8 — Compatibilidade e recuperação de resultados anteriores (P1)

**Objetivo** — Atualizar perfil v0.1.2 preservando dados e permitir recuperação pelo histórico.

**Teste independente** — Atualizar a fixture v0.1.2, recuperar MP3 existente e informar arquivo ausente, sem lote retroativo, exportação automática antiga ou perda de preferências.

### Testes

- [ ] T056 [P] [US8] Escrever regressão de perfil v0.1.2 e projeções antigas em `backend/src/test/java/io/youfy/history/LegacyRecoveryTest.java`, conferindo ausência de vínculos novos para tarefas legadas e dados preservados. Dep. fundação e T054.

### Implementação

- [ ] T057 [US8] Ampliar histórico e streaming de ZIP definitivo em `backend/src/main/java/io/youfy/history/HistoryRepository.java`, `HistoryController.java` e `backend/src/main/java/io/youfy/storage/ExportResultController.java`, mantendo campos de MP3 legados, participação no ZIP e validação de disponibilidade/identidade. Dep. T056.
- [ ] T058 [US8] Acrescentar a variante exclusiva exportResultId ao saveExport em `electron/main/storage.ts`, `electron/main/index.ts` e `electron/preload/index.ts`, mantendo fileId/fileIds antigos e a publicação segura sem sobrescrita. Cobrir validação de variantes em `electron/tests/storage.test.cjs`. Dep. T057.
- [ ] T059 [US8] Distinguir LEGACY_MANUAL na projeção de `backend/src/main/java/io/youfy/queue/QueueRepository.java` e preservar nova tentativa manual legada em `ConversionQueue.java`, sem criar intenção ou disparar exportação automática ao migrar, abrir histórico ou repetir uma tarefa antiga. Dep. T058.
- [ ] T060 [US8] Integrar recuperação manual antiga e resultado ZIP em `frontend/src/app/history/history-page.ts`, `history-page.html` e respectivos contratos de cliente, informando arquivo ausente sem excluir registro e sem reintroduzir controles tradicionais na fila. Dep. T059.
- [ ] T061 [US8] Documentar e integrar backup consistente anterior às migrations e falha de atualização em `electron/main/bootstrap.ts`, nos componentes de startup em `backend/src/main/java/io/youfy/foundation/` e em `specs/002-stabilize-desktop-export/quickstart.md`, incluindo banco/sidecars, erro controlado e restauração explícita para rebaixamento, sem banco alternativo silencioso. Dep. T060.
- [ ] T062 [US8] Executar T056, testes do histórico/IPC e atualização de perfil isolado por `scripts/test-installer.ps1` e `electron/tests/installed-smoke.cjs`, ajustando o cenário para verificar dados v0.1.2, resultados ZIP e ausência de retroatividade. Registrar evidência em `specs/002-stabilize-desktop-export/quickstart.md`. Dep. T061. A instalação em ambiente protegido depende adicionalmente de T016/T019.

**Checkpoint** — Migração e recuperação antiga preservam 100% da amostra. Falha de migration não libera a interface como pronta. Regressão de instalação Windows permanece vinculada à cadeia confiável.

## Fase 8 — US3 — Recortes opcionais independentes (P2)

**Objetivo** — Aceitar cada limite de recorte separadamente preservando o CHECK e a leitura antigos.

**Teste independente** — Converter uma fonte conhecida nas quatro combinações e rejeitar todos os intervalos inválidos sem reescrever V2.

### Testes

- [ ] T063 [P] [US3] Escrever matriz de limites em `backend/src/test/java/io/youfy/conversion/ConversionOptionsTest.java` e `frontend/src/app/conversion/conversion-form.spec.ts`, incluindo zero, ausência, null, overflow, negativos, milissegundos, duração desconhecida e configuração legada. Dep. fundação.

### Implementação

- [ ] T064 [US3] Normalizar entrada e persistir intenção em `backend/src/main/java/io/youfy/conversion/ConversionOptions.java`, `ConversionPreviewController.java` e `backend/src/main/java/io/youfy/queue/QueueRepository.java`, conforme `data-model.md` para `conversion_attempt.start_ms`, `conversion_attempt.end_ms` e `conversion_attempt.configuration`, mantendo schemaVersion=2 no JSON e fallback de leitura legado, sem modificar V2. Dep. T063. Serializar alterações com T036/T048 quando executadas em outra trilha.
- [ ] T065 [US3] Alinhar argumentos e verificação de recorte em `backend/src/main/java/io/youfy/conversion/Mp3Encoder.java` e `IndividualConversion.java`, calculando -ss e -t pelo par efetivo sem perder a distinção de intenção e testando em `backend/src/test/java/io/youfy/conversion/Mp3EncoderTest.java`. Dep. T064.
- [ ] T066 [US3] Atualizar campos independentes e instruções em `frontend/src/app/conversion/conversion-form.ts`, `conversion-preview.ts` e `conversion-preview.html`, omitindo limites ausentes e preservando zero informado, com mensagens por campo. Dep. T065. Serializar com T049/T053 em trilha paralela.
- [ ] T067 [US3] Executar T063 e conversões de áudio local controlado em `backend/src/test/java/io/youfy/conversion/Mp3EncoderTest.java`, além dos testes Angular em `frontend/src/app/conversion/`, verificando diferença de duração dentro de 0,5 segundo e persistência/retry de cada combinação. Dep. T066.

**Checkpoint** — Quatro combinações funcionam no fluxo normal, na fila persistida e na nova tentativa, sem alteração das migrations antigas.

## Fase 9 — US4 — Confirmação coletiva de qualidade (P2)

**Objetivo** — Reduzir ações repetitivas sem alterar qualidade ou perder confirmação individual.

**Teste independente** — Três avisos, marcar todos, desmarcar um, observar parcial, alterar um aviso e manter as confirmações independentes válidas.

### Testes

- [ ] T068 [P] [US4] Escrever testes de fingerprint e seleção coletiva em `frontend/src/app/conversion/conversion-preview.spec.ts`, cobrindo entrada nova, dados da fonte alterados, aviso alterado, faixa desmarcada e mudança de destino/metadados sem efeito sobre o aviso. Dep. fundação.

### Implementação

- [ ] T069 [US4] Separar assinatura global de prévia e confirmação por fingerprint em `frontend/src/app/conversion/conversion-preview.ts`, mantendo o booleano qualityWarningAcknowledged por item no envio e impedindo uso de prévia desatualizada. Dep. T068, T066.
- [ ] T070 [US4] Implementar card, controle coletivo e estado indeterminado em `frontend/src/app/conversion/conversion-preview.html` e `conversion-preview.ts`, limitados às faixas selecionadas/elegíveis com avisos e preservando os controles individuais e a qualidade configurada. Dep. T069.
- [ ] T071 [US4] Executar T068 e regressão de envio por item em `frontend/src/app/conversion/conversion-form.spec.ts` e `conversion-preview.spec.ts`, validando os três estados coletivos, invalidação seletiva e ausência de novo campo coletivo no backend. Dep. T070.

**Checkpoint** — RF-013-010/011 e CS-013-004 atendidos usando o contrato individual existente.

## Fase 10 — US7 — Fila, ordenação visual e limpeza (P2)

**Objetivo** — Acompanhar estados separados e limpar a apresentação sem perder dados ou recursos ainda necessários.

**Teste independente** — Misturar tarefas ativas, encerradas e recuperáveis, limpar com e sem perdas confirmadas, reiniciar e conferir histórico e arquivos.

### Testes

- [ ] T072 [P] [US7] Escrever testes de preview/token, mudança de versão, lote ativo, expiração e limpeza após reinício em `backend/src/test/java/io/youfy/queue/QueueVisibilityTest.java` e testes de apresentação em `frontend/src/app/queue/queue-page.spec.ts`, verificando agendamento inalterado. Cobrir lote individual fechado com combinação de exportadas/canceladas, todas as conversões canceladas e lote ainda aberto por falha ou exportação cancelada recuperável. Dep. T055, T062.

### Implementação

- [ ] T073 [US7] Aplicar queue_hidden_at somente ao snapshot em `backend/src/main/java/io/youfy/queue/QueueRepository.java`, preservando claim e history_visible, conforme `data-model.md — conversion_attempt.queue_hidden_at`, `conversion_attempt.history_visible` e o ciclo de visibilidade definido. Dep. T072.
- [ ] T074 [US7] Implementar prévia e descarte versionado em `backend/src/main/java/io/youfy/queue/QueueVisibility.java`, `ConversionQueue.java` e `backend/src/main/java/io/youfy/storage/RetainedAudio.java`, com token de cinco minutos, uma prévia por sessão, conjunto fixo e proteção referencial de lotes/arquivos ativos. Dep. T073.
- [ ] T075 [US7] Expor /tasks/clear-preview e /tasks/clear em `backend/src/main/java/io/youfy/queue/QueueController.java` e validar os corpos/erros em `backend/src/test/java/io/youfy/foundation/V013ContractTest.java`, com replay do mesmo conjunto e conflito sem limpeza parcial se a decisão estiver desatualizada. Dep. T074.
- [ ] T076 [US7] Ordenar a apresentação por createdAt/id decrescente, remover salvar/ZIP tradicionais da fila e integrar Limpar lista e confirmação das perdas em `frontend/src/app/queue/queue-page.ts` e `queue-page.html`, mantendo tarefas concluídas visíveis até limpeza e ações contextuais de exportação/recuperação. Dep. T075.
- [ ] T077 [US7] Publicar queue.cleared e ressincronizar visibilidade/lotes em `backend/src/main/java/io/youfy/queue/QueueEvents.java`, `ConversionQueue.java` e no store SSE em `frontend/src/app/queue/`, com sequência única, versões e recuperação por snapshot em perda de evento. Dep. T076.
- [ ] T078 [US7] Executar T072 e cenários concorrentes de limpeza/retentativa/publicação em `backend/src/test/java/io/youfy/queue/QueueVisibilityTest.java`, `frontend/src/app/queue/queue-page.spec.ts` e `electron/tests/storage-desktop.cjs`, verificando que histórico e arquivos definitivos ficam intactos. Dep. T077.
- [ ] T079 [US7] Validar manualmente a fila com tarefas de idades e estados diferentes e registrar resultado em `specs/002-stabilize-desktop-export/quickstart.md`, conferindo persistência de limpeza, confirmação cancelada e navegação durante processamento. Dep. T078.

**Checkpoint** — Lista recente, estados de conversão/exportação separados, limpeza persistente e nenhuma exclusão de histórico ou arquivo definitivo.

## Fase 11 — US9 — Atualização independente do yt-dlp (P2)

**Objetivo** — Verificar, atualizar e restaurar o extrator pelas configurações, com autenticidade, confiança Windows e troca recuperável sem afetar outros componentes.

**Teste independente** — Usar versão atual, candidata e anterior controladas para conferir verificação, falhas de confiança, processos em uso, concorrência, cancelamento e queda. A aceitação real em SAC integra o gate final.

### Testes

- [ ] T080 [P] [US9] Escrever testes de catálogo assinado, versão estável, validade/sequência, hashes, arquitetura e compatibilidade em `backend/src/test/java/io/youfy/foundation/ToolUpdateTrustTest.java`, incluindo chave desconhecida, redirecionamento inválido e candidato incompatível sem alteração da ativa. Dep. fundação.
- [ ] T081 [P] [US9] Escrever testes de lease compartilhado, duas solicitações, cancelamento, ativação, rollback e crash em `backend/src/test/java/io/youfy/foundation/ToolUpdateRecoveryTest.java`, cobrindo usuários de inspeção/download, versão anterior inválida e falha da origem que não provoca downgrade. Testar cancelamento entre preparo físico e compromisso, atualização do instalador após preservar a anterior empacotada, ausência de versão ativa e persistência de diagnóstico depois da troca. Dep. fundação.

### Implementação

- [ ] T082 [US9] Implementar `backend/src/main/resources/db/migration/V10__managed_tool_updates.sql` e repositórios em `backend/src/main/java/io/youfy/foundation/ToolInstallationRepository.java`, conforme `data-model.md` para `tool_installation.id`, `tool_installation.version`, `tool_installation.release_id`, `tool_installation.origin`, `tool_installation.storage_location`, `tool_installation.binary_digest`, `tool_installation.relative_path`, `tool_installation.architecture`, `tool_installation.catalog_id`, `tool_installation.trust_receipt`, `tool_installation.compatibility_receipt`, `tool_installation.state`, `tool_installation.verified_at`, `tool_runtime.tool_name`, `tool_runtime.active_installation_id`, `tool_runtime.previous_installation_id`, `tool_runtime.generation`, `tool_runtime.highest_catalog_sequence`, `tool_runtime.checked_at`, `tool_update_operation.id`, `tool_update_operation.kind`, `tool_update_operation.state`, `tool_update_operation.version`, `tool_update_operation.from_installation_id`, `tool_update_operation.target_installation_id`, `tool_update_operation.expected_generation`, `tool_update_operation.created_at`, `tool_update_operation.updated_at`, `tool_update_operation.last_error_code`, `tool_update_operation.diagnostic_id`, com índices de operação única, seleção versionada e compatibilidade de perfil sem atualização configurada. Dep. T080, T081.
- [ ] T083 [US9] Implementar descoberta de versões, catálogo autenticado e verificação de candidato em `backend/src/main/java/io/youfy/foundation/ToolUpdateService.java` e registrar origem fixa, âncora e qualificação upstream em `electron/release-inputs.json` e `specs/002-stabilize-desktop-export/research.md`. Usar verificação estabelecida JCA e política Windows qualificada, sem confiar em chave do download ou alegar que checksum atende SAC. Registrar impedimento se catálogo/certificado/cobertura não estiverem disponíveis, sem publicar ou contratar externamente por esta tarefa. Dep. T082. Dependências externas para a configuração de produção.
- [ ] T084 [US9] Implementar download limitado, staging privado, conferência de integridade/arquitetura/confiança e sondas no ambiente real de execução em `backend/src/main/java/io/youfy/foundation/ToolUpdateService.java`, preservando pacote e ferramentas atuais e usando allowlist própria sem ampliar RestrictedProxy. Dep. T083.
- [ ] T085 [US9] Implementar aquisições imutáveis e gate exclusivo de ativação em `backend/src/main/java/io/youfy/foundation/ToolUsageRegistry.java`, `ToolCatalog.java` e `backend/src/main/java/io/youfy/importing/YtDlpImportSource.java`, `ImportSessions.java` e `backend/src/main/java/io/youfy/queue/ConversionQueue.java`, verificando o gate antes de despachar novos workers, usando autorização interna para sondas pós-troca e mantendo lease até encerrar filhos, aguardando usos atuais sem worker ocupado e impedindo novos usos durante troca, sem cancelar downloads ou FFmpeg em andamento. Propagar ao ProcessRunner e aos diagnósticos a identidade, versão, digest e geração capturados de cada lease. Dep. T084, T023, T024, T039.
- [ ] T086 [US9] Implementar ativação por diretório imutável e ponteiro transacional, testes pós-troca e reconciliação de operação interrompida em `backend/src/main/java/io/youfy/foundation/ToolUpdateService.java` e componentes de bootstrap em `backend/src/main/java/io/youfy/foundation/`, preservando a maior sequência autenticada e bloqueando execução de arquivo parcial/adulterado. Condicionar o mesmo compromisso a WAITING_IDLE, version esperado, ausência de cancelamento confirmado, geração esperada e zero usuários sob gate. Cancelamento usa a mesma serialização e incrementa version. Antes de tornar a empacotada anterior, preservar cópia imutável verificada e registrar sua localização gerenciada sem mudar procedência ou duplicar artefato, conforme `data-model.md — tool_installation.storage_location`. Falha de preservação impede ativação. Dep. T085.
- [ ] T087 [US9] Implementar restauração manual confirmada e rollback automático por falha operacional local comprovada em `backend/src/main/java/io/youfy/foundation/ToolUpdateService.java`, revalidando a anterior, mantendo o histórico e recusando downgrade por erro comum da origem ou confiança revogada. Dep. T086.
- [ ] T088 [US9] Implementar rotas e erros de `contracts/tool-update.md` em `backend/src/main/java/io/youfy/foundation/ToolUpdateController.java`, `LocalApi.java` e integração com `backend/src/main/java/io/youfy/queue/QueueEvents.java`, publicando estados/versões/progresso no SSE existente e diagnósticos TOOL_UPDATE sanitizados, sem alterar GET/PUT /settings. Omitir activeVersion/activeOrigin e fromVersion desconhecidos, expor availability e rollbackAvailable e permitir verificação sem origem conhecida conforme o contrato, com UPDATE condicionado a candidato/geração e ROLLBACK à anterior revalidável. Dep. T087, T027, T039.
- [ ] T089 [US9] Integrar versão ativa, verificação, confirmação, espera, cancelamento e restauração à seção de ferramentas em `frontend/src/app/settings/settings-page.ts`, `settings-page.html` e cliente tipado em `frontend/src/app/settings/tool-update-client.ts`, preservando as preferências e a identidade visual, com recuperação do estado por GET na reconexão. Apresentar indisponibilidade e bloqueio temporário sem versão fictícia, condicionando ações aos fatos do backend e mantendo as demais preferências editáveis. Dep. T088.
- [ ] T090 [US9] Integrar raiz gerenciada e resolução de yt-dlp ativo no bootstrap em `electron/main/bootstrap.ts` e `backend/src/main/java/io/youfy/foundation/ToolCatalog.java`, mantendo resources/media imutável, preferência gerenciada compatível após upgrade, fallback somente qualificado e nenhum IPC genérico de execução/escrita. Preservar a anterior empacotada por referência à cópia verificada em MANAGED_DATA antes da primeira troca e não sobrescrevê-la no upgrade do YouFy. Inicializar runtime com geração 1 mesmo sem extrator utilizável e manter configurações acessíveis quando os componentes fundamentais estiverem disponíveis. Dep. T089, T015.
- [ ] T091 [US9] Executar T080/T081 e testes de rotas, frontend, V10 sobre perfil v0.1.2, limites, sanitização e reinício em `backend/src/test/java/io/youfy/foundation/ToolUpdateRecoveryTest.java`, `frontend/src/app/settings/settings-page.spec.ts` e `electron/tests/tool-update.test.cjs`, demonstrando zero interrupções de usos já iniciados e preservação dos demais binários e dados. Cobrir um único vencedor entre cancelamento e ativação, cópia anterior mantida após substituição do pacote, diagnósticos com versão efetivamente utilizada e ToolStatus/ToolOperation sem origem conhecida. Dep. T090.
- [ ] T092 [US9] Executar ensaio preliminar de atualização e restauração em Windows real com SAC ativo usando `electron/tests/installed-smoke.cjs` e registrar origem, assinaturas, componentes carregados e evidência em `specs/002-stabilize-desktop-export/quickstart.md`. Manter pendente sem candidato/catálogo confiável ou ambiente. Aceite final usa o instalador integrado em T097. Dep. T016, T091. Dependência externa de distribuição qualificada.
- [ ] T093 [US9] Atualizar instruções de operação, política de catálogo/licenças, recuperação e impedimentos em `specs/002-stabilize-desktop-export/quickstart.md`, `research.md` e `contracts/tool-update.md`, distinguindo testes controlados do ensaio Windows e mantendo indisponibilidade de confiança explícita quando aplicável. Dep. T091. Esta revisão não substitui T092/T097.

**Checkpoint** — Atualização/rollback seguros e recuperáveis testados, sem atualizar outras ferramentas. Aceite SAC permanece condicionado a candidato e ambientes qualificados, sem substituir a evidência por testes simulados.

## Fase 12 — Revisão transversal e liberação

**Objetivo** — Consolidar regressão e aceitar a entrega somente com evidência das funcionalidades e da distribuição Windows.

- [ ] T094 Validar novamente o contrato completo em `specs/002-stabilize-desktop-export/contracts/openapi.yaml` contra todas as rotas e DTOs implementados, além de `sse.md`, `ipc.md` e `errors.md`, executando testes de contrato em `backend/src/test/java/io/youfy/foundation/V013ContractTest.java`. Dep. T018, T028, T055, T062, T067, T071, T079, T091, T093.
- [ ] T095 Executar a regressão automatizada completa pelos comandos de `scripts/verify-builds.ps1`, `package.json` e `specs/002-stabilize-desktop-export/quickstart.md`, incluindo migrations, orçamento, shutdown, concorrência e testes frontend/Electron, e corrigir apenas regressões do incremento nos diretórios afetados. Dep. T094.
- [ ] T096 Atualizar coerentemente para 0.1.3 `package.json`, `package-lock.json`, `frontend/package.json`, `electron/package.json`, `backend/pom.xml` e referências de JAR em `electron/main/index.ts` e `scripts/build-installer.ps1`, então gerar instalador pelo perfil de release aprovado, preservando youfy.ico, licenças e recursos existentes e registrando versão efetiva/hash no manifesto. Dep. T016, T095. Se faltar assinatura/cobertura, manter a tarefa pendente e não rotular pacote de desenvolvimento como qualificado.
- [ ] T097 Executar instalação, inicialização, ferramentas, conversão e exportação nos dois Windows limpos com Smart App Control ativo, mais atualização real v0.1.2, usando `scripts/test-installer.ps1`, `electron/tests/installed-smoke.cjs` e a matriz de `specs/002-stabilize-desktop-export/quickstart.md`. Correlacionar política/eventos/biblioteca carregada, sem exceções de segurança ou dados simulados no aceite. Dep. T019, T029, T062, T092, T096. Dependência externa de ambientes e cadeia de confiança.
- [ ] T098 Revisar os dez critérios CS-013 e a constituição, atualizar evidências, instruções e impedimentos em `specs/002-stabilize-desktop-export/quickstart.md`, `research.md`, `plan.md` e neste `tasks.md`, preservando tarefas não verificadas como pendentes e identificando explicitamente qualquer gate Windows não atendido. Dep. T095. A conclusão da revisão não substitui nem autoriza marcar T096/T097 sem prova.

**Checkpoint final** — Aceite integral exige as histórias verificadas, T096/T097 concluídas e todos os CS-013 atendidos. Diagnósticos de fonte ainda não reproduzidos permanecem hipóteses identificadas, sem alegação de correção causal.

## Dependências e ordem de execução

```text
Preparação T001–T003
  → Fundação T004–T011
      → US1 T012–T019 → qualificação externa → T096/T097
      → US2 T020–T029
          → US5 T030–T041 → US6 T042–T055 → US8 T056–T062
      → US3 T063–T067 → US4 T068–T071
      → US6 + US8 → US7 T072–T079
      → fundação + diagnóstico + confiança → US9 T080–T093
  → contratos finais T094 → regressão T095
  → assinatura/versão/pacote T096 → Windows real T097
  → revisão documental T098, com gates pendentes explicitados
```

T098 pode registrar impedimentos após T095, mas aceite final exige T097. T014/T016/T019 são gates externos da US1, sem dependência obrigatória para US2–US8. A fundação e o catálogo T011 permitem testar histórias com fixtures controladas, mantendo a validação real separada.

Não há dependências de tarefas futuras escondidas em fases anteriores. Nas trilhas adiantadas, T064/T066 devem ser serializadas com edições de fila/preview da US5/US6. T069 depende de T066 porque compartilha o formulário final. T072 depende dos fluxos de exportação e legado para que a limpeza conheça todas as referências recuperáveis.

### Exemplos de paralelismo por história

| História | Trabalho paralelo permitido, após dependências |
| --- | --- |
| US1 | T012 e T014 atuam em testes e registro de elegibilidade distintos. T014 pode continuar enquanto US2 avança. |
| US2 | T020 e T021 escrevem testes diferentes. Implementações T022–T027 seguem a ordem porque compartilham diagnóstico e adaptação. |
| US5 | T030 pode ocorrer com T063/T068 após suas dependências, em arquivos diferentes. T031–T039 são sequenciais pela transferência de ownership. |
| US6 | T042 e T043 são independentes entre si. T044–T053 compartilham coordenador e devem ser serializadas. |
| US8 | T056 pode ocorrer com testes de recorte/qualidade em arquivos separados. Não paralelizar T059 com mudanças concorrentes em ConversionQueue. |
| US3 | T063 pode ser escrito durante investigação externa da US1 e testes US2. Serializar T064–T066 com T036/T048/T049/T053. |
| US4 | T068 pode ser escrito junto de T063. T069/T070 aguardam T066 e editam os mesmos componentes, portanto são sequenciais. |
| US7 | T072 pode ocorrer com testes das US3/US4 após T055/T062. T073–T077 compartilham fila e exigem sequência. |
| US9 | T080 e T081 são independentes entre si. T082–T090 seguem sequência por compartilhar repositório, seleção e gate de uso. |

## Estratégia de entrega incremental

1. Preparação/fundação fixam contratos e compatibilidade antes de código novo das histórias.
2. US1 entrega inicialização diagnosticável e o desenho executável da distribuição, mantendo gate externo caso necessário. US2 já melhora diagnóstico no fluxo existente sem exigir ZIP.
3. O primeiro MVP funcional de exportação termina em T041, com individuais automáticos e recuperação sem reconversão. Não declarar esse marco como toda a v0.1.3 nem como pacote qualificado para SAC.
4. US6 acrescenta ZIP integral/parcial e recuperações aprovadas. US8 consolida atualização e acesso a resultados antigos.
5. Recorte e qualidade podem ser antecipados em trilhas independentes, respeitando os conflitos de arquivo indicados. US7 fecha a experiência da fila.
6. US9 acrescenta atualização independente do yt-dlp e sua recuperação, preservando os gates de confiança.
7. Somente após regressão, assinatura disponível e testes Windows reais produzir o aceite completo da versão.

## Rastreabilidade de requisitos e critérios de sucesso

| Requisito | Tarefas principais |
| --- | --- |
| RF-013-001 | T013–T019, T096, T097 |
| RF-013-002 | T017, T018, T022, T027 |
| RF-013-003 | T001, T011, T013, T018, T029, T097 |
| RF-013-004 | T014–T016, T096, T097 |
| RF-013-005 | T020, T022–T024, T026, T028 |
| RF-013-006 | T005, T021, T024–T027 |
| RF-013-007 | T010, T021–T025, T027, T028 |
| RF-013-008 | T026, T028, T036, T053 |
| RF-013-009 | T063–T067 |
| RF-013-010 | T068–T071 |
| RF-013-011 | T068, T069, T071 |
| RF-013-012 | T006–T008, T036, T037, T048, T049, T051 |
| RF-013-013 | T030–T041 |
| RF-013-014 | T044–T050, T054, T055 |
| RF-013-015 | T032, T042, T044, T047–T049, T051, T054 |
| RF-013-016 | T043, T045, T048, T050, T052–T055 |
| RF-013-017 | T033–T035, T038–T041, T046, T051, T054 |
| RF-013-018 | T006–T008, T031–T034, T046–T048, T054 |
| RF-013-019 | T030, T032–T034, T047, T054, T074 |
| RF-013-020 | T035, T038, T040, T046, T048, T051, T054 |
| RF-013-021 | T039, T073, T076–T079 |
| RF-013-022 | T050, T060, T076 |
| RF-013-023 | T009, T072–T079 |
| RF-013-024 | T002, T004, T008, T056–T062, T097 |
| RF-013-025 | T007, T039, T046, T057–T060, T078 |
| RF-013-026 | T080, T083, T088, T089 |
| RF-013-027 | T084–T090 |
| RF-013-028 | T080, T083, T084, T091 |
| RF-013-029 | T083, T084, T090, T092, T097 |
| RF-013-030 | T081, T085, T086, T091 |
| RF-013-031 | T081, T086, T087, T090, T091 |
| RF-013-032 | T088, T089, T091, T093 |
| RF-013-033 | T082, T084, T086, T090, T091 |
| CS-013-001 | T004, T013–T019, T056, T061, T062, T096, T097 |
| CS-013-002 | T020–T029 |
| CS-013-003 | T063–T067 |
| CS-013-004 | T068–T071 |
| CS-013-005 | T040, T041, T054, T055 |
| CS-013-006 | T030, T040, T043, T046, T051–T055 |
| CS-013-007 | T042, T044, T047, T048, T051, T054 |
| CS-013-008 | T072–T079 |
| CS-013-009 | T056–T062, T094–T098 |
| CS-013-010 | T080–T093, T095, T097 |

## Notas de execução

- Citações de campos canônicos ficam nas tarefas de migration T005–T009 e na normalização T064. Os serviços posteriores precisam manter as mesmas restrições, sem inventar aliases ou copiar configurações de outra entidade.
- A representação canônica de replay é `data-model.md — export_submission.response_payload`, implementada em T008/T036. Ela preserva a resposta original e não substitui as consultas do estado atual.
- Manter testes distribuídos e verificar cada checkpoint. Pendência externa não é justificativa para desabilitar testes, políticas, validação de origem ou proteção de arquivos.
- Nenhum comando de implementação é executado por esta lista. Marcar uma tarefa somente após seu resultado e suas evidências existirem.
