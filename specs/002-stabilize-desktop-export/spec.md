# Especificação funcional — Estabilidade e exportação no YouFy v0.1.3

**Branch atual** — `main`, sem criação de branch nesta etapa.

**Criada em** — 2026-12-23

**Status** — Pronta para esclarecimento ou planejamento.

**Descrição** — Incremento sobre o YouFy v0.1.2 para execução confiável no Windows, diagnóstico de importação e conversão, recortes independentes, confirmação coletiva de qualidade e exportação definida antes do enfileiramento.

## Esclarecimentos

### Sessão 2026-12-23

- Q: Se o tamanho real do ZIP ultrapassar o limite somente após as conversões, qual recuperação o YouFy deverá oferecer? → A: Permitir mudar explicitamente para arquivos individuais, escolhendo o destino e reutilizando os áudios disponíveis.
- Q: Depois que um ZIP parcial for exportado com sucesso, o que deverá acontecer com as faixas que ficaram de fora? → A: Encerrar o lote como exportação parcial. Novas tentativas das faixas excluídas formam outro envio, com nova escolha de exportação.

## Cenários de uso e testes

### HU-013-01 — Instalar e abrir com as proteções do Windows ativas (P1)

Como usuário, quero instalar, atualizar e abrir o YouFy com as proteções do Windows ativas, preservando meus dados e recebendo uma explicação acionável quando houver impedimento.

**Justificativa da prioridade** — A execução do aplicativo e de suas dependências condiciona os demais fluxos.

**Teste independente** — Instalar em ambientes Windows limpos com Smart App Control ativo, abrir o aplicativo e executar uma conversão autorizada. Em ambiente separado, atualizar uma instalação v0.1.2 com dados conhecidos.

**Cenários de aceitação**

1. **Given** uma instalação limpa em ambiente Windows qualificado com Smart App Control ativo, **When** o usuário instala e abre a v0.1.3, **Then** o instalador, o aplicativo e os componentes necessários executam sem exigir redução das proteções do sistema.
2. **Given** uma instalação v0.1.2 com histórico, preferências e arquivos, **When** o usuário atualiza para a v0.1.3, **Then** esses dados permanecem acessíveis e nenhuma exportação antiga começa automaticamente.
3. **Given** uma dependência ausente, uma falha comum de inicialização ou evidência de bloqueio de segurança, **When** a inicialização falha, **Then** a mensagem identifica a categoria comprovável, informa uma ação segura e registra diagnóstico persistente. Quando a causa não for determinável, apresenta falha de causa não determinada.
4. **Given** uma biblioteca nativa rejeitada pelo sistema, **When** o aplicativo não consegue disponibilizar a persistência, **Then** preserva os dados e informa o impedimento, sem criar silenciosamente uma biblioteca vazia de substituição.

### HU-013-02 — Entender e recuperar falhas de importação e conversão (P1)

Como usuário, quero distinguir a etapa e a natureza de uma falha para decidir se devo corrigir uma entrada, aguardar ou tentar novamente.

**Justificativa da prioridade** — As mensagens genéricas atuais impedem recuperação orientada e diagnóstico das falhas relatadas.

**Teste independente** — Induzir cada categoria de falha com conteúdo controlado e verificar mensagem, registro persistente, recuperação e isolamento das demais operações.

**Cenários de aceitação**

1. **Given** falhas controladas de rede, timeout, origem indisponível, formato incompatível, extração, conversão e armazenamento, **When** cada operação termina, **Then** a categoria e a etapa correspondem à evidência disponível e a mensagem oferece orientação compreensível.
2. **Given** uma importação que falha antes de existir tarefa de conversão, **When** o diagnóstico é consultado, **Then** ele está associado à operação e ao item afetado. Após enfileiramento, os diagnósticos identificam também a tarefa e o lote, quando houver.
3. **Given** uma falha transitória ou uma condição corrigida, **When** o usuário tenta novamente, **Then** a tentativa é rastreável à anterior, preserva a configuração aprovada e não duplica execução ou arquivo definitivo.
4. **Given** uma ferramenta bloqueada ou indisponível, **When** a importação falha, **Then** o conteúdo não é classificado como indisponível por essa razão.
5. **Given** uma falha sem evidência suficiente, **When** ela é apresentada, **Then** o sistema registra causa não determinada sem atribuir uma hipótese como fato, e os outros itens continuam sendo processados.

### HU-013-03 — Definir livremente os limites do recorte (P2)

Como usuário, quero preencher início e fim independentemente para converter o trecho desejado com menos campos obrigatórios.

**Justificativa da prioridade** — Remove uma restrição do formulário e da validação que limita um fluxo já existente.

**Teste independente** — Converter uma fonte de duração conhecida com as quatro combinações de preenchimento e comparar os trechos produzidos.

**Cenários de aceitação**

1. **Given** duração conhecida D, **When** ambos os campos estão ausentes, **Then** a conversão utiliza o áudio integral.
2. **Given** 0 ≤ início < D e fim ausente, **When** o usuário confirma a conversão, **Then** o intervalo vai do início informado até D.
3. **Given** início ausente e 0 < fim ≤ D, **When** o usuário confirma, **Then** o intervalo vai de zero até o fim informado.
4. **Given** 0 ≤ início < fim ≤ D, **When** ambos estão presentes, **Then** somente esse intervalo é convertido.
5. **Given** valor negativo, não numérico, não finito, início igual ou superior ao fim efetivo, ou limite superior a D, **When** a configuração é validada, **Then** o item não pode ser enfileirado e o campo incorreto é identificado.
6. **Given** duração desconhecida, **When** o usuário informa algum limite, **Then** o recorte fica impedido até obter duração confiável. O áudio integral continua sujeito às validações existentes.

### HU-013-04 — Confirmar avisos de qualidade em conjunto (P2)

Como usuário, quero confirmar individualmente ou em conjunto os avisos das faixas para manter a qualidade escolhida sem ações repetitivas.

**Justificativa da prioridade** — Reduz o trabalho de revisão de lotes preservando a decisão explícita sobre a qualidade.

**Teste independente** — Revisar três faixas com avisos, alternar controles individuais e coletivo e alterar uma configuração que afete o aviso.

**Cenários de aceitação**

1. **Given** pelo menos duas faixas selecionadas e elegíveis exigindo confirmação, **When** a prévia é exibida, **Then** um card permite manter a qualidade escolhida em todas, além dos controles individuais.
2. **Given** nenhuma, algumas ou todas essas faixas confirmadas, **When** o card é exibido, **Then** o controle coletivo representa respectivamente desmarcado, parcial ou marcado.
3. **Given** o controle coletivo, **When** o usuário marca ou desmarca todas, **Then** somente as confirmações das faixas selecionadas e elegíveis com aviso são atualizadas, sem alterar as qualidades.
4. **Given** confirmações existentes, **When** uma mudança altera a qualidade, a informação da fonte ou o aviso que exige confirmação de uma faixa, **Then** sua confirmação é invalidada e o estado coletivo é recalculado.
5. **Given** faixa recém-selecionada com aviso, **When** ela entra na revisão, **Then** exige confirmação própria ou nova ação coletiva. Uma confirmação anterior não autoriza automaticamente novos avisos.

### HU-013-05 — Receber os MP3 individuais automaticamente (P1)

Como usuário, quero escolher o modo individual antes da fila e receber cada MP3 após sua conversão, com o nome e a organização definidos.

**Justificativa da prioridade** — Estabelece o fluxo padrão da fila e reutiliza o comportamento de publicação existente.

**Teste independente** — Enfileirar três faixas no modo individual, induzir uma falha e verificar os arquivos, nomes, organização e estados das duas conversões bem-sucedidas.

**Cenários de aceitação**

1. **Given** o modo individual e um destino aprovado, **When** uma conversão é bem-sucedida, **Then** o MP3 é publicado automaticamente uma única vez com a personalização definida.
2. **Given** colisão de nome ou destino indisponível, **When** a publicação é tentada, **Then** o arquivo preexistente é preservado, a falha de exportação é diferenciada da conversão e o áudio recuperável permite nova tentativa sem reconversão.
3. **Given** uma faixa falha, **When** outras terminam, **Then** as demais são publicadas independentemente.

### HU-013-06 — Receber um ZIP do lote e recuperar exportações (P1)

Como usuário, quero definir o ZIP antes de converter, acompanhar seu resultado e recuperar falhas sem repetir conversões já disponíveis.

**Justificativa da prioridade** — Completa a mudança central de exportação, incluindo integridade, retenção e recuperação.

**Teste independente** — Preparar um lote com destino e nome de ZIP, converter, induzir falhas parciais e de publicação, reiniciar e verificar recuperação e conteúdo do arquivo final.

**Cenários de aceitação**

1. **Given** modo ZIP com pasta e nome válidos, **When** todas as faixas do lote terminam com sucesso, **Then** um único ZIP é gerado e publicado automaticamente com todas as faixas, sem publicação adicional de MP3 definitivos.
2. **Given** quantidade acima de 100 arquivos ou tamanho que comprovadamente excede o limite de exportação, **When** o usuário prepara o lote, **Then** o envio nesse modo é impedido com explicação. Estimativa incerta é identificada como estimativa e o limite é novamente verificado antes da exportação.
3. **Given** faixas com falha ou canceladas e outras disponíveis, **When** o lote atinge um ponto de decisão, **Then** aguarda ação do usuário para tentar novamente as faixas com falha ou gerar ZIP parcial, exibindo a relação de inclusões e exclusões.
4. **Given** confirmação explícita de ZIP parcial com ao menos uma faixa disponível, **When** a exportação termina com sucesso, **Then** o arquivo contém exatamente as faixas confirmadas, o resultado registra quais ficaram de fora e o lote é encerrado como exportação parcial. Novas tentativas das faixas excluídas formam outro envio, com nova escolha de exportação e vínculo com as tentativas anteriores, preservando o ZIP já publicado.
5. **Given** nenhuma faixa disponível, **When** o lote termina, **Then** não produz ZIP vazio e oferece as ações de recuperação aplicáveis.
6. **Given** ZIP falha após as conversões, **When** o usuário tenta novamente a exportação, **Then** reutiliza os áudios ainda disponíveis, sem reconversão e sem sobrescrita silenciosa.
7. **Given** interrupção durante conversão, geração ou publicação do ZIP, **When** o aplicativo reinicia, **Then** recupera os estados e arquivos disponíveis, reconcilia um resultado possivelmente já publicado e impede duplicação. Uma autorização de destino inválida exige nova escolha ou autorização.
8. **Given** ZIP publicado com sucesso, **When** a conclusão é confirmada, **Then** libera os temporários próprios sem remover arquivos necessários a outra operação ainda ativa ou recuperável.
9. **Given** o usuário cancela a exportação em andamento, **When** o cancelamento é efetivado, **Then** nenhum ZIP incompleto é apresentado como resultado definitivo e os áudios disponíveis permanecem recuperáveis até exportação ou descarte autorizado.
10. **Given** tamanho real acima do limite do ZIP identificado após as conversões, **When** o usuário escolhe recuperar por arquivos individuais e aprova o destino, **Then** os áudios disponíveis são publicados individualmente sem reconversão, preservando nomes, organização e proteção contra sobrescrita. A mudança exige decisão explícita e fica registrada no lote.

### HU-013-07 — Acompanhar e limpar a fila (P2)

Como usuário, quero visualizar primeiro os envios recentes, acompanhar conversão e exportação e remover da lista itens encerrados sem perder histórico ou resultados.

**Justificativa da prioridade** — Ajusta a fila ao fluxo de exportação antecipada e à utilização prolongada.

**Teste independente** — Combinar tarefas pendentes, em processamento, exportadas e recuperáveis, limpar a lista e reiniciar o aplicativo.

**Cenários de aceitação**

1. **Given** tarefas enviadas em momentos diferentes, **When** a fila é exibida ou atualizada, **Then** aparecem da mais recente para a mais antiga pela data de envio, preservando a ordem interna de processamento e a estabilidade de empates.
2. **Given** tarefas concluídas, **When** o usuário navega ou reinicia, **Then** continuam visíveis até limpeza explícita, com estados de conversão e exportação identificáveis.
3. **Given** tarefas pendentes ou em processamento, **When** o usuário aciona Limpar lista, **Then** elas permanecem visíveis e continuam seu ciclo normal.
4. **Given** apenas itens encerrados com resultados exportados ou sem recursos recuperáveis, **When** o usuário limpa, **Then** eles deixam a lista também após reinício, preservando histórico e arquivos definitivos.
5. **Given** algum item encerrado com resultado não exportado ou recuperável que seria perdido, **When** o usuário limpa, **Then** recebe a relação afetada e confirma o descarte. Cancelar mantém itens e recursos.
6. **Given** um lote com conversão, exportação ou nova tentativa em andamento, **When** há limpeza, **Then** os itens necessários a esse trabalho e seus recursos são preservados.

### HU-013-08 — Recuperar resultados anteriores à atualização (P1)

Como usuário, quero continuar acessando resultados antigos e concluir exportações pendentes sem perder dados na atualização.

**Justificativa da prioridade** — A mudança de fluxo precisa manter o uso dos dados existentes.

**Teste independente** — Atualizar um perfil v0.1.2 contendo arquivos existentes e ausentes, tarefas interrompidas e resultados ainda sujeitos a exportação manual.

**Cenários de aceitação**

1. **Given** resultados v0.1.2 disponíveis, **When** o usuário abre a v0.1.3, **Then** histórico, preferências e arquivos são preservados e não são criadas cópias ou exportações automáticas retroativas.
2. **Given** resultado anterior que ainda necessita de exportação manual, **When** o usuário acessa a recuperação de resultados anteriores pelo histórico, **Then** pode concluir a exportação individual ou ZIP permitida pelos arquivos disponíveis, sem introduzir os botões tradicionais de salvar e exportar na fila normal.
3. **Given** arquivo antigo ausente ou alterado de forma incompatível com sua identificação, **When** a recuperação é solicitada, **Then** informa a indisponibilidade, preserva o registro e não promete exportação sem obter novamente o conteúdo.

### Casos extremos

- Recorte com início zero, fim igual à duração, valores com milissegundos, campos em branco, duração alterada na revisão e intervalos de duração zero.
- Qualidade desconhecida na origem, combinação de avisos diferentes, desmarcação de faixa e alteração durante prévia ainda em processamento. Validação desatualizada não pode autorizar o envio.
- ZIP com nomes de faixa iguais, nomes reservados, organização por artista e álbum, destino removível desconectado, volume incompatível e perda de permissão após seleção.
- Tamanho final só conhecido após conversão, 100 e 101 faixas, arquivo acima de 2 GiB, espaço insuficiente e concorrência entre lotes e exportações manuais.
- Lote com todos os itens cancelados, uma conversão falha, cancelamento durante publicação e queda após criação do resultado antes da confirmação persistente.
- Reinício com temporários recuperáveis, arquivos intermediários ausentes ou inválidos, nova tentativa simultânea e repetição de notificações de conclusão.
- Limpeza durante mudança de estado, item de lote compartilhando recursos com exportação ativa e cancelamento da confirmação de descarte.
- Máquina sem confiança no executável, instalador ou dependência nativa, inclusive falha antes que o aplicativo consiga exibir sua própria mensagem.

## Requisitos

### Requisitos funcionais

Os identificadores RF-013-* pertencem exclusivamente a este incremento. A referência base é a [especificação anterior](../001-convert-organize-audio/spec.md).

| ID | Requisito verificável | História | Rastreabilidade base |
| --- | --- | --- | --- |
| RF-013-001 | Instalar, atualizar e executar o conjunto distribuído em Windows qualificado com Smart App Control ativo, sem exigir desativação de segurança. Investigar separadamente o bloqueio relatado de SQLite JDBC e os bloqueios confirmados de executável e instalador. | HU-013-01 | RNF-001, RNF-004 |
| RF-013-002 | Distinguir bloqueio de segurança comprovado, dependência indisponível e falha de inicialização. Registrar causa não determinada quando faltar evidência. Documentar a recuperação segura também para impedimentos anteriores à abertura da interface. | HU-013-01 | RF-018, RNF-004 |
| RF-013-003 | Qualificar a combinação distribuída de yt-dlp, Deno, FFmpeg, FFprobe e SQLite JDBC, incluindo componentes nativos, e registrar versões, procedência e evidências de execução no Windows alvo. | HU-013-01, HU-013-02 | RF-001, RF-004, RNF-001 |
| RF-013-004 | Avaliar confiança e assinatura digital do instalador, executável e dependências afetadas, com decisão justificada e comprovação em ambiente protegido antes da distribuição. Preservar SQLite, salvo justificativa e aprovação explícita para mudança. | HU-013-01 | RNF-001, RNF-004 |
| RF-013-005 | Identificar separadamente rede, timeout, origem indisponível, ausência de formato compatível, extração, conversão e armazenamento. Manter categorias próprias para bloqueio de segurança e ferramenta indisponível. | HU-013-02 | RF-003, RF-010 |
| RF-013-006 | Persistir diagnóstico com identificação da operação e do item, tarefa e lote quando existentes, etapa, data, categoria estável, ferramenta e versão quando envolvidas, resultado de execução disponível e condição de nova tentativa. | HU-013-02 | RF-010, RF-015 |
| RF-013-007 | Exibir orientação compreensível e sanitizar diagnósticos, limitando tamanho e retenção. Excluir credenciais, parâmetros sensíveis de URLs e saídas brutas sem tratamento. Manter limites e validações de origem, processos e arquivos. | HU-013-02 | RNF-002–004 |
| RF-013-008 | Permitir nova tentativa de falhas transitórias ou após correção de condições, com vínculo entre tentativas e prevenção de duplicação. Entrada inválida exige correção antes de reenviar. | HU-013-02 | RF-010 |
| RF-013-009 | Tornar início e fim opcionais e independentes. Ausências significam zero e duração final respectivamente. Exigir 0 ≤ início efetivo < fim efetivo ≤ duração para recortes e informar a regra na interface. | HU-013-03 | Substitui a restrição de par em RF-005 |
| RF-013-010 | Oferecer card de confirmação coletiva para pelo menos duas faixas selecionadas e elegíveis com aviso, preservando confirmação individual e estados marcado, desmarcado e parcial. Nunca alterar automaticamente a qualidade. | HU-013-04 | RF-006 |
| RF-013-011 | Invalidar confirmações e prévias afetadas por mudanças relevantes e exigir confirmação de novos avisos antes do envio. Alterações sem efeito sobre o aviso não invalidam confirmações independentes. | HU-013-04 | RF-006, RNF-002 |
| RF-013-012 | Definir antes do enfileiramento o modo individual ou ZIP e fixar a configuração aprovada para as tarefas e o lote. Novas preferências não alteram envios já aceitos. Se o tamanho real ultrapassar o limite do ZIP após as conversões, permitir mudança explícita para arquivos individuais com destino aprovado, preservando o registro da configuração original e da recuperação. | HU-013-05, HU-013-06 | RF-004, RF-011, RF-017 |
| RF-013-013 | No modo individual, publicar cada MP3 após sucesso usando destino, nome e organização definidos, reutilizando a publicação existente e evitando cópias adicionais. | HU-013-05 | RF-004, RF-011, RF-012 |
| RF-013-014 | No modo ZIP, vincular as faixas a um lote, escolher pasta e nome previamente e publicar automaticamente o ZIP quando todas as faixas tiverem sucesso. Não publicar MP3 definitivos adicionalmente sem solicitação explícita. | HU-013-06 | Altera RF-004, RF-012 |
| RF-013-015 | Aplicar ao ZIP os limites existentes de até 100 arquivos distintos, teto de 2 GiB com reserva operacional existente e uma geração simultânea. Limitar recursos agregados, avisar limites conhecidos antes do envio e revalidar tamanho real antes da publicação. Se o tamanho real exceder o limite após as conversões, oferecer publicação individual dos áudios disponíveis, com escolha explícita de destino e sem reconversão. | HU-013-06 | RF-012, RNF-003 |
| RF-013-016 | Aguardar decisão diante de falhas parciais ou cancelamentos de faixas. Permitir novas tentativas das falhas ou ZIP parcial explicitamente autorizado, com relação persistente dos itens incluídos e excluídos. Não gerar ZIP vazio. Após publicar o ZIP parcial com sucesso, encerrar o lote como exportação parcial. Novas tentativas das excluídas formam outro envio com nova escolha de exportação e rastreabilidade às tentativas anteriores, preservando o resultado parcial publicado. | HU-013-06 | Altera a exigência anterior de todos os resultados disponíveis |
| RF-013-017 | Separar o resultado da conversão do resultado da exportação. Permitir repetir exportação individual ou ZIP com áudios disponíveis, sem reconverter e sem alterar a origem de uma tentativa concluída. | HU-013-05, HU-013-06 | RF-009, RF-010, RF-015 |
| RF-013-018 | Persistir modo, composição e estado do lote, configuração de destino, resultados disponíveis e intenção de recuperação. Reconciliar publicação após interrupção, evitar duplicação e pedir nova autorização quando necessária. | HU-013-06 | RF-009, RF-015, RNF-004 |
| RF-013-019 | Manter intermediários privados enquanto necessários à conversão ou exportação recuperável, sob orçamento de recursos. Liberá-los após exportação concluída ou descarte confirmado, preservando recursos referenciados por operações ativas. Falta de proteção exigida impede a operação. | HU-013-05, HU-013-06, HU-013-07 | Refina RF-014, RNF-003–004 |
| RF-013-020 | Preservar arquivos existentes em colisão ou falha. Oferecer outro nome ou destino e nova tentativa sem exigir reconversão dos áudios disponíveis. | HU-013-05, HU-013-06 | RF-011, RF-013 |
| RF-013-021 | Ordenar visualmente a fila por envio decrescente, manter estados e tarefas concluídas após navegação e reinício, preservando o agendamento interno. | HU-013-07 | RF-009, RF-018 |
| RF-013-022 | Remover da fila normal os controles tradicionais de salvar individualmente e exportar ZIP. Manter acompanhamento, cancelamento e novas tentativas, incluindo ações de recuperação contextual da exportação. | HU-013-07 | Altera a apresentação de RF-012, preserva RF-010 |
| RF-013-023 | Limpar a lista de itens encerrados de forma persistente, preservando pendentes, ativos, histórico e arquivos definitivos. Exigir confirmação informada antes de descartar recursos recuperáveis e revalidar os itens afetados antes de efetivar a limpeza. | HU-013-07 | RF-009, RF-013, RF-015 |
| RF-013-024 | Preservar histórico, preferências, arquivos e configurações antigas durante atualização. Fornecer recuperação manual de resultados anteriores pelo histórico e não criar exportações automáticas retroativas. | HU-013-08 | RF-012, RF-015–017 |
| RF-013-025 | Manter no histórico a distinção entre conversão e exportação, identificando o resultado definitivo individual ou ZIP e a participação de cada faixa. Limpar a fila não remove esses vínculos. | HU-013-06, HU-013-08 | RF-015, RF-016 |

### Entidades principais

- **Diagnóstico de operação** — Evidência persistente de falha ou execução relevante, com etapa, categoria, momento e vínculos com operação, item, tarefa, lote e ferramenta aplicáveis.
- **Configuração de conversão** — Mantém qualidade, metadados, capa e organização existentes, admitindo limites independentes de recorte e vínculo com o modo de exportação aprovado.
- **Confirmação de qualidade** — Decisão sobre o aviso vigente de uma faixa. O estado coletivo é derivado das confirmações válidas da seleção atual.
- **Lote de exportação** — Conjunto fixado no envio, modo, destino autorizado, nome do ZIP quando aplicável, participantes, decisões sobre parcialidade e resultado. Enquanto o lote estiver aberto, relaciona tentativas posteriores à faixa original sem duplicar sua inclusão. A publicação bem-sucedida de ZIP parcial encerra o lote. Tentativas posteriores das faixas excluídas pertencem a outro envio, mantendo a rastreabilidade ao anterior.
- **Resultado de conversão recuperável** — Áudio validado disponível para publicação ou composição de ZIP, com identidade, integridade, tamanho e operações que ainda dependem dele.
- **Resultado de exportação** — Arquivo definitivo individual ou ZIP, estado próprio, localização, participantes incluídos e excluídos e vínculo com o histórico.
- **Visibilidade na fila** — Estado persistente de apresentação independente da existência do histórico e dos arquivos.

## Critérios de sucesso

### Resultados mensuráveis

- **CS-013-001** — Em pelo menos dois ambientes Windows 11 x64 distintos e suportados, ambos com Smart App Control ativo, concluir instalação limpa, abertura e uma conversão autorizada em cada um sem desativar proteções. Em um ambiente adicional com v0.1.2, concluir atualização preservando 100% da amostra de dados e arquivos.
- **CS-013-002** — Classificar corretamente 100% dos casos controlados das categorias de falha exigidas, associá-los à operação ou tarefa correta e recuperar seus diagnósticos após reinício. Nenhum caso expõe credenciais ou dados sensíveis previstos na amostra.
- **CS-013-003** — Produzir corretamente as quatro combinações de recorte em uma fonte conhecida, com diferença máxima de 0,5 segundo em relação à duração esperada, e rejeitar todos os intervalos inválidos da matriz de teste.
- **CS-013-004** — Em uma seleção com três avisos, confirmar ou desconfirmar todos em uma ação e representar corretamente os três estados coletivos. Toda alteração relevante invalida a confirmação afetada antes do enfileiramento.
- **CS-013-005** — Exportar três MP3 individuais e um lote separado com três faixas em ZIP, mantendo nomes e organização aprovados. O lote ZIP não deixa MP3 definitivos adicionais nem intermediários dispensáveis após sucesso.
- **CS-013-006** — Em testes de falha parcial, cancelamento, colisão e interrupção antes e depois da publicação, preservar 100% dos arquivos preexistentes, informar exatamente os participantes de cada ZIP parcial e repetir exportações usando os áudios disponíveis sem reconversão ou duplicação. Após sucesso do ZIP parcial, verificar o encerramento do lote e a criação de outro envio com nova escolha de exportação para tentativas posteriores das excluídas, preservando o ZIP anterior.
- **CS-013-007** — Rejeitar antecipadamente lotes de 101 arquivos no modo ZIP, aceitar a seleção de 100 dentro dos demais limites e nunca exceder uma geração simultânea. Resultados que ultrapassem o teto real não são publicados como ZIP válido. No caso de excesso identificado após conversão, publicar todos os áudios disponíveis individualmente após escolha explícita e aprovação do destino, sem reconverter.
- **CS-013-008** — Após limpar uma fila de teste e reiniciar, todos os itens elegíveis confirmados continuam ocultos, todos os pendentes e ativos permanecem acompanháveis e 100% do histórico e dos arquivos definitivos da amostra são preservados.
- **CS-013-009** — A matriz de regressão das funcionalidades anteriores fora das mudanças explícitas apresenta zero falhas. Os fluxos de recuperação de resultados antigos não iniciam exportações por conta própria.

## Premissas

### Escopo e regras adotadas

- Aplicação desktop pessoal e local. Permanecem as origens autorizadas e restrições da especificação anterior. Este incremento não amplia origens nem permite contornar controles de acesso.
- A [constituição](../../.specify/memory/constitution.md) rege este documento. O [plano anterior](../001-convert-organize-audio/plan.md) e os [contratos atuais](../001-convert-organize-audio/contracts/README.md) são referências de compatibilidade. A seleção das soluções técnicas e a revisão desses contratos pertencem ao planejamento.
- As regras deste incremento prevalecem nos pontos explicitamente alterados. A retenção de intermediários recuperáveis e o ZIP parcial autorizado substituem as regras anteriores de limpeza imediata e de disponibilidade obrigatória de todos os participantes nesses fluxos.
- O modo individual é a seleção inicial para novos envios, mantendo o comportamento de publicação existente. Um envio usa um modo único, escolhido explicitamente e apresentado na revisão.
- A estrutura interna do ZIP respeita nomes e organização por artista e álbum definidos antes do envio, com nomes relativos, únicos e seguros. Colisões internas recebem diferenciação determinística informada na revisão ou no resultado.
- Intermediários recuperáveis não expiram silenciosamente. Quando o orçamento de armazenamento impedir novas operações, solicitar exportação ou descarte informado. Não ampliar os limites existentes para acomodar retenção.
- Conversões interrompidas continuam exigindo nova tentativa conforme o comportamento existente. Recuperar o lote não equivale a retomar automaticamente download interrompido. Uma exportação ainda autorizada com todos os áudios íntegros pode continuar após reconciliação, sem duplicar o resultado.
- O histórico é o ponto de entrada da recuperação de resultados anteriores. Os controles manuais existentes do histórico permanecem disponíveis quando os arquivos necessários existirem.
- Enquanto o lote estiver aberto, uma tentativa de reconversão vincula-se à faixa original do lote. O ZIP contém uma versão bem-sucedida por participante escolhido, sem incluir tentativas falhas ou duplicadas. Após publicação bem-sucedida de ZIP parcial, tentativas das faixas excluídas formam outro envio e exigem nova escolha de exportação.

### Evidências da investigação e incertezas

| Classificação | Constatação | Consequência para a v0.1.3 |
| --- | --- | --- |
| Confirmado | Eventos 3077 do Windows registraram bloqueio de YouFy.exe nas tentativas de validação da v0.1.2 e bloqueios do instalador anterior. | Qualificar separadamente instalador, aplicativo e dependências. Não atribuir todos os eventos ao mesmo arquivo ou versão. |
| Confirmado | Foram encontradas DLLs SQLite JDBC sem assinatura em diretórios temporários. O bloqueio específico da DLL não foi corroborado por evento correspondente na consulta realizada. | Tratar o bloqueio da DLL como relato a reproduzir, preservando a evidência da ausência de assinatura. |
| Confirmado | O pacote investigado contém yt-dlp 2026.12.12, Deno 2.9.9, FFmpeg/FFprobe n9.1-55-g7b14643730-20261220 e SQLite JDBC 3.55.0.0. | Usar como linha de base investigada, sem impor essas versões à v0.1.3 ou declarar compatibilidade completa. |
| Confirmado | A importação agrupa falhas em indisponibilidade e a fila perde distinções de erros de extração no resultado genérico. | Preservar categoria e etapa nos diagnósticos e na comunicação com o usuário. |
| Hipótese | Bloqueio do extrator, ausência de formato elegível, falha de execução JavaScript, mudança na origem, rede, restrição do proxy ou limite operacional podem causar importação ou download malsucedido. | Exigir reprodução e evidência antes de escolher uma correção ou atribuir causalidade. |
| Confirmado | Publicação individual já existe. O ZIP depende de ação posterior e não tem intenção de lote recuperável persistida. | Reutilizar a publicação individual e especificar o ciclo próprio do ZIP. |

### Questões a resolver no planejamento

- Reproduzir o bloqueio relatado da DLL e correlacionar arquivo, política, assinatura e momento, distinguindo-o de outras falhas nativas. Uma hipótese não comprovada permanece identificada no registro de pesquisa.
- Selecionar e justificar a estratégia de assinatura e distribuição confiável, sua disponibilidade e seus custos. A solução precisa atender ao aceite com proteção ativa e à preservação de SQLite antes da implementação correspondente.
- Definir a combinação qualificada de ferramentas e a matriz dos ambientes Windows suportados. Uma atualização isolada não constitui evidência de correção.
- Definir os contratos e a evolução compatível da persistência para lote, diagnóstico, resultado ZIP e visibilidade da fila, incluindo leitura de configurações antigas e estratégia de atualização com falha.
- Quantificar retenção e rotação dos diagnósticos dentro dos limites locais, sem descarte automático de áudios recuperáveis. Registrar a qualificação de permissões, orçamento e limpeza para os novos ciclos de exportação.

Essas questões são dependências técnicas de pesquisa. Nenhuma autoriza alteração das regras de negócio acima sem consulta e registro da decisão.
