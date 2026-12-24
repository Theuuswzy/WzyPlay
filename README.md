# WzyPlay

Loja independente de aplicativos Android desenvolvida por **Theuswzy**, 100% em português (PT-BR), com catálogo próprio atualizado diariamente, instalador nativo para `.apk` e pacotes divididos (`.apks`, `.apkm`, `.xapk`), verificação de integridade SHA-256, inspetor de segurança, **WzyPlay IA** e **Guardian**.

## Site oficial e download
- **Site:** https://wzyplay.pages.dev/
- **Política de privacidade:** https://wzyplay.pages.dev/privacy

## Recursos principais
- **Catálogo próprio** com mais de 1.460 aplicativos verificados (Android, TV e PC) servidos pela CDN em `wzyplay.pages.dev`.
- **Instalador inteligente** com suporte a download retomável, verificação SHA-256, seleção de variante por arquitetura (`ARM64`, `Universal`, `ARMv7`, `x86_64`) e pacotes split (`.apks`, `.apkm`, `.xapk`).
- **Auto-atualização integrada** via `config.json` com verificação periódica em segundo plano.
- **WzyPlay IA** para descoberta de aplicativos (busca local instantânea + suporte opcional a APIs em nuvem).
- **Guardian** para auditar permissões e fazer backup dos APKs instalados no aparelho.
- **Personalização completa:** 5 temas (`Sistema`, `Claro`, `Crepúsculo`, `Escuro`, `OLED`), 4 paletas de destaque, 6 ícones selecionáveis, barra flutuante/clássica e efeitos sonoros opcionais.

## Compilação local
Requisitos: JDK 21 e Android SDK (`compileSdk 37`, `minSdk 24`, `targetSdk 35`).

```bash
./gradlew assembleDebug
```

Para gerar uma versão `release` assinada, crie `keystore.properties` na raiz do projeto (arquivo ignorado pelo Git) com `storeFile`, `storePassword`, `keyAlias` e `keyPassword`, e execute:

```bash
./gradlew assembleRelease
```
