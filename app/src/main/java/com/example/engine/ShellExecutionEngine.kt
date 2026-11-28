package com.example.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import com.example.data.local.EnvironmentSettings
import com.example.data.local.ExecutionMode
import com.example.domain.model.EnvironmentSnapshot
import com.example.domain.model.TerminalLine
import com.example.domain.model.TerminalStream
import com.example.domain.model.ToolProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CommandExecutionUpdate(
    val line: TerminalLine? = null,
    val newWorkingDir: String? = null,
    val updatedEnv: Map<String, String>? = null,
    val clearBuffer: Boolean = false,
    val finishedExitCode: Int? = null
)

class ShellExecutionEngine(private val context: Context) {

    private val runningProcesses = ConcurrentHashMap<String, Process>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.MINUTES)
            .writeTimeout(5, TimeUnit.MINUTES)
            .build()
    }

    val workspaceRoot: File by lazy {
        File(context.filesDir, "workspaces").apply { if (!exists()) mkdirs() }
    }

    fun executeCommandStream(
        sessionId: String,
        rawCommand: String,
        currentDir: String,
        sessionEnv: Map<String, String>,
        settings: EnvironmentSettings,
        runnerToken: String,
        githubToken: String
    ): Flow<CommandExecutionUpdate> = callbackFlow {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            trySend(CommandExecutionUpdate(finishedExitCode = 0))
            close()
            return@callbackFlow
        }

        val sensitiveEnv = sessionEnv.filterKeys {
            it.contains("PASSWORD", ignoreCase = true) || it.contains("SECRET", ignoreCase = true) ||
                it.contains("TOKEN", ignoreCase = true) || it.contains("KEYSTORE", ignoreCase = true)
        }.values
        val secretsToMask = (listOf(runnerToken, githubToken) + sensitiveEnv).filter { it.isNotBlank() && it.length >= 4 }.distinct()

        // Built-in terminal control commands
        if (trimmed == "clear") {
            trySend(CommandExecutionUpdate(clearBuffer = true, finishedExitCode = 0))
            close()
            return@callbackFlow
        }

        if (settings.executionMode == ExecutionMode.TERMUX) {
            if (trimmed.startsWith("export ") && !trimmed.contains(";") && !trimmed.contains("&&")) {
                val assignment = trimmed.removePrefix("export ").trim()
                val eqIdx = assignment.indexOf('=')
                if (eqIdx > 0) {
                    val key = assignment.substring(0, eqIdx).trim()
                    val value = assignment.substring(eqIdx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
                    trySend(CommandExecutionUpdate(
                        line = TerminalLine(text = "Variável de sessão definida: $key", stream = TerminalStream.SYSTEM),
                        updatedEnv = sessionEnv.toMutableMap().apply { put(key, value) },
                        finishedExitCode = 0
                    ))
                    close()
                    return@callbackFlow
                }
            }
            if (trimmed.startsWith("unset ") && !trimmed.contains(";") && !trimmed.contains("&&")) {
                val key = trimmed.removePrefix("unset ").trim()
                trySend(CommandExecutionUpdate(
                    line = TerminalLine(text = "Variável removida: $key", stream = TerminalStream.SYSTEM),
                    updatedEnv = sessionEnv.toMutableMap().apply { remove(key) },
                    finishedExitCode = 0
                ))
                close()
                return@callbackFlow
            }
            if (trimmed == "cd" || trimmed.startsWith("cd ")) {
                val home = "/data/data/com.termux/files/home"
                val target = if (trimmed == "cd") home else trimmed.removePrefix("cd ").trim().removeSurrounding("\"").removeSurrounding("'")
                val startDir = currentDir.takeIf { it.startsWith("/storage/emulated/0/") || it.startsWith(home) } ?: home
                val candidate = if (target.startsWith("/")) File(target) else File(startDir, target)
                val normalized = runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
                val permitted = normalized == home || normalized.startsWith("$home/") || normalized == "/storage/emulated/0" || normalized.startsWith("/storage/emulated/0/")
                if (!permitted) {
                    trySend(CommandExecutionUpdate(line = TerminalLine(text = "cd bloqueado: o Termux só pode acessar HOME e armazenamento compartilhado.", stream = TerminalStream.WARNING), finishedExitCode = 126))
                } else {
                    trySend(CommandExecutionUpdate(newWorkingDir = normalized, finishedExitCode = 0))
                }
                close()
                return@callbackFlow
            }
            executeViaTermux(
                command = trimmed,
                currentDir = currentDir,
                sessionEnv = sessionEnv,
                settings = settings,
                secretsToMask = secretsToMask,
                emit = { trySend(it) }
            )
            close()
            return@callbackFlow
        }

        if (settings.executionMode == ExecutionMode.REMOTE_LINUX_RUNNER && settings.runnerBaseUrl.isNotBlank()) {
            executeOnRemoteRunner(
                sessionId = sessionId,
                command = trimmed,
                currentDir = currentDir,
                sessionEnv = sessionEnv,
                settings = settings,
                runnerToken = runnerToken,
                secretsToMask = secretsToMask,
                emit = { trySend(it) }
            )
            close()
            return@callbackFlow
        }

        // Local Android Linux shell execution
        val workDirFile = resolveSafeDir(currentDir, settings.sandboxPathJail)
        if (!workDirFile.exists() || !workDirFile.isDirectory) {
            trySend(
                CommandExecutionUpdate(
                    line = TerminalLine(
                        text = "Diretório de trabalho inválido: ${workDirFile.absolutePath}",
                        stream = TerminalStream.STDERR
                    ),
                    finishedExitCode = 1
                )
            )
            close()
            return@callbackFlow
        }

        // Handle pure `export KEY=VALUE` or `unset KEY`
        if (trimmed.startsWith("export ") && !trimmed.contains(";") && !trimmed.contains("&&")) {
            val assignment = trimmed.removePrefix("export ").trim()
            val eqIdx = assignment.indexOf('=')
            if (eqIdx > 0) {
                val key = assignment.substring(0, eqIdx).trim()
                val value = assignment.substring(eqIdx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
                val nextEnv = sessionEnv.toMutableMap().apply { put(key, value) }
                trySend(
                    CommandExecutionUpdate(
                        line = TerminalLine(
                            text = "Variável de sessão definida: $key",
                            stream = TerminalStream.SYSTEM
                        ),
                        updatedEnv = nextEnv,
                        finishedExitCode = 0
                    )
                )
                close()
                return@callbackFlow
            }
        }
        if (trimmed.startsWith("unset ") && !trimmed.contains(";") && !trimmed.contains("&&")) {
            val key = trimmed.removePrefix("unset ").trim()
            val nextEnv = sessionEnv.toMutableMap().apply { remove(key) }
            trySend(
                CommandExecutionUpdate(
                    line = TerminalLine(
                        text = "Variável removida: $key",
                        stream = TerminalStream.SYSTEM
                    ),
                    updatedEnv = nextEnv,
                    finishedExitCode = 0
                )
            )
            close()
            return@callbackFlow
        }

        // Handle `cd <target>` tracking real filesystem path
        if (trimmed == "cd" || trimmed.startsWith("cd ")) {
            val targetArg = if (trimmed == "cd") workspaceRoot.absolutePath else trimmed.removePrefix("cd ").trim()
            val cleanArg = targetArg.removeSurrounding("\"").removeSurrounding("'")
            val candidate = if (cleanArg.startsWith("/")) File(cleanArg) else File(workDirFile, cleanArg)
            val canonical = runCatching { candidate.canonicalFile }.getOrNull()
            if (canonical == null || !canonical.exists() || !canonical.isDirectory) {
                trySend(
                    CommandExecutionUpdate(
                        line = TerminalLine(
                            text = "sh: cd: $cleanArg: Diretório não encontrado",
                            stream = TerminalStream.STDERR
                        ),
                        finishedExitCode = 1
                    )
                )
            } else if (settings.sandboxPathJail && !isInsideSandbox(canonical)) {
                trySend(
                    CommandExecutionUpdate(
                        line = TerminalLine(
                            text = "Bloqueio de segurança (Path Jail): acesso restrito ao workspace (${workspaceRoot.absolutePath})",
                            stream = TerminalStream.WARNING
                        ),
                        finishedExitCode = 126
                    )
                )
            } else {
                trySend(
                    CommandExecutionUpdate(
                        newWorkingDir = canonical.absolutePath,
                        finishedExitCode = 0
                    )
                )
            }
            close()
            return@callbackFlow
        }

        // Path traversal guard when sandbox jail is active
        if (settings.sandboxPathJail && containsBlockedEscapePattern(trimmed)) {
            trySend(
                CommandExecutionUpdate(
                    line = TerminalLine(
                        text = "Operação bloqueada pela política de isolamento de projeto (Path Jail ativo).",
                        stream = TerminalStream.WARNING
                    ),
                    finishedExitCode = 126
                )
            )
            close()
            return@callbackFlow
        }

        val shellBin = resolveShellBinary()
        val pb = ProcessBuilder(shellBin, "-c", trimmed)
        pb.directory(workDirFile)
        val env = pb.environment()
        env["HOME"] = workspaceRoot.absolutePath
        env["PWD"] = workDirFile.absolutePath
        env["TERM"] = "xterm-256color"
        if (settings.javaHome.isNotBlank()) env["JAVA_HOME"] = settings.javaHome
        if (settings.androidHome.isNotBlank()) env["ANDROID_HOME"] = settings.androidHome
        if (settings.androidSdkRoot.isNotBlank()) env["ANDROID_SDK_ROOT"] = settings.androidSdkRoot
        if (settings.androidNdkHome.isNotBlank()) env["ANDROID_NDK_HOME"] = settings.androidNdkHome
        if (settings.customPathAppend.isNotBlank()) {
            val basePath = env["PATH"] ?: "/system/bin:/system/xbin"
            env["PATH"] = "$basePath:${settings.customPathAppend}"
        }
        sessionEnv.forEach { (k, v) -> env[k] = v }

        try {
            val process = pb.start()
            runningProcesses[sessionId] = process

            coroutineScope {
                val stdoutJob = async(Dispatchers.IO) {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val safe = redactSecrets(line!!, secretsToMask)
                            trySend(
                                CommandExecutionUpdate(
                                    line = TerminalLine(text = safe, stream = TerminalStream.STDOUT)
                                )
                            )
                        }
                    }
                }
                val stderrJob = async(Dispatchers.IO) {
                    BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            val safe = redactSecrets(line!!, secretsToMask)
                            trySend(
                                CommandExecutionUpdate(
                                    line = TerminalLine(text = safe, stream = TerminalStream.STDERR)
                                )
                            )
                        }
                    }
                }
                stdoutJob.await()
                stderrJob.await()
            }

            val completed = process.waitFor(settings.commandTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            val exitCode = if (completed) {
                process.exitValue()
            } else {
                process.destroyForcibly()
                trySend(
                    CommandExecutionUpdate(
                        line = TerminalLine(
                            text = "Processo encerrado por timeout (${settings.commandTimeoutSeconds}s).",
                            stream = TerminalStream.WARNING
                        )
                    )
                )
                124
            }
            runningProcesses.remove(sessionId)
            trySend(CommandExecutionUpdate(finishedExitCode = exitCode))
            close()
        } catch (e: Exception) {
            runningProcesses.remove(sessionId)
            trySend(
                CommandExecutionUpdate(
                    line = TerminalLine(
                        text = "Erro ao iniciar processo Linux: ${e.message ?: "desconhecido"}",
                        stream = TerminalStream.STDERR
                    ),
                    finishedExitCode = 1
                )
            )
            close()
        }

        awaitClose {
            runningProcesses.remove(sessionId)?.destroyForcibly()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun executeViaTermux(
        command: String,
        currentDir: String,
        sessionEnv: Map<String, String>,
        settings: EnvironmentSettings,
        secretsToMask: List<String>,
        emit: (CommandExecutionUpdate) -> Unit
    ) {
        val termuxPackage = "com.termux"
        val permission = "com.termux.permission.RUN_COMMAND"
        if (runCatching { context.packageManager.getPackageInfo(termuxPackage, 0) }.isFailure) {
            emit(CommandExecutionUpdate(
                line = TerminalLine(text = "Termux não está instalado. Instale o Termux oficial e habilite a integração externa.", stream = TerminalStream.STDERR),
                finishedExitCode = 127
            ))
            return
        }
        if (context.packageManager.checkPermission(permission, context.packageName) != PackageManager.PERMISSION_GRANTED) {
            emit(CommandExecutionUpdate(
                line = TerminalLine(text = "Permissão RUN_COMMAND não concedida. Autorize o Nimatiq em Permissões do Android e habilite allow-external-apps=true no Termux.", stream = TerminalStream.STDERR),
                finishedExitCode = 126
            ))
            return
        }

        val (executionId, deferred) = TermuxCommandCallbacks.create()
        try {
            val callbackIntent = Intent(context, TermuxCommandResultReceiver::class.java)
                .setAction("com.example.nimatiq.TERMUX_RESULT")
                .putExtra(TermuxCommandCallbacks.CALLBACK_ID_KEY, executionId)
            val flags = PendingIntent.FLAG_ONE_SHOT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pendingResult = PendingIntent.getBroadcast(context, executionId.hashCode(), callbackIntent, flags)
            val termuxEnv = linkedMapOf<String, String>()
            if (settings.javaHome.isNotBlank()) termuxEnv["JAVA_HOME"] = settings.javaHome
            if (settings.androidHome.isNotBlank()) termuxEnv["ANDROID_HOME"] = settings.androidHome
            if (settings.androidSdkRoot.isNotBlank()) termuxEnv["ANDROID_SDK_ROOT"] = settings.androidSdkRoot
            if (settings.androidNdkHome.isNotBlank()) termuxEnv["ANDROID_NDK_HOME"] = settings.androidNdkHome
            termuxEnv.putAll(sessionEnv)
            val envPrefix = termuxEnv.entries
                .filter { it.key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) }
                .joinToString("; ") { (key, value) -> "export $key=${shellQuote(value)}" }
            val pathPrefix = settings.customPathAppend.takeIf { it.isNotBlank() }
                ?.let { "export PATH=${shellQuote(it)}:\"\$PATH\"" }.orEmpty()
            val commandPrefix = listOf(envPrefix, pathPrefix).filter { it.isNotBlank() }.joinToString("; ")
            val dispatchedCommand = if (commandPrefix.isBlank()) command else "$commandPrefix; $command"
            val workDir = currentDir.takeIf {
                it.startsWith("/storage/emulated/0/") || it == "/storage/emulated/0" || it.startsWith("/data/data/com.termux/files/home")
            } ?: "/data/data/com.termux/files/home"
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName(termuxPackage, "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", dispatchedCommand))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", workDir)
                putExtra("com.termux.RUN_COMMAND_RUNNER", "app-shell")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pendingResult)
                putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "Nimatiq: ${command.take(80)}")
                putExtra("com.termux.RUN_COMMAND_COMMAND_DESCRIPTION", "Comando enviado pelo terminal/build assistido do Nimatiq.")
            }
            try {
                context.startService(intent)
            } catch (error: Exception) {
                emit(CommandExecutionUpdate(
                    line = TerminalLine(text = "Termux recusou o comando. Verifique RUN_COMMAND e allow-external-apps=true: ${error.message}", stream = TerminalStream.STDERR),
                    finishedExitCode = 126
                ))
                return
            }
            emit(CommandExecutionUpdate(line = TerminalLine(text = "Comando enviado ao Termux; aguardando saída...", stream = TerminalStream.SYSTEM)))
            val result = withTimeoutOrNull(settings.commandTimeoutSeconds.coerceIn(30, 3600) * 1000L) {
                deferred.await()
            }
            if (result == null) {
                emit(CommandExecutionUpdate(
                    line = TerminalLine(text = "Tempo limite aguardando o Termux (${settings.commandTimeoutSeconds}s); o processo pode continuar em segundo plano.", stream = TerminalStream.WARNING),
                    finishedExitCode = 124
                ))
                return
            }
            result.stdout.lineSequence().filter(String::isNotEmpty).forEach { line ->
                emit(CommandExecutionUpdate(line = TerminalLine(text = redactSecrets(line, secretsToMask), stream = TerminalStream.STDOUT)))
            }
            result.stderr.lineSequence().filter(String::isNotEmpty).forEach { line ->
                emit(CommandExecutionUpdate(line = TerminalLine(text = redactSecrets(line, secretsToMask), stream = TerminalStream.STDERR)))
            }
            if (result.error.isNotBlank()) emit(CommandExecutionUpdate(line = TerminalLine(text = result.error, stream = TerminalStream.STDERR)))
            emit(CommandExecutionUpdate(finishedExitCode = result.exitCode))
        } catch (error: Exception) {
            emit(CommandExecutionUpdate(
                line = TerminalLine(text = "Falha na comunicação com Termux: ${error.message ?: "erro desconhecido"}", stream = TerminalStream.STDERR),
                finishedExitCode = 1
            ))
        } finally {
            TermuxCommandCallbacks.remove(executionId)
        }
    }

    private fun shellQuote(value: String): String = "'${value.replace("'", "'\\''")}'"

    fun interruptSession(sessionId: String): Boolean {
        val process = runningProcesses.remove(sessionId) ?: return false
        process.destroyForcibly()
        return true
    }

    fun getAutocompleteSuggestions(prefix: String, currentDir: String): List<String> {
        val token = prefix.trimStart().substringAfterLast(" ")
        val dir = File(currentDir)
        val fileMatches = if (dir.exists() && dir.isDirectory) {
            dir.listFiles()
                ?.map { if (it.isDirectory) "${it.name}/" else it.name }
                ?.filter { it.startsWith(token, ignoreCase = true) }
                ?: emptyList()
        } else emptyList()

        val cmdMatches = if (!prefix.trimStart().contains(" ")) {
            COMMON_LINUX_AND_DEV_COMMANDS.filter { it.startsWith(token, ignoreCase = true) }
        } else emptyList()

        return (cmdMatches + fileMatches).distinct().take(12)
    }

    suspend fun probeEnvironment(
        settings: EnvironmentSettings,
        runnerToken: String
    ): EnvironmentSnapshot = withContext(Dispatchers.IO) {
        val stat = StatFs(context.filesDir.absolutePath)
        val freeBytes = stat.availableBytes
        val totalBytes = stat.totalBytes

        val localProbes = mutableListOf<ToolProbeResult>()
        val probeScript = ALL_TOOLS.joinToString("\n") { (name, _) ->
            "p=$(command -v $name 2>/dev/null); echo \"$name|\$p\""
        }
        val localPaths = mutableMapOf<String, String>()
        runCatching {
            val process = ProcessBuilder(resolveShellBinary(), "-c", probeScript).start()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                reader.lineSequence().forEach { line ->
                    val parts = line.split("|", limit = 2)
                    if (parts.size == 2 && parts[1].isNotBlank()) {
                        localPaths[parts[0]] = parts[1].trim()
                    }
                }
            }
            process.waitFor(5, TimeUnit.SECONDS)
        }

        val uname = runQuickShell("uname -s -r") ?: "Linux"
        val arch = runQuickShell("uname -m") ?: System.getProperty("os.arch").orEmpty()

        var runnerConnected = false
        var runnerStatusMessage = "Modo Local Android ativo (Container Remoto não configurado)"
        var runnerJdk = ""
        var runnerGradle = ""
        var runnerSdk = ""
        var runnerNdk = ""
        var runnerBuildTools = ""
        var runnerCMake = ""
        var runnerNinja = ""
        var runnerFree = 0L
        val runnerToolMap = mutableMapOf<String, String>()

        if (settings.runnerBaseUrl.isNotBlank()) {
            if (runnerToken.isBlank()) {
                runnerStatusMessage = "URL do Runner configurada, mas o Bearer Token ainda não foi salvo."
            } else {
            val base = settings.runnerBaseUrl.trimEnd('/')
            val reqBuilder = Request.Builder().url("$base/api/v1/env").get()
            reqBuilder.addHeader("Authorization", "Bearer $runnerToken")
            runCatching {
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && bodyStr.isNotBlank()) {
                        val json = JSONObject(bodyStr)
                        runnerConnected = true
                        runnerStatusMessage = "Conectado ao Runner Linux (${json.optString("hostname", "container")})"
                        runnerJdk = json.optString("jdkVersion", "")
                        runnerGradle = json.optString("gradleVersion", "")
                        runnerSdk = json.optString("androidSdk", "")
                        runnerNdk = json.optString("ndkVersion", "")
                        runnerBuildTools = json.optString("buildTools", "")
                        runnerCMake = json.optString("cmakeVersion", "")
                        runnerNinja = json.optString("ninjaVersion", "")
                        runnerFree = json.optLong("freeSpaceBytes", 0L)
                        val toolsObj = json.optJSONObject("tools")
                        if (toolsObj != null) {
                            val keys = toolsObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                runnerToolMap[k] = toolsObj.optString(k, "")
                            }
                        }
                    } else {
                        runnerStatusMessage = "Runner respondeu HTTP ${resp.code}"
                    }
                }
            }.onFailure { err ->
                runnerStatusMessage = "Falha ao conectar no Runner: ${err.message}"
            }
            }
        }

        ALL_TOOLS.forEach { (toolName, category) ->
            val local = localPaths[toolName].orEmpty()
            val runnerVer = runnerToolMap[toolName].orEmpty()
            localProbes += ToolProbeResult(
                name = toolName,
                category = category,
                availableLocally = local.isNotBlank(),
                localPath = local,
                availableOnRunner = runnerVer.isNotBlank(),
                runnerVersion = runnerVer
            )
        }

        EnvironmentSnapshot(
            osName = System.getProperty("os.name") ?: "Linux",
            osArch = arch,
            kernelVersion = uname,
            deviceFreeSpaceBytes = freeBytes,
            deviceTotalSpaceBytes = totalBytes,
            runnerConnected = runnerConnected,
            runnerStatusMessage = runnerStatusMessage,
            runnerJdkVersion = runnerJdk,
            runnerGradleVersion = runnerGradle,
            runnerAndroidSdk = runnerSdk,
            runnerNdkVersion = runnerNdk,
            runnerBuildTools = runnerBuildTools,
            runnerCMakeVersion = runnerCMake,
            runnerNinjaVersion = runnerNinja,
            runnerFreeSpaceBytes = runnerFree,
            tools = localProbes
        )
    }

    private fun executeOnRemoteRunner(
        sessionId: String,
        command: String,
        currentDir: String,
        sessionEnv: Map<String, String>,
        settings: EnvironmentSettings,
        runnerToken: String,
        secretsToMask: List<String>,
        emit: (CommandExecutionUpdate) -> Unit
    ) {
        val base = settings.runnerBaseUrl.trimEnd('/')
        val normalizeAndroidDataAlias: (String) -> String = { path ->
            val match = Regex("^/data/data/([^/]+)(.*)$").matchEntire(path)
            if (match == null) path else "/data/user/0/${match.groupValues[1]}${match.groupValues[2]}"
        }
        val payload = JSONObject().apply {
            put("sessionId", sessionId)
            put("command", command)
            val localRoot = normalizeAndroidDataAlias(
                runCatching { workspaceRoot.canonicalPath }.getOrDefault(workspaceRoot.absolutePath)
            ).trimEnd('/') + "/"
            val remoteCwd = if (!File(currentDir).isAbsolute) {
                currentDir
            } else {
                val canonicalCurrent = normalizeAndroidDataAlias(
                    runCatching { File(currentDir).canonicalPath }.getOrDefault(currentDir)
                )
                when {
                    canonicalCurrent == localRoot.trimEnd('/') -> ""
                    canonicalCurrent.startsWith(localRoot) -> canonicalCurrent.removePrefix(localRoot).trimStart('/')
                    else -> ""
                }
            }
            put("cwd", remoteCwd)
            put("timeoutSeconds", settings.commandTimeoutSeconds)
            val envObj = JSONObject()
            if (settings.javaHome.isNotBlank()) envObj.put("JAVA_HOME", settings.javaHome)
            if (settings.androidHome.isNotBlank()) envObj.put("ANDROID_HOME", settings.androidHome)
            if (settings.androidSdkRoot.isNotBlank()) envObj.put("ANDROID_SDK_ROOT", settings.androidSdkRoot)
            if (settings.androidNdkHome.isNotBlank()) envObj.put("ANDROID_NDK_HOME", settings.androidNdkHome)
            sessionEnv.forEach { (k, v) -> envObj.put(k, v) }
            put("env", envObj)
        }

        val reqBuilder = Request.Builder()
            .url("$base/api/v1/exec")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (runnerToken.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $runnerToken")
        }

        try {
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    emit(
                        CommandExecutionUpdate(
                            line = TerminalLine(
                                text = "Runner remoto retornou HTTP ${resp.code}: ${resp.message}",
                                stream = TerminalStream.STDERR
                            ),
                            finishedExitCode = 1
                        )
                    )
                    return
                }
                val body = resp.body ?: run {
                    emit(CommandExecutionUpdate(finishedExitCode = 1))
                    return
                }
                var lastExit = 0
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val raw = line!!.trim()
                        if (raw.isEmpty()) continue
                        runCatching {
                            val obj = JSONObject(raw)
                            when (obj.optString("type")) {
                                "stdout" -> emit(
                                    CommandExecutionUpdate(
                                        line = TerminalLine(
                                            text = redactSecrets(obj.optString("data"), secretsToMask),
                                            stream = TerminalStream.STDOUT
                                        )
                                    )
                                )
                                "stderr" -> emit(
                                    CommandExecutionUpdate(
                                        line = TerminalLine(
                                            text = redactSecrets(obj.optString("data"), secretsToMask),
                                            stream = TerminalStream.STDERR
                                        )
                                    )
                                )
                                "cwd" -> emit(CommandExecutionUpdate(newWorkingDir = obj.optString("data")))
                                "exit" -> lastExit = obj.optInt("code", 0)
                            }
                        }.onFailure {
                            emit(
                                CommandExecutionUpdate(
                                    line = TerminalLine(
                                        text = redactSecrets(raw, secretsToMask),
                                        stream = TerminalStream.STDOUT
                                    )
                                )
                            )
                        }
                    }
                }
                emit(CommandExecutionUpdate(finishedExitCode = lastExit))
            }
        } catch (e: Exception) {
            emit(
                CommandExecutionUpdate(
                    line = TerminalLine(
                        text = "Erro de conexão com Runner Linux Remoto: ${e.message}",
                        stream = TerminalStream.STDERR
                    ),
                    finishedExitCode = 1
                )
            )
        }
    }

    suspend fun syncWorkspaceToRunner(
        projectDirectory: File,
        workspaceId: String,
        settings: EnvironmentSettings,
        runnerToken: String
    ): String? = withContext(Dispatchers.IO) {
        if (settings.runnerBaseUrl.isBlank()) return@withContext "URL do Runner Linux não configurada."
        if (!projectDirectory.isDirectory) return@withContext "A pasta do projeto não existe: ${projectDirectory.absolutePath}"
        val safeId = workspaceId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(100)
        val archive = File(context.cacheDir, "nimatiq-$safeId-${System.currentTimeMillis()}.zip")
        val projectRootPath = runCatching { projectDirectory.canonicalPath.trimEnd(File.separatorChar) }.getOrElse { projectDirectory.absolutePath.trimEnd(File.separatorChar) }
        try {
            ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                fun addDirectory(directory: File, relative: String) {
                    directory.listFiles()?.sortedBy { it.name }?.forEach { child ->
                        val childPath = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                        if (childPath != projectRootPath && !childPath.startsWith(projectRootPath + File.separator)) return@forEach
                        val name = child.name
                        if (name in setOf(".git", ".gradle", "build") || name == "local.properties" ||
                            name.endsWith(".jks", true) || (name.endsWith(".keystore", true) && name != "debug.keystore") || name.endsWith(".p12", true)) return@forEach
                        val entryName = if (relative.isEmpty()) name else "$relative/$name"
                        if (child.isDirectory) addDirectory(child, entryName)
                        else if (child.isFile) {
                            zip.putNextEntry(ZipEntry(entryName))
                            child.inputStream().buffered().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
                addDirectory(projectDirectory, "")
            }
            if (archive.length() > 240L * 1024L * 1024L) return@withContext "O projeto excede 240 MB e não pode ser enviado ao Runner."
            val request = Request.Builder()
                .url("${settings.runnerBaseUrl.trimEnd('/')}/api/v1/workspaces/$safeId")
                .put(archive.asRequestBody("application/zip".toMediaType()))
                .apply { if (runnerToken.isNotBlank()) header("Authorization", "Bearer $runnerToken") }
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) null
                else "Runner rejeitou a cópia do projeto (HTTP ${response.code}): ${response.body?.string().orEmpty().take(500)}"
            }
        } catch (error: Exception) {
            "Falha ao enviar o projeto ao Runner: ${error.message ?: "erro desconhecido"}"
        } finally {
            archive.delete()
        }
    }

    suspend fun downloadRunnerArtifact(
        workspaceId: String,
        kind: String,
        destination: File,
        settings: EnvironmentSettings,
        runnerToken: String
    ): String? = withContext(Dispatchers.IO) {
        if (settings.runnerBaseUrl.isBlank()) return@withContext "URL do Runner Linux não configurada."
        val safeId = workspaceId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(100)
        val safeKind = if (kind == "aab") "aab" else "apk"
        val request = Request.Builder()
            .url("${settings.runnerBaseUrl.trimEnd('/')}/api/v1/workspaces/$safeId/artifact?kind=$safeKind")
            .get()
            .apply { if (runnerToken.isNotBlank()) header("Authorization", "Bearer $runnerToken") }
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext "Runner não conseguiu devolver o artefato (HTTP ${response.code}): ${response.body?.string().orEmpty().take(500)}"
                val body = response.body ?: return@withContext "Runner devolveu uma resposta vazia."
                destination.parentFile?.mkdirs()
                body.byteStream().use { input -> FileOutputStream(destination).use { output -> input.copyTo(output) } }
                if (!destination.isFile || destination.length() == 0L) return@withContext "O artefato retornado está vazio."
                null
            }
        } catch (error: Exception) {
            "Falha ao baixar o artefato do Runner: ${error.message ?: "erro desconhecido"}"
        }
    }

    private fun runQuickShell(cmd: String): String? {
        return runCatching {
            val p = ProcessBuilder(resolveShellBinary(), "-c", cmd).start()
            val out = BufferedReader(InputStreamReader(p.inputStream)).readText().trim()
            p.waitFor(3, TimeUnit.SECONDS)
            out.ifBlank { null }
        }.getOrNull()
    }

    private fun resolveShellBinary(): String =
        if (File("/system/bin/sh").exists()) "/system/bin/sh" else "sh"

    private fun resolveSafeDir(dirPath: String, sandboxEnabled: Boolean): File {
        val candidate = File(dirPath)
        val canonical = runCatching { candidate.canonicalFile }.getOrNull() ?: return workspaceRoot
        return if (!sandboxEnabled || isInsideSandbox(canonical)) canonical else workspaceRoot
    }

    private fun isInsideSandbox(file: File): Boolean {
        val rootPath = workspaceRoot.canonicalPath
        val targetPath = file.canonicalPath
        return targetPath == rootPath || targetPath.startsWith("$rootPath${File.separator}")
    }

    private fun containsBlockedEscapePattern(command: String): Boolean {
        val lower = command.lowercase()
        if (lower.contains("rm -rf /") || lower.contains("rm -fr /") || lower.contains(":(){ :|:& };:")) {
            return true
        }
        return false
    }

    private fun redactSecrets(input: String, secrets: List<String>): String {
        var result = input
        secrets.forEach { secret ->
            if (secret.isNotBlank() && result.contains(secret)) {
                result = result.replace(secret, "••••••••")
            }
        }
        return result
    }

    companion object {
        private val COMMON_LINUX_AND_DEV_COMMANDS = listOf(
            "pwd", "ls", "ls -la", "cd", "mkdir", "rmdir", "touch", "cp", "mv", "rm",
            "find", "tree", "stat", "file", "cat", "head", "tail", "grep", "sed", "awk",
            "sort", "uniq", "diff", "chmod", "ln", "uname -a", "whoami", "id", "hostname",
            "date", "uptime", "df -h", "du -sh", "free -h", "ps", "kill", "env", "printenv",
            "export", "history", "which", "command -v", "xargs", "curl", "wget", "ping",
            "ip addr", "ss", "netstat", "tar", "gzip", "gunzip", "zip", "unzip",
            "git status", "git log -n 5", "git branch", "java -version", "./gradlew assembleDebug",
            "./gradlew assembleRelease", "./gradlew bundleRelease", "./gradlew tasks",
            "./gradlew clean", "sdkmanager --list", "adb devices", "clear"
        )

        val ALL_TOOLS: List<Pair<String, String>> = listOf(
            // Navigation & files
            "pwd" to "Arquivos", "ls" to "Arquivos", "mkdir" to "Arquivos", "rmdir" to "Arquivos",
            "touch" to "Arquivos", "cp" to "Arquivos", "mv" to "Arquivos", "rm" to "Arquivos",
            "find" to "Arquivos", "tree" to "Arquivos", "stat" to "Arquivos", "file" to "Arquivos",
            "cat" to "Arquivos", "head" to "Arquivos", "tail" to "Arquivos", "grep" to "Arquivos",
            "sed" to "Arquivos", "awk" to "Arquivos", "sort" to "Arquivos", "uniq" to "Arquivos",
            "diff" to "Arquivos", "chmod" to "Arquivos", "ln" to "Arquivos",
            // System & processes
            "uname" to "Sistema", "whoami" to "Sistema", "id" to "Sistema", "hostname" to "Sistema",
            "date" to "Sistema", "uptime" to "Sistema", "df" to "Sistema", "du" to "Sistema",
            "free" to "Sistema", "ps" to "Sistema", "kill" to "Sistema", "env" to "Sistema",
            "printenv" to "Sistema", "which" to "Sistema", "xargs" to "Sistema",
            // Network & compression
            "curl" to "Rede", "wget" to "Rede", "ping" to "Rede", "ip" to "Rede",
            "zip" to "Compactação", "unzip" to "Compactação", "tar" to "Compactação",
            "gzip" to "Compactação", "gunzip" to "Compactação",
            // Development & Android SDK
            "sh" to "Desenvolvimento", "bash" to "Desenvolvimento",
            "git" to "Desenvolvimento", "gh" to "Desenvolvimento",
            "java" to "Android/JDK", "javac" to "Android/JDK", "gradle" to "Android/JDK",
            "sdkmanager" to "Android/JDK", "apksigner" to "Android/JDK", "keytool" to "Android/JDK",
            "adb" to "Android/JDK", "cmake" to "Android/JDK", "ninja" to "Android/JDK",
            "python3" to "Runtime", "node" to "Runtime", "npm" to "Runtime"
        )
    }
}
