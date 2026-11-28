package com.example.di

import android.content.Context
import com.example.data.local.NimatiqDatabase
import com.example.data.local.NimatiqUiStateRepository
import com.example.data.local.SecurePreferencesManager
import com.example.engine.GitHubApiClient
import com.example.engine.KeystoreCryptoEngine
import com.example.engine.ProjectWorkspaceManager
import com.example.engine.ShellExecutionEngine
import com.example.engine.TermuxProjectWorkspace

class NimatiqAppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: NimatiqDatabase by lazy { NimatiqDatabase.getInstance(appContext) }
    val uiStateRepository: NimatiqUiStateRepository by lazy { NimatiqUiStateRepository(appContext) }
    val securePrefs: SecurePreferencesManager by lazy { SecurePreferencesManager(appContext) }
    val shellEngine: ShellExecutionEngine by lazy { ShellExecutionEngine(appContext) }
    val workspaceManager: ProjectWorkspaceManager by lazy { ProjectWorkspaceManager(appContext) }
    val termuxProjectWorkspace: TermuxProjectWorkspace by lazy { TermuxProjectWorkspace(appContext) }
    val keystoreEngine: KeystoreCryptoEngine by lazy { KeystoreCryptoEngine(appContext) }
    val gitHubClient: GitHubApiClient by lazy { GitHubApiClient() }
}
