package com.basketplaybook.ui.viewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.basketplaybook.ui.AppViewModelFactory
import com.basketplaybook.ui.court.CourtView
import com.basketplaybook.ui.court.PlaybackControls
import com.basketplaybook.ui.court.PlaybackDriver
import com.basketplaybook.ui.court.playbackPaths
import com.basketplaybook.ui.court.playbackPositions
import com.basketplaybook.ui.court.rememberPlaybackState
import com.basketplaybook.ui.list.stepsLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: ViewerViewModel = viewModel(factory = AppViewModelFactory.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.reload() }
    val ready = state as? ViewerUiState.Ready

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wstecz") }
                },
                title = { Text(ready?.play?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (ready != null) {
                        IconButton(onClick = { onEdit(ready.play.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edytuj")
                        }
                    }
                },
            )
        },
    ) { padding ->
        when (val s = state) {
            ViewerUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            ViewerUiState.NotFound -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { Text("Nie znaleziono zagrywki") }
            is ViewerUiState.Ready -> {
                val play = s.play.data
                val playback = rememberPlaybackState()
                LaunchedEffect(s.play.id, s.play.updatedAt) {
                    playback.time = 0f
                    playback.playing = play.steps.isNotEmpty()
                }
                PlaybackDriver(playback, play.steps.size)
                Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
                    CourtView(
                        play = play,
                        positions = playbackPositions(play, playback.time),
                        paths = playbackPaths(play, playback.time),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    PlaybackControls(playback, play.steps.size)
                    Text(
                        "${stepsLabel(play.steps.size)} · ${play.players.size} zawodników",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}
