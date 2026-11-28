package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EnvironmentSettings
import com.example.data.local.ExecutionMode
import com.example.data.local.KeystoreProfileEntity
import com.example.data.local.ProjectEntity
import com.example.domain.model.EnvironmentSnapshot
import com.example.domain.model.ProjectAnalysis
import com.example.ui.components.ActionFeedbackBanner
import com.example.ui.components.ActionFeedbackTone
import com.example.ui.components.IdeSectionCard
import com.example.ui.components.MonospaceCodeBox
import com.example.ui.components.NimatiqCardSectionLabel
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.rememberButtonPressFeedback
import com.example.ui.state.NimatiqRoutes
import com.example.ui.state.ProjectsAndBuildUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SdkManagerScreen(
    environment: EnvironmentSnapshot,
    settings: EnvironmentSettings,
    isProbing: Boolean,
    onRefreshProbe: () -> Unit,
    onSaveEnvVars: (javaHome: String, androidHome: String, sdkRoot: String, ndkHome: String, pathAppend: String) -> Unit,
    onInstallSdkViaRunner: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var javaHome by remember(settings.javaHome) { mutableStateOf(settings.javaHome) }
    var androidHome by remember(settings.androidHome) { mutableStateOf(settings.androidHome) }
    var sdkRoot by remember(settings.androidSdkRoot) { mutableStateOf(settings.androidSdkRoot) }
    var ndkHome by remember(settings.androidNdkHome) { mutableStateOf(settings.androidNdkHome) }
    var customPath by remember(settings.customPathAppend) { mutableStateOf(settings.customPathAppend) }
    var packageSearch by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf("home") }

    val sdkManagerTool = environment.tools.firstOrNull { it.name.equals("sdkmanager", ignoreCase = true) }
    val sdkPath = settings.androidSdkRoot.ifBlank {
        settings.androidHome.ifBlank { if (environment.runnerConnected) environment.runnerAndroidSdk else "" }
    }
    val sdkStatus = when {
        sdkManagerTool?.availableLocally == true -> "SDK MANAGER LOCAL"
        sdkManagerTool?.availableOnRunner == true -> "SDK MANAGER NO RUNNER"
        sdkManagerTool != null -> "SDK MANAGER AUSENTE"
        environment.runnerConnected -> "RUNNER CONECTADO • SDK NÃO CONFIRMADO"
        else -> "AMBIENTE NÃO VERIFICADO"
    }
    val sdkStatusColor = when {
        sdkManagerTool?.availableLocally == true || sdkManagerTool?.availableOnRunner == true -> EmeraldAccent
        environment.runnerConnected -> ElectricCyan
        else -> AmberWarning
    }
    val reportedPackages = buildList {
        if (environment.runnerConnected && environment.runnerBuildTools.isNotBlank()) add("build-tools;${environment.runnerBuildTools}" to "Build Tools")
        if (environment.runnerConnected && environment.runnerNdkVersion.isNotBlank()) add("ndk;${environment.runnerNdkVersion}" to "NDK")
    }.filter { (id, label) ->
        packageSearch.isBlank() || id.contains(packageSearch, ignoreCase = true) || label.contains(packageSearch, ignoreCase = true)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page != "home") {
                    IconButton(onClick = { page = "home" }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (page == "home") "Android SDK" else when (page) {
                        "packages" -> "Pacotes SDK"
                        "settings" -> "Configuração de ambiente"
                        else -> "Verificação do ambiente"
                    }, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (page == "home") "Estado e componentes reportados pelo ambiente atual" else "Dados reais do SDK e ações disponíveis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            when (page) {
                "packages" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IdeSectionCard(title = "Buscar e instalar pacotes", icon = Icons.Outlined.Terminal,
                            subtitle = "Informe o identificador sdkmanager que deseja instalar") {
                            OutlinedTextField(
                                value = packageSearch,
                                onValueChange = { packageSearch = it },
                                label = { Text("Identificador do pacote sdkmanager") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("sdk_package_search")
                            )
                            Spacer(Modifier.height(8.dp))
                            if (packageSearch.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onInstallSdkViaRunner("sdkmanager \"${packageSearch.trim().replace("\"", "\\\"")}\"") },
                                    modifier = Modifier.fillMaxWidth().testTag("sdk_install_searched_package")
                                ) { Text("Instalar ${packageSearch.trim()}") }
                            }
                            Divider(Modifier.padding(vertical = 10.dp))
                            NimatiqCardSectionLabel("Componentes informados pelo ambiente")
                            if (reportedPackages.isEmpty()) {
                                Text(
                                    if (environment.runnerConnected) "O probe não informou Build Tools nem NDK instalados. A busca não consulta catálogo remoto; use o identificador do pacote acima para solicitar a instalação."
                                    else "Nenhuma versão de componente foi reportada pelo ambiente atual. Conecte/verifique o ambiente para obter dados atuais.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                reportedPackages.forEach { (packageId, label) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(label, style = MaterialTheme.typography.labelLarge)
                                            Text(packageId, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        OutlinedButton(onClick = { onInstallSdkViaRunner("sdkmanager \"$packageId\"") }) {
                                            Text("Instalar")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                "settings" -> {
                    IdeSectionCard(
                        title = "Variáveis de ambiente",
                        subtitle = "Valores configurados para as sessões de Terminal e Gradle",
                        trailing = {
                            NimatiqPrimaryButton(
                                text = "Salvar",
                                onClick = { onSaveEnvVars(javaHome, androidHome, sdkRoot, ndkHome, customPath) },
                                modifier = Modifier.testTag("sdk_save_env_button"),
                                icon = Icons.Filled.Save
                            )
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(javaHome, { javaHome = it }, label = { Text("JAVA_HOME") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(androidHome, { androidHome = it }, label = { Text("ANDROID_HOME") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(sdkRoot, { sdkRoot = it }, label = { Text("ANDROID_SDK_ROOT") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(ndkHome, { ndkHome = it }, label = { Text("ANDROID_NDK_HOME") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(customPath, { customPath = it }, label = { Text("PATH adicional") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                "check" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IdeSectionCard(title = "Status do ambiente", icon = Icons.Outlined.Architecture) {
                            StatusBadge(sdkStatus, sdkStatusColor)
                            Spacer(Modifier.height(8.dp))
                            Text(environment.runnerStatusMessage, style = MaterialTheme.typography.bodySmall)
                            Text("Sistema: ${environment.osName.ifBlank { "Não informado" }} • ${environment.osArch.ifBlank { "Não informado" }}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Última verificação: ${if (environment.lastCheckedAt > 0L) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(environment.lastCheckedAt)) else "Nunca"}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = onRefreshProbe, enabled = !isProbing, modifier = Modifier.fillMaxWidth().testTag("sdk_check_environment_button")) {
                            if (isProbing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isProbing) "Verificando..." else "Verificar ambiente")
                        }
                    }
                }
                else -> {
                    val clipboard = LocalClipboardManager.current
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IdeSectionCard(
                            title = "SDK detectado",
                            subtitle = environment.runnerStatusMessage,
                            icon = Icons.Outlined.Architecture,
                            trailing = { StatusBadge(sdkStatus, sdkStatusColor) }
                        ) {
                            Text("Caminho", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    sdkPath.ifBlank { "Caminho não informado" },
                                    modifier = Modifier.weight(1f),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(onClick = { if (sdkPath.isNotBlank()) clipboard.setText(AnnotatedString(sdkPath)) }, enabled = sdkPath.isNotBlank()) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar caminho")
                                }
                            }
                            if (sdkManagerTool?.availableLocally == true && sdkManagerTool.localPath.isNotBlank()) {
                                Text("sdkmanager local: ${sdkManagerTool.localPath}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                            } else if (sdkManagerTool?.availableOnRunner == true && sdkManagerTool.runnerVersion.isNotBlank()) {
                                Text("sdkmanager runner: ${sdkManagerTool.runnerVersion}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                            }
                        }
                        IdeSectionCard(title = "Componentes principais", subtitle = "Somente versões retornadas pela verificação") {
                            ComponentLine("Plataforma", "Não informada pelo probe atual")
                            Divider(Modifier.padding(vertical = 6.dp))
                            ComponentLine("Build Tools", environment.runnerBuildTools.takeIf { environment.runnerConnected && it.isNotBlank() } ?: "Não informadas pelo probe atual")
                            Divider(Modifier.padding(vertical = 6.dp))
                            ComponentLine("NDK", environment.runnerNdkVersion.takeIf { environment.runnerConnected && it.isNotBlank() } ?: "Não informado pelo probe atual")
                        }
                        IdeSectionCard(
                            title = "Pacotes SDK",
                            subtitle = "Buscar e solicitar instalação por sdkmanager",
                            icon = Icons.Outlined.Terminal,
                            modifier = Modifier.clickable { page = "packages" }
                        ) { Text("Abrir busca e lista de componentes reportados", style = MaterialTheme.typography.bodySmall) }
                        IdeSectionCard(
                            title = "Configuração de ambiente",
                            subtitle = "JAVA_HOME, ANDROID_HOME, SDK_ROOT, NDK e PATH",
                            modifier = Modifier.clickable { page = "settings" }
                        ) { Text("Abrir configurações", style = MaterialTheme.typography.bodySmall) }
                        Button(onClick = onRefreshProbe, enabled = !isProbing, modifier = Modifier.fillMaxWidth().testTag("sdk_check_environment_button")) {
                            if (isProbing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isProbing) "Verificando..." else "Verificar ambiente")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ComponentLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun GradleManagerScreen(
    projects: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    analysis: ProjectAnalysis?,
    buildState: ProjectsAndBuildUiState,
    keystores: List<KeystoreProfileEntity>,
    executionMode: ExecutionMode,
    runnerConnected: Boolean,
    onSelectProject: (ProjectEntity) -> Unit,
    onExecuteManualBuild: (command: String, variant: String, buildType: String, flavor: String, keystore: KeystoreProfileEntity?) -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTask by rememberSaveable(activeProject?.id) { mutableStateOf("assembleDebug") }
    var buildType by rememberSaveable(activeProject?.id) { mutableStateOf("debug") }
    var selectedFlavor by rememberSaveable(activeProject?.id) { mutableStateOf("") }
    var selectedModule by rememberSaveable(activeProject?.id) { mutableStateOf("") }
    var extraFlags by rememberSaveable(activeProject?.id) { mutableStateOf("--stacktrace") }
    var customCommand by rememberSaveable(activeProject?.id) { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf("home") }
    var selectedKeystore by remember(activeProject?.boundKeystoreId, keystores) {
        mutableStateOf(keystores.find { it.id == activeProject?.boundKeystoreId })
    }

    val taskWithFlavor = if (selectedFlavor.isNotBlank() && selectedTask.startsWith("assemble")) {
        "assemble${selectedFlavor.replaceFirstChar { it.uppercase() }}${buildType.replaceFirstChar { it.uppercase() }}"
    } else selectedTask
    val moduleTask = if (selectedModule.isBlank()) taskWithFlavor else ":${selectedModule.trim(':')}:$taskWithFlavor"
    val composedCommand = if (customCommand.isNotBlank()) customCommand.trim() else "./gradlew $moduleTask ${extraFlags.trim()}".trim()
    val clipboard = LocalClipboardManager.current
    val environmentLabel = when (executionMode) {
        ExecutionMode.REMOTE_LINUX_RUNNER -> if (runnerConnected) "RUNNER LINUX CONECTADO" else "RUNNER LINUX DESCONECTADO"
        ExecutionMode.TERMUX -> "TERMUX SELECIONADO"
        ExecutionMode.LOCAL_ANDROID_SHELL -> "SHELL ANDROID LOCAL"
    }
    val environmentColor = when {
        executionMode == ExecutionMode.REMOTE_LINUX_RUNNER && runnerConnected -> EmeraldAccent
        executionMode == ExecutionMode.REMOTE_LINUX_RUNNER -> CrimsonError
        executionMode == ExecutionMode.TERMUX -> ElectricCyan
        else -> AmberWarning
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (page != "home") IconButton(onClick = { page = "home" }) { Icon(Icons.Filled.ArrowBack, contentDescription = "Voltar") }
                Column(Modifier.weight(1f)) {
                    Text("Build Manual", style = MaterialTheme.typography.headlineSmall)
                    Text(activeProject?.let { "${it.name} • ${it.path}" } ?: "Selecione um projeto para configurar e executar o build",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(environmentLabel, environmentColor)
            }
        }

        item {
            when (page) {
                "projects" -> {
                    IdeSectionCard(title = "Selecionar projeto", subtitle = "A seleção atual permanece ativa ao voltar") {
                        if (projects.isEmpty()) Text("Nenhum projeto disponível.", style = MaterialTheme.typography.bodySmall)
                        projects.forEach { project ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onSelectProject(project); page = "home" }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(project.name, style = MaterialTheme.typography.titleSmall)
                                    Text(project.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (activeProject?.id == project.id) StatusBadge("ATIVO", EmeraldAccent)
                            }
                            Divider()
                        }
                    }
                }
                "settings" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IdeSectionCard(title = "Módulo • Tarefa • Variante", subtitle = "Configurações agrupadas e preservadas nesta tela") {
                            NimatiqCardSectionLabel("Módulo")
                            val modules = listOf("Projeto raiz") + analysis?.detectedModules.orEmpty()
                            modules.forEachIndexed { index, module ->
                                val moduleValue = if (index == 0) "" else module
                                FilterChip(selected = selectedModule == moduleValue, onClick = { selectedModule = moduleValue; customCommand = "" },
                                    label = { Text(if (index == 0) "Projeto raiz" else module) })
                            }
                            Divider(Modifier.padding(vertical = 10.dp))
                            NimatiqCardSectionLabel("Tarefa")
                            listOf("assembleDebug", "assembleRelease", "bundleRelease", "clean", "build", "tasks", "dependencies").forEach { task ->
                                FilterChip(
                                    selected = selectedTask == task && customCommand.isBlank(),
                                    onClick = {
                                        selectedTask = task
                                        customCommand = ""
                                        buildType = if (task.contains("Release", ignoreCase = true)) "release" else "debug"
                                    },
                                    label = { Text(task, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                                )
                            }
                            Divider(Modifier.padding(vertical = 10.dp))
                            NimatiqCardSectionLabel("Variante")
                            listOf("debug", "release").forEach { variant ->
                                FilterChip(selected = buildType == variant, onClick = { buildType = variant; customCommand = "" }, label = { Text(variant) })
                            }
                            if (analysis?.productFlavors?.isNotEmpty() == true) {
                                Spacer(Modifier.height(8.dp))
                                NimatiqCardSectionLabel("Flavor detectado")
                                (listOf("Padrão") + analysis.productFlavors).forEachIndexed { index, flavor ->
                                    val flavorValue = if (index == 0) "" else flavor
                                    FilterChip(selected = selectedFlavor == flavorValue, onClick = { selectedFlavor = flavorValue; customCommand = "" }, label = { Text(flavor) })
                                }
                            }
                            if (buildType == "release" && keystores.isNotEmpty()) {
                                Divider(Modifier.padding(vertical = 10.dp))
                                NimatiqCardSectionLabel("Keystore para Release")
                                keystores.forEach { keystore ->
                                    FilterChip(selected = selectedKeystore?.id == keystore.id, onClick = { selectedKeystore = keystore },
                                        label = { Text("${keystore.aliasLabel} (${keystore.keyAlias})") })
                                }
                            }
                        }
                        IdeSectionCard(title = "Opções do Gradle") {
                            OutlinedTextField(extraFlags, { extraFlags = it }, label = { Text("Opções adicionais") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(customCommand, { customCommand = it }, label = { Text("Comando personalizado (opcional)") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("gradle_custom_command_input"))
                        }
                    }
                }
                "home" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IdeSectionCard(
                            title = "Projeto",
                            subtitle = activeProject?.let { "${it.name} • ${it.path}" } ?: "Nenhum projeto selecionado",
                            modifier = Modifier.clickable { page = "projects" }
                        ) { Text("Toque para selecionar ou trocar projeto", style = MaterialTheme.typography.bodySmall) }
                        if (analysis != null) {
                            Text("Detectado: Gradle ${analysis.gradleVersion} • AGP ${analysis.agpVersion} • Kotlin ${analysis.kotlinVersion} • compileSdk ${analysis.compileSdk}",
                                fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = ElectricCyan)
                        }
                        if (executionMode == ExecutionMode.LOCAL_ANDROID_SHELL) {
                            Surface(shape = MaterialTheme.shapes.small, color = AmberWarning.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))) {
                                Text("O modo atual é o shell Android local; a execução de ./gradlew pode ser bloqueada pelo ambiente. Confira o status antes de executar.",
                                    modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        IdeSectionCard(
                            title = "Módulo • Tarefa • Variante",
                            subtitle = "${if (selectedModule.isBlank()) "Projeto raiz" else selectedModule} • $selectedTask • $selectedFlavor ${buildType}".trim(),
                            modifier = Modifier.clickable { page = "settings" }
                        ) {
                            Text("Toque para ajustar as configurações do build", style = MaterialTheme.typography.bodySmall)
                        }
                        IdeSectionCard(title = "Comando Gradle", subtitle = "Comando efetivo para a seleção atual", trailing = {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(composedCommand)) }, modifier = Modifier.testTag("gradle_copy_command_button")) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar comando")
                            }
                        }) {
                            MonospaceCodeBox(text = composedCommand)
                        }
                        val manualBuildFeedback = rememberButtonPressFeedback()
                        Button(
                            onClick = {
                                val variant = if (selectedFlavor.isBlank()) buildType else "$selectedFlavor-$buildType"
                                onExecuteManualBuild(composedCommand, variant, buildType, selectedFlavor, selectedKeystore)
                            },
                            enabled = activeProject != null && !buildState.manualBuildRunning,
                            interactionSource = manualBuildFeedback.interactionSource,
                            modifier = manualBuildFeedback.modifier.fillMaxWidth().testTag("gradle_execute_build_button")
                        ) {
                            if (buildState.manualBuildRunning) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Executando build...")
                            } else {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Executar build")
                            }
                        }
                        OutlinedButton(onClick = { onNavigate(NimatiqRoutes.ROUTE_TERMINAL) }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Terminal, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Abrir terminal")
                        }
                        if (buildState.manualBuildResultMessage.isNotBlank() || buildState.manualBuildLogs.isNotEmpty()) {
                            IdeSectionCard(title = "Resultado da compilação", subtitle = buildState.manualBuildResultMessage,
                                trailing = { buildState.manualBuildExitCode?.let { StatusBadge("exit $it", if (it == 0) EmeraldAccent else CrimsonError) } }) {
                                if (buildState.manualBuildRunning || buildState.manualBuildExitCode != null) {
                                    ActionFeedbackBanner(
                                        message = if (buildState.manualBuildRunning) "Build em andamento. Os logs são atualizados abaixo." else buildState.manualBuildResultMessage,
                                        tone = when {
                                            buildState.manualBuildRunning -> ActionFeedbackTone.INFO
                                            buildState.manualBuildExitCode == 0 -> ActionFeedbackTone.SUCCESS
                                            else -> ActionFeedbackTone.ERROR
                                        }
                                    )
                                }
                                if (buildState.manualBuildRunning || buildState.manualBuildProgressPercent > 0) {
                                    LinearProgressIndicator(
                                        progress = { (buildState.manualBuildProgressPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = ElectricCyan
                                    )
                                    Text(
                                        "${buildState.manualBuildProgressPercent}% • ${buildState.manualBuildProgressLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (buildState.manualBuildLogs.isNotEmpty()) MonospaceCodeBox(text = buildState.manualBuildLogs.joinToString("\n"))
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
