package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.di.NimatiqAppContainer
import com.example.ui.NimatiqAppShell
import com.example.ui.theme.NimatiqBuildTheme
import com.example.ui.viewmodel.KeystoreAndGitHubViewModel
import com.example.ui.viewmodel.ProjectsAndBuildViewModel
import com.example.ui.viewmodel.TerminalAndEnvViewModel

class MainActivity : ComponentActivity() {

    private val appContainer: NimatiqAppContainer by lazy {
        NimatiqAppContainer(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        setContent {
            val terminalVm: TerminalAndEnvViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        checkNotNull(this[APPLICATION_KEY])
                        TerminalAndEnvViewModel(
                            shellEngine = appContainer.shellEngine,
                            securePrefs = appContainer.securePrefs
                        )
                    }
                }
            )
            val projectsVm: ProjectsAndBuildViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        ProjectsAndBuildViewModel(
                            projectDao = appContainer.database.projectDao(),
                            buildRecordDao = appContainer.database.buildRecordDao(),
                            appBaseDao = appContainer.database.appBaseDao(),
                            apkReferenceDao = appContainer.database.apkReferenceDao(),
                            keystoreProfileDao = appContainer.database.keystoreProfileDao(),
                            workspaceManager = appContainer.workspaceManager,
                            termuxWorkspace = appContainer.termuxProjectWorkspace,
                            shellEngine = appContainer.shellEngine,
                            keystoreEngine = appContainer.keystoreEngine,
                            securePrefs = appContainer.securePrefs,
                            uiStateRepository = appContainer.uiStateRepository
                        )
                    }
                }
            )
            val keystoreGithubVm: KeystoreAndGitHubViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        KeystoreAndGitHubViewModel(
                            keystoreDao = appContainer.database.keystoreProfileDao(),
                            projectDao = appContainer.database.projectDao(),
                            appBaseDao = appContainer.database.appBaseDao(),
                            buildRecordDao = appContainer.database.buildRecordDao(),
                            keystoreEngine = appContainer.keystoreEngine,
                            securePrefs = appContainer.securePrefs,
                            gitHubClient = appContainer.gitHubClient,
                            workspaceManager = appContainer.workspaceManager
                        )
                    }
                }
            )

            val settings by terminalVm.settings.collectAsStateWithLifecycle()

            NimatiqBuildTheme(darkTheme = settings.darkMode) {
                NimatiqAppShell(
                    terminalVm = terminalVm,
                    projectsVm = projectsVm,
                    keystoreGithubVm = keystoreGithubVm,
                    uiStateRepository = appContainer.uiStateRepository
                )
            }
        }
    }
}
