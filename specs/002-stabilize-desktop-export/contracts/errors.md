# Catálogo incremental de erros e diagnósticos

Complementa os códigos de armazenamento e validação atuais, preservando seu significado. stage identifica BOOTSTRAP, INSPECTION, DOWNLOAD, CONVERSION, AUDIO_VERIFICATION, STORAGE, EXPORT ou RECOVERY. retryability usa TRANSIENT, AFTER_ACTION ou NOT_RETRYABLE. Nova tentativa depende do estado permitido, além desta classificação.

| Código | Evidência mínima e tratamento |
| --- | --- |
| SECURITY_BLOCKED | Erro do sistema ou evento correlacionado demonstra rejeição por política. Orientar obtenção de distribuição confiável. AFTER_ACTION. Nunca inferir somente de spawn UNKNOWN. |
| TOOL_UNAVAILABLE | Executável ou dependência aprovada ausente, inválida ou versão não qualificada. AFTER_ACTION. |
| TOOL_EXECUTION_FAILED | Processo não inicia ou falha operacional identificada sem evidência de bloqueio de política. AFTER_ACTION ou TRANSIENT conforme a causa. |
| CAUSE_UNDETERMINED | Fatos disponíveis não sustentam uma classificação mais específica. AFTER_ACTION, sem prometer que repetir resolverá. |
| NETWORK_ERROR | Falha de conexão, resolução ou transporte comprovada. TRANSIENT quando aplicável. |
| SOURCE_TIMEOUT | Timeout de inspeção ou download. TRANSIENT. |
| SOURCE_UNAVAILABLE | Origem informa conteúdo removido, privado, indisponível ou restrito. AFTER_ACTION se mudança legítima de disponibilidade for possível. Nunca sugerir contornar acesso. |
| SOURCE_FORMAT_UNAVAILABLE | Nenhum formato atende aos critérios aprovados. AFTER_ACTION, sem ampliar protocolos automaticamente. |
| SOURCE_EXTRACTION_FAILED | Falha de extração que não se enquadra em categoria comprovada mais específica. AFTER_ACTION ou TRANSIENT conforme contexto. |
| CONVERSION_FAILED | Falha ao processar áudio no FFmpeg. AFTER_ACTION. |
| AUDIO_VERIFICATION_FAILED | Saída sem integridade, duração, codec ou metadados esperados. AFTER_ACTION. |
| SOURCE_SIZE_LIMIT | Entrada ultrapassa o limite conhecido. NOT_RETRYABLE com a mesma configuração. |
| ZIP_SIZE_LIMIT | Tamanho real do ZIP ou limite seguro necessário excedido. AFTER_ACTION, oferecendo recuperação individual definida no clarify. |
| EXPORT_BUSY | Gerador global ocupado em chamada manual. TRANSIENT. Automação aguarda sem ocupar worker de conversão. |
| AUDIO_NOT_AVAILABLE | Resultado retido ausente, inválido ou descartado. AFTER_ACTION, identificando os participantes afetados. |
| EXPORT_INTERRUPTED | Geração foi interrompida sem reserva de publicação concluída. AFTER_ACTION. Áudios íntegros são preservados. |
| PUBLICATION_COMMITTED | Cancelamento perdeu a disputa para reserva/resultado. Consultar estado e reconciliar, sem apagar definitivo. |
| DESTINATION_AUTHORIZATION_REQUIRED | Concessão de sessão não válida após reinício. AFTER_ACTION. |
| EXPORT_CONFLICT, IDEMPOTENCY_CONFLICT | Estado/versão ou corpo não coincide com o comando anterior. Atualizar a consulta antes de nova decisão. |
| NEW_SUBMISSION_REQUIRED | Lote já fechado como COMPLETED, PARTIALLY_COMPLETED ou CANCELLED terminal. Nova tentativa precisa de novo envio e revisão do modo. |
| RECONVERSION_CONFIRMATION_REQUIRED | Áudio necessário comprovadamente ausente/inválido de tarefa COMPLETED. A reconversão exige confirmação explícita e revalidação das condições, preservando a tentativa anterior. |
| PARTIAL_SELECTION_MISMATCH | IDs aprovados não correspondem ao conjunto de todas as faixas disponíveis e íntegras do lote. Atualizar a confirmação, sem omitir uma faixa disponível. |
| ADMISSION_RESPONSE_TOO_LARGE | Resposta sanitizada da admissão excederia 16 MiB UTF-8. Retornar 413 e reverter toda a admissão antes de despachar, sem tarefas órfãs. |
| CLEAR_PREVIEW_STALE, DISCARD_CONFIRMATION_REQUIRED | Repetir a revisão da limpeza ou obter confirmação informada. |
| DIAGNOSTIC_EXPIRED | Detalhe rotacionado, mantendo código e mensagem do resultado. |

Manter INVALID_RANGE, INVALID_QUALITY, QUALITY_CONFIRMATION_REQUIRED, OUTPUT_COLLISION, DESTINATION_NOT_WRITABLE, DESTINATION_VOLUME_UNSUPPORTED, DESTINATION_UNAVAILABLE, INSUFFICIENT_STORAGE, UNSAFE_PATH e demais códigos não alterados. Erros de validação usam 400 ou 422 conforme o contrato. Falta de recurso usa 507 quando aplicável, concorrência 409 e indisponibilidade temporária 503. Não decidir categoria somente pelo status HTTP recebido da origem.

O DTO de diagnóstico contém id, operationId, importItemId/taskId/batchId opcionais, stage, code, retryability, occurredAt, tool/toolVersion opcionais, toolInstallationId/toolDigest/toolGeneration opcionais, exitCode opcional, outcome, truncated e safeSummary. Dados da ferramenta vêm do contexto imutável da aquisição efetivamente usada naquela execução, capturado antes de iniciar o processo. Para ferramentas fixas do pacote, capturar seus dados verificados antes da execução. O catálogo de bootstrap é inventário inicial e não substitui a versão utilizada por um processo. Valores desconhecidos são omitidos explicitamente. Resumos até 4 KiB e valores enumerados impedem persistência de saída arbitrária.

Preservar a exceção original em memória para encadeamento e testes. Persistir somente descrição por campos permitidos e padrões de ferramenta qualificados por versão. Remover cabeçalhos de autorização, cookies, tokens, userinfo, parâmetros sensíveis, caminhos privados e dados brutos de rede. Testar o redator com fixtures contendo esses valores, inclusive saídas truncadas e mensagens inesperadas.

RestrictedProxy comunica os fatos HOST_NOT_ALLOWED, DNS_REJECTED, CONNECT_TIMEOUT, TUNNEL_TIMEOUT e CAPACITY_REJECTED como evidências internas da operação. Não flexibilizar a política nem atribuir bloqueio externo indevidamente. USER e SHUTDOWN são motivos de cancelamento, enquanto RESOURCE_LIMIT produz diagnóstico de limite/armazenamento apropriado.

Acrescentar stage=TOOL_UPDATE e os códigos de atualização/restauração definidos em [tool-update.md](./tool-update.md). Eles usam as mesmas regras de sanitização, retenção e correlação. Não inferir SECURITY_BLOCKED de um erro genérico de processo ou de uma assinatura de procedência insuficiente.
