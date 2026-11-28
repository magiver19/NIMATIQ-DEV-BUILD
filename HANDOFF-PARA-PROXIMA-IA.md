# Handoff Nimatiq — entrega final

## Escopo e artefatos

Este trabalho alterou o **aplicativo Nimatiq Build**, não compilou o projeto Android do usuário. A pasta-fonte é `/home/ubuntu/nimatiq-work`; o ZIP completo final fica em `/home/ubuntu/Nimatiq-projeto-base-integral.zip` e o APK Debug final em `/home/ubuntu/Nimatiq-debug.apk`.

O identificador Android desta versão é `com.nimatiq.build`, `versionCode=1`, `versionName=1.0.0`. Por usar um identificador novo, o Android instala esta versão como um app separado: exporte os projetos do app anterior para ZIP/armazenamento compartilhado e importe-os nesta versão. Preferências, tokens e outras credenciais precisam ser configurados novamente. O app não foi executado em POCO físico ou emulador neste sandbox.

## Implementações integradas

| Área | Mudança |
|---|---|
| Terminal | Campo de comando com margem inferior, `imePadding()` e NavigationBar do app oculta enquanto o teclado está aberto. |
| Projetos e Arquivos | Arquivos é subpágina da mesma rota Projetos, com botão e `BackHandler` para retornar à lista. |
| Guia de Uso | Passo a passo in-app para Debian/AVF, Termux e GitHub Actions, incluindo comandos, configuração no telefone/Nimatiq, diferenças Debug/Release e recuperação do Bearer Token. |
| Build e histórico | Cada build manual/assistido registra sucesso, falha de compilação e falha de pré-requisito; Room v1→v2 preserva dados e adiciona log integral. Cards do histórico abrem/copiam o log completo. Runs GitHub Actions recebem registros por ID e logs dos três runs recentes concluídos são sincronizados ao atualizar a tela. |
| Progresso | Gradle Manager e Build Assistido exibem progresso por etapas verificáveis; a UI explica que o Gradle não fornece percentual universal. Runs GitHub em andamento usam indicador indeterminado em vez de uma porcentagem inventada. |
| Diagnóstico Etapa 11 | Regras locais citam evidências de falha; integração Gemini generativa opcional analisa automaticamente logs após falhas. Nenhum comando recomendado é executado sem autorização. |
| Termux | `JAVA_HOME`, `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `ANDROID_NDK_HOME` e PATH configurados no app são exportados aos comandos Termux. |

A criação de token do tutorial usa `od -An -N32 -tx1 /dev/urandom | tr -d ' \n'; echo`. O guia esclarece que o token é segredo não recuperável após salvo, que `setup-celular.sh` reutiliza o arquivo existente sem perguntar outra vez e como fazer rotação sincronizada sem expor o valor no histórico. O app cifra localmente chaves Gemini com Android Keystore; sem chave Gemini, o diagnóstico permanece local. Com chave, trecho sanitizado do log e metadados técnicos são enviados ao Google. Consulte `docs/IA-DIAGNOSTICO.md`.

## Validação

`./gradlew :app:compileDebugKotlin --no-daemon` passou e o `:app:assembleDebug --no-daemon` final concluiu com `BUILD SUCCESSFUL`. O APK foi verificado por `apksigner` (v2), alinhado por `zipalign` e testado como arquivo ZIP. Package ID e versão foram lidos do Manifest com `apkanalyzer`.

- Tamanho do APK: **21.752.020 bytes**.
- SHA-256 do APK: `c1acb324ce3e6bc031e21b95e472a76cf514d4371e790e6fbf293641f03b7453`.
- SHA-256 do certificado Debug novo: `e96444a33e7764abf9c72c0ae1eb0dc084beddac68d200aa6c19709731c8d890`.

Os testes unitários compilaram, mas **4 de 5 testes Robolectric falharam antes da lógica testada** porque o runtime nativo de Robolectric não suporta Linux `aarch64`: `The Robolectric native runtime is not supported on Linux (aarch64)` em `DefaultNativeRuntimeLoader`. Não declarar a suite aprovada. Para construir o APK no sandbox ARM64 foi usado o AAPT2/AIDL/zipalign/split-select ARM64 do release Commit451 indicado pelo próprio instalador do projeto e todos os quatro binários passaram validação SHA-256.

## Assinatura e instalação

O APK Debug anterior do handoff tinha certificado SHA-256 `e27bcc67f6653852f6aa671ee0c77990161acb326f28cfe762dc2cdb3aa18f5a`; o APK novo tem outro certificado (`e96444...`). A chave Debug gerada foi deixada fora do ZIP-fonte. Se o APK anterior ainda estiver instalado, o Android não permitirá atualizar por cima com esta assinatura. Antes de desinstalar, o usuário precisa exportar os projetos e fazer backup da keystore e credenciais; então pode desinstalar a versão antiga, instalar o novo APK Debug e importar os projetos. Para futuros Release/atualizações distribuíveis, configurar a keystore original do proprietário.

## Limite pendente sobre o projeto do usuário

O handoff anterior informa que o Runner Debian/AVF iniciou `assembleDebug` para um projeto do usuário, mas a exceção/stacktrace final não foi fornecida. As mensagens do daemon que foram compartilhadas eram informativas e não identificavam a causa. Este trabalho melhora o Nimatiq, mas não prova que o projeto do usuário compila. Para diagnosticar a falha real ainda são necessárias as últimas 60–100 linhas do log, ocultando tokens e senhas.

## Segurança e build reproduzível

O ZIP-fonte não contém caches, diretórios de build, `local.properties`, `.env`, APKs, tokens, keystores pessoais ou `debug.keystore`. Inclui o `README.md`, este handoff, `docs/IA-DIAGNOSTICO.md`, app e `runner-backend/`. Para reconstruir em SDK/JDK compatíveis:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
./gradlew :app:compileDebugKotlin --no-daemon
./gradlew :app:assembleDebug --no-daemon
```

Em Linux ARM64, o AAPT2 x86-64 oficial pode não executar; use ferramentas ARM64 compatíveis com o compileSdk e configure `android.aapt2FromMavenOverride` conforme descrito em `runner-backend/setup-celular.sh`.
