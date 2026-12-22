# Interfaces locais

- [REST e esquemas OpenAPI](openapi.yaml)
- [Eventos da fila](sse.md)
- [IPC e ciclo de vida do backend](ipc.md)

Os contratos são privados ao YouFy. Servir Swagger apenas no perfil de desenvolvimento local com controle de acesso. Respostas de erro seguem o objeto Problem; usar códigos estáveis para URL inválida, origem incompatível, indisponibilidade, duplicata, intervalo inválido, destino indisponível, colisão e validação de capa. A UI apresenta mensagens em português brasileiro e omite stderr, segredos e caminhos internos. Identificar horários em UTC ISO 8601, durações e intervalos em milissegundos e progresso em 0–100, omitindo o progresso numérico se indeterminado.

A sessão do renderer não pode enviar mensagens de controle do Main. O backend exige origem exata nas operações do renderer e limita os preflights aos métodos e cabeçalhos definidos. Em exportações nativas, Main usa credencial de controle própria. A API envia respostas de download com Content-Disposition contendo nome seguro e sem cache. O arquivo final só é publicado depois que todo o fluxo foi recebido. Importações e ZIPs usam limites próprios e não consomem slots de conversão.

O backend guarda temporariamente resultados de importação e capas para preparação. O enfileiramento copia a configuração escolhida para a tarefa. Os códigos de aviso de prévia distinguem taxa inferior, taxa igual ou superior e comparação indisponível. Na resposta de consulta da importação, `suggestedMetadata` contém apenas campos disponíveis. O editor preserva campos editados ao atualizar a prévia. Reutilizar uma chave de idempotência com o mesmo corpo retorna o resultado anterior na sessão; usá-la com conteúdo diferente retorna conflito. A seleção de ZIP contém IDs de arquivos concluídos; nomes repetidos dentro do arquivo recebem entradas distintas sem caminhos absolutos.
