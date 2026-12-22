# Contratos Electron

Registrar app://youfy antes da inicialização, limitado a arquivos da interface. Main valida a identidade da janela principal, frame principal e origem exata em todas as chamadas. Preload expõe apenas métodos nomeados por contextBridge. Habilitar isolamento e sandbox, desativar Node no renderer, bloquear navegação externa e novas janelas. CSP permite conexão apenas ao endereço e porta de loopback atribuídos. [Segurança no Electron](https://www.electronjs.org/docs/latest/tutorial/security), [Protocolo no Electron](https://www.electronjs.org/docs/latest/api/protocol)

| Método | Canal | Entrada | Resposta |
| --- | --- | --- | --- |
| getConnection | youfy:connection | Nenhuma | { status, baseUrl?, sessionToken?, message? } |
| chooseDestination | youfy:destination | Nenhuma | `DestinationChoice` |
| chooseCover | youfy:cover | Nenhuma | { cancelled, name?, bytes? } |
| saveExport | youfy:save-export | { fileId } ou { fileIds } | { cancelled, saved, message? } |
| onBackendStatus | youfy:backend-status | Callback local | { status, message? }; retorna função para remover assinatura |

### Escolha de destino

`DestinationChoice` é uma união discriminada por `status`. Cada resultado contém somente os campos da variante correspondente.

| Resultado | Resposta | Tratamento no Angular |
| --- | --- | --- |
| Sucesso | `{ status: 'selected', grantId, displayPath }` | Adotar a concessão e exibir a pasta selecionada. |
| Cancelamento | `{ status: 'cancelled' }` | Manter o destino anterior e encerrar o diálogo sem mensagem de erro. |
| Rejeição | `{ status: 'rejected', code, message }` | Manter o destino anterior, apresentar a mensagem e permitir nova tentativa. |

Em `rejected`, `code` é estável e `message` contém texto sanitizado em português brasileiro, sem caminhos internos ou detalhes de exceção. `DESTINATION_NOT_WRITABLE` identifica a ausência de permissão de escrita; `DESTINATION_VOLUME_UNSUPPORTED` identifica um volume gravável sem suporte qualificado à publicação segura. Outras falhas de validação ou indisponibilidade usam `DESTINATION_UNAVAILABLE`. Respostas de cancelamento e rejeição não incluem concessão nem caminho.

Main registra no backend, por stdin privado, a pasta escolhida no diálogo nativo. Java confirma a concessão pelo canal de controle após validar a pasta e revalida o destino antes da escrita. A API aceita concessões registradas ou a preferência persistida já autorizada.

Os estados de conexão são `starting`, `ready`, `unavailable` e `stopping`. A escolha de capa mantém seu contrato próprio, com cancelamento indicado por `cancelled: true`, leitura de arquivo regular limitada a 10 MiB e validação do conteúdo pela API. O renderer recebe uma credencial de sessão de menor privilégio e nunca ganha acesso a APIs genéricas de arquivos, execução ou IPC.

Para salvar MP3 ou ZIP, Main aceita somente os IDs validados, abre o diálogo de gravação e transmite o binário da API ao destino escolhido sem acumular todo o conteúdo em memória. Usar intermediário privado no mesmo volume e publicação sem substituição, conforme o plano. Informar separadamente volume incompatível e ausência de permissão de escrita. Se não houver como estabelecer as permissões exigidas para o intermediário, encerrar de forma controlada antes de gravar conteúdo. Remover intermediário em falha e informar colisões. Uma prévia de origem externa passa por endpoint local com controle da origem da imagem, mantendo a CSP limitada aos recursos internos.

Main transmite configuração de sessão e diretórios por mensagem de bootstrap no stdin privado do Java. Servidor vincula 127.0.0.1:0; Java anuncia porta e versão do contrato em registro estruturado no stdout, reservado ao controle. Logs usam stderr e arquivo. Main verifica prontidão antes de liberar a interface. Stdin recebe sinal de encerramento ou EOF para desligamento controlado. A credencial efêmera fica em memória e fora de argumentos, URLs, logs e persistência.
