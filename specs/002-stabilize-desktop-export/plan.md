# Plano incremental — YouFy v0.1.3

**Branch Git observada** — feature/v0.1.3.

**Diretório funcional** — specs/002-stabilize-desktop-export. O preparador do Spec Kit reporta o identificador funcional 002-stabilize-desktop-export, independente da branch Git.

**Data** — 2026-12-23.

**Especificação** — [spec.md](./spec.md), incluindo recuperação individual de ZIP acima do limite e fechamento do lote após ZIP parcial bem-sucedido.

## Resumo

Preservar o monólito modular Java, Angular no renderer e Electron para ciclo de vida e integração nativa. Acrescentar diagnósticos por etapa, recortes normalizados, confirmação coletiva no Angular, intenção durável de exportação, retenção recuperável de áudio e visibilidade persistente da fila.

Reutilizar publicação individual segura. ZIP automático usa staging privado no destino e um gerador compartilhado com a exportação manual. Separar conversão concluída de exportação concluída. Migrations aditivas preservam os dados, sem criar exportações retroativas.

A solução Windows está condicionada a cadeia de confiança e testes reais. O certificado/serviço e a cobertura das dependências ainda não estão disponíveis ou comprovados. Este plano não declara o Smart App Control resolvido.

## Contexto técnico

| Aspecto | Decisão |
| --- | --- |
| Linguagens | Java 21, TypeScript 5.9.3 e SCSS existentes. |
| Desktop/frontend | Electron 45.8.2, electron-builder 26.18.1, Angular 21.2.28, RxJS 7.8.2 e Signals. Preservar identidade visual, Inter, Lucide e componentes atuais. |
| Backend | Spring Boot 4.2.0 e Spring Data JPA existentes, Hibernate/dialeto 7.4.15.Final e Flyway 12.11.0 observados no pacote. Manter gerenciamento Maven. |
| Banco | SQLite JDBC 3.55.0.0/SQLite 3.55.0 como base, WAL, synchronous FULL, foreign_keys e timeout existentes. Repositórios afetados continuam com JdbcTemplate/DatabaseWrites, preservando JPA. |
| Mídia | yt-dlp 2026.12.12, Deno 2.9.9 e FFmpeg/FFprobe n9.1-55-g7b14643730-20261220 são a base investigada. Compilação estável FFmpeg 9.1 é candidata a avaliar, sem substituir o artefato antes da qualificação. |
| Comunicação | REST local, SSE único, IPC restrito e controle privado por stdin. Protocolo de bootstrap v2 no novo pacote. |
| Testes | JUnit 5.14.3, Mockito, SQLite/diretórios isolados, Vitest 4.1.0, jsdom 27.4.0 e testes desktop existentes. Sem dependência nova selecionada. |
| Plataforma | Windows 11 x64, dois ambientes limpos distintos com Smart App Control ativo e um ambiente v0.1.2 para atualização. Sem nova qualificação Linux nesta versão. |
| Escala | Um usuário, uma instância, até 1.000 tarefas ativas e simultaneidade configurável de 1–4. |
| Recursos | 4 GiB de temporários agregados, margem de 512 MiB por volume, 1 GiB de entrada e 512 MiB de áudio por conversão. ZIP até 100 arquivos, teto de 2 GiB com reserva operacional atual e uma geração global. |
| Desempenho | Requisições não aguardam conversão ou ZIP automático. Progresso até duas atualizações por segundo por tarefa. I/O longo fora de transações e locks de snapshot. |

As versões descrevem a base observada, sem alegação de qualificação completa em Windows protegido. Dependências externas estão em [research.md](./research.md).

## Verificação da constituição

| Princípio | Gate inicial e reavaliação após desenho |
| --- | --- |
| I — Qualidade | Conforme. Nomes em inglês, modelos pequenos e reutilização de mecanismos existentes. |
| II — Arquitetura | Conforme. Java mantém regras. Electron concede destinos e gerencia processos. Angular apresenta e confirma decisões. |
| III — Testes | Conforme no desenho. Casos unitários, integração, migração, regressão e Windows real em quickstart. Execução pertence à implementação. |
| IV — Segurança | Conforme no desenho. Proxy, contenção, validação, ACL e limites mantidos. Áudio recuperável tem retenção protegida e orçamento restaurável. Release depende da prova Windows. |
| V — Documentação | Conforme. Documentos em português, decisões justificadas e rastreabilidade por requisito. |
| VI — Desenvolvimento | Conforme. Escopo limitado ao incremento, SQLite e dados preservados. Nenhuma contratação ou mudança de licença autorizada por este plano. |

Sem desvio constitucional proposto. Ausência de assinatura qualificada é impedimento de entrega, sem exceção implícita aos critérios.

## Estrutura do projeto

### Documentação deste incremento

```text
specs/002-stabilize-desktop-export/
├── spec.md
├── research.md
├── plan.md
├── data-model.md
├── contracts/
│   ├── rest.md
│   ├── errors.md
│   ├── sse.md
│   ├── ipc.md
│   └── tool-update.md
├── quickstart.md
└── checklists/requirements.md
```

tasks.md pertence à etapa posterior. Os contratos são deltas normativos sobre a base, sem reescrever endpoints não afetados.

### Componentes afetados na implementação futura

```text
backend/src/main/java/io/youfy/
├── foundation/   ProcessRunner, DatabaseWrites, LocalApi e diagnóstico
├── importing/    ImportSessions, YtDlpImportSource e RestrictedProxy
├── conversion/   ConversionOptions, ConversionPreviewController, IndividualConversion, Mp3Encoder
├── queue/        ConversionQueue, QueueRepository, QueueWork, QueueController, QueueEvents
├── storage/      Publications, PublicationStore, StoragePaths, StorageBudget,
│                ExportController, NativeStorage e serviços de lote/retenção/ZIP
└── history/      projeção de exportação e recuperação legada
backend/src/main/resources/db/migration/   novas V7–V9
backend/src/test/java/io/youfy/            testes dos domínios afetados
frontend/src/app/
├── conversion/  modo, recorte e qualidade coletiva
├── queue/       projeção, recuperação e limpeza
├── history/     resultados ZIP e recuperação antiga
└── storage/     concessões e contratos existentes
electron/        main, preload, tests, release-inputs e configuração de empacotamento
scripts/         inventário, assinatura condicional e validação do pacote
```

Não reorganizar módulos sem relação com os requisitos. Adaptador de build do provedor de assinatura só entra depois da decisão e justificativa.

## Fase 0 — Resultado da pesquisa

[research.md](./research.md) consolida R01–R09. Questões funcionais foram resolvidas. Hipóteses de execução são provas pendentes, não causas confirmadas.

1. Qualificar confiança de cada componente afetado, inclusive DLLs e extrações. Criar perfil de release que exija a cadeia aprovada e falhe se faltar credencial ou cobertura. Não identificar artefato sem assinatura como release qualificado.
2. Distribuir SQLite JNI do mesmo release do JAR, verificar assinatura, hash, arquitetura e versão e provar o módulo carregado. O fallback do Xerial precisa falhar de forma controlada quando não qualificado.
3. Preservar restrições de rede, processos, ferramentas e origem. Corrigir perda de diagnóstico antes de flexibilizar qualquer comportamento de extração.
4. Normalizar recorte ao par efetivo existente. Qualidade coletiva continua representada pelos booleanos individuais atuais.
5. Tornar retenção, orçamento e publicação recuperáveis antes de automatizar ZIP.

## Fase 1 — Desenho incremental

### Responsabilidades e dependências

ProcessRunner registra fatos, preserva a causa Java e mantém ambiente mínimo, limites e encerramento de árvore. Adaptadores YtDlpImportSource/Mp3Encoder interpretam a ferramenta. RestrictedProxy informa evidência local por operação, mantendo domínios e validação DNS. ImportSessions atribui identidade antes de executar inspeção.

ConversionQueue continua admitindo e agendando conversões. Worker transfere o MP3 validado à retenção durável antes de fechar Output, confirma COMPLETED e sinaliza exportação. Não gera ZIP no worker de conversão.

Serviço de lote no domínio storage coordena participantes e publicação. Evitar dependência circular entre queue e storage. O serviço depende de contratos de leitura de participantes/artefatos e emite mudanças de domínio. A fila consome essas mudanças para atualizar projeções e seu canal de eventos. Controllers permanecem limitados ao protocolo.

PublicationStore continua responsável por MP3 definitivos. Extrair de ExportController somente a lógica necessária à reutilização segura de ZIP, preservando seu streaming manual. O gerador e o limitador são globais entre manual e automático.

### Admissão e conversão

Angular prepara modo e prévia. Java revalida intervalos, avisos, capas, destino e capacidade. Individual mantém aceitação parcial por item. ZIP admite a seleção atomicamente para impedir exportação automática de conjunto reduzido sem aprovação.

Persistir lote, participantes, tentativas e idempotência na mesma transação curta. Preservar limite ativo e ordem do claim existente. Falta de reserva mínima mantém tarefa pendente sem ocupar worker. Depois de converter, registrar transferência recuperável do MP3, eliminar fonte/capa dispensáveis, confirmar áudio AVAILABLE e só então conversão COMPLETED.

Individual publica pelo fluxo existente. Falha de exportação preserva conversão concluída e áudio. ZIP aguarda tentativas e aprovação parcial quando necessária. A liberação de áudio requer resultado confirmado ou descarte autorizado, fora da transação.

### Publicação e cancelamento

Preservar PREPARING, RESERVED e CONFIRMED. A reserva transacional verifica seleção, versão, autorização e ausência de cancelamento. Cancelamento pode vencer antes da reserva. Depois dela, responder PUBLICATION_COMMITTED e reconciliar, sem apagar definitivo.

PublicationStore.reserve hoje exige PROCESSING. No fluxo novo, permitir reserva de tarefa COMPLETED somente com áudio íntegro e participante EXPORTING. Manter a condição legada para os fluxos antigos. UNIQUE em audio_result.task_id impede segundo MP3 definitivo da mesma tentativa.

ZIP usa export_result próprio, com seleção congelada. Queda entre criação final e confirmação exige comparar identidade, tamanho e digest. Nome existente sozinho não prova que o resultado pertence ao aplicativo. ZIP parcial bem-sucedido fecha o lote. Tentativas posteriores formam novo envio com escolha de modo e vínculo retry_of. ZIP_SIZE_LIMIT permite effectiveMode INDIVIDUAL após aprovação explícita, mantendo requestedMode ZIP.

### Recursos e recuperação

Transferir/reduzir leases do áudio retido sem liberar bytes ainda em uso ou contabilizar duas vezes. Restaurar contabilidade de áudios e estágios antes do despacho. Gerar ZIP em staging privado no volume final evita terceira cópia integral. Separar bytes existentes/reservas dos processos ativos da previsão de capacidade para o ZIP. Durante as conversões, essa previsão é informativa e não mantém lease exclusivo que impeça concluir o próprio lote. Reservar capacidade exclusiva de geração somente quando o lote estiver READY, verificando espaço físico por volume e o orçamento agregado durante a execução.

Priorizar exportações prontas que liberam retenção antes de novos downloads. Não segurar o semáforo enquanto aguarda conversões, recursos ou decisão. Falta de espaço mantém trabalho aguardando e informa exportação/descarte necessários, sem apagar recuperáveis. Resíduos após crash contam no orçamento até limpeza comprovada.

Comprovar progresso por etapas com 1.400 MiB retidos, última entrada de 1.024 MiB e áudio novo de 400 MiB. A fase de conversão usa 2.824 MiB, e retenção mais ZIP de aproximadamente 1.800 MiB usa 3.600 MiB. A previsão antecipada de ZIP não pode ser adicionada como lease exclusivo aos 2.824 MiB e bloquear a conversão. Aplicar as margens reais e tamanhos de staging nos testes. Falta física real ou competição entre lotes ainda exige espera/ação segura, sem prometer progresso quando o conjunto não couber.

Recuperação de áudio MISSING em tarefa COMPLETED exige confirmação explícita, ausência de áudio íntegro e de publicação comprometida e uma nova tentativa vinculada. Manter o estado da tentativa anterior. Em lote aberto, trocar apenas o participante atual. Em lote fechado, exigir novo envio e modo escolhido novamente. ZIP parcial inclui todas as faixas disponíveis e íntegras, excluindo somente falhas, cancelamentos e áudios inutilizáveis.

No modo individual, agregar estados conforme data-model.md. Com trabalho ativo ou falha recuperável o lote permanece aberto. Ao finalizar sem pendências, todas exportadas levam a COMPLETED, exportadas combinadas com conversões canceladas levam a PARTIALLY_COMPLETED e todas as conversões canceladas levam a CANCELLED terminal. finished_at preenchido distingue fechamento de cancelamento recuperável de exportação.

Startup ordenado por migrations, catálogo/sondas, referências persistentes, reconciliação de transferências/publicações, integridade e ACL, orçamento, limpeza de órfãos próprios, recuperação de conversões interrompidas e despacho. Rever reapWorkspaces, que hoje antecede reconciliação e limpa workspaces sem referência aos novos retidos.

Encerramento interrompe novas reivindicações, sinaliza workers e gerador e preserva estados/áudios recuperáveis. Reserva já comprometida é confirmada ou reconciliada no próximo startup. Concessões SESSION expiram por geração. Preferências persistidas só autorizam após revalidação. Caminhos antigos não reconstituem concessão por si.

### Frontend, histórico e limpeza

Reutilizar ConversionPreview, drafts e serviços de destino. Adicionar modo e nome ZIP antes da fila. Card coletivo deriva estado dos fingerprints de aviso, independente da assinatura global da prévia. Recorte valida limites separados e envia milissegundos inteiros.

Manter store global Signals e SSE. Ordenar somente a apresentação por createdAt/id decrescente, sem mudar claim. Retirar salvar/ZIP da fila normal. Ações contextuais cobrem nova tentativa de exportação, destino, parcialidade e recuperação individual por limite.

Limpar lista usa prévia de IDs/versões e perdas recuperáveis. Mudança concorrente exige nova revisão. Alterar queue_hidden_at e marcar descartes autorizados em transação, removendo recursos depois. Preservar history_visible e definitivos. Histórico amplia resultados ZIP e mantém recuperação manual antiga.

### Persistência e contratos

Desenho em [data-model.md](./data-model.md). V7–V9 são aditivas, preservando V1–V6. JSON schemaVersion=2 guarda intenção independente de recorte e as colunas antigas guardam o par efetivo. Ausência do vínculo de lote identifica legado sem backfill automático.

Contratos em [REST](./contracts/rest.md), [erros](./contracts/errors.md), [SSE](./contracts/sse.md) e [IPC](./contracts/ipc.md). Incorporar o delta ao OpenAPI completo e validar estruturalmente antes de implementar novos endpoints. Atualizar LocalApi por rota/corpo/cabeçalho, sem permissões genéricas.

## Sequência de entrega e checkpoints

| Etapa | Dependências e checkpoint |
| --- | --- |
| 1 — Qualificação e diagnóstico | Inventário e R01–R04. Códigos por etapa, causas e sanitização verificáveis. Registrar impedimento externo de confiança. |
| 2 — Recorte e qualidade | Contratos de validação existentes. Quatro combinações e confirmação coletiva testadas. Pode avançar enquanto assinatura é obtida. |
| 3 — Dados e retenção | Modelo e contratos validados. Migrar cópia v0.1.2 e recuperar áudio sem exportação retroativa. |
| 4 — Individual | Retenção e publicação. Exportação única e nova tentativa sem reconversão. |
| 5 — ZIP | Dados, retenção e gerador compartilhado. Parcialidade, limites, corrida e recuperação individual aprovadas. |
| 6 — Fila e legado | Projeções/visibilidade. Limpeza persistente, histórico e ressincronização. |
| 7 — Release Windows | Cadeia de confiança disponível e demais etapas aprovadas. Dois Windows limpos protegidos, atualização e regressão. Sem prova, gate bloqueado. |

Esta sequência orienta tarefas futuras, sem implementá-las nesta etapa.

## Rastreabilidade e testes

| Requisitos | Decisão/componentes | Aceite |
| --- | --- | --- |
| RF-013-001–004 | R01–R03, bootstrap/assinatura/SQLite | CS-013-001 e provas Windows reais. |
| RF-013-005–008 | R04, importing/foundation/queue | CS-013-002, classificação, causas e sanitização. |
| RF-013-009 | R05, formulário/preview/options/FFmpeg | CS-013-003, quatro combinações e dados antigos. |
| RF-013-010–011 | R06, ConversionPreview | CS-013-004, fingerprints e estado parcial. |
| RF-013-012–014 | R07, lote/publicação | CS-013-005, MP3 único e ZIP sem MP3 adicional. |
| RF-013-015–016 | R07–R08, ZIP/budget/decisão | CS-013-006–007, limites e concorrência global. |
| RF-013-017–020 | R07–R08, retenção/publicação/concessão | CS-013-006, recuperação sem reconversão. |
| RF-013-021–023 | R09, queue/store/visibilidade | CS-013-008, ordem e limpeza concorrente. |
| RF-013-024–025 | R09, migration/history | CS-013-001/009, legado e participação em ZIP. |
| RF-013-026–033 | R10, atualizador/registro de uso/configurações | CS-013-010, atualização, autenticidade, concorrência, rollback e SAC. |

## Riscos e gates finais

| Risco | Mitigação |
| --- | --- |
| Certificado/serviço/DLL assinada indisponível | Responsável pela distribuição deve resolver a dependência externa. Gate Windows não fica concluído antes da prova. |
| Binários upstream fora da cobertura de assinatura | Inventário dos carregados/extraídos. SignPath OSS não resolve automaticamente assinatura de terceiros. |
| Fallback SQLite | Verificação antecipada e prova do módulo. Falhar sem biblioteca não qualificada, preservando dados. |
| Hipótese tratada como causa de extração | Reproduzir com diagnóstico por etapa sem reduzir proteção. |
| Limpeza destrutiva de retidos | Reaper referencial, ordem de startup e descarte com revisão de versão. |
| Pressão de disco | Headroom, staging único e orçamento restaurável. Ação explícita para descarte. |
| Duplicação após crash | Reserva, unicidade, identidade/digest e reconciliação antes de retentar. |
| Interpretação retroativa do legado | Vínculo nulo, sem lote retroativo e regressão de perfil v0.1.2. |
| Nova rota aberta ou negada indevidamente | Testes de LocalApi e preflight por contrato. |

Verificação constitucional após desenho aprovada, sem exceções. A geração de tarefas pode seguir com os gates registrados. Distribuição Windows permanece pendente de evidência externa. Validação futura em [quickstart.md](./quickstart.md).

## Extensão de 2026-12-25 — atualização independente do yt-dlp

HU-013-09 acrescenta somente a atualização manual do extrator. A decisão anterior de não fazer atualização autônoma continua válida. Regras e pesquisa em R10, dados em data-model.md e contrato em [tool-update.md](./contracts/tool-update.md).

### Responsabilidades e caminhos

Manter regras no backend. Acrescentar ToolUpdateService, ToolInstallationRepository e ToolUsageRegistry em backend/src/main/java/io/youfy/foundation/, reutilizando ProcessRunner, diagnóstico, JCA e verificação Windows qualificada da US1. ToolCatalog passa a resolver a seleção efetiva do yt-dlp por execução e a expor sua versão, origem e geração. Versões de outras ferramentas continuam determinadas pelo pacote.

YtDlpImportSource adquire lease antes de inspeção/download, recebe caminho absoluto/digest/geração imutáveis e libera depois do encerramento dos filhos. O gate de atualização é único para ambas as operações e não depende do semáforo de ZIP. Espera por usuários não ocupa worker de conversão nem cancela importações/downloads existentes. A fila pode continuar convertendo material já obtido com FFmpeg.

ConversionQueue e ImportSessions consultam o gate antes de admitir novo trabalho que usará yt-dlp. Durante a troca, mantêm esse trabalho pendente com feedback, sem despachar worker para aguardar um lock. As sondas do atualizador usam uma autorização interna exclusiva da operação. Após fechar o gate, o proprietário pode testar a candidata sem tentar adquirir o lease comum que ele próprio suspendeu.

Main informa a raiz tools/yt-dlp aprovada sob dados do usuário. Renderer apenas usa REST/SSE autenticados. Acrescentar seção de versão/verificação/atualização/restauração em frontend/src/app/settings/, usando componentes e estados existentes. Nenhum acesso a arquivos ou comando genérico via IPC. Preservar qualidade, destino e simultaneidade em GET/PUT /settings.

### Distribuição, autenticação e persistência

Binário empacotado fica em resources/media/yt-dlp.exe. Atualização usa diretórios privados imutáveis tools/yt-dlp/versions por identidade de artefato. V10__managed_tool_updates é aditiva e não toca V1–V9. Registrar a versão empacotada após bootstrap validado, sem download retroativo. Seleção gerenciada compatível sobrevive a reinício/upgrade do YouFy.

Catálogo de candidatos assinado e mantido pelo responsável é independente do instalador. Origem fixa e âncora de produção são requisitos externos de distribuição a configurar e qualificar, sem pressupor serviço em nuvem pago. O catálogo vincula release estável, hashes, arquitetura, combinação de ferramentas e provas de assinatura. Usar verificação JCA estabelecida com política fixa e chave distribuída por canal confiável. A qualificação upstream verifica os checksums assinados oficiais. Nenhum binário é executado para sondagem antes de verificar integridade, procedência e confiança Windows.

Cliente de atualização tem allowlist própria, TLS, validação de DNS/endereço público e redirecionamentos, sem expandir RestrictedProxy de conteúdo. Limites, validade e sequência do catálogo estão no contrato. Download preserva ativa/anterior e usa leases de espaço. Atualizador recusa candidato não qualificado mesmo que upstream ofereça release mais recente. A ausência de chave/catálogo/cobertura SAC mantém a atualização indisponível, sem transformar esse impedimento em requisito de desligar proteção.

### Troca, rollback e diagnóstico

Persistir CHECK/UPDATE/ROLLBACK. Preparar e verificar candidata, fechar novas aquisições, aguardar usuários, ativar por ponteiro transacional e testar ainda sob gate. Confirmar SUCCEEDED ou restaurar anterior revalidada com ROLLED_BACK. Crash é reconciliado antes de liberar o extrator. CANCELLED só é possível antes da ativação comprometida. Não usar falha de rede ou restrição da origem como sinal automático para downgrade.

O compromisso usa uma única transação com operação em WAITING_IDLE, version esperado, ausência de cancelamento confirmado e geração da ferramenta esperada, sob gate com zero usuários. O cancelamento usa a mesma serialização e incrementa version. Se vencer, nenhuma troca ocorre, inclusive quando staging já estiver renomeado. Se perder, responder TOOL_UPDATE_COMMITTED. Reconciliar somente os estágios próprios sem comprometer a seleção atual.

Antes da primeira troca que torne o binário empacotado a versão anterior, preservar seus bytes em cópia privada, imutável e verificada na área gerenciada. Separar origin de storage_location. Atualizar a localização da referência somente no compromisso protegido, mantendo digest/procedência e sem duplicar o artefato. Falha de preservação bloqueia ativação. Upgrade posterior do YouFy registra/verifica seu novo pacote, sem sobrescrever a cópia recuperável nem a seleção gerenciada compatível.

Registrar etapa TOOL_UPDATE, origem/destino, resultado e diagnóstico sanitizado. Publicar progresso/estado no SSE existente e recuperar por consulta. Revalidar integridade e confiança antes de rollback manual. Nenhuma versão confiável disponível deixa o extrator indisponível, preservando navegação, histórico e demais dados.

Diagnósticos de cada execução usam installationId, versão, digest e geração capturados de seu lease, não uma leitura tardia da seleção atual ou do inventário inicial. A instalação lógica e o hash podem ser preservados no diagnóstico sem caminhos privados. Em ausência de versão ativa, a resposta omite activeVersion/activeOrigin e fromVersion desconhecida. availability é AVAILABLE, TEMPORARILY_BLOCKED ou UNAVAILABLE. Com o backend fundamental acessível, verificação continua permitida, atualização exige candidato qualificado/geração válida e rollback exige anterior revalidável. Representar e testar esses estados sem bloquear a edição das demais preferências.

### Sequência e aceite

Fundação/catálogo e mecanismos de confiança precedem o atualizador. A nova fase US9 entra antes da revisão transversal, após as histórias existentes, com testes próprios de autenticação, concorrência, interrupção e rollback. A regressão final e os dois Windows protegidos incluem atualização e restauração. RF-013-026–033 e CS-013-010 ficam rastreados às novas tarefas. Dependências externas de assinatura e origem do catálogo permanecem gates explícitos, sem declaração de resolução.

Reavaliação constitucional da extensão conforme no desenho. Persistência, download, execução e interface mantêm separação de responsabilidades, restrições, limites e testes mandatórios. Nenhuma biblioteca nova de produção foi selecionada nesta etapa.
