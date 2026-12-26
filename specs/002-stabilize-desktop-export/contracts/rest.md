# Contrato REST incremental — v0.1.3

Contrato normativo de projeto, ainda sem implementação. Complementa o [OpenAPI base](../../001-convert-organize-audio/contracts/openapi.yaml), preservando todos os endpoints não citados. Base /api/v1, sessão em X-YouFy-Session e mesma validação de Origin, Host, loopback e privilégios. Nenhuma nova rota permite caminho absoluto ou comando externo no corpo.

## Tipos e convenções

- UUIDs canônicos, instantes UTC, bytes inteiros e milissegundos inteiros não negativos. Corpo de lote continua limitado a 256 KiB. MutationVersion é inteiro positivo.
- Problema usa application/problem+json com status, code e detail sanitizado. Pode acrescentar operationId, diagnosticId e retryability. Não enviar stack trace ou causa bruta.
- Campos opcionais omitidos mantêm significado. startMs/endMs aceitam ausência, sem usar zero como sinônimo de ausente. JSON null em limite é inválido, preservando a distinção entre ausência e número.
- Comandos de lote recebem expectedVersion. Repetição que já atingiu exatamente o resultado solicitado devolve o estado atual sem novo arquivo. Comando incompatível com versão/estado retorna 409 EXPORT_CONFLICT.
- O documento OpenAPI completo será composto e validado na implementação a partir da base e deste delta, antes de controllers novos. Este documento não declara validação estrutural de um OpenAPI v0.1.3 ainda inexistente.

## Configuração, prévia e admissão

### POST /tasks/preview

Ampliar Batch com export opcional. Sem export, manter revisão legada individual. Os campos existentes de cada ConversionItem permanecem, incluindo qualityWarningAcknowledged, metadados, capa, nome e organização.

| Campo de export | Regra |
| --- | --- |
| mode | INDIVIDUAL ou ZIP, obrigatório quando export existir |
| destinationGrantId | Concessão válida de diretório, opcional se preferência autorizada for aplicável |
| fileName | Nome simples .zip, obrigatório para ZIP e proibido para INDIVIDUAL |

Modo INDIVIDUAL reutiliza destinationGrantId por item quando fornecido, senão usa destino de export, senão preferência. ZIP usa o destino do lote e os nomes/organização de cada item como nomes internos, sem exigir destino individual. Evitar enviar concessões por item no modo ZIP.

Cada item aceita startMs e endMs independentes. A prévia inclui campos efetivos effectiveStartMs/effectiveEndMs somente quando houver recorte e duração confiável. Mantém errors e warnings por item. Acrescentar exportValidation com errors, warnings, itemCount, estimatedBytes opcional e estimateExact booleano. Não tratar estimativa como tamanho confirmado. Novo frontend exige prévia válida de toda seleção para envio ZIP.

A alternativa originalTaskId descrita no envio também é aceita na prévia, nas mesmas condições de elegibilidade e revisão. Cada item possui exatamente uma referência de origem, importItemId ou originalTaskId. A resposta ecoa essa referência para associar os erros ao formulário correto.

### POST /tasks

Preservar Idempotency-Key UUID. Aceitar o novo export opcional, além de items. Revalidar tudo no envio.

- Ausência de export mantém a admissão individual legada com aceitação parcial por item. Criar lote INDIVIDUAL somente para as novas tarefas efetivamente aceitas, sem exportar tarefas já existentes.
- INDIVIDUAL explícito mantém aceitação parcial e retorna accepted/rejected existentes. Todos os aceitos pertencem ao mesmo novo exportBatchId, se houver ao menos um.
- ZIP explícito exige admissão atômica da seleção confirmada. Erros ou capacidade insuficiente retornam 422 BATCH_VALIDATION_FAILED com a validação por item e do lote, sem criar tarefas, lote ou vínculos de capa. Isso evita produzir ZIP automático com seleção reduzida por rejeições no envio. O frontend preserva a configuração para correção.
- Resposta 202 mantém accepted/rejected e acrescenta exportBatchId e exportBatchVersion quando houve aceitação. ZIP aceito tem todos os itens em accepted e rejected vazio.
- Persistir chave, fingerprint e response_payload sanitizado/versionado na mesma transação. Repetir a chave/corpo devolve o status e a resposta originais após reinício, mesmo que as tarefas tenham evoluído. Estado atualizado vem das consultas normais. response_payload usa schemaVersion=1 e preserva httpStatus/body com accepted, rejected e dados do lote quando aplicáveis, conforme data-model.md. O teto de 16 MiB UTF-8 é verificado antes do commit. Excesso retorna 413 ADMISSION_RESPONSE_TOO_LARGE sem admissão parcial. Chave reutilizada com outro corpo retorna 409 IDEMPOTENCY_CONFLICT.
- Teto global de 1.000 tarefas ativas continua aplicado. ZIP acima de 100 itens é rejeitado antes de enfileirar. Seleção duplicada no ZIP é erro de validação.

## Consulta e apresentação

### GET /tasks

Snapshot mantém generation, sequence e tasks. Acrescentar exportBatches para os lotes associados às tarefas visíveis. Ler os dois conjuntos no mesmo snapshot de ordenação dos eventos.

Task mantém todos os campos existentes. Acrescenta exportBatchId, exportMemberId, exportState, exportResultId e diagnosticId opcionais, além de legacy booleano. fileId continua identificando exclusivamente MP3 definitivo. Task.version incrementa também quando sua projeção de exportação ou visibilidade muda. Tarefas ocultas pela limpeza ficam fora deste snapshot.

Ordenação da resposta pode permanecer crescente como hoje. O Angular apresenta createdAt decrescente e id decrescente como desempate estável. O claim de processamento permanece crescente e não consulta queue_hidden_at.

### GET /export-batches

Listagem paginada com page ≥ 0 e size entre 1 e 100, padrão 20, ordem createdAt/id decrescente. Inclui lotes recuperáveis e encerrados para recuperação contextual, sem expor caminho interno. GET /export-batches/{id} devolve o lote integral.

ExportBatch contém id, requestedMode, effectiveMode, state, version, createdAt, updatedAt, finishedAt opcional, destinationDisplayPath sanitizado opcional, destinationAuthorizationRequired, fileName opcional, lastErrorCode, diagnosticId, result opcional e members. Counts são derivados.

ExportMember contém id, ordinal, originalTaskId, currentTaskId, exportedTaskId opcional, decision, exportState, version, archiveEntryName opcional e lastErrorCode. Result contém id, kind ZIP, sizeBytes, partial, createdAt e displayName. MP3 usa o fileId da tarefa. A relação entre participantes e resultado permanece consultável após limpeza da fila.

### GET /history

Preservar parâmetros, ordenação, filtros, fileId e campos de MP3. Acrescentar exportBatchId, exportState e exportResult com kind, id, displayName e partial quando aplicáveis. Para ZIP, não preencher campos de MP3 com caminho de ZIP. Legado mantém recuperação manual pelo histórico com endpoints e IPC atuais.

### GET /diagnostics/{id}

Retorna diagnóstico sanitizado do catálogo, limitado a contexto, estágio, código, retryability, ferramenta/versão e evidências resumidas. Detalhe expirado retorna 404 DIAGNOSTIC_EXPIRED quando a referência persistida permitir identificar a expiração. O resultado proprietário mantém seu código e mensagem mesmo após rotação. ImportItem e Task recebem operationId/diagnosticId quando disponíveis. Estado de importação e endpoints de polling permanecem iguais.

## Comandos de exportação

| Endpoint POST | Corpo e efeito | Resposta |
| --- | --- | --- |
| /export-batches/{id}/retry | expectedVersion e memberId opcional. No individual, memberId identifica a publicação com falha. No ZIP, retenta somente a exportação. Exige áudio íntegro e não inicia conversão. | 202 ExportBatch |
| /export-batches/{id}/partial | expectedVersion e includedMemberIds distintos, não vazios. Permitido após todas as tentativas vigentes estarem encerradas, somente com lote ZIP em decisão. A seleção deve corresponder exatamente a todas as faixas disponíveis e íntegras apresentadas na confirmação. Rejeitar omissão de faixa disponível com 409 PARTIAL_SELECTION_MISMATCH e pedir nova revisão se a disponibilidade mudou. Congela inclusões/exclusões e agenda ZIP parcial explicitamente aprovado. | 202 ExportBatch |
| /export-batches/{id}/destination | expectedVersion e destinationGrantId. Renova autorização e revalida o mesmo destino ou outro escolhido, sem mudar nome/modo implicitamente. | 200 ExportBatch |
| /export-batches/{id}/recover-individual | expectedVersion e destinationGrantId. Somente requestedMode ZIP com ZIP_SIZE_LIMIT medido após conversão. Muda effectiveMode para INDIVIDUAL após aprovação explícita, preserva modo original e publica áudios disponíveis sem reconversão. Tarefas restantes usam esse destino aprovado ao concluir. | 202 ExportBatch |
| /export-batches/{id}/cancel | expectedVersion e memberId somente no individual. Cancela publicação ativa ainda não reservada, não cancela conversões implicitamente. READY aguardando worker também admite cancelamento. | 200 ExportBatch |

Para nova escolha de nome após colisão, /destination admite fileName opcional somente no ZIP, sanitizado e confirmado na revisão. O mesmo corpo pode manter o destino aprovado apenas enquanto a autorização ainda for válida. Nova tentativa após mudança exige nova versão. Publicação RESERVED ou já confirmada retorna 409 PUBLICATION_COMMITTED para cancelamento. CANCELLED pode voltar à exportação por /retry explícito. Sem áudio, retornar 409 AUDIO_NOT_AVAILABLE e indicar as faixas afetadas, sem reconverter silenciosamente.

POST /tasks/{id}/retry continua criando tentativa de conversão para FAILED e admite a exceção explícita de tarefa nova COMPLETED cujo áudio retido ainda necessário esteja comprovadamente ausente ou inválido. Nesse caso, exige corpo { confirmReconversion: true }, retained_audio MISSING, ausência de áudio íntegro reutilizável, de sucessor e de publicação RESERVED/CONFIRMED. Revalidar todas as condições com a mesma serialização da exportação. Sem confirmação, retornar 409 RECONVERSION_CONFIRMATION_REQUIRED. Preservar a tentativa histórica original. Em lote aberto, trocar currentTaskId do mesmo participante e conservar retry_of. Lote fechado, inclusive CANCELLED com finishedAt preenchido, retorna 409 NEW_SUBMISSION_REQUIRED. O formulário permite novo envio a partir da tentativa persistida quando a fonte registrada ainda for utilizável.

Para representar esse novo envio, POST /tasks admite por item originalTaskId em alternativa exclusiva a importItemId. Permite referência a tentativa própria FAILED ou CANCELLED de lote fechado e também à tentativa COMPLETED excluída cujo áudio necessário esteja comprovadamente ausente ou inválido. Essa última exige confirmReconversion: true na prévia e no envio. Exigir ausência de áudio íntegro reutilizável, de sucessor e de publicação comprometida para a exceção. Configuração e modo devem ser revistos. A nova tentativa conserva retry_of. Reenvio legado fora desse caso continua pelo endpoint atual e permanece manual, sem lote retroativo. Validar novamente acesso à origem e capa, sem carregar configurações arbitrárias do cliente.

As ações de faixa com conversão cancelada continuam dependentes de novo envio explícito. Retenção removida normalmente após exportação concluída não habilita a exceção de reconversão. O retry de exportação só retoma CANCELLED quando finishedAt estiver ausente. Lotes individuais fecham como COMPLETED, PARTIALLY_COMPLETED ou CANCELLED com finishedAt segundo a agregação canônica de data-model.md. Limites, autorizações e prevenção de duplicatas também se aplicam ao novo envio de recuperação.

Atualizar a validação explícita de corpo e preflight da rota /tasks/{id}/retry para aceitar o JSON opcional de confirmação, preservando a chamada sem corpo usada por tarefas FAILED. Não ampliar limites de corpo ou permissões de outras rotas.

## Limpeza da fila

POST /tasks/clear-preview, corpo vazio, retorna clearToken, expiresAt, tasksEligible, tasksPreserved, recoverableLosses e requiresDiscardConfirmation. Token representa IDs/versões de tarefa e lote, não um filtro aberto. Descrições apresentam faixas, lote e recursos que seriam descartados, sem caminhos internos.

POST /tasks/clear recebe clearToken e discardRecoverable booleano. Sem confirmação necessária, omitir equivale a false. Se houver perdas e false, retornar 409 DISCARD_CONFIRMATION_REQUIRED. Se estado/versão/referências mudaram ou token expirou, retornar 409 CLEAR_PREVIEW_STALE, sem aplicar parte da limpeza. Sucesso retorna hiddenTaskIds e discardedBatchIds, repetível com o mesmo token durante sua validade sem ampliar o conjunto.

Prévia dura cinco minutos e há no máximo uma por sessão. Pendentes, PROCESSING e participantes necessários a lote em execução ou READY ficam preservados. A operação não remove conversion_attempt, history_visible, audio_result, export_result ou arquivos definitivos. Descarte marca somente artefatos recuperáveis explicitamente relacionados, com limpeza física posterior e reconciliável.

## Segurança e compatibilidade do contrato

Atualizar a allowlist explícita de rotas, preflight, cabeçalhos, tamanhos e corpos em LocalApi. Comandos novos permitem apenas POST autenticado da origem local, DTOs conhecidos e concessões registradas pelo Main. Não tornar aceita uma rota genérica ou um cabeçalho wildcard. Importações sem tarefa mantêm correlação própria.

Endpoints de download de MP3 e ZIP manual permanecem para histórico e recuperação antiga. O limite de geração ZIP é compartilhado entre esses endpoints e automação. Não criar endpoint público de leitura de retained_audio. Resultado ZIP já definitivo pode ser recuperado pelo histórico por GET /export-results/{id}/download, application/zip, com as mesmas verificações de identidade e streaming sem sobrescrita do fluxo existente.

Acrescentar protocolVersion=2 ao anúncio e à mensagem privada de bootstrap, preservando apiVersion='1', generation e port atuais e a rota /api/v1. Main e backend recusam mistura incompatível antes de comandos novos. getConnection expõe protocolVersion para o renderer confirmar a versão esperada. Esse protocolo é distinto da versão do aplicativo. A compatibilidade exigida com dados antigos permanece integral.

## Extensão da atualização do yt-dlp

As rotas /tools/yt-dlp e operações relacionadas estão no [contrato de atualização](./tool-update.md). Acrescentar somente essas rotas, métodos e corpos à allowlist/preflight de LocalApi. GET/PUT /settings permanece inalterado. Compor também esse delta no OpenAPI e validar as referências antes dos novos endpoints.
