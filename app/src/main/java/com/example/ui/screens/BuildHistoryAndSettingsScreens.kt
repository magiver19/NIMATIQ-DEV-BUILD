package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.local.BuildRecordEntity
import com.example.data.local.EnvironmentSettings
import com.example.data.local.ExecutionMode
import com.example.engine.BackendRunnerTemplates
import com.example.engine.TermuxProjectWorkspace
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ActionFeedbackBanner
import com.example.ui.components.ActionFeedbackTone
import com.example.ui.components.IdeSectionCard
import com.example.ui.components.MonospaceCodeBox
import com.example.ui.components.NimatiqCardSectionLabel
import com.example.ui.components.NimatiqDestructiveButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.components.statusColorFor
import com.example.ui.components.rememberButtonPressFeedback
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildHistoryScreen(
    builds: List<BuildRecordEntity>,
    comparedBuilds: Pair<BuildRecordEntity, BuildRecordEntity>?,
    confirmDestructive: Boolean,
    onCompare: (BuildRecordEntity, BuildRecordEntity) -> Unit,
    onClearComparison: () -> Unit,
    onDeleteBuild: (BuildRecordEntity) -> Unit,
    onOpenBuildLog: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedForCompare by remember { mutableStateOf<BuildRecordEntity?>(null) }
    var pendingArtifactToExport by remember { mutableStateOf<BuildRecordEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<BuildRecordEntity?>(null) }
    var selectedStatusFilter by remember { mutableStateOf("Todas") }
    val newestBuildTimestamp = builds.filter { it.timestamp > 0L }.maxOfOrNull { it.timestamp }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()) }
    val filteredBuilds = when (selectedStatusFilter) {
        "Sucesso" -> builds.filter { it.status.equals("SUCCESS", ignoreCase = true) }
        "Falha" -> builds.filter { it.status.equals("FAILED", ignoreCase = true) }
        else -> builds
    }

    val exportArtifactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val record = pendingArtifactToExport
        if (destUri != null && record != null && record.artifactPath.isNotBlank()) {
            val src = File(record.artifactPath)
            if (src.exists()) {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    FileInputStream(src).use { it.copyTo(out) }
                }
            }
        }
        pendingArtifactToExport = null
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            IdeSectionCard(
                title = "Artefatos & Histórico de Compilações",
                subtitle = buildString {
                    append("Apenas artefatos reais verificados em disco são liberados para exportação")
                    newestBuildTimestamp?.let { append(" • Último registro: ${dateFormat.format(Date(it))}") }
                },
                icon = Icons.Filled.History
            ) {
                if (selectedForCompare != null) {
                    Text(
                        text = "Comparando com: ${selectedForCompare!!.projectName} (${selectedForCompare!!.variant}). Selecione outro build.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Todas", "Sucesso", "Falha").forEach { filter ->
                    FilterChip(
                        selected = selectedStatusFilter == filter,
                        onClick = { selectedStatusFilter = filter },
                        label = { Text(filter) }
                    )
                }
            }
        }

        if (comparedBuilds != null) {
            item {
                val (a, b) = comparedBuilds
                IdeSectionCard(
                    title = "Comparação de Compilações",
                    icon = Icons.AutoMirrored.Filled.CompareArrows,
                    trailing = {
                        OutlinedButton(onClick = onClearComparison) { Text("Fechar") }
                    }
                ) {
                    MonospaceCodeBox(
                        text = """
                        Build A: ${a.projectName} | ${a.variant} | ${a.status} | ${a.durationMs}ms | ${formatBytes(a.artifactSizeBytes)}
                        Build B: ${b.projectName} | ${b.variant} | ${b.status} | ${b.durationMs}ms | ${formatBytes(b.artifactSizeBytes)}
                        Δ Tamanho: ${formatBytes(kotlin.math.abs(a.artifactSizeBytes - b.artifactSizeBytes))}
                        """.trimIndent()
                    )
                }
            }
        }

        if (builds.isEmpty()) {
            item {
                IdeSectionCard(title = "Histórico Vazio") {
                    Text(
                        text = "Execute uma compilação manual ou assistida para registrar artefatos e logs aqui.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (filteredBuilds.isEmpty()) {
            item {
                IdeSectionCard(title = "Nenhum build neste filtro") {
                    Text(
                        text = "Não há registros com status ${selectedStatusFilter.lowercase(Locale.getDefault())}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredBuilds, key = { it.id }) { build ->
                val artifactExists = build.artifactPath.isNotBlank() && File(build.artifactPath).exists()
                IdeSectionCard(
                    title = "${build.projectName} • ${build.variant}",
                    subtitle = buildList {
                        if (build.timestamp > 0L) add(dateFormat.format(Date(build.timestamp)))
                        add("${build.durationMs} ms")
                        add("exit ${build.exitCode}")
                    }.joinToString(" • "),
                    trailing = { StatusBadge(build.status, statusColorFor(build.status)) }
                ) {
                    NimatiqCardSectionLabel("Build")
                    Text(
                        text = "App ID: ${build.applicationId} v${build.appVersion} • Target: ${build.executionTarget}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (build.artifactSha256.isNotBlank() || build.observedApplicationId.isNotBlank()) {
                        val verificationColor = when (build.verificationStatus) {
                            "COMPATIBLE" -> EmeraldAccent
                            "WARNING" -> AmberWarning
                            "NO_REFERENCE" -> ElectricCyan
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        NimatiqCardSectionLabel("Verificação do artefato")
                        StatusBadge("APK • ${build.verificationStatus}", verificationColor)
                        MonospaceCodeBox(
                            text = """
                                Package: ${build.observedApplicationId.ifBlank { "não lido" }}
                                Version: ${build.observedVersionName.ifBlank { "?" }} (${build.observedVersionCode ?: "?"})
                                Signature: ${build.observedSignatureStatus} • ${build.observedSigningSha256.ifBlank { "SHA-256 indisponível" }}
                                Artifact SHA-256: ${build.artifactSha256.ifBlank { "indisponível" }}
                            """.trimIndent()
                        )
                        if (build.verificationMessage.isNotBlank()) {
                            Text(build.verificationMessage, style = MaterialTheme.typography.bodySmall, color = verificationColor)
                        }
                    }
                    if (artifactExists) {
                        Text(
                            text = "Artefato: ${build.artifactPath} (${formatBytes(build.artifactSizeBytes)})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = EmeraldAccent
                        )
                    }
                    if (build.signingAlias.isNotBlank()) {
                        Text(
                            text = "Assinatura: ${build.signingAlias}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = ElectricCyan
                        )
                    }

                    NimatiqCardSectionLabel("Ações do build")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onOpenBuildLog(build.id) }) {
                            Text("Abrir log completo")
                        }
                        if (artifactExists) {
                            Button(onClick = {
                                pendingArtifactToExport = build
                                exportArtifactLauncher.launch(File(build.artifactPath).name)
                            }) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Exportar APK/AAB")
                            }
                            OutlinedButton(onClick = {
                                val file = File(build.artifactPath)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.android.package-archive"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Compartilhar Artefato"))
                            }) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Compartilhar")
                            }
                        }
                        OutlinedButton(onClick = {
                            val first = selectedForCompare
                            if (first == null) {
                                selectedForCompare = build
                            } else {
                                onCompare(first, build)
                                selectedForCompare = null
                            }
                        }) {
                            Text(if (selectedForCompare?.id == build.id) "Selecionado" else "Comparar")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    NimatiqDestructiveButton(
                        text = "Excluir build",
                        onClick = { if (confirmDestructive) pendingDelete = build else onDeleteBuild(build) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.Delete
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    val delBuild = pendingDelete
    if (delBuild != null) {
        ConfirmDestructiveDialog(
            title = "Excluir Registro e Artefato",
            message = "Remover este registro de build (${delBuild.projectName}) e apagar o artefato em disco?",
            onConfirm = {
                pendingDelete = null
                onDeleteBuild(delBuild)
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
fun BuildLogDetailScreen(
    build: BuildRecordEntity?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    if (build == null) {
        Column(modifier = modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack) { Text("Voltar ao Histórico") }
            Text("Registro de build não encontrado.", style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    val fullLog = build.logFull.ifBlank {
        build.logSummary.ifBlank { "Este registro antigo não possui log persistido." }
    }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Histórico")
            }
            IconButton(onClick = { clipboard.setText(AnnotatedString(fullLog)) }, modifier = Modifier.testTag("build_log_copy_button")) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar log completo")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        IdeSectionCard(
            title = "${build.projectName} • ${build.variant}",
            subtitle = "${build.status} • ${build.executionTarget} • exit ${build.exitCode} • ${build.durationMs} ms"
        ) {
            Text("Comando: ${build.command}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text("${fullLog.lineSequence().count()} linhas • ${fullLog.length} caracteres", style = MaterialTheme.typography.labelSmall)
        }
        Spacer(modifier = Modifier.height(8.dp))
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(
                text = fullLog,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 18.dp),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: EnvironmentSettings,
    onUpdateSettings: ((EnvironmentSettings) -> EnvironmentSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    var timeoutInput by remember(settings.commandTimeoutSeconds) { mutableStateOf(settings.commandTimeoutSeconds.toString()) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            IdeSectionCard(
                title = "Navegação",
                subtitle = "Perfil da interface e formato de navegação. As alterações são aplicadas imediatamente.",
                icon = Icons.Filled.Settings
            ) {
                Text("GitHub, Shell Android, Termux e Debian/AVF são acessados pelos painéis dedicados no menu principal.", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(6.dp))
                NimatiqCardSectionLabel("Perfil da interface")
                Text(
                    if (settings.advancedInterface) "Avançado: mostra ferramentas, ambientes e rotas técnicas." else "Simplificado: destaca projetos, guia, build assistido e histórico. Os mesmos dados e recursos continuam disponíveis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !settings.advancedInterface,
                        onClick = { onUpdateSettings { it.copy(advancedInterface = false) } },
                        label = { Text("Simplificado") }
                    )
                    FilterChip(
                        selected = settings.advancedInterface,
                        onClick = { onUpdateSettings { it.copy(advancedInterface = true) } },
                        label = { Text("Avançado") }
                    )
                }
                Spacer(Modifier.height(12.dp))
                NimatiqCardSectionLabel("Formato de navegação")
                Text(
                    "No modo atualizado, toque na seta inferior para abrir a lista completa; arraste para cima para abrir e para baixo para fechar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "SIDEBAR" to "Barra lateral",
                        "LEGACY_BOTTOM" to "Inferior legada",
                        "UPDATED_BOTTOM" to "Inferior atualizada"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.navigationMode == mode,
                            onClick = { onUpdateSettings { it.copy(navigationMode = mode) } },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        item {
            val navOptions = listOf(
                NimatiqRoutes.ROUTE_DASHBOARD to "Início",
                NimatiqRoutes.ROUTE_PROJECTS to "Projetos",
                NimatiqRoutes.ROUTE_BUILD_TUTORIAL to "Guia passo a passo",
                NimatiqRoutes.ROUTE_REFERENCES to "Referências",
                NimatiqRoutes.ROUTE_LINUX_RUNNER to "Debian / AVF",
                NimatiqRoutes.ROUTE_TERMUX to "Termux",
                NimatiqRoutes.ROUTE_ANDROID_SHELL to "Shell Android",
                NimatiqRoutes.ROUTE_TERMINAL to "Terminal",
                NimatiqRoutes.ROUTE_ASSISTED_BUILD to "Build Assistido",
                NimatiqRoutes.ROUTE_GRADLE_MANAGER to "Build manual",
                NimatiqRoutes.ROUTE_SDK_MANAGER to "Android SDK",
                NimatiqRoutes.ROUTE_KEYSTORE_MANAGER to "Keystore",
                NimatiqRoutes.ROUTE_GITHUB to "GitHub",
                NimatiqRoutes.ROUTE_BUILD_HISTORY to "Histórico de Builds",
                NimatiqRoutes.ROUTE_SETTINGS to "Configurações"
            )
            val savedHiddenRoutes = settings.hiddenNavigationRoutes.split(',').filter { it.isNotBlank() }.toSet()
            val legacyReferenceRoutes = setOf(NimatiqRoutes.ROUTE_APP_BASES, NimatiqRoutes.ROUTE_APP_BASE_APKS)
            val hiddenRoutes = (savedHiddenRoutes - legacyReferenceRoutes) +
                if (legacyReferenceRoutes.all { it in savedHiddenRoutes }) setOf(NimatiqRoutes.ROUTE_REFERENCES) else emptySet()
            val favoriteRoutes = settings.favoriteNavigationRoutes.split(',').filter { it.isNotBlank() }
                .map { if (it in legacyReferenceRoutes) NimatiqRoutes.ROUTE_REFERENCES else it }.toSet()
            IdeSectionCard(
                title = "Menu",
                subtitle = "Exibe somente rotas reais disponíveis na navegação do aplicativo.",
                icon = Icons.Filled.Settings
            ) {
                NimatiqCardSectionLabel("Itens visíveis")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    navOptions.forEach { (route, label) ->
                        FilterChip(
                            selected = route !in hiddenRoutes,
                            enabled = route != NimatiqRoutes.ROUTE_DASHBOARD && route != NimatiqRoutes.ROUTE_SETTINGS,
                            onClick = {
                                val next = if (route in hiddenRoutes) hiddenRoutes - route else hiddenRoutes + route
                                onUpdateSettings { it.copy(hiddenNavigationRoutes = next.joinToString(",")) }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                NimatiqCardSectionLabel("Favoritos da barra inferior atualizada")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    navOptions.filter { it.first !in hiddenRoutes }.forEach { (route, label) ->
                        FilterChip(
                            selected = route in favoriteRoutes,
                            onClick = {
                                val next = if (route in favoriteRoutes) favoriteRoutes - route else favoriteRoutes + route
                                onUpdateSettings { it.copy(favoriteNavigationRoutes = next.joinToString(",")) }
                            },
                            label = { Text("★ $label") }
                        )
                    }
                }
                NimatiqSecondaryButton(text = "Restaurar menu padrão", onClick = {
                    onUpdateSettings {
                        it.copy(navigationMode = "LEGACY_BOTTOM", hiddenNavigationRoutes = "", favoriteNavigationRoutes = "")
                    }
                }, modifier = Modifier.fillMaxWidth())
            }
        }

        item {
            IdeSectionCard(
                title = "Aparência",
                subtitle = "Tema atualmente suportado pelo aplicativo.",
                icon = Icons.Outlined.Security
            ) {
                SettingToggleRow(
                    title = "Dark Mode IDE (Padrão)",
                    subtitle = "Tema escuro de alto contraste otimizado para terminais",
                    checked = settings.darkMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(darkMode = v) } }
                )
            }
        }

        item {
            IdeSectionCard(
                title = "Operações",
                subtitle = "Proteção do workspace, confirmação de ações destrutivas e timeout.",
                icon = Icons.Outlined.Security
            ) {
                SettingToggleRow(
                    title = "Path Jail (Isolamento de Workspace)",
                    subtitle = "Bloqueia navegação 'cd' ou operações fora de filesDir/workspaces",
                    checked = settings.sandboxPathJail,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(sandboxPathJail = v) } }
                )
                SettingToggleRow(
                    title = "Confirmar Operações Destrutivas",
                    subtitle = "Solicita confirmação antes de excluir projetos, arquivos ou keystores",
                    checked = settings.confirmDestructiveOps,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(confirmDestructiveOps = v) } }
                )
                NimatiqCardSectionLabel("Timeout de comandos")
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = timeoutInput,
                        onValueChange = { timeoutInput = it.filter(Char::isDigit) },
                        label = { Text("Timeout de processo (seg)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        val secs = timeoutInput.toIntOrNull() ?: 600
                        onUpdateSettings { it.copy(commandTimeoutSeconds = secs) }
                    }) { Text("Aplicar") }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
