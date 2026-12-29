<div align="center">

<img src="docs/media/banner.jpg" alt="WzyPlay" width="100%" />

<br />
<br />

# WzyPlay

**Loja Android independente, rápida, segura e 100% em português.**

[![Última Versão](https://img.shields.io/github/v/release/Theuuswzy/WzyPlay?label=Vers%C3%A3o&color=10B981&style=for-the-badge)](https://github.com/Theuuswzy/WzyPlay/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Theuuswzy/WzyPlay/total?label=Downloads&color=0EA5E9&style=for-the-badge)](https://github.com/Theuuswzy/WzyPlay/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B-0F172A?style=for-the-badge)](#instalação)
[![Site Oficial](https://img.shields.io/badge/Site-wzyplay.pages.dev-10B981?style=for-the-badge)](https://wzyplay.pages.dev/)

<br />

**[Baixar Última Versão (APK)](https://github.com/Theuuswzy/WzyPlay/releases/latest)** · **[Explorar Catálogo no Site](https://wzyplay.pages.dev/#explorar)** · **[Sugerir um App](https://github.com/Theuuswzy/WzyPlay/issues/new?template=sugerir_app.yml)** · **[Privacidade](https://wzyplay.pages.dev/privacy)**

</div>

---

## Telas do Aplicativo

<div align="center">
  <img src="docs/media/showcase.jpg" alt="Telas do WzyPlay — Início, Detalhes do App e Configurações" width="100%" />
</div>

---

## Por que usar o WzyPlay?

| Recurso | O que ele entrega |
| :--- | :--- |
| **Catálogo 100% PT-BR & Verificado** | **1.360+ aplicativos** com ícone real, prints reais de tela e descrição já traduzida em português — incluindo **Ports & Jogos**, **Power User**, **Android TV** e **PC**. |
| **Página de Detalhes Expressive** | Barra fixa com progresso ondulado animado, downloads persistentes em segundo plano, seletor de versões (**ESTÁVEL / BETA / ALPHA / NIGHTLY**) e identificador inteligente **Multi-APK**. |
| **Assistente Ports & Jogos** | Suporte dedicado para extrair pacotes de dados (`.zip` / `.obb`) direto na pasta `Documents/WzyPlayPorts/` do celular. |
| **Segurança & Guardian** | Inspeção de permissões, assinatura, SDK e ABIs antes de instalar, verificação `SHA-256`, consulta no **VirusTotal** e filtro rigoroso contra arquivos falsos. |
| **Auto-Atualização & Automação** | Checagem automática em segundo plano (`WorkManager`), atualização do próprio WzyPlay em 1 toque e suporte opcional a **Shizuku / Root**. |
| **WzyPlay IA Integrada** | Descreva o que precisa em português e receba recomendações na hora (funciona localmente ou com sua chave de API). |
| **Visual do Seu Jeito** | **Material You** (Android 12+), tema OLED puro, barra dupla configurável, 8 mascotes Pixel Art, fontes customizáveis e emblema 3D com **Salão da Fama**. |

---

## Instalação

1. Baixe o APK assinado na página de [**Última Release**](https://github.com/Theuuswzy/WzyPlay/releases/latest) ou pelo site [**wzyplay.pages.dev**](https://wzyplay.pages.dev/).
2. Abra o arquivo no seu Android (`7.0` ou superior) e confirme a instalação.
3. Pronto! Todas as atualizações futuras do catálogo e do próprio aplicativo chegam automaticamente por dentro do WzyPlay.

---

## Executar e validar localmente (Windows)

Com o repositório aberto no Antigravity e um Android conectado com Depuração USB autorizada, execute **um único comando** no terminal, na raiz do projeto:

```powershell
.\run-wzyplay.ps1
```

O script executa os testes unitários, Android Lint, compila e instala a versão de desenvolvimento no aparelho e abre o WzyPlay. Se nenhum aparelho estiver conectado, executa a validação e compila a versão local sem tentar instalar.

Opções úteis:

- ` .\run-wzyplay.ps1 -TestsOnly ` — executa testes e Android Lint.
- ` .\run-wzyplay.ps1 -DeviceSerial "SERIAL" ` — escolhe um aparelho específico.
- ` .\run-wzyplay.ps1 -SkipTests ` — pula testes e Lint para iniciar mais rápido.

O script não troca de branch, não executa pull, não altera arquivos versionados, não faz commit e não publica releases. O APK de debug, quando compilado, permanece somente no ambiente local.

## Contribua & Sugira Apps

- **Quer ver um aplicativo open-source no WzyPlay?** Abra uma [sugestão de aplicativo](https://github.com/Theuuswzy/WzyPlay/issues/new?template=sugerir_app.yml).
- **Encontrou algum problema?** [Relate aqui](https://github.com/Theuuswzy/WzyPlay/issues/new?template=relatar_bug.yml) para corrigirmos rápido.

<div align="center">
  <br />
  <sub>Desenvolvido por <strong>Theuswzy</strong> • <a href="https://wzyplay.pages.dev/">wzyplay.pages.dev</a></sub>
</div>
