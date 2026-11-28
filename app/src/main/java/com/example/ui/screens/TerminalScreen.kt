package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ExecutionMode
import com.example.domain.model.TerminalStream
import com.example.ui.components.NimatiqCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.rememberButtonPressFeedback
import com.example.ui.state.TerminalUiState
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun TerminalScreen(
    state: TerminalUiState,
    executionMode: ExecutionMode,
    onCreateTab: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onInputChanged: (String) -> Unit,
    onExecuteCommand: (String) -> Unit,
    onInterruptProcess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSession = state.sessions.find { it.id == state.activeSessionId } ?: state.sessions.firstOrNull()
    var commandText by rememberSaveable(activeSession?.id) { mutableStateOf("") }
    var historyCursor by remember(activeSession?.id) { mutableIntStateOf(-1) }
    var sessionMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val commandFocusRequester = remember(activeSession?.id) { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var commandInputFocused by remember(activeSession?.id) { mutableStateOf(false) }

    LaunchedEffect(commandInputFocused) {
        if (commandInputFocused) keyboardController?.show()
    }

    val lineCount = activeSession?.lines?.size ?: 0
    LaunchedEffect(lineCount) {
        if (lineCount > 0) {
            listState.animateScrollToItem(lineCount - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .background(MaterialTheme.colorScheme.background)
    ) {
      Column(
          modifier = Modifier
              .fillMaxSize()
              .padding(bottom = 92.dp)
      ) {
        // Terminal title and session selector. Session actions remain connected to the existing callbacks.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Terminal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box {
                TextButton(onClick = { sessionMenuExpanded = true }, modifier = Modifier.testTag("terminal_session_selector")) {
                    Text(activeSession?.title ?: "Sem sessão", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                }
                DropdownMenu(expanded = sessionMenuExpanded, onDismissRequest = { sessionMenuExpanded = false }) {
                    state.sessions.forEach { session ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (session.isRunning) "${session.title} • executando" else session.title,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                onSelectTab(session.id)
                                sessionMenuExpanded = false
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        onCloseTab(session.id)
                                        sessionMenuExpanded = false
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Fechar sessão ${session.title}")
                                }
                            },
                            modifier = Modifier.testTag("terminal_tab_${session.title}")
                        )
                    }
                }
            }
        }

        // Session info bar (CWD, Exit code, Execution Mode)
        if (activeSession != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "cwd: ${activeSession.currentDir}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (activeSession.lastExitCode != null) {
                        StatusBadge(
                            label = "exit ${activeSession.lastExitCode}",
                            color = if (activeSession.lastExitCode == 0) EmeraldAccent else CrimsonError
                        )
                    }
                    StatusBadge(
                        label = when (executionMode) {
                            ExecutionMode.REMOTE_LINUX_RUNNER -> "DEBIAN RUNNER"
                            ExecutionMode.TERMUX -> "TERMUX"
                            ExecutionMode.LOCAL_ANDROID_SHELL -> "SHELL ANDROID"
                        },
                        color = when (executionMode) {
                            ExecutionMode.REMOTE_LINUX_RUNNER -> EmeraldAccent
                            ExecutionMode.TERMUX -> AmberWarning
                            ExecutionMode.LOCAL_ANDROID_SHELL -> ElectricCyan
                        }
                    )
                }
            }
        }

        if (activeSession?.isRunning == true) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.small,
                color = ElectricCyan.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Executando: ${activeSession.activeCommand}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Terminal Scrollable Output Buffer (Selectable for Copy)
        NimatiqCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            SelectionContainer(
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(activeSession?.lines.orEmpty(), key = { it.id }) { line ->
                    val lineColor = when (line.stream) {
                        TerminalStream.STDIN -> ElectricCyan
                        TerminalStream.STDOUT -> MaterialTheme.colorScheme.onSurface
                        TerminalStream.STDERR -> CrimsonError
                        TerminalStream.SYSTEM -> MaterialTheme.colorScheme.onSurfaceVariant
                        TerminalStream.SUCCESS -> EmeraldAccent
                        TerminalStream.WARNING -> AmberWarning
                    }
                    Text(
                        text = line.text,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        fontWeight = if (line.stream == TerminalStream.STDIN) FontWeight.Bold else FontWeight.Normal,
                        color = lineColor
                    )
                }
                }
            }
        }

        // Autocomplete suggestions
        if (state.autocompleteSuggestions.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(state.autocompleteSuggestions) { suggestion ->
                    AssistChip(
                        onClick = {
                            val parts = commandText.trimEnd().split(" ").toMutableList()
                            val newCmd = if (parts.size <= 1 && !commandText.endsWith(" ")) {
                                suggestion
                            } else {
                                parts.dropLast(1).plus(suggestion).joinToString(" ")
                            }
                            commandText = "$newCmd "
                            onInputChanged(commandText)
                            commandFocusRequester.requestFocus()
                            keyboardController?.show()
                        },
                        label = {
                            Text(
                                suggestion,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        }
                    )
                }
            }
        }

        // Quick Linux & Copy/Paste Toolbar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                IconButton(
                    onClick = {
                        val allOut = activeSession?.lines?.joinToString("\n") { it.text }.orEmpty()
                        clipboard.setText(AnnotatedString(allOut))
                    },
                    modifier = Modifier.testTag("terminal_copy_output_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar log do terminal", modifier = Modifier.size(18.dp))
                }
            }
            item {
                IconButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) {
                            commandText += pasted
                            onInputChanged(commandText)
                        }
                    },
                    modifier = Modifier.testTag("terminal_paste_button")
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Colar no terminal", modifier = Modifier.size(18.dp))
                }
            }
            item {
                IconButton(
                    onClick = {
                        commandFocusRequester.requestFocus()
                        keyboardController?.show()
                    },
                    modifier = Modifier.testTag("terminal_show_keyboard_button")
                ) {
                    Icon(Icons.Filled.Keyboard, contentDescription = "Abrir teclado para digitar comando", modifier = Modifier.size(18.dp))
                }
            }
            item {
                IconButton(
                    onClick = {
                        val history = activeSession?.commandHistory.orEmpty()
                        if (history.isNotEmpty()) {
                            val nextIdx = if (historyCursor < 0) history.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                            historyCursor = nextIdx
                            commandText = history[nextIdx]
                        }
                    },
                    modifier = Modifier.testTag("terminal_history_up_button")
                ) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Comando anterior")
                }
            }
            item {
                IconButton(
                    onClick = {
                        val history = activeSession?.commandHistory.orEmpty()
                        if (history.isNotEmpty() && historyCursor >= 0) {
                            val nextIdx = historyCursor + 1
                            if (nextIdx >= history.size) {
                                historyCursor = -1
                                commandText = ""
                            } else {
                                historyCursor = nextIdx
                                commandText = history[nextIdx]
                            }
                        }
                    },
                    modifier = Modifier.testTag("terminal_history_down_button")
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Próximo comando")
                }
            }
            items(listOf("pwd", "ls -la", "uname -a", "env", "df -h", "ps", "clear")) { quickCmd ->
                AssistChip(
                    onClick = { onExecuteCommand(quickCmd) },
                    label = { Text(quickCmd, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                )
            }
        }

        val (sessionStatusLabel, sessionStatusColor) = when (executionMode) {
            ExecutionMode.REMOTE_LINUX_RUNNER -> if (state.environmentSnapshot.runnerConnected) {
                "CONECTADO" to EmeraldAccent
            } else {
                "OFFLINE" to CrimsonError
            }
            ExecutionMode.TERMUX -> "NÃO VERIFICADO" to AmberWarning
            ExecutionMode.LOCAL_ANDROID_SHELL -> if (activeSession != null) {
                "SHELL LOCAL • PRONTO" to ElectricCyan
            } else {
                "SEM SESSÃO" to AmberWarning
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = onCreateTab,
                modifier = Modifier.testTag("terminal_new_tab_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = ElectricCyan)
                Text("Nova sessão")
            }
            StatusBadge(sessionStatusLabel, sessionStatusColor)
        }

      }

        // Fixed composer: Scaffold already reserves the system navigation inset.
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("terminal_command_composer"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp)) {
                val compact = maxWidth < 370.dp
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = {
                            commandText = it
                            onInputChanged(it)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(commandFocusRequester)
                            .onFocusChanged { commandInputFocused = it.isFocused }
                            .testTag("terminal_command_input"),
                        placeholder = {
                            Text("Digite um comando…", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, maxLines = 1)
                        },
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = true,
                        prefix = {
                            Text("$ ", fontFamily = JetBrainsMonoFontFamily, color = ElectricCyan, fontWeight = FontWeight.Bold)
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (commandText.isNotBlank()) {
                                    onExecuteCommand(commandText)
                                    commandText = ""
                                    historyCursor = -1
                                }
                            }
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val executeFeedback = rememberButtonPressFeedback()
                    Button(
                        onClick = {
                            if (activeSession?.isRunning == true) {
                                onInterruptProcess()
                            } else if (commandText.isNotBlank()) {
                                onExecuteCommand(commandText)
                                commandText = ""
                                historyCursor = -1
                            }
                        },
                        enabled = activeSession?.isRunning == true || commandText.isNotBlank(),
                        interactionSource = executeFeedback.interactionSource,
                        modifier = executeFeedback.modifier.testTag(
                            if (activeSession?.isRunning == true) "terminal_interrupt_button" else "terminal_execute_button"
                        )
                    ) {
                        if (activeSession?.isRunning == true) {
                            Icon(Icons.Filled.Stop, contentDescription = if (compact) "Parar processo" else null, tint = CrimsonError, modifier = Modifier.size(18.dp))
                            if (!compact) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Parar", maxLines = 1)
                            }
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = if (compact) "Executar comando" else null, modifier = Modifier.size(18.dp))
                            if (!compact) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Executar", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
