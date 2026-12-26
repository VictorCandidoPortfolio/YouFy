# Modelo de dados incremental — v0.1.3

Referências em [spec.md](./spec.md), [research.md](./research.md) e [contratos REST](./contracts/rest.md). Nomes abaixo são o desenho para implementação futura.

## Princípios de compatibilidade

- Preservar conversion_attempt, audio_result, pending_publication, native_export_stage, capas, histórico e preferências existentes. Arquivos continuam fora do banco.
- Manter os estados de conversão PENDING, PROCESSING, COMPLETED, FAILED e CANCELLED. Para tarefas novas, COMPLETED significa áudio convertido e validado. A publicação possui estado separado. Em tarefas antigas, COMPLETED mantém seu significado histórico e seu file_id existente.
- Não criar export_batch para tarefas anteriores à migration. A ausência de vínculo indica LEGACY_MANUAL na apresentação, sem exportação retroativa.
- Preservar retry_of e sua unicidade por predecessor. Nova tentativa cria outra conversion_attempt, sem reescrever o resultado anterior.
- A configuração JSON recebe schemaVersion=2, requestedStartMs/requestedEndMs opcionais e demais campos existentes. Campos start_ms/end_ms continuam guardando o par operacional normalizado. Leitura sem schemaVersion utiliza a configuração legada e o par antigo.

## Entidades novas e extensões

### export_batch

| Campo | Tipo lógico e restrição |
| --- | --- |
| id | UUID, chave primária |
| requested_mode | INDIVIDUAL ou ZIP, imutável |
| effective_mode | INDIVIDUAL ou ZIP. Só diverge por recuperação explícita de ZIP_SIZE_LIMIT |
| state | Estado do lote listado abaixo |
| version | Inteiro positivo, incrementado a cada mutação observável |
| created_at, updated_at, finished_at | Instantes UTC, finished_at somente para fechamento |
| destination_root, destination_identity | Snapshot interno do destino validado. Caminho não entra em DTO de renderer |
| authorization_source | PREFERENCE ou SESSION. Identidade de sessão autorizadora é interna |
| authorized_generation | Geração do backend quando autorização for de sessão |
| zip_name | Nome simples sanitizado terminado em .zip, obrigatório no modo solicitado ZIP |
| partial_approved_at | Instante da confirmação explícita, opcional |
| recovery_approved_at | Aprovação de mudança de modo, opcional |
| last_error_code, last_diagnostic_id | Resultado sanitizado referenciado, opcionais |

Destino é escolhido por concessão válida ou preferência persistida revalidada. A concessão efêmera não é persistida como autorização duradoura. Caminho/identidade são revalidados antes de qualquer publicação. Nenhum endpoint aceita caminho absoluto arbitrário do renderer.

### export_member

| Campo | Tipo lógico e restrição |
| --- | --- |
| id, batch_id | UUID primário e referência obrigatória ao lote |
| ordinal | Inteiro não negativo, único no lote |
| original_attempt_id | Referência única à primeira tentativa deste participante |
| current_attempt_id | Referência à tentativa vigente, alterável somente com lote aberto |
| exported_attempt_id | Tentativa efetivamente incluída, fixada na confirmação do resultado |
| decision | UNDECIDED, INCLUDED ou EXCLUDED |
| export_state | WAITING_AUDIO, READY, WAITING_RESOURCES, EXPORTING, AWAITING_DESTINATION, FAILED, CANCELLED, EXPORTED, EXCLUDED ou DISCARDED |
| version | Inteiro positivo |
| archive_entry_name | Caminho relativo único no ZIP, quando aplicável |
| last_error_code, last_diagnostic_id | Opcionais |

Origem, título, qualidade e metadados permanecem na tentativa, evitando cópia de domínio. O snapshot interno de nome e organização já existente continua na configuration. Para ZIP, o destino final vem do lote e a configuração da faixa não exige concessão de MP3 definitivo.

Adicionar conversion_attempt.export_member_id opcional e queue_hidden_at opcional. Dentro da mesma transação, criar tentativas, participantes e seus vínculos antes de confirmar a submissão. As referências circulares são preenchidas em sequência com o vínculo novo inicialmente nulo, sem desabilitar foreign_keys. Índice em export_member_id permite consultar todas as tentativas do participante, inclusive as antigas.

### retained_audio

| Campo | Tipo lógico e restrição |
| --- | --- |
| id, attempt_id | UUID primário, referência única à tentativa |
| state | PREPARING, AVAILABLE, MISSING, RELEASE_PENDING ou RELEASED |
| private_directory, path | Caminhos internos sob diretório gerenciado |
| transfer_source_path, transfer_source_identity | Origem interna e identidade para reconciliar a transferência PREPARING, removidas após confirmação de AVAILABLE |
| directory_identity, file_identity | Identidades verificadas do Windows |
| size_bytes, content_digest | Tamanho positivo e digest do áudio validado quando AVAILABLE |
| created_at, verified_at | Instantes UTC |

Uma tentativa só chega a COMPLETED no fluxo novo após áudio AVAILABLE estar confirmado. PREPARING registra a transferência antes de mover/adotar o arquivo. Tornar a transferência recuperável com origem e destino do staging na intenção de transferência, sem considerar um arquivo incompleto como AVAILABLE. Ao reiniciar, reconciliar ambos os lados pela identidade e digest.

O arquivo fonte, a capa copiada e saídas parciais não recebem retenção de áudio concluído. Artefatos disponíveis são protegidos contra limpeza enquanto participante aberto ou publicação os referencia. Marcar RELEASE_PENDING em transação e remover fora dela, com verificação de identidade. Falha de limpeza permanece reconciliável e contabilizada.

### export_result

Resultado ZIP definitivo, separado de audio_result.

| Campo | Tipo lógico e restrição |
| --- | --- |
| id, batch_id | UUID primário, batch_id único |
| final_path, file_identity | Localização e identidade do ZIP publicado |
| size_bytes, content_digest | Tamanho positivo até 2 GiB e digest |
| created_at, partial | Instante e indicador de resultado parcial |

Não armazenar ZIP como audio_result nem preencher file_id da tentativa com identificador de ZIP. Participantes e exported_attempt_id congelados no fechamento permitem identificar inclusões/exclusões. Individual continua associado a audio_result.task_id único. O DTO do histórico amplia-se com exportKind/exportResultId/exportState sem retirar os campos legados de MP3.

### export_publication

Intenção durável do ZIP. Publicação individual continua usando pending_publication com regra de reserva estendida ao novo ciclo.

| Campo | Tipo lógico e restrição |
| --- | --- |
| id, batch_id | UUID primário e referência única ao lote |
| phase | PREPARING, RESERVED ou CONFIRMED |
| staging_directory, staging_identity, candidate_identity | Staging privado no volume final |
| destination_root, destination_identity, final_path | Snapshot validado |
| size_bytes, content_digest | Obrigatórios ao entrar em RESERVED |
| selection_fingerprint | Identifica participantes, versões e tentativas congelados |
| created_at, confirmed_at | Instantes UTC |

Um ZIP é construído em staging privado no destino, fechado e sincronizado antes de RESERVED. Reutilizar primitivas de StoragePaths/Publications para publicar sem substituição e reconciliar. Uma publicação confirmada tem um único export_result. Tentativas falhas de exportação ficam nos diagnósticos, sem duplicar o resultado final.

### operation_diagnostic

| Campo | Tipo lógico e restrição |
| --- | --- |
| id, operation_id | UUID primário e correlação obrigatória |
| import_item_id, task_id, batch_id | Opcionais conforme a etapa. import_item_id é correlação, pois importações atuais são efêmeras |
| stage, code, retryability | Enumerações do [catálogo de erros](./contracts/errors.md) |
| tool, tool_version, exit_code, outcome, truncated | Opcionais ou explícitos conforme evidência disponível |
| tool_installation_id, tool_digest, tool_generation | Identidade lógica da instalação, SHA-256 e geração capturados da execução quando houver seleção gerenciada, opcionais em etapas sem ferramenta ou versão conhecida |
| occurred_at, safe_summary | Instante UTC e texto sanitizado até 4 KiB |

Não persistir Throwable, credenciais, IPs desnecessários, argumentos de processo, URL assinada ou stderr bruto. Expiração de detalhes não pode quebrar a leitura de tarefa/lote. Preferir referência lógica ao diagnóstico, sem FK obrigatória que impeça rotação. Guardar o código final no proprietário. Sanitização precede qualquer escrita de diagnóstico, inclusive em log de falha do próprio banco.

### export_submission

| Campo | Tipo lógico e restrição |
| --- | --- |
| idempotency_key | UUID primário |
| fingerprint | Fingerprint canônico do corpo aprovado |
| batch_id | Referência ao lote criado, opcional quando nenhum item foi aceito |
| response_payload | JSON sanitizado e obrigatório, até 16 MiB codificados em UTF-8, com schemaVersion=1, httpStatus e body da resposta original |
| created_at | Instante UTC |

response_payload preserva accepted com os objetos Task retornados na admissão, rejected com a referência exclusiva importItemId ou originalTaskId e listas de erros/avisos, além de exportBatchId/exportBatchVersion quando houver lote. Não contém credenciais, concessões ou caminhos internos. O fingerprint não armazena o corpo sensível em texto. Validar o tamanho antes de confirmar a transação ou despachar tarefas. Excesso retorna 413 ADMISSION_RESPONSE_TOO_LARGE e reverte a admissão inteira, sem tarefas órfãs. O teto foi definido para acomodar a resposta de até 1.000 tarefas admitidas e deve ser demonstrado com os maiores títulos e códigos válidos do contrato.

Repetir mesma chave/corpo devolve o status e a resposta originais, mesmo após reinício ou evolução das tarefas. Estado atual vem das consultas normais. Corpo diferente retorna conflito. Não revalidar concessão expirada antes de devolver um replay confirmado. Idempotência de comandos de exportação usa a versão e o estado persistidos do proprietário, sem criar outro lote no replay.

## Índices e restrições

- export_batch(state, created_at, id) para coordenação e listagem.
- export_member(batch_id, ordinal) único e índice em current_attempt_id.
- retained_audio(attempt_id) único e índice em state.
- export_result(batch_id) e export_publication(batch_id) únicos.
- conversion_attempt(export_member_id), conversion_attempt(queue_hidden_at, created_at, id). Manter índices de agendamento existentes.
- operation_diagnostic(operation_id, occurred_at), (task_id, occurred_at), (batch_id, occurred_at) e occurred_at para retenção.
- Restrições de modo, estados, valores positivos e enums no banco, além da validação de domínio. Validações de arquivos e concessões ocorrem fora das transações e são confirmadas por identidade/versionamento ao reservar a publicação.

## Estados e transições

### Conversão

PENDING → PROCESSING → COMPLETED, FAILED ou CANCELLED. Cancelamento de pendente pode ir diretamente a CANCELLED. Interrupção de processamento preserva a regra atual de falha recuperável ou cancelamento solicitado. Não repetir conversão se existir retained_audio AVAILABLE íntegro para a tentativa concluída.

Para tarefa nova vinculada a lote, ausência ou invalidade comprovada do áudio retido ainda necessário marca retained_audio como MISSING e produz diagnóstico, mantendo conversion_attempt COMPLETED como fato histórico. Após confirmação explícita, criar nova tentativa com retry_of e atualizar current_attempt_id somente se o lote estiver aberto e nenhuma publicação estiver RESERVED/CONFIRMED. Revalidar a falta de áudio íntegro e a ausência de sucessor antes da criação, na mesma serialização de exportação. Lote fechado exige novo envio e modo revisto. Retenção RELEASED após exportação bem-sucedida não autoriza reconversão por esta exceção. Falta de permissão ou impossibilidade de verificar integridade, isoladamente, não prova perda do áudio.

### Lote ZIP

| Estado | Próxima ação e destinos permitidos |
| --- | --- |
| WAITING_CONVERSIONS | Aguardar tentativas vigentes. Todas concluídas com áudio disponível e íntegro levam a READY. Falha, cancelamento ou áudio comprovadamente perdido, após estabilizar as tentativas em curso, leva a AWAITING_DECISION. |
| AWAITING_DECISION | Retentar falhas ou áudio comprovadamente perdido no lote aberto volta a WAITING_CONVERSIONS. Aprovar o conjunto não vazio de todas as faixas disponíveis e íntegras leva a READY. |
| READY | Revalidar destino/recursos e reivindicar para EXPORTING por comparação de versão. |
| WAITING_RESOURCES | Preservar áudios e sinalizar pressão. Retornar a READY quando recursos forem disponíveis, sem ocupar worker aguardando. |
| AWAITING_DESTINATION | Receber nova concessão compatível e seguir para READY ou WAITING_CONVERSIONS conforme os participantes. |
| EXPORTING | Preparar e publicar. Sucesso leva a COMPLETED ou PARTIALLY_COMPLETED. Erro leva a FAILED. Cancelamento que vencer a reserva leva a CANCELLED. |
| FAILED | Retentar exportação com áudios disponíveis ou renovar destino. ZIP_SIZE_LIMIT permite recuperação explícita para INDIVIDUAL. |
| CANCELLED | Para cancelamento de exportação, finished_at permanece nulo e áudios continuam recuperáveis. Retomar somente por ação explícita para READY ou AWAITING_DESTINATION. O cancelamento terminal de lote individual está definido abaixo. |
| COMPLETED, PARTIALLY_COMPLETED | Fechados. Novas tentativas das faixas excluídas exigem novo envio e nova escolha de modo. |
| DISCARDED | Fechado por descarte autorizado dos recuperáveis. Preservar o histórico e qualquer resultado definitivo existente. |

Quando o tamanho real já impossibilitar o ZIP, registrar ZIP_SIZE_LIMIT e a ação de recuperação independentemente de gerar o arquivo completo. Preservar tarefas ainda em andamento. Aplicar mudança para individuais explicitamente a este lote, registrando effective_mode e novo destino, para permitir publicar os áudios disponíveis e liberar espaço. Sem aprovação, não converter para outro modo nem apagar resultados para aliviar o orçamento.

### Lote individual

Cada participante exporta quando seu áudio fica AVAILABLE. READY → EXPORTING → EXPORTED ou FAILED/AWAITING_DESTINATION/WAITING_RESOURCES. O lote agrega conversões e exportações sem impedir que outros participantes progridam. COMPLETED exige todas as conversões e publicações previstas concluídas. Falhas preservam os participantes disponíveis e a recuperação individual. Cancelamento da tarefa de conversão mantém o comportamento atual. Cancelamento de exportação só afeta a publicação ainda não reservada.

Aplicar a agregação depois de atualizar o participante. Trabalho de conversão/publicação ativo mantém o lote aberto. Falha recuperável ou cancelamento de exportação com áudio disponível também mantém o lote aberto para ação. Sem essas condições, todas as faixas exportadas fecham como COMPLETED, algumas exportadas e todas as demais com conversão cancelada fecham como PARTIALLY_COMPLETED, e todas as conversões canceladas sem publicação pendente fecham como CANCELLED. Fechamento preenche finished_at. CANCELLED com finished_at preenchido é terminal, enquanto CANCELLED sem finished_at representa cancelamento recuperável de exportação. Nova tentativa em lote individual fechado exige novo envio e escolha de modo. Limpeza não trata um lote recuperável aberto como descarte implícito.

### Corrida entre cancelamento e publicação

1. Em PREPARING, cancelamento e descarte precisam adquirir a mesma serialização/versionamento da publicação.
2. A transação PREPARING → RESERVED verifica versão, seleção, artefatos, autorização e ausência de cancelamento.
3. Se o cancelamento vencer, impedir a reserva e limpar o estágio próprio. Se a reserva vencer, responder PUBLICATION_COMMITTED e reconciliar a publicação antes de qualquer limpeza.
4. Link/criação final sem substituição ocorre fora da transação. Queda após o link exige correspondência de identidade, tamanho e digest antes de confirmar o resultado.
5. Existência apenas do nome não comprova publicação própria. Arquivo diferente é colisão e permanece intacto.

## Migrations e atualização

| Migration futura | Alterações |
| --- | --- |
| V7__operation_diagnostics | operation_diagnostic e índices. |
| V8__durable_export_batches | export_batch, export_member, retained_audio, export_result, export_publication, export_submission e vínculo opcional export_member_id. |
| V9__queue_visibility | queue_hidden_at e índice de apresentação. |
| V10__managed_tool_updates | tool_installation, tool_runtime e tool_update_operation, sem alterar os dados das migrations anteriores. |

Preservar V1–V6 e seus checksums. A configuração solicitada cabe no JSON existente, portanto recorte não precisa de migration destrutiva. Repositórios novos usam o padrão JdbcTemplate/DatabaseWrites já empregado por fila e armazenamento. Manter Spring Data JPA, o dialect e validação existentes, sem converter os demais repositórios.

Atualização valida cópia de perfil v0.1.2, dados pré-existentes, funções locais, CHECKs, WAL, FKs e Flyway. Defaults dos novos campos são nulos para legado. Backend confirma prontidão somente após migrations e reconciliação. Rebaixar binário após atualização exige procedimento de restauração do backup, nunca remoção automática de dados novos.

## Recuperação, retenção e visibilidade

Reconciliar referências e publicações antes da limpeza. Restaurar leases dos arquivos fisicamente existentes, incluindo estágios pendentes de remoção. Revalidar ACL e identidade. Quando o volume ou proteção não estiver disponível, suspender a operação correspondente e informar a necessidade de ação. Não apagar diretórios por nome genérico sem provar que pertencem ao aplicativo.

Visibilidade é independente de retenção e histórico. Uma prévia de limpeza considera somente tentativas encerradas que não sejam necessárias a um lote ativo, READY, EXPORTING, WAITING_RESOURCES ou em nova tentativa. Recursos de lote em decisão ou falha só podem ser descartados como conjunto coerente explicitamente apresentado. Aplicar queue_hidden_at e intenção de descarte na mesma transação. Remover recursos fora dela e repetir com segurança se houver interrupção.

## Atualização independente do yt-dlp — extensão de 2026-12-25

### tool_installation

| Campo | Tipo lógico e restrição |
| --- | --- |
| id | UUID primário |
| version, release_id | Versão oficial estável e release identificável, obrigatórias |
| origin | PACKAGED ou MANAGED |
| storage_location | PACKAGED_RESOURCES ou MANAGED_DATA, separada da procedência origin |
| binary_digest | SHA-256 do artefato efetivamente executado, obrigatório |
| relative_path | Caminho relativo validado à raiz aprovada conforme storage_location, nunca fornecido pelo renderer |
| architecture | Windows x64 nesta versão |
| catalog_id | Identidade do catálogo autenticado, obrigatório para MANAGED |
| trust_receipt, compatibility_receipt | Evidências estruturadas sanitizadas, versionadas e limitadas a 16 KiB cada, obrigatórias antes de VERIFIED |
| state | STAGED, VERIFIED, REJECTED ou QUARANTINED |
| verified_at | Instante UTC da validação, obrigatório para VERIFIED |

Índice único por origin e binary_digest. Não duplicar a mesma instalação a cada pedido. O fato de estar VERIFIED não elimina revalidação da confiança, identidade e integridade antes da ativação/restauração. Diretório de versão gerenciada é imutável e privado. Arquivos e catálogo autenticado permanecem fora do banco, sob tools/yt-dlp na área de dados. O banco guarda evidências e referências. O pacote permanece somente leitura.

origin indica a procedência do artefato. PACKAGED continua identificando bytes vindos de um pacote qualificado mesmo após sua preservação em MANAGED_DATA. MANAGED indica versão obtida pelo fluxo independente, cuja evidência de catálogo continua obrigatória. storage_location determina a raiz física e não altera a procedência ou a política de confiança.

Antes de uma instalação em PACKAGED_RESOURCES se tornar previous_installation_id, preservar seus bytes em cópia privada e imutável na área gerenciada, verificar digest, identidade, confiança e compatibilidade e registrar as evidências do pacote de origem. Não remover marca de origem nem tratar a cópia como dispensa de verificação Windows. Concluir a cópia antes do compromisso da atualização. Na mesma transação da troca, atualizar storage_location/relative_path da instalação preservada para MANAGED_DATA, mantendo origin e binary_digest, sem duplicar o mesmo artefato. Fazer isso sob gate fechado e zero leases de uso, de forma que nenhuma execução em andamento mude de caminho. Falha de cópia, validação ou reserva de espaço impede ativar a candidata. Cópia preparada sem compromisso permanece estágio reconciliável, sem substituir a referência ativa. Essa preservação entra no orçamento da área gerenciada.

### tool_runtime

| Campo | Tipo lógico e restrição |
| --- | --- |
| tool_name | Chave primária, valor único yt-dlp |
| active_installation_id | Referência opcional à instalação selecionada. Pode ficar ausente enquanto nenhuma instalação confiável e utilizável estiver disponível |
| previous_installation_id | Referência opcional à anterior recuperável, distinta da ativa |
| generation | Inteiro positivo, incrementado em cada troca ou restauração |
| highest_catalog_sequence | Inteiro não negativo, maior sequência autenticada aceita, nunca reduzida por rollback |
| checked_at | Instante UTC opcional da última verificação concluída |

V10 não troca executáveis nem baixa conteúdo. No primeiro bootstrap, registrar a versão empacotada após verificação pelos mecanismos existentes e preencher a seleção inicial. Uma seleção gerenciada anterior compatível permanece ativa após upgrade do aplicativo. Se estiver incompatível ou inválida, recuperar somente alternativa ainda qualificada e informar a decisão, sem apagar a versão ou substituir dados pessoais.

Criar o registro tool_runtime com generation=1 e highest_catalog_sequence=0 mesmo quando o extrator estiver ausente, deixando active_installation_id sem valor quando necessário. Ausência somente de yt-dlp não impede disponibilizar configurações se Java, banco e demais componentes fundamentais estiverem disponíveis. O bootstrap revalida o pacote presente a cada upgrade, sem sobrescrever a cópia anterior preservada na área gerenciada e sem substituir seleção gerenciada compatível automaticamente.

### tool_update_operation

| Campo | Tipo lógico e restrição |
| --- | --- |
| id | UUID primário e operationId dos diagnósticos |
| kind | CHECK, UPDATE ou ROLLBACK |
| state | CHECKING, DOWNLOADING, VERIFYING, WAITING_IDLE, ACTIVATING, SUCCEEDED, FAILED, CANCELLED ou ROLLED_BACK |
| version | Inteiro positivo de concorrência otimista |
| from_installation_id | Referência opcional à seleção anterior quando conhecida. Pode ficar ausente em CHECK, UPDATE ou ROLLBACK quando não existir instalação de origem conhecida, sem inventar referência |
| target_installation_id | Referência opcional durante CHECK e preparo de UPDATE. Obrigatória para UPDATE antes de WAITING_IDLE e para ROLLBACK desde sua criação, identificando a versão anterior a restaurar |
| expected_generation | Geração da seleção no início, obrigatória para UPDATE/ROLLBACK |
| created_at, updated_at | Instantes UTC |
| last_error_code, diagnostic_id | Opcionais, com referência lógica a diagnóstico rotacionável |

Índice parcial único para uma operação não terminal do yt-dlp, além de índice por created_at. Estados terminais são SUCCEEDED, FAILED, CANCELLED e ROLLED_BACK. Não excluir esses registros para fingir que uma operação concorrente não existiu. Acrescentar TOOL_UPDATE ao catálogo de etapas de operation_diagnostic, mantendo os demais campos e a retenção existentes.

### Ativação e recuperação

CHECK termina sem alterar a versão ativa. UPDATE baixa para staging privado, verifica catálogo/artefato/Windows e executa sondas locais contidas antes de WAITING_IDLE. ROLLBACK revalida a anterior antes de WAITING_IDLE. A seleção por processo captura installationId, versão, caminho imutável, digest e geração antes de executar yt-dlp e é mantida até encerrar também seus filhos. Esse contexto acompanha os diagnósticos até o resultado final, inclusive se sua persistência ocorrer depois de uma troca. O catálogo de bootstrap é inventário inicial e não substitui a versão capturada da execução. O catálogo de ferramentas deve permitir resolver a seleção efetiva a cada nova execução, sem atualizar um caminho em uso.

Em WAITING_IDLE, bloquear novas aquisições de uso do extrator, permitir que as atuais terminem e aguardar sem ocupar worker de conversão. Não interromper FFmpeg já em andamento. O usuário pode cancelar essa espera e reabrir admissões na versão atual. A operação e o gate de uso são únicos para inspeção e download, incluindo sondas.

A admissão de inspeção/download verifica o gate antes de despachar worker. Sondas do atualizador usam permissão interna da operação exclusiva e não tentam adquirir o lease comum suspenso pelo próprio gate. Assim, os testes pós-troca não bloqueiam a própria ativação.

Depois de confirmar zero usuários e a preservação da anterior quando exigida, renomear staging fechado e sincronizado para diretório imutável da versão. Sob o mesmo gate de aquisição e em uma transação curta, exigir simultaneamente state=WAITING_IDLE, version da operação igual à esperada, ausência de cancelamento confirmado, generation da ferramenta igual a expected_generation e zero usuários. Somente esse compromisso pode registrar ACTIVATING e trocar active/previous/generation. Cancelamento usa a mesma serialização e comparação de estado/version, marca CANCELLED e incrementa version se vencer antes do compromisso. Se vencer, a transação de ativação não altera a seleção e eventuais arquivos preparados são reconciliados como estágio próprio. Se a ativação vencer, o cancelamento retorna TOOL_UPDATE_COMMITTED. Nenhum I/O demorado ocorre dentro dessa transação.

Testes operacionais pós-troca ocorrem com admissões ainda fechadas, fora da transação. Sucesso confirma SUCCEEDED e libera aquisições. Falha local comprovada restaura a anterior revalidada, registra ROLLED_BACK e libera uso. Nenhuma alternativa confiável leva a FAILED e indisponibilidade somente do extrator. Falha de rede comum da origem não executa rollback.

Queda antes/depois de renomear, trocar ponteiro, testar e confirmar exige reconciliação no bootstrap antes de liberar o extrator. Manter histórico das versões tentadas, revalidar o ativo e restaurar a anterior quando necessário. Não executar caminho ausente, parcial, alterado ou não qualificado. A ativação é o ponto após o qual cancelamento não promete impedir a troca.

Preservar ativa, anterior recuperável e qualquer versão com lease. Downloads usam o orçamento agregado temporário existente. Aplicar ainda teto de 512 MiB à área gerenciada, com candidato binário até 128 MiB e remoção apenas de estágios órfãos ou versões sem referência e sem lease. Se não houver espaço, falhar sem remover a ativa/anterior necessária. As regras de ACL, identidade, redirecionamentos e fontes estão no [contrato de atualização](./contracts/tool-update.md).
