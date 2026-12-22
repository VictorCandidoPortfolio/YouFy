<!--
Relatório de impacto de sincronização
Versão anterior: nenhuma (modelo inicial) → 1.0.0
Princípios modificados: nenhum.
Princípios adicionados: qualidade de código, arquitetura, testes, segurança,
documentação e desenvolvimento.
Seções adicionadas: critérios de aceite, revisão de mudanças e governança.
Seções removidas: nenhuma.
Pendências: nenhuma.
Remover este relatório temporário antes do commit.
-->

# Constituição do YouFy

## Princípios fundamentais

### I. Qualidade de código

- O código deve aplicar SOLID, DRY, KISS e YAGNI. Cada regra de negócio deve ter uma
  implementação de referência, e cada abstração deve atender a uma necessidade atual.
- Identificadores novos devem usar nomes descritivos em inglês.
- A implementação deve priorizar legibilidade e manutenibilidade, adotando a solução
  mais simples que atenda aos requisitos.

### II. Arquitetura

- O código deve ser organizado por domínio funcional, com responsabilidades separadas.
- As regras de negócio devem poder ser executadas e testadas independentemente da
  interface com o usuário.
- Cada decisão arquitetural relevante deve registrar a justificativa e os impactos da
  opção escolhida. Camadas e componentes adicionais devem atender a uma necessidade
  identificada.

### III. Testes

- Regras de negócio novas ou alteradas devem ter testes automatizados.
- Fluxos críticos novos ou afetados por uma mudança devem ter testes de integração.
- Os testes devem cobrir o comportamento esperado e os cenários de erro e casos
  extremos aplicáveis às regras e aos fluxos afetados.

### IV. Segurança

- Toda entrada externa deve ser validada na fronteira do sistema antes do uso,
  conforme seu tipo, formato, tamanho e domínio de valores aplicáveis.
- Credenciais devem ser fornecidas por configuração externa ou por um gerenciador
  de segredos. É proibido armazená-las no código-fonte.
- Arquivos temporários devem ser criados com acesso restrito ao necessário e ter
  limpeza prevista após sucesso, falha ou cancelamento.
- Operações que consomem recursos devem aplicar limites adequados à carga, como
  tempo de execução, concorrência, memória ou espaço em disco.

### V. Documentação

- A documentação do projeto deve ser redigida em português brasileiro.
- Mudanças relevantes devem atualizar a documentação afetada na mesma entrega.
- Decisões técnicas relevantes devem registrar a escolha, sua justificativa e os
  impactos esperados.

### VI. Desenvolvimento

- Cada mudança deve implementar somente os requisitos especificados e preservar as
  funcionalidades existentes, salvo alteração prevista nos requisitos aprovados.
- Toda nova dependência deve ter sua necessidade justificada em relação ao requisito
  atendido e aos recursos já disponíveis no projeto.
- Decisões que alterem regras de negócio exigem consulta ao desenvolvedor e registro
  da decisão acordada antes da implementação.

## Critérios de aceite

Os critérios de aceite devem refletir o comportamento especificado e identificar
os fluxos críticos afetados. Antes da integração, a mudança deve demonstrar, com os
testes pertinentes, que atende aos requisitos e preserva o comportamento existente
fora das alterações aprovadas.

## Revisão de mudanças

A revisão deve verificar a conformidade com os seis princípios e conferir as
evidências aplicáveis à mudança, incluindo resultados de testes, justificativas
técnicas e atualizações de documentação. Desvios devem ser corrigidos antes da
integração ou tratados por uma emenda aprovada.

## Governança

Esta constituição rege as especificações, os planos, as implementações e as revisões
do YouFy. Toda proposta de emenda deve registrar o texto alterado, a justificativa,
os impactos e, quando necessário, um plano de transição. O desenvolvedor responsável
deve aprovar a proposta antes de sua adoção. A emenda aprovada deve atualizar a
versão e a data da última alteração, preservando a data de ratificação original.

O versionamento segue `MAJOR.MINOR.PATCH`.

- `MAJOR` para remoções ou redefinições incompatíveis de princípios ou de governança.
- `MINOR` para novos princípios ou seções e ampliações substanciais de orientação.
- `PATCH` para correções e esclarecimentos que preservem o sentido das regras.

**Versão**: 1.0.0 | **Ratificação**: 2026-12-22 | **Última alteração**: 2026-12-22
