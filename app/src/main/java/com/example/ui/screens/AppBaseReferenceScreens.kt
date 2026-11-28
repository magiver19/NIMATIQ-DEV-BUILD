package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppBaseEntity
import com.example.data.local.ApkReferenceEntity
import com.example.data.local.BuildRecordEntity
import com.example.data.local.KeystoreProfileEntity
import com.example.data.local.ProjectEntity
import com.example.domain.model.ApkArtifactSnapshot
import com.example.domain.model.ApkCompatibility
import com.example.domain.model.IssueSeverity
import com.example.ui.components.IdeSectionCard
import com.example.ui.components.NimatiqCard
import com.example.ui.components.NimatiqDestructiveButton
import com.example.ui.components.NimatiqPageHeader
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.NimatiqQuietButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.state.AppBaseProjectAnalysisState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppBaseApksScreen(
    bases: List<AppBaseEntity>,
    projects: List<ProjectEntity>,
    references: List<ApkReferenceEntity>,
    builds: List<BuildRecordEntity>,
    initialProjectId: String,
    bannerMessage: String,
    onProjectSelected: (String) -> Unit,
    onEnsureBaseForProject: (String) -> Unit,
    onImportApk: (String, Uri) -> Unit,
    onPromoteBuild: (String, String) -> Unit,
    onSetReference: (String, String) -> Unit,
    onDeleteReference: (String, String) -> Unit,
    onOpenReport: (String) -> Unit,
    onOpenProjects: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedProjectId by rememberSaveable { mutableStateOf(initialProjectId) }
    var openedReferenceId by rememberSaveable { mutableStateOf("") }
    var projectMenuExpanded by remember { mutableStateOf(false) }
    var apkSearchText by rememberSaveable { mutableStateOf("") }
    var importTargetBaseId by remember { mutableStateOf("") }
    var pendingImportConfirmationBaseId by remember { mutableStateOf("") }
    var pendingPromotion by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingReferenceSelection by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingDeleteReference by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(initialProjectId) {
        if (initialProjectId.isNotBlank() && projects.any { it.id == initialProjectId }) {
            selectedProjectId = initialProjectId
        }
    }
    LaunchedEffect(projects) {
        if (projects.isNotEmpty() && projects.none { it.id == selectedProjectId }) {
            selectedProjectId = projects.first().id
        }
    }
    LaunchedEffect(selectedProjectId) {
        if (selectedProjectId.isNotBlank()) {
            onProjectSelected(selectedProjectId)
            onEnsureBaseForProject(selectedProjectId)
            openedReferenceId = ""
            pendingImportConfirmationBaseId = ""
            pendingPromotion = null
            pendingReferenceSelection = null
            pendingDeleteReference = null
        }
    }

    val project = projects.firstOrNull { it.id == selectedProjectId }
    val projectBases = bases.filter { it.projectId == selectedProjectId }
    val base = projectBases.firstOrNull()
    val baseReferences = references.filter { reference -> projectBases.any { it.id == reference.baseId } }
        .sortedByDescending { it.createdAt }
    val filteredReferences = baseReferences.filter { reference ->
        val query = apkSearchText.trim()
        query.isBlank() || listOf(
            File(reference.artifactPath).name,
            reference.versionName,
            reference.versionCode.toString(),
            reference.applicationId,
            reference.signatureStatus,
            reference.artifactSha256,
            reference.sourceTypeLabel()
        ).any { it.contains(query, ignoreCase = true) }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val targetId = importTargetBaseId
        if (uri != null && targetId.isNotBlank()) onImportApk(targetId, uri)
        importTargetBaseId = ""
    }

    val openedReference = baseReferences.firstOrNull { it.id == openedReferenceId }
    val openedReferenceBase = openedReference?.let { reference -> projectBases.firstOrNull { it.id == reference.baseId } }
    BackHandler(enabled = openedReference != null) { openedReferenceId = "" }
    if (openedReference != null && openedReferenceBase != null) {
        val pendingDetailSelection = pendingReferenceSelection
        if (pendingDetailSelection != null) {
            AlertDialog(
                onDismissRequest = { pendingReferenceSelection = null },
                title = { Text("Usar este APK como referência atual?") },
                text = { Text("As próximas comparações deste projeto usarão o APK selecionado. As outras versões continuam guardadas no histórico.") },
                confirmButton = {
                    TextButton(onClick = { onSetReference(pendingDetailSelection.first, pendingDetailSelection.second); pendingReferenceSelection = null }) { Text("Usar como referência") }
                },
                dismissButton = { TextButton(onClick = { pendingReferenceSelection = null }) { Text("Cancelar") } }
            )
        }
        val detailDeleteTarget = pendingDeleteReference?.let { (targetBaseId, refId) ->
            baseReferences.firstOrNull { targetBaseId == openedReferenceBase.id && it.id == refId && it.baseId == targetBaseId }
        }
        if (detailDeleteTarget != null) {
            val deletingCurrent = detailDeleteTarget.id == openedReferenceBase.currentReferenceId
            val fallback = baseReferences.filter { it.baseId == openedReferenceBase.id && it.id != detailDeleteTarget.id }.maxByOrNull { it.createdAt }
            AlertDialog(
                onDismissRequest = { pendingDeleteReference = null },
                title = { Text("Excluir este APK da referência?") },
                text = {
                    Text("Será removida a cópia privada e o registro de '${File(detailDeleteTarget.artifactPath).name.ifBlank { "APK" }}'. " +
                        if (deletingCurrent) {
                            if (fallback == null) "Este é o APK atual; o projeto ficará sem APK de referência." else "Este é o APK atual; '${fallback.versionName.ifBlank { "versão ${fallback.versionCode}" }}' será promovido a referência."
                        } else "A referência atual não será alterada.")
                },
                confirmButton = {
                    TextButton(onClick = { onDeleteReference(openedReferenceBase.id, detailDeleteTarget.id); pendingDeleteReference = null }) { Text("Excluir APK", color = CrimsonError) }
                },
                dismissButton = { TextButton(onClick = { pendingDeleteReference = null }) { Text("Cancelar") }
                }
            )
        }
        val detailsDateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
        val openedFileExists = openedReference.artifactPath.isNotBlank() && File(openedReference.artifactPath).isFile
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item {
                NimatiqPageHeader(
                    title = File(openedReference.artifactPath).name.ifBlank { "APK de referência" },
                    subtitle = "${project?.name ?: "Projeto não encontrado"} • ${project?.packageName?.ifBlank { "application ID não definido" } ?: "application ID não definido"}",
                    eyebrow = "Referências • APK"
                )
            }
            item {
                NimatiqCard {
                    NimatiqQuietButton(text = "Voltar aos APKs", onClick = { openedReferenceId = "" })
                    StatusBadge(if (openedReference.id == openedReferenceBase.currentReferenceId) "REFERÊNCIA ATUAL" else "HISTÓRICO", if (openedReference.id == openedReferenceBase.currentReferenceId) EmeraldAccent else AmberWarning)
                    Text("Projeto: ${project?.name ?: "não encontrado"}", style = MaterialTheme.typography.bodyMedium)
                    Text("Application ID do projeto: ${project?.packageName?.ifBlank { "não definido" } ?: "não definido"}", style = MaterialTheme.typography.bodySmall)
                    Text("Application ID lido no APK: ${openedReference.applicationId.ifBlank { "não lido" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Versão: ${openedReference.versionName.ifBlank { "desconhecida" }} (${openedReference.versionCode})", style = MaterialTheme.typography.bodySmall)
                    Text("Origem: ${openedReference.sourceTypeLabel()}", style = MaterialTheme.typography.bodySmall)
                    Text("Arquivo: ${File(openedReference.artifactPath).name.ifBlank { "não informado" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Adicionado: ${detailsDateFormat.format(Date(openedReference.createdAt))}", style = MaterialTheme.typography.bodySmall)
                    Text("SHA-256 do APK: ${openedReference.artifactSha256.ifBlank { "não registrado" }}", style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text("SHA-256 do certificado: ${openedReference.certificateSha256.ifBlank { "não registrado" }}", style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text("Estado da assinatura: ${openedReference.signatureStatus}", style = MaterialTheme.typography.bodySmall, color = colorForStatus(openedReference.signatureStatus))
                    if (!openedFileExists) Text("A cópia privada deste APK não está disponível.", style = MaterialTheme.typography.bodySmall, color = CrimsonError)
                    if (openedReference.id != openedReferenceBase.currentReferenceId) {
                        NimatiqSecondaryButton(text = "Usar como referência", onClick = { pendingReferenceSelection = openedReferenceBase.id to openedReference.id }, modifier = Modifier.fillMaxWidth())
                    }
                    NimatiqDestructiveButton(text = "Excluir APK", onClick = { pendingDeleteReference = openedReferenceBase.id to openedReference.id }, modifier = Modifier.fillMaxWidth(), icon = Icons.Filled.Delete)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
        return
    }

    val importConfirmationBase = bases.firstOrNull { it.id == pendingImportConfirmationBaseId }
    if (importConfirmationBase != null) {
        AlertDialog(
            onDismissRequest = { pendingImportConfirmationBaseId = "" },
            title = { Text("Substituir a referência atual com um APK importado?") },
            text = { Text("O APK escolhido será copiado para este projeto e passará a ser a referência atual. A referência anterior permanecerá salva e poderá ser selecionada novamente.") },
            confirmButton = {
                TextButton(onClick = {
                    importTargetBaseId = importConfirmationBase.id
                    pendingImportConfirmationBaseId = ""
                    importPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                }) { Text("Escolher APK") }
            },
            dismissButton = { TextButton(onClick = { pendingImportConfirmationBaseId = "" }) { Text("Cancelar") }
            }
        )
    }

    val promotion = pendingPromotion
    if (promotion != null) {
        AlertDialog(
            onDismissRequest = { pendingPromotion = null },
            title = { Text("Adicionar APK compilado pelo NIMATIQ?") },
            text = { Text("Uma cópia privada será guardada nesta referência de projeto e passará a ser a atual. A build original e as referências anteriores serão preservadas.") },
            confirmButton = {
                TextButton(onClick = {
                    onPromoteBuild(promotion.first, promotion.second)
                    pendingPromotion = null
                }) { Text("Adicionar e usar como referência") }
            },
            dismissButton = { TextButton(onClick = { pendingPromotion = null }) { Text("Cancelar") } }
        )
    }
    val referenceSelection = pendingReferenceSelection
    if (referenceSelection != null) {
        AlertDialog(
            onDismissRequest = { pendingReferenceSelection = null },
            title = { Text("Usar este APK como referência atual?") },
            text = { Text("As próximas comparações deste projeto usarão o APK selecionado. As outras versões continuam guardadas no histórico.") },
            confirmButton = {
                TextButton(onClick = {
                    onSetReference(referenceSelection.first, referenceSelection.second)
                    pendingReferenceSelection = null
                }) { Text("Usar como referência") }
            },
            dismissButton = { TextButton(onClick = { pendingReferenceSelection = null }) { Text("Cancelar") }
            }
        )
    }
    val deleteTargetBase = pendingDeleteReference?.first?.let { targetBaseId -> projectBases.firstOrNull { it.id == targetBaseId } }
    val deleteTarget = pendingDeleteReference?.let { (targetBaseId, refId) ->
        baseReferences.firstOrNull { it.baseId == targetBaseId && it.id == refId }
    }
    if (deleteTarget != null && deleteTargetBase != null) {
        val deletingCurrent = deleteTarget.id == deleteTargetBase.currentReferenceId
        val fallback = baseReferences.filter { it.baseId == deleteTargetBase.id && it.id != deleteTarget.id }.maxByOrNull { it.createdAt }
        AlertDialog(
            onDismissRequest = { pendingDeleteReference = null },
            title = { Text("Excluir este APK da referência?") },
            text = {
                Text(
                    "Será removida a cópia privada e o registro de '${File(deleteTarget.artifactPath).name.ifBlank { "APK" }}'. " +
                        if (deletingCurrent) {
                            if (fallback == null) "Este é o APK atual; o projeto ficará sem APK de referência." else "Este é o APK atual; '${fallback.versionName.ifBlank { "versão ${fallback.versionCode}" }}' será promovido a referência."
                        } else "A referência atual não será alterada."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteReference(deleteTargetBase.id, deleteTarget.id)
                    pendingDeleteReference = null
                }) { Text("Excluir APK", color = CrimsonError) }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteReference = null }) { Text("Cancelar") }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            NimatiqPageHeader(
                title = "APKs de Referência",
                subtitle = "Consulte, importe e compare APKs diretamente no contexto de cada projeto.",
                eyebrow = "Referências"
            )
        }
        item {
            NimatiqCard {
                Text("Projeto de referência", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Os dados de identidade vêm do cadastro em Projetos. Os registros e APKs históricos são mantidos internamente para compatibilidade.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (bannerMessage.isNotBlank()) {
                    Text(bannerMessage, style = MaterialTheme.typography.bodySmall, color = ElectricCyan)
                    Spacer(Modifier.height(8.dp))
                }
                if (projects.isEmpty()) {
                    Text("Cadastre ou importe um projeto para começar a associar APKs de referência.", style = MaterialTheme.typography.bodyMedium)
                    NimatiqPrimaryButton(text = "Abrir Projetos", onClick = onOpenProjects, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedButton(onClick = { projectMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(project?.name ?: "Selecionar projeto", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = projectMenuExpanded, onDismissRequest = { projectMenuExpanded = false }) {
                        projects.forEach { item ->
                            DropdownMenuItem(
                                text = { Text("${item.name} • ${item.packageName.ifBlank { "application ID não definido" }}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = {
                                    selectedProjectId = item.id
                                    projectMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (project != null && base == null) {
            item {
                IdeSectionCard(title = "Preparando referências do projeto", subtitle = "Os dados existentes não serão removidos nem recriados se já houver uma associação interna.") {
                    CircularProgressIndicator()
                }
            }
        }
        if (project != null && base != null) {
            item {
                NimatiqCard(emphasized = true) {
                    Text(project.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("Application ID: ${project.packageName.ifBlank { "não definido no cadastro do projeto" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NimatiqPrimaryButton(
                        text = "Importar APK",
                        onClick = {
                            if (base.currentReferenceId.isNotBlank()) {
                                pendingImportConfirmationBaseId = base.id
                            } else {
                                importTargetBaseId = base.id
                                importPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.UploadFile
                    )
                    NimatiqSecondaryButton(
                        text = "Relatório completo",
                        onClick = { onOpenReport(base.id) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.AutoMirrored.Filled.FactCheck
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Os APKs importados ou compilados pelo NIMATIQ ficam associados a este projeto. As versões anteriores continuam disponíveis no histórico.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("APKs associados: ${baseReferences.size}", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(
                        value = apkSearchText,
                        onValueChange = { apkSearchText = it },
                        label = { Text("Buscar APK por arquivo, versão, application ID ou hash") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (baseReferences.isEmpty()) {
                item {
                    IdeSectionCard(title = "Nenhum APK associado", subtitle = "Importe um APK ou adicione uma build bem-sucedida do projeto.") {
                        Text("Depois de existir uma referência, os próximos APKs poderão ser comparados com ela.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                if (filteredReferences.isEmpty()) {
                    item {
                        IdeSectionCard(title = "Nenhum APK corresponde à busca") {
                            Text("Tente buscar por nome do arquivo, versão, application ID, status da assinatura ou trecho do SHA-256.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    item { Text("APKs associados (${filteredReferences.size}/${baseReferences.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                }
                items(filteredReferences, key = { "reference-${it.id}" }) { reference ->
                    val isCurrent = projectBases.any { it.currentReferenceId == reference.id }
                    val fileAvailable = reference.artifactPath.isNotBlank() && File(reference.artifactPath).isFile
                    NimatiqCard(modifier = Modifier.clickable { openedReferenceId = reference.id }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(File(reference.artifactPath).name.ifBlank { "APK de referência" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${reference.versionName.ifBlank { "versão desconhecida" }} (${reference.versionCode}) • ${reference.sourceTypeLabel()}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (isCurrent) StatusBadge("ATUAL", EmeraldAccent)
                        }
                        Text("${reference.applicationId.ifBlank { "application ID não lido" }} • assinatura: ${reference.signatureStatus}", style = MaterialTheme.typography.bodySmall)
                        Text("APK SHA-256: ${reference.artifactSha256.ifBlank { "não registrado" }}", style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (!fileAvailable) Text("A cópia deste APK não está mais disponível no armazenamento privado.", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                        Text("Toque para ver metadados e ações", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            val eligibleBuilds = builds
                .filter {
                    it.projectId == project.id &&
                        it.status == "SUCCESS" &&
                        it.artifactPath.endsWith(".apk", ignoreCase = true) &&
                        File(it.artifactPath).isFile
                }
                .sortedByDescending { it.timestamp }
            item {
                IdeSectionCard(
                    title = "Builds do NIMATIQ",
                    subtitle = "APKs gerados por builds bem-sucedidas deste projeto. Adicionar guarda uma cópia de referência; o artefato original não é removido."
                ) {
                    if (eligibleBuilds.isEmpty()) {
                        Text("Não há builds bem-sucedidas com APK disponível para este projeto.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Builds disponíveis: ${eligibleBuilds.size}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            items(eligibleBuilds, key = { "build-${it.id}" }) { build ->
                val duplicate = build.artifactSha256.isNotBlank() && baseReferences.any {
                    ApkCompatibility.normalizeFingerprint(it.artifactSha256) == ApkCompatibility.normalizeFingerprint(build.artifactSha256)
                }
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${build.observedVersionName.ifBlank { "versão desconhecida" }} (${build.observedVersionCode ?: "?"}) • ${build.variant}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("${build.observedApplicationId.ifBlank { "application ID não lido" }} • ${File(build.artifactPath).name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (build.verificationMessage.isNotBlank()) Text(build.verificationMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (duplicate) {
                            StatusBadge("JÁ ADICIONADO", AmberWarning)
                        } else {
                            NimatiqQuietButton(text = "Adicionar APK", onClick = { pendingPromotion = base.id to build.id })
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppBaseReportScreen(
    base: AppBaseEntity?,
    project: ProjectEntity?,
    references: List<ApkReferenceEntity>,
    builds: List<BuildRecordEntity>,
    keystore: KeystoreProfileEntity?,
    reportState: AppBaseProjectAnalysisState,
    onBack: () -> Unit,
    onAnalyze: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(base?.id) { base?.id?.let { onAnalyze(it, false) } }
    val analysis = reportState.analysis.takeIf { reportState.baseId == base?.id }
    val baseReferences = references.filter { it.baseId == base?.id }.sortedByDescending { it.createdAt }
    val currentReference = baseReferences.firstOrNull { it.id == base?.currentReferenceId }
    val projectBuilds = builds.filter { it.projectId == project?.id }.sortedByDescending { it.timestamp }
    val buildDateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val identities = buildList {
        base?.expectedApplicationId?.takeIf { it.isNotBlank() }?.let { add("ID esperado na base" to it) }
        project?.packageName?.takeIf { it.isNotBlank() }?.let { add("ID salvo no projeto" to it) }
        analysis?.packageName?.takeIf { it.isNotBlank() }?.let { add("ID lido dos arquivos" to it) }
        baseReferences.forEach { ref -> ref.applicationId.takeIf { it.isNotBlank() }?.let { add("APK ${ref.versionName.ifBlank { "sem versão" }}" to it) } }
        projectBuilds.forEach { build -> build.observedApplicationId.takeIf { it.isNotBlank() }?.let { add("Build ${build.observedVersionName.ifBlank { "sem versão" }}" to it) } }
    }
    val distinctApplicationIds = identities.map { it.second }.distinct()
    val identityAmbiguity = distinctApplicationIds.size > 1
    val certificateComparison = if (currentReference != null && keystore != null) {
        val apkCert = ApkCompatibility.normalizeFingerprint(currentReference.certificateSha256)
        val keyCert = ApkCompatibility.normalizeFingerprint(keystore.sha256Fingerprint)
        when {
            apkCert.isBlank() || apkCert == "-" || keyCert.isBlank() -> "Não há fingerprints suficientes para comparar o APK e a KeyStore."
            apkCert == keyCert -> "O certificado registrado no APK atual coincide com a impressão digital da KeyStore associada. A assinatura do APK ainda depende do status de verificação exibido."
            else -> "A impressão digital do certificado do APK atual difere da KeyStore associada. Confira se a chave vinculada é a esperada para este aplicativo."
        }
    } else if (keystore == null) "Nenhuma KeyStore está associada a esta base." else "Não há APK atual para comparar com a KeyStore."
    val referenceComparisons = if (currentReference == null) emptyList() else {
        baseReferences.filterNot { it.id == currentReference.id }.map { candidate ->
            candidate to ApkCompatibility.compare(currentReference.toSnapshot(), candidate.toSnapshot())
        }
    }
    val duplicateHashes = baseReferences
        .filter { it.artifactSha256.isNotBlank() }
        .groupBy { ApkCompatibility.normalizeFingerprint(it.artifactSha256) }
        .filter { it.value.size > 1 }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            NimatiqPageHeader(
                title = "Relatório completo",
                subtitle = base?.let {
                    val current = currentReference
                    "${it.name} • ${project?.name ?: "projeto não encontrado"} • " +
                        "${current?.versionName?.ifBlank { "versão desconhecida" } ?: "sem versão"} (${current?.versionCode ?: "—"}) • " +
                        "SHA-256 ${current?.artifactSha256?.takeIf { hash -> hash.isNotBlank() } ?: "não registrado"}"
                } ?: "A base selecionada não está disponível.",
                eyebrow = "Análise da base"
            )
        }
        item {
            NimatiqCard {
                Text("Relatório completo da base", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NimatiqSecondaryButton(text = "Voltar aos APKs", onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack)
                    if (base != null) NimatiqPrimaryButton(text = "Analisar novamente", onClick = { onAnalyze(base.id, true) })
                }
                Text("O relatório lê o projeto e os registros locais, e compara cada APK com a referência atual. Alertas são diagnósticos; não bloqueiam builds.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (base == null) {
            item { IdeSectionCard(title = "Base indisponível") { Text("Volte para a lista de bases e abra um item existente.") } }
        } else {
            if (reportState.baseId == base.id && reportState.isAnalyzing) {
                item {
                    IdeSectionCard(title = "Analisando arquivos do projeto") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text("Lendo configurações Gradle e identificando possíveis diferenças…")
                        }
                    }
                }
            }
            if (reportState.baseId == base.id && reportState.errorMessage.isNotBlank()) {
                item { IdeSectionCard(title = "Análise do projeto indisponível") { Text(reportState.errorMessage, color = CrimsonError) } }
            }
            item {
                IdeSectionCard(title = "Identidade e consistência do projeto") {
                    Text("Base: ${base.name} • projeto ID: ${base.projectId}", style = MaterialTheme.typography.bodySmall)
                    Text("Application ID esperado na base: ${base.expectedApplicationId.ifBlank { "não definido" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Application ID salvo no banco do projeto: ${project?.packageName ?: "projeto ausente"}", style = MaterialTheme.typography.bodySmall)
                    if (analysis != null) {
                        Text("Application ID lido dos arquivos atuais: ${analysis.packageName}", style = MaterialTheme.typography.bodySmall)
                        val dbPackage = project?.packageName.orEmpty()
                        if (dbPackage.isNotBlank() && dbPackage != analysis.packageName) {
                            StatusBadge("DIVERGÊNCIA: BANCO × ARQUIVOS", AmberWarning)
                            Text("O cadastro do projeto e os arquivos Gradle atuais informam application IDs diferentes. A análise não atualizou o cadastro automaticamente.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (identityAmbiguity) {
                        Spacer(Modifier.height(4.dp))
                        StatusBadge("POSSÍVEL AMBIGUIDADE", AmberWarning)
                        Text("Foram encontrados valores diferentes de application ID entre base, projeto, arquivos, builds ou APKs. Confira a lista abaixo antes de tratar essas versões como o mesmo aplicativo.", style = MaterialTheme.typography.bodySmall)
                    } else if (identities.isNotEmpty()) {
                        StatusBadge("IDENTIDADE CONSISTENTE", EmeraldAccent)
                    }
                    identities.distinctBy { it.second }.forEach { (source, value) ->
                        Text("$source: $value", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (analysis != null) {
                item {
                    IdeSectionCard(title = "Análise dos arquivos do projeto") {
                        Text("Tipo identificado: ${analysis.projectType.label}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Versão: ${analysis.versionName} (${analysis.versionCode}) • compileSdk ${analysis.compileSdk} • minSdk ${analysis.minSdk} • targetSdk ${analysis.targetSdk}", style = MaterialTheme.typography.bodySmall)
                        Text("Gradle ${analysis.gradleVersion} • AGP ${analysis.agpVersion} • Kotlin ${analysis.kotlinVersion} • Java ${analysis.javaCompatibility}", style = MaterialTheme.typography.bodySmall)
                        Text("Módulos: ${analysis.detectedModules.joinToString().ifBlank { "não detectados" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Build types: ${analysis.buildTypes.joinToString()} • flavors: ${analysis.productFlavors.joinToString().ifBlank { "nenhum detectado" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Gradle Wrapper: ${if (analysis.hasGradleWrapper) "presente" else "ausente"} • assinatura release: ${if (analysis.hasSigningConfig) "configurada" else "não detectada"}", style = MaterialTheme.typography.bodySmall)
                        if (analysis.compatibilityIssues.isEmpty()) {
                            StatusBadge("SEM ALERTAS DO ANALISADOR", EmeraldAccent)
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Text("Pontos identificados", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            analysis.compatibilityIssues.forEach { issue ->
                                val color = when (issue.severity) {
                                    IssueSeverity.ERROR -> CrimsonError
                                    IssueSeverity.WARNING -> AmberWarning
                                    IssueSeverity.INFO -> ElectricCyan
                                }
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("${issue.severity.name}: ${issue.title}", color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                        Text(issue.description, style = MaterialTheme.typography.bodySmall)
                                        if (issue.suggestedAction.isNotBlank()) Text("Sugestão: ${issue.suggestedAction}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                IdeSectionCard(title = "Referência atual e KeyStore") {
                    if (currentReference == null) {
                        StatusBadge("SEM REFERÊNCIA ATUAL", AmberWarning)
                        Text("Adicione um APK em Referências para iniciar comparações.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        StatusBadge("APK ATUAL • ${currentReference.signatureStatus}", colorForStatus(currentReference.signatureStatus))
                        if (currentReference.signatureStatus.uppercase() in setOf("INVALID", "UNSIGNED", "ERROR", "FAILED", "NOT_VERIFIED", "UNVERIFIED", "UNKNOWN")) {
                            StatusBadge("VERIFIQUE A ASSINATURA DO APK", AmberWarning)
                            Text("O estado registrado da assinatura exige conferência; uma KeyStore vinculada, por si só, não comprova que este APK foi assinado por ela.", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                        }
                        Text("${currentReference.applicationId} • ${currentReference.versionName} (${currentReference.versionCode})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Fonte: ${currentReference.sourceTypeLabel()} • arquivo: ${File(currentReference.artifactPath).name.ifBlank { "não informado" }}", style = MaterialTheme.typography.bodySmall)
                        Text("APK SHA-256: ${currentReference.artifactSha256.ifBlank { "não registrado" }}", style = MaterialTheme.typography.labelSmall)
                        if (currentReference.artifactPath.isNotBlank() && !File(currentReference.artifactPath).isFile) {
                            Text("A cópia de referência não foi encontrada no armazenamento privado.", color = CrimsonError, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("KeyStore: ${keystore?.aliasLabel ?: "não associada"}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    if (keystore != null) {
                        Text("Tipo: ${keystore.storeType} • alias: ${keystore.keyAlias}", style = MaterialTheme.typography.bodySmall)
                        Text("Certificado SHA-256: ${keystore.sha256Fingerprint.ifBlank { "não registrado" }}", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(certificateComparison, style = MaterialTheme.typography.bodySmall, color = if (certificateComparison.startsWith("A impressão digital")) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            item {
                IdeSectionCard(title = "Comparação entre APKs desta base", subtitle = "Cada versão histórica abaixo é comparada à referência atual da mesma base.") {
                    if (baseReferences.isEmpty()) {
                        Text("Nenhum APK foi adicionado.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Total: ${baseReferences.size} APK(s)", style = MaterialTheme.typography.labelMedium)
                        if (referenceComparisons.isEmpty() && currentReference != null) Text("Ainda não há outra versão para comparar com a atual.", style = MaterialTheme.typography.bodySmall)
                        if (duplicateHashes.isNotEmpty()) {
                            StatusBadge("DUPLICIDADE DE ARQUIVO", AmberWarning)
                            Text("${duplicateHashes.values.sumOf { it.size }} registros compartilham o mesmo hash de conteúdo.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            items(referenceComparisons, key = { "comparison-${it.first.id}" }) { (candidate, comparison) ->
                NimatiqCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${candidate.versionName.ifBlank { "versão desconhecida" }} (${candidate.versionCode}) • ${candidate.sourceTypeLabel()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(candidate.applicationId.ifBlank { "application ID não lido" }, style = MaterialTheme.typography.bodySmall)
                        }
                        StatusBadge(comparison.status, colorForStatus(comparison.status))
                    }
                    Text(comparison.message, style = MaterialTheme.typography.bodySmall)
                    Text("APK SHA-256: ${candidate.artifactSha256.ifBlank { "não registrado" }}", style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!File(candidate.artifactPath).isFile) Text("Cópia do APK indisponível.", style = MaterialTheme.typography.labelSmall, color = CrimsonError)
                }
            }

            item {
                IdeSectionCard(title = "Histórico de builds do projeto", subtitle = "Os registros são preservados mesmo se uma base for removida.") {
                    if (projectBuilds.isEmpty()) Text("Nenhuma build registrada para este projeto.", style = MaterialTheme.typography.bodySmall)
                    else Text("Exibindo as ${projectBuilds.size.coerceAtMost(12)} builds mais recentes de ${projectBuilds.size}.", style = MaterialTheme.typography.labelMedium)
                }
            }
            items(projectBuilds.take(12), key = { "report-build-${it.id}" }) { build ->
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${build.status} • ${build.variant} • ${buildDateFormat.format(Date(build.timestamp))}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            StatusBadge(build.verificationStatus, colorForStatus(build.verificationStatus))
                        }
                        Text("${build.observedApplicationId.ifBlank { "application ID não lido" }} • ${build.observedVersionName.ifBlank { "versão desconhecida" }} (${build.observedVersionCode ?: "?"})", style = MaterialTheme.typography.bodySmall)
                        if (build.verificationMessage.isNotBlank()) Text(build.verificationMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

private fun ApkReferenceEntity.toSnapshot() = ApkArtifactSnapshot(
    applicationId = applicationId,
    versionName = versionName,
    versionCode = versionCode,
    certificateSha256 = certificateSha256,
    artifactSha256 = artifactSha256,
    signatureStatus = signatureStatus
)

private fun ApkReferenceEntity.sourceTypeLabel(): String = when (sourceType) {
    "BUILD_RECORD" -> "Build do NIMATIQ"
    "IMPORTED_APK" -> "APK importado"
    else -> sourceType
}

private fun colorForStatus(status: String) = when (status.uppercase()) {
    "COMPATIBLE", "VALID", "SUCCESS", "IDENTIDADE CONSISTENTE" -> EmeraldAccent
    "WARNING", "NOT_VERIFIED", "UNVERIFIED", "UNKNOWN", "NO_REFERENCE" -> AmberWarning
    "INVALID", "UNSIGNED", "ERROR", "FAILED" -> CrimsonError
    else -> ElectricCyan
}
