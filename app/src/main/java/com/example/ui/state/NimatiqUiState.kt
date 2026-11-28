package com.example.ui.state

import com.example.data.local.BuildRecordEntity
import com.example.data.local.ProjectEntity
import com.example.domain.model.ApkInspectionResult
import com.example.domain.model.EnvironmentSnapshot
import com.example.domain.model.KeystoreInspectionResult
import com.example.domain.model.ProjectAnalysis
import com.example.domain.model.TerminalSession
import com.example.domain.model.WorkspaceFileEntry
import com.example.engine.GitHubArtifactDto
import com.example.engine.GitHubBranchDto
import com.example.engine.GitHubCommitItemDto
import com.example.engine.GitHubRepoDto
import com.example.engine.GitHubUserDto
import com.example.engine.GitHubWorkflowDto
import com.example.engine.GitHubWorkflowRunDto

object NimatiqRoutes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_TERMINAL = "terminal"
    const val ROUTE_ASSISTED_BUILD = "assisted_build"
    const val ROUTE_ANDROID_SHELL = "android_shell"
    const val ROUTE_TERMUX = "termux"
    const val ROUTE_LINUX_RUNNER = "linux_runner"
    const val ROUTE_LINUX_RUNNER_SETUP = "linux_runner_setup"
    const val ROUTE_PROJECTS = "projects"
    const val ROUTE_REFERENCES = "references"
    // Legacy IDs remain for saved-state migration and existing in-app callers.
    const val ROUTE_APP_BASES = "app_bases"
    const val ROUTE_APP_BASE_APKS = "app_base_apks"
    const val ROUTE_APP_BASE_REPORT = "app_base_report"
    const val ROUTE_SDK_MANAGER = "sdk_manager"
    const val ROUTE_GRADLE_MANAGER = "gradle_manager"
    const val ROUTE_KEYSTORE_MANAGER = "keystore_manager"
    const val ROUTE_GITHUB = "github"
    const val ROUTE_BUILD_HISTORY = "build_history"
    const val ROUTE_FILES = "files"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_BUILD_TUTORIAL = "build_tutorial"
}

data class TerminalUiState(
    val sessions: List<TerminalSession> = emptyList(),
    val activeSessionId: String = "",
    val autocompleteSuggestions: List<String> = emptyList(),
    val environmentSnapshot: EnvironmentSnapshot = EnvironmentSnapshot(),
    val isProbingEnv: Boolean = false
)

data class AssistedBuildState(
    val currentStep: Int = 1, // 1..12
    val selectedBuildType: String = "debug", // debug or release
    val selectedFlavor: String = "",
    val buildRunning: Boolean = false,
    val buildProgressPercent: Int = 0,
    val buildProgressLabel: String = "",
    val buildLogs: List<String> = emptyList(),
    val lastExitCode: Int? = null,
    val verifiedArtifactPath: String = "",
    val verifiedArtifactSize: Long = 0L,
    val lastBuildRecordId: String = "",
    val statusMessage: String = ""
)

data class FileEditorState(
    val currentDirectory: String = "",
    val entries: List<WorkspaceFileEntry> = emptyList(),
    val openedFilePath: String = "",
    val openedFileName: String = "",
    val editorContent: String = "",
    val isDirty: Boolean = false,
    val statusMessage: String = ""
)

data class ProjectsAndBuildUiState(
    val activeProject: ProjectEntity? = null,
    val activeAnalysis: ProjectAnalysis? = null,
    val isAnalyzing: Boolean = false,
    val appBaseProjectAnalysis: AppBaseProjectAnalysisState = AppBaseProjectAnalysisState(),
    val fileEditor: FileEditorState = FileEditorState(),
    val manualBuildRunning: Boolean = false,
    val manualBuildProgressPercent: Int = 0,
    val manualBuildProgressLabel: String = "",
    val manualBuildLogs: List<String> = emptyList(),
    val manualBuildExitCode: Int? = null,
    val manualBuildResultMessage: String = "",
    val assistedBuild: AssistedBuildState = AssistedBuildState(),
    val comparedBuilds: Pair<BuildRecordEntity, BuildRecordEntity>? = null,
    val bannerMessage: String = ""
)

data class AppBaseProjectAnalysisState(
    val baseId: String = "",
    val projectId: String = "",
    val analysis: ProjectAnalysis? = null,
    val isAnalyzing: Boolean = false,
    val errorMessage: String = ""
)

data class KeystoreAndGitHubUiState(
    val inspectedKeystore: KeystoreInspectionResult? = null,
    val inspectedApk: ApkInspectionResult? = null,
    val keystoreStatusMessage: String = "",
    val isKeystoreBusy: Boolean = false,
    val githubUser: GitHubUserDto? = null,
    val repos: List<GitHubRepoDto> = emptyList(),
    val selectedRepo: GitHubRepoDto? = null,
    val branches: List<GitHubBranchDto> = emptyList(),
    val selectedBranch: String = "main",
    val commits: List<GitHubCommitItemDto> = emptyList(),
    val workflows: List<GitHubWorkflowDto> = emptyList(),
    val workflowRuns: List<GitHubWorkflowRunDto> = emptyList(),
    val selectedRunArtifacts: List<GitHubArtifactDto> = emptyList(),
    val repoSecrets: List<String> = emptyList(),
    val secretKeystoreB64Name: String = "KEYSTORE_BASE64",
    val secretStorePassName: String = "STORE_PASSWORD",
    val secretKeyAliasName: String = "KEY_ALIAS",
    val secretKeyPassName: String = "KEY_PASSWORD",
    val isGithubBusy: Boolean = false,
    val githubProgressPercent: Int = 0,
    val githubProgressLabel: String = "",
    val githubStatusMessage: String = ""
)
