package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BuildRecordDao
import com.example.data.local.BuildRecordEntity
import com.example.data.local.AppBaseDao
import com.example.data.local.KeystoreProfileDao
import com.example.data.local.KeystoreProfileEntity
import com.example.data.local.ProjectDao
import com.example.data.local.ProjectEntity
import com.example.data.local.SecurePreferencesManager
import com.example.engine.BackendRunnerTemplates
import com.example.engine.CreateRepositoryRequest
import com.example.engine.CreateRefRequest
import com.example.engine.GitHubApiClient
import com.example.engine.GitHubLocalFile
import com.example.engine.GitHubRepoDto
import com.example.engine.KeystoreCryptoEngine
import com.example.engine.ProjectWorkspaceManager
import com.example.engine.UpdateRepositoryRequest
import com.example.engine.WorkflowDispatchRequest
import com.example.ui.state.KeystoreAndGitHubUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class KeystoreAndGitHubViewModel(
    private val keystoreDao: KeystoreProfileDao,
    private val projectDao: ProjectDao,
    private val appBaseDao: AppBaseDao,
    private val buildRecordDao: BuildRecordDao,
    private val keystoreEngine: KeystoreCryptoEngine,
    private val securePrefs: SecurePreferencesManager,
    private val gitHubClient: GitHubApiClient,
    private val workspaceManager: ProjectWorkspaceManager
) : ViewModel() {

    val keystores: StateFlow<List<KeystoreProfileEntity>> = keystoreDao.observeAllKeystores()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(KeystoreAndGitHubUiState())
    val uiState: StateFlow<KeystoreAndGitHubUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedToken = securePrefs.getGithubToken()
            if (savedToken.isNotBlank()) {
                connectGithubWithToken(savedToken, persist = false)
            }
        }
    }

    // --- Keystore Management ---
    fun updateKeystoreOrganization(profile: KeystoreProfileEntity, category: String, usageType: String) {
        viewModelScope.launch {
            keystoreDao.upsertKeystore(profile.copy(category = category.trim(), usageType = usageType))
        }
    }

    fun createNewKeystore(
        aliasLabel: String,
        fileName: String,
        keyAlias: String,
        storePass: String,
        keyPass: String,
        commonName: String,
        organization: String,
        country: String,
        validityYears: Int,
        boundProjectId: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKeystoreBusy = true, keystoreStatusMessage = "Gerando par RSA 2048 e certificado X.509...") }
            runCatching {
                val (file, info) = keystoreEngine.createPkcs12Keystore(
                    fileName = fileName,
                    alias = keyAlias,
                    storePass = storePass,
                    keyPass = keyPass,
                    commonName = commonName,
                    organization = organization,
                    country = country,
                    validityYears = validityYears
                )
                val profileId = UUID.randomUUID().toString()
                securePrefs.saveKeystoreCredentials(profileId, storePass, keyPass)
                val entity = KeystoreProfileEntity(
                    id = profileId,
                    aliasLabel = aliasLabel.ifBlank { keyAlias },
                    keystorePath = file.absolutePath,
                    keyAlias = info.primaryAlias,
                    storeType = info.storeType,
                    subjectDn = info.subjectDn,
                    sha1Fingerprint = info.sha1,
                    sha256Fingerprint = info.sha256,
                    md5Fingerprint = info.md5,
                    validUntil = info.validUntil,
                    boundProjectId = boundProjectId
                )
                keystoreDao.upsertKeystore(entity)
                if (boundProjectId.isNotBlank()) {
                    projectDao.bindKeystoreToProjectConsistently(boundProjectId, profileId)
                }
                info
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        inspectedKeystore = info,
                        keystoreStatusMessage = "Keystore PKCS12 criada e protegida no cofre criptografado."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        keystoreStatusMessage = "Erro ao criar keystore: ${err.message}"
                    )
                }
            }
        }
    }

    fun importKeystore(
        uri: Uri,
        fileName: String,
        aliasLabel: String,
        storePass: String,
        keyPass: String,
        preferredAlias: String,
        boundProjectId: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKeystoreBusy = true, keystoreStatusMessage = "Importando e validando certificado...") }
            runCatching {
                val file = keystoreEngine.importKeystoreFromUri(uri, fileName)
                val info = keystoreEngine.inspectKeystoreFile(file, storePass, preferredAlias.ifBlank { null })
                val profileId = UUID.randomUUID().toString()
                securePrefs.saveKeystoreCredentials(profileId, storePass, keyPass.ifBlank { storePass })
                val entity = KeystoreProfileEntity(
                    id = profileId,
                    aliasLabel = aliasLabel.ifBlank { info.primaryAlias },
                    keystorePath = file.absolutePath,
                    keyAlias = info.primaryAlias,
                    storeType = info.storeType,
                    subjectDn = info.subjectDn,
                    sha1Fingerprint = info.sha1,
                    sha256Fingerprint = info.sha256,
                    md5Fingerprint = info.md5,
                    validUntil = info.validUntil,
                    boundProjectId = boundProjectId
                )
                keystoreDao.upsertKeystore(entity)
                if (boundProjectId.isNotBlank()) {
                    projectDao.bindKeystoreToProjectConsistently(boundProjectId, profileId)
                }
                info
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        inspectedKeystore = info,
                        keystoreStatusMessage = "Keystore importada (${info.storeType}) com alias '${info.primaryAlias}'."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        keystoreStatusMessage = "Falha ao importar keystore: ${err.message}"
                    )
                }
            }
        }
    }

    fun inspectProfile(profile: KeystoreProfileEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKeystoreBusy = true) }
            runCatching {
                val (storePass, _) = securePrefs.getKeystoreCredentials(profile.id)
                keystoreEngine.inspectKeystoreFile(File(profile.keystorePath), storePass, profile.keyAlias)
            }.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        inspectedKeystore = info,
                        keystoreStatusMessage = "Certificado '${info.primaryAlias}' verificado."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        keystoreStatusMessage = "Erro ao inspecionar: ${err.message}"
                    )
                }
            }
        }
    }

    fun bindKeystoreToProject(profileId: String, projectId: String) {
        viewModelScope.launch {
            val profile = keystoreDao.getKeystoreById(profileId)
            val project = projectDao.getProjectById(projectId)
            if (profile == null || project == null) {
                _uiState.update { it.copy(keystoreStatusMessage = "Não foi possível vincular: o perfil ou o projeto não existe mais.") }
                return@launch
            }
            val linkedBase = profile.boundAppBaseId.takeIf { it.isNotBlank() }?.let { appBaseDao.getBaseById(it) }
            if (linkedBase != null && linkedBase.projectId != projectId) {
                val otherProjectName = projectDao.getProjectById(linkedBase.projectId)?.name ?: "outro projeto"
                _uiState.update { it.copy(keystoreStatusMessage = "Esta KeyStore está associada à base '${linkedBase.name}' de '$otherProjectName'. Desvincule-a dessa base antes de mudar o projeto.") }
                return@launch
            }
            val projectBase = appBaseDao.getBaseForProject(projectId)
            if (projectBase != null && projectBase.boundKeystoreId.isNotBlank() && projectBase.boundKeystoreId != profileId) {
                _uiState.update { it.copy(keystoreStatusMessage = "A base '${projectBase.name}' já usa outra KeyStore. Alinhe o vínculo pela área Referências antes de vincular esta chave ao projeto.") }
                return@launch
            }
            projectDao.bindKeystoreToProjectConsistently(projectId, profileId)
            _uiState.update { it.copy(keystoreStatusMessage = "KeyStore vinculada ao projeto; os campos do projeto e do perfil foram sincronizados.") }
        }
    }

    fun unbindKeystoreFromProject(profileId: String, projectId: String) {
        viewModelScope.launch {
            projectDao.unbindKeystoreFromProjectConsistently(projectId, profileId)
            _uiState.update { it.copy(keystoreStatusMessage = "Vínculo de assinatura removido do projeto. A KeyStore e eventuais vínculos com bases de referência foram preservados.") }
        }
    }

    fun exportKeystoreBackup(profile: KeystoreProfileEntity, destinationUri: Uri, context: Context) {
        viewModelScope.launch {
            runCatching {
                val src = File(profile.keystorePath)
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    FileInputStream(src).use { it.copyTo(out) }
                } ?: throw IllegalStateException("Destino inválido.")
            }.onSuccess {
                _uiState.update { it.copy(keystoreStatusMessage = "Backup da keystore salvo com sucesso.") }
            }.onFailure { err ->
                _uiState.update { it.copy(keystoreStatusMessage = "Falha no backup: ${err.message}") }
            }
        }
    }

    fun inspectApkUri(uri: Uri, context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKeystoreBusy = true, keystoreStatusMessage = "Analisando assinatura do APK...") }
            runCatching {
                val tmp = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Não foi possível ler o APK.")
                try {
                    keystoreEngine.inspectApk(tmp)
                } finally {
                    tmp.delete()
                }
            }.onSuccess { apkInfo ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        inspectedApk = apkInfo,
                        keystoreStatusMessage = "APK verificado: ${apkInfo.signingSchemeSummary}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isKeystoreBusy = false,
                        keystoreStatusMessage = "Falha ao analisar APK: ${err.message}"
                    )
                }
            }
        }
    }

    fun deleteKeystoreProfile(profile: KeystoreProfileEntity) {
        viewModelScope.launch {
            runCatching { File(profile.keystorePath).delete() }
            securePrefs.deleteKeystoreCredentials(profile.id)
            keystoreDao.deleteKeystoreAndDetachReferences(profile.id)
            _uiState.update { it.copy(keystoreStatusMessage = "Keystore '${profile.aliasLabel}' removida; vínculos ativos de projeto/base foram limpos sem remover projetos ou bases.") }
        }
    }

    // --- GitHub Integration ---
    fun connectGithubWithToken(token: String, persist: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true, githubStatusMessage = "Autenticando via API GitHub...") }
            runCatching {
                val auth = gitHubClient.bearer(token)
                val user = gitHubClient.api.getCurrentUser(auth)
                val repos = loadAllUserRepos(auth)
                if (persist) securePrefs.saveGithubToken(token)
                user to repos
            }.onSuccess { (user, repos) ->
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubUser = user,
                        repos = repos,
                        githubProgressPercent = 100,
                        githubProgressLabel = "",
                        githubStatusMessage = "Conectado como @${user.login} (${repos.size} repositórios)"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubStatusMessage = "Falha na autenticação GitHub: ${err.message}"
                    )
                }
            }
        }
    }

    private suspend fun loadAllUserRepos(auth: String): List<GitHubRepoDto> {
        val all = mutableListOf<GitHubRepoDto>()
        var page = 1
        while (page <= 50) {
            val current = gitHubClient.api.listUserRepos(auth = auth, perPage = 100, page = page)
            all += current
            if (current.size < 100) break
            page++
        }
        return all
    }

    fun createRepository(
        name: String,
        description: String,
        isPrivate: Boolean,
        initializeWithReadme: Boolean,
        gitignoreTemplate: String? = null,
        licenseTemplate: String? = null
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || _uiState.value.isGithubBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isGithubBusy = true, githubProgressPercent = 5, githubProgressLabel = "Validando dados", githubStatusMessage = "Criando repositório no GitHub…")
            }
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                val response = gitHubClient.api.createUserRepo(
                    auth,
                    CreateRepositoryRequest(
                        name = cleanName,
                        description = description.trim(),
                        isPrivate = isPrivate,
                        autoInit = initializeWithReadme,
                        gitignoreTemplate = gitignoreTemplate,
                        licenseTemplate = licenseTemplate
                    )
                )
                if (!response.isSuccessful) {
                    throw IllegalStateException("GitHub recusou a criação (HTTP ${response.code()}): ${response.errorBody()?.string().orEmpty()}")
                }
                val created = response.body() ?: throw IllegalStateException("GitHub não devolveu os dados do repositório criado.")
                _uiState.update { it.copy(githubProgressPercent = 75, githubProgressLabel = "Atualizando a lista") }
                created to loadAllUserRepos(auth)
            }.onSuccess { (created, repos) ->
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubProgressPercent = 100,
                        githubProgressLabel = "",
                        repos = repos,
                        selectedRepo = created,
                        selectedBranch = created.defaultBranch,
                        githubStatusMessage = "${created.fullName} criado como ${if (created.isPrivate) "privado" else "público"}. Selecione o projeto local para enviar os arquivos."
                    )
                }
                selectRepo(created)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isGithubBusy = false, githubProgressPercent = 0, githubProgressLabel = "", githubStatusMessage = "Falha ao criar repositório: ${error.message}")
                }
            }
        }
    }

    fun updateRepositoryMetadata(name: String, description: String, isPrivate: Boolean) {
        val repo = _uiState.value.selectedRepo ?: return
        val cleanName = name.trim()
        val parts = repo.fullName.split("/")
        if (cleanName.isBlank() || parts.size != 2 || _uiState.value.isGithubBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isGithubBusy = true, githubProgressPercent = 10, githubProgressLabel = "Atualizando", githubStatusMessage = "Salvando metadados do repositório…")
            }
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                val response = gitHubClient.api.updateRepo(
                    auth, parts[0], parts[1], UpdateRepositoryRequest(cleanName, description.trim(), isPrivate)
                )
                if (!response.isSuccessful) {
                    throw IllegalStateException("GitHub recusou a atualização (HTTP ${response.code()}): ${response.errorBody()?.string().orEmpty()}")
                }
                val updated = response.body() ?: throw IllegalStateException("GitHub não devolveu os metadados atualizados.")
                updated to loadAllUserRepos(auth)
            }.onSuccess { (updated, repos) ->
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubProgressPercent = 100,
                        githubProgressLabel = "",
                        repos = repos,
                        selectedRepo = updated,
                        githubStatusMessage = "Configurações de ${updated.fullName} atualizadas."
                    )
                }
                loadRepoDetails(updated, _uiState.value.selectedBranch.ifBlank { updated.defaultBranch })
            }.onFailure { error ->
                _uiState.update {
                    it.copy(isGithubBusy = false, githubProgressPercent = 0, githubProgressLabel = "", githubStatusMessage = "Falha ao atualizar repositório: ${error.message}")
                }
            }
        }
    }

    fun publishProjectToSelectedRepo(project: ProjectEntity, onProjectUpdated: (ProjectEntity) -> Unit) {
        val repo = _uiState.value.selectedRepo ?: run {
            _uiState.update { it.copy(githubStatusMessage = "Selecione primeiro um repositório GitHub.") }
            return
        }
        val parts = repo.fullName.split("/")
        if (parts.size != 2 || _uiState.value.isGithubBusy) return
        val branch = _uiState.value.selectedBranch.ifBlank { repo.defaultBranch.ifBlank { "main" } }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isGithubBusy = true, githubProgressPercent = 1, githubProgressLabel = "Localizando arquivos locais", githubStatusMessage = "Preparando todos os arquivos para enviar juntos em uma única publicação para ${repo.fullName}:$branch…")
            }
            runCatching {
                val root = File(project.path).canonicalFile
                require(root.isDirectory) { "A pasta do projeto local não existe mais." }
                val excludedDirs = setOf(".git", ".gradle", "build", "node_modules", ".idea", "outputs", "captures", ".kotlin")
                val files = withContext(Dispatchers.IO) {
                    root.walkTopDown()
                        .onEnter { dir -> dir == root || dir.name !in excludedDirs }
                        .filter { file -> file.isFile && runCatching { file.canonicalFile.toPath().startsWith(root.toPath()) }.getOrDefault(false) }
                        .filterNot { file ->
                            val name = file.name.lowercase(Locale.ROOT)
                            val relative = file.relativeTo(root).invariantSeparatorsPath
                            val parts = relative.split('/')
                            parts.any { it in excludedDirs } || name == "local.properties" || name == "secrets.properties" ||
                                (name.startsWith(".env") && name !in setOf(".env.example", ".env.sample", ".env.template")) ||
                                name.endsWith(".jks") || name.endsWith(".keystore") || name.endsWith(".p12") || name.endsWith(".pfx") ||
                                name.endsWith(".pem") || name.endsWith(".key") || name.endsWith(".apk") || name.endsWith(".aab") ||
                                name.contains("service-account") || name.contains("credentials")
                        }
                        .toList()
                        .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
                }
                require(files.isNotEmpty()) { "Nenhum arquivo publicável foi encontrado após excluir builds, credenciais e artefatos." }
                val tooLarge = files.filter { it.length() > 8L * 1024L * 1024L }
                require(tooLarge.isEmpty()) {
                    "Há arquivo(s) acima do limite seguro de 8 MB por arquivo: ${tooLarge.take(3).joinToString { it.name }}. Remova-os ou use Git fora do app."
                }
                val token = securePrefs.getGithubToken()
                val uploadFiles = files.map { file ->
                    GitHubLocalFile(
                        path = file.relativeTo(root).invariantSeparatorsPath,
                        file = file
                    )
                }
                _uiState.update {
                    it.copy(
                        githubProgressPercent = 4,
                        githubProgressLabel = "Preparando publicação agrupada",
                        githubStatusMessage = "${files.size} arquivo(s) serão incluídos em um único commit."
                    )
                }
                val pushed = gitHubClient.publishProjectAsSingleCommit(
                    token = token,
                    owner = parts[0],
                    repo = parts[1],
                    branch = branch,
                    commitMessage = "NIMATIQ: publica projeto ${project.name}",
                    files = uploadFiles
                ) { percent, label ->
                    _uiState.update {
                        it.copy(
                            githubProgressPercent = percent,
                            githubProgressLabel = label,
                            githubStatusMessage = "Preparando ${files.size} arquivo(s) para publicar juntos em uma única atualização."
                        )
                    }
                }.getOrThrow()
                val linkedProject = project.copy(githubRepoFullName = repo.fullName, githubBranch = branch)
                projectDao.upsertProject(linkedProject)
                linkedProject to pushed
            }.onSuccess { (linkedProject, count) ->
                onProjectUpdated(linkedProject)
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubProgressPercent = 100,
                        githubProgressLabel = "Concluído",
                        githubStatusMessage = "$count arquivo(s) publicado(s) em um único commit em ${repo.fullName}:$branch. Arquivos exclusivos do GitHub foram preservados. A publicação foi agrupada para não gerar uma execução por arquivo."
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubProgressPercent = 0,
                        githubProgressLabel = "",
                        githubStatusMessage = "Não foi possível concluir a publicação agrupada: ${error.message}. Confira a branch no GitHub antes de tentar novamente."
                    )
                }
            }
        }
    }

    fun disconnectGithub() {
        viewModelScope.launch {
            securePrefs.saveGithubToken("")
            _uiState.update {
                KeystoreAndGitHubUiState(githubStatusMessage = "Token GitHub removido do cofre.")
            }
        }
    }

    fun selectRepo(repo: GitHubRepoDto) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedRepo = repo,
                    selectedBranch = repo.defaultBranch,
                    isGithubBusy = true
                )
            }
            loadRepoDetails(repo, repo.defaultBranch)
        }
    }

    fun loadRepoDetails(repo: GitHubRepoDto, branch: String) {
        val parts = repo.fullName.split("/")
        if (parts.size != 2) return
        val (owner, name) = parts
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true) }
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                val branches = gitHubClient.api.listBranches(auth, owner, name)
                if (branches.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isGithubBusy = false,
                            selectedRepo = repo,
                            selectedBranch = "",
                            branches = emptyList(),
                            commits = emptyList(),
                            workflows = emptyList(),
                            workflowRuns = emptyList(),
                            repoSecrets = emptyList(),
                            githubStatusMessage = "${repo.fullName} está vazio e ainda não possui branch. Faça o primeiro commit ou recrie com README para habilitar publicação e Actions."
                        )
                    }
                    return@runCatching null
                }
                val commits = gitHubClient.api.listCommits(auth, owner, name, branch)
                val workflows = gitHubClient.api.listWorkflows(auth, owner, name).workflows
                val runs = gitHubClient.api.listWorkflowRuns(auth, owner, name).workflowRuns
                val repoSec = runCatching { gitHubClient.api.listRepoSecrets(auth, owner, name) }
                    .getOrNull()?.takeIf { it.isSuccessful }?.body()?.secrets.orEmpty().map { it.name }
                val orgSec = runCatching { gitHubClient.api.listRepoOrgSecrets(auth, owner, name) }
                    .getOrNull()?.takeIf { it.isSuccessful }?.body()?.secrets.orEmpty().map { it.name }
                val allSecrets = (repoSec + orgSec).distinct().sorted()
                Triple(branches, commits, Triple(workflows, runs, allSecrets))
            }.onSuccess { details ->
                if (details == null) return@onSuccess
                val (branches, commits, wfTriple) = details
                val detectedSecrets = wfTriple.third
                viewModelScope.launch {
                    runCatching { syncGitHubWorkflowRuns(repo, wfTriple.second) }
                }
                _uiState.update { current ->
                    val matchedB64 = detectedSecrets.firstOrNull {
                        it.contains("BASE64", true) || it.contains("JKS", true) || it.contains("KEYSTORE", true) && !it.contains("PASS", true)
                    } ?: current.secretKeystoreB64Name
                    val matchedStorePass = detectedSecrets.firstOrNull {
                        it.contains("STORE_PASS", true) || it.contains("KEYSTORE_PASS", true)
                    } ?: current.secretStorePassName
                    val matchedAlias = detectedSecrets.firstOrNull {
                        it.contains("ALIAS", true)
                    } ?: current.secretKeyAliasName
                    val matchedKeyPass = detectedSecrets.firstOrNull {
                        it.contains("KEY_PASS", true) && !it.contains("KEYSTORE", true)
                    } ?: current.secretKeyPassName

                    current.copy(
                        isGithubBusy = false,
                        selectedBranch = branch,
                        branches = branches,
                        commits = commits,
                        workflows = wfTriple.first,
                        workflowRuns = wfTriple.second,
                        repoSecrets = detectedSecrets,
                        secretKeystoreB64Name = matchedB64,
                        secretStorePassName = matchedStorePass,
                        secretKeyAliasName = matchedAlias,
                        secretKeyPassName = matchedKeyPass,
                        githubStatusMessage = "Repositório ${repo.fullName} ($branch) sincronizado."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubStatusMessage = "Erro ao carregar repositório: ${err.message}"
                    )
                }
            }
        }
    }

    fun updateSigningSecretNames(
        keystoreBase64: String,
        storePassword: String,
        keyAlias: String,
        keyPassword: String
    ) {
        _uiState.update {
            it.copy(
                secretKeystoreB64Name = keystoreBase64.trim().ifBlank { "KEYSTORE_BASE64" },
                secretStorePassName = storePassword.trim().ifBlank { "STORE_PASSWORD" },
                secretKeyAliasName = keyAlias.trim().ifBlank { "KEY_ALIAS" },
                secretKeyPassName = keyPassword.trim().ifBlank { "KEY_PASSWORD" }
            )
        }
    }

    fun createBranch(newBranchName: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val currentSha = _uiState.value.branches.find { it.name == _uiState.value.selectedBranch }?.commit?.sha ?: return
        val (owner, name) = repo.fullName.split("/")
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true) }
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                val resp = gitHubClient.api.createRef(
                    auth, owner, name,
                    CreateRefRequest(ref = "refs/heads/${newBranchName.trim()}", sha = currentSha)
                )
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code()}")
            }.onSuccess {
                loadRepoDetails(repo, newBranchName.trim())
            }.onFailure { err ->
                _uiState.update { it.copy(isGithubBusy = false, githubStatusMessage = "Erro ao criar branch: ${err.message}") }
            }
        }
    }

    fun cloneSelectedRepoToWorkspace(onCloned: (ProjectEntity) -> Unit) {
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.selectedBranch
        val (owner, name) = repo.fullName.split("/")
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true, githubStatusMessage = "Clonando ${repo.fullName} ($branch)...") }
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                val resp = gitHubClient.api.downloadZipball(auth, owner, name, branch)
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code()}")
                val body = resp.body() ?: throw IllegalStateException("Zipball vazio")
                body.byteStream().use { stream ->
                    workspaceManager.importProjectFromZipStream(
                        inputStream = stream,
                        projectNameHint = repo.name,
                        githubRepoFullName = repo.fullName,
                        githubBranch = branch
                    )
                }
            }.onSuccess { project ->
                projectDao.upsertProject(project)
                onCloned(project)
                _uiState.update {
                    it.copy(
                        isGithubBusy = false,
                        githubStatusMessage = "Repositório clonado em ${project.path}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isGithubBusy = false, githubStatusMessage = "Erro ao clonar: ${err.message}")
                }
            }
        }
    }

    fun pushAndroidWorkflowToRepo(gradleTask: String, isRelease: Boolean) {
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.selectedBranch
        val stateSnapshot = _uiState.value
        val (owner, name) = repo.fullName.split("/")
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true, githubStatusMessage = "Enviando workflow GitHub Actions...") }
            val yaml = BackendRunnerTemplates.githubActionsWorkflowYaml(
                gradleTask = gradleTask,
                javaVersion = "21",
                isRelease = isRelease,
                keystoreBase64Secret = stateSnapshot.secretKeystoreB64Name,
                storePasswordSecret = stateSnapshot.secretStorePassName,
                keyAliasSecret = stateSnapshot.secretKeyAliasName,
                keyPasswordSecret = stateSnapshot.secretKeyPassName
            )
            val result = gitHubClient.pushTextFile(
                token = securePrefs.getGithubToken(),
                owner = owner,
                repo = name,
                path = ".github/workflows/nimatiq-android-build.yml",
                branch = branch,
                commitMessage = "chore(ci): configure Nimatiq Android build workflow",
                content = yaml
            )
            result.onSuccess {
                loadRepoDetails(repo, branch)
                _uiState.update { it.copy(githubStatusMessage = "Workflow commitado em .github/workflows/nimatiq-android-build.yml!") }
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                val hint = if ("404" in msg || "403" in msg) {
                    " (Verifique se seu Token/PAT no GitHub possui o escopo 'workflow' além de 'repo'.)"
                } else ""
                _uiState.update { it.copy(isGithubBusy = false, githubStatusMessage = "Erro no push: $msg$hint") }
            }
        }
    }

    fun triggerWorkflow(workflowId: Long, gradleTask: String) {
        val repo = _uiState.value.selectedRepo ?: return
        val branch = _uiState.value.selectedBranch
        val (owner, name) = repo.fullName.split("/")
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true) }
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                val resp = gitHubClient.api.triggerWorkflow(
                    auth, owner, name, workflowId,
                    WorkflowDispatchRequest(ref = branch, inputs = mapOf("gradle_task" to gradleTask))
                )
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code()}")
            }.onSuccess {
                loadRepoDetails(repo, branch)
                _uiState.update { it.copy(githubStatusMessage = "Workflow disparado no GitHub Actions!") }
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                val hint = if ("404" in msg || "403" in msg || "422" in msg) {
                    " (Confirme se o GitHub Actions está ativado na aba Actions, se o arquivo de workflow existe na branch '$branch' e se o Token possui escopo 'workflow'.)"
                } else ""
                _uiState.update { it.copy(isGithubBusy = false, githubStatusMessage = "Erro ao disparar workflow: $msg$hint") }
            }
        }
    }

    fun loadRunArtifacts(runId: Long) {
        val repo = _uiState.value.selectedRepo ?: return
        val (owner, name) = repo.fullName.split("/")
        viewModelScope.launch {
            runCatching {
                val auth = gitHubClient.bearer(securePrefs.getGithubToken())
                gitHubClient.api.listRunArtifacts(auth, owner, name, runId).artifacts
            }.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        selectedRunArtifacts = list,
                        githubStatusMessage = if (list.isEmpty()) "Nenhum artifact encontrado nesta execução." else "${list.size} artifact(s) disponível(is)."
                    )
                }
            }
        }
    }

    fun downloadArtifactToUri(archiveUrl: String, destinationUri: Uri, context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isGithubBusy = true, githubStatusMessage = "Baixando artifact do GitHub Actions...") }
            runCatching {
                val token = securePrefs.getGithubToken()
                gitHubClient.downloadArtifactZipStream(token, archiveUrl).use { input ->
                    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        input.copyTo(out)
                    } ?: throw IllegalStateException("Destino de saída inválido.")
                }
            }.onSuccess {
                _uiState.update { it.copy(isGithubBusy = false, githubStatusMessage = "Artifact ZIP salvo no dispositivo!") }
            }.onFailure { err ->
                _uiState.update { it.copy(isGithubBusy = false, githubStatusMessage = "Falha ao baixar artifact: ${err.message}") }
            }
        }
    }

    private suspend fun syncGitHubWorkflowRuns(repo: GitHubRepoDto, runs: List<com.example.engine.GitHubWorkflowRunDto>) {
        val parts = repo.fullName.split("/")
        if (parts.size != 2) return
        val (owner, repoName) = parts
        val token = securePrefs.getGithubToken()
        if (token.isBlank()) return
        val matchedProject = projectDao.observeAllProjects().first()
            .firstOrNull { it.githubRepoFullName.equals(repo.fullName, ignoreCase = true) }
        runs.take(10).forEachIndexed { index, run ->
            val isCompleted = run.status.equals("completed", ignoreCase = true)
            val normalizedStatus = when {
                !isCompleted -> "RUNNING"
                run.conclusion.equals("success", ignoreCase = true) -> "SUCCESS"
                run.conclusion.equals("cancelled", ignoreCase = true) || run.conclusion.equals("skipped", ignoreCase = true) -> "CANCELLED"
                else -> "FAILED"
            }
            val recordId = "github-run-${run.id}"
            val previous = buildRecordDao.getBuildById(recordId)
            val shouldDownloadLogs = isCompleted && index < 3
            if (previous != null && previous.status == normalizedStatus &&
                (!shouldDownloadLogs || previous.logFull.contains("===== "))) {
                return@forEachIndexed
            }

            val remoteLog = if (shouldDownloadLogs) {
                runCatching { gitHubClient.downloadWorkflowRunLogsText(token, owner, repoName, run.id) }
                    .getOrElse { "Falha ao baixar os logs completos do GitHub: ${it.message ?: "erro desconhecido"}.\nAbra a URL da execução no GitHub para conferir os detalhes." }
            } else {
                if (isCompleted) {
                    "A execução foi concluída. Logs remotos detalhados não foram baixados nesta sincronização; atualize o repositório no Nimatiq.\n"
                } else {
                    "A execução ainda está ${run.status ?: "em andamento"}. Atualize runs para consultar o próximo estado.\n"
                }
            }
            val createdAt = parseGitHubTimestamp(run.createdAt)
            val updatedAt = parseGitHubTimestamp(run.updatedAt).takeIf { it > 0L } ?: createdAt
            val safeRemoteLog = redactGitHubLog(remoteLog)
            val fullLog = buildString {
                appendLine("NIMATIQ • GitHub Actions • Run #${run.id}")
                appendLine("Repositório: ${repo.fullName}")
                appendLine("Workflow: ${run.name ?: "GitHub Actions"}")
                appendLine("Branch: ${run.headBranch.orEmpty()}")
                appendLine("Status: ${run.status ?: "desconhecido"} • conclusão: ${run.conclusion ?: "pendente"}")
                appendLine("URL: ${run.htmlUrl}")
                appendLine()
                append(safeRemoteLog)
            }
            val record = BuildRecordEntity(
                id = recordId,
                projectId = matchedProject?.id ?: "github:${repo.fullName}",
                projectName = matchedProject?.name ?: repo.fullName,
                variant = "${run.name ?: "GitHub Actions"} • #${run.id}",
                buildType = "github_actions",
                flavor = run.headBranch.orEmpty(),
                command = "GitHub Actions: ${run.name ?: "workflow"} • ${run.headBranch.orEmpty()}",
                executionTarget = "GITHUB_ACTIONS",
                status = normalizedStatus,
                exitCode = when (normalizedStatus) {
                    "SUCCESS" -> 0
                    "RUNNING" -> -1
                    "CANCELLED" -> 130
                    else -> 1
                },
                durationMs = (updatedAt - createdAt).coerceAtLeast(0L),
                artifactPath = "",
                artifactSizeBytes = 0L,
                appVersion = "—",
                applicationId = repo.fullName,
                signingAlias = "",
                signingFingerprint = "",
                logSummary = fullLog.lineSequence().toList().takeLast(12).joinToString("\n"),
                timestamp = createdAt,
                logFull = fullLog
            )
            buildRecordDao.insertBuild(record)
        }
    }

    private fun parseGitHubTimestamp(value: String): Long {
        if (value.isBlank()) return 0L
        val normalized = value.take(19)
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(normalized)?.time ?: 0L
        }.getOrDefault(0L)
    }

    private fun redactGitHubLog(value: String): String {
        var safe = value
        safe = safe.replace(Regex("(?i)(Bearer\\s+)[A-Za-z0-9._~+/-]{8,}={0,2}"), "$1[REDACTED]")
        safe = safe.replace(Regex("(?i)gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,}"), "[REDACTED_GITHUB_TOKEN]")
        safe = safe.replace(Regex("(?i)AIza[0-9A-Za-z_-]{20,}"), "[REDACTED_API_KEY]")
        return safe
    }
}
