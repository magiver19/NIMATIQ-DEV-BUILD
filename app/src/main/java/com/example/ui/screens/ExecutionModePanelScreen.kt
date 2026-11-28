package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.data.local.EnvironmentSettings
import com.example.data.local.ExecutionMode
import com.example.engine.BackendRunnerTemplates
import com.example.engine.TermuxProjectWorkspace
import com.example.domain.model.EnvironmentSnapshot
import com.example.ui.components.ActionFeedbackBanner
import com.example.ui.components.ActionFeedbackTone
import com.example.ui.components.NimatiqCard
import com.example.ui.components.NimatiqCardSectionLabel
import com.example.ui.components.NimatiqNavigationRow
import com.example.ui.components.NimatiqPageHeader
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ExecutionModePanelScreen(
    mode: ExecutionMode,
    settings: EnvironmentSettings,
    environment: EnvironmentSnapshot,
    runnerStatusMessage: String,
    runnerConnected: Boolean,
    isProbing: Boolean,
    onSetMode: (ExecutionMode) -> Unit,
    onUpdateSettings: ((EnvironmentSettings) -> EnvironmentSettings) -> Unit,
    onSaveRunnerToken: (String) -> Unit,
    onSaveTermuxFolder: (Uri, String) -> Unit,
    onTestConnection: () -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(mode) { onSetMode(mode) }
    val context = LocalContext.current
    var runnerUrl by remember(settings.runnerBaseUrl) {
        mutableStateOf(settings.runnerBaseUrl.ifBlank { "http://127.0.0.1:8080" })
    }
    var runnerTokenInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("") }
    var folderError by remember { mutableStateOf("") }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                onSaveTermuxFolder(uri, TermuxProjectWorkspace(context).linuxPathForTree(uri))
                folderError = ""
            }.onFailure { folderError = it.message ?: "Não foi possível acessar a pasta selecionada." }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        NimatiqPageHeader(
            title = when (mode) {
                ExecutionMode.REMOTE_LINUX_RUNNER -> "Debian / AVF"
                ExecutionMode.TERMUX -> "Termux"
                ExecutionMode.LOCAL_ANDROID_SHELL -> "Shell Android"
            },
            subtitle = when (mode) {
                ExecutionMode.REMOTE_LINUX_RUNNER -> "Ambiente de build para Android"
                ExecutionMode.TERMUX -> "Configure o Termux para preparar o ambiente de build do NIMATIQ."
                ExecutionMode.LOCAL_ANDROID_SHELL -> "Comandos de diagnóstico no ambiente restrito do app."
            },
            eyebrow = "NIMATIQ"
        )

        when (mode) {
            ExecutionMode.LOCAL_ANDROID_SHELL -> {
                NimatiqCard {
                    Text("Shell Android", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    StatusBadge("SOMENTE DIAGNÓSTICO", ElectricCyan)
                    Spacer(Modifier.height(8.dp))
                    ActionFeedbackBanner(
                        "Use os painéis Debian/AVF ou Termux para build local e GitHub Actions para build remoto.",
                        ActionFeedbackTone.INFO
                    )
                }
                NimatiqCard {
                    Text("Detalhes e limites do Shell Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Escopo de execução e restrições deste ambiente.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Este shell executa comandos no processo/UID do NIMATIQ, normalmente via /system/bin/sh, e acessa principalmente o workspace privado do app. Ele não é o Linux Debian/AVF nem o Termux; permissões Android e SELinux restringem o acesso. Builds Gradle são bloqueados neste modo.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            ExecutionMode.TERMUX -> {
                NimatiqCard {
                    Text("13 · Termux", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Build Android local · dependências não verificadas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    StatusBadge("DEPENDÊNCIAS NÃO VERIFICADAS", AmberWarning)
                    Spacer(Modifier.height(8.dp))
                    NimatiqCardSectionLabel("Workspace")
                    Text(
                        if (settings.termuxSharedRootPath.isBlank()) "Pasta compartilhada: não configurada" else "Pasta compartilhada: ${settings.termuxSharedRootPath}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    NimatiqSecondaryButton(
                        text = if (settings.termuxSharedRootPath.isBlank()) "Escolher pasta" else "Alterar pasta",
                        onClick = { folderPicker.launch(null) },
                        icon = Icons.Filled.FolderOpen,
                        modifier = Modifier.fillMaxWidth().testTag("termux_panel_choose_folder")
                    )
                    if (folderError.isNotBlank()) {
                        ActionFeedbackBanner(folderError, ActionFeedbackTone.ERROR)
                    }
                    Spacer(Modifier.height(8.dp))
                    NimatiqCardSectionLabel("Requisitos e compatibilidade")
                    Text(
                        "Requisitos: Termux instalado e aberto ao menos uma vez, RUN_COMMAND autorizado para o NIMATIQ, allow-external-apps=true e toolchain ARM64 compatível com o projeto.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    ActionFeedbackBanner(
                        "Termux é separado do Shell Android. Se AAPT2/SDK ARM64 for incompatível, use Debian/AVF ou Actions.",
                        ActionFeedbackTone.INFO
                    )
                }
            }
            ExecutionMode.REMOTE_LINUX_RUNNER -> {
                NimatiqCard {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("12 · Debian / AVF", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        StatusBadge(
                            if (runnerConnected) "ONLINE" else "OFFLINE",
                            if (runnerConnected) EmeraldAccent else AmberWarning
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Ambiente de build Android · estado real do Runner", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    EnvironmentProbeRow("JDK", environment.runnerJdkVersion, runnerConnected)
                    EnvironmentProbeRow("Android SDK", environment.runnerAndroidSdk, runnerConnected)
                    EnvironmentProbeRow("Gradle", environment.runnerGradleVersion, runnerConnected)
                    EnvironmentProbeRow("Runner", if (runnerConnected) "Conectado" else "Offline", runnerConnected)
                    val hasProbeData = runnerConnected ||
                        environment.runnerJdkVersion.isNotBlank() ||
                        environment.runnerAndroidSdk.isNotBlank() ||
                        environment.runnerGradleVersion.isNotBlank() ||
                        environment.runnerStatusMessage != "Runner remoto não configurado"
                    Text(
                        text = if (isProbing) "Última verificação: verificando agora…" else if (hasProbeData) {
                            "Última verificação: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(environment.lastCheckedAt))}"
                        } else "Última verificação: sem registro",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    NimatiqCardSectionLabel("Conexão do Runner")
                    OutlinedTextField(
                        value = runnerUrl,
                        onValueChange = { runnerUrl = it },
                        label = { Text("URL do Runner") },
                        placeholder = { Text("http://127.0.0.1:8080") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("linux_panel_runner_url")
                    )
                    OutlinedTextField(
                        value = runnerTokenInput,
                        onValueChange = { runnerTokenInput = it },
                        label = { Text(if (settings.hasRunnerToken) "Token salvo • preencha para substituir" else "Bearer Token do Runner") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("linux_panel_runner_token")
                    )
                    Text(
                        "Cole no NIMATIQ o mesmo token salvo em ~/.config/nimatiq-runner/token no Debian. O app não revela o token já salvo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NimatiqPrimaryButton(
                        text = "Salvar conexão",
                        onClick = {
                            onUpdateSettings { it.copy(runnerBaseUrl = runnerUrl.trim(), executionMode = ExecutionMode.REMOTE_LINUX_RUNNER) }
                            if (runnerTokenInput.isNotBlank()) onSaveRunnerToken(runnerTokenInput.trim())
                            runnerTokenInput = ""
                            statusMessage = "Configuração salva. Inicie o Runner no Debian e teste a conexão."
                        },
                        enabled = runnerUrl.startsWith("http://") || runnerUrl.startsWith("https://"),
                        modifier = Modifier.fillMaxWidth().testTag("linux_panel_save_runner")
                    )
                    val canTest = settings.hasRunnerToken && runnerTokenInput.isBlank() && runnerUrl.trim() == settings.runnerBaseUrl
                    NimatiqSecondaryButton(
                        text = if (isProbing) "Testando conexão…" else "Testar conexão",
                        onClick = {
                            statusMessage = "Testando a conexão com o Runner…"
                            onTestConnection()
                        },
                        enabled = !isProbing && canTest,
                        modifier = Modifier.fillMaxWidth().testTag("linux_panel_test_runner")
                    )
                    if (isProbing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (statusMessage.isNotBlank()) ActionFeedbackBanner(statusMessage, ActionFeedbackTone.INFO)
                    if (settings.hasRunnerToken && runnerTokenInput.isBlank()) {
                        ActionFeedbackBanner(
                            if (runnerConnected) runnerStatusMessage else "Runner desconectado. Inicie-o no Debian e verifique URL e encaminhamento da porta 8080.",
                            if (runnerConnected) ActionFeedbackTone.SUCCESS else ActionFeedbackTone.INFO
                        )
                    }
                }
                NimatiqCard {
                    Text("Como funciona o Runner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Comunicação com o Debian e a janela do Terminal.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "O NIMATIQ envia arquivos e comandos ao Runner HTTP autenticado. Ele não controla nem digita na janela do Terminal Linux; o Debian e o Runner precisam estar iniciados e acessíveis pelo Android.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (mode == ExecutionMode.REMOTE_LINUX_RUNNER) {
            NimatiqCard {
                Text("Instalar ou recuperar o Runner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Kit de arquivos e comandos em uma tela própria, separado da configuração e da build.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                NimatiqNavigationRow(
                    title = "Abrir Kit do Runner",
                    subtitle = "Instalação e recuperação no Debian / AVF",
                    icon = Icons.Outlined.Security,
                    onClick = { onNavigate(NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) },
                    modifier = Modifier.testTag("linux_open_runner_setup")
                )
            }
        }

        if (mode != ExecutionMode.LOCAL_ANDROID_SHELL) {
            NimatiqCard {
                Text("Compilar projeto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Ações de build separadas das configurações do ambiente.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                NimatiqNavigationRow(
                    title = "Build Assistido",
                    subtitle = "Iniciar o fluxo de build assistido",
                    icon = Icons.Filled.Code,
                    onClick = { onNavigate(NimatiqRoutes.ROUTE_ASSISTED_BUILD) },
                    modifier = Modifier.testTag("mode_panel_open_assisted_build")
                )
                NimatiqNavigationRow(
                    title = "Build manual",
                    subtitle = "Abrir ferramentas de build manual",
                    icon = Icons.Filled.Build,
                    onClick = { onNavigate(NimatiqRoutes.ROUTE_GRADLE_MANAGER) },
                    modifier = Modifier.testTag("mode_panel_open_build")
                )
            }
        }

        NimatiqCard {
            Text(
                if (mode == ExecutionMode.LOCAL_ANDROID_SHELL) "Comandos e logs" else "Terminal deste ambiente",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (mode == ExecutionMode.LOCAL_ANDROID_SHELL) "Shell de inspeção; builds Gradle não são executados aqui." else "Terminal separado do painel de configuração e das ações de build.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NimatiqNavigationRow(
                title = "Abrir Terminal",
                subtitle = "Comandos e saída do ambiente selecionado",
                icon = Icons.Filled.Terminal,
                onClick = { onNavigate(NimatiqRoutes.ROUTE_TERMINAL) },
                modifier = Modifier.testTag("mode_panel_open_terminal")
            )
            NimatiqNavigationRow(
                title = "Histórico de builds",
                subtitle = "Consultar execuções anteriores",
                icon = Icons.Filled.History,
                onClick = { onNavigate(NimatiqRoutes.ROUTE_BUILD_HISTORY) }
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinuxRunnerSetupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFile by remember { mutableStateOf("setup-celular.sh") }
    val clipboard = LocalClipboardManager.current
    val code = when (selectedFile) {
        "server.js" -> BackendRunnerTemplates.serverJs
        "package.json" -> BackendRunnerTemplates.packageJson
        "Dockerfile" -> BackendRunnerTemplates.dockerfile
        else -> BackendRunnerTemplates.setupPhoneLinuxScript
    }
    val label = when (selectedFile) {
        "setup-celular.sh" -> "Instalador (primeira instalação/recovery)"
        "server.js" -> "Servidor Node"
        "package.json" -> "Dependências Node"
        else -> "Dockerfile"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        NimatiqPageHeader(
            title = "Kit de instalação do Runner Linux",
            subtitle = "Arquivos do Runner separados da configuração de conexão e da build.",
            eyebrow = "DEBIAN / AVF"
        )
        NimatiqCard {
            Text("Kit do Runner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "A conexão e a build permanecem no painel Debian / AVF.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NimatiqSecondaryButton(
                text = "Voltar para Debian / AVF",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            )
        }
        NimatiqCard {
            Text("Orientações de instalação", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("Leia antes da primeira instalação ou recuperação.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            ActionFeedbackBanner(
                "Primeira instalação: copie setup-celular.sh para um editor de texto e salve em Downloads/Linux. Não cole o script grande no prompt Linux. Em uso diário, não reinstale; inicie ~/nimatiq-runner/start-runner.sh no Debian.",
                ActionFeedbackTone.INFO
            )
        }
        NimatiqCard {
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Escolha um arquivo. O bloco pode ser rolado; use Copiar para transferi-lo inteiro.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 2
            ) {
                listOf("setup-celular.sh", "server.js", "package.json", "Dockerfile").forEach { file ->
                    FilterChip(
                        selected = selectedFile == file,
                        onClick = { selectedFile = file },
                        label = { Text(file) }
                    )
                }
            }
            RunnerCodePane(code)
            NimatiqSecondaryButton(
                text = "Copiar $selectedFile",
                onClick = { clipboard.setText(AnnotatedString(code)) },
                icon = Icons.Filled.ContentCopy,
                modifier = Modifier.fillMaxWidth().testTag("runner_setup_copy_file")
            )
        }
        if (selectedFile == "setup-celular.sh") {
            NimatiqCard {
                Text("Depois de copiar o setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Passos para executar o arquivo no Debian.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(
                    "1. Abra um editor simples no Android.\n2. Cole e salve em Downloads/Linux/setup-celular.sh como texto puro UTF-8.\n3. No Debian, confirme o arquivo em /mnt/shared/Linux e copie-o para sua pasta pessoal.\n4. Salve o mesmo token no NIMATIQ e no Debian antes de executar o instalador copiado.\n5. Na primeira instalação, o setup inicia o Runner; depois use ~/nimatiq-runner/start-runner.sh.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun EnvironmentProbeRow(label: String, reportedValue: String, runnerConnected: Boolean) {
    val knownValue = runnerConnected && reportedValue.isNotBlank()
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = if (runnerConnected) reportedValue.ifBlank { "Não informado" } else "Offline",
            style = MaterialTheme.typography.labelMedium,
            color = if (knownValue) EmeraldAccent else AmberWarning,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun RunnerCodePane(code: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 110.dp, max = 360.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        SelectionContainer {
            Text(
                text = code,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}
