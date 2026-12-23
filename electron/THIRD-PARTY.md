# Componentes incluídos no pacote Windows

O `resources/manifest.json` registra as versões, URLs de origem e os SHA-256
dos insumos e arquivos preparados. Os avisos fornecidos nos pacotes e JARs
estão em `resources/notices` ou junto do componente.

| Componente | Origem do código e dos avisos |
| --- | --- |
| Electron, Chromium e Node | [Electron 45.8.2](https://github.com/electron/electron/tree/v45.8.2). Textos da distribuição em `LICENSE` e `LICENSES.chromium.html`. |
| Java Eclipse Temurin | [Release 21.0.13.1+2](https://github.com/adoptium/temurin21-binaries/releases/tag/jdk-21.0.13.1%2B2) e [arquivo de fontes](https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk-sources_21.0.13.1_2.tar.gz). Licenças e exceções na pasta `java/legal`. |
| FFmpeg e ffprobe | [Commit 7b14643730](https://github.com/FFmpeg/FFmpeg/tree/7b146437302f8fa39c94e26a088cc1b9ca0483fc) e [receita do fornecedor](https://github.com/FFmpeg-Builds/FFmpeg-Builds/tree/0b392d468c422feddf541738819e53fcc5a857c4). O manifesto registra a configuração emitida por `ffmpeg -version`. |
| LAME | [Projeto LAME](https://lame.sourceforge.io/). A compilação do fornecedor e sua configuração determinam a versão e os componentes efetivamente ligados. |
| yt-dlp e EJS | [yt-dlp 2026.12.12](https://github.com/yt-dlp/yt-dlp/tree/2026.12.12), [EJS](https://github.com/yt-dlp/yt-dlp-ejs) e [termos por artefato](https://github.com/yt-dlp/yt-dlp/blob/2026.12.12/README.md#licensing). O executável Windows inclui componentes com licenças próprias. |
| Deno | [Deno 2.9.9](https://github.com/denoland/deno/tree/v2.9.9). |
| SQLite JDBC e dependências do backend | O inventário e os avisos contidos nos JARs incorporados são extraídos em `resources/notices/backend`. |
| Angular e dependências da interface | O builder Angular gera o inventário de licenças durante a compilação. |

Antes de distribuir a terceiros, confira os textos exigidos por cada
artefato e disponibilize o fonte correspondente, incluindo patches e
instruções de compilação quando exigidos. Para a build LGPL compartilhada,
preserve a substituição das bibliotecas e valide a reprodução a partir da
receita efetivamente usada pelo fornecedor. Esta lista registra as origens
para a revisão de distribuição.
