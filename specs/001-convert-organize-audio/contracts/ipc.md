# Contratos Electron

Registrar app://youfy antes da inicialização, limitado a arquivos da interface. Main valida a identidade da janela principal, frame principal e origem exata em todas as chamadas. Preload expõe apenas métodos nomeados por contextBridge. Habilitar isolamento e sandbox, desativar Node no renderer, bloquear navegação externa e novas janelas. CSP permite conexão apenas ao endereço e porta de loopback atribuídos. [Segurança no Electron](https://www.electronjs.org/docs/latest/tutorial/security), [Protocolo no Electron](https://www.electronjs.org/docs/latest/api/protocol)

| Método | Canal | Entrada | Resposta |
| --- | --- | --- | --- |
| getConnection | youfy:connection | Nenhuma | { status, baseUrl?, sessionToken?, message? } |
| chooseDestination | youfy:destination | Nenhuma | { cancelled, grantId?, displayPath? } |
| chooseCover | youfy:cover | Nenhuma | { cancelled, name?, bytes? } |
| saveExport | youfy:save-export | { fileId } ou { fileIds } | { cancelled, saved, message? } |
| onBackendStatus | youfy:backend-status | Callback local | { status, message? }; retorna função para remover assinatura |

Estados de conexão starting, ready, unavailable, stopping. Main registra no backend o caminho da pasta escolhida por diálogo nativo, via stdin privado, e retorna a concessão opaca e o caminho de exibição. Java responde pelo canal de controle com o identificador e revalida o caminho efetivo antes da escrita. A API aceita apenas concessões registradas ou a preferência persistida já autorizada. A capa vem de diálogo nativo, com leitura de arquivo regular limitada a 10 MiB e validação de conteúdo na API. Cancelar diálogo devolve cancelled true. Erros devolvem mensagem sanitizada. O renderer recebe uma credencial de sessão de menor privilégio e nunca ganha acesso a APIs genéricas de arquivos, execução ou IPC.

Para salvar MP3 ou ZIP, Main aceita somente os IDs validados, abre o diálogo de gravação e transmite o binário da API ao destino escolhido sem acumular todo o conteúdo em memória. Usar intermediário no mesmo diretório e publicação sem substituição no volume de destino, conforme o plano. Remover intermediário em falha e informar colisões. Uma prévia de origem externa passa por endpoint local com controle da origem da imagem, mantendo a CSP limitada aos recursos internos.

Main transmite configuração de sessão e diretórios por mensagem de bootstrap no stdin privado do Java. Servidor vincula 127.0.0.1:0; Java anuncia porta e versão do contrato em registro estruturado no stdout, reservado ao controle. Logs usam stderr e arquivo. Main verifica prontidão antes de liberar a interface. Stdin recebe sinal de encerramento ou EOF para desligamento controlado. A credencial efêmera fica em memória e fora de argumentos, URLs, logs e persistência.
