# Nimatiq Build Terminal

Aplicativo Android em Kotlin/Jetpack Compose para organizar projetos e compilar APK/AAB com três destinos de build — Debian/AVF, Termux e GitHub Actions — além de um Shell Android isolado para diagnósticos simples.

## O que foi integrado

- Terminal com compositor dockado dentro das margens seguras; o Scaffold reserva a altura da barra inferior quando visível e a oculta ao abrir o teclado.
- **Arquivos** como subpágina de **Projetos**, com navegação de volta ao projeto/pasta pai.
- Estado persistente entre aberturas: rota, projeto ativo, diretório e rascunhos de edição.
- Histórico Room v2 com `logFull`, migration 1→2, logs de sucesso/falha e detalhe acessível a partir do card de cada build.
- Progresso por etapas verificáveis nos fluxos de build e progresso/estado nas operações GitHub.
- Guia do zero reorganizado em etapas curtas — instalação inicial, dependências/SDK, Runner, conexão, uso diário, recuperação, Termux e GitHub. Cada bloco de comando tem ação de copiar; o Markdown em `app/src/main/assets/tutorial_nimatiq_linux_poco_x7_pro.md` pode ser exportado pelo app.
- Gestão GitHub: autenticação com PAT, listagem paginada de repositórios, criação privada por padrão, edição de nome/descrição/visibilidade, importação de snapshot ZIP e publicação explícita do projeto local.
- O assistente de diagnóstico de builds foi removido. A tela registra a saída e encaminha o usuário ao log completo, sem análise Gemini ou execução de comandos sugeridos.

## Navegação e ambientes

Os ambientes aparecem agrupados sob **Ambientes** no menu; cada um abre seu próprio painel. As preferências gerais ficam em Configurações:

- **Debian / AVF:** painel dedicado à conexão com o Runner e às ações de build. O **Kit de instalação do Runner Linux** é uma subpágina filha, separada do formulário de conexão e dos botões para compilar.
- **Termux • Build Local:** configura o armazenamento compartilhado e usa a integração externa RUN_COMMAND do Termux.
- **Shell Android • comandos simples:** executa comandos de inspeção no shell/processo restrito do próprio app. Vê principalmente o workspace privado e está sujeito às permissões Android/SELinux; não acessa a VM Debian ou o Termux. Builds Gradle são bloqueados neste modo. Não é um destino de compilação.
- **GitHub:** autentica a conta, administra repositórios e usa GitHub Actions para builds remotos.

**Configurações** fica reservada às preferências gerais do aplicativo. O menu agrupa navegação principal, ambientes, ações de build, GitHub e histórico. Para o passo a passo do POCO X7 Pro, abra **Guia passo a passo**; o Markdown exportado é o mesmo asset citado acima.

## GitHub: uso e limitações

1. Crie no GitHub um Fine-grained Personal Access Token de validade curta e restrito aos repositórios necessários. Para criar/editar repositórios pessoais, habilite `Administration: read/write`; para conteúdo, `Contents: read/write`; para workflows e execuções, `Workflows: read/write` e `Actions: read/write`. Uma Classic token equivalente usa `repo`. Organizações podem exigir aprovação.
2. No painel **GitHub**, autentique com o PAT. O NIMATIQ só o grava no armazenamento protegido do Android depois de validar a conta. O PAT GitHub não é o Bearer Token do Runner Linux.
3. **Criar novo repositório** cria um repositório pessoal privado por padrão e o inicializa com README. A publicação do projeto local é uma ação separada. **Editar** permite mudar nome, descrição e visibilidade; tornar público solicita confirmação. A exclusão de repositório não é oferecida.
4. **Importar snapshot ZIP** baixa os arquivos atuais para um workspace local, sem histórico Git, branches locais ou commits anteriores. Não equivale a um `git clone` completo.
5. **Enviar projeto local** publica/atualiza arquivos do projeto ativo na branch selecionada, gerando um commit por arquivo. O fluxo não apaga arquivos exclusivos do remoto. Por segurança, filtra `.git`, builds, `local.properties`, artefatos, keystores e arquivos comuns de credenciais/segredos; recusa arquivos individuais acima de 8 MB. Se uma operação falhar no meio, commits anteriores permanecem no GitHub; veja o progresso/status e repita se necessário.
6. Para compilação remota Release, siga a seção **Etapa 9 — Primeira configuração Release** no tutorial in-app e no Markdown exportável. Em resumo: selecione e faça backup da mesma keystore Release no NIMATIQ; gere o Base64 do `.p12` no Debian; cadastre/atualize `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD` em **Settings → Secrets and variables → Actions** no próprio repositório; depois publique o código na branch principal correta. Os campos correspondentes no NIMATIQ são apenas nomes que o workflow consulta: não cadastram nem enviam valores secretos. A ação **Vincular** só associa a keystore ao projeto dentro do app.
   - Cada repositório exige seus próprios Secrets e workflow Release. Se `.github/workflows/nimatiq-android-build.yml` já existe na branch, não o recrie. Se estiver ausente, publique primeiro o código e depois use **Criar/Atualizar workflow Release** no NIMATIQ; essa ação grava o workflow, mas não o executa. Inicie a build somente quando código, workflow e Secrets estiverem disponíveis.
   - Nos envios posteriores ao mesmo repositório, basta publicar a nova base se Secrets e workflow Release já estiverem configurados. Confira **Actions**: workflows Debug antigos no GitHub não são necessariamente removidos ao publicar a base.
7. Para rotacionar o PAT, gere outro de privilégio mínimo, substitua-o e valide a autenticação no NIMATIQ; só então revogue o token antigo em GitHub → Developer settings → Personal access tokens.

## Destinos de compilação local

### Termux

O app envia comandos pelo serviço oficial RUN_COMMAND; não simula digitação na interface do Termux. A pasta do projeto é copiada para uma pasta SAF compartilhada escolhida pelo usuário, e artefatos/logs são importados após o callback. É necessário habilitar `allow-external-apps=true`, autorizar a execução externa e manter uma toolchain ARM64 compatível com o projeto (JDK, SDK Platforms, Build Tools e AAPT2). JDK instalado, sozinho, não garante build. Se AAPT2 for incompatível, use Debian/AVF ou GitHub Actions.

### Debian/AVF (POCO X7 Pro)

O Terminal Linux experimental do Android não oferece uma API pública direta para terceiros executarem comandos na VM. O NIMATIQ se conecta a um Runner HTTP local que o usuário inicia dentro do Debian; o app não inicia nem controla a Activity do Terminal.

A instalação inicial passo a passo, incluindo criação da pasta `Downloads/Linux`, dependências, SDK/Command-line Tools, cópia do `setup-celular.sh` do próprio NIMATIQ para um editor de texto, configuração segura do token, teste HTTP 200 e recuperação após reinício, está no **Guia de Uso** e no Markdown em `app/src/main/assets/tutorial_nimatiq_linux_poco_x7_pro.md`. Siga esse tutorial como fonte de verdade; não cole um script grande no prompt do Debian.

O Runner usa token Bearer; configure o mesmo valor no painel Debian/AVF e no arquivo privado `~/.config/nimatiq-runner/token`. O primeiro setup inicia o Runner; em usos posteriores, abra o Debian e rode `~/nimatiq-runner/start-runner.sh`. Não gere token novo apenas porque o processo parou. O loopback `127.0.0.1:8080` só funciona se o Android conseguir alcançar a VM/porta encaminhada.

## Builds locais do projeto NIMATIQ

A base usa Android SDK Platform `android-36.1`, Build Tools `36.0.0` e Gradle Wrapper. Para gerar o Debug:

```bash
./gradlew :app:assembleDebug
```

Para Release, a assinatura é configurada por variáveis de ambiente. O arquivo pessoal de keystore e as credenciais não fazem parte do código-fonte nem devem ser enviados ao GitHub:

```bash
export KEYSTORE_PATH="/caminho/seguro/para/a/keystore.p12"
export KEY_ALIAS="seu-alias"
export STORE_PASSWORD="..."
export KEY_PASSWORD="..."
./gradlew :app:assembleRelease
```

Em Linux ARM64, use um AAPT2 ARM64 compatível com o SDK, por exemplo:

```bash
ANDROID_HOME="$HOME/Android/Sdk" ANDROID_SDK_ROOT="$HOME/Android/Sdk" \
./gradlew -Pandroid.aapt2FromMavenOverride="$HOME/Android/Sdk/build-tools/36.0.0/aapt2" \
  :app:assembleDebug :app:assembleRelease
```

O artefato esperado é `app/build/outputs/apk/release/app-release.apk`. Para gerar atualizações instaláveis sobre uma Release anterior, use sempre a mesma keystore e alias usados naquela versão; uma chave diferente produz uma assinatura incompatível.

## Segurança e privacidade

- PAT GitHub, Bearer Token do Runner e credenciais de keystore permanecem separados e são armazenados pelo NIMATIQ através de proteção baseada em Android Keystore.
- Não imprima, envie em mensagens ou faça commit de tokens, valores de Actions Secrets, senhas, keystores, arquivos `.env` ou arquivos de credenciais.
- O Runner Debian não deve ser exposto à internet sem controles apropriados (TLS/reverse proxy e autenticação forte). O servidor exige `NIMATIQ_RUNNER_TOKEN`.
- Durante builds, `.git`, diretórios `build`/`.gradle`, `local.properties` e keystores comuns são omitidos da sincronização; o arquivo de assinatura necessário é transferido temporariamente pelo fluxo autenticado e removido ao final quando possível.
- Logs completos são guardados no aparelho para inspeção no Histórico de Builds. Revise-os antes de compartilhá-los; o app não executa diagnóstico Gemini.
