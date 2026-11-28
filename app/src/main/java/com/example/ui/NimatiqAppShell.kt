package com.example.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.NimatiqEditorDraft
import com.example.data.local.NimatiqSavedUiState
import com.example.data.local.NimatiqUiStateRepository
import com.example.R
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AssistedBuildScreen
import com.example.ui.screens.AppBaseApksScreen
import com.example.ui.screens.AppBaseReportScreen
import com.example.ui.screens.BuildHistoryScreen
import com.example.ui.screens.BuildLogDetailScreen
import com.example.ui.screens.BuildTutorialScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExecutionModePanelScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.GitHubScreen
import com.example.ui.screens.GradleManagerScreen
import com.example.ui.screens.KeystoreManagerScreen
import com.example.ui.screens.LinuxRunnerSetupScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ReferencesHubScreen
import com.example.ui.screens.SdkManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.components.NimatiqCollapsibleCard
import com.example.ui.components.NimatiqNavigationRow
import com.example.ui.components.StatusBadge
import com.example.ui.state.NimatiqRoutes
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.KeystoreAndGitHubViewModel
import com.example.ui.viewmodel.ProjectsAndBuildViewModel
import com.example.ui.viewmodel.TerminalAndEnvViewModel
import kotlinx.coroutines.launch
import java.io.File

data class NimatiqNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private data class NimatiqNavSection(val title: String, val items: List<NimatiqNavItem>)

private val NAVIGATION_SECTIONS = listOf(
    NimatiqNavSection("INÍCIO", listOf(
        NimatiqNavItem(NimatiqRoutes.ROUTE_DASHBOARD, "Início", Icons.Filled.Dashboard),
        NimatiqNavItem(NimatiqRoutes.ROUTE_PROJECTS, "Projetos", Icons.Filled.FolderOpen),
        NimatiqNavItem(NimatiqRoutes.ROUTE_BUILD_TUTORIAL, "Guia passo a passo", Icons.Outlined.Info)
    )),
    NimatiqNavSection("REFERÊNCIAS", listOf(
        NimatiqNavItem(NimatiqRoutes.ROUTE_REFERENCES, "Referências", Icons.Filled.Apps)
    )),
    NimatiqNavSection("AMBIENTES", listOf(
        NimatiqNavItem(NimatiqRoutes.ROUTE_LINUX_RUNNER, "Debian / AVF", Icons.Outlined.Architecture),
        NimatiqNavItem(NimatiqRoutes.ROUTE_TERMUX, "Termux", Icons.Filled.Terminal),
        NimatiqNavItem(NimatiqRoutes.ROUTE_ANDROID_SHELL, "Shell Android", Icons.Filled.Terminal),
        NimatiqNavItem(NimatiqRoutes.ROUTE_TERMINAL, "Terminal", Icons.Filled.Terminal)
    )),
    NimatiqNavSection("BUILD", listOf(
        NimatiqNavItem(NimatiqRoutes.ROUTE_ASSISTED_BUILD, "Build Assistido", Icons.Filled.AutoFixHigh),
        NimatiqNavItem(NimatiqRoutes.ROUTE_GRADLE_MANAGER, "Build manual", Icons.Filled.Build),
        NimatiqNavItem(NimatiqRoutes.ROUTE_SDK_MANAGER, "Android SDK", Icons.Outlined.Architecture),
        NimatiqNavItem(NimatiqRoutes.ROUTE_KEYSTORE_MANAGER, "Keystore", Icons.Filled.Key)
    )),
    NimatiqNavSection("GITHUB", listOf(
        NimatiqNavItem(NimatiqRoutes.ROUTE_GITHUB, "GitHub", Icons.Filled.Code)
    )),
    NimatiqNavSection("APP E LOGS", listOf(
        NimatiqNavItem(NimatiqRoutes.ROUTE_BUILD_HISTORY, "Histórico de Builds", Icons.Filled.History),
        NimatiqNavItem(NimatiqRoutes.ROUTE_SETTINGS, "Configurações", Icons.Filled.Settings)
    ))
)

private val ALL_MENU_ITEMS = NAVIGATION_SECTIONS.flatMap { it.items }
private val BOTTOM_QUICK_ITEMS = listOf(
    ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_DASHBOARD },
    ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_PROJECTS },
    ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_ASSISTED_BUILD }
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NimatiqAppShell(
    terminalVm: TerminalAndEnvViewModel,
    projectsVm: ProjectsAndBuildViewModel,
    keystoreGithubVm: KeystoreAndGitHubViewModel,
    uiStateRepository: NimatiqUiStateRepository
) {
    val navController = rememberNavController()
    var showProjectFiles by rememberSaveable { mutableStateOf(false) }
    var selectedReferenceProjectId by rememberSaveable { mutableStateOf("") }
    var appBaseReportOriginRoute by rememberSaveable { mutableStateOf(NimatiqRoutes.ROUTE_REFERENCES) }
    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
    var showUpdatedNavMenu by rememberSaveable { mutableStateOf(false) }
    var navMenuQuery by rememberSaveable { mutableStateOf("") }
    var navMenuCategory by rememberSaveable { mutableStateOf("Todas") }
    var restoredUiState by remember { mutableStateOf<NimatiqSavedUiState?>(null) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NimatiqRoutes.ROUTE_DASHBOARD
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val activity = context as? Activity

    val terminalState by terminalVm.uiState.collectAsStateWithLifecycle()
    val settings by terminalVm.settings.collectAsStateWithLifecycle()
    val storedHiddenRoutes = settings.hiddenNavigationRoutes.split(',').filter { it.isNotBlank() }.toSet()
    val hiddenRoutes = (storedHiddenRoutes - setOf(NimatiqRoutes.ROUTE_APP_BASES, NimatiqRoutes.ROUTE_APP_BASE_APKS)) +
        if (NimatiqRoutes.ROUTE_APP_BASES in storedHiddenRoutes && NimatiqRoutes.ROUTE_APP_BASE_APKS in storedHiddenRoutes) setOf(NimatiqRoutes.ROUTE_REFERENCES) else emptySet()
    val favoriteRouteOrder = settings.favoriteNavigationRoutes.split(',').filter { it.isNotBlank() }
        .map { route -> if (route == NimatiqRoutes.ROUTE_APP_BASES || route == NimatiqRoutes.ROUTE_APP_BASE_APKS) NimatiqRoutes.ROUTE_REFERENCES else route }
        .distinct()
    val favoriteRoutes = favoriteRouteOrder.toSet()
    val profileNavigationSections = if (settings.advancedInterface) NAVIGATION_SECTIONS else listOf(
        NimatiqNavSection("INÍCIO", listOf(
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_DASHBOARD },
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_PROJECTS },
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_BUILD_TUTORIAL }
        )),
        NimatiqNavSection("REFERÊNCIAS", listOf(ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_REFERENCES })),
        NimatiqNavSection("COMPILAR", listOf(
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_ASSISTED_BUILD },
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_BUILD_HISTORY }
        )),
        NimatiqNavSection("CONTA E AJUDA", listOf(
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_GITHUB },
            ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_SETTINGS }
        ))
    )
    val visibleNavigationSections = profileNavigationSections.mapNotNull { section ->
        val items = section.items.filterNot { it.route in hiddenRoutes }
        items.takeIf { it.isNotEmpty() }?.let { section.copy(items = it) }
    }
    val navItemsByRoute = ALL_MENU_ITEMS.associateBy { it.route }
    val drawerNavigationSections = listOf(
        NimatiqNavSection("INÍCIO", listOf(NimatiqRoutes.ROUTE_DASHBOARD, NimatiqRoutes.ROUTE_PROJECTS, NimatiqRoutes.ROUTE_BUILD_TUTORIAL).mapNotNull(navItemsByRoute::get)),
        NimatiqNavSection("REFERÊNCIAS", listOf(NimatiqRoutes.ROUTE_REFERENCES).mapNotNull(navItemsByRoute::get)),
        NimatiqNavSection("BUILD", listOf(NimatiqRoutes.ROUTE_ASSISTED_BUILD, NimatiqRoutes.ROUTE_GRADLE_MANAGER, NimatiqRoutes.ROUTE_SDK_MANAGER).mapNotNull(navItemsByRoute::get)),
        NimatiqNavSection("AMBIENTES", listOf(NimatiqRoutes.ROUTE_LINUX_RUNNER, NimatiqRoutes.ROUTE_TERMUX, NimatiqRoutes.ROUTE_ANDROID_SHELL, NimatiqRoutes.ROUTE_TERMINAL).mapNotNull(navItemsByRoute::get)),
        NimatiqNavSection("DADOS E CONTA", listOf(NimatiqRoutes.ROUTE_KEYSTORE_MANAGER, NimatiqRoutes.ROUTE_GITHUB, NimatiqRoutes.ROUTE_BUILD_HISTORY, NimatiqRoutes.ROUTE_SETTINGS).mapNotNull(navItemsByRoute::get))
    ).mapNotNull { section ->
        val items = section.items.filterNot { it.route in hiddenRoutes }
        items.takeIf { it.isNotEmpty() }?.let { section.copy(items = it) }
    }
    val updatedMenuSections = NAVIGATION_SECTIONS.mapNotNull { section ->
        val items = section.items.filterNot { it.route in hiddenRoutes }
        items.takeIf { it.isNotEmpty() }?.let { section.copy(items = it) }
    }
    val legacyBottomItems = if (settings.advancedInterface) BOTTOM_QUICK_ITEMS else listOf(
        ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_DASHBOARD },
        ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_PROJECTS },
        ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_ASSISTED_BUILD },
        ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_BUILD_HISTORY }
    )
    val visibleItems = ALL_MENU_ITEMS.filterNot { it.route in hiddenRoutes }
    val selectedQuickItems = if (favoriteRoutes.isNotEmpty()) {
        val preferred = favoriteRouteOrder.mapNotNull { route -> visibleItems.firstOrNull { it.route == route } }
        val defaults = legacyBottomItems.filter { it.route !in hiddenRoutes && it.route !in favoriteRoutes }
        (preferred + defaults).take(3)
    } else legacyBottomItems.filter { it.route !in hiddenRoutes }.take(3)
    val visibleBottomItems = if (settings.navigationMode == "UPDATED_BOTTOM") {
        selectedQuickItems.ifEmpty { listOf(ALL_MENU_ITEMS.first { it.route == NimatiqRoutes.ROUTE_DASHBOARD }) }
    } else {
        legacyBottomItems
    }
    val projects by projectsVm.projects.collectAsStateWithLifecycle()
    val builds by projectsVm.buildHistory.collectAsStateWithLifecycle()
    val appBases by projectsVm.appBases.collectAsStateWithLifecycle()
    val apkReferences by projectsVm.apkReferences.collectAsStateWithLifecycle()
    val projUiState by projectsVm.uiState.collectAsStateWithLifecycle()
    val keystores by keystoreGithubVm.keystores.collectAsStateWithLifecycle()
    val ksGhState by keystoreGithubVm.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        val saved = uiStateRepository.load()
        showProjectFiles = saved.showProjectFiles
        selectedReferenceProjectId = saved.activeProjectId
        val savedRoute = when (saved.route) {
            NimatiqRoutes.ROUTE_APP_BASES, NimatiqRoutes.ROUTE_APP_BASE_APKS -> NimatiqRoutes.ROUTE_REFERENCES
            else -> saved.route.takeIf { it in PERSISTED_ROUTES } ?: NimatiqRoutes.ROUTE_DASHBOARD
        }
        if (savedRoute == NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) {
            navController.navigate(NimatiqRoutes.ROUTE_LINUX_RUNNER) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                launchSingleTop = true
                restoreState = true
            }
            navController.navigate(NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) { launchSingleTop = true }
        } else if (savedRoute != NimatiqRoutes.ROUTE_DASHBOARD) {
            navController.navigate(savedRoute) {
                popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                launchSingleTop = true
                restoreState = true
            }
        }
        restoredUiState = saved
    }

    LaunchedEffect(currentRoute, showProjectFiles, projUiState.activeProject?.id, projUiState.fileEditor.currentDirectory, restoredUiState) {
        val saved = restoredUiState ?: return@LaunchedEffect
        val routeToPersist = when {
            currentRoute.startsWith("build_log") -> NimatiqRoutes.ROUTE_BUILD_HISTORY
            currentRoute.startsWith(NimatiqRoutes.ROUTE_APP_BASE_REPORT) -> appBaseReportOriginRoute
            currentRoute == NimatiqRoutes.ROUTE_REFERENCES -> NimatiqRoutes.ROUTE_REFERENCES
            currentRoute in PERSISTED_ROUTES -> currentRoute
            else -> NimatiqRoutes.ROUTE_DASHBOARD
        }
        uiStateRepository.saveShellState(
            route = routeToPersist,
            showProjectFiles = showProjectFiles,
            activeProjectId = projUiState.activeProject?.id?.takeIf { it.isNotBlank() } ?: saved.activeProjectId,
            currentDirectory = projUiState.fileEditor.currentDirectory.ifBlank { saved.currentDirectory }
        )
    }

    LaunchedEffect(
        projUiState.activeProject?.id,
        projUiState.fileEditor.openedFilePath,
        projUiState.fileEditor.editorContent,
        projUiState.fileEditor.isDirty,
        projUiState.fileEditor.currentDirectory
    ) {
        val projectId = projUiState.activeProject?.id ?: return@LaunchedEffect
        val editor = projUiState.fileEditor
        if (!editor.isDirty || editor.openedFilePath.isBlank()) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        uiStateRepository.saveEditorDraft(
            NimatiqEditorDraft(
                projectId = projectId,
                filePath = editor.openedFilePath,
                currentDirectory = editor.currentDirectory,
                content = editor.editorContent
            )
        )
    }

    val returnToLinuxPanel: () -> Unit = {
        if (!navController.popBackStack(NimatiqRoutes.ROUTE_LINUX_RUNNER, false)) {
            navController.navigate(NimatiqRoutes.ROUTE_LINUX_RUNNER) {
                popUpTo(NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showExitConfirmation -> showExitConfirmation = false
            showUpdatedNavMenu -> showUpdatedNavMenu = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
            currentRoute == NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP -> returnToLinuxPanel()
            showProjectFiles && currentRoute == NimatiqRoutes.ROUTE_PROJECTS -> {
                val projectRoot = projUiState.activeProject?.path.orEmpty()
                val currentDirectory = projUiState.fileEditor.currentDirectory
                if (isNestedProjectDirectory(projectRoot, currentDirectory)) {
                    projectsVm.navigateUpDirectory()
                } else {
                    showProjectFiles = false
                }
            }
            currentRoute.startsWith(NimatiqRoutes.ROUTE_APP_BASE_REPORT) -> {
                if (!navController.popBackStack()) {
                    navController.navigate(normalizeReferenceOrigin(appBaseReportOriginRoute)) { launchSingleTop = true }
                }
            }
            !navController.popBackStack() -> showExitConfirmation = true
        }
    }

    val navigateTo: (String) -> Unit = { target ->
        val referenceDestination = when (target) {
            NimatiqRoutes.ROUTE_APP_BASES, NimatiqRoutes.ROUTE_APP_BASE_APKS -> NimatiqRoutes.ROUTE_REFERENCES
            else -> target
        }
        val destination = when (target) {
            NimatiqRoutes.ROUTE_FILES -> {
                showProjectFiles = true
                NimatiqRoutes.ROUTE_PROJECTS
            }
            NimatiqRoutes.ROUTE_PROJECTS -> {
                showProjectFiles = false
                NimatiqRoutes.ROUTE_PROJECTS
            }
            else -> referenceDestination
        }
        if (destination == NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) {
            if (currentRoute != NimatiqRoutes.ROUTE_LINUX_RUNNER && currentRoute != NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) {
                navController.navigate(NimatiqRoutes.ROUTE_LINUX_RUNNER) {
                    launchSingleTop = true
                }
            }
            if (currentRoute != NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) {
                navController.navigate(NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) { launchSingleTop = true }
            }
        } else {
            navController.navigate(destination) {
                // Preserve every visited destination. Back now unwinds the actual route history
                // (including repeated tabs) instead of popping every tab back to Início.
                launchSingleTop = true
            }
        }
    }

    val currentTitle = when {
        currentRoute.startsWith("build_log/") -> "Log da Compilação"
        currentRoute.startsWith(NimatiqRoutes.ROUTE_APP_BASE_REPORT) -> "Relatório da base"
        currentRoute == NimatiqRoutes.ROUTE_REFERENCES -> "Referências"
        currentRoute == NimatiqRoutes.ROUTE_PROJECTS && showProjectFiles -> "Arquivos do Projeto"
        currentRoute == NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP -> "Kit do Runner Linux"
        else -> ALL_MENU_ITEMS.find { it.route == currentRoute }?.label ?: "Nimatiq Build"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !isExpanded,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(290.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.linearGradient(listOf(ElectricCyan, MaterialTheme.colorScheme.primary)))
                                    .padding(2.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.nimatiq_icon_mark),
                                    contentDescription = "Marca NIMATIQ",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text("NIMATIQ", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                                Text("BUILD", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, fontWeight = FontWeight.Bold)
                                Text(
                                    text = projUiState.activeProject?.name ?: "Nenhum projeto ativo",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Spacer(modifier = Modifier.height(8.dp))
                        drawerNavigationSections.forEach { section ->
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 26.dp, top = 12.dp, bottom = 4.dp)
                            )
                            section.items.forEach { item ->
                                NavigationDrawerItem(
                                    icon = { Icon(item.icon, contentDescription = null) },
                                    label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    selected = isNavigationItemSelected(item.route, currentRoute, appBaseReportOriginRoute),
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navigateTo(item.route)
                                    },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        selectedIconColor = ElectricCyan,
                                        selectedTextColor = ElectricCyan
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp).testTag("drawer_nav_${item.route}")
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Text(
                            text = "Política de Privacidade",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp)
                        )
                        NavigationDrawerItem(
                            label = { Text("Sair") },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                showExitConfirmation = true
                            },
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                }
            }
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = currentTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (projUiState.activeProject != null) {
                                    Text(
                                        text = projUiState.activeProject!!.name,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            if (!isExpanded) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(Icons.Filled.Menu, contentDescription = "Abrir menu principal")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        actions = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val runnerStatusColor = if (terminalState.environmentSnapshot.runnerConnected) {
                                    EmeraldAccent
                                } else {
                                    CrimsonError
                                }
                                StatusBadge(
                                    label = if (terminalState.environmentSnapshot.runnerConnected) "Runner pronto" else "Runner offline",
                                    color = runnerStatusColor,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                FilterChip(
                                    selected = settings.advancedInterface,
                                    onClick = {
                                        terminalVm.updateSettings { it.copy(advancedInterface = !it.advancedInterface) }
                                    },
                                    label = { Text(if (settings.advancedInterface) "Avançado" else "Simples", maxLines = 1) },
                                    modifier = Modifier.testTag("toggle_interface_profile_button")
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    val bottomAllowed = currentRoute != NimatiqRoutes.ROUTE_TERMINAL || !isImeVisible
                    when (settings.navigationMode) {
                        "SIDEBAR" -> Unit
                        "LEGACY_BOTTOM" -> if (!isExpanded && bottomAllowed) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                visibleBottomItems.forEach { item ->
                                    NavigationBarItem(
                                        selected = currentRoute == item.route,
                                        onClick = { navigateTo(item.route) },
                                        icon = { Icon(item.icon, contentDescription = item.label) },
                                        label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("bottom_nav_${item.route}")
                                    )
                                }
                            }
                        }
                        else -> if (bottomAllowed) {
                            androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface) {
                                Column {
                                    if (showUpdatedNavMenu) {
                                        ExpandedBottomMenu(
                                            sections = updatedMenuSections,
                                            selectedCategory = navMenuCategory,
                                            query = navMenuQuery,
                                            favorites = favoriteRoutes,
                                            favoriteOrder = favoriteRouteOrder,
                                            onCategoryChange = { navMenuCategory = it },
                                            onQueryChange = { navMenuQuery = it },
                                            onNavigate = { route ->
                                                showUpdatedNavMenu = false
                                                navigateTo(route)
                                            },
                                            onToggleFavorite = { route ->
                                                val next = favoriteRoutes.toMutableSet().apply {
                                                    if (!add(route)) remove(route)
                                                }
                                                terminalVm.updateSettings { it.copy(favoriteNavigationRoutes = next.joinToString(",")) }
                                            },
                                            onMoveFavorite = { route, delta ->
                                                val next = favoriteRouteOrder.toMutableList()
                                                val currentIndex = next.indexOf(route)
                                                val targetIndex = (currentIndex + delta).coerceIn(0, (next.lastIndex).coerceAtLeast(0))
                                                if (currentIndex >= 0 && targetIndex != currentIndex) {
                                                    val moved = next.removeAt(currentIndex)
                                                    next.add(targetIndex, moved)
                                                    terminalVm.updateSettings { it.copy(favoriteNavigationRoutes = next.joinToString(",")) }
                                                }
                                            }
                                        )
                                    }
                                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                        visibleBottomItems.take(3).forEach { item ->
                                            NavigationBarItem(
                                                selected = isNavigationItemSelected(item.route, currentRoute, appBaseReportOriginRoute),
                                                onClick = { navigateTo(item.route) },
                                                icon = { Icon(item.icon, contentDescription = item.label) },
                                                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                modifier = Modifier.testTag("updated_bottom_nav_${item.route}")
                                            )
                                        }
                                        NavigationBarItem(
                                            selected = showUpdatedNavMenu,
                                            onClick = { showUpdatedNavMenu = !showUpdatedNavMenu },
                                            icon = { Icon(Icons.Filled.MoreHoriz, contentDescription = if (showUpdatedNavMenu) "Fechar menu" else "Abrir menu completo") },
                                            label = { Text("Mais") },
                                            modifier = Modifier.testTag("updated_bottom_nav_more")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                ) {
                  Row(modifier = Modifier.fillMaxSize()) {
                    if (isExpanded && settings.navigationMode != "UPDATED_BOTTOM") {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        ) {
                            visibleNavigationSections.forEach { section ->
                                Text(
                                    section.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                )
                                section.items.forEach { item ->
                                    NavigationRailItem(
                                        selected = isNavigationItemSelected(item.route, currentRoute, appBaseReportOriginRoute),
                                        onClick = { navigateTo(item.route) },
                                        icon = { Icon(item.icon, contentDescription = item.label) },
                                        label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("rail_nav_${item.route}")
                                    )
                                }
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = NimatiqRoutes.ROUTE_DASHBOARD,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(NimatiqRoutes.ROUTE_DASHBOARD) {
                            DashboardScreen(
                                environment = terminalState.environmentSnapshot,
                                settings = settings,
                                sessions = terminalState.sessions,
                                projects = projects,
                                activeProject = projUiState.activeProject,
                                recentBuilds = builds,
                                isProbing = terminalState.isProbingEnv,
                                onRefreshEnvironment = terminalVm::refreshEnvironment,
                                onNavigate = navigateTo,
                                onSelectProject = { proj ->
                                    projectsVm.selectActiveProject(proj)
                                    terminalVm.updateWorkingDirectoryForActiveSession(proj.path)
                                }
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_TERMINAL) {
                            TerminalScreen(
                                state = terminalState,
                                executionMode = settings.executionMode,
                                onCreateTab = { terminalVm.createNewSession(initialDir = projUiState.activeProject?.path) },
                                onSelectTab = terminalVm::selectSession,
                                onCloseTab = terminalVm::closeSession,
                                onInputChanged = terminalVm::updateAutocomplete,
                                onExecuteCommand = { cmd -> terminalVm.executeCommand(cmd) },
                                onInterruptProcess = { terminalVm.interruptActiveProcess() }
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_ASSISTED_BUILD) {
                            AssistedBuildScreen(
                                projects = projects,
                                activeProject = projUiState.activeProject,
                                analysis = projUiState.activeAnalysis,
                                environment = terminalState.environmentSnapshot,
                                keystores = keystores,
                                assistedState = projUiState.assistedBuild,
                                onSelectProject = projectsVm::selectActiveProject,
                                onReanalyze = projectsVm::analyzeActiveProject,
                                onApplyWrapperFix = projectsVm::applyAuthorizedGradleWrapperFix,
                                onSelectBuildType = projectsVm::setAssistedBuildType,
                                onExecuteBuild = projectsVm::executeAssistedBuild,
                                onNavigate = navigateTo
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_ANDROID_SHELL) {
                            ExecutionModePanelScreen(
                                mode = com.example.data.local.ExecutionMode.LOCAL_ANDROID_SHELL,
                                settings = settings,
                                environment = terminalState.environmentSnapshot,
                                runnerStatusMessage = terminalState.environmentSnapshot.runnerStatusMessage,
                                runnerConnected = terminalState.environmentSnapshot.runnerConnected,
                                isProbing = terminalState.isProbingEnv,
                                onSetMode = terminalVm::setExecutionMode,
                                onUpdateSettings = terminalVm::updateSettings,
                                onSaveRunnerToken = terminalVm::saveRunnerToken,
                                onSaveTermuxFolder = terminalVm::saveTermuxSharedFolder,
                                onTestConnection = terminalVm::refreshEnvironment,
                                onNavigate = navigateTo
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_TERMUX) {
                            ExecutionModePanelScreen(
                                mode = com.example.data.local.ExecutionMode.TERMUX,
                                settings = settings,
                                environment = terminalState.environmentSnapshot,
                                runnerStatusMessage = terminalState.environmentSnapshot.runnerStatusMessage,
                                runnerConnected = terminalState.environmentSnapshot.runnerConnected,
                                isProbing = terminalState.isProbingEnv,
                                onSetMode = terminalVm::setExecutionMode,
                                onUpdateSettings = terminalVm::updateSettings,
                                onSaveRunnerToken = terminalVm::saveRunnerToken,
                                onSaveTermuxFolder = terminalVm::saveTermuxSharedFolder,
                                onTestConnection = terminalVm::refreshEnvironment,
                                onNavigate = navigateTo
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_LINUX_RUNNER) {
                            ExecutionModePanelScreen(
                                mode = com.example.data.local.ExecutionMode.REMOTE_LINUX_RUNNER,
                                settings = settings,
                                environment = terminalState.environmentSnapshot,
                                runnerStatusMessage = terminalState.environmentSnapshot.runnerStatusMessage,
                                runnerConnected = terminalState.environmentSnapshot.runnerConnected,
                                isProbing = terminalState.isProbingEnv,
                                onSetMode = terminalVm::setExecutionMode,
                                onUpdateSettings = terminalVm::updateSettings,
                                onSaveRunnerToken = terminalVm::saveRunnerToken,
                                onSaveTermuxFolder = terminalVm::saveTermuxSharedFolder,
                                onTestConnection = terminalVm::refreshEnvironment,
                                onNavigate = navigateTo
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP) {
                            LinuxRunnerSetupScreen(
                                onBack = returnToLinuxPanel
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_PROJECTS) {
                            if (showProjectFiles) {
                                FilesScreen(
                                    activeProject = projUiState.activeProject,
                                    fileEditor = projUiState.fileEditor,
                                    confirmDestructive = settings.confirmDestructiveOps,
                                    onBrowseDirectory = projectsVm::browseDirectory,
                                    onNavigateUp = projectsVm::navigateUpDirectory,
                                    onOpenFile = projectsVm::openFile,
                                    onEditorChanged = projectsVm::updateEditorContent,
                                    onSaveFile = projectsVm::saveOpenedFile,
                                    onCreateEntry = projectsVm::createFileOrFolder,
                                    onDeleteEntry = projectsVm::deleteFileEntry,
                                    onNavigateToProjects = { showProjectFiles = false }
                                )
                            } else {
                                ProjectsScreen(
                                    projects = projects,
                                    activeProject = projUiState.activeProject,
                                    confirmDestructive = settings.confirmDestructiveOps,
                                    bannerMessage = projUiState.bannerMessage,
                                    onCreateProject = projectsVm::createNewProject,
                                    onImportZip = projectsVm::importProjectZip,
                                    onImportFolder = projectsVm::importProjectFolder,
                                    onExportProjectZip = projectsVm::exportActiveProjectZip,
                                    onSelectProject = projectsVm::selectActiveProject,
                                    onOpenInTerminal = { proj ->
                                        terminalVm.updateWorkingDirectoryForActiveSession(proj.path)
                                    },
                                    onOpenFiles = { proj ->
                                        projectsVm.selectActiveProject(proj)
                                        showProjectFiles = true
                                    },
                                    onRenameProject = projectsVm::renameProject,
                                    onDeleteProject = projectsVm::deleteProject,
                                    onNavigate = navigateTo
                                )
                            }
                        }
                        composable(NimatiqRoutes.ROUTE_REFERENCES) {
                            ReferencesHubScreen(
                                apksContent = {
                                    AppBaseApksScreen(
                                        bases = appBases,
                                        projects = projects,
                                        references = apkReferences,
                                        builds = builds,
                                        initialProjectId = selectedReferenceProjectId.ifBlank {
                                            projUiState.activeProject?.id ?: projects.firstOrNull()?.id.orEmpty()
                                        },
                                        bannerMessage = projUiState.bannerMessage,
                                        onProjectSelected = { selectedReferenceProjectId = it },
                                        onEnsureBaseForProject = projectsVm::ensureAppBaseForProject,
                                        onImportApk = projectsVm::importApkReference,
                                        onPromoteBuild = projectsVm::promoteBuildToReference,
                                        onSetReference = projectsVm::setCurrentAppBaseReference,
                                        onDeleteReference = projectsVm::deleteApkReference,
                                        onOpenReport = { baseId ->
                                            appBaseReportOriginRoute = NimatiqRoutes.ROUTE_REFERENCES
                                            navigateTo("${NimatiqRoutes.ROUTE_APP_BASE_REPORT}/$baseId")
                                        },
                                        onOpenProjects = { navigateTo(NimatiqRoutes.ROUTE_PROJECTS) }
                                    )
                                }
                            )
                        }
                        composable(
                            route = "${NimatiqRoutes.ROUTE_APP_BASE_REPORT}/{baseId}",
                            arguments = listOf(navArgument("baseId") { type = NavType.StringType })
                        ) { entry ->
                            val baseId = entry.arguments?.getString("baseId").orEmpty()
                            val reportBase = appBases.firstOrNull { it.id == baseId }
                            AppBaseReportScreen(
                                base = reportBase,
                                project = projects.firstOrNull { it.id == reportBase?.projectId },
                                references = apkReferences,
                                builds = builds,
                                keystore = keystores.firstOrNull { it.id == reportBase?.boundKeystoreId },
                                reportState = projUiState.appBaseProjectAnalysis,
                                onBack = {
                                    if (!navController.popBackStack()) navigateTo(normalizeReferenceOrigin(appBaseReportOriginRoute))
                                },
                                onAnalyze = projectsVm::analyzeAppBaseProject
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_SDK_MANAGER) {
                            SdkManagerScreen(
                                environment = terminalState.environmentSnapshot,
                                settings = settings,
                                isProbing = terminalState.isProbingEnv,
                                onRefreshProbe = terminalVm::refreshEnvironment,
                                onSaveEnvVars = { javaH, androidH, sdkR, ndkH, pathApp ->
                                    terminalVm.updateSettings {
                                        it.copy(
                                            javaHome = javaH,
                                            androidHome = androidH,
                                            androidSdkRoot = sdkR,
                                            androidNdkHome = ndkH,
                                            customPathAppend = pathApp
                                        )
                                    }
                                },
                                onInstallSdkViaRunner = { cmd ->
                                    navigateTo(NimatiqRoutes.ROUTE_TERMINAL)
                                    terminalVm.executeCommand(cmd)
                                }
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_GRADLE_MANAGER) {
                            GradleManagerScreen(
                                projects = projects,
                                activeProject = projUiState.activeProject,
                                analysis = projUiState.activeAnalysis,
                                buildState = projUiState,
                                keystores = keystores,
                                executionMode = settings.executionMode,
                                runnerConnected = terminalState.environmentSnapshot.runnerConnected,
                                onSelectProject = projectsVm::selectActiveProject,
                                onExecuteManualBuild = projectsVm::executeManualBuild,
                                onNavigate = navigateTo
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_KEYSTORE_MANAGER) {
                            KeystoreManagerScreen(
                                keystores = keystores,
                                appBases = appBases,
                                projects = projects,
                                activeProject = projUiState.activeProject,
                                state = ksGhState,
                                confirmDestructive = settings.confirmDestructiveOps,
                                onCreateKeystore = keystoreGithubVm::createNewKeystore,
                                onImportKeystore = keystoreGithubVm::importKeystore,
                                onInspectProfile = keystoreGithubVm::inspectProfile,
                                onBindToProject = keystoreGithubVm::bindKeystoreToProject,
                                onUnbindFromProject = keystoreGithubVm::unbindKeystoreFromProject,
                                onBindToBase = { baseId, profileId -> projectsVm.bindKeystoreToAppBase(baseId, profileId) },
                                onUnbindFromBase = projectsVm::unbindKeystoreFromAppBase,
                                onExportBackup = keystoreGithubVm::exportKeystoreBackup,
                                onInspectApkUri = keystoreGithubVm::inspectApkUri,
                                onDeleteProfile = keystoreGithubVm::deleteKeystoreProfile,
                                onUpdateOrganization = keystoreGithubVm::updateKeystoreOrganization
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_GITHUB) {
                            GitHubScreen(
                                state = ksGhState,
                                activeProject = projUiState.activeProject,
                                onConnectToken = { tok -> keystoreGithubVm.connectGithubWithToken(tok, persist = true) },
                                onDisconnect = keystoreGithubVm::disconnectGithub,
                                onSelectRepo = keystoreGithubVm::selectRepo,
                                onSelectBranch = keystoreGithubVm::loadRepoDetails,
                                onCreateBranch = keystoreGithubVm::createBranch,
                                onCloneRepo = {
                                    keystoreGithubVm.cloneSelectedRepoToWorkspace { cloned ->
                                        projectsVm.selectActiveProject(cloned)
                                        navigateTo(NimatiqRoutes.ROUTE_PROJECTS)
                                    }
                                },
                                onPushWorkflow = keystoreGithubVm::pushAndroidWorkflowToRepo,
                                onUpdateSigningSecretNames = keystoreGithubVm::updateSigningSecretNames,
                                onTriggerWorkflow = keystoreGithubVm::triggerWorkflow,
                                onLoadRunArtifacts = keystoreGithubVm::loadRunArtifacts,
                                onDownloadArtifact = keystoreGithubVm::downloadArtifactToUri,
                                onCreateRepository = keystoreGithubVm::createRepository,
                                onUpdateRepositoryMetadata = keystoreGithubVm::updateRepositoryMetadata,
                                onPublishProject = { project ->
                                    keystoreGithubVm.publishProjectToSelectedRepo(project, projectsVm::selectActiveProject)
                                }
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_BUILD_HISTORY) {
                            BuildHistoryScreen(
                                builds = builds,
                                comparedBuilds = projUiState.comparedBuilds,
                                confirmDestructive = settings.confirmDestructiveOps,
                                onCompare = projectsVm::compareBuilds,
                                onClearComparison = projectsVm::clearComparison,
                                onDeleteBuild = projectsVm::deleteBuildRecord,
                                onOpenBuildLog = { buildId -> navController.navigate("build_log/$buildId") }
                            )
                        }
                        composable(
                            route = "build_log/{buildId}",
                            arguments = listOf(navArgument("buildId") { type = NavType.StringType })
                        ) { entry ->
                            val buildId = entry.arguments?.getString("buildId").orEmpty()
                            BuildLogDetailScreen(
                                build = builds.firstOrNull { it.id == buildId },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_FILES) {
                            FilesScreen(
                                activeProject = projUiState.activeProject,
                                fileEditor = projUiState.fileEditor,
                                confirmDestructive = settings.confirmDestructiveOps,
                                onBrowseDirectory = projectsVm::browseDirectory,
                                onNavigateUp = projectsVm::navigateUpDirectory,
                                onOpenFile = projectsVm::openFile,
                                onEditorChanged = projectsVm::updateEditorContent,
                                onSaveFile = projectsVm::saveOpenedFile,
                                onCreateEntry = projectsVm::createFileOrFolder,
                                onDeleteEntry = projectsVm::deleteFileEntry,
                                onNavigateToProjects = { navigateTo(NimatiqRoutes.ROUTE_PROJECTS) }
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                onUpdateSettings = terminalVm::updateSettings
                            )
                        }
                        composable(NimatiqRoutes.ROUTE_BUILD_TUTORIAL) {
                            BuildTutorialScreen(onNavigate = navigateTo)
                        }
                    }
                  }
                  if (restoredUiState == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                  }
                }
            }
        }
    }

    if (showExitConfirmation) {
        AlertDialog(
            onDismissRequest = { showExitConfirmation = false },
            title = { Text("Sair do NIMATIQ?") },
            text = {
                Text(
                    if (projUiState.fileEditor.isDirty) {
                        "Há alterações não salvas em ${projUiState.fileEditor.openedFileName}. O rascunho será mantido neste aparelho; ao voltar, revise e salve no projeto. Sua tela e projeto também serão restaurados."
                    } else {
                        "Sua última tela, projeto e pasta serão lembrados neste aparelho quando você abrir o NIMATIQ novamente."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val routeToPersist = when {
                                currentRoute.startsWith("build_log") -> NimatiqRoutes.ROUTE_BUILD_HISTORY
                                currentRoute in PERSISTED_ROUTES -> currentRoute
                                else -> NimatiqRoutes.ROUTE_DASHBOARD
                            }
                            val projectId = projUiState.activeProject?.id.orEmpty()
                            val editor = projUiState.fileEditor
                            uiStateRepository.saveShellState(
                                routeToPersist,
                                showProjectFiles,
                                projectId.ifBlank { restoredUiState?.activeProjectId.orEmpty() },
                                editor.currentDirectory.ifBlank { restoredUiState?.currentDirectory.orEmpty() }
                            )
                            if (editor.isDirty && editor.openedFilePath.isNotBlank() && projectId.isNotBlank()) {
                                uiStateRepository.saveEditorDraft(
                                    NimatiqEditorDraft(projectId, editor.openedFilePath, editor.currentDirectory, editor.editorContent)
                                )
                            }
                            showExitConfirmation = false
                            activity?.finish()
                        }
                    }
                ) { Text("Sair") }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirmation = false }) { Text("Continuar usando") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedBottomMenu(
    sections: List<NimatiqNavSection>,
    selectedCategory: String,
    query: String,
    favorites: Set<String>,
    favoriteOrder: List<String>,
    onCategoryChange: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onMoveFavorite: (String, Int) -> Unit
) {
    val categories = listOf("Todas") + sections.map { it.title }.distinct()
    val matchingSections = sections.mapNotNull { section ->
        if (selectedCategory != "Todas" && section.title != selectedCategory) return@mapNotNull null
        val items = section.items.filter { item ->
            query.isBlank() || item.label.contains(query, ignoreCase = true) || section.title.contains(query, ignoreCase = true)
        }
        section.takeIf { items.isNotEmpty() }?.let { it to items }
    }
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text("Navegação", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Escolha uma área. Toque no item para abrir a tela.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Buscar tela ou função") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { onCategoryChange(category) },
                        label = { Text(category) }
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(matchingSections, key = { it.first.title }) { (section, sectionItems) ->
                    NimatiqCollapsibleCard(
                        title = section.title,
                        subtitle = "${sectionItems.size} ${if (sectionItems.size == 1) "opção" else "opções"}",
                        initiallyExpanded = query.isNotBlank() || section.title == "INÍCIO"
                    ) {
                        sectionItems.forEach { item ->
                            NimatiqNavigationRow(
                                title = item.label,
                                subtitle = if (item.route in favorites) "Acesso favorito" else null,
                                icon = item.icon,
                                onClick = { onNavigate(item.route) },
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = { onToggleFavorite(item.route) }) {
                                            Text(if (item.route in favorites) "★" else "☆", color = MaterialTheme.colorScheme.primary)
                                        }
                                        if (item.route in favorites) {
                                            val favoriteIndex = favoriteOrder.indexOf(item.route)
                                            if (favoriteIndex > 0) TextButton(onClick = { onMoveFavorite(item.route, -1) }) { Text("↑") }
                                            if (favoriteIndex in 0 until favoriteOrder.lastIndex) TextButton(onClick = { onMoveFavorite(item.route, 1) }) { Text("↓") }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                if (matchingSections.isEmpty()) item { Text("Nenhuma tela encontrada.", modifier = Modifier.padding(12.dp)) }
            }
        }
    }
}

private val PERSISTED_ROUTES = setOf(
    NimatiqRoutes.ROUTE_DASHBOARD,
    NimatiqRoutes.ROUTE_BUILD_TUTORIAL,
    NimatiqRoutes.ROUTE_TERMINAL,
    NimatiqRoutes.ROUTE_ASSISTED_BUILD,
    NimatiqRoutes.ROUTE_ANDROID_SHELL,
    NimatiqRoutes.ROUTE_TERMUX,
    NimatiqRoutes.ROUTE_LINUX_RUNNER,
    NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP,
    NimatiqRoutes.ROUTE_PROJECTS,
    NimatiqRoutes.ROUTE_REFERENCES,
    NimatiqRoutes.ROUTE_SDK_MANAGER,
    NimatiqRoutes.ROUTE_GRADLE_MANAGER,
    NimatiqRoutes.ROUTE_KEYSTORE_MANAGER,
    NimatiqRoutes.ROUTE_GITHUB,
    NimatiqRoutes.ROUTE_BUILD_HISTORY,
    NimatiqRoutes.ROUTE_SETTINGS
)

private fun normalizeReferenceOrigin(route: String): String = when (route) {
    NimatiqRoutes.ROUTE_APP_BASES, NimatiqRoutes.ROUTE_APP_BASE_APKS -> NimatiqRoutes.ROUTE_REFERENCES
    else -> route.takeIf { it in PERSISTED_ROUTES } ?: NimatiqRoutes.ROUTE_REFERENCES
}

private fun isNavigationItemSelected(itemRoute: String, currentRoute: String, reportOriginRoute: String): Boolean = when {
    currentRoute == NimatiqRoutes.ROUTE_LINUX_RUNNER_SETUP -> itemRoute == NimatiqRoutes.ROUTE_LINUX_RUNNER
    currentRoute.startsWith(NimatiqRoutes.ROUTE_APP_BASE_REPORT) ->
        itemRoute == NimatiqRoutes.ROUTE_REFERENCES || itemRoute == reportOriginRoute
    else -> itemRoute == currentRoute
}

private fun isNestedProjectDirectory(projectRoot: String, currentDirectory: String): Boolean = runCatching {
    if (projectRoot.isBlank() || currentDirectory.isBlank()) return@runCatching false
    val root = File(projectRoot).canonicalFile.toPath()
    val current = File(currentDirectory).canonicalFile.toPath()
    current != root && current.startsWith(root)
}.getOrDefault(false)
