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

**Qualificação** — Conferir release-inputs/provenance e arquivos reais. Manifesto novo inclui versão observada de cada ferramenta, dependências e arquitetura. Rodar sondas com os mesmos caminhos, ambiente reduzido, diretórios protegidos e contenção usados em produção. Capturar falha de carga de DLL e Deno, não apenas sucesso de --version em um shell com PATH completo. Testar importação, playlist, extração autorizada, recorte, metadados e capa. Nunca executar atualização automática de upstream dentro do aplicativo.

## R04 — Diagnósticos por etapa

**Decisão** — Reutilizar ProcessRunner.Result como fatos de execução e criar uma representação pequena de falha com stage, code, retryability e causa original em memória. Adaptadores interpretam sua ferramenta. Persistir somente representação sanitizada, consultável por operação ou tarefa.

**Fundamentação** — ImportSessions descarta causas em UNAVAILABLE. YtDlpImportSource devolve lote vazio em erros de inspeção. ConversionQueue reduz erros de extração a CONVERSION_FAILED. RestrictedProxy encerra túneis sem informar o motivo ao chamador. Corrigir essas perdas antes de ajustar heurísticas da origem. Preservar causes e suppressed na execução, sem serializar Throwable, argumentos brutos, stack trace bruto ou stderr bruto no banco ou na resposta.

**Decisões operacionais** — Gerar operationId e itemId antes da inspeção. ProcessRunner recebe contexto de operação e produz outcome, exitCode, tool e versão do catálogo de bootstrap. Distinguir cancelamento USER, SHUTDOWN e RESOURCE_LIMIT. Proxy comunica resumo local por operação com HOST_NOT_ALLOWED, DNS_REJECTED, CONNECT_TIMEOUT, TUNNEL_TIMEOUT e CAPACITY_REJECTED. Restrição do proxy é fato local, sem concluir que o conteúdo é privado. SECURITY_BLOCKED exige evidência do sistema. Um spawn UNKNOWN isolado continua causa não determinada.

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

**Recursos** — Preservar 4 GiB agregados de temporários, margem de 512 MiB por volume, até 100 itens por ZIP, saída por áudio de 512 MiB, entrada até 1 GiB e um gerador global de ZIP. Áudios retidos entram na contabilidade antes de despachar workers. Transferir/reduzir leases sem contagem dupla. Para ZIP, reservar também headroom proporcional ao arquivo que será gerado. Quando faltar espaço, priorizar exportações prontas que liberam retenção e suspender novas admissões ao processamento, sem manter worker bloqueado nem apagar áudio recuperável. Se a pressão não puder ser resolvida automaticamente, informar exportação ou descarte necessários. Uma previsão nunca autoriza exceder o teto real.

**Recuperação** — Modificar a ordem de startup que atualmente chama reapWorkspaces antes da reconciliação. Primeiro carregar referências, reconciliar publicações e áudios retidos, restaurar contabilidade e só depois limpar órfãos próprios e despachar. Concessões efêmeras não são reconstituídas a partir de seu UUID. Destinos autorizados pela preferência persistida são revalidados. Demais lotes voltam a AWAITING_DESTINATION após reinício, preservando o caminho interno somente para comparação e apresentação sanitizada.

## R09 — Migração, legado e limpeza

**Decisão** — Migrations novas V7–V9 aditivas. Não alterar V1–V6. Não gerar lotes retroativos. Acrescentar queue_hidden_at independente de history_visible. Preservar a cadeia retry_of com um sucessor por tentativa. Configuration antiga continua legível. Recuperação manual permanece no histórico.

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
