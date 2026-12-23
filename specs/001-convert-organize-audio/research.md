# Pesquisa técnica — YouFy

Pesquisa documental em 2026-12-22. As fontes confirmam disponibilização e faixas de compatibilidade. As verificações no Windows do conjunto resolvido e do instalador são critérios do primeiro incremento de implementação.

## Ferramentas de desenvolvimento e interface

**Decisão.** Angular e CLI 21.x no mesmo patch, TypeScript 5.9.x, RxJS 7.8.x, SCSS pelo builder Angular, Node 24 LTS e npm 11.x. Electron 45.8.2 usa Node 24.24.0 internamente. O Node instalado é ferramenta de desenvolvimento e build. Fixar versões exatas no lockfile, usar npm ci e atualizar Electron dentro da janela de suporte. Vitest via Angular CLI para unidade; testes Electron com Playwright após smoke do launcher Electron experimental, preservando roteiro manual instalável.

**Justificativa.** A matriz Angular 21 admite Node 24, TypeScript 5.9 e RxJS 7.8. Electron distribui seu próprio runtime. Signals para estado local, RxJS para fluxos HTTP/SSE e um serviço de fila compartilhado evitam uma dependência de estado global.

**Alternativas consideradas.** Angular 22 exigiria TypeScript 6. Angular 21 permanece suportado. Karma e bibliotecas de estado externas aumentariam manutenção sem benefício previsto.

[Compatibilidade Angular](https://angular.dev/reference/versions) · [Teste Angular 21](https://v21.angular.dev/guide/testing) · [Electron estável](https://releases.electronjs.org/?channel=stable) · [Playwright Electron](https://playwright.dev/docs/api/class-electron)

## Backend e dependências

**Decisão.** Java 21 LTS, Maven Wrapper com Maven 3.9.x, Spring Boot 4.2.0, Spring MVC/Spring Data JPA via BOM e springdoc 3.3.0. Manter JUnit Jupiter 5.14.x, JUnit Platform 1.14.x via BOM JUnit 5 e Mockito 5.x. Como o BOM do Boot 4 usa JUnit 6, resolver explicitamente a família JUnit 5 em escopo de teste, sem agregar starter de testes que reintroduza versões divergentes. Usar contexto Spring real e HTTP para integração; verificar a árvore Maven e a execução Surefire/Failsafe.

**Justificativa.** A linha 4.2 possui horizonte de suporte superior às linhas 3.5 e 4.0, admite Java 21 e é contemplada na matriz springdoc 3.3. A escolha do BOM de testes preserva o JUnit 5 solicitado.

**Alternativas consideradas.** Boot 3.5 alinharia JUnit 5 por padrão, mas a linha com manutenção comercial não atende à proposta de depender apenas de componentes gratuitos mantidos. Adotar JUnit 6 dependeria de revisão do requisito tecnológico.

[Requisitos do Spring Boot](https://docs.spring.io/spring-boot/system-requirements.html) · [Suporte Spring](https://spring.io/blog/2026/12/17/spring-tools-for-all-your-agents/) · [Matriz springdoc](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot)

## Persistência e durabilidade

**Decisão.** Usar Xerial sqlite-jdbc 3.55.0.0, que incorpora SQLite 3.55.0, Flyway 12.11.0 e Hibernate core/community dialects 7.4.15.Final conforme tabela do Boot 4.2. Dialeto org.hibernate.community.dialect.SQLiteDialect. Flyway aplica SQL versionado antes do JPA; Hibernate apenas valida. Fixar o driver explicitamente se a árvore resolver outra versão. A aplicação verifica a versão nativa real em instalação e teste. Banco em volume local com WAL, synchronous=FULL, busy_timeout inicial de 5 s e foreign_keys=ON por conexão; pool inicial de quatro conexões e transações curtas. Testar contenção, checkpoint e recuperação com o SQLite real. Backup por procedimento SQLite consistente; evitar copiar somente o arquivo principal quando houver WAL ativo.

**Justificativa.** O dialeto comunitário exige a mesma versão do núcleo e cobertura de integração para DDL, mapeamentos, restrições e paginação. SQLite corrige o problema de reset do WAL a partir da 3.51.3 e em backports específicos; a 3.55.0 inclui a correção. A documentação Flyway lista suporte a SQLite via driver Xerial, mas não certifica essa combinação exata. Confirmar Flyway migrate/validate no banco vazio e em atualização de fixture; verificar FK por conexão e concorrência de escrita. Alterações estruturais que excedam ALTER TABLE usam reconstrução transacional testada.

**Alternativas consideradas.** DELETE journal simplifica o conjunto de arquivos, com menor convivência entre leitura e escrita. H2 não representa as propriedades do SQLite. JDBC direto perderia a persistência JPA solicitada; SQL pontual para operações condicionais de fila é suficiente.

[BOM Spring](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html) · [Dialetos Hibernate](https://docs.hibernate.org/orm/7.2/dialect/) · [Flyway SQLite](https://documentation.red-gate.com/flyway/reference/database-driver-reference/sqlite) · [Xerial 3.55.0.0](https://github.com/xerial/sqlite-jdbc/releases/tag/3.55.0.0) · [SQLite WAL](https://sqlite.org/wal.html)

## Ferramentas de mídia

**Decisão.** FFmpeg e ffprobe 9.1 do mesmo build com encoder libmp3lame e sem dependências GPL/nonfree. yt-dlp oficial 2026.12.12 para Windows x64. EJS fornecido pelo pacote oficial, com Deno 2.9.9 distribuído junto, conforme exigência de runtime documentada pelo projeto. Confirmar a presença de EJS e dos avisos da dependência no artefato específico antes da distribuição. Sem obtenção automática de scripts remotos, plugins externos, extensões de navegador, cookies de sessão ou métodos para contornar controles de acesso. Aplicar somente a conteúdo autorizado e disponível. Falhas de acesso são reportadas ao usuário.

**Justificativa.** A integração atual do yt-dlp requer runtime JavaScript adicional para funcionalidade completa com a origem escolhida. FFprobe valida duração, fluxos e tags; FFmpeg produz o MP3 com recorte, capa e metadados. O backend usa argumentos em vetores e fontes locais para o FFmpeg, com limites de tempo, saída e disco.

**Alternativas consideradas.** Node externo incluiria um segundo runtime Node distribuível e ampliação de permissões. O runtime privado de Electron não constitui contrato de executável auxiliar do yt-dlp. Imagens personalizadas e originais devem ser validadas localmente. A atualização dos executáveis entra em um pacote de manutenção completo, testado e instalado com a aplicação encerrada.

[FFmpeg estável](https://ffmpeg.org/download.html) · [yt-dlp 2026.12.12](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12) · [Dependências EJS](https://github.com/yt-dlp/yt-dlp/wiki/ejs) · [Deno 2.9.9](https://github.com/denoland/deno/releases/tag/v2.9.9)

## Distribuição Windows

**Decisão.** electron-builder 26 estável e NSIS offline para Windows x64, registrando o patch efetivamente publicado no lockfile npm. Java, JAR, FFmpeg/ffprobe, yt-dlp e Deno em extraResources fora do ASAR; usar nome e versão registrados no manifesto de build, arquivos com origem verificável e verificações de integridade de distribuição. Utilizar inicialmente runtime Java 21 redistribuível integral do Eclipse Temurin. Avaliar jlink a partir de jdeps dos JARs extraídos, complementando módulos que carregam por serviços, JNI, reflexão ou configuração. Só reduzir se a instalação passar nas mesmas validações de inicialização, JPA, Flyway, SQLite JNI, conversão e desligamento.

**Justificativa.** A documentação estável de v26 confirma NSIS; a documentação de v27 ainda o identifica como próximo release. O instalador não depende de software previamente instalado e os dados do usuário ficam fora do pacote. Escolher build compartilhado Windows x64 do FFmpeg com proveniência verificável; registrar fornecedor, URL exata, código-fonte correspondente, configuração e patches, licença, dependências e comprovante de integridade. Validar LGPL efetiva da build e cumprir avisos, obtenção do fonte correspondente e regras de substituição da biblioteca. Se nenhum binário confiável satisfizer a configuração, gerar a build compartilhada a partir da release oficial e arquivar fontes, instruções e artefatos internamente para produzir a distribuição correspondente. Incluir avisos de Electron/Chromium/Node, Java, FFmpeg e LAME, yt-dlp binário PyInstaller e EJS, SQLite JDBC, Deno e dependências aplicáveis. A verificação dos termos dos binários efetivamente escolhidos é um gate de distribuição.

**Alternativas consideradas.** ASAR para executáveis dificulta execução direta. NSIS-web exigiria rede no momento da instalação. jlink sem testes pode retirar módulos imprescindíveis no runtime. Atualização automática em serviço externo não é necessária.

**Avaliação no build de entrega.** O `jdeps --ignore-missing-deps --multi-release 21 --print-module-deps`, aplicado às classes do JAR com `BOOT-INF/lib/*` no classpath, listou `java.base,java.compiler,java.desktop,java.instrument,java.management,java.net.http,java.prefs,java.rmi,java.scripting,java.security.jgss,java.sql.rowset,jdk.jfr,jdk.unsupported`. O conjunto é ponto de partida para um teste posterior de reflexão, provedores, HTTPS, JNI e processos filhos. O instalador usa o Temurin integral 21.0.13.1+2. O build local gera pacote NSIS sem assinatura Authenticode e registra SHA-256 para comparar o artefato recebido com o produzido.

[electron-builder NSIS v26](https://www.electron.build/v26/docs/nsis/) · [Canal estável do builder](https://www.electron.build/docs/cli/) · [jlink Java 21](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jlink.html) · [jdeps Java 21](https://docs.oracle.com/en/java/javase/21/docs/specs/man/jdeps.html) · [Licença FFmpeg](https://ffmpeg.org/legal.html)
