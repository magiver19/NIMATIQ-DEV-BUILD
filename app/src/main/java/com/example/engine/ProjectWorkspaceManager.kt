package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.ProjectEntity
import com.example.domain.model.CompatibilityIssue
import com.example.domain.model.IssueSeverity
import com.example.domain.model.ProjectAnalysis
import com.example.domain.model.ProjectType
import com.example.domain.model.WorkspaceFileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ProjectWorkspaceManager(private val context: Context) {

    val workspacesRoot: File by lazy {
        File(context.filesDir, "workspaces").apply { if (!exists()) mkdirs() }
    }

    suspend fun createScaffoldProject(
        name: String,
        packageName: String,
        projectType: ProjectType,
        compileSdk: String = "35",
        minSdk: String = "24"
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val safeSlug = name.lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "app_${System.currentTimeMillis()}" }
        var projectDir = File(workspacesRoot, safeSlug)
        if (projectDir.exists()) {
            projectDir = File(workspacesRoot, "${safeSlug}_${System.currentTimeMillis() % 10000}")
        }
        projectDir.mkdirs()

        val pkgPath = packageName.replace('.', '/')
        when (projectType) {
            ProjectType.KOTLIN_ANDROID, ProjectType.GRADLE_HYBRID -> {
                writeKotlinAndroidScaffold(projectDir, name, packageName, pkgPath, compileSdk, minSdk)
            }
            ProjectType.JAVA_ANDROID -> {
                writeJavaAndroidScaffold(projectDir, name, packageName, pkgPath, compileSdk, minSdk)
            }
            ProjectType.REACT_NATIVE -> {
                writeReactNativeAndroidScaffold(projectDir, name, packageName, pkgPath, compileSdk, minSdk)
            }
            ProjectType.FLUTTER -> {
                writeFlutterAndroidScaffold(projectDir, name, packageName, pkgPath, compileSdk, minSdk)
            }
        }

        val analysis = analyzeProjectDirectory(UUID.randomUUID().toString(), name, projectDir)
        ProjectEntity(
            id = analysis.projectId,
            name = name,
            path = projectDir.absolutePath,
            projectType = analysis.projectType.name,
            packageName = analysis.packageName,
            gradleVersion = analysis.gradleVersion,
            agpVersion = analysis.agpVersion,
            kotlinVersion = analysis.kotlinVersion,
            compileSdk = analysis.compileSdk,
            buildToolsVersion = analysis.buildToolsVersion,
            ndkVersion = analysis.ndkVersion
        )
    }

    suspend fun importProjectFromZipUri(uri: Uri, projectNameHint: String): ProjectEntity = withContext(Dispatchers.IO) {
        val archiveName = displayNameForUri(uri)?.replace(Regex("(?i)\\.zip$"), "").orEmpty()
        val preferredName = projectNameHint.trim().ifBlank { archiveName }
        context.contentResolver.openInputStream(uri)?.use { input ->
            importProjectFromZipStream(input, preferredName)
        } ?: throw IllegalStateException("Não foi possível abrir o arquivo ZIP selecionado.")
    }

    suspend fun importProjectFromFolderUri(uri: Uri, projectNameHint: String = ""): ProjectEntity = withContext(Dispatchers.IO) {
        val source = DocumentFile.fromTreeUri(context, uri)
            ?: throw IllegalStateException("A pasta selecionada não está mais acessível.")
        require(source.isDirectory) { "Selecione uma pasta de projeto válida." }
        val stagingDir = File(workspacesRoot, ".import_${UUID.randomUUID()}")
        if (!stagingDir.mkdirs()) throw IllegalStateException("Não foi possível preparar a importação do projeto.")
        copyDocumentTree(source, stagingDir)
        val sourceName = projectNameHint.trim().ifBlank { source.name.orEmpty() }
        finalizeImportedDirectory(stagingDir, sourceName)
    }

    suspend fun importProjectFromZipStream(
        inputStream: InputStream,
        projectNameHint: String,
        githubRepoFullName: String = "",
        githubBranch: String = "main"
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val targetDir = File(workspacesRoot, ".import_${UUID.randomUUID()}")
        targetDir.mkdirs()

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry: ZipEntry?
            val rootCanonical = targetDir.canonicalPath
            while (zis.nextEntry.also { entry = it } != null) {
                val e = entry!!
                val outFile = File(targetDir, e.name)
                val outCanonical = outFile.canonicalPath
                // Zip-Slip protection
                if (!outCanonical.startsWith(rootCanonical + File.separator) && outCanonical != rootCanonical) {
                    throw SecurityException("Entrada ZIP insegura detectada: ${e.name}")
                }
                if (e.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
            }
        }

        finalizeImportedDirectory(targetDir, projectNameHint, githubRepoFullName, githubBranch)
    }

    private suspend fun finalizeImportedDirectory(
        targetDir: File,
        projectNameHint: String,
        githubRepoFullName: String = "",
        githubBranch: String = "main"
    ): ProjectEntity {
        val children = targetDir.listFiles()?.toList().orEmpty()
        val candidateRoots = children.filter { it.isDirectory && hasProjectRootMarkers(it) }
        val effectiveDir = when {
            children.size == 1 && children.first().isDirectory -> children.first()
            candidateRoots.size == 1 -> candidateRoots.single()
            else -> targetDir
        }

        val id = UUID.randomUUID().toString()
        val projectName = projectNameHint.trim().substringAfterLast('/').takeIf(String::isNotBlank)
            ?: detectProjectName(effectiveDir)
            ?: effectiveDir.name.takeIf(String::isNotBlank)
            ?: "Projeto importado"
        val slug = workspaceSlug(projectName)
        var finalDir = File(workspacesRoot, slug)
        var suffix = 2
        while (finalDir.exists() && finalDir.canonicalFile != effectiveDir.canonicalFile) {
            finalDir = File(workspacesRoot, "${slug}_$suffix")
            suffix++
        }
        if (finalDir.canonicalFile != effectiveDir.canonicalFile && effectiveDir.renameTo(finalDir)) {
            if (targetDir != effectiveDir) targetDir.deleteRecursively()
        } else if (targetDir != effectiveDir && targetDir.exists() && effectiveDir.parentFile == targetDir) {
            // Keep the extracted project intact if the filesystem declines the same-volume rename.
        }
        val importedDir = if (finalDir.exists()) finalDir else effectiveDir
        val analysis = analyzeProjectDirectory(id, projectName, importedDir)
        return ProjectEntity(
            id = id,
            name = projectName,
            path = importedDir.absolutePath,
            projectType = analysis.projectType.name,
            packageName = analysis.packageName,
            gradleVersion = analysis.gradleVersion,
            agpVersion = analysis.agpVersion,
            kotlinVersion = analysis.kotlinVersion,
            compileSdk = analysis.compileSdk,
            buildToolsVersion = analysis.buildToolsVersion,
            ndkVersion = analysis.ndkVersion,
            githubRepoFullName = githubRepoFullName,
            githubBranch = githubBranch
        )
    }

    private fun displayNameForUri(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        }
    }.getOrNull()

    private fun copyDocumentTree(source: DocumentFile, destination: File) {
        val rootCanonical = destination.canonicalFile.toPath()
        fun copyChildren(sourceDirectory: DocumentFile, targetDirectory: File) {
            sourceDirectory.listFiles().forEach { child ->
                val childName = child.name?.takeIf { name ->
                    name.isNotBlank() && name != "." && name != ".." &&
                        '/' !in name && '\\' !in name && '\u0000' !in name
                } ?: throw SecurityException("A pasta contém um nome de arquivo inválido.")
                val output = File(targetDirectory, childName)
                if (!output.canonicalFile.toPath().startsWith(rootCanonical)) {
                    throw SecurityException("Caminho inseguro encontrado na pasta importada.")
                }
                when {
                    child.isDirectory -> {
                        if (!output.exists() && !output.mkdirs()) {
                            throw IllegalStateException("Não foi possível criar a pasta $childName.")
                        }
                        copyChildren(child, output)
                    }
                    child.isFile -> {
                        output.parentFile?.mkdirs()
                        val input = context.contentResolver.openInputStream(child.uri)
                            ?: throw IllegalStateException("Não foi possível ler $childName.")
                        input.use { sourceStream ->
                            FileOutputStream(output).use { destinationStream -> sourceStream.copyTo(destinationStream) }
                        }
                    }
                }
            }
        }
        copyChildren(source, destination)
    }

    private fun detectProjectName(projectDir: File): String? {
        val pubspecName = File(projectDir, "pubspec.yaml").takeIf(File::isFile)?.readText()?.let {
            Regex("(?m)^\\s*name:\\s*([A-Za-z0-9_-]+)").find(it)?.groupValues?.get(1)
        }
        if (!pubspecName.isNullOrBlank()) return pubspecName

        val packageName = File(projectDir, "package.json").takeIf(File::isFile)?.readText()?.let {
            Regex("\"name\"\\s*:\\s*\"([^\"]+)\"").find(it)?.groupValues?.get(1)
        }
        if (!packageName.isNullOrBlank()) return packageName

        val gradleRoots = listOf(projectDir, File(projectDir, "android"))
        for (root in gradleRoots) {
            val settings = listOf(File(root, "settings.gradle.kts"), File(root, "settings.gradle"))
                .firstOrNull(File::isFile)?.readText().orEmpty()
            val name = Regex("(?m)^\\s*rootProject\\.name\\s*=\\s*[\"']([^\"']+)[\"']")
                .find(settings)?.groupValues?.get(1)?.trim()
            if (!name.isNullOrBlank()) return name
        }
        return null
    }

    private fun hasProjectRootMarkers(directory: File): Boolean =
        File(directory, "settings.gradle").isFile ||
            File(directory, "settings.gradle.kts").isFile ||
            File(directory, "build.gradle").isFile ||
            File(directory, "build.gradle.kts").isFile ||
            File(directory, "package.json").isFile ||
            File(directory, "pubspec.yaml").isFile

    private fun workspaceSlug(name: String): String = name.trim().lowercase()
        .replace(Regex("[^a-z0-9_-]+"), "_")
        .trim('_')
        .take(80)
        .ifBlank { "projeto_importado" }

    suspend fun exportDirectoryToZip(sourceDir: File, destinationUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destinationUri)?.use { out ->
            ZipOutputStream(BufferedOutputStream(out)).use { zos ->
                zipRecursive(sourceDir, sourceDir, zos)
            }
        } ?: throw IllegalStateException("Não foi possível gravar no destino selecionado.")
    }

    suspend fun listFiles(projectDir: File, currentDir: File): List<WorkspaceFileEntry> = withContext(Dispatchers.IO) {
        if (!currentDir.exists() || !currentDir.isDirectory) return@withContext emptyList()
        val rootPath = projectDir.canonicalPath
        currentDir.listFiles()
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?.map { file ->
                val rel = file.canonicalPath.removePrefix(rootPath).trimStart(File.separatorChar)
                WorkspaceFileEntry(
                    name = file.name,
                    absolutePath = file.absolutePath,
                    relativePath = rel.ifBlank { file.name },
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    lastModified = file.lastModified()
                )
            } ?: emptyList()
    }

    suspend fun readTextFile(projectRoot: File, targetFile: File): String = withContext(Dispatchers.IO) {
        requireInsideRoot(projectRoot, targetFile)
        if (!targetFile.exists() || !targetFile.isFile) {
            throw IllegalStateException("Arquivo não encontrado: ${targetFile.name}")
        }
        if (targetFile.length() > 1_000_000L) {
            throw IllegalStateException("Arquivo maior que 1 MB não suportado no editor inline.")
        }
        targetFile.readText(Charsets.UTF_8)
    }

    suspend fun writeTextFile(projectRoot: File, targetFile: File, content: String) = withContext(Dispatchers.IO) {
        requireInsideRoot(projectRoot, targetFile)
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(content, Charsets.UTF_8)
    }

    suspend fun createFileOrFolder(projectRoot: File, parentDir: File, name: String, isDirectory: Boolean): File = withContext(Dispatchers.IO) {
        val cleanName = name.trim().replace("..", "")
        require(cleanName.isNotBlank() && !cleanName.contains('/') && !cleanName.contains('\\')) {
            "Nome inválido"
        }
        val target = File(parentDir, cleanName)
        requireInsideRoot(projectRoot, target)
        if (isDirectory) {
            target.mkdirs()
        } else {
            target.parentFile?.mkdirs()
            target.createNewFile()
        }
        target
    }

    suspend fun deleteEntry(projectRoot: File, target: File): Boolean = withContext(Dispatchers.IO) {
        requireInsideRoot(projectRoot, target)
        if (target.canonicalPath == projectRoot.canonicalPath) return@withContext false
        target.deleteRecursively()
    }

    suspend fun analyzeProjectDirectory(projectId: String, projectName: String, projectDir: File): ProjectAnalysis = withContext(Dispatchers.IO) {
        val hasPubspec = File(projectDir, "pubspec.yaml").exists()
        val hasPackageJson = File(projectDir, "package.json").exists()
        val androidDir = if (hasPubspec || hasPackageJson) {
            val nested = File(projectDir, "android")
            if (nested.exists()) nested else projectDir
        } else projectDir

        val rootBuildGradleKts = File(androidDir, "build.gradle.kts")
        val rootBuildGradle = File(androidDir, "build.gradle")
        val appBuildGradleKts = File(androidDir, "app/build.gradle.kts")
        val appBuildGradle = File(androidDir, "app/build.gradle")
        val wrapperProps = File(androidDir, "gradle/wrapper/gradle-wrapper.properties")
        val libsToml = File(androidDir, "gradle/libs.versions.toml")
        val settingsKts = File(androidDir, "settings.gradle.kts")
        val settingsGroovy = File(androidDir, "settings.gradle")

        val rootGradleText = listOf(rootBuildGradleKts, rootBuildGradle).firstOrNull { it.exists() }?.readText().orEmpty()
        val appGradleText = listOf(appBuildGradleKts, appBuildGradle).firstOrNull { it.exists() }?.readText().orEmpty()
        val wrapperText = if (wrapperProps.exists()) wrapperProps.readText() else ""
        val tomlText = if (libsToml.exists()) libsToml.readText() else ""
        val settingsText = listOf(settingsKts, settingsGroovy).firstOrNull { it.exists() }?.readText().orEmpty()

        val allGradleText = "$rootGradleText\n$appGradleText\n$tomlText"

        val gradleVersion = Regex("""gradle-([0-9]+\.[0-9]+(?:\.[0-9]+)?)""").find(wrapperText)?.groupValues?.get(1) ?: "Não detectado"
        val agpVersion = Regex("""com\.android\.tools\.build:gradle:([0-9.]+)|agp\s*=\s*"([0-9.]+)"|id\("com\.android\.application"\)\s+version\s+"([0-9.]+)"""")
            .find(allGradleText)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() } ?: "Não detectado"
        val kotlinVersion = Regex("""org\.jetbrains\.kotlin[^"']*["':]([0-9.]+)|kotlin\s*=\s*"([0-9.]+)"|kotlin\("android"\)\s+version\s+"([0-9.]+)"""")
            .find(allGradleText)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() } ?: "Não detectado"
        val compileSdk = Regex("""compileSdk(?:Version)?\s*=?\s*([0-9]+)""").find(appGradleText)?.groupValues?.get(1) ?: "Não detectado"
        val minSdk = Regex("""minSdk(?:Version)?\s*=?\s*([0-9]+)""").find(appGradleText)?.groupValues?.get(1) ?: "24"
        val targetSdk = Regex("""targetSdk(?:Version)?\s*=?\s*([0-9]+)""").find(appGradleText)?.groupValues?.get(1) ?: compileSdk
        val buildTools = Regex("""buildToolsVersion\s*=?\s*"([^"]+)"""").find(appGradleText)?.groupValues?.get(1) ?: "Padrão AGP"
        val ndkVersion = Regex("""ndkVersion\s*=?\s*"([^"]+)"""").find(appGradleText)?.groupValues?.get(1) ?: "Não configurado"
        val packageName = Regex("""(?:applicationId|namespace)\s*=?\s*"([^"]+)"""").find(appGradleText)?.groupValues?.get(1) ?: "com.example.app"
        val versionName = Regex("""versionName\s*=?\s*"([^"]+)"""").find(appGradleText)?.groupValues?.get(1) ?: "1.0"
        val versionCode = Regex("""versionCode\s*=?\s*([0-9]+)""").find(appGradleText)?.groupValues?.get(1) ?: "1"
        val javaCompat = Regex("""VERSION_([0-9_]+)""").find(appGradleText)?.groupValues?.get(1)?.replace('_', '.') ?: "17"

        val hasKtSources = projectDir.walkTopDown().maxDepth(8).any { it.isFile && it.extension == "kt" }
        val hasJavaSources = projectDir.walkTopDown().maxDepth(8).any { it.isFile && it.extension == "java" }

        val detectedType = when {
            hasPubspec -> ProjectType.FLUTTER
            hasPackageJson -> ProjectType.REACT_NATIVE
            hasKtSources -> ProjectType.KOTLIN_ANDROID
            hasJavaSources -> ProjectType.JAVA_ANDROID
            else -> ProjectType.GRADLE_HYBRID
        }

        val buildTypes = mutableListOf("debug", "release").apply {
            Regex("""create\("([^"]+)"\)|([a-zA-Z0-9_]+)\s*\{\s*initWith""").findAll(appGradleText).forEach {
                val n = it.groupValues[1].ifBlank { it.groupValues[2] }
                if (n.isNotBlank() && !contains(n)) add(n)
            }
        }
        val productFlavors = Regex("""productFlavors\s*\{([\s\S]*?)\}""").find(appGradleText)?.groupValues?.get(1)?.let { block ->
            Regex("""create\("([^"]+)"\)|([a-zA-Z0-9_]+)\s*\{""").findAll(block)
                .mapNotNull { it.groupValues[1].ifBlank { it.groupValues[2] }.takeIf(String::isNotBlank) }
                .distinct().toList()
        } ?: emptyList()

        val modules = Regex("""include\(([^)]+)\)|include\s+['"]([^'"]+)['"]""").findAll(settingsText)
            .map { it.groupValues[1].ifBlank { it.groupValues[2] }.replace("\"", "").replace("'", "").trim() }
            .filter { it.isNotBlank() }.toList().ifEmpty { listOf(":app") }

        val hasWrapper = File(androidDir, "gradlew").exists() && wrapperProps.exists()
        val hasSigningConfig = appGradleText.contains("signingConfigs") && appGradleText.contains("signingConfig")

        val issues = mutableListOf<CompatibilityIssue>()
        if (!hasWrapper) {
            issues += CompatibilityIssue(
                severity = IssueSeverity.WARNING,
                title = "Gradle Wrapper (gradlew) ausente",
                description = "O projeto não possui ./gradlew ou gradle-wrapper.properties completo.",
                suggestedAction = "Gerar wrapper padrão compatível com AGP",
                autoFixFile = "gradle/wrapper/gradle-wrapper.properties",
                autoFixDescription = "Criar gradle-wrapper.properties (Gradle 8.11.1)"
            )
        }
        if (agpVersion.startsWith("8.") && gradleVersion != "Não detectado") {
            val majorMinor = gradleVersion.split(".").take(2).joinToString(".").toDoubleOrNull() ?: 0.0
            if (majorMinor in 1.0..7.9) {
                issues += CompatibilityIssue(
                    severity = IssueSeverity.ERROR,
                    title = "Incompatibilidade AGP $agpVersion ↔ Gradle $gradleVersion",
                    description = "AGP 8.x exige Gradle 8.x e JDK 17+.",
                    suggestedAction = "Atualizar distributionUrl para Gradle 8.11.1",
                    autoFixFile = "gradle/wrapper/gradle-wrapper.properties",
                    autoFixDescription = "Atualizar Gradle Wrapper para 8.11.1"
                )
            }
        }
        if (!hasSigningConfig) {
            issues += CompatibilityIssue(
                severity = IssueSeverity.INFO,
                title = "Assinatura Release não configurada",
                description = "Builds Release exigem signingConfigs com variáveis de ambiente seguras.",
                suggestedAction = "Configurar perfil de assinatura no Keystore Manager"
            )
        }
        if (compileSdk == "Não detectado") {
            issues += CompatibilityIssue(
                severity = IssueSeverity.WARNING,
                title = "compileSdk não identificado no módulo :app",
                description = "Verifique app/build.gradle(.kts) antes de compilar.",
                suggestedAction = "Inspecionar app/build.gradle.kts no editor de arquivos"
            )
        }

        ProjectAnalysis(
            projectId = projectId,
            projectName = projectName,
            projectType = detectedType,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            gradleVersion = gradleVersion,
            agpVersion = agpVersion,
            kotlinVersion = kotlinVersion,
            compileSdk = compileSdk,
            minSdk = minSdk,
            targetSdk = targetSdk,
            buildToolsVersion = buildTools,
            ndkVersion = ndkVersion,
            javaCompatibility = javaCompat,
            buildTypes = buildTypes,
            productFlavors = productFlavors,
            hasGradleWrapper = hasWrapper,
            hasSigningConfig = hasSigningConfig,
            detectedModules = modules,
            compatibilityIssues = issues
        )
    }

    suspend fun applyGradleWrapperFix(projectDir: File) = withContext(Dispatchers.IO) {
        val wrapperDir = File(projectDir, "gradle/wrapper").apply { mkdirs() }
        File(wrapperDir, "gradle-wrapper.properties").writeText(
            """
            distributionBase=GRADLE_USER_HOME
            distributionPath=wrapper/dists
            distributionUrl=https\://services.gradle.org/distributions/gradle-8.11.1-bin.zip
            networkTimeout=10000
            validateDistributionUrl=true
            zipStoreBase=GRADLE_USER_HOME
            zipStorePath=wrapper/dists
            """.trimIndent() + "\n"
        )
        writeGradleBootstrapWrapper(projectDir)
    }

    private fun writeGradleBootstrapWrapper(projectDir: File) {
        File(projectDir, "gradlew").writeText(
            """
            #!/usr/bin/env sh
            set -eu
            PROPERTIES="${'$'}(dirname "${'$'}0")/gradle/wrapper/gradle-wrapper.properties"
            DIST_URL="${'$'}(sed -n 's/^distributionUrl=//p' "${'$'}PROPERTIES" | sed 's/\\:/:/g')"
            case "${'$'}DIST_URL" in https://services.gradle.org/distributions/gradle-*.zip) ;; *) echo "Unsupported Gradle distribution URL" >&2; exit 2 ;; esac
            ARCHIVE="${'$'}{DIST_URL##*/}"
            VERSION="${'$'}{ARCHIVE#gradle-}"
            VERSION="${'$'}{VERSION%.zip}"
            VERSION="${'$'}{VERSION%-bin}"
            VERSION="${'$'}{VERSION%-all}"
            CACHE="${'$'}{GRADLE_USER_HOME:-${'$'}HOME/.gradle}/nimatiq-distributions"
            GRADLE_HOME="${'$'}CACHE/gradle-${'$'}VERSION"
            if [ ! -x "${'$'}GRADLE_HOME/bin/gradle" ]; then
              mkdir -p "${'$'}CACHE"
              TMP="${'$'}CACHE/gradle-${'$'}VERSION.zip"
              if command -v curl >/dev/null 2>&1; then curl -fL "${'$'}DIST_URL" -o "${'$'}TMP"
              elif command -v wget >/dev/null 2>&1; then wget -O "${'$'}TMP" "${'$'}DIST_URL"
              else echo "Install curl or wget and unzip before building" >&2; exit 127; fi
              unzip -q -o "${'$'}TMP" -d "${'$'}CACHE"
              rm -f "${'$'}TMP"
            fi
            if command -v aapt2 >/dev/null 2>&1; then
              exec "${'$'}GRADLE_HOME/bin/gradle" "-Pandroid.aapt2FromMavenOverride=${'$'}(command -v aapt2)" "${'$'}@"
            fi
            exec "${'$'}GRADLE_HOME/bin/gradle" "${'$'}@"
            """.trimIndent() + "\n"
        )
        File(projectDir, "gradlew").setExecutable(true, false)
    }

    private fun requireInsideRoot(root: File, target: File) {
        val rootPath = root.canonicalPath
        val targetPath = target.canonicalPath
        if (targetPath != rootPath && !targetPath.startsWith(rootPath + File.separator)) {
            throw SecurityException("Acesso negado fora do diretório do projeto.")
        }
    }

    private fun zipRecursive(root: File, current: File, zos: ZipOutputStream) {
        val files = current.listFiles() ?: return
        for (file in files) {
            if (file.name == ".git" || file.name == "build" || file.name == ".gradle") continue
            val relPath = file.canonicalPath.removePrefix(root.canonicalPath).trimStart(File.separatorChar)
            if (file.isDirectory) {
                zos.putNextEntry(ZipEntry("$relPath/"))
                zos.closeEntry()
                zipRecursive(root, file, zos)
            } else {
                zos.putNextEntry(ZipEntry(relPath))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun writeKotlinAndroidScaffold(
        dir: File,
        name: String,
        pkg: String,
        pkgPath: String,
        compileSdk: String,
        minSdk: String
    ) {
        File(dir, "gradle/wrapper").mkdirs()
        File(dir, "app/src/main/java/$pkgPath").mkdirs()
        File(dir, "app/src/main/res/values").mkdirs()

        File(dir, "settings.gradle.kts").writeText(
            """
            pluginManagement {
                repositories {
                    google()
                    mavenCentral()
                    gradlePluginPortal()
                }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories {
                    google()
                    mavenCentral()
                }
            }
            rootProject.name = "${name.replace("\"", "")}"
            include(":app")
            """.trimIndent() + "\n"
        )

        File(dir, "build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application") version "8.7.3" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
            }
            """.trimIndent() + "\n"
        )

        File(dir, "gradle/wrapper/gradle-wrapper.properties").writeText(
            """
            distributionBase=GRADLE_USER_HOME
            distributionPath=wrapper/dists
            distributionUrl=https\://services.gradle.org/distributions/gradle-8.11.1-bin.zip
            zipStoreBase=GRADLE_USER_HOME
            zipStorePath=wrapper/dists
            """.trimIndent() + "\n"
        )
        writeGradleBootstrapWrapper(dir)

        File(dir, "gradle.properties").writeText(
            """
            org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
            android.useAndroidX=true
            kotlin.code.style=official
            android.nonTransitiveRClass=true
            """.trimIndent() + "\n"
        )

        File(dir, "app/build.gradle.kts").writeText(
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
            }

            android {
                namespace = "$pkg"
                compileSdk = $compileSdk

                defaultConfig {
                    applicationId = "$pkg"
                    minSdk = $minSdk
                    targetSdk = $compileSdk
                    versionCode = 1
                    versionName = "1.0.0"
                }

                signingConfigs {
                    create("release") {
                        val releasePath = System.getenv("KEYSTORE_PATH")
                        if (!releasePath.isNullOrBlank()) {
                            storeFile = file(releasePath)
                            storePassword = System.getenv("STORE_PASSWORD")
                            keyAlias = System.getenv("KEY_ALIAS")
                            keyPassword = System.getenv("KEY_PASSWORD")
                        }
                    }
                }

                buildTypes {
                    debug {
                        // AGP supplies its default debug signing key.
                    }
                    release {
                        isMinifyEnabled = false
                        signingConfig = signingConfigs.getByName("release")
                    }
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions {
                    jvmTarget = "17"
                }
            }

            dependencies {
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.appcompat:appcompat:1.7.0")
            }
            """.trimIndent() + "\n"
        )

        File(dir, "app/src/main/AndroidManifest.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application
                    android:label="@string/app_name"
                    android:theme="@android:style/Theme.Material.NoActionBar">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """.trimIndent() + "\n"
        )

        File(dir, "app/src/main/res/values/strings.xml").writeText(
            """
            <resources>
                <string name="app_name">$name</string>
            </resources>
            """.trimIndent() + "\n"
        )

        File(dir, "app/src/main/java/$pkgPath/MainActivity.kt").writeText(
            """
            package $pkg

            import android.app.Activity
            import android.os.Bundle
            import android.widget.TextView

            class MainActivity : Activity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    val tv = TextView(this).apply {
                        text = "$name — Built with Nimatiq Build Terminal"
                        textSize = 20f
                        setPadding(48, 96, 48, 48)
                    }
                    setContentView(tv)
                }
            }
            """.trimIndent() + "\n"
        )

        writeGradleBootstrapWrapper(dir)
    }

    private fun writeJavaAndroidScaffold(
        dir: File,
        name: String,
        pkg: String,
        pkgPath: String,
        compileSdk: String,
        minSdk: String
    ) {
        writeKotlinAndroidScaffold(dir, name, pkg, pkgPath, compileSdk, minSdk)
        File(dir, "app/src/main/java/$pkgPath/MainActivity.kt").delete()
        File(dir, "build.gradle").writeText(
            """
            plugins {
                id 'com.android.application' version '8.7.3' apply false
            }
            """.trimIndent() + "\n"
        )
        File(dir, "build.gradle.kts").delete()
        File(dir, "app/build.gradle.kts").delete()
        File(dir, "app/build.gradle").writeText(
            """
            plugins {
                id 'com.android.application'
            }

            android {
                namespace '$pkg'
                compileSdk $compileSdk

                defaultConfig {
                    applicationId "$pkg"
                    minSdk $minSdk
                    targetSdk $compileSdk
                    versionCode 1
                    versionName "1.0.0"
                }

                buildTypes {
                    release {
                        minifyEnabled false
                    }
                }
                compileOptions {
                    sourceCompatibility JavaVersion.VERSION_17
                    targetCompatibility JavaVersion.VERSION_17
                }
            }

            dependencies {
                implementation 'androidx.appcompat:appcompat:1.7.0'
            }
            """.trimIndent() + "\n"
        )
        File(dir, "app/src/main/java/$pkgPath/MainActivity.java").writeText(
            """
            package $pkg;

            import android.app.Activity;
            import android.os.Bundle;
            import android.widget.TextView;

            public class MainActivity extends Activity {
                @Override
                protected void onCreate(Bundle savedInstanceState) {
                    super.onCreate(savedInstanceState);
                    TextView tv = new TextView(this);
                    tv.setText("$name — Java Android Project");
                    setContentView(tv);
                }
            }
            """.trimIndent() + "\n"
        )
    }

    private fun writeReactNativeAndroidScaffold(
        dir: File,
        name: String,
        pkg: String,
        pkgPath: String,
        compileSdk: String,
        minSdk: String
    ) {
        File(dir, "package.json").writeText(
            """
            {
              "name": "${name.lowercase().replace(" ", "-")}",
              "version": "1.0.0",
              "private": true,
              "scripts": {
                "android": "react-native run-android",
                "build:apk": "cd android && ./gradlew assembleRelease"
              },
              "dependencies": {
                "react": "18.3.1",
                "react-native": "0.76.5"
              }
            }
            """.trimIndent() + "\n"
        )
        val androidSubDir = File(dir, "android")
        writeKotlinAndroidScaffold(androidSubDir, name, pkg, pkgPath, compileSdk, minSdk)
    }

    private fun writeFlutterAndroidScaffold(
        dir: File,
        name: String,
        pkg: String,
        pkgPath: String,
        compileSdk: String,
        minSdk: String
    ) {
        File(dir, "pubspec.yaml").writeText(
            """
            name: ${name.lowercase().replace(Regex("[^a-z0-9_]"), "_")}
            description: Flutter Android project managed by Nimatiq Build Terminal
            version: 1.0.0+1
            environment:
              sdk: ">=3.4.0 <4.0.0"
            dependencies:
              flutter:
                sdk: flutter
            """.trimIndent() + "\n"
        )
        File(dir, "lib").mkdirs()
        File(dir, "lib/main.dart").writeText(
            """
            import 'package:flutter/material.dart';

            void main() => runApp(const MaterialApp(home: Scaffold(body: Center(child: Text('$name')))));
            """.trimIndent() + "\n"
        )
        val androidSubDir = File(dir, "android")
        writeKotlinAndroidScaffold(androidSubDir, name, pkg, pkgPath, compileSdk, minSdk)
    }
}
