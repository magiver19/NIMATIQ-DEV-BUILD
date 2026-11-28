package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Stages a Nimatiq-owned project in Android shared storage so Termux (after
 * `termux-setup-storage`) can read it, then imports generated APK/AAB files.
 * The user must grant a SAF tree rooted in shared internal storage.
 */
class TermuxProjectWorkspace(private val context: Context) {
    data class StagedProject(
        val linuxPath: String,
        val root: DocumentFile,
        val projectDocument: DocumentFile
    )

    fun linuxPathForTree(uri: Uri): String {
        val treeId = DocumentsContract.getTreeDocumentId(uri)
        require(treeId.startsWith("primary:")) {
            "Escolha uma pasta do armazenamento interno compartilhado (por exemplo, Documents ou Download), não um provedor em nuvem/SD externo."
        }
        val relative = treeId.removePrefix("primary:").trim('/')
        return if (relative.isBlank()) "/storage/emulated/0" else "/storage/emulated/0/$relative"
    }

    suspend fun stageProject(
        source: File,
        treeUri: Uri,
        sharedRootPath: String,
        projectId: String
    ): StagedProject = withContext(Dispatchers.IO) {
        require(source.isDirectory) { "A pasta do projeto não existe: ${source.absolutePath}" }
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("A pasta compartilhada selecionada não está mais acessível.")
        val actualRootPath = linuxPathForTree(treeUri).trimEnd('/')
        val expectedRoot = sharedRootPath.trimEnd('/').ifBlank { actualRootPath }
        require(expectedRoot == actualRootPath) {
            "A pasta compartilhada mudou desde a configuração. Selecione-a novamente nas Configurações."
        }
        val stageRoot = tree.findFile("NimatiqBuilds") ?: tree.createDirectory("NimatiqBuilds")
            ?: throw IllegalStateException("Não foi possível criar NimatiqBuilds na pasta escolhida.")
        val safeId = projectId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        stageRoot.findFile(safeId)?.let(::deleteRecursively)
        val projectDocument = stageRoot.createDirectory(safeId)
            ?: throw IllegalStateException("Não foi possível preparar a cópia temporária do projeto.")
        copyDirectory(source, projectDocument)
        StagedProject("$actualRootPath/NimatiqBuilds/$safeId", stageRoot, projectDocument)
    }

    suspend fun copyKeystoreToStaging(source: File, staged: StagedProject, fileName: String): String = withContext(Dispatchers.IO) {
        require(source.isFile) { "O arquivo de assinatura não está disponível no armazenamento do Nimatiq." }
        val old = staged.projectDocument.findFile(fileName)
        old?.delete()
        val destination = staged.projectDocument.createFile("application/octet-stream", fileName)
            ?: throw IllegalStateException("Não foi possível preparar o arquivo temporário de assinatura.")
        context.contentResolver.openOutputStream(destination.uri, "w")?.use { out ->
            source.inputStream().use { it.copyTo(out) }
        } ?: throw IllegalStateException("Não foi possível gravar o arquivo de assinatura na pasta compartilhada.")
        "${staged.linuxPath}/$fileName"
    }

    suspend fun importBuildArtifacts(staged: StagedProject, projectDirectory: File): List<File> = withContext(Dispatchers.IO) {
        val copied = mutableListOf<File>()
        fun visit(document: DocumentFile, relative: String) {
            document.listFiles().forEach { child ->
                val name = child.name ?: return@forEach
                val rel = if (relative.isEmpty()) name else "$relative/$name"
                if (child.isDirectory) {
                    visit(child, rel)
                } else if ((name.endsWith(".apk", true) || name.endsWith(".aab", true)) && "/build/outputs/" in "/$rel/") {
                    val out = File(projectDirectory, rel)
                    out.parentFile?.mkdirs()
                    context.contentResolver.openInputStream(child.uri)?.use { input ->
                        FileOutputStream(out).use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Não foi possível importar o artefato ${child.name}.")
                    if (out.isFile && out.length() > 0) copied += out
                }
            }
        }
        visit(staged.projectDocument, "")
        val stagedDebugKey = staged.projectDocument.findFile("debug.keystore")
        if (stagedDebugKey?.isFile == true) {
            val localDebugKey = File(projectDirectory, "debug.keystore")
            if (!localDebugKey.exists()) {
                context.contentResolver.openInputStream(stagedDebugKey.uri)?.use { input ->
                    FileOutputStream(localDebugKey).use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Não foi possível copiar o debug.keystore de volta ao projeto.")
            }
        }
        copied
    }

    suspend fun removeStagedKeystore(staged: StagedProject, fileName: String) = withContext(Dispatchers.IO) {
        staged.projectDocument.findFile(fileName)?.delete()
        Unit
    }

    private fun copyDirectory(source: File, target: DocumentFile) {
        source.listFiles()?.sortedBy { it.name }?.forEach { child ->
            val name = child.name
            if (name in setOf(".git", ".gradle", "build") || name == "local.properties" ||
                name.endsWith(".jks", true) || (name.endsWith(".keystore", true) && name != "debug.keystore") || name.endsWith(".p12", true)) return@forEach
            if (child.isDirectory) {
                val sub = target.createDirectory(name) ?: throw IllegalStateException("Não foi possível criar a pasta $name na cópia de build.")
                copyDirectory(child, sub)
            } else if (child.isFile) {
                val output = target.createFile("application/octet-stream", name)
                    ?: throw IllegalStateException("Não foi possível copiar o arquivo $name para Termux.")
                context.contentResolver.openOutputStream(output.uri, "w")?.use { out ->
                    child.inputStream().use { it.copyTo(out) }
                } ?: throw IllegalStateException("Falha ao copiar $name para a pasta compartilhada.")
            }
        }
    }

    private fun deleteRecursively(document: DocumentFile) {
        if (document.isDirectory) document.listFiles().forEach(::deleteRecursively)
        document.delete()
    }
}
