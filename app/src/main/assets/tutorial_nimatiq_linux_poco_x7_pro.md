# NIMATIQ no POCO X7 Pro — instalação limpa, Debian/AVF e primeiro build

Este guia acompanha uma instalação nova do NIMATIQ e do Terminal Linux nativo do Android até o Runner conectado e uma compilação. Siga as etapas principais em ordem. A instalação do Debian, dependências, Android SDK e Runner é feita uma vez; no uso diário, basta iniciar o Runner.

> **Ambientes do NIMATIQ:** este guia é para **Debian / AVF**. O **Termux** é outro Linux e exige configuração própria. O **Shell Android** é um ambiente restrito para inspeção simples e não executa builds Gradle. **GitHub Actions** compila remotamente e segue o fluxo opcional no final.

## 1. Instalar o NIMATIQ e iniciar o Terminal Linux

### Instalar o aplicativo

1. Obtenha o APK Release do NIMATIQ pelo canal confiável que forneceu o aplicativo. No Android, abra o APK em Arquivos/Downloads e conclua a instalação. Se solicitado, permita a instalação para essa origem.
2. Abra o NIMATIQ uma vez. Não teste ainda a conexão do Runner.

### Ativar Debian/AVF

1. No POCO, abra **Configurações → Sobre o telefone → Informações detalhadas e especificações**. Toque repetidamente em **Versão do SO/HyperOS** até ativar as Opções do desenvolvedor. Os nomes podem variar por versão/região.
2. Abra **Configurações → Configurações adicionais → Opções do desenvolvedor**. Ative **Ambiente de desenvolvimento do Linux / Linux development environment**, se disponível, e abra o app **Terminal**.
3. Conecte ao Wi‑Fi e espere a instalação inicial da imagem Debian terminar. Um prompt parecido com `droid@localhost:~$` indica que o shell está pronto.
4. No Terminal Debian, verifique a arquitetura e crie a pasta compartilhada:

```bash
uname -m
ls -la /mnt/shared
mkdir -p /mnt/shared/Linux
cd /mnt/shared/Linux
pwd
```

`uname -m` deve indicar `aarch64` ou `arm64`; `pwd` deve indicar `/mnt/shared/Linux`. No Android, esse caminho corresponde a **Armazenamento interno → Download → Linux**. Se `/mnt/shared` não existir, espere o Terminal concluir a inicialização e tente novamente. `termux-setup-storage` não se aplica ao Debian.

## 2. Preparar e, se necessário, reparar o Debian

Execute os comandos individualmente. Não interrompa `apt` ou `dpkg` enquanto estiverem em execução. Não é necessário começar com `apt-get upgrade -y`; atualizações amplas do sistema não fazem parte da instalação mínima do Runner.

### Verificar o estado do gerenciador de pacotes

```bash
pgrep -af 'apt|dpkg' || true
if command -v sudo >/dev/null 2>&1; then sudo dpkg --audit; else dpkg --audit; fi
df -h /
```

Se `dpkg --audit` não listar pacotes pendentes e nenhum processo `apt`/`dpkg` estiver ativo, passe à instalação das dependências. Se o Terminal fechou durante uma operação, reabra-o, aguarde o prompt e confira primeiro se ainda há um processo de pacote ativo. Não apague arquivos `lock` manualmente.

Se houver pacotes desempacotados, mas ainda não configurados, conclua a configuração pendente:

```bash
if command -v sudo >/dev/null 2>&1; then
  sudo dpkg --configure -a
else
  dpkg --configure -a
fi
```

Se `apt` ainda indicar dependências quebradas, atualize os índices e simule o reparo antes de executá-lo:

```bash
if command -v sudo >/dev/null 2>&1; then
  sudo apt-get update
  sudo apt-get -s --fix-broken install
else
  apt-get update
  apt-get -s --fix-broken install
fi
```

Leia o resumo da simulação. Se ele propuser uma correção coerente e sem remoções inesperadas, execute o reparo real e confirme com `Y` quando solicitado:

```bash
if command -v sudo >/dev/null 2>&1; then
  sudo apt-get --fix-broken install
else
  apt-get --fix-broken install
fi
```

Se a simulação sugerir remover componentes importantes ou o reparo continuar falhando, pare e guarde as últimas linhas do erro para diagnóstico. Não repita várias instalações grandes em sequência.

### Instalar as ferramentas necessárias

```bash
if command -v sudo >/dev/null 2>&1; then
  sudo apt-get update && sudo apt-get install -y nodejs npm openjdk-17-jdk unzip curl ca-certificates git python3 build-essential cmake ninja-build zip jq file rsync iproute2 procps
else
  apt-get update && apt-get install -y nodejs npm openjdk-17-jdk unzip curl ca-certificates git python3 build-essential cmake ninja-build zip jq file rsync iproute2 procps
fi
```

Confira as versões:

```bash
printf 'Arquitetura: '; uname -m
java -version
javac -version
node --version
npm --version
```

No POCO ARM64, espera-se `aarch64`/`arm64`, Java 17 e `javac` 17. O pacote `iproute2` fornece `ss`, usado no diagnóstico da porta do Runner. O projeto usa Gradle Wrapper; não instale Gradle globalmente.

## 3. Instalar o Android SDK Command-line Tools

O setup do Runner procura primeiro as variáveis `ANDROID_HOME`/`ANDROID_SDK_ROOT` e aceita por padrão `$HOME/android-sdk`. Use esse caminho para manter o tutorial, o setup e o Runner alinhados. Se o `sdkmanager` já existir ali, pule o download.

### Baixar e extrair as ferramentas

O arquivo pode ser grande; prefira Wi‑Fi.

```bash
mkdir -p "$HOME/android-sdk/cmdline-tools/latest" "$HOME/nimatiq-cmdline-extract"
cd "$HOME"
curl -fL --retry 3 "https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip" -o commandlinetools-linux.zip
unzip -tq commandlinetools-linux.zip
unzip -q commandlinetools-linux.zip -d "$HOME/nimatiq-cmdline-extract"
cp -a "$HOME/nimatiq-cmdline-extract/cmdline-tools/." "$HOME/android-sdk/cmdline-tools/latest/"
```

`unzip -tq` verifica a integridade do arquivo. A estrutura final deve conter `android-sdk/cmdline-tools/latest/bin/sdkmanager`.

### Configurar o ambiente do shell

```bash
grep -qxF 'export ANDROID_HOME="$HOME/android-sdk"' "$HOME/.bashrc" || echo 'export ANDROID_HOME="$HOME/android-sdk"' >> "$HOME/.bashrc"
grep -qxF 'export ANDROID_SDK_ROOT="$ANDROID_HOME"' "$HOME/.bashrc" || echo 'export ANDROID_SDK_ROOT="$ANDROID_HOME"' >> "$HOME/.bashrc"
grep -qxF 'export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"' "$HOME/.bashrc" || echo 'export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"' >> "$HOME/.bashrc"
source "$HOME/.bashrc"
printf 'ANDROID_HOME=%s\n' "$ANDROID_HOME"
command -v sdkmanager
sdkmanager --version
```

Se o Terminal usar outro shell interativo, carregue essas variáveis no arquivo de inicialização correspondente. O `setup-celular.sh` também verifica `$HOME/android-sdk` mesmo quando a variável não está carregada.

### Aceitar licenças e instalar SDKs

Esta base compila o próprio NIMATIQ com API 36.1, enquanto os projetos Android novos criados no app começam com API 35. Instale as duas plataformas para não deixar um dos caminhos sem SDK:

```bash
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" --licenses
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$ANDROID_HOME" \
  'platforms;android-35' 'platforms;android-36.1' 'build-tools;36.0.0'
ls -ld "$ANDROID_HOME/platforms/android-35" \
  "$ANDROID_HOME/platforms/android-36.1" \
  "$ANDROID_HOME/build-tools/36.0.0"
```

Continue somente se os três diretórios existirem. O setup do Runner instala substitutos ARM64 compatíveis para ferramentas específicas de Build Tools 36.0.0. Não execute no Debian ARM64 binários x86‑64 de `aapt2` ou `aidl`.

## 4. Copiar o instalador e iniciar o Runner

### Copiar o setup do NIMATIQ

1. No NIMATIQ, abra **Debian / AVF → Instalar ou recuperar o Runner → Abrir Kit do Runner**. Selecione `setup-celular.sh` e toque **Copiar**.
2. No Android, abra um editor de texto simples, cole o conteúdo e salve como **texto puro UTF‑8** em `Armazenamento interno/Download/Linux/setup-celular.sh`. Confira que o nome não terminou em `.txt`.
3. No Debian, confira o arquivo compartilhado, copie-o para sua pasta pessoal e valide a sintaxe:

```bash
ls -l /mnt/shared/Linux/setup-celular.sh
cp /mnt/shared/Linux/setup-celular.sh "$HOME/setup-celular.sh"
chmod 700 "$HOME/setup-celular.sh"
bash -n "$HOME/setup-celular.sh"
```

Se `ls` disser que o arquivo não existe, confira a pasta **Downloads/Linux** no Android e o nome exato. Não cole o script inteiro no prompt Linux.

### Criar e salvar um único Bearer Token

Use o mesmo token no campo do NIMATIQ e no Debian. Ele não é o PAT do GitHub. Na aba Debian em que você iniciará o Runner, gere e copie o valor exibido. Não feche essa aba antes de salvar o token:

```bash
TOKEN="$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')"
echo "$TOKEN"
```

No NIMATIQ, abra **Debian / AVF**, informe `http://127.0.0.1:8080`, cole o token em **Bearer Token do Runner** e toque **Salvar conexão**. Volte à mesma aba Debian e salve a variável sem imprimi-la novamente:

```bash
mkdir -p "$HOME/.config/nimatiq-runner"
printf '%s' "$TOKEN" > "$HOME/.config/nimatiq-runner/token"
chmod 600 "$HOME/.config/nimatiq-runner/token"
unset TOKEN
echo 'Token salvo no Linux.'
printf 'Bytes: '; wc -c < "$HOME/.config/nimatiq-runner/token"
```

O tamanho esperado é **64 bytes**. Não execute `cat` do arquivo sozinho: isso revela o token. Se a aba foi fechada antes de salvar, gere outro valor e substitua-o nos dois lados.

### Instalar e iniciar pela primeira vez

```bash
bash "$HOME/setup-celular.sh"
```

O setup prepara o Runner, instala as dependências Node e, ao terminar, inicia o servidor. Aguarde:

```text
Nimatiq Runner listening on 8080
```

Mantenha essa aba aberta. **Não inicie `start-runner.sh` em seguida**: a instalação inicial já deixou o Runner ativo.

## 5. Testar a conexão e compilar

### Testar a API local no Debian

Sem fechar a aba que mostra `Nimatiq Runner listening on 8080`, abra uma segunda aba do Terminal Linux. Carregue o token em uma variável sem exibi-lo:

```bash
TOKEN="$(cat "$HOME/.config/nimatiq-runner/token")"
```

Teste a API:

```bash
curl -sS --connect-timeout 5 -o /dev/null -w 'HTTP %{http_code}\n' \
  -H "Authorization: Bearer $TOKEN" \
  http://127.0.0.1:8080/api/v1/env
```

Depois limpe a variável:

```bash
unset TOKEN
```

O resultado esperado é `HTTP 200`. `HTTP 401` significa que os tokens não correspondem. `HTTP 503` significa que o servidor não carregou um token válido. `HTTP 000` ou conexão recusada significa que o Runner está parado ou o endereço não está acessível.

### Testar no app e compilar

1. Somente depois do `HTTP 200` local, volte ao NIMATIQ → **Debian / AVF** e toque **Testar conexão**. Se o curl funcionar no Debian mas o teste do app falhar, confirme a URL e o token salvos. O Android precisa conseguir alcançar a porta 8080 da VM; confira a conectividade/encaminhamento disponibilizado pelo ambiente AVF.
2. Abra **Projetos** e selecione, importe ou crie um projeto. Confira o `compileSdk` daquele projeto e instale a plataforma SDK correspondente, se ainda não estiver no Android SDK. Se o projeto declarar `ndkVersion`/`externalNativeBuild`, instale no SDK Manager exatamente a revisão de NDK declarada.
3. Execute **Build Assistido** ou **Build manual** em Debian / AVF. Para uma build Release assinada, configure a KeyStore correta antes do build e mantenha o arquivo e as senhas protegidos.
4. Abra **Histórico de Builds** e confira o estado e o log completo. Considere a compilação concluída somente quando o histórico reportar sucesso. Depois, use **Exportar APK/AAB** no registro correspondente.

## 6. Uso diário e recuperação

### Iniciar o Runner em outra sessão

Depois da instalação inicial, não gere um token novo e não execute `setup-celular.sh` sempre que fechar o app, o Terminal ou reiniciar o celular. Os arquivos continuam no Debian, mas o processo pode parar quando a VM fecha.

1. Abra o Terminal Linux e aguarde o prompt Debian.
2. Inicie o Runner já instalado:

```bash
$HOME/nimatiq-runner/start-runner.sh
```

3. Mantenha essa aba aberta e espere `Nimatiq Runner listening on 8080`.
4. No NIMATIQ, abra **Debian / AVF → Testar conexão**. Ao conectar, compile pelo projeto selecionado.

Fechar o Terminal sem pressionar `Ctrl+C` não corrompe a instalação. Em geral, apenas encerra o processo; reabra o Terminal e inicie `start-runner.sh` novamente.

### Diagnóstico sem imprimir o token

```bash
if [ -x "$HOME/nimatiq-runner/start-runner.sh" ]; then echo 'Runner instalado'; else echo 'Runner ausente'; fi
if [ -s "$HOME/.config/nimatiq-runner/token" ]; then printf 'Token presente; bytes: '; wc -c < "$HOME/.config/nimatiq-runner/token"; else echo 'Token ausente'; fi
ss -lntp | grep ':8080' || echo 'Porta 8080 sem processo escutando'
```

- **Runner instalado + token com 64 bytes + porta fechada:** execute `start-runner.sh`. Não execute o instalador.
- **Runner já escutando:** não inicie um segundo processo; teste a conexão no app.
- **HTTP 000/conexão recusada:** confira se o processo está ativo, se a URL está correta e se o Android consegue alcançar a VM.
- **HTTP 401:** o token do app é diferente do token Linux. Faça uma rotação sincronizada.
- **HTTP 503:** o servidor respondeu, mas está sem token carregado; confira se o arquivo existe e se tem 64 bytes, pare o Runner e inicie novamente.
- **`setup-celular.sh: No such file`:** confirme `Downloads/Linux/setup-celular.sh` no Android e `/mnt/shared/Linux/setup-celular.sh` no Debian antes de copiá-lo para `$HOME`.
- **`/mnt/shared` ausente:** aguarde a inicialização do Terminal Linux; não use comandos de armazenamento do Termux.
- **`ss: command not found`:** instale `iproute2` usando apt e repita o diagnóstico.

### Recuperar dpkg/apt

Se uma instalação for interrompida, reabra o Terminal e confirme que nenhum processo `apt` ou `dpkg` ainda está ativo. Depois:

```bash
if command -v sudo >/dev/null 2>&1; then sudo dpkg --configure -a; else dpkg --configure -a; fi
```

Se apt continuar informando dependências quebradas, execute `apt-get update` e primeiro simule com `apt-get -s --fix-broken install`. Revise a lista; só então rode `apt-get --fix-broken install`. Não remova arquivos `lock` manualmente nem aceite remoções inesperadas.

### Rotacionar o token somente se necessário

Use este processo somente se o token foi perdido ou os testes retornam `HTTP 401`/`503` após confirmar que o Runner está ativo:

1. Pare o Runner com `Ctrl+C` na aba em que ele está rodando.
2. Gere um valor novo e copie-o apenas uma vez:

```bash
TOKEN="$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')"
echo "$TOKEN"
```

3. No NIMATIQ → **Debian / AVF**, salve esse novo valor no campo Bearer Token.
4. Na mesma aba Debian, grave o mesmo valor, limpe a variável e inicie o Runner:

```bash
mkdir -p "$HOME/.config/nimatiq-runner"
printf '%s' "$TOKEN" > "$HOME/.config/nimatiq-runner/token"
chmod 600 "$HOME/.config/nimatiq-runner/token"
unset TOKEN
$HOME/nimatiq-runner/start-runner.sh
```

5. Valide `HTTP 200` antes de compilar. Se `start-runner.sh` não existir, recopie o setup pelo Kit do Runner e execute-o somente depois de confirmar que o mesmo token está salvo no NIMATIQ e no Debian.

## Caminhos opcionais: Termux e GitHub Actions

### Termux • Build Local

Termux é separado do Debian/AVF. Nele, instale a versão oficial compatível com o Android, abra o app e execute:

```bash
pkg update -y && pkg upgrade -y
termux-setup-storage
mkdir -p ~/.termux
touch ~/.termux/termux.properties
grep -qxF 'allow-external-apps=true' ~/.termux/termux.properties || echo 'allow-external-apps=true' >> ~/.termux/termux.properties
```

Reinicie o Termux. Instale um JDK ARM64 disponível, Git e unzip:

```bash
pkg search openjdk
pkg install -y openjdk-17 git unzip
java -version
uname -m
```

Builds Android também exigem platform e Build Tools compatíveis com AGP/SDK e executáveis ARM64. Se `aapt2`/`aidl` der `Exec format error`, use Debian/AVF ou GitHub Actions.

### GitHub Actions • build remoto

O PAT GitHub e o Bearer Token do Runner são credenciais diferentes. Para os recursos do app, prefira um Fine-grained PAT com validade curta e apenas os repositórios necessários. Conceda somente as permissões necessárias para **Administration**, **Contents**, **Actions** e **Workflows**; organizações podem exigir aprovação. Uma Classic token com `repo` é mais ampla.

Para uma primeira build Release:

1. No NIMATIQ, crie ou selecione a mesma KeyStore Release que será usada nas atualizações e exporte uma cópia `.p12` protegida.
2. No Debian, gere Base64 do arquivo sem alterar o arquivo original (troque o nome de exemplo):

   ```bash
   base64 -w 0 "/mnt/shared/Linux/NOME-EXATO-DA-CHAVE.p12"; printf '\n'
   ```

   Copie somente o Base64. Não copie o prompt nem cole a senha na conversa.
3. No próprio repositório GitHub, em **Settings → Secrets and variables → Actions**, crie/atualize `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD` com os dados dessa mesma KeyStore. Cada repositório tem seus próprios Secrets.
4. Envie o projeto para a branch principal correta. Confira se `.github/workflows/nimatiq-android-build.yml` existe nessa branch. Se estiver ausente, publique primeiro o código e depois use **Criar/Atualizar workflow Release** no NIMATIQ; essa ação grava o arquivo, mas não inicia o build.
5. Use **Executar** no workflow somente depois de confirmar o código, o workflow e os Secrets. Publicar alterações futuras pode iniciar workflows associados ao evento `push`; confira a aba Actions se o repositório tiver vários workflows.

A ação **Vincular** no NIMATIQ associa a KeyStore ao projeto no app; ela não envia a chave nem cria GitHub Secrets. O Shell Android não é Debian, Termux ou um ambiente de build.

## Referências

- Android Open Source Project — Linux development environment e AVF: https://source.android.com/docs/core/virtualization/usecases
- Android Developers — Linux development environment: https://developer.android.com/about/versions/15/release-notes#linux-development-environment
- Xiaomi Support — Opções do desenvolvedor: https://www.mi.com/global/support/faq/details/KA-168765/
- Android Developers — Android SDK Command-line Tools: https://developer.android.com/studio
- Android Developers — sdkmanager: https://developer.android.com/tools/sdkmanager
- Android Developers — JDK para builds Android: https://developer.android.com/build/jdks
