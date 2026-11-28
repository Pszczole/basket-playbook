package com.basketplaybook.ui.court

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.basketplaybook.engine.PlayEngine
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.Point
import com.basketplaybook.model.TokenType
import kotlin.math.ceil
import kotlin.math.floor

/** Czas trwania jednego kroku przy prędkości 1x. */
const val STEP_SECONDS = 1.6f

@Stable
class PlaybackState(initialTime: Float = 0f) {
    /** Czas w krokach (0..liczba kroków). */
    var time by mutableFloatStateOf(initialTime)
    var playing by mutableStateOf(false)
    var speed by mutableFloatStateOf(1f)
}

@Composable
fun rememberPlaybackState(): PlaybackState = remember { PlaybackState() }

/** Napędza animację, dopóki [PlaybackState.playing] jest true. */
@Composable
fun PlaybackDriver(state: PlaybackState, totalSteps: Int) {
    LaunchedEffect(state.playing, totalSteps) {
        if (!state.playing) return@LaunchedEffect
        if (totalSteps == 0) {
            state.playing = false
            return@LaunchedEffect
        }
        if (state.time >= totalSteps) state.time = 0f
        var last = withFrameNanos { it }
        while (state.playing) {
            withFrameNanos { now ->
                val dt = (now - last) / 1_000_000_000f
                last = now
                val next = state.time + dt * state.speed / STEP_SECONDS
                if (next >= totalSteps) {
                    state.time = totalSteps.toFloat()
                    state.playing = false
                } else {
                    state.time = next
                }
            }
        }
    }
}

private fun easeInOut(f: Float): Float = if (f < 0.5f) 2 * f * f else 1 - (-2 * f + 2).let { it * it } / 2

/** Pozycje do wyświetlenia w czasie [time] (z wygładzeniem ruchu na początku i końcu kroku). */
fun playbackPositions(play: PlayData, time: Float): Map<String, Point> {
    val steps = play.steps.size
    if (steps == 0) return PlayEngine.positionsAt(play, 0f)
    val t = time.coerceIn(0f, steps.toFloat())
    val index = floor(t).toInt().coerceAtMost(steps - 1)
    return PlayEngine.positionsInStep(play, index, easeInOut(t - index))
}

/** Ścieżki kroku odtwarzanego w czasie [time]. */
fun playbackPaths(play: PlayData, time: Float): List<PathDrawing> {
    val steps = play.steps.size
    if (steps == 0) return emptyList()
    val index = floor(time.coerceIn(0f, steps.toFloat())).toInt().coerceAtMost(steps - 1)
    return stepPathDrawings(play, index)
}

/** Ścieżki zawodników i podania (każde osobno, jako odcinek) w kroku [index]. */
fun stepPathDrawings(play: PlayData, index: Int): List<PathDrawing> {
    if (index !in play.steps.indices) return emptyList()
    val players = PlayEngine.stepPaths(play, index).mapNotNull { (id, pts) -> play.token(id)?.let { PathDrawing(it.type, pts) } }
    val passes = PlayEngine.stepPasses(play, index).map { PathDrawing(TokenType.BALL, it.path) }
    return players + passes
}

@Composable
fun PlaybackControls(state: PlaybackState, totalSteps: Int, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val currentStep = if (totalSteps == 0) 0 else (floor(state.time).toInt() + 1).coerceAtMost(totalSteps)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (totalSteps == 0) "Brak kroków" else "Krok $currentStep z $totalSteps",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).testTag("stepLabel"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(0.5f, 1f, 2f).forEach { s ->
                    FilterChip(
                        selected = state.speed == s,
                        onClick = { state.speed = s },
                        label = { Text(if (s == 0.5f) "0.5x" else "${s.toInt()}x") },
                    )
                }
            }
        }
        Slider(
            value = state.time,
            onValueChange = { state.playing = false; state.time = it },
            valueRange = 0f..maxOf(totalSteps, 1).toFloat(),
            enabled = totalSteps > 0,
            modifier = Modifier.testTag("timeline"),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { state.playing = false; state.time = 0f }, enabled = totalSteps > 0) {
                Icon(Icons.Filled.Replay, contentDescription = "Od początku")
            }
            IconButton(
                onClick = { state.playing = false; state.time = (ceil(state.time) - 1f).coerceAtLeast(0f) },
                enabled = totalSteps > 0,
            ) { Icon(Icons.Filled.SkipPrevious, contentDescription = "Poprzedni krok") }
            FilledIconButton(
                onClick = { state.playing = !state.playing },
                enabled = totalSteps > 0,
                modifier = Modifier.size(56.dp).testTag("playPause"),
            ) {
                Icon(
                    if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.playing) "Pauza" else "Odtwórz",
                )
            }
            IconButton(
                onClick = { state.playing = false; state.time = (floor(state.time) + 1f).coerceAtMost(totalSteps.toFloat()) },
                enabled = totalSteps > 0,
            ) { Icon(Icons.Filled.SkipNext, contentDescription = "Następny krok") }
        }
    }
}
