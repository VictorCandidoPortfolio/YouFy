# Guia de desenvolvimento e validação — YouFy

Execute os comandos a partir da raiz do repositório, salvo quando indicado.

## Preparar o ambiente

1. Use Windows 11 x64 e uma pasta de saída local em NTFS. Instale Git, JDK 21, Node 24 LTS e npm 11. O Maven Wrapper do projeto resolve a distribuição Maven de desenvolvimento.
2. Execute `npm.cmd ci --cache .local/npm-cache`.
3. Execute `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/verify-setup.ps1 -DownloadMedia`. O script verifica a procedência, a versão das ferramentas, o EJS empacotado e a árvore Maven.

## Build e execução local

| Ação | Comando | Resultado |
| --- | --- | --- |
| Compilar o backend | `.\mvnw.cmd package` em `backend/` | JAR Spring Boot gerado. |
| Executar integração desktop | `npm.cmd run dev` | Angular recompila em observação e o Main inicia Java, confirma prontidão e abre a janela. |
| Executar testes backend | `.\mvnw.cmd verify` em `backend/` | JUnit 5, Mockito e integração real com SQLite, Flyway e diretórios temporários. |
| Executar testes UI e IPC | `npm.cmd run test:frontend` e `npm.cmd run test:electron` após compilar o Electron | Componentes Angular e contratos IPC. |
| Executar regressão desktop | `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-desktop-storage.ps1` | Fluxo integrado com mídia controlada, configuração e reabertura. |
| Gerar pacote | `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build-installer.ps1` | Instalador NSIS x64, manifesto e SHA-256 em `dist/`. |

Na distribuição offline, confirme o SHA-256 e instale a partir do arquivo
`YouFy-Setup-<versão>-x64.exe`. Para atualizar, encerre o aplicativo e execute o
instalador mais novo. Para qualificar Windows limpo, use uma VM sem ferramentas
de desenvolvimento e confirme o primeiro início pela interface. Em uma conta
de teste sem YouFy, o roteiro automatizado abaixo exercita instalação,
atualização por outra versão e desinstalação com perfil isolado. O Node executa
somente o roteiro de teste, e fica fora do PATH do aplicativo testado.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build-installer.ps1 -SkipBuild -Version 0.1.1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-installer.ps1 -Installer dist/YouFy-Setup-0.1.0-x64.exe -UpgradeInstaller dist/YouFy-Setup-0.1.1-x64.exe
```

## Validação ponta a ponta

Use amostras sintéticas de mídia e respostas controladas dos adaptadores na automação. Reserve uma conta de teste do sistema operacional e uma pasta NTFS isolada. Para o smoke externo opcional, use apenas conteúdo de teste cujo download esteja autorizado.

| Cenário | Procedimento | Evidência |
| --- | --- | --- |
| Importação | Enviar URLs de vídeo e playlist com entradas válidas, repetidas, inválidas e indisponíveis em um lote. Desmarcar parte da playlist. | Classificação correta, prévias e seleção independentes. CS-001. |
| OpenAPI na fundação | Validar estrutura e referências do contrato antes de iniciar histórias que usam a API. | Contrato estruturalmente válido, com regressão completa em T061. |
| Qualidade, corte e metadados | Enviar três vídeos. Definir 10–30 s para um, testar taxas inferior, igual e superior e comparação indisponível, abrir a prévia com sugestões parciais, atualizar a prévia após uma edição e editar os seis campos e aplicar capas original e personalizada. | Três MP3 reproduzíveis, recorte de 19,5–20,5 s e tags/capa conferidas com ffprobe. CS-002. |
| Capacidade e falhas | Fixar limite em dois; enviar quatro tarefas; induzir uma falha, cancelar uma ativa e uma pendente em subcenários independentes. Repetir a falha. | Pico de duas tarefas ativas, estados coerentes, tentativa nova, outras conversões independentes. CS-003. |
| Corrida e interrupção | Controlar as duas ordens da disputa cancelamento–publicação. Encerrar abruptamente o backend antes e depois da publicação e restaurar a sessão. | Um desfecho por tarefa, nenhuma saída parcial visível, pendentes restauradas e ativo interrompido recuperado conforme o modelo. |
| Arquivos e exportações | Pré-criar o arquivo de destino, testar pasta inacessível, item ausente do ZIP, recorte cancelado, download individual e ZIP íntegro. | Arquivos anteriores preservados byte a byte, temporários removidos, saída válida apenas quando completa. CS-004. |
| Destino e proteção de temporários | Tentar gravar em volume compatível, volume gravável incompatível e pasta sem escrita. Testar ACL no Windows e permissões POSIX na qualificação Linux. Simular falha ao aplicar ou verificar permissões. | Apenas o destino compatível e gravável permite escrever. Cada rejeição informa o motivo e preserva a seleção anterior no Angular. Cancelar o diálogo preserva a seleção sem exibir erro. A falta de proteção encerra a operação sem gravar conteúdo e preserva arquivos existentes. |
| Persistência | Salvar três preferências, reiniciar, filtrar histórico, importar conteúdo já concluído e remover um registro. | Preferências preservadas, aviso de conteúdo convertido, arquivo físico presente após exclusão do registro. CS-005. |
| Reconexão | Interromper o SSE durante mudanças e restaurar com a mesma geração e após reinício do backend. | Snapshot e eventos reconciliam sem regressão de estado ou duplicação; navegação continua disponível. |
| Fronteiras | Exercitar rotas e IPC com origem/remetente inválidos, destino sem autorização, URL fora do escopo e imagem acima dos limites. | Rejeições controladas, sem chamadas externas ou escritas indevidas. |
| Usabilidade | Convidar cinco participantes; cronometrar interação para importar um vídeo autorizado e localizar o download. | Quatro ou mais completam em até três minutos de interação, com tempo de processamento excluído. CS-006. |

## Registro da validação final

| Critério | Evidência | Situação |
| --- | --- | --- |
| CS-001 | O teste desktop controlado classificou inválida, indisponível e repetida no mesmo lote e retornou os itens válidos. | Automatizado |
| CS-002 | O lote desktop produziu três MP3. `Mp3EncoderTest` verificou separadamente o recorte de 10 a 30 s com duração de 19,5 a 20,5 s. | Automatizado com mídia sintética |
| CS-003 | `QueueExecutorTest` verificou o limite efetivo e uma redução em execução. Os cenários de fila e desktop exercitaram falha, cancelamento e navegação. | Automatizado |
| CS-004 | A regressão verificou preservação em colisão, cancelamento sem saída e limpeza de staging e intermediários nas amostras automatizadas. | Automatizado |
| CS-005 | O desktop recuperou os três ajustes após reinício e removeu um registro filtrado preservando o MP3. | Automatizado |
| CS-006 | O critério exige cinco participantes, com no mínimo quatro concluindo o roteiro em até três minutos de interação. | Pendente de participantes |

As suítes finais passaram com 25 testes no backend, 13 no Angular e 6 no
Electron. A suíte Java incluiu a validação estrutural OpenAPI 3.0.3 e a
resolução das referências locais. A regressão desktop usou mídia controlada.

A revisão de código conferiu a separação entre o Electron e as regras Java,
entradas validadas, credenciais de sessão fora dos argumentos e dos logs,
saídas sem sobrescrita e documentação em português. A revisão de distribuição
a terceiros deve incluir a cadeia de licenças e os fontes correspondentes dos
artefatos efetivamente distribuídos. O pacote local não possui assinatura
Authenticode. A qualificação em Windows limpo é registrada separadamente do
teste automatizado feito no ambiente de desenvolvimento.

Em 23/12/2026, no host Windows de desenvolvimento, o teste com diretório de
instalação e perfil isolados confirmou a instalação da 0.1.0, a atualização
para a 0.1.1 de teste, a preservação das preferências, o encerramento do Java
empacotado e a desinstalação com o SQLite intacto. O aplicativo executou
com Java e ferramentas externas fora do `PATH`. A validação em uma imagem
Windows limpa permanece pendente em T060.

Para fechar CS-006, use cinco pessoas do público-alvo. Entregue a cada
participante a mesma tarefa e um URL cujo download foi autorizado, sem
instruções de navegação. Registre por identificador anônimo se a pessoa
importou o vídeo e encontrou **Salvar MP3**, o tempo total e os intervalos de
espera. Desconte a espera antes de comparar com três minutos e registre o
resultado agregado.

## Diagnóstico de falhas

- Inicialização — consultar logs da aplicação e do backend, verificar as versões do manifesto, o status de migrations, a disponibilidade de espaço e a comunicação do bootstrap.
- Conversão — correlacionar pelo identificador da tentativa. Conferir indisponibilidade da origem, timeout, validação do destino e espaço livre antes de tentar de novo.
- Empacotamento — confirmar que Java, JAR e binários são encontrados fora do ASAR, que uma VM limpa carrega o SQLite nativo e que o fechamento encerra toda a árvore de processos.
- Consultar [o plano](./plan.md), [o modelo](./data-model.md) e [os contratos](./contracts/) para diagnósticos por camada.
