package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BuildRecordEntity
import com.example.data.local.EnvironmentSettings
import com.example.data.local.ProjectEntity
import com.example.domain.model.EnvironmentSnapshot
import com.example.domain.model.TerminalSession
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.formatBytes
import com.example.ui.components.statusColorFor
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    environment: EnvironmentSnapshot,
    settings: EnvironmentSettings,
    sessions: List<TerminalSession>,
    projects: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    recentBuilds: List<BuildRecordEntity>,
    isProbing: Boolean,
    onRefreshEnvironment: () -> Unit,
    onNavigate: (String) -> Unit,
    onSelectProject: (ProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var showingProjectDetail by remember(activeProject?.id) { mutableStateOf(false) }

    BackHandler(enabled = showingProjectDetail && activeProject != null) {
        showingProjectDetail = false
    }

    if (showingProjectDetail && activeProject != null) {
        ActiveProjectDetail(
            project = activeProject,
            onBack = { showingProjectDetail = false },
            onContinueBuild = { onNavigate(NimatiqRoutes.ROUTE_ASSISTED_BUILD) },
            onOpenProjects = { onNavigate(NimatiqRoutes.ROUTE_PROJECTS) },
            modifier = modifier
        )
        return
    }

    val projectBuilds = recentBuilds.filter { activeProject == null || it.projectId == activeProject.id }
    val latestSuccessfulBuild = projectBuilds
        .filter { it.status.equals("SUCCESS", ignoreCase = true) }
        .maxByOrNull { it.timestamp }
    val latestAvailableApk = remember(recentBuilds, activeProject?.id) {
        recentBuilds
            .filter {
                (activeProject == null || it.projectId == activeProject.id) &&
                    it.artifactPath.endsWith(".apk", ignoreCase = true) && File(it.artifactPath).isFile
            }
            .maxByOrNull { it.timestamp }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Início",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).testTag("dashboard_title")
            )
            IconButton(
                onClick = onRefreshEnvironment,
                enabled = !isProbing,
                modifier = Modifier.testTag("dashboard_refresh_environment")
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = if (isProbing) "Atualizando ambiente" else "Atualizar ambiente")
            }
        }

        if (activeProject != null) {
            ActiveProjectCard(
                project = activeProject,
                onClick = { showingProjectDetail = true },
                onContinueBuild = { onNavigate(NimatiqRoutes.ROUTE_ASSISTED_BUILD) }
            )
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nenhum projeto ativo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Crie ou selecione um projeto para continuar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val hasBoundKeystore = activeProject?.boundKeystoreId?.isNotBlank() == true
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 3
        ) {
            RealStatusCard(
                title = "Última build com sucesso",
                value = latestSuccessfulBuild?.status?.uppercase() ?: "SEM SUCESSO",
                detail = latestSuccessfulBuild?.let { "${it.projectName} • ${it.variant} • ${formatTimestamp(it.timestamp)}" }
                    ?: "Nenhuma build bem-sucedida registrada",
                icon = Icons.Filled.Build,
                accent = latestSuccessfulBuild?.let { statusColorFor(it.status) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("dashboard_latest_build_status")
            )
            val apkVerified = latestAvailableApk?.verificationStatus.equals("VERIFIED", ignoreCase = true)
            RealStatusCard(
                title = "APK mais recente",
                value = when {
                    latestAvailableApk == null -> "SEM APK"
                    apkVerified -> "VERIFICADO"
                    else -> "NÃO VERIFICADO"
                },
                detail = latestAvailableApk?.let { "${File(it.artifactPath).name} • ${formatBytes(it.artifactSizeBytes)}" }
                    ?: "Nenhum APK acessível no histórico",
                icon = Icons.Filled.FolderOpen,
                accent = if (apkVerified) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("dashboard_apk_status")
            )
            RealStatusCard(
                title = "Keystore",
                value = when {
                    activeProject == null -> "SEM PROJETO"
                    hasBoundKeystore -> "VINCULADA"
                    else -> "SEM VÍNCULO"
                },
                detail = if (hasBoundKeystore) "Vínculo registrado no projeto ativo" else "Nenhum vínculo registrado no projeto ativo",
                icon = Icons.Filled.Key,
                accent = if (hasBoundKeystore) EmeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).testTag("dashboard_keystore_status")
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Ações rápidas",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            QuickActionCard(
                title = "Novo projeto",
                subtitle = "Criar, importar ou selecionar um projeto",
                icon = Icons.Filled.FolderOpen,
                onClick = { onNavigate(NimatiqRoutes.ROUTE_PROJECTS) },
                modifier = Modifier.testTag("dashboard_quick_new_project")
            )
            QuickActionCard(
                title = "Build assistido",
                subtitle = "Analisar configuração e continuar a compilação",
                icon = Icons.Filled.AutoFixHigh,
                onClick = { onNavigate(NimatiqRoutes.ROUTE_ASSISTED_BUILD) },
                modifier = Modifier.testTag("dashboard_quick_assisted_build")
            )
            QuickActionCard(
                title = "APKs de Referência",
                subtitle = "Gerenciar APKs conectados aos projetos",
                icon = Icons.Filled.Apps,
                onClick = { onNavigate(NimatiqRoutes.ROUTE_REFERENCES) },
                modifier = Modifier.testTag("dashboard_quick_reference_bases")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { index ->
                Surface(
                    modifier = Modifier.padding(horizontal = 3.dp).size(if (index == 0) 8.dp else 6.dp),
                    shape = CircleShape,
                    color = if (index == 0) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                ) {}
            }
        }
    }
}

@Composable
private fun ActiveProjectCard(
    project: ProjectEntity,
    onClick: () -> Unit,
    onContinueBuild: () -> Unit
) {
    val initial = project.name.trim().firstOrNull()?.uppercaseChar()?.toString()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("dashboard_active_project_row"),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.72f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(15.dp),
                    color = ElectricCyan.copy(alpha = 0.15f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (initial != null) {
                            Text(
                                text = initial,
                                color = ElectricCyan,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = ElectricCyan)
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Projeto ativo",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Abrir detalhe do projeto",
                    tint = ElectricCyan
                )
            }
            Text(
                text = project.packageName.ifBlank { "Application ID não informado" },
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("dashboard_active_project_id")
            )
            NimatiqPrimaryButton(
                text = "Continuar build",
                onClick = onContinueBuild,
                icon = Icons.Filled.AutoFixHigh,
                modifier = Modifier.fillMaxWidth().testTag("dashboard_continue_build_button")
            )
        }
    }
}

@Composable
private fun ActiveProjectDetail(
    project: ProjectEntity,
    onBack: () -> Unit,
    onContinueBuild: () -> Unit,
    onOpenProjects: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("dashboard_project_detail_back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
            Text(
                text = "Detalhe do projeto",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f))
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(project.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                DetailValue(label = "Identificador", value = project.id, monospaced = true)
                DetailValue(label = "Package", value = project.packageName, monospaced = true)
                DetailValue(label = "Tipo de projeto", value = project.projectType)
                DetailValue(label = "Compile SDK", value = project.compileSdk)
            }
        }
        NimatiqPrimaryButton(
            text = "Continuar build",
            onClick = onContinueBuild,
            icon = Icons.Filled.AutoFixHigh,
            modifier = Modifier.fillMaxWidth().testTag("dashboard_detail_continue_build_button")
        )
        QuickActionCard(
            title = "Abrir projetos",
            subtitle = "Gerenciar ou trocar o projeto ativo",
            icon = Icons.Filled.FolderOpen,
            onClick = onOpenProjects,
            modifier = Modifier.testTag("dashboard_detail_manage_projects")
        )
    }
}

@Composable
private fun DetailValue(label: String, value: String, monospaced: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (monospaced) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RealStatusCard(
    title: String,
    value: String,
    detail: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(21.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatTimestamp(timestamp: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(timestamp))
