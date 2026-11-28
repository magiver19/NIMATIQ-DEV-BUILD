package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ProjectEntity
import com.example.domain.model.ProjectType
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.IdeSectionCard
import com.example.ui.components.NimatiqCard
import com.example.ui.components.NimatiqCardSectionLabel
import com.example.ui.components.NimatiqDestructiveButton
import com.example.ui.components.NimatiqNavigationRow
import com.example.ui.components.NimatiqPageHeader
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.NimatiqQuietButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.state.FileEditorState
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import java.io.File
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsScreen(
    projects: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    confirmDestructive: Boolean,
    bannerMessage: String,
    onCreateProject: (String, String, ProjectType, String, String) -> Unit,
    onImportZip: (Uri, String) -> Unit,
    onImportFolder: (Uri, String) -> Unit,
    onExportProjectZip: (Uri) -> Unit,
    onSelectProject: (ProjectEntity) -> Unit,
    onOpenInTerminal: (ProjectEntity) -> Unit,
    onOpenFiles: (ProjectEntity) -> Unit,
    onRenameProject: (ProjectEntity, String) -> Unit,
    onDeleteProject: (ProjectEntity) -> Unit,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ProjectEntity?>(null) }
    var pendingRename by remember { mutableStateOf<ProjectEntity?>(null) }
    val context = LocalContext.current
    val detailProject = projects.firstOrNull { it.id == selectedProjectId }

    BackHandler(enabled = detailProject != null) {
        selectedProjectId = null
    }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportZip(uri, "")
        }
    }

    val importFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onImportFolder(uri, "")
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportProjectZip(uri)
    }

    if (detailProject != null) {
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }
            item {
                NimatiqSecondaryButton(
                    text = "Voltar para Projetos",
                    onClick = { selectedProjectId = null },
                    modifier = Modifier.testTag("project_detail_back_button"),
                    icon = Icons.AutoMirrored.Filled.ArrowBack
                )
            }
            item {
                NimatiqCard(emphasized = true) {
                    NimatiqPageHeader(
                        title = detailProject.name,
                        subtitle = "${detailProject.packageName} • ${detailProject.projectType}",
                        trailing = {
                            if (activeProject?.id == detailProject.id) StatusBadge("ATIVO", EmeraldAccent)
                        }
                    )
                    NimatiqCardSectionLabel("Detalhes do projeto", modifier = Modifier.padding(top = 16.dp))
                    ProjectDetailLine("Caminho", detailProject.path)
                    ProjectDetailLine("Tipo", detailProject.projectType)
                    ProjectDetailLine("Package", detailProject.packageName)
                    ProjectDetailLine("Gradle", detailProject.gradleVersion)
                    ProjectDetailLine("Android Gradle Plugin", detailProject.agpVersion)
                    ProjectDetailLine("Kotlin", detailProject.kotlinVersion)
                    ProjectDetailLine("Compile SDK", detailProject.compileSdk)
                    ProjectDetailLine("Build Tools", detailProject.buildToolsVersion)
                    ProjectDetailLine("NDK", detailProject.ndkVersion)
                    if (detailProject.githubRepoFullName.isNotBlank()) {
                        ProjectDetailLine("GitHub", "${detailProject.githubRepoFullName} • ${detailProject.githubBranch}")
                    }
                    NimatiqCardSectionLabel("Ações", modifier = Modifier.padding(top = 14.dp))
                    NimatiqPrimaryButton(
                        text = "Abrir",
                        onClick = { onOpenFiles(detailProject) },
                        modifier = Modifier.fillMaxWidth().testTag("project_open_files_${detailProject.id}")
                    )
                    NimatiqSecondaryButton(
                        text = if (activeProject?.id == detailProject.id) "Projeto selecionado" else "Selecionar projeto",
                        onClick = { onSelectProject(detailProject) },
                        enabled = activeProject?.id != detailProject.id,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("project_select_${detailProject.id}")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        NimatiqSecondaryButton(
                            text = "Terminal",
                            onClick = {
                                onSelectProject(detailProject)
                                onOpenInTerminal(detailProject)
                                onNavigate(NimatiqRoutes.ROUTE_TERMINAL)
                            },
                            modifier = Modifier.testTag("project_open_terminal_${detailProject.id}"),
                            icon = Icons.Filled.Terminal
                        )
                        NimatiqSecondaryButton(
                            text = "Exportar ZIP",
                            onClick = {
                                onSelectProject(detailProject)
                                exportZipLauncher.launch("${detailProject.name}.zip")
                            },
                            modifier = Modifier.testTag("projects_export_zip_button")
                        )
                        NimatiqQuietButton(
                            text = "Renomear",
                            onClick = { pendingRename = detailProject },
                            modifier = Modifier.testTag("project_rename_${detailProject.id}")
                        )
                        NimatiqDestructiveButton(
                            text = "Excluir",
                            onClick = {
                                if (confirmDestructive) pendingDelete = detailProject else {
                                    onDeleteProject(detailProject)
                                    selectedProjectId = null
                                }
                            },
                            modifier = Modifier.testTag("project_delete_${detailProject.id}"),
                            icon = Icons.Filled.Delete
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    } else {
        ProjectsOverviewContent(
            projects = projects,
            activeProject = activeProject,
            bannerMessage = bannerMessage,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            onCreateProject = { showCreateDialog = true },
            onImportProject = { showImportDialog = true },
            onCloneGitHub = { onNavigate(NimatiqRoutes.ROUTE_GITHUB) },
            onOpenProject = { selectedProjectId = it.id },
            modifier = modifier
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Importar projeto") },
            text = { Text("Escolha uma origem para importar.") },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        showImportDialog = false
                        importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                    }, modifier = Modifier.testTag("projects_import_zip_button")) { Text("Importar ZIP") }
                    TextButton(onClick = {
                        showImportDialog = false
                        importFolderLauncher.launch(null)
                    }, modifier = Modifier.testTag("projects_import_folder_button")) { Text("Importar pasta") }
                }
            },
            dismissButton = { TextButton(onClick = { showImportDialog = false }) { Text("Cancelar") } }
        )
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, pkg, type, compileSdk, minSdk ->
                showCreateDialog = false
                onCreateProject(name, pkg, type, compileSdk, minSdk)
            }
        )
    }

    pendingRename?.let { project ->
        RenameProjectDialog(
            project = project,
            onDismiss = { pendingRename = null },
            onRename = { newName ->
                pendingRename = null
                onRenameProject(project, newName)
            }
        )
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        ConfirmDestructiveDialog(
            title = "Excluir Projeto",
            message = "Remover '${toDelete.name}' e todos os seus arquivos do workspace local? Esta ação não pode ser desfeita.",
            confirmLabel = "Excluir",
            onConfirm = {
                pendingDelete = null
                onDeleteProject(toDelete)
                if (selectedProjectId == toDelete.id) selectedProjectId = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

private val ProjectsPageBackground = Color(0xFF0A1220)
private val ProjectsCardBackground = Color(0xFF2C3745)
private val ProjectsMutedText = Color(0xFF8E9BAD)
private val ProjectsCyan = Color(0xFF8CE5F5)
private val ProjectsBorder = Color.White.copy(alpha = 0.10f)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ProjectsOverviewContent(
    projects: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    bannerMessage: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCreateProject: () -> Unit,
    onImportProject: () -> Unit,
    onCloneGitHub: () -> Unit,
    onOpenProject: (ProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var showFilters by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf<ProjectType?>(null) }
    var activeOnly by remember { mutableStateOf(false) }

    val filteredProjects = projects.filter { project ->
        val query = searchQuery.trim()
        val matchesQuery = query.isEmpty() || listOf(
            project.name,
            project.packageName,
            project.projectType,
            project.path
        ).any { it.contains(query, ignoreCase = true) }
        val matchesType = selectedType == null || project.projectType == selectedType?.name ||
            project.projectType.equals(selectedType?.label, ignoreCase = true)
        val matchesActive = !activeOnly || activeProject?.id == project.id
        matchesQuery && matchesType && matchesActive
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ProjectsPageBackground)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Projetos",
                    color = Color(0xFFF3F6F9),
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold
                )
                if (bannerMessage.isNotBlank()) {
                    Text(
                        text = bannerMessage,
                        color = ProjectsMutedText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("projects_search_input"),
                color = Color(0xFF17202B),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = Color(0xFF7F8C9D),
                        modifier = Modifier.size(21.dp)
                    )
                    Box(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        if (searchQuery.isEmpty()) {
                            Text("Buscar projetos", color = Color(0xFF7F8C9D), fontSize = 15.sp)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = Color(0xFFF3F6F9), fontSize = 15.sp),
                            modifier = Modifier.fillMaxWidth().testTag("projects_search_text")
                        )
                    }
                    IconButton(
                        onClick = { showFilters = true },
                        modifier = Modifier.size(42.dp).testTag("projects_filter_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Filtrar projetos", tint = Color(0xFF7F8C9D))
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProjectsActionButton(
                    label = "Novo projeto",
                    icon = Icons.Filled.CreateNewFolder,
                    primary = true,
                    onClick = onCreateProject,
                    modifier = Modifier.weight(1f).testTag("projects_create_button")
                )
                ProjectsActionButton(
                    label = "Importar projeto",
                    icon = Icons.Filled.Download,
                    primary = false,
                    onClick = onImportProject,
                    modifier = Modifier.weight(1f).testTag("projects_import_button")
                )
            }
        }
        item {
            TextButton(
                onClick = onCloneGitHub,
                modifier = Modifier.testTag("projects_clone_github_button")
            ) {
                Text("Clonar do GitHub", color = ProjectsCyan, fontWeight = FontWeight.Medium)
            }
        }
        if (projects.isEmpty()) {
            item {
                ProjectsEmptyState(
                    title = "Nenhum projeto ainda",
                    message = "Crie um projeto novo ou importe um projeto existente para começar."
                )
            }
        } else if (filteredProjects.isEmpty()) {
            item {
                ProjectsEmptyState(
                    title = "Nenhum projeto corresponde à busca",
                    message = "Ajuste o texto ou os filtros e tente novamente."
                )
            }
        } else {
            items(filteredProjects, key = { it.id }) { project ->
                ProjectListCard(
                    project = project,
                    isActive = activeProject?.id == project.id,
                    onOpen = { onOpenProject(project) },
                    modifier = Modifier.testTag("project_card_${project.id}")
                )
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FolderOrbitIllustration()
                    Text("Nenhum outro projeto", color = ProjectsMutedText, fontSize = 14.sp)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showFilters) {
        AlertDialog(
            onDismissRequest = { showFilters = false },
            title = { Text("Filtrar projetos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Tipo de projeto", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedType == null,
                            onClick = { selectedType = null },
                            label = { Text("Todos") }
                        )
                        ProjectType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = if (selectedType == type) null else type },
                                label = { Text(type.label) }
                            )
                        }
                    }
                    FilterChip(
                        selected = activeOnly,
                        onClick = { activeOnly = !activeOnly },
                        label = { Text("Somente projeto ativo") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilters = false }) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedType = null
                    activeOnly = false
                    showFilters = false
                }) { Text("Limpar filtros") }
            }
        )
    }
}

@Composable
private fun ProjectsActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = modifier.heightIn(min = 56.dp),
        color = if (primary) ProjectsCyan else Color(0xFF16202A),
        shape = shape,
        border = if (primary) null else BorderStroke(1.dp, Color(0x737FD8EA))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (primary) Color(0xFF08141E) else Color(0xFF9CE7F5),
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                color = if (primary) Color(0xFF08141E) else Color(0xFF9CE7F5),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 7.dp)
            )
        }
    }
}

@Composable
private fun ProjectListCard(
    project: ProjectEntity,
    isActive: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onOpen),
        color = ProjectsCardBackground,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ProjectsBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val iconShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .shadow(
                            elevation = if (isActive) 12.dp else 0.dp,
                            shape = iconShape,
                            ambientColor = Color(0xAA805BFF),
                            spotColor = Color(0xAA4CCFEB)
                        )
                        .background(
                            brush = if (isActive) Brush.linearGradient(
                                listOf(Color(0xFF7857E8), Color(0xFF3E83E8), Color(0xFF55D8EE))
                            ) else Brush.linearGradient(listOf(Color(0xFF3C4959), Color(0xFF3C4959))),
                            shape = iconShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 13.dp, end = 8.dp)) {
                    Text(
                        text = project.name,
                        color = Color(0xFFF3F6F9),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = project.packageName.ifBlank { project.projectType },
                        color = ProjectsMutedText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (isActive) ActiveProjectPill()
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("project_open_${project.id}"),
                    color = Color(0xFF222C38),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(
                        modifier = Modifier.clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = Color(0xFFE5EBF2), modifier = Modifier.size(17.dp))
                        Text("Abrir", color = Color(0xFFE5EBF2), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveProjectPill() {
    Surface(color = Color(0xFF1B4D3E), shape = RoundedCornerShape(50)) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(6.dp).background(Color(0xFF34D399), RoundedCornerShape(50)))
            Text("ATIVO", color = Color(0xFF6EE7B7), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun ProjectsEmptyState(title: String, message: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FolderOrbitIllustration()
        Text(title, color = Color(0xFFF3F6F9), fontWeight = FontWeight.SemiBold)
        Text(message, color = ProjectsMutedText, fontSize = 13.sp)
    }
}

@Composable
private fun FolderOrbitIllustration() {
    Box(modifier = Modifier.size(width = 104.dp, height = 78.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val orbitRadius = size.minDimension * 0.43f
            drawCircle(
                color = Color(0x225BC0DE),
                radius = orbitRadius,
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))
                )
            )
            drawCircle(Color(0xAA7AD7EB), radius = 2.2.dp.toPx(), center = Offset(size.width * 0.15f, size.height * 0.46f))
            drawCircle(Color(0x887AD7EB), radius = 1.7.dp.toPx(), center = Offset(size.width * 0.77f, size.height * 0.18f))
            drawCircle(Color(0xAA5BC0DE), radius = 2.dp.toPx(), center = Offset(size.width * 0.82f, size.height * 0.76f))
            drawCircle(Color(0x447AD7EB), radius = 7.dp.toPx(), center = Offset(size.width * 0.15f, size.height * 0.46f))
        }
        Icon(
            Icons.Filled.CreateNewFolder,
            contentDescription = null,
            tint = Color(0xFF7AD7EB),
            modifier = Modifier.size(37.dp)
        )
    }
}

@Composable
private fun ProjectDetailLine(label: String, value: String) {
    if (value.isNotBlank()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(label, modifier = Modifier.width(120.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
fun RenameProjectDialog(
    project: ProjectEntity,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember(project.id, project.name) { mutableStateOf(project.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar nome do projeto") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do projeto") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("rename_project_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onRename(name.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_rename_project_button")
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, ProjectType, String, String) -> Unit
) {
    var name by remember { mutableStateOf("NimatiqSampleApp") }
    var pkg by remember { mutableStateOf("com.nimatiq.sample") }
    var selectedType by remember { mutableStateOf(ProjectType.KOTLIN_ANDROID) }
    var compileSdk by remember { mutableStateOf("35") }
    var minSdk by remember { mutableStateOf("24") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Criar Projeto Android") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do Projeto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_project_name_input")
                )
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { Text("Package Name / Application ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_project_pkg_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = compileSdk,
                        onValueChange = { compileSdk = it },
                        label = { Text("compileSdk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minSdk,
                        onValueChange = { minSdk = it },
                        label = { Text("minSdk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Tecnologia / Estrutura:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProjectType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank() && pkg.isNotBlank()) onCreate(name, pkg, selectedType, compileSdk, minSdk) },
                modifier = Modifier.testTag("confirm_create_project_button")
            ) {
                Text("Criar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun FilesScreen(
    activeProject: ProjectEntity?,
    fileEditor: FileEditorState,
    confirmDestructive: Boolean,
    onBrowseDirectory: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onOpenFile: (String) -> Unit,
    onEditorChanged: (String) -> Unit,
    onSaveFile: () -> Unit,
    onCreateEntry: (String, Boolean) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onNavigateToProjects: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewEntryDialog by remember { mutableStateOf<Boolean?>(null) } // true=dir, false=file
    var pendingDeletePath by remember { mutableStateOf<String?>(null) }

    val canNavigateUp = activeProject?.let { project ->
        runCatching {
            val root = File(project.path).canonicalFile.toPath()
            val current = File(fileEditor.currentDirectory).canonicalFile.toPath()
            current != root && current.startsWith(root)
        }.getOrDefault(false)
    } ?: false
    BackHandler(enabled = true) {
        if (canNavigateUp) onNavigateUp() else onNavigateToProjects()
    }

    if (activeProject == null) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Nenhum projeto ativo selecionado.", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            NimatiqPrimaryButton(text = "Selecionar Projeto", onClick = onNavigateToProjects)
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            NimatiqSecondaryButton(
                text = "Voltar para Projetos",
                onClick = onNavigateToProjects,
                modifier = Modifier.testTag("files_back_to_projects_button"),
                icon = Icons.AutoMirrored.Filled.ArrowBack
            )
        }

        item {
            NimatiqCard {
                NimatiqPageHeader(
                    title = "Explorador • ${activeProject.name}",
                    subtitle = fileEditor.currentDirectory.removePrefix(activeProject.path).ifBlank { "/" },
                    trailing = {
                        Row {
                            IconButton(onClick = onNavigateUp, enabled = canNavigateUp, modifier = Modifier.testTag("files_up_button")) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Pasta anterior")
                            }
                            IconButton(onClick = { showNewEntryDialog = false }, modifier = Modifier.testTag("files_new_file_button")) {
                                Icon(Icons.Filled.Add, contentDescription = "Novo arquivo")
                            }
                            IconButton(onClick = { showNewEntryDialog = true }, modifier = Modifier.testTag("files_new_folder_button")) {
                                Icon(Icons.Filled.CreateNewFolder, contentDescription = "Nova pasta")
                            }
                        }
                    }
                )
                if (fileEditor.statusMessage.isNotBlank()) {
                    Text(
                        text = fileEditor.statusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                NimatiqCardSectionLabel("Conteúdo da pasta", modifier = Modifier.padding(top = 8.dp))
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fileEditor.entries.forEach { entry ->
                        NimatiqNavigationRow(
                            title = entry.name,
                            subtitle = if (entry.isDirectory) null else formatBytes(entry.sizeBytes),
                            icon = if (entry.isDirectory) Icons.Filled.Folder else Icons.Outlined.Description,
                            onClick = {
                                if (entry.isDirectory) onBrowseDirectory(entry.absolutePath)
                                else onOpenFile(entry.absolutePath)
                            },
                            trailing = {
                                IconButton(
                                    onClick = {
                                        if (confirmDestructive) pendingDeletePath = entry.absolutePath
                                        else onDeleteEntry(entry.absolutePath)
                                    }
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Excluir ${entry.name}", tint = CrimsonError, modifier = Modifier.size(18.dp))
                                }
                            }
                        )
                    }
                }
            }
        }

        if (fileEditor.openedFilePath.isNotBlank()) {
            item {
                IdeSectionCard(
                    title = "Editor: ${fileEditor.openedFileName}" + if (fileEditor.isDirty) " *" else "",
                    subtitle = "${fileEditor.editorContent.lines().size} linhas",
                    icon = Icons.Filled.Code,
                    trailing = {
                        NimatiqPrimaryButton(
                            text = "Salvar",
                            onClick = onSaveFile,
                            enabled = fileEditor.isDirty,
                            modifier = Modifier.testTag("files_save_button"),
                            icon = Icons.Filled.Save
                        )
                    }
                ) {
                    OutlinedTextField(
                        value = fileEditor.editorContent,
                        onValueChange = onEditorChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("files_code_editor"),
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        minLines = 10,
                        maxLines = 22
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    val newIsDir = showNewEntryDialog
    if (newIsDir != null) {
        var entryName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewEntryDialog = null },
            title = { Text(if (newIsDir) "Nova Pasta" else "Novo Arquivo") },
            text = {
                OutlinedTextField(
                    value = entryName,
                    onValueChange = { entryName = it },
                    label = { Text(if (newIsDir) "Nome do diretório" else "Nome do arquivo (ex: build.sh)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (entryName.isNotBlank()) {
                        onCreateEntry(entryName, newIsDir)
                        showNewEntryDialog = null
                    }
                }) { Text("Criar") }
            },
            dismissButton = {
                TextButton(onClick = { showNewEntryDialog = null }) { Text("Cancelar") }
            }
        )
    }

    val delPath = pendingDeletePath
    if (delPath != null) {
        ConfirmDestructiveDialog(
            title = "Excluir Item",
            message = "Deseja excluir '${delPath.substringAfterLast('/')}'?",
            onConfirm = {
                pendingDeletePath = null
                onDeleteEntry(delPath)
            },
            onDismiss = { pendingDeletePath = null }
        )
    }
}
