# Atualização independente do yt-dlp — contrato incremental

Extensão de 2026-12-25. Base /api/v1 e autenticação local existentes. Não alterar GET/PUT /settings de qualidade, armazenamento e simultaneidade. A seção de ferramentas das configurações usa as rotas abaixo, sem URLs, comandos, chaves ou caminhos fornecidos pelo renderer.

## REST

| Operação | Entrada | Resposta |
| --- | --- | --- |
| GET /tools/yt-dlp | Nenhuma | 200 ToolStatus com versão ativa/anterior, origem, geração, última verificação, candidato qualificado e operação corrente, quando existentes. |
| POST /tools/yt-dlp/check | Corpo vazio | 202 ToolOperation. Atualiza catálogo autenticado e compatibilidade, sem baixar o executável nem alterar a seleção ativa. |
| POST /tools/yt-dlp/update | candidateId e expectedGeneration | 202 ToolOperation. Exige candidato opaco de catálogo autenticado conhecido, confirmação explícita no Angular e geração atual. |
| POST /tools/yt-dlp/rollback | expectedGeneration e confirm=true | 202 ToolOperation. Seleciona somente a versão anterior conhecida, revalidada, sem aceitar downgrade arbitrário. |
| GET /tools/yt-dlp/operations/{id} | UUID | 200 ToolOperation persistida, ou 404. |
| POST /tools/yt-dlp/operations/{id}/cancel | expectedVersion | 200 ToolOperation. Permitido antes de ACTIVATING. Após compromisso, 409 TOOL_UPDATE_COMMITTED e consulta do resultado. |

ToolStatus contém tool='yt-dlp', generation, activeVersion opcional, activeOrigin opcional (PACKAGED ou MANAGED), previousVersion opcional, rollbackAvailable booleano, checkedAt opcional, candidate opcional, currentOperation opcional e availability. Ausência de versão ativa conhecida/utilizável omite activeVersion e activeOrigin, sem texto fictício como número de versão. Candidate contém id opaco, version, releaseId e compatibilityStatus. Nenhum desses campos contém caminho privado, assinatura bruta ou URL de download. candidateId é invalidado se o catálogo expirar, a política mudar ou a compatibilidade deixar de valer.

ToolOperation contém id, kind (CHECK, UPDATE ou ROLLBACK), state, version, fromVersion opcional, targetVersion opcional, createdAt, updatedAt, progress opcional, errorCode/diagnosticId opcionais e cancelAllowed. fromVersion é omitido se não houver origem conhecida. targetVersion é obrigatório para ROLLBACK e para UPDATE ao chegar a WAITING_IDLE. Estados em data-model.md são normativos. Apenas uma operação de ferramenta não terminal é permitida. Repetir update/rollback com os mesmos argumentos enquanto a operação existir devolve a mesma operação. Pedido diferente retorna 409 TOOL_UPDATE_BUSY. Geração divergente sem replay reconhecido retorna 409 TOOL_GENERATION_CONFLICT.

availability é AVAILABLE quando a seleção atual estiver utilizável e o gate permitir aquisição, TEMPORARILY_BLOCKED durante WAITING_IDLE/ACTIVATING que suspende novas aquisições, ou UNAVAILABLE quando nenhuma versão puder ser usada com segurança. Verificação continua disponível com o backend acessível. Atualização exige candidato qualificado e generation válida, mesmo que não haja versão ativa. Restauração exige anterior conhecida/revalidável e rollbackAvailable=true. Falta de anterior retorna TOOL_ROLLBACK_UNAVAILABLE. Uma operação de verificação sem extrator conhecido mantém fromVersion ausente. A geração inicial de ferramenta é 1 e existe mesmo sem seleção ativa. A interface distingue essas condições sem impedir edição das demais preferências.

O compromisso da ativação compara atomicamente estado WAITING_IDLE, version da operação, ausência de cancelamento confirmado e expectedGeneration, sob gate que assegura zero usuários. Cancelamento usa a mesma serialização e incrementa a versão da operação. Se vencer antes do compromisso, impede a troca mesmo se o diretório já estiver preparado. Se perder, retorna TOOL_UPDATE_COMMITTED. O resultado é verificado por consulta, sem prometer que cancelamento tardio reverte uma versão já ativada.

O novo frontend atualiza a seção via SSE e usa GET após navegação, reconexão ou reinício. Falha do atualizador não altera os estados das conversões existentes nem impede navegação. Consultas de configurações continuam disponíveis quando a ferramenta estiver indisponível.

## SSE e IPC

Acrescentar tool.update.state e tool.update.progress ao canal /events existente. Payload usa generation/sequence de eventos e operation com version. A geração da seleção de ferramenta é toolGeneration, distinta da geração do backend. Limitar progresso a duas atualizações por segundo e publicar somente estados confirmados. Ao reconectar, consultar ToolStatus e a operação atual, pois SSE não é log durável.

Nenhum método IPC genérico novo. Main fornece o diretório gerenciado aprovado no bootstrap privado e continua responsável pela janela, encerramento e resolução de recursos. O backend coordena atualização e usuários do extrator, com primitivas de verificação de confiança do Windows qualificadas e a mesma política do pacote. Renderer não escreve executáveis nem invoca verificadores. A interface de concessão de pastas de áudio permanece inalterada.

## Autenticidade e política de candidatos

Consumir catálogo de atualização mantido para o YouFy, autenticado por assinatura destacada com âncora distribuída no pacote, usando verificação estabelecida por JCA. O catálogo contém sequência crescente, validade, release estável, arquitetura, versão, hashes, origem autorizada, evidência upstream e combinação compatível de YouFy/Deno/FFmpeg. O verificador não confia em chave trazida pelo próprio download. Rotação de âncora exige distribuição confiável, sem troca oportunista por rede.

A qualificação upstream ocorre na publicação do catálogo, verificando checksums assinados oficiais e origem do binário. Quando houver reassinatura autorizada para Windows, o catálogo associa o hash upstream ao hash final e às evidências de transformação. O cliente valida assinatura do catálogo, hash do binário final e confiança de execução Windows antes de qualquer sonda. Checksum por HTTPS sem catálogo autenticado não autoriza instalação.

Compatibilidade com Smart App Control exige cobertura do executável e das dependências extraídas/carregadas. Não remover marca de origem do download, criar exceção de política, confiar em certificado de teste ou habilitar execução de binário desconhecido. A confiança não está comprovada somente porque a assinatura de procedência foi verificada. Sem fonte de catálogo, assinatura ou cobertura de execução qualificada, informar TOOL_UPDATE_TRUST_UNAVAILABLE e manter a versão atual.

Origem do catálogo e allowlist de downloads são configuração fixa de distribuição a definir pelo mantenedor, sem endpoint arbitrário do usuário. Usar cliente de atualização separado da política de origens de mídia. Validar TLS, host, porta, DNS público e cada redirecionamento. Não ampliar RestrictedProxy para acomodar GitHub. Manter no máximo cinco redirecionamentos entre hosts fixos aprovados, metadados até 1 MiB, binário até 128 MiB, timeout de verificação de dois minutos e download de dez minutos. Rejeitar downgrade de catálogo pela sequência persistida. A restauração explícita da versão anterior é a exceção operacional autorizada, sem reduzir essa sequência.

## Erros adicionais

TOOL_UPDATE_BUSY, TOOL_GENERATION_CONFLICT, TOOL_UPDATE_COMMITTED, TOOL_UPDATE_CANCELLED, TOOL_UPDATE_NETWORK_ERROR, TOOL_UPDATE_TIMEOUT, TOOL_UPDATE_TRUST_UNAVAILABLE, TOOL_UPDATE_AUTHENTICITY_FAILED, TOOL_UPDATE_METADATA_EXPIRED, TOOL_UPDATE_METADATA_ROLLBACK, TOOL_UPDATE_INCOMPATIBLE, TOOL_UPDATE_STORAGE_LIMIT, TOOL_UPDATE_PROBE_FAILED e TOOL_ROLLBACK_UNAVAILABLE usam o formato de problema e diagnóstico existentes. SECURITY_BLOCKED continua exigindo evidência do sistema. Diagnósticos usam stage=TOOL_UPDATE, versões de origem/destino e operationId, sem URLs sensíveis ou material de assinatura.

Falha de rede comum ao acessar conteúdo, vídeo indisponível e formato ausente não justificam rollback automático. Falha de ativação ou sonda operacional local comprovada permite restauração da anterior revalidada. Se a anterior estiver revogada/inválida, não executá-la, informar indisponibilidade do extrator e preservar os demais dados e ferramentas.

Antes de a versão empacotada se tornar anterior recuperável, preservar cópia imutável verificada na área gerenciada, conforme tool_installation.storage_location. origin continua indicando procedência, separada da localização. Substituir o pacote numa atualização do YouFy não pode invalidar essa cópia. Falha de preservação impede ativar a candidata, mantendo a seleção atual.
