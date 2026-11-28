package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KeystoreProfileEntity
import com.example.data.local.ProjectEntity
import com.example.domain.model.EnvironmentSnapshot
import com.example.domain.model.IssueSeverity
import com.example.domain.model.ProjectAnalysis
import com.example.ui.components.ActionFeedbackBanner
import com.example.ui.components.ActionFeedbackTone
import com.example.ui.components.MonospaceCodeBox
import com.example.ui.components.NimatiqCard
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.NimatiqQuietButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.components.rememberButtonPressFeedback
import com.example.ui.state.AssistedBuildState
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent

@Composable
fun AssistedBuildScreen(
    projects: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    analysis: ProjectAnalysis?,
    environment: EnvironmentSnapshot,
    keystores: List<KeystoreProfileEntity>,
    assistedState: AssistedBuildState,
    onSelectProject: (ProjectEntity) -> Unit,
    onReanalyze: () -> Unit,
    onApplyWrapperFix: () -> Unit,
    onSelectBuildType: (String) -> Unit,
    onExecuteBuild: (KeystoreProfileEntity?) -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val boundKeystore = keystores.find { it.id == activeProject?.boundKeystoreId }
        ?: keystores.firstOrNull()
    var selectedKeystore by remember(activeProject?.id, keystores.map { it.id }) {
        mutableStateOf(boundKeystore)
    }
    val jdkTools = environment.tools.filter { it.name in setOf("java", "javac") }
    val sdkTools = environment.tools.filter { it.name in setOf("sdkmanager", "apksigner", "adb") }

    val currentStage = when (assistedState.currentStep.coerceIn(1, 12)) {
        1 -> 1
        in 2..7 -> 2
        in 8..9 -> 3
        else -> 4
    }
    val projectStatus = if (activeProject != null) "Selecionado" else "Pendente"
    val diagnosticStatus = when {
        analysis != null -> "Análise disponível"
        activeProject != null -> "Aguardando análise"
        else -> "Aguardando projeto"
    }
    val variantStatus = "${assistedState.selectedBuildType.uppercase()} selecionado"
    val compileStatus = when {
        assistedState.buildRunning -> "Em andamento"
        assistedState.verifiedArtifactPath.isNotBlank() -> "APK verificado"
        assistedState.lastExitCode != null && assistedState.lastExitCode != 0 -> "Falhou • exit ${assistedState.lastExitCode}"
        assistedState.lastExitCode == 0 -> "Encerrada • sem APK verificado"
        else -> "Não iniciada"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            AssistedSectionCard(
                title = "Build Assistido",
                subtitle = "Resumo do projeto e preparação da compilação",
                icon = Icons.Filled.AutoFixHigh
            ) {
                if (activeProject == null) {
                    Text(
                        "Nenhum projeto selecionado. Escolha um projeto Android abaixo para iniciar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(activeProject.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        activeProject.packageName.ifBlank { "Pacote não informado" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusBadge(activeProject.projectType, ElectricCyan)
                        if (analysis != null) StatusBadge("Analisado", EmeraldAccent)
                        else StatusBadge("Análise pendente", AmberWarning)
                    }
                }
                if (projects.isEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    NimatiqPrimaryButton(
                        text = "Criar ou Importar Projeto",
                        onClick = { onNavigate(NimatiqRoutes.ROUTE_PROJECTS) },
                        modifier = Modifier.testTag("assisted_go_projects_button")
                    )
                } else {
                    Spacer(Modifier.height(12.dp))
                    Text("Projetos do workspace", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        projects.forEach { project ->
                            val selected = activeProject?.id == project.id
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onSelectProject(project) },
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) ElectricCyan.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    if (selected) 1.5.dp else 1.dp,
                                    if (selected) ElectricCyan.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(project.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(project.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    StatusBadge(if (selected) "Ativo" else "Selecionar", if (selected) EmeraldAccent else ElectricCyan)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            AssistedSectionCard(
                title = "Fluxo em 4 etapas",
                subtitle = "Status baseados no projeto, análise e resultado registrados",
                icon = Icons.Filled.AutoFixHigh
            ) {
                val steps = listOf(
                    Triple("01", "Projeto", projectStatus),
                    Triple("02", "Diagnóstico", diagnosticStatus),
                    Triple("03", "Variante", variantStatus),
                    Triple("04", "Compilação", compileStatus)
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    steps.forEachIndexed { index, (number, label, status) ->
                        val isCurrent = currentStage == index + 1
                        val statusColor = when {
                            index == 0 && activeProject != null -> EmeraldAccent
                            index == 1 && analysis != null -> EmeraldAccent
                            index == 3 && assistedState.buildRunning -> ElectricCyan
                            index == 3 && assistedState.verifiedArtifactPath.isNotBlank() -> EmeraldAccent
                            index == 3 && assistedState.lastExitCode != null && assistedState.lastExitCode != 0 -> CrimsonError
                            isCurrent -> ElectricCyan
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isCurrent) ElectricCyan.copy(alpha = 0.07f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, if (isCurrent) ElectricCyan.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(number, color = ElectricCyan, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(status, style = MaterialTheme.typography.labelSmall, color = statusColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                if (isCurrent) StatusBadge("Etapa atual", ElectricCyan)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Etapa atual do fluxo original: ${assistedState.currentStep.coerceIn(1, 12)}/12",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AssistedSectionCard(
                title = "Diagnóstico do ambiente",
                subtitle = if (environment.runnerConnected) environment.runnerStatusMessage else "Runner não conectado • exibindo somente os probes disponíveis",
                icon = Icons.Outlined.BugReport,
                trailing = {
                    NimatiqSecondaryButton(
                        text = "Reanalisar",
                        onClick = onReanalyze,
                        modifier = Modifier.testTag("assisted_reanalyze_button")
                    )
                }
            ) {
                if (analysis != null) {
                    Text(
                        "${analysis.projectType.label} • ${analysis.detectedModules.size} módulo(s) • Gradle ${analysis.gradleVersion} • AGP ${analysis.agpVersion}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
                DiagnosticCheckRow(
                    title = "JDK",
                    detail = if (environment.runnerConnected && environment.runnerJdkVersion.isNotBlank()) "Runner: ${environment.runnerJdkVersion}" else "Runner: ${if (environment.runnerConnected) "versão não informada" else "offline"}",
                    probes = jdkTools,
                    detected = environment.runnerJdkVersion.isNotBlank() || jdkTools.any {
                        it.name == "javac" && (it.availableLocally || it.availableOnRunner)
                    }
                )
                Spacer(Modifier.height(7.dp))
                DiagnosticCheckRow(
                    title = "Android SDK",
                    detail = if (environment.runnerConnected && environment.runnerAndroidSdk.isNotBlank()) "Runner: ${environment.runnerAndroidSdk}" else "Runner: ${if (environment.runnerConnected) "SDK não informado" else "offline"}",
                    probes = sdkTools,
                    detected = environment.runnerAndroidSdk.isNotBlank() || sdkTools.any {
                        it.name in setOf("sdkmanager", "apksigner") && (it.availableLocally || it.availableOnRunner)
                    }
                )
                if (analysis != null) {
                    Spacer(Modifier.height(9.dp))
                    Text(
                        "Gradle ${analysis.gradleVersion} • AGP ${analysis.agpVersion} • Kotlin ${analysis.kotlinVersion} • compileSdk ${analysis.compileSdk} • Java ${analysis.javaCompatibility}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (analysis.compatibilityIssues.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            analysis.compatibilityIssues.forEach { issue ->
                                val color = when (issue.severity) {
                                    IssueSeverity.ERROR -> CrimsonError
                                    IssueSeverity.WARNING -> AmberWarning
                                    IssueSeverity.INFO -> ElectricCyan
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = color.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.38f))
                                ) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(issue.title, style = MaterialTheme.typography.titleSmall, color = color)
                                        Text(issue.description, style = MaterialTheme.typography.bodySmall)
                                        if (issue.autoFixDescription.isNotBlank()) {
                                            Spacer(Modifier.height(6.dp))
                                            OutlinedButton(
                                                onClick = onApplyWrapperFix,
                                                modifier = Modifier.testTag("assisted_authorize_fix_button")
                                            ) { Text("Autorizar ${issue.autoFixDescription}") }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        StatusBadge("Sem incompatibilidades detectadas nos arquivos Gradle", EmeraldAccent)
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "A análise do projeto ainda não está disponível; nenhuma compatibilidade foi presumida.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!environment.runnerConnected) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NimatiqSecondaryButton(
                            text = "Conectar Runner",
                            onClick = { onNavigate(NimatiqRoutes.ROUTE_SETTINGS) },
                            modifier = Modifier.weight(1f)
                        )
                        NimatiqQuietButton(
                            text = "GitHub Actions",
                            onClick = { onNavigate(NimatiqRoutes.ROUTE_GITHUB) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            AssistedSectionCard(
                title = "Variante e assinatura",
                subtitle = "Escolha o tipo de APK; Release usa um perfil de assinatura existente",
                icon = Icons.Filled.Build
            ) {
                BuildVariantOption(
                    selected = assistedState.selectedBuildType == "debug",
                    title = "Debug APK",
                    description = "Build de desenvolvimento, normalmente sem assinatura de release.",
                    onClick = { onSelectBuildType("debug") },
                    testTag = "assisted_type_debug"
                )
                Spacer(Modifier.height(7.dp))
                BuildVariantOption(
                    selected = assistedState.selectedBuildType == "release",
                    title = "Release APK",
                    description = "Build de distribuição; selecione um perfil real de keystore para assinatura.",
                    onClick = { onSelectBuildType("release") },
                    testTag = "assisted_type_release"
                )

                if (assistedState.selectedBuildType == "release") {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Key, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Perfil de Keystore", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(7.dp))
                    if (keystores.isEmpty()) {
                        Text(
                            "Nenhum perfil disponível. A tentativa de Release será registrada como falha de pré-requisito e não executará o Gradle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberWarning
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            keystores.forEach { profile ->
                                val selected = selectedKeystore?.id == profile.id
                                val boundToProject = profile.boundProjectId == activeProject?.id && activeProject != null
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable { selectedKeystore = profile },
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (selected) ElectricCyan.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        if (selected) 1.5.dp else 1.dp,
                                        if (selected) ElectricCyan.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    )
                                ) {
                                    Column(Modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text(profile.aliasLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.width(7.dp))
                                            StatusBadge(if (selected) "Selecionada" else if (boundToProject) "Vinculada" else "Disponível", if (selected) EmeraldAccent else ElectricCyan)
                                        }
                                        Text(
                                            "Alias ${profile.keyAlias} • ${profile.storeType.ifBlank { "Tipo não informado" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (profile.validUntil.isNotBlank()) {
                                            Text("Validade informada: ${profile.validUntil}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        NimatiqSecondaryButton(
                            text = "Gerenciar keystores",
                            onClick = { onNavigate(NimatiqRoutes.ROUTE_KEYSTORE_MANAGER) },
                            modifier = Modifier.testTag("assisted_open_keystore_button")
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                ) {
                    Text(
                        "O Build Assistido solicita uma tarefa Gradle e não executa uma ação explícita para editar fontes. O Gradle pode criar ou atualizar artefatos, caches e saídas de build; plugins ou tarefas customizadas do projeto podem ter efeitos próprios.",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                val buildFeedback = rememberButtonPressFeedback()
                Button(
                    onClick = { onExecuteBuild(selectedKeystore) },
                    enabled = !assistedState.buildRunning,
                    interactionSource = buildFeedback.interactionSource,
                    modifier = Modifier.then(buildFeedback.modifier).fillMaxWidth().testTag("assisted_run_build_button")
                ) {
                    if (assistedState.buildRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Compilando...")
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Compilar APK")
                    }
                }
                if (assistedState.statusMessage.isNotBlank()) {
                    Spacer(Modifier.height(9.dp))
                    ActionFeedbackBanner(
                        message = assistedState.statusMessage,
                        tone = when {
                            assistedState.buildRunning -> ActionFeedbackTone.INFO
                            assistedState.lastExitCode == 0 && assistedState.verifiedArtifactPath.isNotBlank() -> ActionFeedbackTone.SUCCESS
                            assistedState.lastExitCode != null -> ActionFeedbackTone.ERROR
                            else -> ActionFeedbackTone.INFO
                        }
                    )
                }
                if (assistedState.buildRunning || assistedState.buildProgressPercent > 0) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (assistedState.buildProgressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = ElectricCyan
                    )
                    Text(
                        "${assistedState.buildProgressPercent}% • ${assistedState.buildProgressLabel.ifBlank { "Preparando" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Percentual do fluxo Nimatiq; o Gradle não fornece um percentual universal de compilação.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (assistedState.buildLogs.isNotEmpty()) {
            item {
                AssistedSectionCard(title = "Saída recente", subtitle = "Trecho do log da compilação", icon = Icons.Outlined.BugReport) {
                    MonospaceCodeBox(text = assistedState.buildLogs.takeLast(25).joinToString("\n"))
                }
            }
        }

        if (assistedState.verifiedArtifactPath.isNotBlank()) {
            item {
                AssistedSectionCard(title = "APK verificado", icon = Icons.Outlined.Verified) {
                    StatusBadge("APK GERADO E VERIFICADO", EmeraldAccent)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Caminho: ${assistedState.verifiedArtifactPath}\nTamanho: ${formatBytes(assistedState.verifiedArtifactSize)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    NimatiqPrimaryButton(
                        text = "Abrir Histórico de Builds",
                        onClick = { onNavigate(NimatiqRoutes.ROUTE_BUILD_HISTORY) },
                        icon = Icons.Filled.CheckCircle,
                        modifier = Modifier.testTag("assisted_view_artifact_button")
                    )
                }
            }
        }

        item {
            AssistedSectionCard(
                title = "Logs e resultado",
                subtitle = "A saída completa fica no Histórico de Builds; os logs não são enviados para análise automática.",
                icon = Icons.Outlined.BugReport
            ) {
                Text(
                    if (assistedState.lastBuildRecordId.isNotBlank())
                        "Build registrada (${assistedState.lastBuildRecordId.take(8)}). Abra o histórico para consultar ou copiar o log integral."
                    else "Execute uma compilação para criar um registro com saída detalhada no Histórico de Builds.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (assistedState.lastBuildRecordId.isNotBlank()) {
                    Spacer(Modifier.height(9.dp))
                    NimatiqSecondaryButton(
                        text = "Abrir Histórico e log completo",
                        onClick = { onNavigate(NimatiqRoutes.ROUTE_BUILD_HISTORY) },
                        modifier = Modifier.testTag("assisted_open_build_history_button")
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DiagnosticCheckRow(
    title: String,
    detail: String,
    probes: List<com.example.domain.model.ToolProbeResult>,
    detected: Boolean
) {
    val badgeColor = if (detected) EmeraldAccent else AmberWarning
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                StatusBadge(if (detected) "Detectado" else "Não detectado", badgeColor)
            }
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (probes.isEmpty()) {
                Text("Sem probes disponíveis", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                probes.forEach { probe ->
                    val localStatus = if (probe.availableLocally) "local: disponível" else "local: ausente"
                    val runnerStatus = if (probe.availableOnRunner) "runner: ${probe.runnerVersion}" else "runner: não detectado"
                    Text(
                        "${probe.name} • $localStatus • $runnerStatus",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (probe.availableLocally || probe.availableOnRunner) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildVariantOption(
    selected: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) ElectricCyan.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) ElectricCyan.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                StatusBadge("Selecionada", ElectricCyan)
            }
        }
    }
}

@Composable
private fun AssistedSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    NimatiqCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
            }
        }
        Spacer(modifier = Modifier.height(11.dp))
        content()
    }
}
