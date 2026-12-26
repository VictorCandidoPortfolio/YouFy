# Configuração e validação incremental — v0.1.3

Guia para validar a implementação futura. A geração deste planejamento não executou os cenários da v0.1.3. Usar os [pré-requisitos existentes](../001-convert-organize-audio/quickstart.md) de Node/npm, Java 21, Maven wrapper e ferramentas locais.

## Preparação

1. Usar perfil isolado e saídas de teste, sem testes de interrupção no perfil pessoal.
2. Copiar um perfil v0.1.2 com aplicativo encerrado e banco/sidecars consistentes. Incluir configurações, capas e arquivos de teste referenciados. Registrar contagens e hashes antes de atualizar.
3. Usar conteúdo autorizado e fixtures controladas. Testes determinísticos usam executáveis controlados, sem depender da disponibilidade do YouTube. Nunca publicar credenciais ou URLs assinadas nos relatórios.
4. Preparar dois Windows 11 x64 limpos e distintos com Smart App Control em aplicação ativa, além do ambiente de atualização. Registrar build, arquitetura e política. Auditoria ou avaliação não substituem proteção ativa.

## Comandos existentes

Após implementar as alterações correspondentes, executar na raiz do repositório.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/verify-setup.ps1
npm.cmd ci
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/verify-builds.ps1
npm.cmd run test:frontend
npm.cmd run test:electron
```

verify-builds executa a verificação Maven e os builds. Para isolar backend, executar em backend.

```powershell
.\mvnw.cmd -B -ntp verify
```

Para execução integrada com perfil de desenvolvimento isolado, usar na raiz.

```powershell
$env:YOUFY_DATA_DIR = Join-Path $PWD '.local/v013-validation'
npm.cmd run dev
```

O comando usa o código presente no checkout. Antes da implementação continua executando o comportamento v0.1.2. Nenhum mock pode ocultar falha da integração real.

## Matriz automatizada esperada

| Área | Casos e evidência |
| --- | --- |
| Diagnóstico | Todas as categorias do catálogo, cause/suppressed em memória, correlação anterior à inspeção, saída truncada e sanitização de tokens/caminhos. |
| Processos/proxy | Ambiente mínimo, caminhos, timeout, encerramento de filhos, política DNS/domínios mantida. Simular bloqueio comprova classificação, sem comprovar compatibilidade SAC real. |
| Recorte | Nenhum limite, só início, só fim, ambos, zero, fim=D, milissegundos, negativos, overflow, null, início=D, fim zero e duração desconhecida. Leitura legada válida. |
| FFmpeg | -ss/-t efetivos, MP3 reproduzível, duração dentro de 0,5 segundo, capa e metadados. Usar áudio local controlado para teste determinístico. |
| Qualidade | Todos/parcial/nenhum, marcar/desmarcar coletivamente, entrada nova, aviso alterado e mudança irrelevante que mantém fingerprint. |
| Admissão | Individual parcial, ZIP atômico, replay após reinício, chave conflitante, concessão expirada e rollback sem tarefas/capas órfãs. |
| Individual | Publicação única, conversão COMPLETED com falha de exportação e repetição sem chamar conversão. Colisão preserva arquivo anterior. |
| ZIP | Integral, parcial aprovado, conjunto vazio, 100/101 arquivos, nomes seguros, tamanho real, concorrência manual/automática e um único gerador global. |
| Recuperação de tamanho | Excesso real permite individuais com destino aprovado, sem reconversão, mantendo modo solicitado no registro. |
| Recuperação de áudio perdido | Remover ou adulterar somente fixture de áudio retido. A tentativa COMPLETED permanece histórica e uma reconversão explicitamente confirmada cria sucessor no lote aberto ou novo envio no fechado. Áudio íntegro e publicação comprometida impedem reconversão. |
| Conjunto parcial | Confirmar todas as faixas disponíveis e íntegras. Rejeitar omissão arbitrária e mudança concorrente de disponibilidade sem nova revisão. |
| Agregação individual | Exportadas com conversões canceladas fecham PARTIALLY_COMPLETED. Todas as conversões canceladas fecham CANCELLED com finishedAt. Falhas recuperáveis ou cancelamento de exportação com áudio mantêm lote aberto. |
| Replay da admissão | Resposta original versionada é preservada após evolução das tarefas/reinício. Validar teto UTF-8 com até 1.000 aceitos, redação e rollback se excedido. |
| Parcial encerrado | PARTIALLY_COMPLETED é fechado. Tentativas posteriores exigem outro envio/modo, com ZIP anterior preservado. |
| Crash/cancelamento | Antes/depois de transferir retenção, reservar, criar final, confirmar e limpar. Um vencedor da corrida, sem duplicata ou arquivo alheio removido. |
| Recursos | Restaurar orçamento com retidos/estágios, transferir/reduzir leases, headroom, margem por volume e pressão sem descarte silencioso. |
| Progresso por etapas | Com 1.400 MiB retidos, entrada de 1.024 MiB e saída de 400 MiB, concluir a conversão sem lease antecipado exclusivo do ZIP. Gerar ZIP aproximado de 1.800 MiB depois, dentro do orçamento e com margens físicas verificadas. |
| Limpeza | Prévia/token, perda informada, cancelamento da confirmação, mudança de versão, novos concluídos, lote ativo, persistência e histórico intacto. |
| Migração | V7–V10 sobre cópia v0.1.2, checksums V1–V6 intactos, dados e arquivos preservados, nenhum lote retroativo e recuperação antiga disponível. |
| SSE/IPC | Snapshot/lotes coerentes, reconexão, limpeza perdida, concessão renovada e rejeição de variantes/frames/caminhos inválidos. |
| Atualização yt-dlp | Catálogo autêntico, validade e sequência, comparação de versões estáveis, download íntegro, arquitetura/compatibilidade, fonte e redirecionamentos aprovados. Recusar chave desconhecida, conteúdo adulterado e candidato sem confiança Windows. |
| Concorrência da ferramenta | Dois pedidos simultâneos, inspeção e download em uso, espera cancelável e troca sem interromper processos. Versão capturada por execução e um único gate de ativação. |
| Rollback e recuperação | Queda antes/depois da troca e sonda, restauração manual, anterior revogada/ausente, atualização do YouFy com seleção gerenciada e falha de rede da origem sem rollback indevido. |
| Cancelamento versus ativação | Disputar cancelamento durante WAITING_IDLE e entre preparo físico e compromisso transacional. Cancelamento vencedor impede troca. Ativação vencedora devolve TOOL_UPDATE_COMMITTED. Conferir estado/version e geração, com um único vencedor. |
| Anterior empacotada preservada | Atualizar independentemente a partir da versão empacotada, substituir depois o pacote do YouFy em ambiente isolado e restaurar a cópia anterior. Conferir origin, storage_location, digest, confiança e falha segura quando não for possível preservar a cópia. |
| Versão dos diagnósticos | Gerar registros de execuções anteriores e posteriores à troca, incluindo persistência atrasada do diagnóstico. Cada um mantém installationId, versão, digest e geração de seu contexto capturado. |
| Configurações sem extrator | Omitir versões desconhecidas, representar AVAILABLE/TEMPORARILY_BLOCKED/UNAVAILABLE, permitir verificação com backend acessível, condicionar atualização a candidato/geração e rollback a anterior revalidável. Não bloquear outras preferências. |

## Validação manual funcional

1. Importar faixas autorizadas e executar as quatro combinações de recorte. Conferir instruções, mensagens e duração.
2. Selecionar pelo menos duas faixas com aviso. Confirmar todas, desmarcar uma, observar parcial e alterar qualidade para conferir invalidação.
3. Escolher individuais e destino antes do envio. Conferir publicação automática com nomes/organização definidos, sem cópia adicional.
4. Escolher ZIP, pasta e nome. Conferir estados separados, conteúdo correto e ausência de MP3 definitivo adicional.
5. Induzir falha parcial. Em uma execução retentar antes de fechar. Em outra aprovar parcial e depois criar novo envio das excluídas, com nova escolha de modo.
6. Induzir falha de exportação com áudios disponíveis. Corrigir destino e retentar sem executar download/conversão.
7. Gerar amostra acima do teto real após conversão. Aprovar recuperação individual e verificar preservação de nomes e arquivos preexistentes.
8. Encerrar/reabrir com lote recuperável. Reautorizar destino quando necessário e conferir estados, integridade e ausência de retroatividade.
9. Misturar tarefas pendentes, ativas, encerradas e recuperáveis. Conferir ordem visual, agendamento, confirmação de perdas e persistência de Limpar lista.
10. Pelo histórico, recuperar MP3 antigo e ZIP novo. Arquivo ausente deve gerar mensagem sem remoção do registro.
11. Nas configurações, verificar yt-dlp atual e candidato estável qualificado. Atualizar somente após confirmação e conferir que os demais binários, preferências e dados não mudaram.
12. Iniciar importação/download antes de atualizar. Conferir espera pela versão atual, bloqueio breve de novos usos e continuidade dos processos já iniciados. Cancelar antes da ativação e repetir.
13. Restaurar a anterior após confirmação e reiniciar. Em fixtures isoladas, adulterar candidata e interromper ativação para comprovar recuperação, sem executar artefato não qualificado. Não aplicar adulteração ao perfil pessoal.
14. Atualizar o pacote do aplicativo depois de uma atualização independente, mantendo os binários de teste qualificados. Verificar que a versão anterior empacotada foi preservada na área gerenciada e pode ser restaurada após revalidação, sem depender do antigo caminho de resources.
15. Em perfil isolado, iniciar o backend sem yt-dlp utilizável. Conferir versões opcionais, mensagem de indisponibilidade e acesso às demais preferências. Executar verificação e recuperação somente por candidato qualificado, sem valores de versão fictícios.

## Pacote Windows e gate de confiança

O comando de empacotamento existente é o seguinte.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build-installer.ps1
```

O perfil de release futuro deverá exigir provedor/certificado aprovado e cobertura qualificada. Enquanto isso não existir, o comando atual pode gerar pacote de desenvolvimento sem assinatura. Tal resultado não atende RF-013-001/004 ou CS-013-001. Não renomear artefato antigo como v0.1.3.

| Verificação real | Evidência exigida |
| --- | --- |
| Pacote | Versão efetiva, SHA-256, manifesto, procedência e licenças. |
| Ferramentas | Versões observadas e arquitetura x64 de Java, SQLite JNI, yt-dlp, Deno, FFmpeg/FFprobe e dependências carregadas. |
| Assinaturas | Cadeia Authenticode e timestamp para o conjunto exigido pela estratégia, com hashes upstream e pós-assinatura distintos. |
| SQLite JNI | Prova do arquivo carregado. Ausência/substituição em cópia de teste causa falha controlada, sem fallback não qualificado e sem alteração do banco. |
| Instalação limpa | Instalar, abrir, importar e converter em cada Windows protegido. Não instalar exceção de política ou certificado de teste para aprovar o aceite. |
| Bloqueios | Correlacionar CodeIntegrity/Operational com horário, processo e arquivo. Evento do aplicativo não prova evento da DLL. |
| Atualização | Conferir contagens, preferências e hashes do perfil v0.1.2, além da recuperação manual antiga. |
| Encerramento | API, Java e filhos encerrados, com retenção recuperável íntegra. |
| Atualização independente | Em cada Windows protegido, verificar, atualizar e restaurar yt-dlp com catálogo e candidato qualificados. Provar confiança também dos componentes extraídos/carregados. Sem assinatura/cobertura ou origem de catálogo disponível, registrar impedimento, preservando o ativo. |

Assinatura indisponível ou aprovação externa pendente mantém release bloqueado. Não substituir aceite Windows real por testes simulados ou por execução com proteção desligada.

## Evidências e limitações

Registrar versão do aplicativo, Windows, política, ferramentas, dataset autorizado, resultado e diagnóstico sanitizado. Separar testes determinísticos, integração local e aceitação Windows. Não versionar bancos pessoais, logs brutos, credenciais, mídia e builds.

Aceite cobre os dez CS-013 da especificação. Problemas externos da origem exigem diagnóstico e classificação próprios. A atualização independente limita-se ao yt-dlp e segue [tool-update.md](./contracts/tool-update.md). Este planejamento termina no desenho e não declara execução de testes da versão futura.
