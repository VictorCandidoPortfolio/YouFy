# IPC incremental — concessões e recuperação

Preservar o [contrato IPC base](../../001-convert-organize-audio/contracts/ipc.md), a validação de frame/origem, contextBridge restrito e os canais nomeados. Angular continua sem acesso genérico a Node, arquivos ou processos.

## Escolha de destino para exportação automática

Reutilizar chooseDestination e a união existente.

| status | Conteúdo |
| --- | --- |
| selected | grantId e displayPath |
| cancelled | Nenhuma concessão ou caminho |
| rejected | code estável e message sanitizada |

DESTINATION_NOT_WRITABLE distingue falta de escrita e DESTINATION_VOLUME_UNSUPPORTED distingue volume sem publicação segura qualificada. CANCELLED mantém a seleção anterior. Nome do ZIP é um campo do formulário, validado no Angular e novamente no Java, e não um caminho de arquivo enviado pelo renderer.

Main registra a pasta pelo controle privado existente. O backend entrega grantId opaco. Angular envia concessão ao criar lote ou renovar destino. A autorização baseada na sessão expira na geração seguinte. O backend responde DESTINATION_AUTHORIZATION_REQUIRED e a interface oferece o mesmo diálogo. Preferência persistida autorizada é revalidada pelo mecanismo existente, incluindo identidade e permissões.

Não expor o controle privado prepareExport/commitExport/abortExport ao renderer. Automação fica no backend com as mesmas primitivas de publicação segura, sem abrir diálogo quando uma conversão termina.

## Exportação manual e legado

saveExport mantém as entradas fileId ou fileIds para histórico e recuperação anterior. Acrescentar variante exclusiva exportResultId para copiar um ZIP definitivo do histórico, sem gerar outro ZIP. Main usa a rota de download autenticada de export_result e o fluxo de staging seguro existente.

Resultado continua cancelled/saved/message. A validação rejeita objetos com mais de uma variante ou identificadores inválidos. A fila normal usa comandos REST de recuperação e deixa de chamar saveExport para arquivos individuais ou ZIP de conversões novas.

## Bootstrap e componentes nativos

Acrescentar protocolVersion=2 ao protocolo privado no pacote v0.1.3, mantendo apiVersion='1', generation e port do anúncio atual. A mensagem inicial e o anúncio devem concordar. getConnection acrescenta protocolVersion no resultado ready para o renderer verificar compatibilidade. Main envia diretórios aprovados e catálogo do pacote por stdin privado, sem segredos em argumentos. JAR, Java e ferramentas são resolvidos em caminhos absolutos existentes. SQLite JNI qualificado fica em resources/native/sqlite/win32-x64/sqlitejdbc.dll na distribuição e no diretório gerenciado equivalente em desenvolvimento.

Propriedades JVM org.sqlite.lib.path e org.sqlite.lib.name apontam para esse artefato validado antes do datasource. O planejamento exige demonstrar biblioteca efetivamente carregada e impedir fallback para DLL não qualificada. Main e Java registram diagnóstico sanitizado de inicialização e catálogo observado. Falha anterior à interface precisa também de instrução de suporte no pacote/documentação de distribuição.

O processo de assinatura é externo ao runtime e condicionado à aprovação e disponibilidade do serviço. Não armazenar certificado ou credencial de assinatura no aplicativo, no renderer ou no repositório. Nenhuma operação IPC altera a política de segurança do Windows.

A atualização independente do yt-dlp usa REST/SSE conforme [tool-update.md](./tool-update.md), sem novos métodos genéricos IPC. Main acrescenta ao bootstrap privado a raiz gerenciada de ferramentas sob dados do usuário. O backend valida a seleção efetiva e coordena seu uso. Atualização não escreve recursos empacotados e não modifica a concessão de destino de áudio.
