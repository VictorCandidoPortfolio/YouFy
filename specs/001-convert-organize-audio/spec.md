# Especificação funcional — Conversão e organização de áudio no YouFy

**Branch atual** — `main`

**Criada em** — 2026-12-22

**Status** — Pronta para planejamento

**Descrição** — Aplicação web local e pessoal para obter áudio de vídeos cujo download seja autorizado, editar o resultado e organizar a biblioteca. O objetivo é realizar esse fluxo em uma única aplicação.

## Esclarecimentos

### Sessão 2026-12-22

- Q: Quais origens de vídeos e playlists o YouFy deve aceitar na primeira versão? → A: Somente vídeos e playlists do YouTube cujo download seja autorizado.

## Cenários de uso e testes

### HU-01 — Importar e revisar vídeos (P1)

Como usuário, quero importar URLs e revisar os vídeos encontrados para escolher o que converter.

**Motivo da prioridade** — A importação é a entrada do fluxo principal.

**Teste independente** — Importar vídeos e playlists do YouTube cujo download seja autorizado. Verificar a seleção e os avisos sem iniciar conversões.

1. **Given** um vídeo disponível no YouTube cujo download seja autorizado, **When** envio sua URL, **Then** vejo antes da conversão o título, a imagem, a duração e o canal, quando disponíveis.
2. **Given** URLs válidas, inválidas, indisponíveis e repetidas, **When** envio todas juntas, **Then** a aplicação identifica cada problema e mantém disponíveis para seleção os vídeos válidos.
3. **Given** uma playlist do YouTube importada, **When** seleciono e desmarco seus vídeos, **Then** a seleção final contém apenas os itens que deixei marcados.
4. **Given** uma URL de outra plataforma e um vídeo do YouTube sem imagem disponível, **When** importo cada item, **Then** a aplicação identifica a origem incompatível e apresenta os dados disponíveis do vídeo compatível.

### HU-02 — Converter vídeos e trechos em MP3 (P1)

Como usuário, quero converter um ou mais vídeos autorizados e escolher a qualidade e os trechos para obter os arquivos de áudio desejados.

**Motivo da prioridade** — A conversão entrega o resultado central do produto.

**Teste independente** — Usar vídeos de teste já selecionados e comparar os MP3 resultantes com as opções escolhidas.

1. **Given** um vídeo selecionado cujo download é autorizado, **When** escolho a qualidade e converto, **Then** obtenho um MP3 reproduzível com o áudio integral.
2. **Given** dois vídeos selecionados, **When** envio ambos em uma operação e defino um intervalo válido para um deles, **Then** cada vídeo gera seu próprio MP3 e o recorte contém o trecho solicitado.
3. **Given** um intervalo fora da duração do vídeo ou com fim igual ou anterior ao início, **When** tento converter, **Then** vejo o motivo e o item inválido fica fora da fila até a correção.
4. **Given** a taxa de bits de origem conhecida e comparável, **When** seleciono uma saída com taxa inferior, **Then** vejo, antes de converter, um aviso de possível perda de qualidade e posso rever ou manter a escolha.
5. **Given** a taxa de origem conhecida e comparável, **When** escolho uma taxa igual ou superior, **Then** vejo, antes de converter, que igualar ou aumentar a taxa não recupera a qualidade da fonte e posso rever ou manter a escolha.
6. **Given** uma taxa de origem desconhecida ou não comparável, **When** escolho a qualidade, **Then** a aplicação informa que a comparação está indisponível e posso rever ou manter a escolha.

### HU-03 — Acompanhar e controlar a fila (P1)

Como usuário, quero acompanhar, cancelar e repetir tarefas para controlar minhas conversões enquanto uso outras áreas do YouFy.

**Motivo da prioridade** — O controle da fila permite operar lotes e recuperar falhas individuais.

**Teste independente** — Usar uma fila de teste com itens pendentes, em processamento e preparados para falhar.

1. **Given** um lote na fila, **When** abro a fila e navego para outra área, **Then** vejo o estado e o progresso de cada tarefa na fila e as conversões continuam em segundo plano.
2. **Given** uma tarefa pendente e outra em processamento, **When** cancelo cada uma, **Then** ambas chegam ao estado cancelado, sem disponibilizar arquivos parciais, e as demais seguem na fila.
3. **Given** uma tarefa que falha enquanto outras aguardam, **When** consulto o erro e tento novamente, **Then** vejo uma descrição compreensível do problema, posso reenviar a configuração da tarefa e as demais continuam.
4. **Given** um máximo configurado de duas conversões simultâneas e quatro tarefas, **When** a fila é processada, **Then** até duas conversões ficam ativas e as demais aguardam a liberação de capacidade.

### HU-04 — Salvar e exportar arquivos (P1)

Como usuário, quero controlar onde os arquivos são guardados e baixá-los para manter minha coleção organizada.

**Motivo da prioridade** — O fluxo principal precisa entregar arquivos utilizáveis e preservar a coleção existente.

**Teste independente** — Usar saídas de teste, uma pasta com arquivo preexistente e tarefas em cada estado terminal.

1. **Given** uma pasta de destino gravável e compatível com a publicação segura, um nome personalizado e artista e álbum preenchidos, **When** ativo a organização por artista e álbum e concluo a conversão, **Then** encontro o MP3 com o nome escolhido na pasta correspondente.
2. **Given** arquivos concluídos, **When** solicito um download individual ou seleciono vários para exportação, **Then** recebo o MP3 individual ou um ZIP com os arquivos selecionados.
3. **Given** um arquivo já existente com o mesmo nome no destino, **When** tento salvar uma nova saída, **Then** o arquivo anterior é preservado e a aplicação informa a colisão para que eu escolha outro nome ou destino.
4. **Given** tarefas concluídas, falhas ou canceladas, **When** cada tarefa encerra, **Then** seus temporários são removidos e apenas os resultados concluídos ficam disponíveis como saídas.
5. **Given** um destino gravável, mas incompatível com a publicação segura, **When** tento usá-lo, **Then** vejo o motivo da incompatibilidade e posso escolher outro destino.
6. **Given** um destino sem permissão de escrita, **When** tento usá-lo, **Then** a aplicação impede a operação, apresenta um erro de permissão e preserva os arquivos existentes.
7. **Given** um nome de arquivo inválido, **When** confirmo o nome, **Then** a aplicação informa o problema e permite corrigi-lo sem alterar arquivos existentes.
8. **Given** uma operação que exige arquivos temporários ou intermediários, **When** a aplicação não consegue criá-los com a proteção necessária, **Then** encerra a operação de forma controlada, informa o problema e preserva os arquivos existentes.

### HU-05 — Configurar metadados e capa (P2)

Como usuário, quero preparar os metadados e a capa antes da conversão para que a música chegue organizada ao meu reprodutor.

**Motivo da prioridade** — O preenchimento reduz trabalho manual e melhora a identificação dos arquivos.

**Teste independente** — Usar um vídeo de teste com informações conhecidas, outro com informações parciais e imagens de capa válidas e inválidas.

1. **Given** um vídeo com informações disponíveis, **When** abro a configuração, **Then** os campos correspondentes são preenchidos e os demais ficam disponíveis para edição. Se a prévia for atualizada depois que eu editar um campo, minha edição é preservada.
2. **Given** um vídeo selecionado, **When** edito título, artista, álbum, gênero, ano e número da faixa antes da conversão, **Then** o MP3 final contém os valores que escolhi.
3. **Given** uma imagem original disponível e uma imagem local válida, **When** converto usando cada opção de capa, **Then** cada MP3 contém a imagem escolhida.
4. **Given** uma capa inválida ou um campo preenchido com valor inválido, **When** confirmo a configuração, **Then** vejo qual entrada devo corrigir e posso revisar a seleção antes de converter.

### HU-06 — Consultar e organizar o histórico (P2)

Como usuário, quero localizar conversões anteriores e remover registros para manter meu histórico útil.

**Motivo da prioridade** — O histórico facilita a recuperação de arquivos e identifica conteúdos já processados.

**Teste independente** — Usar registros de teste com datas, estados, origens e destinos distintos, incluindo um arquivo movido externamente.

1. **Given** conversões registradas, **When** reinicio a aplicação e pesquiso pelo título ou pela origem e filtro por data ou estado, **Then** vejo os registros correspondentes com origem, data, configurações, estado e localização da saída, quando existente.
2. **Given** um conteúdo com conversão concluída no histórico, **When** importo novamente o mesmo vídeo, **Then** vejo que ele já foi convertido e posso prosseguir conscientemente.
3. **Given** um registro com arquivo associado, **When** removo o registro do histórico, **Then** ele desaparece da consulta e o arquivo continua disponível no destino.
4. **Given** um registro cujo arquivo foi movido ou excluído externamente, **When** consulto o registro, **Then** vejo o caminho registrado e a indicação de que o arquivo está indisponível naquele local.

### HU-07 — Configurar preferências e navegar no YouFy (P2)

Como usuário, quero ajustar meus padrões e acessar as áreas do YouFy com rapidez para repetir o fluxo em sessões futuras.

**Motivo da prioridade** — Preferências persistentes reduzem a configuração repetida.

**Teste independente** — Configurar a aplicação em uma sessão local, reiniciar e verificar os valores e a navegação. Usar uma operação demorada de teste para verificar o feedback.

1. **Given** a aplicação executada localmente, **When** a abro em uma nova sessão, **Then** vejo a interface em tema escuro com acesso direto a importação, fila, histórico e configurações, sem etapas de cadastro ou login.
2. **Given** a área de configurações, **When** salvo qualidade padrão, pasta padrão e máximo simultâneo e reinicio, **Then** encontro os mesmos valores e eles são usados nos próximos fluxos correspondentes.
3. **Given** uma importação ou exportação demorada, **When** aguardo ou navego por outra área, **Then** a operação apresenta feedback visual enquanto está em andamento e comunica o resultado quando termina.
4. **Given** um máximo simultâneo zero, negativo, fracionário ou superior ao limite permitido, **When** tento salvar, **Then** recebo a indicação do valor inválido e o ajuste anterior é preservado.

### Casos extremos

- Playlist vazia ou com todos os vídeos indisponíveis — informar que não há itens selecionáveis.
- Mesmo vídeo em URLs distintas ou em uma URL individual e uma playlist na mesma importação — identificar a repetição pelo conteúdo quando sua identidade puder ser determinada.
- Lote sem itens selecionados — informar que ao menos um item é necessário, sem criar tarefas.
- Fonte removida depois da prévia — tratar a conversão como falha individual, com motivo e opção de nova tentativa.
- Qualidade original desconhecida — indicar que a comparação é indisponível, sem afirmar que a saída melhora a fonte.
- Artista ou álbum ausente com organização habilitada — usar o nível disponível; se ambos faltarem, usar a pasta de destino.
- Destino torna-se inacessível ou fica sem espaço durante a conversão — informar a falha, preservar os demais arquivos e limpar os temporários da tarefa.
- Cancelamento próximo da conclusão — exibir um único estado final coerente com o resultado; um cancelamento efetivado nunca oferece um arquivo parcial.
- Arquivo selecionado para ZIP fica indisponível — informar quais arquivos impedem a exportação da seleção completa.
- Preferência de destino aponta para uma pasta indisponível após reinício — informar a situação ao usar o destino e permitir escolher outro.

## Requisitos

### Requisitos funcionais

| ID | Requisito | Aceite |
| --- | --- | --- |
| RF-001 | Importar vídeos individuais e playlists do YouTube, inclusive por múltiplas URLs em uma submissão, para conteúdos cujo download seja autorizado. URLs de outras origens ficam fora do escopo da primeira versão. | HU-01 |
| RF-002 | Exibir título, imagem, duração e canal disponíveis antes da conversão e permitir selecionar ou desmarcar cada vídeo de uma playlist. | HU-01 |
| RF-003 | Identificar URLs inválidas, conteúdos indisponíveis, origens incompatíveis e itens duplicados na importação, preservando a seleção dos itens válidos. | HU-01 |
| RF-004 | Converter um ou vários vídeos selecionados em uma operação, gerando um MP3 por vídeo convertido com sucesso e usando a qualidade selecionada. | HU-02 |
| RF-005 | Permitir definir início e fim por vídeo e validar que início e fim estejam dentro da duração, com início anterior ao fim. Sem recorte, converter o áudio integral. | HU-02 |
| RF-006 | Informar antes da conversão que uma taxa de saída inferior pode reduzir a qualidade ou que uma taxa igual ou superior não recupera a qualidade da fonte. Indicar quando a comparação é indisponível. Permitir rever ou manter a escolha em todos os casos. | HU-02 |
| RF-007 | Preencher automaticamente os metadados disponíveis e permitir editar título, artista, álbum, gênero, ano e número da faixa antes da conversão. | HU-05 |
| RF-008 | Permitir escolher a imagem original disponível ou importar uma imagem local como capa, e incorporar a capa escolhida e os metadados finais ao MP3. | HU-05 |
| RF-009 | Gerenciar cada vídeo selecionado como tarefa de fila com estado e progresso individuais. Exibir os estados pendente, em processamento, concluída, falha e cancelada. | HU-03 |
| RF-010 | Permitir cancelar tarefas pendentes ou em processamento e reenviar tarefas com falha com a configuração anterior. Comunicar erros com texto compreensível e isolar falhas individuais. | HU-03 |
| RF-011 | Permitir configurar uma pasta gravável e compatível com publicação segura, personalizar o nome de cada arquivo e ativar a organização por artista e álbum. Informar o motivo da rejeição de um destino incompatível ou sem permissão de escrita. | HU-04 |
| RF-012 | Permitir baixar um MP3 concluído individualmente e exportar em ZIP múltiplos resultados selecionados. | HU-04 |
| RF-013 | Detectar colisões de nome e preservar arquivos existentes diante de colisão, falha, cancelamento, exportação ou exclusão de registro. Qualquer sobrescrita ou exclusão de arquivo existente exige autorização explícita. | HU-04, HU-06 |
| RF-014 | Remover os arquivos temporários das conversões após sucesso, falha ou cancelamento, sem apresentar saídas parciais. | HU-03, HU-04 |
| RF-015 | Manter histórico local persistente das conversões, incluindo origem, data, configurações empregadas, estado e caminho do resultado quando houver. | HU-06 |
| RF-016 | Pesquisar histórico por título ou origem e filtrar por data ou estado. Sinalizar conteúdos com conversão concluída anterior e permitir excluir o registro preservando a saída. | HU-06 |
| RF-017 | Configurar e persistir qualidade padrão, pasta padrão e máximo de conversões simultâneas entre execuções. Aplicar a qualidade e a pasta propostas às próximas conversões e respeitar o máximo na fila. | HU-03, HU-07 |
| RF-018 | Disponibilizar interface em tema escuro com navegação direta para importação, fila, histórico e configurações. Exibir feedback visual em operações demoradas e manter conversões em segundo plano durante a navegação. | HU-03, HU-07 |

### Requisitos não funcionais

| ID | Requisito | Aceite |
| --- | --- | --- |
| RNF-001 | Executar localmente como aplicação web de uso pessoal, com um usuário por instalação, sem autenticação nem gerenciamento de contas. Manter histórico e preferências localmente. | HU-06, HU-07 |
| RNF-002 | Validar entradas externas antes do uso, incluindo URLs, dados obtidos da origem, valores dos formulários, imagens e destinos. Indicar entradas inválidas sem impedir o uso das demais. | HU-01, HU-02, HU-04, HU-05, HU-07 |
| RNF-003 | Controlar o consumo de recursos durante o processamento simultâneo, aplicar o máximo configurado dentro dos limites aceitos e preservar a navegação e o acompanhamento da fila durante processamento e falhas. | HU-03, HU-07 |
| RNF-004 | Criar diretórios temporários e arquivos intermediários com acesso limitado aos usuários e processos autorizados, conforme as permissões disponíveis no sistema operacional. Se a proteção necessária não puder ser estabelecida, encerrar a operação de forma controlada. Preservar arquivos existentes sem autorização explícita. | HU-04, HU-06 |

### Entidades principais

- **Conteúdo de origem** — Vídeo identificado pela origem, com URL, título, imagem, duração, canal e informações disponíveis do áudio.
- **Playlist de origem** — Coleção importável de vídeos. A seleção do usuário determina os itens que podem ser enviados à fila.
- **Configuração de conversão** — Qualidade, intervalo opcional, metadados e capa escolhidos, pasta e nome de destino.
- **Tarefa de conversão** — Associa conteúdo e configuração a uma tentativa, com estado, progresso, eventual erro e eventual resultado.
- **Arquivo de áudio** — MP3 concluído, identificado por nome e localização e associado aos metadados e à capa selecionada.
- **Registro de histórico** — Origem, data, configurações, estado e referência ao resultado, quando houver.
- **Preferências locais** — Qualidade padrão, pasta padrão e número máximo de conversões simultâneas.

## Critérios de sucesso

### Resultados mensuráveis

- **CS-001** — Em um lote de teste com URLs do YouTube válidas, inválidas, indisponíveis e repetidas, classificar corretamente todos os itens e permitir revisar todos os válidos em uma submissão.
- **CS-002** — Para três vídeos autorizados em um único lote, obter três MP3 reproduzíveis. Para um recorte de teste entre 10 e 30 segundos, a saída deve corresponder ao trecho solicitado, com duração entre 19,5 e 20,5 segundos.
- **CS-003** — Em um lote com limite de duas tarefas simultâneas, nunca observar mais de duas em processamento. Com uma falha e um cancelamento induzidos, confirmar que os itens válidos restantes terminam e que a navegação continua disponível.
- **CS-004** — Em testes de gravação com colisão, cancelamento e falha, preservar integralmente todos os arquivos preexistentes e remover todos os temporários das tarefas encerradas.
- **CS-005** — Após reiniciar a aplicação, recuperar os três ajustes configuráveis e localizar todos os registros esperados pelos filtros da amostra. Ao excluir um registro, preservar seu arquivo associado.
- **CS-006** — Em um teste de usabilidade com cinco pessoas do público-alvo, pelo menos quatro devem conseguir importar um vídeo autorizado e localizar o download individual em até três minutos de interação, excluindo a espera de importação e conversão, sem instruções externas.

## Premissas

- O usuário verifica a autorização de download e disponibiliza acesso às origens autorizadas. A disponibilidade de vídeos, playlists, metadados e imagens depende da origem. Conteúdo que exige contornar restrições de acesso fica fora do escopo.
- Uma repetição na mesma importação é sinalizada. Um resultado anterior é informativo e pode ser convertido de novo, por exemplo, para gerar um trecho ou usar outros metadados.
- O recorte é opcional por vídeo. O aviso de qualidade é informativo e a comparação pode ficar indisponível quando a origem não fornece informação suficiente.
- A primeira versão resolve colisão pela escolha de um novo nome ou destino. A exclusão pelo histórico remove somente o registro. A exportação exige que todos os arquivos selecionados estejam disponíveis.
- A conversão em segundo plano se refere à navegação durante a execução da aplicação. Retomar automaticamente uma tarefa interrompida ao encerrar a aplicação fica fora do escopo desta especificação.
- Os valores iniciais de qualidade, pasta e simultaneidade e os limites operacionais do ambiente são parâmetros a validar no planejamento. Os valores numéricos dos critérios de sucesso são metas propostas de aceite, sujeitos à aprovação antes da implementação.
- A gravação exige espaço disponível, permissão de escrita e um volume compatível com publicação segura. NTFS é o sistema de arquivos inicialmente qualificado. Outros sistemas de arquivos podem ser aceitos após validação equivalente. O YouFy mantém histórico e preferências localmente e usa as origens externas para obter o conteúdo solicitado.
