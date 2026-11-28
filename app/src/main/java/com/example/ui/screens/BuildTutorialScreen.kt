package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.ActionFeedbackBanner
import com.example.ui.components.ActionFeedbackTone
import com.example.ui.components.IdeSectionCard
import com.example.ui.components.MonospaceCodeBox
import com.example.ui.components.NimatiqCard
import com.example.ui.components.NimatiqNavigationRow
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan

private val guideSteps = listOf(
    "Instalar NIMATIQ e iniciar o Debian",
    "Preparar e reparar o Debian",
    "Instalar o Android SDK",
    "Instalar e iniciar o Runner",
    "Conectar e compilar",
    "Uso diário e recuperação"
)

@Composable
fun BuildTutorialScreen(
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedStep by rememberSaveable { mutableStateOf<Int?>(null) }
    var exportFeedback by remember { mutableStateOf("") }
    val context = LocalContext.current
    val tutorialExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { destinationUri ->
        if (destinationUri == null) {
            exportFeedback = "Exportação cancelada."
        } else {
            runCatching {
                context.assets.open("tutorial_nimatiq_linux_poco_x7_pro.md").use { input ->
                    val output = context.contentResolver.openOutputStream(destinationUri)
                        ?: error("Não foi possível abrir o arquivo de destino.")
                    output.use { input.copyTo(it) }
                }
            }.onSuccess {
                exportFeedback = "Tutorial Markdown exportado para o local escolhido."
            }.onFailure { error ->
                exportFeedback = "Falha ao exportar tutorial: ${error.message ?: "erro de gravação"}"
            }
        }
    }

    BackHandler(enabled = selectedStep != null) {
        selectedStep = null
    }

    if (selectedStep == null) {
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item {
                Text(
                    "Guia de instalação e build",
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                IdeSectionCard(
                    title = "Do app ao primeiro APK",
                    subtitle = "Siga as etapas na ordem. A preparação acontece uma vez; depois, inicie o Runner e compile.",
                    icon = Icons.Outlined.Info
                ) {
                    Text(
                        "Este caminho usa o Terminal Linux nativo do Android (Debian/AVF). Debian, Termux e Shell Android são ambientes diferentes; os comandos deste guia são para Debian.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    NimatiqPrimaryButton(
                        text = "Começar pela etapa 1",
                        onClick = { selectedStep = 0 },
                        modifier = Modifier.fillMaxWidth().testTag("start_build_tutorial_button")
                    )
                    Spacer(Modifier.height(8.dp))
                    NimatiqSecondaryButton(
                        text = "Exportar tutorial completo (.md)",
                        onClick = { tutorialExportLauncher.launch("Tutorial-NIMATIQ-POCO-X7-Pro.md") },
                        icon = Icons.Filled.Download,
                        modifier = Modifier.fillMaxWidth().testTag("export_build_tutorial_button")
                    )
                    if (exportFeedback.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        ActionFeedbackBanner(
                            exportFeedback,
                            if (exportFeedback.startsWith("Falha")) ActionFeedbackTone.ERROR else ActionFeedbackTone.SUCCESS
                        )
                    }
                }
            }
            items(guideSteps.size) { index ->
                GuideStepCard(
                    number = index + 1,
                    title = guideSteps[index],
                    onClick = { selectedStep = index }
                )
            }
            item {
                IdeSectionCard(title = "Atalhos do aplicativo", subtitle = "Abra as áreas usadas ao longo do processo.") {
                    GuideNavButton("Debian / AVF e conexão do Runner", NimatiqRoutes.ROUTE_LINUX_RUNNER, onNavigate)
                    GuideNavButton("Projetos", NimatiqRoutes.ROUTE_PROJECTS, onNavigate)
                    GuideNavButton("Histórico de Builds", NimatiqRoutes.ROUTE_BUILD_HISTORY, onNavigate)
                    GuideNavButton("Termux • caminho alternativo", NimatiqRoutes.ROUTE_TERMUX, onNavigate)
                    GuideNavButton("GitHub • Actions", NimatiqRoutes.ROUTE_GITHUB, onNavigate)
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    } else {
        val stepIndex = selectedStep!!.coerceIn(0, guideSteps.lastIndex)
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item {
                NimatiqSecondaryButton(
                    text = "Voltar ao guia",
                    onClick = { selectedStep = null },
                    modifier = Modifier.fillMaxWidth().testTag("tutorial_internal_back_button")
                )
            }
            item {
                Text(
                    "Etapa ${stepIndex + 1} de ${guideSteps.size} • ${guideSteps[stepIndex]}",
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                when (stepIndex) {
                    0 -> InstallAppAndLinuxDetails()
                    1 -> PrepareDebianDetails()
                    2 -> InstallAndroidSdkDetails()
                    3 -> InstallRunnerDetails(onNavigate)
                    4 -> ConnectAndBuildDetails(onNavigate)
                    else -> DailyUseAndRecoveryDetails(onNavigate)
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun InstallAppAndLinuxDetails() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IdeSectionCard(title = "1. Instalar o NIMATIQ", icon = Icons.Filled.Computer) {
            GuideStep(1, "Obtenha o APK Release do NIMATIQ pelo canal confiável que forneceu o aplicativo. No Android, abra o APK em Arquivos/Downloads e permita a instalação para essa origem somente se o sistema solicitar.")
            GuideStep(2, "Abra o NIMATIQ uma vez. Ainda não teste a conexão: o Runner será configurado nas próximas etapas.")
        }
        IdeSectionCard(title = "2. Ativar o Terminal Linux nativo", subtitle = "O nome das opções pode variar conforme a versão do HyperOS.", icon = Icons.Filled.Terminal) {
            GuideStep(1, "No POCO, abra Configurações → Sobre o telefone → Informações detalhadas e especificações. Toque repetidamente em Versão do SO/HyperOS até ativar as Opções do desenvolvedor.")
            GuideStep(2, "Abra Configurações → Configurações adicionais → Opções do desenvolvedor. Ative Ambiente de desenvolvimento do Linux/Linux development environment e abra o app Terminal.")
            GuideStep(3, "Conecte ao Wi‑Fi e aguarde a instalação inicial da imagem Debian terminar. Quando aparecer um prompt como droid@localhost:~$, o Terminal está pronto.")
            GuideStep(4, "No Debian, confira a arquitetura e prepare a pasta compartilhada Downloads/Linux:")
            CopyableCodeBlock("uname -m\nls -la /mnt/shared\nmkdir -p /mnt/shared/Linux\ncd /mnt/shared/Linux\npwd")
            ActionFeedbackBanner("Esperado: uname -m mostra aarch64/arm64 e pwd mostra /mnt/shared/Linux. Se /mnt/shared ainda não existir, aguarde a inicialização do Terminal. Não use termux-setup-storage no Debian.", ActionFeedbackTone.INFO)
        }
    }
}

@Composable
private fun PrepareDebianDetails() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IdeSectionCard(title = "1. Conferir o estado do Debian", subtitle = "Execute os comandos separadamente. Não interrompa apt ou dpkg enquanto estiverem trabalhando.", icon = Icons.Filled.Terminal) {
            CopyableCodeBlock("pgrep -af 'apt|dpkg' || true\nif command -v sudo >/dev/null 2>&1; then sudo dpkg --audit; else dpkg --audit; fi\ndf -h /")
            Text("Se dpkg --audit não listar problemas e não houver apt/dpkg em execução, siga para as dependências. Se a saída listar pacotes não configurados, reabra o Terminal se ele fechou e execute:", style = MaterialTheme.typography.bodySmall)
            CopyableCodeBlock("if command -v sudo >/dev/null 2>&1; then sudo dpkg --configure -a; else dpkg --configure -a; fi")
            GuideStep(2, "Se apt informar dependências quebradas, atualize os índices e primeiro simule a correção. Leia o resumo antes de aceitar qualquer remoção de pacotes:")
            CopyableCodeBlock("if command -v sudo >/dev/null 2>&1; then sudo apt-get update && sudo apt-get -s --fix-broken install; else apt-get update && apt-get -s --fix-broken install; fi")
            ActionFeedbackBanner("Se a simulação indicar uma solução coerente, sem remoções inesperadas, execute apt-get --fix-broken install e confirme com Y quando solicitado. Se propuser remover componentes importantes ou continuar falhando, pare e guarde o trecho final do erro para diagnóstico.", ActionFeedbackTone.INFO)
        }
        IdeSectionCard(title = "2. Instalar dependências", subtitle = "Java 17 é usado pelo Runner Debian; o projeto usa seu próprio Gradle Wrapper.", icon = Icons.Filled.Terminal) {
            CopyableCodeBlock("if command -v sudo >/dev/null 2>&1; then\n  sudo apt-get update && sudo apt-get install -y nodejs npm openjdk-17-jdk unzip curl ca-certificates git python3 build-essential cmake ninja-build zip jq file rsync iproute2 procps\nelse\n  apt-get update && apt-get install -y nodejs npm openjdk-17-jdk unzip curl ca-certificates git python3 build-essential cmake ninja-build zip jq file rsync iproute2 procps\nfi")
            GuideStep(1, "Aguarde o comando terminar. Confira arquitetura, Java, compilador Java, Node e npm:")
            CopyableCodeBlock("printf 'Arquitetura: '; uname -m\njava -version\njavac -version\nnode --version\nnpm --version")
            ActionFeedbackBanner("Esperado no aparelho ARM64: aarch64/arm64, Java 17, javac 17 e versões de Node/npm instaladas. Não é necessário executar apt-get upgrade -y para preparar o Runner; se uma atualização do sistema for necessária, faça-a em uma janela separada.", ActionFeedbackTone.INFO)
        }
    }
}

@Composable
private fun InstallAndroidSdkDetails() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IdeSectionCard(title = "1. Baixar Command-line Tools", subtitle = "O caminho \$HOME/android-sdk é o padrão reconhecido pelo setup-celular.sh.", icon = Icons.Filled.Download) {
            GuideStep(1, "Se sdkmanager já existir em \$HOME/android-sdk/cmdline-tools/latest/bin, pule o download. Caso contrário, use Wi‑Fi: o arquivo é grande.")
            CopyableCodeBlock("mkdir -p \"\$HOME/android-sdk/cmdline-tools/latest\" \"\$HOME/nimatiq-cmdline-extract\"\ncd \"\$HOME\"\ncurl -fL --retry 3 \"https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip\" -o commandlinetools-linux.zip\nunzip -tq commandlinetools-linux.zip\nunzip -q commandlinetools-linux.zip -d \"\$HOME/nimatiq-cmdline-extract\"\ncp -a \"\$HOME/nimatiq-cmdline-extract/cmdline-tools/.\" \"\$HOME/android-sdk/cmdline-tools/latest/\"")
            Text("unzip -tq verifica a integridade do arquivo ZIP antes da extração. Não extraia o diretório cmdline-tools diretamente dentro de latest; o comando acima copia o conteúdo para a estrutura esperada pelo sdkmanager.", style = MaterialTheme.typography.bodySmall)
        }
        IdeSectionCard(title = "2. Configurar e instalar plataformas", subtitle = "Instale API 35 para projetos novos e 36.1 para a base atual do NIMATIQ.", icon = Icons.Filled.Terminal) {
            CopyableCodeBlock("grep -qxF 'export ANDROID_HOME=\"\$HOME/android-sdk\"' \"\$HOME/.bashrc\" || echo 'export ANDROID_HOME=\"\$HOME/android-sdk\"' >> \"\$HOME/.bashrc\"\ngrep -qxF 'export ANDROID_SDK_ROOT=\"\$ANDROID_HOME\"' \"\$HOME/.bashrc\" || echo 'export ANDROID_SDK_ROOT=\"\$ANDROID_HOME\"' >> \"\$HOME/.bashrc\"\ngrep -qxF 'export PATH=\"\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH\"' \"\$HOME/.bashrc\" || echo 'export PATH=\"\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH\"' >> \"\$HOME/.bashrc\"\nsource \"\$HOME/.bashrc\"\nprintf 'ANDROID_HOME=%s\\n' \"\$ANDROID_HOME\"\ncommand -v sdkmanager\nsdkmanager --version")
            GuideStep(1, "Aceite as licenças e instale as plataformas/build tools requeridas. O projeto NIMATIQ usa compileSdk 36.1; os projetos criados pelo NIMATIQ começam em API 35.")
            CopyableCodeBlock("yes | \"\$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager\" --sdk_root=\"\$ANDROID_HOME\" --licenses\n\"\$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager\" --sdk_root=\"\$ANDROID_HOME\" 'platforms;android-35' 'platforms;android-36.1' 'build-tools;36.0.0'\nls -ld \"\$ANDROID_HOME/platforms/android-35\" \"\$ANDROID_HOME/platforms/android-36.1\" \"\$ANDROID_HOME/build-tools/36.0.0\"")
            ActionFeedbackBanner("Só continue quando os três diretórios aparecerem. Não instale Gradle global. No Debian ARM64, o setup do Runner instala os executáveis ARM64 compatíveis para Build Tools 36.0.0; não substitua esses binários por versões x86-64.", ActionFeedbackTone.INFO)
        }
    }
}

@Composable
private fun InstallRunnerDetails(onNavigate: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IdeSectionCard(title = "1. Copiar o instalador do NIMATIQ", subtitle = "Use o Kit do Runner; não cole o script grande no prompt Linux.", icon = Icons.Filled.Computer) {
            GuideStep(1, "No NIMATIQ, abra Debian / AVF → Instalar ou recuperar o Runner → Abrir Kit do Runner. Selecione setup-celular.sh e use Copiar.")
            GuideStep(2, "No Android, abra um editor de texto simples, cole o conteúdo e salve como texto puro UTF‑8 em Armazenamento interno/Download/Linux/setup-celular.sh. Não deixe o editor acrescentar .txt.")
            GuideStep(3, "No Debian, confira e copie o arquivo para sua pasta pessoal:")
            CopyableCodeBlock("ls -l /mnt/shared/Linux/setup-celular.sh\ncp /mnt/shared/Linux/setup-celular.sh \"\$HOME/setup-celular.sh\"\nchmod 700 \"\$HOME/setup-celular.sh\"\nbash -n \"\$HOME/setup-celular.sh\"")
            ActionFeedbackBanner("O último comando não deve imprimir erros. Se ls disser que o arquivo não existe, confira no Android a pasta Downloads/Linux e o nome exato setup-celular.sh.", ActionFeedbackTone.INFO)
            GuideNavButton("Abrir o Kit do Runner", NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP, onNavigate)
        }
        IdeSectionCard(title = "2. Criar e sincronizar um único token", subtitle = "Este é o Bearer Token do Runner, não o token/PAT do GitHub.", icon = Icons.Filled.Terminal) {
            GuideStep(1, "Na aba Debian em que vai iniciar o Runner, gere o token e copie a linha exibida. Não feche essa aba antes de salvá-lo.")
            CopyableCodeBlock("TOKEN=\"\$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')\"\necho \"\$TOKEN\"")
            GuideStep(2, "No NIMATIQ → Debian / AVF, informe http://127.0.0.1:8080, cole o token no campo Bearer Token do Runner e toque Salvar conexão. Volte à mesma aba Debian e grave o mesmo valor sem mostrá-lo outra vez:")
            CopyableCodeBlock("mkdir -p \"\$HOME/.config/nimatiq-runner\"\nprintf '%s' \"\$TOKEN\" > \"\$HOME/.config/nimatiq-runner/token\"\nchmod 600 \"\$HOME/.config/nimatiq-runner/token\"\nunset TOKEN\necho 'Token salvo no Linux.'\nprintf 'Bytes: '; wc -c < \"\$HOME/.config/nimatiq-runner/token\"")
            Text("O tamanho esperado é 64 bytes. Não use cat do arquivo sozinho: isso revelaria o token.", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
        }
        IdeSectionCard(title = "3. Instalar e iniciar pela primeira vez", subtitle = "O setup termina deixando o Runner ativo nesta aba.", icon = Icons.Filled.Terminal) {
            CopyableCodeBlock("bash \"\$HOME/setup-celular.sh\"")
            ActionFeedbackBanner("Aguarde ‘Nimatiq Runner listening on 8080’ e mantenha essa aba aberta. Não execute start-runner.sh logo depois: o instalador já iniciou o servidor.", ActionFeedbackTone.INFO)
        }
    }
}

@Composable
private fun ConnectAndBuildDetails(onNavigate: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IdeSectionCard(title = "1. Testar a API no próprio Debian", subtitle = "Mantenha aberta a aba do Runner e abra uma segunda aba do Terminal Linux.", icon = Icons.Filled.Terminal) {
            CopyableCodeBlock("TOKEN=\"\$(cat \"\$HOME/.config/nimatiq-runner/token\")\"")
            CopyableCodeBlock("curl -sS --connect-timeout 5 -o /dev/null -w 'HTTP %{http_code}\\n' -H \"Authorization: Bearer \$TOKEN\" http://127.0.0.1:8080/api/v1/env")
            CopyableCodeBlock("unset TOKEN")
            ActionFeedbackBanner("O resultado esperado é HTTP 200. Se aparecer HTTP 401, os tokens não correspondem; HTTP 503 significa que o servidor está sem token carregado; HTTP 000/erro de conexão indica processo parado ou endereço inacessível.", ActionFeedbackTone.INFO)
        }
        IdeSectionCard(title = "2. Testar no NIMATIQ", subtitle = "Só depois do HTTP 200 local.", icon = Icons.Filled.Computer) {
            GuideStep(1, "No NIMATIQ, abra Debian / AVF e toque Testar conexão. Se ainda não salvou a conexão, use a URL http://127.0.0.1:8080 e o mesmo Bearer Token.")
            GuideStep(2, "Se o curl no Debian retorna HTTP 200 mas o teste do app falha, confirme URL e token salvos. O Android também precisa alcançar a porta 8080 da VM; verifique a conectividade/encaminhamento disponibilizado pelo ambiente AVF.")
            GuideNavButton("Abrir Debian / AVF", NimatiqRoutes.ROUTE_LINUX_RUNNER, onNavigate)
        }
        IdeSectionCard(title = "3. Compilar um projeto", subtitle = "O Shell Android simples não executa builds Gradle.", icon = Icons.Filled.CheckCircle) {
            GuideStep(1, "Abra Projetos e selecione, importe ou crie o projeto. Confira o compileSdk indicado e instale a plataforma correspondente. Se o projeto declarar ndkVersion/externalNativeBuild, instale no SDK Manager exatamente a revisão de NDK declarada.")
            GuideStep(2, "Use Build Assistido ou Build manual no modo Debian / AVF. Para uma versão Release assinada, configure previamente a KeyStore correta; não compartilhe o arquivo nem suas senhas.")
            GuideStep(3, "Abra Histórico de Builds e confira o estado e o log completo. Só considere a compilação concluída quando o histórico indicar sucesso; depois use Exportar APK/AAB no registro correspondente.")
            GuideNavButton("Abrir Projetos", NimatiqRoutes.ROUTE_PROJECTS, onNavigate)
            GuideNavButton("Abrir Histórico de Builds", NimatiqRoutes.ROUTE_BUILD_HISTORY, onNavigate)
        }
    }
}

@Composable
private fun DailyUseAndRecoveryDetails(onNavigate: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        IdeSectionCard(title = "Uso diário", subtitle = "Não reinstale o Runner nem gere novo token em cada sessão.", icon = Icons.Filled.CheckCircle) {
            GuideStep(1, "Abra o app Terminal e aguarde o prompt Debian.")
            GuideStep(2, "Inicie o Runner já instalado e mantenha esta aba aberta:")
            CopyableCodeBlock("\$HOME/nimatiq-runner/start-runner.sh")
            GuideStep(3, "Espere ‘Nimatiq Runner listening on 8080’, depois abra NIMATIQ → Debian / AVF → Testar conexão. O processo pode parar quando a VM fecha; os arquivos continuam no Debian.")
            GuideStep(4, "Se você fechou o Terminal sem Ctrl+C, não precisa reinstalar: reabra o Terminal e execute start-runner.sh novamente. Ctrl+C apenas encerra o processo ativo.")
        }
        IdeSectionCard(title = "Diagnóstico sem revelar segredos", subtitle = "O Debian instala iproute2 para disponibilizar o comando ss.", icon = Icons.Filled.Terminal) {
            CopyableCodeBlock("if [ -x \"\$HOME/nimatiq-runner/start-runner.sh\" ]; then echo 'Runner instalado'; else echo 'Runner ausente'; fi\nif [ -s \"\$HOME/.config/nimatiq-runner/token\" ]; then printf 'Token presente; bytes: '; wc -c < \"\$HOME/.config/nimatiq-runner/token\"; else echo 'Token ausente'; fi\nss -lntp | grep ':8080' || echo 'Porta 8080 sem processo escutando'")
            GuideStep(1, "Runner instalado + token de 64 bytes + porta fechada: inicie start-runner.sh. Não rode setup-celular.sh novamente.")
            GuideStep(2, "Runner ausente: copie de novo o setup-celular.sh pelo Kit do Runner, valide com bash -n e execute-o somente depois de confirmar o token salvo no NIMATIQ e no Linux.")
            GuideStep(3, "HTTP 401: tokens diferentes. HTTP 503: o processo não carregou um token válido. HTTP 000 ou conexão recusada: Runner parado, URL errada ou porta inacessível. Não publique tokens nem logs que os revelem.")
        }
        IdeSectionCard(title = "Recuperar dpkg/apt", subtitle = "Use quando a instalação de pacotes for interrompida ou reportar dependências quebradas.", icon = Icons.Filled.Terminal) {
            GuideStep(1, "Reabra o Terminal, confira se outro apt/dpkg ainda está ativo e execute a configuração pendente:")
            CopyableCodeBlock("pgrep -af 'apt|dpkg' || true\nif command -v sudo >/dev/null 2>&1; then sudo dpkg --configure -a; else dpkg --configure -a; fi")
            GuideStep(2, "Se apt ainda reportar dependências quebradas, rode apt-get update e simule apt-get -s --fix-broken install. Leia a lista antes de executar a correção real. Não apague arquivos de lock manualmente.")
        }
        IdeSectionCard(title = "Rotacionar token somente se necessário") {
            GuideStep(1, "Pare o Runner com Ctrl+C. Gere outro token em uma aba Debian e copie-o apenas para o campo Bearer Token do NIMATIQ e para o arquivo Linux.")
            CopyableCodeBlock("TOKEN=\"\$(od -An -N32 -tx1 /dev/urandom | tr -d '[:space:]')\"\necho \"\$TOKEN\"")
            CopyableCodeBlock("mkdir -p \"\$HOME/.config/nimatiq-runner\"\nprintf '%s' \"\$TOKEN\" > \"\$HOME/.config/nimatiq-runner/token\"\nchmod 600 \"\$HOME/.config/nimatiq-runner/token\"\nunset TOKEN\n\$HOME/nimatiq-runner/start-runner.sh")
            Text("Após sincronizar os dois lados, teste HTTP 200 antes de compilar. Se o app já guardou o valor novo, não é necessário mostrá-lo novamente.", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
            GuideNavButton("Debian / AVF", NimatiqRoutes.ROUTE_LINUX_RUNNER, onNavigate)
        }
        IdeSectionCard(title = "Outros ambientes", subtitle = "São alternativas independentes; não misture seus comandos com os do Debian.") {
            Text("Termux instala dependências próprias. GitHub Actions compila remotamente e requer workflow e, para Release, Secrets configurados no repositório. Shell Android é apenas para comandos simples de inspeção.", style = MaterialTheme.typography.bodyMedium)
            GuideNavButton("Termux", NimatiqRoutes.ROUTE_TERMUX, onNavigate)
            GuideNavButton("GitHub", NimatiqRoutes.ROUTE_GITHUB, onNavigate)
        }
    }
}

@Composable
private fun GuideStepCard(number: Int, title: String, onClick: () -> Unit) {
    NimatiqCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
            ) {
                Text(
                    "$number",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Etapa $number de ${guideSteps.size} • toque para abrir", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CopyableCodeBlock(text: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(text) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MonospaceCodeBox(text = text)
        NimatiqSecondaryButton(
            text = if (copied) "Copiado" else if (text.contains('\n')) "Copiar este bloco" else "Copiar comando",
            onClick = {
                clipboard.setText(AnnotatedString(text))
                copied = true
            },
            icon = Icons.Filled.ContentCopy,
            modifier = Modifier.fillMaxWidth().testTag("tutorial_copy_${text.hashCode()}")
        )
    }
}

@Composable
private fun GuideStep(number: Int, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
        ) {
            Text(
                "$number",
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                color = ElectricCyan,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
        Text(text, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GuideNavButton(label: String, route: String, onNavigate: (String) -> Unit) {
    NimatiqNavigationRow(
        title = label,
        onClick = { onNavigate(route) },
        modifier = Modifier.testTag("tutorial_nav_$route")
    )
}
