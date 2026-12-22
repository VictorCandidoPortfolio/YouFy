# Eventos da fila

GET /api/v1/events com Accept text/event-stream e cabeçalho de sessão. Angular usa Fetch para enviar o cabeçalho. Spring MVC emite por SseEmitter. [Spring MVC — requisições assíncronas](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-async.html)

| Evento | Dados |
| --- | --- |
| ready | generation, sequence atual |
| task.created | generation, sequence, task |
| task.state | generation, sequence, task |
| task.progress | generation, sequence, task |
| task.completed | generation, sequence, task |
| task.cancelled | generation, sequence, task |
| task.failed | generation, sequence, task |

Task é o objeto integral do contrato REST. Cada mutação publicada usa sequência monotônica por instância e id SSE generation:sequence. Serializar publicação e snapshot no mesmo domínio de ordenação. Estados terminais são publicados após confirmação persistente. Limitar progresso a dois eventos por segundo por tarefa. Enviar comentários de heartbeat a cada 15 s. Encerrar assinaturas lentas ao atingir o limite de buffer e liberar recursos em falha, timeout ou desligamento.

Assinar, receber ready e armazenar eventos posteriores enquanto busca GET /api/v1/tasks. Aplicar eventos da geração do snapshot com sequência posterior e descartar versões obsoletas da tarefa. Em lacunas, mudança de geração ou desconexão, repetir sincronização com atraso crescente limitado a 10 s. A assinatura única fica no contêiner da aplicação e sobrevive à navegação. A interface sinaliza perda de conexão e restabelecimento.
