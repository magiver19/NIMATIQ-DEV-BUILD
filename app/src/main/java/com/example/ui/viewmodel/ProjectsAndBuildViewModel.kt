package com.example.ui.viewmodel

import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BuildRecordDao
import com.example.data.local.BuildRecordEntity
import com.example.data.local.AppBaseDao
import com.example.data.local.AppBaseEntity
import com.example.data.local.ApkReferenceDao
import com.example.data.local.ApkReferenceEntity
import com.example.data.local.ExecutionMode
import com.example.data.local.KeystoreProfileEntity
import com.example.data.local.KeystoreProfileDao
import com.example.data.local.NimatiqEditorDraft
import com.example.data.local.ProjectDao
import com.example.data.local.ProjectEntity
import com.example.data.local.SecurePreferencesManager
import com.example.data.local.NimatiqUiStateRepository
import com.example.domain.model.ProjectType
import com.example.domain.model.ApkArtifactSnapshot
import com.example.domain.model.ApkCompatibility
import com.example.engine.KeystoreCryptoEngine
import com.example.engine.ProjectWorkspaceManager
import com.example.engine.ShellExecutionEngine
import com.example.engine.TermuxProjectWorkspace
import com.example.ui.state.AssistedBuildState
import com.example.ui.state.AppBaseProjectAnalysisState
import com.example.ui.state.FileEditorState
import com.example.ui.state.ProjectsAndBuildUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID

private data class BuildArtifactVerification(
    val appBaseId: String = "",
    val applicationId: String = "",
    val versionName: String = "",
    val versionCode: Long? = null,
    val certificateSha256: String = "",
    val signatureStatus: String = "UNKNOWN",
    val artifactSha256: String = "",
    val status: String = "NOT_VERIFIED",
    val message: String = ""
)

private data class RemoteApkSignatureResult(
    val status: String,
    val certificateSha256: String = "",
    val message: String
)

class ProjectsAndBuildViewModel(
    private val projectDao: ProjectDao,
    private val buildRecordDao: BuildRecordDao,
    private val appBaseDao: AppBaseDao,
    private val apkReferenceDao: ApkReferenceDao,
    private val keystoreProfileDao: KeystoreProfileDao,
    private val workspaceManager: ProjectWorkspaceManager,
    private val termuxWorkspace: TermuxProjectWorkspace,
    private val shellEngine: ShellExecutionEngine,
    private val keystoreEngine: KeystoreCryptoEngine,
    private val securePrefs: SecurePreferencesManager,
    private val uiStateRepository: NimatiqUiStateRepository
) : ViewModel() {

    val projects: StateFlow<List<ProjectEntity>> = projectDao.observeAllProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val buildHistory: StateFlow<List<BuildRecordEntity>> = buildRecordDao.observeAllBuilds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appBases: StateFlow<List<AppBaseEntity>> = appBaseDao.observeAllBases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val apkReferences: StateFlow<List<ApkReferenceEntity>> = apkReferenceDao.observeAllReferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(ProjectsAndBuildUiState())
    val uiState: StateFlow<ProjectsAndBuildUiState> = _uiState.asStateFlow()

    /**
     * Garante o adaptador interno necessário aos registros legados de APK/build.
     * O projeto é a fonte visível; esta operação preserva bases existentes e usa
     * um ID determinístico para impedir duplicação em chamadas concorrentes.
     */
    fun ensureAppBaseForProject(projectId: String) {
        if (projectId.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val project = projectDao.getProjectById(projectId)
                if (project != null) ensureInternalAppBaseForProject(project)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(bannerMessage = "Não foi possível preparar a associação interna de APK para este projeto: ${error.message ?: "erro inesperado"}")
                }
            }
        }
    }

    private suspend fun ensureInternalAppBaseForProject(project: ProjectEntity): AppBaseEntity {
        val existing = appBaseDao.getBaseForProject(project.id)
        if (existing != null) {
            var compatibleBase = existing
            if (project.packageName.isNotBlank() && existing.expectedApplicationId != project.packageName) {
                compatibleBase = existing.copy(
                    expectedApplicationId = project.packageName,
                    updatedAt = System.currentTimeMillis()
                )
                appBaseDao.upsertBase(compatibleBase)
            }
            val projectKey = project.boundKeystoreId.takeIf { it.isNotBlank() }
                ?.let { keystoreProfileDao.getKeystoreById(it) }
            if (projectKey != null &&
                projectKey.boundProjectId in setOf("", project.id) &&
                projectKey.boundAppBaseId.isBlank() &&
                compatibleBase.boundKeystoreId.isBlank()
            ) {
                appBaseDao.bindKeystoreToBaseConsistently(compatibleBase.id, projectKey.id, "")
                compatibleBase = compatibleBase.copy(boundKeystoreId = projectKey.id, updatedAt = System.currentTimeMillis())
            }
            return compatibleBase
        }

        val projectKey = project.boundKeystoreId.takeIf { it.isNotBlank() }
            ?.let { keystoreProfileDao.getKeystoreById(it) }
        val canCarryProjectKey = projectKey != null &&
            projectKey.boundProjectId in setOf("", project.id) &&
            projectKey.boundAppBaseId.isBlank()
        val stableId = "project-apk-reference-${project.id}"
        val idCollision = appBaseDao.getBaseById(stableId)
        val internalId = if (idCollision == null || idCollision.projectId == project.id) stableId else UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val internalBase = AppBaseEntity(
            id = internalId,
            name = project.name,
            projectId = project.id,
            expectedApplicationId = project.packageName,
            createdAt = now,
            updatedAt = now
        )
        appBaseDao.upsertBase(internalBase)
        if (canCarryProjectKey) {
            appBaseDao.bindKeystoreToBaseConsistently(internalBase.id, projectKey!!.id, "")
        }
        return internalBase.copy(boundKeystoreId = if (canCarryProjectKey) projectKey!!.id else "")
    }

    fun setCurrentAppBaseReference(baseId: String, referenceId: String) {
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId) ?: return@launch
            val reference = apkReferenceDao.getReferenceById(referenceId)
            if (reference == null || reference.baseId != baseId) {
                _uiState.update { it.copy(bannerMessage = "A referência selecionada não pertence a esta base.") }
                return@launch
            }
            appBaseDao.setCurrentReference(base.id, reference.id)
            _uiState.update { it.copy(bannerMessage = "Referência atualizada para '${reference.versionName.ifBlank { "APK" }}'.") }
        }
    }

    fun deleteApkReference(baseId: String, referenceId: String) {
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId) ?: return@launch
            val reference = apkReferenceDao.getReferenceById(referenceId)
            if (reference == null || reference.baseId != baseId) {
                _uiState.update { it.copy(bannerMessage = "O APK selecionado não pertence a esta base.") }
                return@launch
            }
            val fileDeleted = keystoreEngine.deleteStoredApkReference(baseId, reference.artifactPath)
            if (!fileDeleted) {
                _uiState.update { it.copy(bannerMessage = "O APK não foi excluído: o arquivo está fora da pasta privada desta base ou não pôde ser removido.") }
                return@launch
            }
            val remaining = apkReferenceDao.observeReferencesForBase(baseId).first()
                .filterNot { it.id == referenceId }
            val fallbackId = remaining.maxByOrNull { it.createdAt }?.id.orEmpty()
            val deleted = apkReferenceDao.deleteReferenceFromBase(baseId, referenceId, fallbackId)
            if (deleted == 0) {
                _uiState.update { it.copy(bannerMessage = "O registro do APK mudou durante a exclusão. Atualize a tela e confira a base.") }
                return@launch
            }
            val currentNotice = if (base.currentReferenceId == referenceId) {
                if (fallbackId.isBlank()) " A base ficou sem referência atual." else " A referência atual passou para o APK mais recente restante."
            } else ""
            _uiState.update { it.copy(bannerMessage = "APK removido da base '${base.name}'.$currentNotice") }
        }
    }

    fun analyzeAppBaseProject(baseId: String, forceRefresh: Boolean = false) {
        val current = _uiState.value.appBaseProjectAnalysis
        if (!forceRefresh && current.baseId == baseId && (current.isAnalyzing || current.analysis != null)) return
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId)
            if (base == null) {
                _uiState.update { it.copy(appBaseProjectAnalysis = AppBaseProjectAnalysisState(baseId = baseId, errorMessage = "Esta base não existe mais.")) }
                return@launch
            }
            val project = projectDao.getProjectById(base.projectId)
            if (project == null) {
                _uiState.update {
                    it.copy(appBaseProjectAnalysis = AppBaseProjectAnalysisState(baseId = baseId, errorMessage = "O projeto vinculado não foi encontrado no banco do NIMATIQ."))
                }
                return@launch
            }
            if (!File(project.path).isDirectory) {
                _uiState.update {
                    it.copy(appBaseProjectAnalysis = AppBaseProjectAnalysisState(
                        baseId = baseId,
                        projectId = project.id,
                        errorMessage = "A pasta vinculada ao projeto não está disponível; a análise não foi executada."
                    ))
                }
                return@launch
            }
            _uiState.update { it.copy(appBaseProjectAnalysis = AppBaseProjectAnalysisState(baseId = baseId, projectId = project.id, isAnalyzing = true)) }
            runCatching {
                workspaceManager.analyzeProjectDirectory(project.id, project.name, File(project.path))
            }.onSuccess { analysis ->
                _uiState.update {
                    it.copy(appBaseProjectAnalysis = AppBaseProjectAnalysisState(baseId = baseId, projectId = project.id, analysis = analysis))
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(appBaseProjectAnalysis = AppBaseProjectAnalysisState(
                        baseId = baseId,
                        projectId = project.id,
                        errorMessage = error.message ?: "Não foi possível analisar os arquivos do projeto."
                    ))
                }
            }
        }
    }

    fun bindKeystoreToAppBase(baseId: String, keystoreId: String) {
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId) ?: return@launch
            val key = keystoreProfileDao.getKeystoreById(keystoreId) ?: return@launch
            val linkedBases = appBaseDao.getBasesBoundToKeystore(keystoreId)
            val otherBase = linkedBases.firstOrNull { it.id != baseId }
                ?: appBases.value.firstOrNull { it.id != baseId && it.boundKeystoreId == keystoreId }
            val profileBoundElsewhere = key.boundAppBaseId.isNotBlank() && key.boundAppBaseId != baseId
            val boundToDifferentProject = key.boundProjectId.isNotBlank() && key.boundProjectId != base.projectId
            if (otherBase != null || profileBoundElsewhere || boundToDifferentProject) {
                val profileBase = key.boundAppBaseId.takeIf { it.isNotBlank() }?.let { appBaseDao.getBaseById(it) }
                val otherName = otherBase?.name
                    ?: profileBase?.name
                    ?: if (boundToDifferentProject) projectDao.getProjectById(key.boundProjectId)?.name else null
                    ?: "outra base/projeto"
                _uiState.update { it.copy(bannerMessage = "Esta KeyStore já está vinculada a '$otherName' e não pode ser reutilizada nesta base.") }
                return@launch
            }
            appBaseDao.bindKeystoreToBaseConsistently(base.id, keystoreId, base.boundKeystoreId)
            _uiState.update { it.copy(bannerMessage = "Keystore associada à base '${base.name}'.") }
        }
    }

    fun unbindKeystoreFromAppBase(baseId: String) {
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId) ?: return@launch
            if (base.boundKeystoreId.isBlank()) return@launch
            appBaseDao.unbindKeystoreFromBaseConsistently(baseId, base.boundKeystoreId)
            _uiState.update { it.copy(bannerMessage = "Keystore desvinculada da base '${base.name}'. O perfil e o arquivo da chave foram preservados.") }
        }
    }

    fun importApkReference(baseId: String, uri: Uri) {
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId) ?: return@launch
            var copied: File? = null
            runCatching {
                copied = keystoreEngine.importApkReferenceFromUri(uri, baseId)
                val file = copied ?: error("O arquivo importado não ficou disponível.")
                val info = keystoreEngine.inspectApk(file)
                val artifactHash = sha256File(file)
                val duplicate = apkReferenceDao.observeReferencesForBase(baseId).first()
                    .firstOrNull { it.artifactSha256.isNotBlank() && it.artifactSha256.equals(artifactHash, ignoreCase = true) }
                if (duplicate != null) {
                    file.delete()
                    copied = null
                    _uiState.update { it.copy(bannerMessage = "Este APK já está registrado nesta base; nenhuma cópia duplicada foi adicionada.") }
                    return@launch
                }
                val reference = ApkReferenceEntity(
                    id = UUID.randomUUID().toString(),
                    baseId = baseId,
                    sourceType = "IMPORTED_APK",
                    artifactPath = file.absolutePath,
                    artifactSha256 = artifactHash,
                    applicationId = info.packageName,
                    versionName = info.versionName,
                    versionCode = info.versionCode,
                    certificateSha256 = info.certSha256,
                    signatureStatus = if (info.isSigned) "UNVERIFIED" else "UNSIGNED"
                )
                apkReferenceDao.insertReference(reference)
                appBaseDao.setCurrentReference(baseId, reference.id)
                _uiState.update { it.copy(bannerMessage = "APK importado como referência da base '${base.name}'. A validade criptográfica da assinatura não foi confirmada neste aparelho.") }
            }.onFailure { error ->
                copied?.delete()
                _uiState.update { it.copy(bannerMessage = "Não foi possível importar o APK de referência: ${error.message ?: "arquivo inválido"}") }
            }
        }
    }

    fun promoteBuildToReference(baseId: String, buildId: String) {
        viewModelScope.launch {
            val base = appBaseDao.getBaseById(baseId) ?: return@launch
            val build = buildRecordDao.getBuildById(buildId) ?: return@launch
            if (build.projectId != base.projectId || (build.appBaseId.isNotBlank() && build.appBaseId != baseId)) {
                _uiState.update { it.copy(bannerMessage = "Esta build pertence a outro projeto/base e não pode ser incluída aqui.") }
                return@launch
            }
            if (build.observedApplicationId.isBlank() || build.observedVersionCode == null) {
                _uiState.update { it.copy(bannerMessage = "Esta build não tem metadados de APK suficientes para virar referência.") }
                return@launch
            }
            var copiedFile: File? = null
            runCatching {
                val source = File(build.artifactPath)
                val copy = keystoreEngine.copyApkToReference(source, baseId)
                copiedFile = copy
                val copiedHash = sha256File(copy)
                if (build.artifactSha256.isNotBlank() &&
                    ApkCompatibility.normalizeFingerprint(copiedHash) != ApkCompatibility.normalizeFingerprint(build.artifactSha256)
                ) {
                    error("O APK foi alterado desde que o build foi registrado; ele não foi promovido.")
                }
                val copiedInfo = keystoreEngine.inspectApk(copy)
                if (copiedInfo.packageName != build.observedApplicationId || copiedInfo.versionCode != build.observedVersionCode) {
                    error("Os metadados do APK copiado não correspondem ao registro do build; ele não foi promovido.")
                }
                val recordedCertificate = ApkCompatibility.normalizeFingerprint(build.observedSigningSha256)
                val copiedCertificate = ApkCompatibility.normalizeFingerprint(copiedInfo.certSha256)
                if (recordedCertificate.isNotBlank() && copiedCertificate.isNotBlank() && copiedCertificate != "-" && recordedCertificate != copiedCertificate) {
                    error("O certificado do APK copiado não corresponde ao registro do build; ele não foi promovido.")
                }
                val reference = ApkReferenceEntity(
                    id = UUID.randomUUID().toString(),
                    baseId = baseId,
                    sourceType = "BUILD_RECORD",
                    artifactPath = copy.absolutePath,
                    artifactSha256 = copiedHash,
                    applicationId = copiedInfo.packageName,
                    versionName = copiedInfo.versionName,
                    versionCode = copiedInfo.versionCode,
                    certificateSha256 = build.observedSigningSha256.ifBlank { copiedInfo.certSha256 },
                    signatureStatus = build.observedSignatureStatus
                )
                apkReferenceDao.insertReference(reference)
                appBaseDao.setCurrentReference(baseId, reference.id)
                _uiState.update { it.copy(bannerMessage = "A build selecionada agora é a referência da base '${base.name}'.") }
            }.onFailure { error ->
                copiedFile?.delete()
                _uiState.update { it.copy(bannerMessage = "Não foi possível definir a referência: ${error.message ?: "erro ao copiar APK"}") }
            }
        }
    }

    init {
        viewModelScope.launch {
            val savedUiState = uiStateRepository.load()
            projects.collect { list ->
                if (_uiState.value.activeProject == null && list.isNotEmpty()) {
                    val restored = list.firstOrNull { it.id == savedUiState.activeProjectId }
                    selectActiveProject(restored ?: list.first())
                }
            }
        }
    }

    fun selectActiveProject(project: ProjectEntity) {
        viewModelScope.launch {
            val currentProject = _uiState.value.activeProject
            val currentEditor = _uiState.value.fileEditor
            if (currentProject != null && currentEditor.isDirty && currentEditor.openedFilePath.isNotBlank()) {
                uiStateRepository.saveEditorDraft(
                    NimatiqEditorDraft(
                        projectId = currentProject.id,
                        filePath = currentEditor.openedFilePath,
                        currentDirectory = currentEditor.currentDirectory,
                        content = currentEditor.editorContent
                    )
                )
            }
            val saved = uiStateRepository.load()
            val root = File(project.path).canonicalFile
            val preferredDirectory = if (saved.activeProjectId == project.id) {
                saved.currentDirectory.takeIf { it.isNotBlank() }?.let { runCatching { File(it).canonicalFile }.getOrNull() }
            } else null
            val restoredDirectory = preferredDirectory
                ?.takeIf { it.toPath() == root.toPath() || it.toPath().startsWith(root.toPath()) }
                ?.absolutePath ?: project.path
            val savedDraft = if (saved.activeProjectId == project.id) uiStateRepository.loadEditorDraft(project.id) else null
            val restoredDraft = savedDraft?.takeIf {
                runCatching {
                    val file = File(it.filePath).canonicalFile
                    file.isFile && file.toPath().startsWith(root.toPath())
                }.getOrDefault(false)
            }
            uiStateRepository.saveActiveProjectId(project.id)
            projectDao.touchLastOpened(project.id)
            _uiState.update {
                it.copy(
                    activeProject = project,
                    fileEditor = restoredDraft?.let { draft ->
                        FileEditorState(
                            currentDirectory = restoredDirectory,
                            openedFilePath = draft.filePath,
                            openedFileName = File(draft.filePath).name,
                            editorContent = draft.content,
                            isDirty = true,
                            statusMessage = "Rascunho recuperado; revise e salve para gravá-lo no projeto."
                        )
                    } ?: FileEditorState(currentDirectory = restoredDirectory),
                    assistedBuild = AssistedBuildState(currentStep = 2),
                    bannerMessage = "Projeto ativo: ${project.name}"
                )
            }
            browseDirectory(restoredDirectory)
            analyzeActiveProject()
        }
    }

    fun createNewProject(
        name: String,
        packageName: String,
        projectType: ProjectType,
        compileSdk: String,
        minSdk: String
    ) {
        viewModelScope.launch {
            runCatching {
                workspaceManager.createScaffoldProject(name, packageName, projectType, compileSdk, minSdk)
            }.onSuccess { entity ->
                projectDao.upsertProject(entity)
                selectActiveProject(entity)
                _uiState.update { it.copy(bannerMessage = "Projeto '${entity.name}' criado em ${entity.path}") }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "Falha ao criar projeto: ${err.message}") }
            }
        }
    }

    fun importProjectZip(uri: Uri, nameHint: String) {
        viewModelScope.launch {
            runCatching {
                workspaceManager.importProjectFromZipUri(uri, nameHint)
            }.onSuccess { entity ->
                projectDao.upsertProject(entity)
                selectActiveProject(entity)
                _uiState.update { it.copy(bannerMessage = "Projeto ZIP importado: ${entity.name}") }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "Erro ao importar ZIP: ${err.message}") }
            }
        }
    }

    fun importProjectFolder(uri: Uri, nameHint: String = "") {
        viewModelScope.launch {
            runCatching {
                workspaceManager.importProjectFromFolderUri(uri, nameHint)
            }.onSuccess { entity ->
                projectDao.upsertProject(entity)
                selectActiveProject(entity)
                _uiState.update { it.copy(bannerMessage = "Pasta '${entity.name}' importada: ${entity.path}") }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "Erro ao importar a pasta: ${err.message}") }
            }
        }
    }

    fun exportActiveProjectZip(destinationUri: Uri) {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            runCatching {
                workspaceManager.exportDirectoryToZip(File(project.path), destinationUri)
            }.onSuccess {
                _uiState.update { it.copy(bannerMessage = "Projeto exportado em ZIP com sucesso.") }
            }.onFailure { err ->
                _uiState.update { it.copy(bannerMessage = "Falha ao exportar ZIP: ${err.message}") }
            }
        }
    }

    fun renameProject(project: ProjectEntity, requestedName: String) {
        val newName = requestedName.trim().replace(Regex("\\s+"), " ")
        if (newName.isBlank()) {
            _uiState.update { it.copy(bannerMessage = "O nome do projeto não pode ficar vazio.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val current = projectDao.getProjectById(project.id)
                    ?: throw IllegalStateException("O projeto não foi encontrado.")
                current.copy(name = newName).also { projectDao.upsertProject(it) }
            }.onSuccess { renamed ->
                _uiState.update { state ->
                    state.copy(
                        activeProject = state.activeProject?.takeIf { it.id == renamed.id }?.let { renamed },
                        activeAnalysis = state.activeAnalysis?.takeIf { it.projectId == renamed.id }
                            ?.copy(projectName = renamed.name),
                        bannerMessage = "Projeto renomeado para '${renamed.name}'."
                    )
                }
            }.onFailure { error ->
                _uiState.update { it.copy(bannerMessage = "Não foi possível renomear o projeto: ${error.message}") }
            }
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            runCatching {
                File(project.path).deleteRecursively()
                projectDao.deleteProjectById(project.id)
            }.onSuccess {
                if (_uiState.value.activeProject?.id == project.id) {
                    uiStateRepository.clearEditorDraft(project.id)
                    _uiState.update {
                        it.copy(
                            activeProject = null,
                            activeAnalysis = null,
                            fileEditor = FileEditorState(),
                            bannerMessage = "Projeto '${project.name}' excluído."
                        )
                    }
                }
            }
        }
    }

    fun analyzeActiveProject() {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true) }
            val analysis = workspaceManager.analyzeProjectDirectory(
                projectId = project.id,
                projectName = project.name,
                projectDir = File(project.path)
            )
            projectDao.upsertProject(
                project.copy(
                    projectType = analysis.projectType.name,
                    packageName = analysis.packageName,
                    gradleVersion = analysis.gradleVersion,
                    agpVersion = analysis.agpVersion,
                    kotlinVersion = analysis.kotlinVersion,
                    compileSdk = analysis.compileSdk,
                    buildToolsVersion = analysis.buildToolsVersion,
                    ndkVersion = analysis.ndkVersion
                )
            )
            _uiState.update {
                it.copy(
                    activeAnalysis = analysis,
                    isAnalyzing = false
                )
            }
        }
    }

    fun applyAuthorizedGradleWrapperFix() {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            workspaceManager.applyGradleWrapperFix(File(project.path))
            analyzeActiveProject()
            _uiState.update {
                it.copy(
                    assistedBuild = it.assistedBuild.copy(
                        statusMessage = "gradle-wrapper.properties atualizado com autorização do usuário."
                    )
                )
            }
        }
    }

    // --- File Explorer & Editor ---
    fun browseDirectory(dirPath: String) {
        val project = _uiState.value.activeProject ?: return
        val projectRoot = runCatching { File(project.path).canonicalFile }.getOrNull() ?: return
        val targetDirectory = runCatching { File(dirPath).canonicalFile }.getOrNull() ?: return
        val rootPath = projectRoot.toPath()
        val targetPath = targetDirectory.toPath()
        if (targetPath != rootPath && !targetPath.startsWith(rootPath)) return
        val normalizedTarget = targetDirectory.absolutePath

        _uiState.update { state ->
            if (state.activeProject?.id != project.id) state
            else state.copy(
                fileEditor = state.fileEditor.copy(currentDirectory = normalizedTarget)
            )
        }

        viewModelScope.launch {
            val entries = workspaceManager.listFiles(projectRoot, targetDirectory)
            _uiState.update { state ->
                val stillAtRequestedDirectory = runCatching {
                    File(state.fileEditor.currentDirectory).canonicalFile.toPath() == targetPath
                }.getOrDefault(false)
                if (state.activeProject?.id != project.id || !stillAtRequestedDirectory) state
                else state.copy(
                    fileEditor = state.fileEditor.copy(entries = entries)
                )
            }
        }
    }

    fun navigateUpDirectory() {
        val project = _uiState.value.activeProject ?: return
        val root = runCatching { File(project.path).canonicalFile.toPath() }.getOrNull() ?: return
        val current = runCatching { File(_uiState.value.fileEditor.currentDirectory).canonicalFile }.getOrNull() ?: return
        val currentPath = current.toPath()
        if (currentPath != root && currentPath.startsWith(root)) {
            current.parentFile?.let { parent ->
                val parentPath = runCatching { parent.canonicalFile.toPath() }.getOrNull()
                if (parentPath != null && (parentPath == root || parentPath.startsWith(root))) browseDirectory(parent.absolutePath)
            }
        }
    }

    fun openFile(filePath: String) {
        val project = _uiState.value.activeProject ?: return
        if (_uiState.value.fileEditor.isDirty) {
            _uiState.update {
                it.copy(fileEditor = it.fileEditor.copy(statusMessage = "Salve o rascunho atual antes de abrir outro arquivo."))
            }
            return
        }
        viewModelScope.launch {
            runCatching {
                val target = File(filePath)
                val text = workspaceManager.readTextFile(File(project.path), target)
                target.name to text
            }.onSuccess { (name, text) ->
                _uiState.update {
                    it.copy(
                        fileEditor = it.fileEditor.copy(
                            openedFilePath = filePath,
                            openedFileName = name,
                            editorContent = text,
                            isDirty = false,
                            statusMessage = "Aberto: $name"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        fileEditor = it.fileEditor.copy(statusMessage = err.message ?: "Erro ao abrir arquivo")
                    )
                }
            }
        }
    }

    fun updateEditorContent(newContent: String) {
        _uiState.update {
            it.copy(
                fileEditor = it.fileEditor.copy(
                    editorContent = newContent,
                    isDirty = true
                )
            )
        }
    }

    fun saveOpenedFile() {
        val project = _uiState.value.activeProject ?: return
        val editor = _uiState.value.fileEditor
        if (editor.openedFilePath.isBlank()) return
        viewModelScope.launch {
            runCatching {
                workspaceManager.writeTextFile(File(project.path), File(editor.openedFilePath), editor.editorContent)
            }.onSuccess {
                uiStateRepository.clearEditorDraft(project.id)
                _uiState.update {
                    it.copy(
                        fileEditor = it.fileEditor.copy(
                            isDirty = false,
                            statusMessage = "Salvo com sucesso: ${editor.openedFileName}"
                        )
                    )
                }
                analyzeActiveProject()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        fileEditor = it.fileEditor.copy(statusMessage = "Falha ao salvar: ${err.message}")
                    )
                }
            }
        }
    }

    fun createFileOrFolder(name: String, isDirectory: Boolean) {
        val project = _uiState.value.activeProject ?: return
        val currentDir = _uiState.value.fileEditor.currentDirectory.ifBlank { project.path }
        viewModelScope.launch {
            runCatching {
                workspaceManager.createFileOrFolder(File(project.path), File(currentDir), name, isDirectory)
            }.onSuccess { created ->
                browseDirectory(currentDir)
                if (!isDirectory) openFile(created.absolutePath)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(fileEditor = it.fileEditor.copy(statusMessage = err.message ?: "Erro ao criar"))
                }
            }
        }
    }

    fun deleteFileEntry(path: String) {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            runCatching {
                workspaceManager.deleteEntry(File(project.path), File(path))
            }.onSuccess {
                val cur = _uiState.value.fileEditor.currentDirectory.ifBlank { project.path }
                browseDirectory(cur)
                if (_uiState.value.fileEditor.openedFilePath == path) {
                    _uiState.update {
                        it.copy(
                            fileEditor = it.fileEditor.copy(
                                openedFilePath = "",
                                openedFileName = "",
                                editorContent = "",
                                isDirty = false
                            )
                        )
                    }
                }
            }
        }
    }

    fun executeManualBuild(
        command: String,
        variant: String,
        buildType: String,
        flavor: String,
        keystoreProfile: KeystoreProfileEntity?
    ) {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val settings = securePrefs.settingsFlow.first()
            val runnerToken = securePrefs.getRunnerToken()
            val githubToken = securePrefs.getGithubToken()
            val secretValues = mutableListOf(runnerToken, githubToken)
            if (keystoreProfile != null) {
                secretValues += securePrefs.getKeystoreCredentials(keystoreProfile.id).toList()
            }
            val logs = mutableListOf<String>()
            var staged: TermuxProjectWorkspace.StagedProject? = null
            var signingFileName: String? = null
            var executionCommand = command
            var executionDir = project.path
            var exitCode = 1
            var recordSaved = false
            var artifactFile: File? = null
            val target = settings.executionMode.name
            fun progress(percent: Int, label: String) {
                _uiState.update {
                    it.copy(
                        manualBuildProgressPercent = percent.coerceIn(0, 100),
                        manualBuildProgressLabel = label
                    )
                }
            }
            logs += "NIMATIQ • Início do Build Manual • ${java.util.Date(startMs)}"
            logs += "Projeto: ${project.name} (${project.id}) • Variante: $variant • Destino: $target"
            logs += "Tarefa solicitada: ${redactBuildSecrets(command, secretValues)}"
            _uiState.update {
                it.copy(
                    manualBuildRunning = true,
                    manualBuildProgressPercent = 5,
                    manualBuildProgressLabel = "Iniciando e validando pré-requisitos",
                    manualBuildLogs = logs.toList(),
                    manualBuildExitCode = null,
                    manualBuildResultMessage = "Preparando build..."
                )
            }

            try {
                progress(12, "Preparando workspace para o destino selecionado")
                staged = prepareTermuxProject(project, settings)
                if (staged != null) logs += "Workspace Termux preparado em ${staged!!.linuxPath}."

                progress(22, "Sincronizando fontes com o Runner, se selecionado")
                val runnerSyncError = prepareRemoteRunnerProject(project, settings, runnerToken)
                if (runnerSyncError != null) throw IllegalStateException(runnerSyncError)
                if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER) logs += "Projeto sincronizado com o Runner Linux."

                progress(34, "Preparando assinatura")
                val envExtras = mutableMapOf<String, String>()
                signingFileName = addSigningEnvironment(keystoreProfile, staged, settings, envExtras)
                executionDir = staged?.linuxPath ?: if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER) project.id else project.path
                executionCommand = if (settings.executionMode != ExecutionMode.LOCAL_ANDROID_SHELL) command.replace("./gradlew", "bash ./gradlew") else command
                val safeCommand = redactBuildSecrets(executionCommand, secretValues)
                logs += "Executando: $safeCommand"
                logs += "Diretório: $executionDir"

                progress(52, "Gradle em execução; percentual real depende do próprio Gradle")
                _uiState.update {
                    it.copy(
                        manualBuildLogs = logs.takeLast(500),
                        manualBuildResultMessage = "Compilação em andamento..."
                    )
                }
                runCatching {
                    shellEngine.executeCommandStream(
                        sessionId = "manual_build_${project.id}",
                        rawCommand = executionCommand,
                        currentDir = executionDir,
                        sessionEnv = envExtras,
                        settings = settings,
                        runnerToken = runnerToken,
                        githubToken = githubToken
                    ).collect { update ->
                        if (update.line != null) {
                            logs += redactBuildSecrets(update.line.text, secretValues)
                            _uiState.update {
                                it.copy(
                                    manualBuildLogs = logs.takeLast(500),
                                    manualBuildProgressPercent = 52,
                                    manualBuildProgressLabel = "Gradle em execução; percentual real não disponível"
                                )
                            }
                        }
                        if (update.finishedExitCode != null) exitCode = update.finishedExitCode
                    }
                }.onFailure { error ->
                    exitCode = 1
                    logs += "Erro ao executar o comando: ${redactBuildSecrets(error.message ?: "erro desconhecido", secretValues)}"
                }

                if (staged != null && exitCode == 0) {
                    runCatching { termuxWorkspace.importBuildArtifacts(staged!!, File(project.path)) }
                        .onSuccess { logs += "Artefatos do Termux importados para o workspace do projeto." }
                        .onFailure { logs += "Não foi possível copiar o APK/AAB para o Nimatiq: ${it.message}" }
                }
                if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER && exitCode == 0) {
                    progress(76, "Baixando o artefato do Runner")
                    val downloadError = downloadRemoteRunnerArtifact(project, buildType, executionCommand, settings, runnerToken)
                    if (downloadError != null) logs += downloadError else logs += "Artefato baixado do Runner Linux."
                }
                if (staged != null && signingFileName != null && exitCode != 124) {
                    runCatching { termuxWorkspace.removeStagedKeystore(staged!!, signingFileName!!) }
                        .onFailure { logs += "Aviso: falha ao limpar keystore temporário: ${it.message}" }
                    signingFileName = null
                }

                progress(88, "Verificando artefato e código de saída")
                artifactFile = findGeneratedArtifact(File(project.path), buildType)
                val artifactExists = artifactFile != null && artifactFile!!.isFile && artifactFile!!.length() > 0L
                val verification = artifactFile?.let { apk ->
                    runCatching { verifyBuiltApk(project, apk, settings, runnerToken) }
                        .getOrElse { BuildArtifactVerification(message = "Não foi possível verificar o APK: ${it.message ?: "erro inesperado"}") }
                }
                verification?.let { logs += "Verificação do APK: ${it.status} • ${it.message}" }
                val expectsArtifact = command.contains("assemble", ignoreCase = true) || command.contains("bundle", ignoreCase = true)
                val finalStatus = when {
                    exitCode != 0 -> "FAILED"
                    expectsArtifact && !artifactExists -> "FAILED"
                    else -> "SUCCESS"
                }
                val resultMessage = when {
                    finalStatus == "SUCCESS" && artifactExists -> "Compilação concluída. Artefato localizado: ${artifactFile!!.name} (${artifactFile!!.length()} bytes)."
                    finalStatus == "SUCCESS" -> "Tarefa Gradle concluída com exit code 0."
                    exitCode == 0 && expectsArtifact && !artifactExists -> "Gradle retornou 0, mas nenhum APK/AAB foi localizado em build/outputs/."
                    settings.executionMode == ExecutionMode.LOCAL_ANDROID_SHELL -> "Falha (exit $exitCode): o Shell Android local não é um backend Gradle completo. Use Termux, Debian/AVF ou GitHub Actions."
                    else -> "Build manual falhou com exit code $exitCode. Consulte o log completo no Histórico de Builds."
                }
                val finalMessage = buildString {
                    append("Resultado da compilação: ")
                    append(resultMessage)
                    append("\nResultado da verificação: ")
                    if (verification != null) append("${verification.status} • ${verification.message}")
                    else append("NOT_VERIFIED • Nenhum APK disponível para inspeção.")
                }
                logs += "Resultado: $finalStatus • exit code $exitCode • ${System.currentTimeMillis() - startMs} ms"
                logs += finalMessage
                artifactFile?.let { logs += "Artefato: ${it.absolutePath} • ${it.length()} bytes" }

                val record = saveBuildRecord(
                    project = project,
                    variant = variant,
                    buildType = buildType,
                    flavor = flavor,
                    command = redactBuildSecrets(executionCommand, secretValues),
                    executionTarget = target,
                    exitCode = exitCode,
                    durationMs = System.currentTimeMillis() - startMs,
                    status = finalStatus,
                    artifact = artifactFile,
                    keystoreProfile = keystoreProfile,
                    logs = logs,
                    verification = verification
                )
                recordSaved = true

                progress(100, if (finalStatus == "SUCCESS") "Build finalizado com sucesso" else "Build finalizado com falha • registro ${record.id.take(8)}")
                _uiState.update {
                    it.copy(
                        manualBuildRunning = false,
                        manualBuildProgressPercent = 100,
                        manualBuildExitCode = exitCode,
                        manualBuildResultMessage = finalMessage,
                        manualBuildLogs = logs.takeLast(500)
                    )
                }
            } catch (error: Exception) {
                val message = redactBuildSecrets(error.message ?: "Falha inesperada durante a preparação do build.", secretValues)
                logs += "FALHA DE PRÉ-REQUISITO/EXECUÇÃO: $message"
                logs += "Resultado: FAILED • exit code $exitCode • ${System.currentTimeMillis() - startMs} ms"
                if (!recordSaved) {
                    val record = saveBuildRecord(
                        project = project,
                        variant = variant,
                        buildType = buildType,
                        flavor = flavor,
                        command = redactBuildSecrets(executionCommand, secretValues),
                        executionTarget = target,
                        exitCode = exitCode,
                        durationMs = System.currentTimeMillis() - startMs,
                        status = "FAILED",
                        artifact = null,
                        keystoreProfile = keystoreProfile,
                        logs = logs
                    )
                    recordSaved = true
                    _uiState.update {
                        it.copy(
                            manualBuildRunning = false,
                            manualBuildProgressPercent = 100,
                            manualBuildProgressLabel = "Falha registrada • ${record.id.take(8)}",
                            manualBuildExitCode = exitCode,
                            manualBuildResultMessage = "Build não concluído: $message",
                            manualBuildLogs = logs.takeLast(500)
                        )
                    }
                }
            } finally {
                if (staged != null && signingFileName != null && exitCode != 124) {
                    runCatching { termuxWorkspace.removeStagedKeystore(staged!!, signingFileName!!) }
                }
                if (!recordSaved) {
                    _uiState.update {
                        it.copy(
                            manualBuildRunning = false,
                            manualBuildProgressPercent = 100,
                            manualBuildProgressLabel = "Build encerrado",
                            manualBuildExitCode = exitCode,
                            manualBuildLogs = logs.takeLast(500)
                        )
                    }
                }
            }
        }
    }

    // --- Assisted Build 12-Step Wizard ---
    fun setAssistedBuildType(buildType: String) {
        _uiState.update {
            it.copy(assistedBuild = it.assistedBuild.copy(selectedBuildType = buildType))
        }
    }

    fun executeAssistedBuild(keystoreProfile: KeystoreProfileEntity?) {
        val project = _uiState.value.activeProject ?: return
        val assisted = _uiState.value.assistedBuild
        val selectedBuildType = assisted.selectedBuildType
        val task = if (selectedBuildType == "release") "./gradlew assembleRelease --stacktrace --console=plain"
        else "./gradlew assembleDebug --stacktrace --console=plain"

        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val settings = securePrefs.settingsFlow.first()
            val runnerToken = securePrefs.getRunnerToken()
            val githubToken = securePrefs.getGithubToken()
            val secretValues = mutableListOf(runnerToken, githubToken)
            if (keystoreProfile != null) secretValues += securePrefs.getKeystoreCredentials(keystoreProfile.id).toList()
            val logs = mutableListOf<String>()
            var staged: TermuxProjectWorkspace.StagedProject? = null
            var signingFileName: String? = null
            var executionTask = task
            var executionDir = project.path
            var exitCode = 1
            var recordSaved = false
            var artifact: File? = null
            val target = settings.executionMode.name
            fun progress(percent: Int, label: String) {
                _uiState.update { current ->
                    current.copy(assistedBuild = current.assistedBuild.copy(
                        buildProgressPercent = percent.coerceIn(0, 100),
                        buildProgressLabel = label
                    ))
                }
            }
            logs += "NIMATIQ • Início do Build Assistido • ${java.util.Date(startMs)}"
            logs += "Projeto: ${project.name} (${project.id}) • Tipo: $selectedBuildType • Flavor: ${assisted.selectedFlavor.ifBlank { "padrão" }} • Destino: $target"
            logs += "Tarefa solicitada: ${redactBuildSecrets(task, secretValues)}"
            _uiState.update { current ->
                current.copy(assistedBuild = current.assistedBuild.copy(
                    currentStep = 10,
                    buildRunning = true,
                    buildProgressPercent = 5,
                    buildProgressLabel = "Iniciando e validando pré-requisitos",
                    buildLogs = logs.toList(),
                    lastExitCode = null,
                    verifiedArtifactPath = "",
                    verifiedArtifactSize = 0L,
                    lastBuildRecordId = "",
                    statusMessage = "Preparando Build Assistido..."
                ))
            }

            try {
                if (selectedBuildType == "release" && keystoreProfile == null) {
                    val message = "Build Release exige um perfil de assinatura no Keystore Manager. Nenhum comando Gradle foi executado."
                    logs += "PRÉ-REQUISITO FALTANTE: $message"
                    logs += "Resultado: FAILED • exit code 1 • ${System.currentTimeMillis() - startMs} ms"
                    val record = saveBuildRecord(
                        project = project,
                        variant = selectedBuildType,
                        buildType = selectedBuildType,
                        flavor = assisted.selectedFlavor,
                        command = task,
                        executionTarget = target,
                        exitCode = 1,
                        durationMs = System.currentTimeMillis() - startMs,
                        status = "FAILED",
                        artifact = null,
                        keystoreProfile = null,
                        logs = logs
                    )
                    recordSaved = true
                    _uiState.update { current ->
                        current.copy(assistedBuild = current.assistedBuild.copy(
                            currentStep = 11,
                            buildRunning = false,
                            buildProgressPercent = 100,
                            buildProgressLabel = "Pré-requisito ausente • falha registrada",
                            buildLogs = logs.takeLast(500),
                            lastExitCode = 1,
                            lastBuildRecordId = record.id,
                            statusMessage = message
                        ))
                    }
                    return@launch
                }

                progress(14, "Preparando workspace para o destino selecionado")
                staged = prepareTermuxProject(project, settings)
                if (staged != null) logs += "Workspace Termux preparado em ${staged!!.linuxPath}."

                progress(25, "Sincronizando projeto com o Runner, se selecionado")
                val runnerSyncError = prepareRemoteRunnerProject(project, settings, runnerToken)
                if (runnerSyncError != null) throw IllegalStateException(runnerSyncError)
                if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER) logs += "Projeto sincronizado com o Runner Linux."

                progress(36, "Preparando assinatura")
                val envExtras = mutableMapOf<String, String>()
                signingFileName = addSigningEnvironment(keystoreProfile, staged, settings, envExtras)
                executionTask = if (settings.executionMode != ExecutionMode.LOCAL_ANDROID_SHELL) task.replace("./gradlew", "bash ./gradlew") else task
                executionDir = staged?.linuxPath ?: if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER) project.id else project.path
                val safeTask = redactBuildSecrets(executionTask, secretValues)
                logs += "Executando: $safeTask"
                logs += "Diretório: $executionDir"

                progress(52, "Gradle em execução; percentual real depende do próprio Gradle")
                _uiState.update { current -> current.copy(assistedBuild = current.assistedBuild.copy(
                    buildLogs = logs.takeLast(500),
                    statusMessage = "Compilação em andamento..."
                )) }
                runCatching {
                    shellEngine.executeCommandStream(
                        sessionId = "assisted_${project.id}",
                        rawCommand = executionTask,
                        currentDir = executionDir,
                        sessionEnv = envExtras,
                        settings = settings,
                        runnerToken = runnerToken,
                        githubToken = githubToken
                    ).collect { update ->
                        if (update.line != null) {
                            logs += redactBuildSecrets(update.line.text, secretValues)
                            _uiState.update { current -> current.copy(assistedBuild = current.assistedBuild.copy(
                                buildLogs = logs.takeLast(500),
                                buildProgressPercent = 52,
                                buildProgressLabel = "Gradle em execução; percentual real não disponível"
                            )) }
                        }
                        if (update.finishedExitCode != null) exitCode = update.finishedExitCode
                    }
                }.onFailure { error ->
                    exitCode = 1
                    logs += "Erro ao executar o comando: ${redactBuildSecrets(error.message ?: "erro desconhecido", secretValues)}"
                }

                if (staged != null && exitCode == 0) {
                    runCatching { termuxWorkspace.importBuildArtifacts(staged!!, File(project.path)) }
                        .onSuccess { logs += "Artefatos do Termux importados para o workspace do projeto." }
                        .onFailure { logs += "Não foi possível importar o APK/AAB de volta: ${it.message}" }
                }
                if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER && exitCode == 0) {
                    progress(76, "Baixando o APK/AAB do Runner")
                    val downloadError = downloadRemoteRunnerArtifact(project, selectedBuildType, executionTask, settings, runnerToken)
                    if (downloadError != null) logs += downloadError else logs += "Artefato baixado do Runner Linux."
                }
                if (staged != null && signingFileName != null && exitCode != 124) {
                    runCatching { termuxWorkspace.removeStagedKeystore(staged!!, signingFileName!!) }
                        .onFailure { logs += "Aviso: falha ao limpar keystore temporário: ${it.message}" }
                    signingFileName = null
                }

                progress(88, "Verificando APK/AAB e código de saída")
                artifact = findGeneratedArtifact(File(project.path), selectedBuildType)
                val artifactExists = artifact != null && artifact!!.isFile && artifact!!.length() > 0L
                val verification = artifact?.let { apk ->
                    runCatching { verifyBuiltApk(project, apk, settings, runnerToken) }
                        .getOrElse { BuildArtifactVerification(message = "Não foi possível verificar o APK: ${it.message ?: "erro inesperado"}") }
                }
                verification?.let { logs += "Verificação do APK: ${it.status} • ${it.message}" }
                val success = exitCode == 0 && artifactExists
                val resultMessage = when {
                    success -> "Build concluído. Artefato localizado: ${artifact!!.name} (${artifact!!.length()} bytes)."
                    exitCode == 0 -> "Gradle retornou 0, mas não foi encontrado APK/AAB em build/outputs/."
                    settings.executionMode == ExecutionMode.LOCAL_ANDROID_SHELL -> "Falha (exit $exitCode): o Shell Android não é um backend Gradle. Conecte Termux/Runner Linux ou use GitHub Actions."
                    else -> "Compilação falhou (exit $exitCode). Consulte o log completo no Histórico de Builds."
                }
                val finalMessage = buildString {
                    append("Resultado da compilação: ")
                    append(resultMessage)
                    append("\nResultado da verificação: ")
                    if (verification != null) append("${verification.status} • ${verification.message}")
                    else append("NOT_VERIFIED • Nenhum APK disponível para inspeção.")
                }
                val status = if (success) "SUCCESS" else "FAILED"
                logs += "Resultado: $status • exit code $exitCode • ${System.currentTimeMillis() - startMs} ms"
                logs += finalMessage
                artifact?.let { logs += "Artefato: ${it.absolutePath} • ${it.length()} bytes" }

                val record = saveBuildRecord(
                    project = project,
                    variant = selectedBuildType,
                    buildType = selectedBuildType,
                    flavor = assisted.selectedFlavor,
                    command = redactBuildSecrets(executionTask, secretValues),
                    executionTarget = target,
                    exitCode = exitCode,
                    durationMs = System.currentTimeMillis() - startMs,
                    status = status,
                    artifact = artifact,
                    keystoreProfile = keystoreProfile,
                    logs = logs,
                    verification = verification
                )
                recordSaved = true

                if (success) {
                    _uiState.update { current -> current.copy(assistedBuild = current.assistedBuild.copy(
                        currentStep = 12,
                        buildRunning = false,
                        buildProgressPercent = 100,
                        buildProgressLabel = "Build concluído com sucesso",
                        buildLogs = logs.takeLast(500),
                        lastExitCode = exitCode,
                        lastBuildRecordId = record.id,
                        verifiedArtifactPath = artifact!!.absolutePath,
                        verifiedArtifactSize = artifact!!.length(),
                        statusMessage = finalMessage
                    )) }
                } else {
                    _uiState.update { current -> current.copy(assistedBuild = current.assistedBuild.copy(
                        currentStep = 11,
                        buildRunning = false,
                        buildProgressPercent = 100,
                        buildProgressLabel = "Build encerrado • log completo salvo no Histórico",
                        buildLogs = logs.takeLast(500),
                        lastExitCode = exitCode,
                        lastBuildRecordId = record.id,
                        statusMessage = finalMessage
                    )) }
                }
            } catch (error: Exception) {
                val message = redactBuildSecrets(error.message ?: "Falha inesperada durante a preparação do build.", secretValues)
                logs += "FALHA DE PRÉ-REQUISITO/EXECUÇÃO: $message"
                logs += "Resultado: FAILED • exit code $exitCode • ${System.currentTimeMillis() - startMs} ms"
                if (!recordSaved) {
                    val record = saveBuildRecord(
                        project = project,
                        variant = selectedBuildType,
                        buildType = selectedBuildType,
                        flavor = assisted.selectedFlavor,
                        command = redactBuildSecrets(executionTask, secretValues),
                        executionTarget = target,
                        exitCode = exitCode,
                        durationMs = System.currentTimeMillis() - startMs,
                        status = "FAILED",
                        artifact = null,
                        keystoreProfile = keystoreProfile,
                        logs = logs
                    )
                    recordSaved = true
                    _uiState.update { current -> current.copy(assistedBuild = current.assistedBuild.copy(
                        currentStep = 11,
                        buildRunning = false,
                        buildProgressPercent = 100,
                        buildProgressLabel = "Falha registrada • log completo salvo no Histórico",
                        buildLogs = logs.takeLast(500),
                        lastExitCode = exitCode,
                        lastBuildRecordId = record.id,
                        statusMessage = "Build não iniciado/concluído: $message",
                    )) }
                }
            } finally {
                if (staged != null && signingFileName != null && exitCode != 124) {
                    runCatching { termuxWorkspace.removeStagedKeystore(staged!!, signingFileName!!) }
                }
                if (!recordSaved) {
                    _uiState.update { current -> current.copy(assistedBuild = current.assistedBuild.copy(
                        currentStep = 11,
                        buildRunning = false,
                        buildProgressPercent = 100,
                        buildProgressLabel = "Build encerrado",
                        buildLogs = logs.takeLast(500),
                        lastExitCode = exitCode
                    )) }
                }
            }
        }
    }

    private suspend fun verifyBuiltApk(
        project: ProjectEntity,
        artifact: File,
        settings: com.example.data.local.EnvironmentSettings,
        runnerToken: String
    ): BuildArtifactVerification {
        val base = runCatching {
            appBaseDao.getBaseForProject(project.id) ?: ensureInternalAppBaseForProject(project)
        }.getOrNull()
        val artifactHash = runCatching { sha256File(artifact) }.getOrDefault("")
        if (!artifact.extension.equals("apk", ignoreCase = true)) {
            return BuildArtifactVerification(
                appBaseId = base?.id.orEmpty(), artifactSha256 = artifactHash,
                status = "NOT_VERIFIED", message = "O artefato gerado não é um APK; os metadados de instalação não foram verificados."
            )
        }

        val info = runCatching { keystoreEngine.inspectApk(artifact) }.getOrNull()
            ?: return BuildArtifactVerification(
                appBaseId = base?.id.orEmpty(), artifactSha256 = artifactHash,
                status = "NOT_VERIFIED", message = "O APK foi gerado, mas não foi possível ler seus metadados neste aparelho."
            )

        val remoteSignature = if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER) {
            runCatching { verifyApkWithRunner(project, artifactHash, settings, runnerToken) }
                .getOrElse { RemoteApkSignatureResult("UNVERIFIED", message = "O Runner não conseguiu verificar criptograficamente a assinatura.") }
        } else {
            RemoteApkSignatureResult("UNVERIFIED", message = "O apksigner do Runner Debian não foi executado neste destino de build.")
        }
        val signatureStatus = when {
            remoteSignature.status == "VALID" -> "VALID"
            remoteSignature.status == "INVALID" -> "INVALID"
            !info.isSigned -> "UNSIGNED"
            else -> "UNVERIFIED"
        }
        val observedCert = remoteSignature.certificateSha256.ifBlank { info.certSha256 }
        val candidate = ApkArtifactSnapshot(
            applicationId = info.packageName,
            versionName = info.versionName,
            versionCode = info.versionCode,
            certificateSha256 = observedCert,
            artifactSha256 = artifactHash,
            signatureStatus = signatureStatus
        )
        val reference = base?.currentReferenceId?.takeIf { it.isNotBlank() }
            ?.let { id -> runCatching { apkReferenceDao.getReferenceById(id) }.getOrNull() }
            ?.takeIf { it.baseId == base?.id }
            ?.let {
                ApkArtifactSnapshot(
                    applicationId = it.applicationId,
                    versionName = it.versionName,
                    versionCode = it.versionCode,
                    certificateSha256 = it.certificateSha256,
                    artifactSha256 = it.artifactSha256,
                    signatureStatus = it.signatureStatus
                )
            }
        val comparison = ApkCompatibility.compare(reference, candidate)
        val warnings = comparison.warnings.toMutableList()
        if (base?.expectedApplicationId?.isNotBlank() == true && info.packageName != base.expectedApplicationId) {
            warnings += "O applicationId não corresponde ao esperado nesta base (${base.expectedApplicationId})."
        }
        if (signatureStatus != "VALID" && remoteSignature.message.isNotBlank()) {
            warnings += remoteSignature.message
        }
        if (reference == null && signatureStatus == "INVALID") warnings += "A assinatura do APK não passou na verificação criptográfica."
        if (reference == null && signatureStatus == "UNSIGNED") warnings += "O APK não apresentou um certificado de assinatura legível."
        val effectiveStatus = when {
            warnings.isNotEmpty() -> ApkCompatibility.STATUS_WARNING
            base == null -> ApkCompatibility.STATUS_NOT_VERIFIED
            signatureStatus != "VALID" -> ApkCompatibility.STATUS_NOT_VERIFIED
            reference == null -> ApkCompatibility.STATUS_NO_REFERENCE
            else -> ApkCompatibility.STATUS_COMPATIBLE
        }
        val baseContext = if (base == null) "" else "Base: '${base.name}'."
        val referenceContext = when {
            base == null -> "APK lido, mas não há uma base de aplicativo associada a este projeto."
            reference == null -> "Primeira build registrada para esta base; ainda não há APK anterior para comparar."
            else -> "Referência comparada: ${reference.applicationId.ifBlank { "applicationId indisponível" }} • ${reference.versionName.ifBlank { "versionName indisponível" }} (${reference.versionCode})."
        }
        val message = when {
            effectiveStatus == ApkCompatibility.STATUS_WARNING -> listOf(baseContext, referenceContext, warnings.distinct().joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
            effectiveStatus == ApkCompatibility.STATUS_NOT_VERIFIED -> listOf(baseContext, referenceContext, "Metadados lidos, mas não foi possível confirmar a compatibilidade completa.", remoteSignature.message).filter { it.isNotBlank() }.joinToString(" ")
            effectiveStatus == ApkCompatibility.STATUS_NO_REFERENCE -> listOf(baseContext, referenceContext).filter { it.isNotBlank() }.joinToString(" ")
            else -> listOf(baseContext, referenceContext, comparison.message).filter { it.isNotBlank() }.joinToString(" ")
        }
        return BuildArtifactVerification(
            appBaseId = base?.id.orEmpty(),
            applicationId = info.packageName,
            versionName = info.versionName,
            versionCode = info.versionCode,
            certificateSha256 = observedCert,
            signatureStatus = signatureStatus,
            artifactSha256 = artifactHash,
            status = effectiveStatus,
            message = message
        )
    }

    private suspend fun verifyApkWithRunner(
        project: ProjectEntity,
        expectedArtifactSha256: String,
        settings: com.example.data.local.EnvironmentSettings,
        runnerToken: String
    ): RemoteApkSignatureResult {
        val expectedHash = expectedArtifactSha256.filter(Char::isLetterOrDigit).lowercase()
        if (expectedHash.length != 64) {
            return RemoteApkSignatureResult("UNVERIFIED", message = "O hash local do APK está indisponível; não é seguro associar a verificação remota a um arquivo específico.")
        }
        val command = """
            set +e
            SDK="${'$'}{ANDROID_HOME:-${'$'}{ANDROID_SDK_ROOT:-}}"
            APK_CANDIDATES="${'$'}(for ROOT in app/build/outputs/apk android/app/build/outputs/apk build/app/build/outputs/apk build/app/outputs/flutter-apk; do [ -d "${'$'}ROOT" ] && find "${'$'}ROOT" -type f -name '*.apk' -print; done | sort -u)"
            if [ -z "${'$'}APK_CANDIDATES" ]; then echo '__NIMATIQ_APKSIGNER__=NO_APK'; exit 0; fi
            APK=""
            while IFS= read -r CANDIDATE; do
                [ -f "${'$'}CANDIDATE" ] || continue
                HASH="${'$'}(sha256sum "${'$'}CANDIDATE" 2>/dev/null | awk '{print tolower(${'$'}1)}')"
                if [ "${'$'}HASH" = "${expectedHash}" ]; then APK="${'$'}CANDIDATE"; break; fi
            done <<__NIMATIQ_APK_CANDIDATES__
            ${'$'}APK_CANDIDATES
            __NIMATIQ_APK_CANDIDATES__
            if [ -z "${'$'}APK" ]; then echo '__NIMATIQ_APKSIGNER__=HASH_MISMATCH'; exit 0; fi
            SIGNER="${'$'}(command -v apksigner 2>/dev/null)"
            if [ -z "${'$'}SIGNER" ] && [ -n "${'$'}SDK" ]; then SIGNER="${'$'}(find "${'$'}SDK/build-tools" -type f -name apksigner 2>/dev/null | sort -V | tail -n 1)"; fi
            if [ -z "${'$'}SIGNER" ]; then echo '__NIMATIQ_APKSIGNER__=UNAVAILABLE'; exit 0; fi
            "${'$'}SIGNER" verify --verbose --print-certs "${'$'}APK" 2>&1
            RC=${'$'}?
            echo "__NIMATIQ_APKSIGNER_RC__=${'$'}RC"
            exit 0
        """.trimIndent()
        val output = mutableListOf<String>()
        shellEngine.executeCommandStream(
            sessionId = "apk_verify_${project.id}_${System.currentTimeMillis()}",
            rawCommand = command,
            currentDir = project.id,
            sessionEnv = emptyMap(),
            settings = settings,
            runnerToken = runnerToken,
            githubToken = ""
        ).collect { update ->
            update.line?.text?.let(output::add)
        }
        val joined = output.joinToString("\n")
        if (joined.contains("__NIMATIQ_APKSIGNER__=UNAVAILABLE")) {
            return RemoteApkSignatureResult("UNVERIFIED", message = "apksigner não está disponível no Runner.")
        }
        if (joined.contains("__NIMATIQ_APKSIGNER__=NO_APK")) {
            return RemoteApkSignatureResult("UNVERIFIED", message = "O Runner não localizou o APK para verificar.")
        }
        if (joined.contains("__NIMATIQ_APKSIGNER__=HASH_MISMATCH")) {
            return RemoteApkSignatureResult("UNVERIFIED", message = "Nenhum APK do Runner corresponde ao SHA-256 do artefato copiado ao histórico; assinatura não associada ao arquivo.")
        }
        val rc = Regex("__NIMATIQ_APKSIGNER_RC__=(\\d+)").find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val digest = Regex("Signer #[0-9]+ certificate SHA-256 digest:\\s*([0-9a-fA-F:]+)")
            .find(joined)?.groupValues?.getOrNull(1).orEmpty()
        return when {
            rc == 0 && digest.isNotBlank() -> RemoteApkSignatureResult("VALID", digest, "apksigner verificou a assinatura no Runner.")
            rc != null -> RemoteApkSignatureResult("INVALID", digest, "apksigner retornou erro ao verificar a assinatura.")
            else -> RemoteApkSignatureResult("UNVERIFIED", digest, "Não houve resultado estruturado do apksigner.")
        }
    }

    private suspend fun sha256File(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun saveBuildRecord(
        project: ProjectEntity,
        variant: String,
        buildType: String,
        flavor: String,
        command: String,
        executionTarget: String,
        exitCode: Int,
        durationMs: Long,
        status: String,
        artifact: File?,
        keystoreProfile: KeystoreProfileEntity?,
        logs: List<String>,
        verification: BuildArtifactVerification? = null
    ): BuildRecordEntity {
        val analysis = _uiState.value.activeAnalysis
        val fullLog = logs.joinToString("\n").trimEnd()
        val baseId = verification?.appBaseId?.takeIf { it.isNotBlank() }
            ?: appBaseDao.getBaseForProject(project.id)?.id.orEmpty()
        val record = BuildRecordEntity(
            id = UUID.randomUUID().toString(),
            projectId = project.id,
            projectName = project.name,
            variant = variant,
            buildType = buildType,
            flavor = flavor,
            command = command,
            executionTarget = executionTarget,
            status = status,
            exitCode = exitCode,
            durationMs = durationMs,
            artifactPath = artifact?.absolutePath.orEmpty(),
            artifactSizeBytes = artifact?.length() ?: 0L,
            appVersion = analysis?.versionName ?: "1.0",
            applicationId = analysis?.packageName ?: project.packageName,
            signingAlias = keystoreProfile?.keyAlias ?: if (buildType == "debug") "androiddebugkey" else "",
            signingFingerprint = keystoreProfile?.sha256Fingerprint.orEmpty(),
            logSummary = fullLog.lineSequence().toList().takeLast(12).joinToString("\n"),
            logFull = fullLog,
            appBaseId = baseId,
            observedApplicationId = verification?.applicationId.orEmpty(),
            observedVersionName = verification?.versionName.orEmpty(),
            observedVersionCode = verification?.versionCode,
            observedSigningSha256 = verification?.certificateSha256.orEmpty(),
            observedSignatureStatus = verification?.signatureStatus ?: "UNKNOWN",
            artifactSha256 = verification?.artifactSha256.orEmpty(),
            verificationStatus = verification?.status ?: "NOT_VERIFIED",
            verificationMessage = verification?.message.orEmpty()
        )
        buildRecordDao.insertBuild(record)
        return record
    }

    private fun redactBuildSecrets(text: String, secrets: List<String>): String {
        var safe = text
        secrets.asSequence().filter { it.length >= 4 }.distinct().forEach { secret ->
            safe = safe.replace(secret, "[REDACTED]")
        }
        safe = safe.replace(Regex("(?i)(Bearer\\s+)[A-Za-z0-9._~+/-]{8,}={0,2}"), "$1[REDACTED]")
        safe = safe.replace(Regex("(?i)gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,}"), "[REDACTED_GITHUB_TOKEN]")
        safe = safe.replace(Regex("(?i)AIza[0-9A-Za-z_-]{20,}"), "[REDACTED_API_KEY]")
        safe = safe.replace(
            Regex("(?i)(NIMATIQ_RUNNER_TOKEN|GITHUB_TOKEN|GEMINI_API_KEY|GOOGLE_API_KEY|KEY_PASSWORD|STORE_PASSWORD|PASSWORD)\\s*[=:]\\s*[^\\s]+"),
            "$1=[REDACTED]"
        )
        return safe
    }

    fun deleteBuildRecord(record: BuildRecordEntity) {
        viewModelScope.launch {
            if (record.artifactPath.isNotBlank()) {
                runCatching { File(record.artifactPath).delete() }
            }
            buildRecordDao.deleteBuildById(record.id)
        }
    }

    fun compareBuilds(first: BuildRecordEntity, second: BuildRecordEntity) {
        _uiState.update { it.copy(comparedBuilds = first to second) }
    }

    fun clearComparison() {
        _uiState.update { it.copy(comparedBuilds = null) }
    }

    private suspend fun prepareTermuxProject(
        project: ProjectEntity,
        settings: com.example.data.local.EnvironmentSettings
    ): TermuxProjectWorkspace.StagedProject? {
        if (settings.executionMode != ExecutionMode.TERMUX) return null
        require(settings.termuxSharedTreeUri.isNotBlank() && settings.termuxSharedRootPath.isNotBlank()) {
            "Antes de compilar no Termux, selecione uma pasta compartilhada em Configurações."
        }
        return termuxWorkspace.stageProject(
            source = File(project.path),
            treeUri = Uri.parse(settings.termuxSharedTreeUri),
            sharedRootPath = settings.termuxSharedRootPath,
            projectId = project.id
        )
    }

    private suspend fun prepareRemoteRunnerProject(
        project: ProjectEntity,
        settings: com.example.data.local.EnvironmentSettings,
        runnerToken: String
    ): String? {
        if (settings.executionMode != ExecutionMode.REMOTE_LINUX_RUNNER) return null
        return shellEngine.syncWorkspaceToRunner(File(project.path), project.id, settings, runnerToken)
    }

    private suspend fun downloadRemoteRunnerArtifact(
        project: ProjectEntity,
        buildType: String,
        command: String,
        settings: com.example.data.local.EnvironmentSettings,
        runnerToken: String
    ): String? {
        if (settings.executionMode != ExecutionMode.REMOTE_LINUX_RUNNER) return null
        val kind = if (command.contains("bundle", ignoreCase = true)) "aab" else "apk"
        val folder = if (kind == "aab") "app/build/outputs/bundle/$buildType" else "app/build/outputs/apk/$buildType"
        val target = File(project.path, "$folder/nimatiq-${project.id}.$kind")
        return shellEngine.downloadRunnerArtifact(project.id, kind, target, settings, runnerToken)
    }

    private suspend fun addSigningEnvironment(
        profile: KeystoreProfileEntity?,
        staged: TermuxProjectWorkspace.StagedProject?,
        settings: com.example.data.local.EnvironmentSettings,
        env: MutableMap<String, String>
    ): String? {
        if (profile == null) return null
        val (storePass, keyPass) = securePrefs.getKeystoreCredentials(profile.id)
        val keyFileName = if (staged != null) ".nimatiq-signing-${UUID.randomUUID()}.p12" else ""
        if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER) {
            val keyFile = File(profile.keystorePath)
            require(keyFile.isFile) { "O arquivo do keystore não está disponível no aparelho." }
            env["NIMATIQ_KEYSTORE_BASE64"] = Base64.encodeToString(keyFile.readBytes(), Base64.NO_WRAP)
        } else {
            env["KEYSTORE_PATH"] = if (staged != null) {
                termuxWorkspace.copyKeystoreToStaging(File(profile.keystorePath), staged, keyFileName)
            } else {
                profile.keystorePath
            }
        }
        env["KEY_ALIAS"] = profile.keyAlias
        if (storePass.isNotBlank()) env["STORE_PASSWORD"] = storePass
        if (keyPass.isNotBlank()) env["KEY_PASSWORD"] = keyPass
        return keyFileName.takeIf { it.isNotBlank() }
    }

    private fun findGeneratedArtifact(projectDir: File, buildType: String): File? {
        val outputDirs = listOf(
            File(projectDir, "app/build/outputs/apk/$buildType"),
            File(projectDir, "app/build/outputs/bundle/$buildType"),
            File(projectDir, "android/app/build/outputs/apk/$buildType"),
            File(projectDir, "build/app/outputs/flutter-apk")
        )
        for (dir in outputDirs) {
            if (dir.exists() && dir.isDirectory) {
                val found = dir.walkTopDown().firstOrNull {
                    it.isFile && (it.extension == "apk" || it.extension == "aab") && it.length() > 0L
                }
                if (found != null) return found
            }
        }
        return null
    }
}
