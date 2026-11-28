package com.example.engine

import android.util.Base64
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.io.InputStream
import java.io.File
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipInputStream
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubUserDto(
    val login: String,
    val name: String? = null,
    @param:Json(name = "avatar_url") val avatarUrl: String = "",
    @param:Json(name = "public_repos") val publicRepos: Int = 0
)

@JsonClass(generateAdapter = true)
data class GitHubRepoDto(
    val id: Long,
    val name: String,
    @param:Json(name = "full_name") val fullName: String,
    val description: String? = null,
    @param:Json(name = "private") val isPrivate: Boolean = false,
    val language: String? = null,
    @param:Json(name = "default_branch") val defaultBranch: String = "main",
    @param:Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class CreateRepositoryRequest(
    val name: String,
    val description: String = "",
    @param:Json(name = "private") val isPrivate: Boolean = true,
    @param:Json(name = "auto_init") val autoInit: Boolean = true,
    @param:Json(name = "gitignore_template") val gitignoreTemplate: String? = null,
    @param:Json(name = "license_template") val licenseTemplate: String? = null
)

@JsonClass(generateAdapter = true)
data class UpdateRepositoryRequest(
    val name: String,
    val description: String = "",
    @param:Json(name = "private") val isPrivate: Boolean = true
)

@JsonClass(generateAdapter = true)
data class GitHubBranchDto(
    val name: String,
    val commit: GitHubBranchCommitDto
)

@JsonClass(generateAdapter = true)
data class GitHubBranchCommitDto(
    val sha: String
)

@JsonClass(generateAdapter = true)
data class GitHubCommitItemDto(
    val sha: String,
    val commit: GitHubCommitMetaDto
)

@JsonClass(generateAdapter = true)
data class GitHubCommitMetaDto(
    val message: String,
    val author: GitHubCommitAuthorDto? = null
)

@JsonClass(generateAdapter = true)
data class GitHubCommitAuthorDto(
    val name: String = "",
    val date: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowsResponseDto(
    val workflows: List<GitHubWorkflowDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowDto(
    val id: Long,
    val name: String,
    val path: String,
    val state: String
)

@JsonClass(generateAdapter = true)
data class GitHubRunsResponseDto(
    @param:Json(name = "workflow_runs") val workflowRuns: List<GitHubWorkflowRunDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubWorkflowRunDto(
    val id: Long,
    val name: String? = null,
    val status: String? = null,
    val conclusion: String? = null,
    @param:Json(name = "head_branch") val headBranch: String? = null,
    @param:Json(name = "created_at") val createdAt: String = "",
    @param:Json(name = "updated_at") val updatedAt: String = "",
    @param:Json(name = "html_url") val htmlUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubArtifactsResponseDto(
    val artifacts: List<GitHubArtifactDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubArtifactDto(
    val id: Long,
    val name: String,
    @param:Json(name = "size_in_bytes") val sizeInBytes: Long,
    @param:Json(name = "archive_download_url") val archiveDownloadUrl: String
)

@JsonClass(generateAdapter = true)
data class GitHubContentFileDto(
    val name: String,
    val path: String,
    val sha: String,
    val type: String,
    val content: String? = null
)

@JsonClass(generateAdapter = true)
data class GitHubGitObjectDto(val sha: String)

@JsonClass(generateAdapter = true)
data class GitHubGitRefDto(
    val ref: String,
    @param:Json(name = "object") val gitObject: GitHubGitObjectDto
)

@JsonClass(generateAdapter = true)
data class GitHubGitCommitDto(val sha: String, val tree: GitHubGitObjectDto)

@JsonClass(generateAdapter = true)
data class CreateGitBlobRequest(val content: String, val encoding: String = "base64")

@JsonClass(generateAdapter = true)
data class GitHubGitBlobDto(val sha: String)

@JsonClass(generateAdapter = true)
data class GitHubGitTreeEntry(
    val path: String,
    val mode: String,
    val type: String = "blob",
    val sha: String
)

@JsonClass(generateAdapter = true)
data class CreateGitTreeRequest(
    @param:Json(name = "base_tree") val baseTree: String? = null,
    val tree: List<GitHubGitTreeEntry>
)

@JsonClass(generateAdapter = true)
data class GitHubGitTreeDto(val sha: String)

@JsonClass(generateAdapter = true)
data class CreateGitCommitRequest(
    val message: String,
    val tree: String,
    val parents: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class GitHubGitCommitResultDto(val sha: String)

@JsonClass(generateAdapter = true)
data class UpdateGitRefRequest(val sha: String, val force: Boolean = false)

data class GitHubLocalFile(val path: String, val file: File)

@JsonClass(generateAdapter = true)
data class CreateRefRequest(
    val ref: String,
    val sha: String
)

@JsonClass(generateAdapter = true)
data class PutFileRequest(
    val message: String,
    val content: String,
    val branch: String,
    val sha: String? = null
)

@JsonClass(generateAdapter = true)
data class WorkflowDispatchRequest(
    val ref: String,
    val inputs: Map<String, String> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class GitHubSecretItemDto(
    val name: String,
    @param:Json(name = "created_at") val createdAt: String = "",
    @param:Json(name = "updated_at") val updatedAt: String = ""
)

@JsonClass(generateAdapter = true)
data class GitHubSecretsResponseDto(
    @param:Json(name = "total_count") val totalCount: Int = 0,
    val secrets: List<GitHubSecretItemDto> = emptyList()
)

interface GitHubRestService {
    @GET("user")
    suspend fun getCurrentUser(@Header("Authorization") auth: String): GitHubUserDto

    @GET("user/repos")
    suspend fun listUserRepos(
        @Header("Authorization") auth: String,
        @Query("sort") sort: String = "updated",
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1
    ): List<GitHubRepoDto>

    @POST("user/repos")
    suspend fun createUserRepo(
        @Header("Authorization") auth: String,
        @Body body: CreateRepositoryRequest
    ): Response<GitHubRepoDto>

    @PATCH("repos/{owner}/{repo}")
    suspend fun updateRepo(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: UpdateRepositoryRequest
    ): Response<GitHubRepoDto>

    @GET("repos/{owner}/{repo}/branches")
    suspend fun listBranches(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): List<GitHubBranchDto>

    @POST("repos/{owner}/{repo}/git/refs")
    suspend fun createRef(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateRefRequest
    ): Response<Unit>

    @GET("repos/{owner}/{repo}/commits")
    suspend fun listCommits(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("sha") branch: String,
        @Query("per_page") perPage: Int = 20
    ): List<GitHubCommitItemDto>

    @GET("repos/{owner}/{repo}/contents/{path}")
    suspend fun getFileContent(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Query("ref") branch: String
    ): Response<GitHubContentFileDto>

    @GET("repos/{owner}/{repo}/git/ref/heads/{branch}")
    suspend fun getGitRef(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch") branch: String
    ): Response<GitHubGitRefDto>

    @GET("repos/{owner}/{repo}/git/commits/{sha}")
    suspend fun getGitCommit(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("sha") sha: String
    ): Response<GitHubGitCommitDto>

    @POST("repos/{owner}/{repo}/git/blobs")
    suspend fun createGitBlob(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateGitBlobRequest
    ): Response<GitHubGitBlobDto>

    @POST("repos/{owner}/{repo}/git/trees")
    suspend fun createGitTree(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateGitTreeRequest
    ): Response<GitHubGitTreeDto>

    @POST("repos/{owner}/{repo}/git/commits")
    suspend fun createGitCommit(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Body body: CreateGitCommitRequest
    ): Response<GitHubGitCommitResultDto>

    @PATCH("repos/{owner}/{repo}/git/refs/heads/{branch}")
    suspend fun updateGitRef(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch") branch: String,
        @Body body: UpdateGitRefRequest
    ): Response<GitHubGitRefDto>

    @PUT("repos/{owner}/{repo}/contents/{path}")
    suspend fun putFileContent(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("path", encoded = true) path: String,
        @Body body: PutFileRequest
    ): Response<Unit>

    @GET("repos/{owner}/{repo}/actions/workflows")
    suspend fun listWorkflows(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): GitHubWorkflowsResponseDto

    @GET("repos/{owner}/{repo}/actions/secrets")
    suspend fun listRepoSecrets(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): Response<GitHubSecretsResponseDto>

    @GET("repos/{owner}/{repo}/actions/organization-secrets")
    suspend fun listRepoOrgSecrets(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): Response<GitHubSecretsResponseDto>

    @POST("repos/{owner}/{repo}/actions/workflows/{workflowId}/dispatches")
    suspend fun triggerWorkflow(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("workflowId") workflowId: Long,
        @Body body: WorkflowDispatchRequest
    ): Response<Unit>

    @GET("repos/{owner}/{repo}/actions/runs")
    suspend fun listWorkflowRuns(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 15
    ): GitHubRunsResponseDto

    @GET("repos/{owner}/{repo}/actions/runs/{runId}/artifacts")
    suspend fun listRunArtifacts(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long
    ): GitHubArtifactsResponseDto

    @Streaming
    @GET("repos/{owner}/{repo}/actions/runs/{runId}/logs")
    suspend fun downloadWorkflowRunLogs(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("runId") runId: Long
    ): Response<ResponseBody>

    @Streaming
    @GET("repos/{owner}/{repo}/zipball/{ref}")
    suspend fun downloadZipball(
        @Header("Authorization") auth: String,
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("ref") ref: String
    ): Response<ResponseBody>
}

class GitHubApiClient {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .addHeader("Accept", "application/vnd.github+json")
                .addHeader("X-GitHub-Api-Version", "2022-11-28")
                .build()
            chain.proceed(req)
        }
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val api: GitHubRestService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubRestService::class.java)
    }

    fun bearer(token: String): String = "Bearer ${token.trim()}"

    suspend fun publishProjectAsSingleCommit(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        commitMessage: String,
        files: List<GitHubLocalFile>,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(files.isNotEmpty()) { "Nenhum arquivo selecionado para publicação." }
            val auth = bearer(token)

            onProgress(3, "Verificando a branch de destino")
            val refResponse = api.getGitRef(auth, owner, repo, branch)
            val parentSha = when {
                refResponse.isSuccessful -> refResponse.body()?.gitObject?.sha
                    ?: throw IllegalStateException("O GitHub não informou o commit atual da branch.")
                refResponse.code() == 404 -> null
                else -> throw IllegalStateException("Não foi possível verificar a branch (HTTP ${refResponse.code()}): ${refResponse.errorBody()?.string().orEmpty()}")
            }

            val baseTreeSha = if (parentSha != null) {
                val commitResponse = api.getGitCommit(auth, owner, repo, parentSha)
                if (!commitResponse.isSuccessful) {
                    throw IllegalStateException("Não foi possível preparar os arquivos remotos (HTTP ${commitResponse.code()}): ${commitResponse.errorBody()?.string().orEmpty()}")
                }
                commitResponse.body()?.tree?.sha
                    ?: throw IllegalStateException("O GitHub não informou a árvore atual da branch.")
            } else null

            val treeEntries = ArrayList<GitHubGitTreeEntry>(files.size)
            files.forEachIndexed { index, local ->
                val percent = 5 + ((index * 70) / files.size)
                onProgress(percent, "Preparando arquivo ${index + 1} de ${files.size}")
                require(local.file.isFile && local.file.length() <= 8L * 1024L * 1024L) {
                    "O arquivo ${local.path} não está disponível ou ultrapassa 8 MB."
                }
                val encoded = Base64.encodeToString(local.file.readBytes(), Base64.NO_WRAP)
                val blobResponse = api.createGitBlob(
                    auth, owner, repo, CreateGitBlobRequest(content = encoded)
                )
                if (!blobResponse.isSuccessful) {
                    throw IllegalStateException("Falha ao preparar ${local.path} (HTTP ${blobResponse.code()}): ${blobResponse.errorBody()?.string().orEmpty()}")
                }
                val blobSha = blobResponse.body()?.sha
                    ?: throw IllegalStateException("O GitHub não confirmou o arquivo ${local.path}.")
                treeEntries += GitHubGitTreeEntry(
                    path = local.path,
                    mode = if (local.file.canExecute()) "100755" else "100644",
                    sha = blobSha
                )
            }

            onProgress(78, "Organizando todos os arquivos em uma publicação")
            val treeResponse = api.createGitTree(
                auth, owner, repo, CreateGitTreeRequest(baseTree = baseTreeSha, tree = treeEntries)
            )
            if (!treeResponse.isSuccessful) {
                throw IllegalStateException("Não foi possível organizar os arquivos (HTTP ${treeResponse.code()}): ${treeResponse.errorBody()?.string().orEmpty()}")
            }
            val treeSha = treeResponse.body()?.sha
                ?: throw IllegalStateException("O GitHub não confirmou a lista de arquivos.")

            onProgress(88, "Criando um único commit")
            val commitResponse = api.createGitCommit(
                auth,
                owner,
                repo,
                CreateGitCommitRequest(
                    message = commitMessage,
                    tree = treeSha,
                    parents = parentSha?.let { listOf(it) }
                )
            )
            if (!commitResponse.isSuccessful) {
                throw IllegalStateException("Não foi possível criar o commit (HTTP ${commitResponse.code()}): ${commitResponse.errorBody()?.string().orEmpty()}")
            }
            val commitSha = commitResponse.body()?.sha
                ?: throw IllegalStateException("O GitHub não confirmou o commit criado.")

            onProgress(95, "Publicando a atualização uma única vez")
            if (parentSha == null) {
                val createResponse = api.createRef(
                    auth, owner, repo, CreateRefRequest(ref = "refs/heads/$branch", sha = commitSha)
                )
                if (!createResponse.isSuccessful) {
                    throw IllegalStateException("O primeiro envio não pôde criar a branch (HTTP ${createResponse.code()}): ${createResponse.errorBody()?.string().orEmpty()}")
                }
            } else {
                val updateResponse = api.updateGitRef(
                    auth, owner, repo, branch, UpdateGitRefRequest(sha = commitSha, force = false)
                )
                if (!updateResponse.isSuccessful) {
                    throw IllegalStateException("O GitHub não atualizou a branch (HTTP ${updateResponse.code()}). Ela pode ter mudado durante o envio; atualize os dados e tente novamente.")
                }
            }
            files.size
        }
    }

    suspend fun pushTextFile(
        token: String,
        owner: String,
        repo: String,
        path: String,
        branch: String,
        commitMessage: String,
        content: String
    ): Result<Unit> = pushFileBytes(
        token = token,
        owner = owner,
        repo = repo,
        path = path,
        branch = branch,
        commitMessage = commitMessage,
        content = content.toByteArray(Charsets.UTF_8)
    )

    suspend fun pushFileBytes(
        token: String,
        owner: String,
        repo: String,
        path: String,
        branch: String,
        commitMessage: String,
        content: ByteArray
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = bearer(token)
            val existingResp = api.getFileContent(auth, owner, repo, path, branch)
            if (!existingResp.isSuccessful && existingResp.code() != 404) {
                throw IllegalStateException("GitHub não conseguiu verificar '$path' (HTTP ${existingResp.code()})")
            }
            val existingSha = if (existingResp.isSuccessful) existingResp.body()?.sha else null
            val b64 = Base64.encodeToString(content, Base64.NO_WRAP)
            val putResp = api.putFileContent(
                auth = auth,
                owner = owner,
                repo = repo,
                path = path,
                body = PutFileRequest(
                    message = commitMessage,
                    content = b64,
                    branch = branch,
                    sha = existingSha
                )
            )
            if (!putResp.isSuccessful) {
                throw IllegalStateException("GitHub PUT falhou (HTTP ${putResp.code()}): ${putResp.errorBody()?.string().orEmpty()}")
            }
        }
    }

    suspend fun downloadArtifactZipStream(token: String, archiveUrl: String): InputStream = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(archiveUrl)
            .addHeader("Authorization", bearer(token))
            .addHeader("Accept", "application/vnd.github+json")
            .build()
        val resp = okHttp.newCall(req).execute()
        if (!resp.isSuccessful) {
            resp.close()
            throw IllegalStateException("Download do artifact falhou: HTTP ${resp.code}")
        }
        resp.body?.byteStream() ?: throw IllegalStateException("Corpo vazio ao baixar artifact.")
    }

    suspend fun downloadWorkflowRunLogsText(token: String, owner: String, repo: String, runId: Long): String = withContext(Dispatchers.IO) {
        val response = api.downloadWorkflowRunLogs(bearer(token), owner, repo, runId)
        if (!response.isSuccessful) {
            throw IllegalStateException("GitHub não devolveu os logs da execução (HTTP ${response.code()})")
        }
        val body = response.body() ?: throw IllegalStateException("Arquivo ZIP de logs vazio")
        val output = StringBuilder()
        ZipInputStream(body.byteStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    output.append("===== ").append(entry.name).append(" =====\n")
                    val reader = BufferedReader(InputStreamReader(zip, Charsets.UTF_8))
                    output.append(reader.readText()).append('\n')
                    zip.closeEntry()
                }
                entry = zip.nextEntry
            }
        }
        output.toString().ifBlank { "O GitHub retornou um arquivo ZIP sem entradas de texto." }
    }
}
