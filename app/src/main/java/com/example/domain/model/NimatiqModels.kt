package com.example.domain.model

import java.util.UUID

enum class ProjectType(val label: String) {
    KOTLIN_ANDROID("Android Nativo Kotlin"),
    JAVA_ANDROID("Android Nativo Java"),
    GRADLE_HYBRID("Android Híbrido Gradle"),
    REACT_NATIVE("React Native (Android)"),
    FLUTTER("Flutter (Android)")
}

enum class TerminalStream {
    STDIN,
    STDOUT,
    STDERR,
    SYSTEM,
    SUCCESS,
    WARNING
}

data class TerminalLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val stream: TerminalStream,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TerminalSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val currentDir: String,
    val envVars: Map<String, String> = emptyMap(),
    val lines: List<TerminalLine> = emptyList(),
    val commandHistory: List<String> = emptyList(),
    val isRunning: Boolean = false,
    val activeCommand: String = "",
    val lastExitCode: Int? = null
)

data class ToolProbeResult(
    val name: String,
    val category: String,
    val availableLocally: Boolean,
    val localPath: String = "",
    val availableOnRunner: Boolean = false,
    val runnerVersion: String = ""
)

data class EnvironmentSnapshot(
    val osName: String = "",
    val osArch: String = "",
    val kernelVersion: String = "",
    val deviceFreeSpaceBytes: Long = 0L,
    val deviceTotalSpaceBytes: Long = 0L,
    val runnerConnected: Boolean = false,
    val runnerStatusMessage: String = "Runner remoto não configurado",
    val runnerJdkVersion: String = "",
    val runnerGradleVersion: String = "",
    val runnerAndroidSdk: String = "",
    val runnerNdkVersion: String = "",
    val runnerBuildTools: String = "",
    val runnerCMakeVersion: String = "",
    val runnerNinjaVersion: String = "",
    val runnerFreeSpaceBytes: Long = 0L,
    val tools: List<ToolProbeResult> = emptyList(),
    val lastCheckedAt: Long = System.currentTimeMillis()
)

data class CompatibilityIssue(
    val severity: IssueSeverity,
    val title: String,
    val description: String,
    val suggestedAction: String = "",
    val autoFixFile: String = "",
    val autoFixDescription: String = ""
)

enum class IssueSeverity {
    ERROR,
    WARNING,
    INFO
}

data class ProjectAnalysis(
    val projectId: String,
    val projectName: String,
    val projectType: ProjectType,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val gradleVersion: String,
    val agpVersion: String,
    val kotlinVersion: String,
    val compileSdk: String,
    val minSdk: String,
    val targetSdk: String,
    val buildToolsVersion: String,
    val ndkVersion: String,
    val javaCompatibility: String,
    val buildTypes: List<String>,
    val productFlavors: List<String>,
    val hasGradleWrapper: Boolean,
    val hasSigningConfig: Boolean,
    val detectedModules: List<String>,
    val compatibilityIssues: List<CompatibilityIssue>
)

data class WorkspaceFileEntry(
    val name: String,
    val absolutePath: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long
)

data class KeystoreInspectionResult(
    val storeType: String,
    val aliases: List<String>,
    val primaryAlias: String,
    val subjectDn: String,
    val issuerDn: String,
    val validFrom: String,
    val validUntil: String,
    val sha1: String,
    val sha256: String,
    val md5: String,
    val serialHex: String
)

data class ApkInspectionResult(
    val fileName: String,
    val fileSizeBytes: Long,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val isSigned: Boolean,
    val signingSchemeSummary: String,
    val certSubjectDn: String,
    val certSha256: String,
    val certSha1: String
)
