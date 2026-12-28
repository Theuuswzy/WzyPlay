# Publicação do WzyPlay para os usuários

O fluxo `.github/workflows/release-android.yml` publica uma versão Android assinada e atualiza o canal remoto consumido pelo aplicativo.

## Requisito obrigatório: chave de assinatura original

A chave precisa ser exatamente a mesma usada para assinar o APK atualmente instalado pelos usuários (WzyPlay 1.7.1). Não use a chave de debug nem gere uma chave nova para esta atualização. Uma assinatura diferente impede a instalação por cima da versão existente.

Se o arquivo original da chave foi perdido, não é possível produzir uma atualização in-place compatível com as instalações atuais.

## Segredos do GitHub Actions

No repositório `Theuuswzy/WzyPlay`, abra **Settings → Secrets and variables → Actions → New repository secret** e cadastre:

| Segredo | Conteúdo |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Arquivo JKS/keystore original codificado em Base64, sem quebras de linha |
| `ANDROID_KEYSTORE_PASSWORD` | Senha do keystore |
| `ANDROID_KEY_ALIAS` | Alias da chave de assinatura |
| `ANDROID_KEY_PASSWORD` | Senha da chave |
| `WZYPLAY_DATA_TOKEN` | Token com acesso de leitura e escrita ao conteúdo do repositório `Theuuswzy/WzyPlay-Data` |

No PowerShell, para copiar o keystore em Base64 sem enviar o arquivo para o Git:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\caminho\wzyplay-release.jks")) | Set-Clipboard
```

Crie o token de dados com acesso somente ao repositório `WzyPlay-Data` e permissão **Contents: Read and write**. Não coloque senhas ou o arquivo JKS no código, em Issues, PRs ou mensagens.

## Publicar a versão 1.7.2

1. Abra a aba **Actions** do repositório `WzyPlay`.
2. Selecione **Publish signed Android release**.
3. Clique em **Run workflow** e escolha a branch `release/v1.7.2`.
4. O workflow executa testes, Lint, build Release, valida a assinatura e o package name.
5. Se tudo passar, cria a Release `v1.7.2`, envia o APK e o SHA-256, e atualiza `config.json` e `site/data/config.json` no repositório de dados.

## Como o aviso chega aos aparelhos

O WzyPlay consulta o canal remoto e verifica a versão da loja em segundo plano. A checagem periódica é agendada em intervalos de 12 horas; a notificação depende de o usuário permitir notificações no Android. Ao tocar no aviso, o usuário abre o WzyPlay e confirma a instalação pelo instalador do Android. A atualização não é instalada silenciosamente.
