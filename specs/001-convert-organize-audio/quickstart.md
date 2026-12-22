# Guia de desenvolvimento e validação — YouFy

Este guia define comandos e resultados esperados para quando os componentes do plano existirem. Execute a partir da raiz do repositório. As rotinas citadas são interfaces planejadas para os scripts do projeto.

## Preparar o ambiente

1. Use Windows 11 x64 e uma pasta de saída local em NTFS. Instale Git, JDK 21, Node 24 LTS e npm 11. O Maven Wrapper do projeto resolve a distribuição Maven de desenvolvimento.
2. Disponibilize FFmpeg/ffprobe, yt-dlp e Deno de acordo com [a matriz de pesquisa](./research.md). O yt-dlp deve incluir EJS no pacote usado. Configure por caminho absoluto as ferramentas de desenvolvimento no script de verificação. Use a mesma lista de artefatos e de versões do manifesto de distribuição.
3. Execute `java -version`, `node --version`, `npm --version`, `ffmpeg -version`, `ffprobe -version`, `yt-dlp --version` e `deno --version` nos executáveis configurados. Verifique a árvore do Maven e a versão nativa SQLite por consulta de diagnóstico em teste.
4. A partir da raiz, execute `npm ci`. Dentro de `backend/`, execute `.\mvnw.cmd dependency:tree`. Confirme alinhamento de Hibernate core e community dialects, Flyway, JUnit Jupiter 5 e Platform correspondente, e SQLite JDBC.

## Build e execução local

| Ação | Comando planejado | Resultado |
| --- | --- | --- |
| Compilar o backend | `.\mvnw.cmd package` em `backend/` | JAR Spring Boot gerado. |
| Executar backend isolado de desenvolvimento | `npm run dev:backend` | Script inicia o Java usando o handshake privado do contrato, perfil e dados isolados. |
| Executar Angular isolado | `npm run dev:frontend` | Interface de desenvolvimento com substitutos dos contratos nativos e do backend. |
| Executar integração desktop | `npm run dev` | Angular recompila em observação, Main inicia Java, confirma readiness e abre janela local. |
| Executar testes backend | `.\mvnw.cmd verify` em `backend/` | JUnit 5, Mockito e integração real com SQLite, Flyway e diretórios temporários. |
| Executar testes UI e desktop | `npm run test:frontend` e `npm run test:desktop` | Componentes Angular, contratos IPC e fluxos desktop com dependências controladas. |
| Gerar pacote | `npm run dist:win` | Build Angular de produção, JAR, inventário de binários, runtime e instalador NSIS. |

No backend isolado, use cliente de teste autorizado pelo bootstrap. Os segredos do ambiente de desenvolvimento não devem aparecer no terminal, histórico do shell ou documentação. Para o pacote, valide em uma VM Windows limpa sem Java, Node, FFmpeg, Deno ou yt-dlp instalados. Faça smoke de instalação, atualização e desinstalação, verificando dados do usuário e processos remanescentes. Não é necessário Docker.

## Validação ponta a ponta

Use amostras sintéticas de mídia e respostas controladas dos adaptadores na automação. Reserve uma conta de teste do sistema operacional e uma pasta NTFS isolada. Para o smoke externo opcional, use apenas conteúdo de teste cujo download esteja autorizado.

| Cenário | Procedimento | Evidência |
| --- | --- | --- |
| Importação | Enviar URLs de vídeo e playlist com entradas válidas, repetidas, inválidas e indisponíveis em um lote. Desmarcar parte da playlist. | Classificação correta, prévias e seleção independentes. CS-001. |
| OpenAPI na fundação | Validar estrutura e referências do contrato antes de iniciar histórias que usam a API. | Contrato estruturalmente válido, com regressão completa em T061. |
| Qualidade, corte e metadados | Enviar três vídeos. Definir 10–30 s para um, testar taxas inferior, igual e superior e comparação indisponível, abrir a prévia com sugestões parciais, atualizar a prévia após uma edição e editar os seis campos e aplicar capas original e personalizada. | Três MP3 reproduzíveis, recorte de 19,5–20,5 s e tags/capa conferidas com ffprobe. CS-002. |
| Capacidade e falhas | Fixar limite em dois; enviar quatro tarefas; induzir uma falha, cancelar uma ativa e uma pendente em subcenários independentes. Repetir a falha. | Pico de duas tarefas ativas, estados coerentes, tentativa nova, outras conversões independentes. CS-003. |
| Corrida e interrupção | Controlar as duas ordens da disputa cancelamento–publicação. Encerrar abruptamente o backend antes e depois da publicação e restaurar a sessão. | Um desfecho por tarefa, nenhuma saída parcial visível, pendentes restauradas e ativo interrompido recuperado conforme o modelo. |
| Arquivos e exportações | Pré-criar o arquivo de destino, testar pasta inacessível, item ausente do ZIP, recorte cancelado, download individual e ZIP íntegro. | Arquivos anteriores preservados byte a byte, temporários removidos, saída válida apenas quando completa. CS-004. |
| Destino e proteção de temporários | Tentar gravar em volume compatível, volume gravável incompatível e pasta sem escrita. Testar ACL no Windows e permissões POSIX na qualificação Linux. Simular falha ao aplicar ou verificar permissões. | Apenas o destino compatível e gravável permite escrever. Cada rejeição informa o motivo e preserva a seleção anterior no Angular. Cancelar o diálogo preserva a seleção sem exibir erro. A falta de proteção encerra a operação sem gravar conteúdo e preserva arquivos existentes. |
| Persistência | Salvar três preferências, reiniciar, filtrar histórico, importar conteúdo já concluído e remover um registro. | Preferências preservadas, aviso de conteúdo convertido, arquivo físico presente após exclusão do registro. CS-005. |
| Reconexão | Interromper o SSE durante mudanças e restaurar com a mesma geração e após reinício do backend. | Snapshot e eventos reconciliam sem regressão de estado ou duplicação; navegação continua disponível. |
| Fronteiras | Exercitar rotas e IPC com origem/remetente inválidos, destino sem autorização, URL fora do escopo e imagem acima dos limites. | Rejeições controladas, sem chamadas externas ou escritas indevidas. |
| Usabilidade | Convidar cinco participantes; cronometrar interação para importar um vídeo autorizado e localizar o download. | Quatro ou mais completam em até três minutos de interação, com tempo de processamento excluído. CS-006. |

## Diagnóstico de falhas

- Inicialização — consultar logs da aplicação e do backend, verificar as versões do manifesto, o status de migrations, a disponibilidade de espaço e a comunicação do bootstrap.
- Conversão — correlacionar pelo identificador da tentativa. Conferir indisponibilidade da origem, timeout, validação do destino e espaço livre antes de tentar de novo.
- Empacotamento — confirmar que Java, JAR e binários são encontrados fora do ASAR, que uma VM limpa carrega o SQLite nativo e que o fechamento encerra toda a árvore de processos.
- Consultar [o plano](./plan.md), [o modelo](./data-model.md) e [os contratos](./contracts/) para diagnósticos por camada.
