# Pesquisa incremental — YouFy v0.1.3

Data de referência 2026-12-23. Base funcional em [spec.md](./spec.md), incluindo as duas decisões de esclarecimento. Pesquisa documental e inspeção de código, sem implementação ou nova qualificação de binários.

## R01 — Confiança dos componentes no Windows

**Decisão** — Preservar SQLite JDBC 3.55.0.0 e SQLite nativo 3.55.0 como linha de base. Projetar distribuição explícita da biblioteca JNI x64 obtida do mesmo release e liberação condicionada a uma cadeia de confiança comprovada. Manter como impedimento externo a obtenção de assinatura aceitável para os componentes afetados.

**Fundamentação** — A investigação encontrou DLLs sem assinatura e eventos 3077 para YouFy.exe nas tentativas da v0.1.2. O bloqueio específico de sqlitejdbc.dll ainda exige reprodução. Smart App Control avalia os binários executados ou carregados. Uma assinatura no instalador não comprova aceitação de suas dependências. Inventariar YouFy/Electron, instalador e desinstalador, Java e DLLs carregadas, SQLite JNI, yt-dlp e binários extraídos por seu empacotamento, FFmpeg/FFprobe e DLLs compartilhadas e Deno. A política precisa ser testada em Windows real. [Microsoft — Smart App Control](https://learn.microsoft.com/en-us/windows/apps/develop/smart-app-control/overview), [Orientações de assinatura](https://learn.microsoft.com/en-us/windows/apps/develop/smart-app-control/code-signing-for-smart-app-control)

**Alternativas avaliadas**

| Alternativa | Decisão e condição |
| --- | --- |
| Biblioteca upstream já assinada | Preferível se comprovada. A pesquisa não comprovou uma distribuição oficial Xerial 3.55.0.0 com DLL Authenticode assinada. A falta de evidência de oferta não prova sua inexistência. |
| Certificado próprio de provedor confiável | Caminho possível, condicionado a elegibilidade, custo, identidade do responsável e direitos de distribuição e assinatura. Aprovação comercial não existe neste planejamento. |
| SignPath Foundation | Avaliar inscrição OSS, sujeita a licença, publicação, manutenção e aprovação. Elegibilidade do YouFy não foi demonstrada. Seus termos limitam a assinatura aos binários próprios e impedem usar o certificado Foundation para simplesmente assinar os binários upstream incluídos. Aprovação do aplicativo não resolveria automaticamente SQLite ou yt-dlp. |
| Microsoft Artifact Signing | Serviço sujeito a conta, custo e validação. Verificar elegibilidade jurídica e geográfica do responsável. A lista consultada limita indivíduos a EUA/Canadá e organizações a países específicos, sem Brasil. Não inferir localização jurídica a partir do ambiente de desenvolvimento. |
| SignServer | Serviço de assinatura exige certificado confiável e infraestrutura. O worker Authenticode consultado é Enterprise. Não fornece certificado confiável gratuito por si. |
| Sigstore/Cosign e checksums | Complementam procedência e integridade. Não demonstram aceitação Authenticode pelo Smart App Control. |
| Alterar diretório temporário | Útil para controle operacional. Não resolve falta de assinatura ou confiança. |
| Trocar persistência ou reduzir proteções do Windows | Incompatível com o escopo autorizado. |

As condições de serviços externos devem ser reconfirmadas antes da contratação ou inscrição. Nenhuma inscrição, envio externo, escolha de licença ou contratação foi realizada. [SignPath Foundation](https://signpath.org/), [Termos SignPath](https://signpath.org/terms.html), [Elegibilidade Artifact Signing](https://learn.microsoft.com/en-us/azure/artifact-signing/quickstart), [SignServer Authenticode](https://docs.keyfactor.com/signserver/7.9/ms-authenticode-signer), [Verificação Cosign](https://docs.sigstore.dev/cosign/verifying/verify/)

## R02 — Carregamento SQLite JNI qualificado

**Decisão** — Preparar no empacotamento uma DLL JNI Windows x64 correspondente ao JAR qualificado, fora do ASAR. Configurar caminhos absolutos e nomes fixos por propriedades org.sqlite.lib.path e org.sqlite.lib.name. Verificar arquitetura PE, assinatura/cadeia, versão, procedência e digest antes da execução. Manifesto registra hash do artefato upstream e hash pós-assinatura, quando aplicável.

**Fundamentação** — Xerial suporta essas propriedades e extração por org.sqlite.tmpdir. Seu loader faz fallback para a biblioteca embarcada quando a carga explícita falha. A futura implementação precisa provar carregamento exclusivo do artefato aprovado, sem fallback silencioso. Planejar pré-carga verificada no processo Java e prova do módulo efetivamente carregado antes de criar o datasource. Se o driver dessa versão não permitir garantir isso, produzir no build um JAR derivado rastreável que mantenha somente a biblioteca aprovada para o alvo, com revisão de licenças e testes. Essa alternativa altera o artefato de distribuição, não o formato dos dados. Nenhum patch do driver é antecipado como necessário. [Uso Xerial](https://github.com/xerial/sqlite-jdbc/blob/master/USAGE.md), [Loader versionado](https://raw.githubusercontent.com/xerial/sqlite-jdbc/3.55.0.0/src/main/java/org/sqlite/SQLiteJDBCLoader.java)

**Alternativas** — Confiar somente em lib.path é insuficiente devido ao fallback. Uma sqlite3.dll genérica não substitui a JNI sqlitejdbc.dll. Atualização do driver só entra com necessidade comprovada e nova qualificação conjunta de Java x64, DLL x64, JAR, Hibernate, Flyway, funções locais, WAL e schema. A checagem existente SELECT sqlite_version() = 3.55.0 permanece até aprovação de outra combinação. [Release Xerial](https://github.com/xerial/sqlite-jdbc/releases/tag/3.55.0.0)

## R03 — Versões e validação das ferramentas

**Decisão** — Manter a stack existente. A linha de base investigada contém yt-dlp 2026.12.12, Deno 2.9.9, FFmpeg/FFprobe n9.1-55-g7b14643730-20261220 e SQLite JDBC 3.55.0.0. Não elevar versões para atribuir correção a uma hipótese. Avaliar como candidato uma compilação Windows x64 baseada na tag estável FFmpeg 9.1, com FFprobe da mesma compilação e libmp3lame, sujeita a artefato concreto, licença, hashes, assinaturas e regressão. Enquanto o candidato não for qualificado, a base permanece identificada como autobuild.

**Fundamentação** — O FFmpeg distribuído deriva de commits posteriores à tag. A página oficial distingue releases e builds Windows de terceiros. Executáveis oficiais yt-dlp incluem EJS, e Deno 2.9.9 supera o mínimo 2.3.0 documentado. Isso não comprova execução conjunta no ambiente mínimo do ProcessRunner. Preservar --no-remote-components, caminhos explícitos e a ausência de plugins, cookies de navegador e configuração externa. [FFmpeg](https://ffmpeg.org/download.html), [yt-dlp EJS](https://github.com/yt-dlp/yt-dlp/wiki/EJS)

**Qualificação** — Conferir release-inputs/provenance e arquivos reais. Manifesto novo inclui versão observada de cada ferramenta, dependências e arquitetura. Rodar sondas com os mesmos caminhos, ambiente reduzido, diretórios protegidos e contenção usados em produção. Capturar falha de carga de DLL e Deno, não apenas sucesso de --version em um shell com PATH completo. Testar importação, playlist, extração autorizada, recorte, metadados e capa. A extensão de 2026-12-25 autoriza atualização independente somente do yt-dlp, iniciada pelo usuário e sujeita às regras R10. Não executar atualização autônoma de upstream ou de outras ferramentas.

## R04 — Diagnósticos por etapa

**Decisão** — Reutilizar ProcessRunner.Result como fatos de execução e criar uma representação pequena de falha com stage, code, retryability e causa original em memória. Adaptadores interpretam sua ferramenta. Persistir somente representação sanitizada, consultável por operação ou tarefa.

**Fundamentação** — ImportSessions descarta causas em UNAVAILABLE. YtDlpImportSource devolve lote vazio em erros de inspeção. ConversionQueue reduz erros de extração a CONVERSION_FAILED. RestrictedProxy encerra túneis sem informar o motivo ao chamador. Corrigir essas perdas antes de ajustar heurísticas da origem. Preservar causes e suppressed na execução, sem serializar Throwable, argumentos brutos, stack trace bruto ou stderr bruto no banco ou na resposta.

**Decisões operacionais** — Gerar operationId e itemId antes da inspeção. ProcessRunner recebe contexto imutável da aquisição usada naquela execução e produz outcome, exitCode, tool, toolVersion e, quando disponíveis, installationId, digest e geração da seleção efetivamente utilizada. Esses valores acompanham a operação até a persistência do diagnóstico, mesmo após troca de versão. O catálogo de bootstrap é inventário inicial, sem substituir o contexto capturado. Para ferramentas fixas do pacote, capturar seus dados verificados antes da execução. Distinguir cancelamento USER, SHUTDOWN e RESOURCE_LIMIT. Proxy comunica resumo local por operação com HOST_NOT_ALLOWED, DNS_REJECTED, CONNECT_TIMEOUT, TUNNEL_TIMEOUT e CAPACITY_REJECTED. Restrição do proxy é fato local, sem concluir que o conteúdo é privado. SECURITY_BLOCKED exige evidência do sistema. Um spawn UNKNOWN isolado continua causa não determinada.

**Retenção selecionada** — Até 4 KiB de resumo por diagnóstico, 30 dias ou 10.000 registros, o primeiro limite atingido. Códigos e tool/version são campos limitados. A rotação preserva nos resultados o código final e um resumo sanitizado, mesmo que o detalhe expire. Redação e rotação ocorrem fora das transações de mídia. Para falha anterior ao banco, usar os logs rotativos existentes do bootstrap/backend com a mesma sanitização. Não introduzir telemetria ou serviço externo.

## R05 — Recorte independente preservando V2

**Decisão** — Manter os campos operacionais start_ms/end_ms como par efetivo validado e guardar os limites solicitados independentes em configuration com schemaVersion=2. Nenhum limite mantém ambos nulos. Só início S normaliza para S/D, só fim E para 0/E e ambos para S/E. Duração desconhecida impede recorte. Registros sem schemaVersion são lidos com as regras legadas do par existente.

**Fundamentação** — V2 exige ambos nulos ou ambos preenchidos. A normalização preserva o CHECK, os registros antigos e o record ConversionOptions como intervalo efetivo. Atualizar a entrada no formulário, ConversionPreviewController.options e a fábrica de opções, sem reconstruir conversion_attempt. FFmpeg recebe -ss S e -t E-S, e mantém a verificação de duração com tolerância de 0,5 segundo.

**Alternativas** — Reconstruir tabela para aceitar campos independentes não é necessário. Inferir ausência pelo valor zero perde intenção. Validação Angular não substitui validação no backend.

## R06 — Confirmação coletiva sem contrato coletivo

**Decisão** — Angular guarda confirmação por fingerprint de aviso, contendo identidade do item, qualidade, dados da fonte usados na comparação e códigos ordenados dos avisos. Separar esse fingerprint da assinatura global da prévia. Expor card computado marcado/parcial/desmarcado apenas para seleção elegível com pelo menos dois avisos.

**Fundamentação** — qualityWarningAcknowledged já existe por item. Não criar campo coletivo ou endpoint novo. Destino, metadados e capa podem invalidar a prévia sem invalidar confirmação cujo aviso continua idêntico. Entrada nova ou aviso alterado exige nova decisão. Backend recalcula e exige os booleanos individuais na admissão.

## R07 — Retenção e publicação de exportações

**Decisão** — Adicionar intenção persistente de lote, participantes, áudio retido e publicação de ZIP. MP3 definitivo continua em audio_result. ZIP possui resultado próprio. Reutilizar StoragePaths, WindowsFileIdentity, Publicações, DatabaseWrites e os mecanismos de controle existentes. Novos serviços permanecem no domínio storage, com queue orquestrando conclusão de conversão.

**Fundamentação** — Output.close remove o workspace e libera a reserva. Transferir propriedade do MP3 validado para retenção durável antes desse close, eliminando fonte e capa dispensáveis. Converter passa a terminar antes da publicação para tarefas novas. Individual usa a publicação segura existente. ZIP usa staging privado no destino, sem MP3 definitivo extra e sem cópia integral desnecessária do ZIP. Compartilhar o limitador de geração com o endpoint manual do histórico.

**Esclarecimentos aplicados** — ZIP maior que o limite após conversão oferece mudança explícita para individuais, preservando configuração original e aprovação do novo destino. ZIP parcial confirmado com sucesso encerra o lote. Tentativas futuras das excluídas entram em outro envio com modo escolhido de novo, preservando vínculo de tentativa.

## R08 — Concorrência, espaço e recuperação

**Decisão** — Reivindicações e mudanças de estado usam DatabaseWrites e comparação de versão em transações curtas. Preparar, reservar, publicar e confirmar em etapas duráveis. Reserva de publicação define o vencedor da corrida com cancelamento. Não fazer I/O demorado sob transação ou lock de eventos.

**Recursos** — Preservar 4 GiB agregados de temporários, margem de 512 MiB por volume, até 100 itens por ZIP, saída por áudio de 512 MiB, entrada até 1 GiB e um gerador global de ZIP. Áudios retidos entram na contabilidade antes de despachar workers. Transferir/reduzir leases sem contagem dupla. Separar previsão futura de ZIP de reservas de processos ativos. Durante conversões, a previsão não retém capacidade exclusiva que impeça concluir o próprio lote. Reservar capacidade de geração quando READY e revalidar tamanho e espaço. Priorizar exportações prontas antes de novos trabalhos concorrentes. Falta real de espaço suspende processamento sem worker bloqueado e exige exportação/descarte informado quando necessário, sem apagar recuperáveis. Uma previsão nunca autoriza exceder o teto real. Testar no orçamento de 4 GiB o caso de 1.400 MiB retidos, entrada restante de 1.024 MiB, saída de 400 MiB e ZIP final aproximado de 1.800 MiB, evitando reserva circular entre etapas.

**Recuperação** — Modificar a ordem de startup que atualmente chama reapWorkspaces antes da reconciliação. Primeiro carregar referências, reconciliar publicações e áudios retidos, restaurar contabilidade e só depois limpar órfãos próprios e despachar. Concessões efêmeras não são reconstituídas a partir de seu UUID. Destinos autorizados pela preferência persistida são revalidados. Demais lotes voltam a AWAITING_DESTINATION após reinício, preservando o caminho interno somente para comparação e apresentação sanitizada.

## R09 — Migração, legado e limpeza

**Decisão** — Migrations novas V7–V9 aditivas para os fluxos anteriores deste incremento, com V10 adicional na extensão R10 do atualizador. Não alterar V1–V6. Não gerar lotes retroativos. Acrescentar queue_hidden_at independente de history_visible. Preservar a cadeia retry_of com um sucessor por tentativa. Configuration antiga continua legível. Recuperação manual permanece no histórico.

**Resultado de admissão** — export_submission.response_payload guarda JSON sanitizado versionado com schemaVersion=1, httpStatus e body originais, incluindo objetos accepted e referências/erros/avisos rejected. Teto de 16 MiB UTF-8, demonstrado para até 1.000 tarefas admitidas e verificado antes do commit. Excesso reverte a admissão com 413 ADMISSION_RESPONSE_TOO_LARGE. Replay devolve status/corpo originais, enquanto consultas normais mostram estado atual. Esse limite técnico aprovado na correção A3 não altera o limite de entrada de 256 KiB nem a capacidade da fila.

**Correções de ciclo aprovadas** — Tarefa nova COMPLETED com áudio ainda necessário comprovadamente perdido admite reconversão explícita vinculada, mantendo seu histórico e respeitando publicação comprometida e sucessor único. ZIP parcial inclui todas as faixas disponíveis e íntegras. Lotes individuais fecham em COMPLETED, PARTIALLY_COMPLETED ou CANCELLED conforme os resultados e cancelamentos de conversão. finished_at distingue cancelamento terminal do lote de cancelamento recuperável de exportação. As mesmas regras devem orientar retenção e limpeza.

**Limpeza** — Prévia fixa os itens elegíveis, versões de tarefa/lote e recursos recuperáveis. Token de sessão com validade de cinco minutos, substituído a cada nova prévia, autoriza somente esse conjunto. Confirmação revalida estados e referências. Mudança concorrente retorna conflito e pede nova revisão, sem limpar itens recém-concluídos não autorizados. Limpeza oculta registros e marca recursos para limpeza pós-transação, sem remover histórico nem definitivos.

**Atualização** — Copiar perfil de teste v0.1.2 com o aplicativo encerrado, incluindo sidecars SQLite coerentes. Fazer backup consistente antes de migrations na instalação real. Falha de migration bloqueia inicialização com diagnóstico, sem criar banco alternativo. Retorno ao binário anterior após upgrade exige restauração de backup compatível, pois colunas aditivas não garantem compatibilidade comportamental reversa.

## Situação das dependências

| Item | Situação | Consequência |
| --- | --- | --- |
| Solução de confiança aceita pelo SAC para toda a cadeia afetada | Impedimento externo conhecido, certificado/serviço e fornecedor de DLL assinada não confirmados | Bloqueia liberação qualificada Windows e aceite CS-013-001. |
| Reprodução das falhas de origem e DLL | Investigação pendente com cenários definidos | Não declarar causa raiz de hipótese nem enfraquecer proteções. |
| Soluções de dados, estados, recorte e contratos | Desenho definido neste incremento | Permite decompor implementação e testes sem alterar a stack. |
| Qualificação do candidato FFmpeg estável | Artefato concreto pendente | Base investigada permanece identificada e testada, sem alegação de atualização resolutiva. |

Não há escolha funcional pendente nesta pesquisa. Os impedimentos externos e as provas de execução permanecem gates de entrega explícitos.

## R10 — Atualização independente do yt-dlp

Extensão solicitada em 2026-12-25, vinculada a HU-013-09 e RF-013-026–033.

**Decisão** — Atualização manual pela tela de configurações, coordenada no backend, com catálogo autenticado de candidatos estáveis compatíveis, executáveis imutáveis na área de dados, leases de uso e recuperação da seleção anterior. Preservar os recursos do pacote. Não executar yt-dlp -U nem permitir URLs, comandos ou caminhos arbitrários do usuário.

**Autenticidade** — O upstream publica listas SHA2-256SUMS e assinaturas GPG, com chave pública documentada. Verificar essa evidência na preparação do catálogo de atualização do YouFy, usando identidade upstream previamente confiada. Distribuir catálogo assinado com âncora incorporada ao aplicativo, sequência/validade e hashes do artefato aprovado. O cliente usa verificação estabelecida via JCA e valida assinatura antes de interpretar conteúdo ou baixar binário. A escolha do algoritmo e a âncora são política fixa qualificada, sem aceitar algoritmo ou chave definidos pelo documento remoto. Se houver reassinatura autorizada, ligar hash upstream e hash final por registro de procedência verificável. [Documentação oficial yt-dlp](https://github.com/yt-dlp/yt-dlp/blob/master/README.md), [Releases oficiais](https://github.com/yt-dlp/yt-dlp/releases)

**Confiança Windows** — Assinatura de catálogo/GPG demonstra procedência, mas não comprova aceitação Authenticode/SAC. Cobertura de execução precisa contemplar o binário e componentes carregados/extraídos, sem remover marca de origem, alterar a política ou confiar em certificado de teste. O catálogo só oferece candidatos qualificados. A assinatura e disponibilização desse catálogo e dos binários dependem do responsável pela distribuição e das condições R01. Nenhuma origem de atualização do YouFy, chave de produção ou certificado está disponível por suposição. Ausência desses recursos bloqueia atualização, preservando a versão instalada, e não é apresentada como problema solucionado. [Microsoft — código distribuído e SAC](https://learn.microsoft.com/en-us/windows/security/application-security/application-control/smart-app-control)

**Concorrência** — Uma operação não terminal por ferramenta. Download e verificação da candidata podem ocorrer enquanto a atual é usada, em diretório distinto. WAITING_IDLE fecha novas aquisições do extrator, aguarda inspeções/downloads existentes e só então realiza a troca curta. O processo captura a versão selecionada antes de iniciar e mantém seu lease até o encerramento de filhos. Exportação e FFmpeg não são bloqueados pela troca do extrator. Cancelamento antes da ativação reabre admissões na versão atual.

**Recuperação** — Manter referência à anterior ainda confiável e revalidá-la no rollback. Ativação usa diretório de versão fechado/sincronizado e ponteiro transacional com generation. Queda deixa operação reconciliável antes de novas aquisições. Falha operacional local comprovada restaura a anterior e registra ROLLED_BACK. Erros de rede ou indisponibilidade de vídeos não provam regressão do binário e não fazem downgrade automático. Restauração manual é ação confirmada e não reduz a maior sequência de catálogo já aceita.

**Limites de engenharia** — Metadados de até 1 MiB, binário até 128 MiB e área gerenciada até 512 MiB, preservando ativa/anterior/leases. Verificação de até dois minutos, download de até dez minutos e até cinco redirecionamentos entre hosts aprovados. Cada URL e destino DNS precisa de validação contra acesso local/privado. Downloads também entram no orçamento temporário existente. Comparar tags estáveis por componentes numéricos e identidade do release, sem ordenar strings ou escolher nightly. Candidato incompatível com Deno/EJS, FFmpeg, YouFy ou plataforma é recusado, sem atualizar automaticamente as demais ferramentas.

**Alternativas avaliadas** — -U altera executável sem coordenação com a fila e é rejeitado. Atualizar o instalador completo continua alternativa operacional, mas não atende a independência pedida. Aceitar apenas checksums transportados na mesma conexão não oferece uma âncora independente. Chamar atualização do renderer ou expor IPC de escrita/executáveis viola os limites arquiteturais. Manter a versão empacotada imutável como fallback qualificado facilita recuperação sem precisar de privilégio administrativo.

**Evidências pendentes** — Disponibilização do catálogo e âncora de produção, direito/cobertura de assinatura dos binários, testes reais com SAC e qualificação de candidatos. Não assumir que um release upstream recente corrige a causa das falhas de importação existentes. Os cenários novos complementam os gates anteriores.

**Correções aprovadas após análise** — Cancelamento e ativação disputam uma única transação com estado/version da operação, cancelamento, geração da ferramenta e zero usuários sob gate. Preparação física anterior ao compromisso não autoriza ativação se o cancelamento vencer. Antes de trocar uma versão empacotada, preservar cópia privada imutável com as mesmas evidências de procedência, integridade e confiança. Separar origin de storage_location para manter a recuperação após substituição do instalador, sem duplicar o artefato. Ausência de espaço ou confiança impede a troca. A cópia não muda o requisito de catálogo para artefatos obtidos por atualização independente.

**Disponibilidade sem extrator** — ToolStatus e ToolOperation omitem versões desconhecidas. availability distingue AVAILABLE, TEMPORARILY_BLOCKED e UNAVAILABLE. Configurações e verificação ficam acessíveis se o backend fundamental estiver disponível. Atualizar exige candidato qualificado e geração válida, com origem opcional quando desconhecida. Restaurar exige referência à anterior conhecida e revalidável. O registro inicial de runtime existe com geração 1 mesmo sem versão ativa. Nenhuma mensagem substitui versão desconhecida por um número fictício.
