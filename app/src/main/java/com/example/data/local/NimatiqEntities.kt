package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val path: String,
    val projectType: String, // KOTLIN_ANDROID, JAVA_ANDROID, GRADLE_HYBRID, REACT_NATIVE, FLUTTER
    val packageName: String,
    val gradleVersion: String,
    val agpVersion: String,
    val kotlinVersion: String,
    val compileSdk: String,
    val buildToolsVersion: String,
    val ndkVersion: String,
    val githubRepoFullName: String = "",
    val githubBranch: String = "main",
    val boundKeystoreId: String = "",
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_bases", indices = [Index(value = ["projectId"]), Index(value = ["currentReferenceId"])])
data class AppBaseEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(defaultValue = "''") val projectId: String = "",
    @ColumnInfo(defaultValue = "''") val category: String = "",
    @ColumnInfo(defaultValue = "''") val expectedApplicationId: String = "",
    @ColumnInfo(defaultValue = "''") val boundKeystoreId: String = "",
    @ColumnInfo(defaultValue = "''") val currentReferenceId: String = "",
    @ColumnInfo(defaultValue = "0") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "apk_references", indices = [Index(value = ["baseId"]), Index(value = ["artifactSha256"])])
data class ApkReferenceEntity(
    @PrimaryKey val id: String,
    val baseId: String,
    val sourceType: String, // BUILD_RECORD or IMPORTED_APK
    @ColumnInfo(defaultValue = "''") val artifactPath: String = "",
    @ColumnInfo(defaultValue = "''") val artifactSha256: String = "",
    @ColumnInfo(defaultValue = "''") val applicationId: String = "",
    @ColumnInfo(defaultValue = "''") val versionName: String = "",
    @ColumnInfo(defaultValue = "0") val versionCode: Long = 0L,
    @ColumnInfo(defaultValue = "''") val certificateSha256: String = "",
    @ColumnInfo(defaultValue = "'UNKNOWN'") val signatureStatus: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "0") val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "build_records")
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val variant: String,
    val buildType: String,
    val flavor: String,
    val command: String,
    val executionTarget: String, // LOCAL_SHELL, REMOTE_RUNNER, GITHUB_ACTIONS
    val status: String, // RUNNING, SUCCESS, FAILED, CANCELLED
    val exitCode: Int,
    val durationMs: Long,
    val artifactPath: String,
    val artifactSizeBytes: Long,
    val appVersion: String,
    val applicationId: String,
    val signingAlias: String,
    val signingFingerprint: String,
    val logSummary: String,
    val timestamp: Long = System.currentTimeMillis(),
    val logFull: String = "",
    @ColumnInfo(defaultValue = "''") val appBaseId: String = "",
    @ColumnInfo(defaultValue = "''") val observedApplicationId: String = "",
    @ColumnInfo(defaultValue = "''") val observedVersionName: String = "",
    @ColumnInfo(defaultValue = "NULL") val observedVersionCode: Long? = null,
    @ColumnInfo(defaultValue = "''") val observedSigningSha256: String = "",
    @ColumnInfo(defaultValue = "'UNKNOWN'") val observedSignatureStatus: String = "UNKNOWN",
    @ColumnInfo(defaultValue = "''") val artifactSha256: String = "",
    @ColumnInfo(defaultValue = "'NOT_VERIFIED'") val verificationStatus: String = "NOT_VERIFIED",
    @ColumnInfo(defaultValue = "''") val verificationMessage: String = ""
)

@Entity(tableName = "keystore_profiles")
data class KeystoreProfileEntity(
    @PrimaryKey val id: String,
    val aliasLabel: String,
    val keystorePath: String,
    val keyAlias: String,
    val storeType: String, // PKCS12, BKS, JKS
    val subjectDn: String,
    val sha1Fingerprint: String,
    val sha256Fingerprint: String,
    val md5Fingerprint: String,
    val validUntil: String,
    val boundProjectId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "''") val category: String = "",
    @ColumnInfo(defaultValue = "'UNSPECIFIED'") val usageType: String = "UNSPECIFIED",
    @ColumnInfo(defaultValue = "''") val boundAppBaseId: String = ""
)

@Entity(tableName = "diagnostic_history")
data class DiagnosticHistoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val buildRecordId: String,
    val errorSnippet: String,
    val diagnosis: String,
    val suggestedFix: String,
    val commandToRun: String,
    val executionOutput: String,
    val executionExitCode: Int?,
    val isVerifiedFix: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)
