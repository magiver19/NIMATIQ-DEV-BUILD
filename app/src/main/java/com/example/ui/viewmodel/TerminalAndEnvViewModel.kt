package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.EnvironmentSettings
import com.example.data.local.ExecutionMode
import com.example.data.local.SecurePreferencesManager
import com.example.domain.model.TerminalLine
import com.example.domain.model.TerminalSession
import com.example.domain.model.TerminalStream
import com.example.engine.ShellExecutionEngine
import com.example.ui.state.TerminalUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class TerminalAndEnvViewModel(
    private val shellEngine: ShellExecutionEngine,
    private val securePrefs: SecurePreferencesManager
) : ViewModel() {

    val settings: StateFlow<EnvironmentSettings> = securePrefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EnvironmentSettings())

    private val _uiState = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    init {
        createNewSession(title = "bash-1", initialDir = shellEngine.workspaceRoot.absolutePath)
        refreshEnvironment()
    }

    fun createNewSession(title: String? = null, initialDir: String? = null) {
        val count = _uiState.value.sessions.size + 1
        val dir = initialDir ?: shellEngine.workspaceRoot.absolutePath
        val session = TerminalSession(
            id = UUID.randomUUID().toString(),
            title = title ?: "sh-$count",
            currentDir = dir,
            lines = listOf(
                TerminalLine(
                    text = "Nimatiq Build Terminal — Sessão Linux pronta em $dir",
                    stream = TerminalStream.SYSTEM
                ),
                TerminalLine(
                    text = "Digite 'help' ou qualquer comando Linux (ex: pwd, ls -la, uname -a, env).",
                    stream = TerminalStream.SYSTEM
                )
            )
        )
        _uiState.update {
            it.copy(
                sessions = it.sessions + session,
                activeSessionId = session.id
            )
        }
    }

    fun selectSession(sessionId: String) {
        _uiState.update { it.copy(activeSessionId = sessionId, autocompleteSuggestions = emptyList()) }
    }

    fun closeSession(sessionId: String) {
        activeJobs.remove(sessionId)?.cancel()
        shellEngine.interruptSession(sessionId)
        _uiState.update { state ->
            val remaining = state.sessions.filterNot { it.id == sessionId }
            if (remaining.isEmpty()) {
                val fallback = TerminalSession(
                    id = UUID.randomUUID().toString(),
                    title = "sh-1",
                    currentDir = shellEngine.workspaceRoot.absolutePath,
                    lines = listOf(TerminalLine(text = "Nova sessão reiniciada.", stream = TerminalStream.SYSTEM))
                )
                state.copy(sessions = listOf(fallback), activeSessionId = fallback.id)
            } else {
                val nextActive = if (state.activeSessionId == sessionId) remaining.last().id else state.activeSessionId
                state.copy(sessions = remaining, activeSessionId = nextActive)
            }
        }
    }

    fun updateWorkingDirectoryForActiveSession(dirPath: String) {
        val id = _uiState.value.activeSessionId
        updateSession(id) {
            it.copy(
                currentDir = dirPath,
                lines = it.lines + TerminalLine(
                    text = "Diretório de trabalho alterado para: $dirPath",
                    stream = TerminalStream.SYSTEM
                )
            )
        }
    }

    fun updateAutocomplete(inputText: String) {
        val active = _uiState.value.sessions.find { it.id == _uiState.value.activeSessionId } ?: return
        val suggestions = if (inputText.isBlank()) emptyList()
        else shellEngine.getAutocompleteSuggestions(inputText, active.currentDir)
        _uiState.update { it.copy(autocompleteSuggestions = suggestions) }
    }

    fun executeCommand(rawCommand: String, sessionIdOverride: String? = null) {
        val sessionId = sessionIdOverride ?: _uiState.value.activeSessionId
        val session = _uiState.value.sessions.find { it.id == sessionId } ?: return
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return

        if (settings.value.executionMode == ExecutionMode.LOCAL_ANDROID_SHELL && isGradleBuildCommand(cmd)) {
            appendLine(
                sessionId,
                TerminalLine(
                    text = "Build Gradle bloqueado no Shell Android. Use o painel Debian/AVF, Termux ou GitHub Actions para compilar APK/AAB.",
                    stream = TerminalStream.WARNING
                )
            )
            return
        }

        _uiState.update { it.copy(autocompleteSuggestions = emptyList()) }

        // Built-in local `help` & `history` helpers
        if (cmd == "help") {
            appendLine(sessionId, TerminalLine(text = "$ $cmd", stream = TerminalStream.STDIN))
            appendLine(
                sessionId,
                TerminalLine(
                    text = "Os comandos são executados no ambiente selecionado (Shell Android, Termux ou Debian/AVF Runner). O Shell Android é restrito a diagnósticos e bloqueia builds Gradle; use Termux, Debian/AVF ou GitHub Actions para compilar.",
                    stream = TerminalStream.SYSTEM
                )
            )
            recordHistory(sessionId, cmd, 0)
            return
        }
        if (cmd == "history") {
            appendLine(sessionId, TerminalLine(text = "$ $cmd", stream = TerminalStream.STDIN))
            session.commandHistory.forEachIndexed { idx, h ->
                appendLine(sessionId, TerminalLine(text = "${idx + 1}  $h", stream = TerminalStream.STDOUT))
            }
            recordHistory(sessionId, cmd, 0)
            return
        }

        activeJobs[sessionId]?.cancel()
        updateSession(sessionId) { s ->
            s.copy(
                isRunning = true,
                activeCommand = cmd,
                commandHistory = (s.commandHistory + cmd).takeLast(200),
                lines = s.lines + TerminalLine(text = "${s.currentDir.substringAfterLast('/')}$ $cmd", stream = TerminalStream.STDIN)
            )
        }

        val job = viewModelScope.launch {
            val currentSettings = securePrefs.settingsFlow.first()
            val runnerToken = securePrefs.getRunnerToken()
            val githubToken = securePrefs.getGithubToken()

            shellEngine.executeCommandStream(
                sessionId = sessionId,
                rawCommand = cmd,
                currentDir = session.currentDir,
                sessionEnv = session.envVars,
                settings = currentSettings,
                runnerToken = runnerToken,
                githubToken = githubToken
            ).collect { update ->
                updateSession(sessionId) { current ->
                    var nextLines = if (update.clearBuffer) emptyList() else current.lines
                    if (update.line != null) {
                        nextLines = (nextLines + update.line).takeLast(1500)
                    }
                    current.copy(
                        currentDir = update.newWorkingDir ?: current.currentDir,
                        envVars = update.updatedEnv ?: current.envVars,
                        lines = nextLines,
                        isRunning = update.finishedExitCode == null,
                        activeCommand = if (update.finishedExitCode == null) current.activeCommand else "",
                        lastExitCode = update.finishedExitCode ?: current.lastExitCode
                    )
                }
                if (update.finishedExitCode != null && update.finishedExitCode != 0) {
                    appendLine(
                        sessionId,
                        TerminalLine(
                            text = "[exit code ${update.finishedExitCode}]",
                            stream = TerminalStream.WARNING
                        )
                    )
                }
            }
        }
        activeJobs[sessionId] = job
    }

    fun interruptActiveProcess(sessionIdOverride: String? = null) {
        val sessionId = sessionIdOverride ?: _uiState.value.activeSessionId
        val interrupted = shellEngine.interruptSession(sessionId)
        activeJobs.remove(sessionId)?.cancel()
        updateSession(sessionId) {
            it.copy(
                isRunning = false,
                activeCommand = "",
                lastExitCode = 130,
                lines = it.lines + TerminalLine(
                    text = if (interrupted) "^C Processo interrompido pelo usuário (SIGINT/SIGKILL)" else "^C Nenhum processo ativo",
                    stream = TerminalStream.WARNING
                )
            )
        }
    }

    fun refreshEnvironment() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingEnv = true) }
            val currentSettings = securePrefs.settingsFlow.first()
            val runnerToken = securePrefs.getRunnerToken()
            val snapshot = shellEngine.probeEnvironment(currentSettings, runnerToken)
            _uiState.update {
                it.copy(
                    environmentSnapshot = snapshot,
                    isProbingEnv = false
                )
            }
        }
    }

    fun updateSettings(transform: (EnvironmentSettings) -> EnvironmentSettings) {
        viewModelScope.launch {
            securePrefs.updateSettings(transform)
            refreshEnvironment()
        }
    }

    fun setExecutionMode(mode: ExecutionMode) {
        updateSettings { it.copy(executionMode = mode) }
    }

    fun saveRunnerToken(token: String) {
        viewModelScope.launch {
            securePrefs.saveRunnerToken(token)
            refreshEnvironment()
        }
    }

    fun saveTermuxSharedFolder(uri: Uri, linuxPath: String) {
        updateSettings {
            it.copy(
                termuxSharedTreeUri = uri.toString(),
                termuxSharedRootPath = linuxPath,
                executionMode = ExecutionMode.TERMUX
            )
        }
    }

    private fun recordHistory(sessionId: String, cmd: String, exitCode: Int) {
        updateSession(sessionId) {
            it.copy(
                commandHistory = (it.commandHistory + cmd).takeLast(200),
                lastExitCode = exitCode
            )
        }
    }

    private fun appendLine(sessionId: String, line: TerminalLine) {
        updateSession(sessionId) {
            it.copy(lines = (it.lines + line).takeLast(1500))
        }
    }

    private fun isGradleBuildCommand(command: String): Boolean {
        val invokesGradle = Regex("""(?:^|[\s;&|])(?:\./)?gradlew(?:\.bat)?(?=\s|$)|(?:^|[\s;&|])gradle(?=\s|$)""", RegexOption.IGNORE_CASE)
        if (!invokesGradle.containsMatchIn(command)) return false
        return Regex("""\b(assemble\w*|bundle\w*|build|install\w*|connected\w*|test\w*|check|publish\w*)\b""", RegexOption.IGNORE_CASE)
            .containsMatchIn(command)
    }

    private fun updateSession(sessionId: String, transform: (TerminalSession) -> TerminalSession) {
        _uiState.update { state ->
            state.copy(
                sessions = state.sessions.map { if (it.id == sessionId) transform(it) else it }
            )
        }
    }
}
