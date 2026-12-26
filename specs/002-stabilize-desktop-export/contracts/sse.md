# SSE incremental — exportação e visibilidade

Preservar o [contrato SSE base](../../001-convert-organize-audio/contracts/sse.md), sessão via Fetch, heartbeat de 15 segundos, limite de buffer e no máximo duas atualizações de progresso por segundo por tarefa. Não criar conexão por página ou por lote.

| Evento | Payload além de generation e sequence |
| --- | --- |
| ready | Mesmo envelope atual |
| task.created/state/progress/completed/cancelled/failed | Task integral com projeção de exportação e versão atualizadas |
| export.batch.created | ExportBatch integral |
| export.batch.state | ExportBatch integral após alteração de estado ou configuração aprovada |
| export.batch.completed | ExportBatch integral em COMPLETED ou PARTIALLY_COMPLETED |
| export.batch.failed | ExportBatch integral com diagnóstico e ações aplicáveis |
| queue.cleared | hiddenTaskIds, discardedBatchIds e versões finais dos lotes afetados |

Sequência única monotônica por geração para tarefas, lotes e limpeza. Publicação ocorre somente após commit. A mesma coordenação de versão/snapshot captura GET /tasks com tasks e exportBatches, evitando merge de snapshots de gerações diferentes. Não manter o lock de ordenação enquanto copia áudio, calcula digest ou gera ZIP.

Assinar primeiro, acumular eventos após ready, buscar snapshot e aplicar somente sequence posterior do mesmo generation, descartando versões antigas por entidade. Em lacuna, desconexão ou nova geração, repetir a sincronização existente. Como eventos não são um log durável, comandos e startup nunca dependem da entrega SSE para concluir exportação ou limpeza.

Ao receber queue.cleared, remover somente os IDs comunicados. Não remover registros do histórico. Se o evento de limpeza for perdido, o próximo snapshot já omite as tarefas ocultas. Export batch terminal e retenção de resultado continuam consultáveis pelo histórico e pelas rotas de lote.

Para atualização de exportação que altera a Task projetada, incrementar Task.version e publicar task.state junto do evento de lote na mesma ordenação. Contagem de eventos continua limitada e progresso da conversão permanece independente do estado de exportação.

A extensão de atualização acrescenta tool.update.state e tool.update.progress conforme [tool-update.md](./tool-update.md), preservando generation/sequence globais. toolGeneration é a geração da seleção do yt-dlp, sem substituir a geração do backend. Recuperar ToolStatus por GET após reconexão e manter a assinatura única entre configurações e demais páginas.
