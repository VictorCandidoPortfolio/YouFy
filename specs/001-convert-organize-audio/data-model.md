# Modelo de dados do YouFy

O domínio distingue prévias de importação, tentativas de conversão, resultados e registros visíveis no histórico. Datas persistidas usam UTC. Identificadores de tarefas, resultados e referências temporárias usam UUID opaco. Os nomes abaixo descrevem o modelo lógico, sem DDL.

## Entidades e relações

| Entidade | Dados e relações | Vida útil e restrições |
| --- | --- | --- |
| Conteúdo de origem | Identidade canônica do vídeo do YouTube, URL canônica, título, imagem de prévia, duração em milissegundos, canal e informações disponíveis de qualidade e metadados | A identidade usa o identificador do vídeo, inclusive quando descoberto em playlists. Uma URL inválida ou vídeo indisponível é um resultado de importação, sem criar tarefa. |
| Sessão de importação | Identificador temporário, itens encontrados, playlist e posição quando aplicável, diagnósticos por entrada e conjunto de selecionáveis | Dados de trabalho com duração limitada. Ordenação preserva a posição de entrada ou playlist. A deduplicação compara identidades canônicas na sessão. A seleção final é validada ao criar tarefas. |
| Configuração de conversão | Qualidade de saída, início e fim opcionais, título, artista, álbum, gênero, ano, número da faixa, referência à capa, destino validado, nome personalizado e organização por artista/álbum | Retrato imutável copiável para outra tentativa. Ambos os limites de recorte são definidos juntos, com zero menor ou igual ao início, início menor que fim e fim limitado pela duração. Valores ausentes de metadados permanecem ausentes. |
| Capa preparada | Identificador opaco, tipo identificado, dimensões, referência local ou imagem original autorizada, data e vínculos às tentativas | Binário fora do banco. A capa local necessária a uma tentativa recuperável fica em área de dados própria, distinta dos temporários de execução. Remoção após expiração de prévia ou fim do último vínculo elegível. |
| Tarefa de conversão | Identificador, retratos de origem e parâmetros, estado, progresso, versão monotônica, datas de criação/início/fim, erro público opcional, vínculo opcional à tentativa anterior e ao resultado | Uma linha por tentativa. Repetir falha cria nova tentativa com novo identificador e mantém a anterior consultável. A referência à origem é imutável. Uma tentativa anterior só pode originar uma repetição direta; nova falha pode ser repetida a partir da nova tentativa. |
| Publicação pendente | Tarefa, fase interna, local de preparação e destino, identificador do arquivo preparado e evidência de propriedade, datas | Registro operacional usado para reconciliar banco e disco. Emissão em transação curta antes da publicação. O nome de destino resolve dentro da pasta autorizada e não representa uma autorização de sobrescrita. |
| Resultado de áudio | Identificador, tarefa, caminho final, data, tamanho e referência de verificação | No máximo um por tentativa. O MP3 determina a presença física. Arquivo ausente não invalida o histórico e impede exportação. Nenhum binário de áudio no banco. |
| Registro de histórico | Visibilidade do registro da tentativa, origem, data, configuração, estado e localização opcional do resultado | Visão baseada nos retratos da tarefa e no resultado. Excluir o registro remove sua presença nas consultas e na identificação por conversão anterior, preservando o arquivo e a integridade de vínculos operacionais. |
| Preferências | Linha única com qualidade padrão, pasta padrão e máximo simultâneo | Máximo inteiro dentro dos limites aprovados no plano. Atualização não altera os retratos das conversões já criadas. |

Valores de ano e número da faixa são validados no domínio quando presentes. Título, nome de arquivo e metadados são dados distintos. Caminhos retornados na API são informativos; operações sobre resultados usam identificadores opacos e revalidam a localização. Organização por artista ou álbum usa apenas níveis disponíveis. A exclusão de histórico não dispara operações no sistema de arquivos.

## Estado e invariantes da fila

| Origem | Próximo estado | Condição |
| --- | --- | --- |
| Nova | `PENDING` | Submissão válida, configuração capturada e persistida. |
| `PENDING` | `PROCESSING` | Worker assume a tarefa por transição condicional com capacidade disponível. |
| `PENDING` | `CANCELLED` | Cancelamento vence a aquisição. Nenhum processo deve ser iniciado. |
| `PROCESSING` | `COMPLETED` | Publicação reconciliada, resultado gravado e processo encerrado. |
| `PROCESSING` | `FAILED` | Erro isolado, colisão, falha ao publicar ou interrupção recuperada sem prova de conclusão. |
| `PROCESSING` | `CANCELLED` | Cancelamento vence o início da publicação; encerra a árvore de processos, limpa os temporários e finaliza sem resultado. |

Estados terminais são imutáveis. Progresso está entre 0 e 100 e é monotônico por tentativa; 100 representa conclusão. Datas de fim e erros devem refletir o estado efetivo. Atualizações concorrentes de progresso, estado e aquisição usam versão e estado esperado, com publicação do novo retrato depois do commit.

A disputa entre cancelamento e publicação ocorre antes da operação de disco. Uma decisão condicional e persistida reserva o desfecho interno. Quando o cancelamento vence, a publicação fica proibida e `CANCELLED` só é exibido após o fim do processamento. Quando a publicação vence, pedidos concorrentes recebem o estado efetivo sem marcar o resultado como cancelado. A falha da publicação ainda pode resultar em `FAILED`. Fases internas não ampliam o conjunto de estados públicos.

## Consistência com arquivos e recuperação

1. Gerar o áudio em área temporária privada da tarefa. Aplicar e verificar as permissões restritivas dos temporários e intermediários antes de gravar conteúdo. Se a proteção não puder ser estabelecida, falhar de forma controlada. Preparar o candidato a publicação no mesmo volume do destino; manter um registro durável da intenção e da identidade física verificável do candidato antes da publicação.
2. No Windows, qualificar NTFS com um hard link do candidato fechado, no mesmo volume, para o destino. A primitiva deve falhar se o nome já existir. Preservar a identidade do candidato até a confirmação durável. Em destinos graváveis sem suporte qualificado, informar a incompatibilidade antes do processamento e orientar a escolha de outra pasta. Para destino sem escrita, bloquear com erro de permissão. Outros sistemas de arquivos podem ser admitidos após qualificação equivalente.
3. Confirmar a publicação e gravar o resultado com a transição terminal em transação curta. Limpar apenas temporários e artefatos cuja propriedade pelo YouFy esteja demonstrada.
4. Na inicialização, reconciliar intenções pendentes antes de liberar workers. Com prova de que o destino contém o candidato da tarefa e verificação íntegra, confirmar resultado e concluir. Sem prova, preservar o arquivo encontrado, registrar falha e permitir repetição explícita. Caminho coincidente ou igualdade de metadados isolada não prova propriedade.
5. No encerramento normal, preservar pendentes e cancelar tarefas ativas quando o cancelamento vencer a publicação. Na inicialização seguinte, liberar pendentes preservadas. Para tarefas que estavam em processamento durante uma interrupção inesperada, aplicar a reconciliação anterior; sem publicação verificável, finalizar como falha recuperável. A retomada não continua o download ou a conversão anterior. Cancelamentos aceitos e ainda pendentes de finalização são reconciliados sem criar saídas.

## Persistência e índices

- O Flyway é responsável por constraints, índices e evolução de esquema. O Hibernate valida o esquema e o modelo de escrita usa transações breves; subprocessos, operações demoradas e transmissões ficam fora delas.
- Nas conexões, habilitar chaves estrangeiras e timeout de espera; validar WAL no arquivo local durante os testes de integração. Operações de escrita concorrentes têm espera limitada e aquisição condicional. A instância desktop é única e o backend possui trava própria na área de dados.
- Usar chave primária em identificadores; referências de tarefa, tentativa anterior e resultado com integridade referencial; unicidade de resultado por tarefa e de repetição direta por tentativa. Restringir estados, progresso, datas, coerência de resultado/estado e configurações conforme aplicável.
- Indexar fila por estado e ordem estável de criação, histórico por visibilidade, data e estado, e busca por conversão anterior por identidade canônica, estado e visibilidade. Empates na ordenação são resolvidos pelo identificador. Busca por trecho de título ou origem pode usar varredura no volume pessoal inicial; medir antes de adicionar indexação textual.
- Não manter referências a prévias descartáveis em tarefas persistentes; materializar os dados necessários de origem e configuração antes de enfileirar. A busca de arquivos ausentes consulta o disco no momento de uso.

## Rastreabilidade

| Requisitos | Partes do modelo |
| --- | --- |
| RF-001 a RF-003, RNF-002 | Conteúdo, sessão de importação, validação e deduplicação |
| RF-004 a RF-008 | Configuração de conversão e capa |
| RF-009, RF-010, RF-014, RF-017, RNF-003 | Estado, controle concorrente, preferências, recuperação e limpeza |
| RF-011 a RF-014, RNF-004 | Resultado, publicação pendente, limites de escrita e recuperação |
| RF-015, RF-016, RNF-001 | Histórico, identidade canônica e persistência local |
| RF-018 | Estado e progresso da tarefa usados pela interface |
