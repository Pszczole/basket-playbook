package com.basketplaybook.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.basketplaybook.editor.PlayEditor
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.TokenType
import com.basketplaybook.ui.AppViewModelFactory
import com.basketplaybook.ui.court.CourtView
import com.basketplaybook.ui.court.PathDrawing
import com.basketplaybook.ui.court.PlaybackControls
import com.basketplaybook.ui.court.PlaybackDriver
import com.basketplaybook.ui.court.playbackPaths
import com.basketplaybook.ui.court.playbackPositions
import com.basketplaybook.ui.court.rememberPlaybackState
import com.basketplaybook.ui.court.stepPathDrawings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    onBack: () -> Unit,
    viewModel: EditorViewModel = viewModel(factory = AppViewModelFactory.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.messages.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var previewing by rememberSaveable { mutableStateOf(false) }
    var editingTokenId by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmExit by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    val tryExit = {
        when {
            previewing -> previewing = false
            state.dirty -> confirmExit = true
            else -> onBack()
        }
    }
    BackHandler(onBack = tryExit)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = tryExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz") }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        IconButton(onClick = { renaming = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Zmień nazwę")
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.save() },
                        enabled = !state.saving && !state.loading,
                        modifier = Modifier.testTag("save"),
                    ) { Icon(Icons.Filled.Save, contentDescription = "Zapisz") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState(), enabled = state.dragId == null),
        ) {
            if (previewing) {
                PreviewContent(state.data, onClose = { previewing = false })
            } else {
                EditContent(
                    state = state,
                    viewModel = viewModel,
                    onLongPress = { editingTokenId = it },
                    onPreview = { previewing = true },
                )
            }
        }
    }

    editingTokenId?.let { id ->
        val token = state.data.token(id)
        if (token == null || token.type == TokenType.BALL) {
            editingTokenId = null
        } else {
            TokenDialog(
                type = token.type,
                label = token.label,
                canDelete = PlayEditor.canRemove(state.data, id),
                onDismiss = { editingTokenId = null },
                onSave = { label -> viewModel.setLabel(id, label).also { if (it == null) editingTokenId = null } },
                onDelete = { viewModel.removeToken(id); editingTokenId = null },
            )
        }
    }

    if (renaming) {
        RenameDialog(
            current = state.name,
            onDismiss = { renaming = false },
            onConfirm = { viewModel.rename(it); renaming = false },
        )
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Niezapisane zmiany") },
            text = { Text("Czy zapisać zagrywkę przed wyjściem?") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; viewModel.save(onSaved = onBack) }) { Text("Zapisz") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmExit = false; onBack() }) { Text("Odrzuć") }
                    TextButton(onClick = { confirmExit = false }) { Text("Anuluj") }
                }
            },
        )
    }
}

@Composable
private fun EditContent(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onLongPress: (String) -> Unit,
    onPreview: () -> Unit,
) {
    val data = state.data
    val setup = PlayEditor.isSetupMode(data)
    val dragId = state.dragId
    val positions = if (dragId != null && state.dragPath.isNotEmpty()) {
        PlayEditor.positionsWhileDragging(data, dragId, state.dragPath.last())
    } else {
        PlayEditor.currentPositions(data)
    }
    val draggingBall = dragId != null && data.token(dragId)?.type == TokenType.BALL
    val paths = buildList {
        if (!setup) addAll(stepPathDrawings(data, data.steps.lastIndex))
        if (dragId != null && state.dragPath.size > 1) {
            val type = data.token(dragId)?.type
            when {
                draggingBall -> add(PathDrawing(TokenType.BALL, listOf(state.dragPath.first(), state.dragPath.last())))
                !setup && type != null -> add(PathDrawing(type, state.dragPath))
            }
        }
    }
    // Podświetlenie zawodnika, który złapie piłkę po jej upuszczeniu.
    val receiver = if (draggingBall && state.dragPath.isNotEmpty()) PlayEditor.findReceiver(data, state.dragPath.last()) else null

    StepHeader(data)
    CourtView(
        play = data,
        positions = positions,
        paths = paths,
        activeId = dragId,
        highlightId = receiver,
        modifier = Modifier.fillMaxWidth(),
        onDragStart = viewModel::onDragStart,
        onDragMove = viewModel::onDragMove,
        onDragEnd = viewModel::onDragEnd,
        onLongPress = onLongPress,
    )
    Spacer(Modifier.height(8.dp))
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val off = PlayEditor.count(data, TokenType.OFFENSE)
            val def = PlayEditor.count(data, TokenType.DEFENSE)
            OutlinedButton(
                onClick = { viewModel.addToken(TokenType.OFFENSE) },
                enabled = PlayEditor.canAdd(data, TokenType.OFFENSE),
                modifier = Modifier.weight(1f).testTag("addOffense"),
            ) { Icon(Icons.Filled.Add, null); Text("Atak $off/5") }
            OutlinedButton(
                onClick = { viewModel.addToken(TokenType.DEFENSE) },
                enabled = PlayEditor.canAdd(data, TokenType.DEFENSE),
                modifier = Modifier.weight(1f).testTag("addDefense"),
            ) { Icon(Icons.Filled.Add, null); Text("Obrona $def/5") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = viewModel::undo, enabled = state.canUndo, modifier = Modifier.weight(1f).testTag("undo")) {
                Icon(Icons.AutoMirrored.Filled.Undo, null); Spacer(Modifier.width(4.dp)); Text("Cofnij")
            }
            FilledTonalButton(
                onClick = viewModel::removeLastStep,
                enabled = !setup,
                modifier = Modifier.weight(1f).testTag("removeStep"),
            ) { Icon(Icons.Filled.DeleteSweep, null); Spacer(Modifier.width(4.dp)); Text("Usuń krok") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = viewModel::addStep,
                enabled = PlayEditor.canAddStep(data),
                modifier = Modifier.weight(1f).testTag("addStep"),
            ) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp))
                Text(if (setup) "Nagrywaj ruchy" else "Nowy krok")
            }
            Button(
                onClick = onPreview,
                enabled = data.steps.any { it.moves.isNotEmpty() },
                modifier = Modifier.weight(1f).testTag("preview"),
            ) { Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Podgląd") }
        }
        Text(
            text = if (setup) {
                "Ustaw zawodników na pozycjach startowych. Przeciągnij piłkę do zawodnika, który ma zaczynać z piłką. " +
                    "Przytrzymaj zawodnika, aby zmienić numer lub go usunąć. Potem dotknij „Nagrywaj ruchy”."
            } else {
                "Przeciągaj zawodników i piłkę – ruchy są nagrywane. Wszystkie ruchy w jednym kroku " +
                    "odtwarzają się jednocześnie. Podanie: przeciągnij piłkę do zawodnika (podświetli się). " +
                    "Kilka podań w jednym kroku wykona się po kolei."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun StepHeader(data: PlayData) {
    val setup = PlayEditor.isSetupMode(data)
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (setup) "Ustawienie początkowe" else "Nagrywanie: krok ${data.steps.size}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f).testTag("modeLabel"),
            )
            if (!setup) {
                val moves = data.steps.last().moves.size
                Text(
                    "$moves ${if (moves == 1) "ruch" else if (moves in 2..4) "ruchy" else "ruchów"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun PreviewContent(data: PlayData, onClose: () -> Unit) {
    val playable = data.copy(steps = data.steps.dropLastWhile { it.moves.isEmpty() })
    val playback = rememberPlaybackState()
    LaunchedEffect(Unit) { playback.playing = true }
    PlaybackDriver(playback, playable.steps.size)
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Podgląd zagrywki",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Zamknij podgląd") }
        }
    }
    CourtView(
        play = playable,
        positions = playbackPositions(playable, playback.time),
        paths = playbackPaths(playable, playback.time),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    PlaybackControls(playback, playable.steps.size)
    AssistChip(
        onClick = onClose,
        label = { Text("Wróć do edycji") },
        leadingIcon = { Icon(Icons.Filled.Edit, null) },
        modifier = Modifier.padding(16.dp),
    )
}

@Composable
private fun TokenDialog(
    type: TokenType,
    label: String,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> String?,
    onDelete: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(label) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (type == TokenType.OFFENSE) "Zawodnik ataku" else "Zawodnik obrony") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(2); error = null },
                    label = { Text("Numer (00, 0–99)") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("labelField"),
                )
                if (canDelete) {
                    TextButton(onClick = onDelete) { Text("Usuń zawodnika", color = MaterialTheme.colorScheme.error) }
                } else {
                    Text(
                        "Ostatniego zawodnika nie można usunąć – piłka musi mieć właściciela.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { error = onSave(text) }) { Text("Zapisz") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nazwa zagrywki") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                singleLine = true,
                label = { Text("Nazwa") },
                modifier = Modifier.testTag("nameField"),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}
