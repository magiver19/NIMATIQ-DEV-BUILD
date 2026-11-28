package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.KeystoreProfileEntity
import com.example.data.local.AppBaseEntity
import com.example.data.local.ProjectEntity
import com.example.engine.GitHubRepoDto
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ActionFeedbackBanner
import com.example.ui.components.ActionFeedbackTone
import com.example.ui.components.IdeSectionCard
import com.example.ui.components.MonospaceCodeBox
import com.example.ui.components.NimatiqCard
import com.example.ui.components.NimatiqDestructiveButton
import com.example.ui.components.NimatiqPrimaryButton
import com.example.ui.components.NimatiqPageHeader
import com.example.ui.components.NimatiqQuietButton
import com.example.ui.components.NimatiqSecondaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.components.rememberButtonPressFeedback
import com.example.ui.components.formatBytes
import com.example.ui.state.KeystoreAndGitHubUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeystoreManagerScreen(
    keystores: List<KeystoreProfileEntity>,
    appBases: List<AppBaseEntity>,
    projects: List<ProjectEntity>,
    activeProject: ProjectEntity?,
    state: KeystoreAndGitHubUiState,
    confirmDestructive: Boolean,
    onCreateKeystore: (String, String, String, String, String, String, String, String, Int, String) -> Unit,
    onImportKeystore: (Uri, String, String, String, String, String, String) -> Unit,
    onInspectProfile: (KeystoreProfileEntity) -> Unit,
    onBindToProject: (String, String) -> Unit,
    onUnbindFromProject: (String, String) -> Unit,
    onBindToBase: (String, String) -> Unit,
    onUnbindFromBase: (String) -> Unit,
    onExportBackup: (KeystoreProfileEntity, Uri, Context) -> Unit,
    onInspectApkUri: (Uri, Context) -> Unit,
    onDeleteProfile: (KeystoreProfileEntity) -> Unit,
    onUpdateOrganization: (KeystoreProfileEntity, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var importUriPending by remember { mutableStateOf<Uri?>(null) }
    var backupTargetProfile by remember { mutableStateOf<KeystoreProfileEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<KeystoreProfileEntity?>(null) }
    var organizationTarget by remember { mutableStateOf<KeystoreProfileEntity?>(null) }
    var searchText by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("Todos") }
    var usageFilter by remember { mutableStateOf("Todos") }
    var categoryFilter by remember { mutableStateOf("Todas") }
    var baseFilter by remember { mutableStateOf("TODAS") }
    var showFilters by remember { mutableStateOf(false) }
    var baseMenuProfileId by remember { mutableStateOf("") }
    var openedProfileId by rememberSaveable { mutableStateOf("") }
    var categoryInput by remember { mutableStateOf("") }
    var usageInput by remember { mutableStateOf("UNSPECIFIED") }

    val categories = keystores.mapNotNull { it.category.trim().takeIf { value -> value.isNotBlank() } }.distinct().sorted()
    val filteredKeystores = keystores.filter { profile ->
        val queryMatches = searchText.isBlank() || listOf(
            profile.aliasLabel, profile.keyAlias, profile.subjectDn, profile.storeType,
            profile.sha256Fingerprint, profile.category, profile.usageType
        ).any { it.contains(searchText, ignoreCase = true) }
        val typeMatches = typeFilter == "Todos" || profile.storeType.equals(typeFilter, ignoreCase = true)
        val usageMatches = usageFilter == "Todos" || profile.usageType == usageFilter
        val categoryMatches = when (categoryFilter) {
            "Todas" -> true
            "Sem categoria" -> profile.category.isBlank()
            else -> profile.category.equals(categoryFilter, ignoreCase = true)
        }
        val linkedBaseIds = appBases.filter { it.boundKeystoreId == profile.id }.map { it.id }.toSet()
        val effectiveBaseIds = linkedBaseIds + profile.boundAppBaseId.takeIf { it.isNotBlank() }.orEmpty()
        val baseMatches = when (baseFilter) {
            "TODAS" -> true
            "SEM_BASE" -> effectiveBaseIds.none { it.isNotBlank() }
            else -> baseFilter in effectiveBaseIds
        }
        queryMatches && typeMatches && usageMatches && categoryMatches && baseMatches
    }
    val activeFilterSummary = listOfNotNull(
        searchText.takeIf { it.isNotBlank() }?.let { "Busca: \"$it\"" },
        typeFilter.takeIf { it != "Todos" }?.let { "Tipo: $it" },
        usageFilter.takeIf { it != "Todos" }?.let { "Finalidade: $it" },
        categoryFilter.takeIf { it != "Todas" }?.let { "Categoria: $it" },
        baseFilter.takeIf { it != "TODAS" }?.let { selectedBase ->
            "Base: ${when (selectedBase) {
                "SEM_BASE" -> "Sem base"
                else -> appBases.firstOrNull { it.id == selectedBase }?.name ?: "Base selecionada"
            }}"
        }
    )

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUriPending = uri
    }
    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onInspectApkUri(uri, context)
    }
    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-pkcs12")) { uri ->
        val profile = backupTargetProfile
        if (uri != null && profile != null) {
            onExportBackup(profile, uri, context)
        }
        backupTargetProfile = null
    }

    val openedProfile = keystores.firstOrNull { it.id == openedProfileId }
    BackHandler(enabled = openedProfile != null) { openedProfileId = "" }
    if (openedProfile != null) {
        val linkedBase = appBases.firstOrNull { it.boundKeystoreId == openedProfile.id }
            ?: appBases.firstOrNull { it.id == openedProfile.boundAppBaseId }
        val linkedProject = projects.firstOrNull { it.boundKeystoreId == openedProfile.id }
            ?: projects.firstOrNull { it.id == openedProfile.boundProjectId }
        val eligibleBases = appBases.filter { base ->
            val usedByOtherProfile = keystores.any { other ->
                other.id != openedProfile.id && (other.boundAppBaseId == base.id || base.boundKeystoreId == other.id)
            }
            val compatibleProject = linkedProject == null || base.projectId == linkedProject.id
            !usedByOtherProfile && compatibleProject && (base.boundKeystoreId.isBlank() || base.boundKeystoreId == openedProfile.id)
        }
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item {
                NimatiqPageHeader(
                    title = openedProfile.aliasLabel,
                    subtitle = "${openedProfile.storeType} • Alias ${openedProfile.keyAlias} • válida até ${openedProfile.validUntil}",
                    eyebrow = "Keystore • Perfil"
                )
            }
            item { NimatiqQuietButton(text = "Voltar à lista de Keystores", onClick = { openedProfileId = "" }) }
            item {
                NimatiqCard(emphasized = true) {
                    Text("Identidade", style = MaterialTheme.typography.titleMedium)
                    Text("Perfil: ${openedProfile.aliasLabel}", style = MaterialTheme.typography.bodyMedium)
                    Text("Arquivo: ${openedProfile.keystorePath.substringAfterLast('/')}", style = MaterialTheme.typography.bodySmall)
                    Text("Tipo: ${openedProfile.storeType} • Alias: ${openedProfile.keyAlias}", style = MaterialTheme.typography.bodySmall)
                    Text("Sujeito: ${openedProfile.subjectDn}", style = MaterialTheme.typography.bodySmall)
                    Text("Validade: ${openedProfile.validUntil}", style = MaterialTheme.typography.bodySmall)
                    Text("Categoria: ${openedProfile.category.ifBlank { "Sem categoria" }} • Finalidade: ${openedProfile.usageType}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Text("Fingerprints", style = MaterialTheme.typography.titleSmall)
                    Text("SHA-256", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(openedProfile.sha256Fingerprint, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, color = ElectricCyan)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NimatiqSecondaryButton(text = "Copiar SHA-256", onClick = { clipboard.setText(AnnotatedString(openedProfile.sha256Fingerprint)) })
                        NimatiqSecondaryButton(text = "Categorizar", onClick = {
                            organizationTarget = openedProfile
                            categoryInput = openedProfile.category
                            usageInput = openedProfile.usageType
                        })
                        NimatiqSecondaryButton(text = "Inspecionar certificado", onClick = { onInspectProfile(openedProfile) })
                        NimatiqSecondaryButton(text = "Backup", onClick = {
                            backupTargetProfile = openedProfile
                            backupSaver.launch("${openedProfile.aliasLabel}.p12")
                        })
                        NimatiqDestructiveButton(
                            text = "Excluir Keystore",
                            onClick = { if (confirmDestructive) pendingDelete = openedProfile else onDeleteProfile(openedProfile) },
                            icon = Icons.Filled.Delete
                        )
                    }
                    NimatiqSecondaryButton(
                        text = "Copiar signingConfigs",
                        onClick = {
                            val snippet = """
                                signingConfigs {
                                    create("release") {
                                        storeFile = file(System.getenv("NIMATIQ_KEYSTORE_PATH") ?: "${openedProfile.keystorePath.substringAfterLast('/')}")
                                        storeType = "${openedProfile.storeType}"
                                        storePassword = System.getenv("NIMATIQ_STORE_PASS")
                                        keyAlias = "${openedProfile.keyAlias}"
                                        keyPassword = System.getenv("NIMATIQ_KEY_PASS")
                                    }
                                }
                            """.trimIndent()
                            clipboard.setText(AnnotatedString(snippet))
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Vínculos", style = MaterialTheme.typography.titleSmall)
                    Text("Projeto de assinatura: ${linkedProject?.name ?: "não vinculado"}", style = MaterialTheme.typography.bodySmall)
                    Text("Base de referência: ${linkedBase?.name ?: "não vinculada"}", style = MaterialTheme.typography.bodySmall)
                    if (activeProject != null) {
                        if (linkedProject?.id == activeProject.id) {
                            NimatiqQuietButton(text = "Desvincular do projeto ${activeProject.name}", onClick = { onUnbindFromProject(openedProfile.id, activeProject.id) })
                        } else {
                            NimatiqSecondaryButton(text = "Vincular ao projeto ${activeProject.name}", onClick = { onBindToProject(openedProfile.id, activeProject.id) })
                        }
                    }
                    NimatiqSecondaryButton(
                        text = linkedBase?.let { "Base: ${it.name} • alterar vínculo" } ?: "Vincular a uma base de referência",
                        onClick = { baseMenuProfileId = openedProfile.id },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = baseMenuProfileId == openedProfile.id, onDismissRequest = { baseMenuProfileId = "" }) {
                        if (eligibleBases.isEmpty()) {
                            DropdownMenuItem(text = { Text("Nenhuma base disponível para este vínculo") }, onClick = { baseMenuProfileId = "" }, enabled = false)
                        } else eligibleBases.forEach { base ->
                            val projectName = projects.firstOrNull { it.id == base.projectId }?.name ?: "Projeto não encontrado"
                            DropdownMenuItem(
                                text = { Text("${base.name} • $projectName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = { onBindToBase(base.id, openedProfile.id); baseMenuProfileId = "" }
                            )
                        }
                    }
                    if (linkedBase != null) NimatiqQuietButton(text = "Desvincular da base ${linkedBase.name}", onClick = { onUnbindFromBase(linkedBase.id) })
                    Text(
                        "Projeto de assinatura e base de referência são vínculos distintos. A exclusividade por base é validada e qualquer alteração feita aqui também aparece em Referências.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val inspected = state.inspectedKeystore?.takeIf { it.primaryAlias == openedProfile.keyAlias && it.storeType == openedProfile.storeType }
                    if (inspected != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("Certificado inspecionado", style = MaterialTheme.typography.titleSmall)
                        MonospaceCodeBox(
                            text = "Aliases: ${inspected.aliases.joinToString()}\nSubject: ${inspected.subjectDn}\nSerial: ${inspected.serialHex}\nSHA-256: ${inspected.sha256}\nSHA-1: ${inspected.sha1}\nMD5: ${inspected.md5}"
                        )
                    }
                    Text("Mantenha um backup seguro. Excluir este perfil remove o arquivo local e não é reversível sem outra cópia.", style = MaterialTheme.typography.labelSmall, color = AmberWarning)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    } else {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            IdeSectionCard(
                title = "Keystore • Assinaturas",
                subtitle = state.keystoreStatusMessage.ifBlank { "Cofre local protegido pelo Android Keystore AES-256-GCM" },
                icon = Icons.Filled.Lock
            ) {
                Text(
                    "Privacidade: arquivos e credenciais permanecem no armazenamento local protegido do dispositivo. Nada é enviado ao GitHub ao criar, importar ou vincular uma keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NimatiqCard(modifier = Modifier.weight(1f)) {
                        Text("Criar", style = MaterialTheme.typography.titleSmall)
                        Text("Nova identidade de assinatura PKCS12", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        NimatiqPrimaryButton(
                            text = "Criar Keystore",
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.fillMaxWidth().testTag("keystore_create_button"),
                            icon = Icons.Filled.Add
                        )
                    }
                    NimatiqCard(modifier = Modifier.weight(1f)) {
                        Text("Importar", style = MaterialTheme.typography.titleSmall)
                        Text("Adicionar uma keystore existente", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        NimatiqSecondaryButton(
                            text = "Importar Keystore",
                            onClick = { importPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth().testTag("keystore_import_button"),
                            icon = Icons.Filled.UploadFile
                        )
                    }
                    NimatiqSecondaryButton(
                        text = "Verificar APK",
                        onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                        modifier = Modifier.testTag("keystore_verify_apk_button"),
                        icon = Icons.Filled.VerifiedUser
                    )
                }
                if (state.isKeystoreBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    label = { Text("Buscar nome, alias, certificado ou categoria") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "O alias identifica uma chave dentro da keystore; ele não costuma ser extraído diretamente do APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showFilters = !showFilters },
                        modifier = Modifier.weight(1f).testTag("keystore_filters_toggle")
                    ) {
                        Text(if (showFilters) "Ocultar filtros" else if (activeFilterSummary.isEmpty()) "Filtros" else "Filtros (${activeFilterSummary.size})")
                    }
                    if (activeFilterSummary.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                searchText = ""
                                typeFilter = "Todos"
                                usageFilter = "Todos"
                                categoryFilter = "Todas"
                                baseFilter = "TODAS"
                            },
                            modifier = Modifier.testTag("keystore_filters_clear")
                        ) {
                            Text("Limpar")
                        }
                    }
                }
                if (activeFilterSummary.isNotEmpty()) {
                    Text(
                        text = "Ativos: ${activeFilterSummary.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showFilters) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Refinar keystores", style = MaterialTheme.typography.titleSmall)
                            Text("Tipo de keystore", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf("Todos", "PKCS12", "JKS", "BKS").forEach { value ->
                                    FilterChip(selected = typeFilter == value, onClick = { typeFilter = value }, label = { Text(value) })
                                }
                            }
                            Text("Finalidade", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf("Todos", "RELEASE", "DEBUG", "TEST", "UNSPECIFIED").forEach { value ->
                                    FilterChip(selected = usageFilter == value, onClick = { usageFilter = value }, label = { Text(value) })
                                }
                            }
                            Text("Categoria", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                (listOf("Todas", "Sem categoria") + categories).distinct().forEach { value ->
                                    FilterChip(selected = categoryFilter == value, onClick = { categoryFilter = value }, label = { Text(value) })
                                }
                            }
                            Text("Base associada", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                (listOf("TODAS" to "Todas", "SEM_BASE" to "Sem base") + appBases.map { it.id to it.name }).forEach { (id, label) ->
                                    FilterChip(selected = baseFilter == id, onClick = { baseFilter = id }, label = { Text(label) })
                                }
                            }
                        }
                    }
                }
                Text("Resultados: ${filteredKeystores.size} de ${keystores.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // APK Inspection Result
        val apk = state.inspectedApk
        if (apk != null) {
            item {
                IdeSectionCard(
                    title = "Verificação de APK • ${apk.fileName}",
                    subtitle = apk.signingSchemeSummary
                ) {
                    StatusBadge(
                        label = if (apk.isSigned) "ASSINATURA VÁLIDA" else "NÃO ASSINADO",
                        color = if (apk.isSigned) EmeraldAccent else CrimsonError
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    MonospaceCodeBox(
                        text = """
                        Package: ${apk.packageName}
                        Version: ${apk.versionName} (${apk.versionCode}) | minSdk=${apk.minSdk} targetSdk=${apk.targetSdk}
                        Subject: ${apk.certSubjectDn}
                        SHA-256: ${apk.certSha256}
                        SHA-1:   ${apk.certSha1}
                        """.trimIndent()
                    )
                }
            }
        }

        // Certificate Inspection Result
        val cert = state.inspectedKeystore
        if (cert != null) {
            item {
                IdeSectionCard(
                    title = "Certificado Inspecionado (${cert.storeType})",
                    subtitle = "Alias: ${cert.primaryAlias} • Válido até ${cert.validUntil}"
                ) {
                    MonospaceCodeBox(
                        text = """
                        Aliases: ${cert.aliases.joinToString()}
                        Subject: ${cert.subjectDn}
                        Serial:  ${cert.serialHex}
                        SHA-256: ${cert.sha256}
                        SHA-1:   ${cert.sha1}
                        MD5:     ${cert.md5}
                        """.trimIndent()
                    )
                }
            }
        }

        if (filteredKeystores.isEmpty()) {
            item {
                Text(
                    if (keystores.isEmpty()) "Nenhuma keystore cadastrada." else "Nenhuma keystore corresponde aos filtros atuais.",
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // One compact, selectable row per profile; all management actions live in its internal page.
        items(filteredKeystores, key = { it.id }) { profile ->
            val boundBase = appBases.firstOrNull { it.boundKeystoreId == profile.id }
                ?: appBases.firstOrNull { it.id == profile.boundAppBaseId }
            val boundProject = projects.firstOrNull { it.boundKeystoreId == profile.id }
                ?: projects.firstOrNull { it.id == profile.boundProjectId }
            NimatiqCard(
                modifier = Modifier.clickable { openedProfileId = profile.id },
                emphasized = activeProject?.boundKeystoreId == profile.id
            ) {
                Text(profile.aliasLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text("${profile.storeType} • Alias ${profile.keyAlias} • ${profile.validUntil}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${boundProject?.name?.let { "Projeto: $it" } ?: "Projeto sem vínculo"} • ${boundBase?.name?.let { "Base: $it" } ?: "Base sem vínculo"}", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusBadge(if (boundProject != null) "PROJETO VINCULADO" else "SEM PROJETO", if (boundProject != null) ElectricCyan else AmberWarning)
                    StatusBadge(if (boundBase != null) "BASE VINCULADA" else "SEM BASE", if (boundBase != null) EmeraldAccent else AmberWarning)
                }
                Text("Toque para abrir informações, vínculos e ações deste perfil", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    }

    if (showCreateDialog) {
        CreateKeystoreDialog(
            activeProjectId = activeProject?.id.orEmpty(),
            onDismiss = { showCreateDialog = false },
            onCreate = { label, fileName, alias, sp, kp, cn, org, c, years, projId ->
                showCreateDialog = false
                onCreateKeystore(label, fileName, alias, sp, kp, cn, org, c, years, projId)
            }
        )
    }

    val uriToImport = importUriPending
    if (uriToImport != null) {
        ImportKeystoreDialog(
            activeProjectId = activeProject?.id.orEmpty(),
            onDismiss = { importUriPending = null },
            onImport = { label, fileName, sp, kp, alias, projId ->
                importUriPending = null
                onImportKeystore(uriToImport, fileName, label, sp, kp, alias, projId)
            }
        )
    }

    val delProf = pendingDelete
    if (delProf != null) {
        ConfirmDestructiveDialog(
            title = "Excluir Keystore",
            message = "Remover o arquivo de chave '${delProf.aliasLabel}'? Certifique-se de possuir backup se for uma chave de publicação.",
            onConfirm = {
                pendingDelete = null
                onDeleteProfile(delProf)
            },
            onDismiss = { pendingDelete = null }
        )
    }
    val orgProfile = organizationTarget
    if (orgProfile != null) {
        AlertDialog(
            onDismissRequest = { organizationTarget = null },
            title = { Text("Organizar keystore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = categoryInput,
                        onValueChange = { categoryInput = it },
                        label = { Text("Categoria (ex.: Esporte, Produção)") },
                        singleLine = true
                    )
                    Text("Finalidade", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("RELEASE", "DEBUG", "TEST", "UNSPECIFIED").forEach { value ->
                            FilterChip(selected = usageInput == value, onClick = { usageInput = value }, label = { Text(value) })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateOrganization(orgProfile, categoryInput.trim(), usageInput)
                    organizationTarget = null
                }) { Text("Salvar classificação") }
            },
            dismissButton = { TextButton(onClick = { organizationTarget = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun CreateKeystoreDialog(
    activeProjectId: String,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, String, String, String, Int, String) -> Unit
) {
    var label by remember { mutableStateOf("Release Key") }
    var fileName by remember { mutableStateOf("release_key.p12") }
    var alias by remember { mutableStateOf("upload") }
    var storePass by remember { mutableStateOf("") }
    var keyPass by remember { mutableStateOf("") }
    var cn by remember { mutableStateOf("Nimatiq Developer") }
    var org by remember { mutableStateOf("Nimatiq Studio") }
    var country by remember { mutableStateOf("BR") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Criar Nova Keystore PKCS12") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Nome do Perfil") }, singleLine = true)
                OutlinedTextField(value = fileName, onValueChange = { fileName = it }, label = { Text("Arquivo (.p12)") }, singleLine = true)
                OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text("Key Alias") }, singleLine = true)
                OutlinedTextField(
                    value = storePass,
                    onValueChange = { storePass = it },
                    label = { Text("Store Password (mín. 6 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = keyPass,
                    onValueChange = { keyPass = it },
                    label = { Text("Key Password (vazio = igual Store)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(value = cn, onValueChange = { cn = it }, label = { Text("CN (Nome Comum)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = org, onValueChange = { org = it }, label = { Text("Organização") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("País") }, singleLine = true, modifier = Modifier.width(72.dp))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = storePass.length >= 6 && alias.isNotBlank(),
                onClick = {
                    onCreate(label, fileName, alias, storePass, keyPass.ifBlank { storePass }, cn, org, country, 25, activeProjectId)
                }
            ) { Text("Gerar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ImportKeystoreDialog(
    activeProjectId: String,
    onDismiss: () -> Unit,
    onImport: (String, String, String, String, String, String) -> Unit
) {
    var label by remember { mutableStateOf("Imported Key") }
    var fileName by remember { mutableStateOf("imported_${System.currentTimeMillis() % 1000}.p12") }
    var storePass by remember { mutableStateOf("") }
    var keyPass by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Desbloquear Keystore Importada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Nome do Perfil") }, singleLine = true)
                OutlinedTextField(value = fileName, onValueChange = { fileName = it }, label = { Text("Nome no cofre") }, singleLine = true)
                OutlinedTextField(
                    value = storePass,
                    onValueChange = { storePass = it },
                    label = { Text("Store Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = keyPass,
                    onValueChange = { keyPass = it },
                    label = { Text("Key Password (opcional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text("Alias (opcional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onImport(label, fileName, storePass, keyPass, alias, activeProjectId) }) {
                Text("Importar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GitHubScreen(
    state: KeystoreAndGitHubUiState,
    activeProject: ProjectEntity?,
    onConnectToken: (String) -> Unit,
    onDisconnect: () -> Unit,
    onSelectRepo: (GitHubRepoDto) -> Unit,
    onSelectBranch: (GitHubRepoDto, String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onCloneRepo: () -> Unit,
    onPushWorkflow: (String, Boolean) -> Unit,
    onUpdateSigningSecretNames: (String, String, String, String) -> Unit,
    onTriggerWorkflow: (Long, String) -> Unit,
    onLoadRunArtifacts: (Long) -> Unit,
    onDownloadArtifact: (String, Uri, Context) -> Unit,
    onCreateRepository: (String, String, Boolean, Boolean, String?, String?) -> Unit,
    onUpdateRepositoryMetadata: (String, String, Boolean) -> Unit,
    onPublishProject: (ProjectEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var patInput by remember { mutableStateOf("") }
    var newBranchInput by remember { mutableStateOf("") }
    var repoSearch by remember { mutableStateOf("") }
    var wfTask by remember { mutableStateOf("assembleRelease") }
    var pendingArtifactUrl by remember { mutableStateOf<String?>(null) }
    var secretB64Input by remember(state.secretKeystoreB64Name) { mutableStateOf(state.secretKeystoreB64Name) }
    var secretStorePassInput by remember(state.secretStorePassName) { mutableStateOf(state.secretStorePassName) }
    var secretAliasInput by remember(state.secretKeyAliasName) { mutableStateOf(state.secretKeyAliasName) }
    var secretKeyPassInput by remember(state.secretKeyPassName) { mutableStateOf(state.secretKeyPassName) }
    var showCreateRepoDialog by remember { mutableStateOf(false) }
    var showEditRepoDialog by remember { mutableStateOf(false) }
    var pendingPublicVisibilityChange by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var githubPage by rememberSaveable { mutableStateOf("home") }
    var githubPageStack by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val openGithubPage: (String) -> Unit = { target ->
        if (target != githubPage) {
            githubPageStack = githubPageStack + githubPage
            githubPage = target
        }
    }
    val backToGithubParent: () -> Unit = {
        githubPage = githubPageStack.lastOrNull() ?: "home"
        githubPageStack = githubPageStack.dropLast(1)
    }
    BackHandler(enabled = githubPage != "home") { backToGithubParent() }
    LaunchedEffect(state.githubUser?.login) {
        if (state.githubUser == null) {
            githubPage = "home"
            githubPageStack = emptyList()
        }
    }

    val artifactSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val url = pendingArtifactUrl
        if (uri != null && url != null) {
            onDownloadArtifact(url, uri, context)
        }
        pendingArtifactUrl = null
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
                title = "Integração GitHub & GitHub Actions CI/CD",
                subtitle = state.githubStatusMessage.ifBlank { "Token armazenado criptografado no Android Keystore; nunca exibido nos logs" },
                icon = Icons.Outlined.Code
            ) {
                if (state.githubUser == null) {
                    OutlinedTextField(
                        value = patInput,
                        onValueChange = { patInput = it },
                        label = { Text("GitHub Personal Access Token (repo, workflow)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("github_pat_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val authFeedback = rememberButtonPressFeedback()
                    Button(
                        onClick = {
                            if (patInput.isNotBlank()) {
                                onConnectToken(patInput)
                                patInput = ""
                            }
                        },
                        enabled = !state.isGithubBusy,
                        interactionSource = authFeedback.interactionSource,
                        modifier = authFeedback.modifier.testTag("github_connect_button")
                    ) {
                        if (state.isGithubBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Conectando...")
                        } else Text("Autenticar no GitHub")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge("@${state.githubUser.login}", EmeraldAccent)
                        NimatiqSecondaryButton(
                            text = "Desconectar",
                            onClick = onDisconnect,
                            modifier = Modifier.testTag("github_disconnect_button")
                        )
                    }
                }
                if (state.isGithubBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.githubProgressPercent > 0) {
                        LinearProgressIndicator(
                            progress = { state.githubProgressPercent.coerceIn(0, 100) / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        state.githubProgressLabel.ifBlank { "Operação GitHub em andamento…" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.githubStatusMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ActionFeedbackBanner(
                        message = state.githubStatusMessage,
                        tone = when {
                            state.isGithubBusy -> ActionFeedbackTone.INFO
                            state.githubStatusMessage.contains("falha", true) || state.githubStatusMessage.contains("erro", true) -> ActionFeedbackTone.ERROR
                            else -> ActionFeedbackTone.SUCCESS
                        }
                    )
                }
                Text(
                    "Seu token é privado e permanece oculto. Use o menor escopo necessário; o NIMATIQ não solicita nem envia valores de Secrets.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberWarning
                )
            }
        }

        // Selected repository identity is rendered only from authenticated server state.
        val repo = state.selectedRepo
        if (githubPage == "home" && state.githubUser != null && repo != null) {
            item {
                NimatiqCard(emphasized = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Code, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("REPOSITÓRIO ATIVO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(repo.fullName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                        StatusBadge(if (repo.isPrivate) "PRIVADO" else "PÚBLICO", if (repo.isPrivate) EmeraldAccent else AmberWarning)
                    }
                    Text("Conectado como @${state.githubUser.login}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        repo.description?.takeIf { it.isNotBlank() } ?: "${repo.language ?: "Repositório"} • branch padrão ${repo.defaultBranch}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusBadge("BRANCH: ${state.selectedBranch}", ElectricCyan)
                        TextButton(onClick = { openGithubPage("repositories") }) { Text("Alterar seleção") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusBadge(
                            label = if (state.isGithubBusy) "SINCRONIZANDO" else "CONECTADO",
                            color = if (state.isGithubBusy) AmberWarning else EmeraldAccent
                        )
                    }
                    if (state.githubStatusMessage.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(state.githubStatusMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.branches.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Branches disponíveis", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.branches.forEach { branch ->
                                FilterChip(
                                    selected = branch.name == state.selectedBranch,
                                    onClick = { onSelectBranch(repo, branch.name) },
                                    label = { Text(branch.name, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    NimatiqSecondaryButton(
                        text = "Gerenciar workflows e execuções",
                        onClick = { openGithubPage("workflows") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (githubPage == "home" && state.githubUser != null) {
            item {
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.repos.isNotEmpty()) NimatiqCard(modifier = Modifier.weight(1f).clickable { openGithubPage("repositories") }) {
                        Text("Repositórios", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(state.repos.size.toString(), style = MaterialTheme.typography.headlineSmall, color = ElectricCyan)
                        Text("Abrir seleção", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (state.commits.isNotEmpty()) NimatiqCard(modifier = Modifier.weight(1f).clickable { openGithubPage("commits") }) {
                        Text("Commits", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(state.commits.size.toString(), style = MaterialTheme.typography.headlineSmall, color = ElectricCyan)
                        Text("Branch ${state.selectedBranch} • abrir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (state.workflows.isNotEmpty()) NimatiqCard(modifier = Modifier.weight(1f).clickable { openGithubPage("workflows") }) {
                        Text("Workflows", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(state.workflows.size.toString(), style = MaterialTheme.typography.headlineSmall, color = ElectricCyan)
                        Text("Actions • abrir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        if (githubPage != "home") {
            item {
                NimatiqCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = backToGithubParent) { Text("‹ Voltar") }
                        Column {
                            Text("GitHub • ${when (githubPage) { "repositories" -> "Repositórios"; "commits" -> "Commits"; else -> "Workflows" }}", style = MaterialTheme.typography.titleMedium)
                            Text(state.selectedRepo?.fullName ?: "Selecione um repositório", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Repository Picker
        if (state.githubUser != null && githubPage == "home") {
            item {
                IdeSectionCard(
                    title = "Criar repositório",
                    subtitle = "Cria um repositório na conta autenticada. O envio do projeto local é uma ação separada e explícita.",
                    icon = Icons.Filled.Add
                ) {
                    NimatiqPrimaryButton(
                        text = "Criar novo repositório",
                        onClick = { showCreateRepoDialog = true },
                        enabled = !state.isGithubBusy,
                        modifier = Modifier.fillMaxWidth().testTag("github_create_repository_button"),
                        icon = Icons.Filled.Add
                    )
                    Text(
                        "Fine-grained: Administration (read/write) para criar/editar, Contents (read/write) para publicar e Actions/Workflows conforme as operações habilitadas. Classic: escopo repo. Criação pessoal usa /user/repos; restrinja o PAT aos repositórios necessários.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (githubPage == "repositories" && state.githubUser != null) {
            item {
                NimatiqCard {
                    Text("Repositórios (${state.repos.size})", style = MaterialTheme.typography.titleSmall)
                    Text(state.selectedRepo?.fullName ?: "Selecione um repositório para sincronizar ou usar com Actions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = repoSearch,
                        onValueChange = { repoSearch = it },
                        label = { Text("Filtrar repositórios") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.repos.filter { it.fullName.contains(repoSearch.trim(), ignoreCase = true) }.forEach { repo ->
                            val selected = state.selectedRepo?.id == repo.id
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (selected) ElectricCyan else MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(repo.fullName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${if (repo.isPrivate) "Privado" else "Público"} • ${repo.language ?: "Multi"} • branch ${repo.defaultBranch}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    NimatiqSecondaryButton(
                                        text = if (selected) "Ativo" else "Abrir",
                                        onClick = { onSelectRepo(repo); githubPage = "home"; githubPageStack = emptyList() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local project sync and snapshot actions remain available on the home page.
        if (repo != null && githubPage == "home") {
            item {
                IdeSectionCard(
                    title = "Projeto local ↔ ${repo.fullName}",
                    subtitle = activeProject?.let { "Projeto ativo: ${it.name}" } ?: "Selecione um projeto local na tela Projetos",
                    icon = Icons.Filled.UploadFile
                ) {
                    Text(
                        "O NIMATIQ reúne os arquivos do projeto e publica tudo em um único commit, em vez de enviar arquivo por arquivo. Isso evita iniciar uma execução do GitHub Actions para cada arquivo. Arquivos que existem somente no GitHub são preservados. Builds, .git, local.properties, keystores e credenciais ficam de fora por segurança.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "O envio gera uma única atualização da branch. Se o repositório tiver vários workflows configurados para essa atualização, o GitHub ainda poderá iniciar cada um deles.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    NimatiqPrimaryButton(
                        text = "Enviar tudo em um commit para ${repo.name}",
                        onClick = { activeProject?.let(onPublishProject) },
                        enabled = activeProject != null && !state.isGithubBusy,
                        modifier = Modifier.fillMaxWidth().testTag("github_publish_local_project_button"),
                        icon = Icons.Filled.UploadFile
                    )
                    NimatiqSecondaryButton(
                        text = "Editar nome, descrição ou visibilidade",
                        onClick = { showEditRepoDialog = true },
                        enabled = !state.isGithubBusy,
                        modifier = Modifier.fillMaxWidth().testTag("github_edit_repository_button")
                    )
                }
            }

            item {
                IdeSectionCard(
                    title = "Branches & snapshot • ${repo.name}",
                    subtitle = "Branch selecionada: ${state.selectedBranch}. A importação ZIP não inclui histórico Git."
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newBranchInput,
                            onValueChange = { newBranchInput = it },
                            label = { Text("Nova branch") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        NimatiqSecondaryButton(
                            text = "Criar",
                            onClick = {
                                if (newBranchInput.isNotBlank()) {
                                    onCreateBranch(newBranchInput)
                                    newBranchInput = ""
                                }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    NimatiqSecondaryButton(
                        text = "Importar snapshot ZIP para workspace local",
                        onClick = onCloneRepo,
                        modifier = Modifier.fillMaxWidth().testTag("github_clone_repo_button"),
                        icon = Icons.Filled.CloudDownload
                    )
                }
            }

            // GitHub Actions Remote APK Compilation
        }

        if (repo != null && githubPage == "workflows") {
            item {
                NimatiqCard {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("GitHub Actions • ${repo.fullName}", style = MaterialTheme.typography.titleMedium)
                            Text("Branch ${state.selectedBranch} • configure e execute workflows reais", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onSelectBranch(repo, state.selectedBranch) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Atualizar runs", tint = ElectricCyan)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (state.isGithubBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            state.githubStatusMessage.ifBlank { "Sincronizando com GitHub..." },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        "Configuração Release — siga as etapas na ordem. Os quatro campos abaixo são nomes de Secrets que o workflow consulta; preenchê-los ou mapeá-los no NIMATIQ não cria Secrets nem envia seus valores ao GitHub. Nunca cole senhas ou Base64 no app, em arquivos do repositório ou na conversa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberWarning
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("1. No NIMATIQ, crie ou selecione uma keystore Release e use sempre os dados dessa mesma chave. Vincular associa a chave ao projeto dentro do app; não a envia ao GitHub.", style = MaterialTheme.typography.bodySmall)
                    Text("2. No NIMATIQ, faça Backup/exportação da keystore no formato .p12 e guarde o arquivo com segurança.", style = MaterialTheme.typography.bodySmall)
                    Text("3. No Debian, com o arquivo em Downloads/Linux, substitua o nome de exemplo pelo nome exato do arquivo:", style = MaterialTheme.typography.bodySmall)
                    MonospaceCodeBox(text = """base64 -w 0 "/mnt/shared/Linux/NOME-EXATO-DA-CHAVE.p12"; printf '\n'""")
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString("""base64 -w 0 "/mnt/shared/Linux/NOME-EXATO-DA-CHAVE.p12"; printf '\n'""")) },
                        modifier = Modifier.fillMaxWidth().testTag("github_copy_debian_base64_command")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar comando Debian")
                    }
                    Text("Copie somente a sequência Base64 exibida, não o prompt droid@localhost:... Um = no final pode fazer parte válida do Base64.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("4. No próprio repositório GitHub, abra Settings → Secrets and variables → Actions. Crie ou atualize os quatro Secrets; os valores são inseridos somente no GitHub.", style = MaterialTheme.typography.bodySmall)
                    Text("5. No NIMATIQ, envie o projeto para a branch principal correta, geralmente main.", style = MaterialTheme.typography.bodySmall)
                    Text("6. Cada repositório precisa dos próprios Secrets e de um workflow Release. Se a branch já contém .github/workflows/nimatiq-android-build.yml, não precisa recriá-lo. Se estiver ausente, envie primeiro o código; depois toque Criar/Atualizar workflow Release. Essa ação grava o workflow, mas não inicia a build.", style = MaterialTheme.typography.bodySmall)
                    Text("7. Nos envios seguintes ao mesmo repositório, basta publicar a nova base se Secrets e workflow Release já estiverem configurados. Não repita o cadastro nem recrie o workflow, salvo se estiver ausente ou desatualizado.", style = MaterialTheme.typography.bodySmall)
                    Text("8. Workflows Debug antigos que já estejam no GitHub não são necessariamente removidos. Confira Actions e desative ou remova os que não devem executar.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = wfTask == "assembleDebug", onClick = { wfTask = "assembleDebug" }, label = { Text("Debug APK") })
                        FilterChip(selected = wfTask == "assembleRelease", onClick = { wfTask = "assembleRelease" }, label = { Text("Release APK") })
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (state.repoSecrets.isNotEmpty()) {
                            "Secrets detectadas no GitHub (${state.repoSecrets.size}):"
                        } else {
                            "Mapeamento dos 4 Secrets deste repositório (usados no Release APK):"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (state.repoSecrets.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.repoSecrets.forEach { sec ->
                                StatusBadge(sec, EmeraldAccent)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Nomes dos Secrets (não são os valores secretos):", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(
                        value = secretB64Input,
                        onValueChange = {
                            secretB64Input = it
                            onUpdateSigningSecretNames(secretB64Input, secretStorePassInput, secretAliasInput, secretKeyPassInput)
                        },
                        label = { Text("KEYSTORE_BASE64 — conteúdo Base64 do .p12") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("github_secret_b64_input")
                    )
                    OutlinedTextField(
                        value = secretStorePassInput,
                        onValueChange = {
                            secretStorePassInput = it
                            onUpdateSigningSecretNames(secretB64Input, secretStorePassInput, secretAliasInput, secretKeyPassInput)
                        },
                        label = { Text("STORE_PASSWORD — senha de armazenamento") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("github_secret_store_pass_input")
                    )
                    OutlinedTextField(
                        value = secretAliasInput,
                        onValueChange = {
                            secretAliasInput = it
                            onUpdateSigningSecretNames(secretB64Input, secretStorePassInput, secretAliasInput, secretKeyPassInput)
                        },
                        label = { Text("KEY_ALIAS — alias exato da chave") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("github_secret_alias_input")
                    )
                    OutlinedTextField(
                        value = secretKeyPassInput,
                        onValueChange = {
                            secretKeyPassInput = it
                            onUpdateSigningSecretNames(secretB64Input, secretStorePassInput, secretAliasInput, secretKeyPassInput)
                        },
                        label = { Text("KEY_PASSWORD — senha da chave") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("github_secret_key_pass_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(secretB64Input, secretStorePassInput, secretAliasInput, secretKeyPassInput).forEachIndexed { index, secretName ->
                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(secretName)) },
                                modifier = Modifier.testTag("github_copy_secret_name_$index")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copiar ${secretName.ifBlank { "Secret" }}", maxLines = 1)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            onUpdateSigningSecretNames(secretB64Input, secretStorePassInput, secretAliasInput, secretKeyPassInput)
                            onPushWorkflow(wfTask, wfTask == "assembleRelease")
                        },
                        enabled = !state.isGithubBusy,
                        modifier = Modifier.fillMaxWidth().testTag("github_push_workflow_button")
                    ) {
                        if (state.isGithubBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Aguarde: operação no GitHub...")
                        } else Text(if (wfTask == "assembleRelease") "Criar/Atualizar workflow Release" else "Criar/Atualizar workflow Debug")
                    }

                    if (state.workflows.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        state.workflows.forEach { wf ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(wf.name, style = MaterialTheme.typography.titleSmall)
                                    Text(wf.path, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp)
                                }
                                StatusBadge(wf.state, if (wf.state.equals("active", true)) EmeraldAccent else AmberWarning)
                                val runFeedback = rememberButtonPressFeedback()
                                Button(
                                    onClick = { onTriggerWorkflow(wf.id, wfTask) },
                                    enabled = !state.isGithubBusy,
                                    interactionSource = runFeedback.interactionSource,
                                    modifier = runFeedback.modifier
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Executar")
                                }
                            }
                        }
                    }

                    if (state.workflowRuns.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Execuções Recentes:", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "Runs ativos são atualizados pelo GitHub; após conclusão, os logs são sincronizados ao Histórico de Builds.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.workflowRuns.take(5).forEach { run ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${run.name ?: "Workflow"} (${run.headBranch ?: ""})", style = MaterialTheme.typography.bodySmall)
                                    Text("Status: ${run.status} / ${run.conclusion ?: "em andamento"}", style = MaterialTheme.typography.labelSmall)
                                    if (run.status.equals("queued", true) || run.status.equals("in_progress", true)) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                }
                                OutlinedButton(onClick = { onLoadRunArtifacts(run.id) }) {
                                    Text("Artifacts")
                                }
                            }
                        }
                    }

                    state.commits.firstOrNull()?.let { commit ->
                        Spacer(Modifier.height(8.dp))
                        Text("Commit real mais recente carregado", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "${commit.sha.take(7)} • ${commit.commit.message.lines().first()}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                        Text(
                            "Autoria: ${commit.commit.author?.name?.takeIf { it.isNotBlank() } ?: "não informada pelo GitHub"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (state.selectedRunArtifacts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        state.selectedRunArtifacts.forEach { art ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${art.name} (${formatBytes(art.sizeInBytes)})", style = MaterialTheme.typography.bodySmall)
                                Button(onClick = {
                                    pendingArtifactUrl = art.archiveDownloadUrl
                                    artifactSaver.launch("${art.name}.zip")
                                }) {
                                    Text("Baixar ZIP")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.commits.isNotEmpty() && githubPage == "commits") {
            item {
                NimatiqCard {
                    Text("Commits • ${state.selectedRepo?.fullName.orEmpty()}", style = MaterialTheme.typography.titleMedium)
                    Text("Histórico recente da branch ${state.selectedBranch}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.commits.forEach { c ->
                            Text(
                                text = "${c.sha.take(7)} • ${c.commit.message.lines().first()}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "Autoria: ${c.commit.author?.name?.takeIf { it.isNotBlank() } ?: "não informada pelo GitHub"}${c.commit.author?.date?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCreateRepoDialog) {
        CreateRepositoryDialog(
            onDismiss = { showCreateRepoDialog = false },
            onCreate = { name, description, isPrivate, initialize, gitignoreTemplate, licenseTemplate ->
                showCreateRepoDialog = false
                onCreateRepository(name, description, isPrivate, initialize, gitignoreTemplate, licenseTemplate)
            }
        )
    }

    val editRepo = state.selectedRepo
    if (showEditRepoDialog && editRepo != null) {
        EditRepositoryDialog(
            repo = editRepo,
            onDismiss = { showEditRepoDialog = false },
            onSave = { name, description, isPrivate ->
                showEditRepoDialog = false
                if (editRepo.isPrivate && !isPrivate) {
                    pendingPublicVisibilityChange = Triple(name, description, isPrivate)
                } else {
                    onUpdateRepositoryMetadata(name, description, isPrivate)
                }
            }
        )
    }

    val publicChange = pendingPublicVisibilityChange
    if (publicChange != null) {
        AlertDialog(
            onDismissRequest = { pendingPublicVisibilityChange = null },
            title = { Text("Tornar repositório público?") },
            text = { Text("Qualquer pessoa poderá visualizar o código e o histórico de ${editRepo?.fullName ?: "este repositório"}. Verifique se não há segredos antes de continuar.") },
            confirmButton = {
                Button(onClick = {
                    pendingPublicVisibilityChange = null
                    onUpdateRepositoryMetadata(publicChange.first, publicChange.second, false)
                }) { Text("Confirmar visibilidade pública") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPublicVisibilityChange = null }) { Text("Cancelar") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateRepositoryDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean, Boolean, String?, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(true) }
    var initializeWithReadme by remember { mutableStateOf(true) }
    var gitignoreTemplate by remember { mutableStateOf<String?>(null) }
    var licenseTemplate by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Criar repositório GitHub") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome do repositório") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Descrição (opcional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 3)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { isPrivate = !isPrivate },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    Column {
                        Text(if (isPrivate) "Privado (recomendado)" else "Público")
                        if (!isPrivate) Text("O código será visível a qualquer pessoa.", style = MaterialTheme.typography.bodySmall, color = AmberWarning)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { initializeWithReadme = !initializeWithReadme },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = initializeWithReadme, onCheckedChange = { initializeWithReadme = it })
                    Column {
                        Text("Criar README e branch inicial")
                        Text(
                            "Recomendado para publicar arquivos e executar Actions logo após criar o repositório.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(".gitignore (escolha no máximo um)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    (listOf("Nenhum" to null) + listOf("Android", "Kotlin", "Java", "Node", "Flutter").map { it to it })
                        .forEach { (label, value) ->
                            FilterChip(
                                selected = gitignoreTemplate == value,
                                onClick = { gitignoreTemplate = value },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                }

                Text("Licença (escolha no máximo uma)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "Nenhuma" to null,
                        "MIT" to "mit",
                        "Apache 2.0" to "apache-2.0",
                        "GPL 3.0" to "gpl-3.0",
                        "BSD 3-Clause" to "bsd-3-clause"
                    ).forEach { (label, value) ->
                        FilterChip(
                            selected = licenseTemplate == value,
                            onClick = { licenseTemplate = value },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                Text(
                    "As opções são enviadas ao GitHub exatamente como selecionadas. Um repositório sem README pode ficar sem branch inicial; nesse caso, publique o primeiro commit antes de usar Actions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_github_repository"),
                onClick = {
                    onCreate(name.trim(), description.trim(), isPrivate, initializeWithReadme, gitignoreTemplate, licenseTemplate)
                }
            ) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun EditRepositoryDialog(
    repo: GitHubRepoDto,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var name by remember(repo.id) { mutableStateOf(repo.name) }
    var description by remember(repo.id) { mutableStateOf(repo.description.orEmpty()) }
    var isPrivate by remember(repo.id) { mutableStateOf(repo.isPrivate) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar ${repo.fullName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Descrição") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 3)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    Text(if (isPrivate) "Privado" else "Público")
                }
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), description.trim(), isPrivate) }) { Text("Salvar alterações") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
