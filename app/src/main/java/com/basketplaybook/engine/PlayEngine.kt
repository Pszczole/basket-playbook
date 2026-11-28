package com.basketplaybook.engine

import com.basketplaybook.model.Court
import com.basketplaybook.model.Move
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.Point

/**
 * Stan boiska w danym momencie.
 * [positions] – pozycje zawodników; [ballFree] – pozycja piłki, gdy nikt jej nie trzyma.
 */
data class BoardState(
    val positions: Map<String, Point>,
    val ballFree: Point?,
    val ballHolder: String?,
) {
    /** Efektywna pozycja piłki (przy zawodniku, który ją trzyma, albo wolna). */
    fun ballPosition(): Point? {
        val holderPos = ballHolder?.let { positions[it] }
        return if (holderPos != null) holderPos + Court.BALL_OFFSET else ballFree
    }

    /** Pozycje wszystkich elementów, łącznie z piłką pod kluczem [ballId]. */
    fun allPositions(ballId: String?): Map<String, Point> {
        val ball = ballPosition()
        return if (ballId != null && ball != null) positions + (ballId to ball) else positions
    }
}

/** Logika odtwarzania zagrywki – czysty Kotlin, bez zależności od Androida. */
object PlayEngine {

    fun initialState(play: PlayData): BoardState {
        val ballId = play.ball?.id
        val players = play.players.mapNotNull { t -> play.initialPositions[t.id]?.let { t.id to it } }.toMap()
        val holder = play.initialBallHolder?.takeIf { ballId != null && it in players }
        return BoardState(players, ballId?.let { play.initialPositions[it] }, holder)
    }

    /** Stan po wykonaniu kroków 0 until [stepCount]. */
    fun stateAfterSteps(play: PlayData, stepCount: Int): BoardState {
        var state = initialState(play)
        val ballId = play.ball?.id
        for (i in 0 until stepCount.coerceAtMost(play.steps.size)) {
            val positions = state.positions.toMutableMap()
            var ballFree = state.ballFree
            var holder = state.ballHolder
            for (move in play.steps[i].moves) {
                if (move.path.isEmpty()) continue
                if (move.tokenId == ballId) {
                    val receiver = move.receiverId?.takeIf { it in positions }
                    if (receiver != null) holder = receiver else { holder = null; ballFree = move.path.last() }
                } else if (move.tokenId in positions) {
                    positions[move.tokenId] = move.path.last()
                }
            }
            state = BoardState(positions, ballFree, holder)
        }
        return state
    }

    fun finalState(play: PlayData): BoardState = stateAfterSteps(play, play.steps.size)

    /** Połączone ścieżki zawodników w kroku (zawodnik przesuwany kilka razy = jedna ścieżka). Bez piłki. */
    fun stepPaths(play: PlayData, stepIndex: Int): Map<String, List<Point>> {
        val ballId = play.ball?.id
        return play.steps[stepIndex].moves.filter { it.tokenId != ballId }.groupBy { it.tokenId }
            .mapValues { (_, moves) -> PathMath.concat(moves.map { it.path }) }
            .filterValues { it.isNotEmpty() }
    }

    /** Podania w kroku, w kolejności nagrania. */
    fun stepPasses(play: PlayData, stepIndex: Int): List<Move> {
        val ballId = play.ball?.id ?: return emptyList()
        return play.steps[stepIndex].moves.filter { it.tokenId == ballId && it.path.isNotEmpty() }
    }

    /**
     * Pozycje wszystkich elementów (z piłką) w kroku [stepIndex] przy postępie [fraction] (0..1).
     *
     * Zawodnicy poruszają się jednocześnie przez cały krok. Jeśli w kroku jest kilka podań,
     * czas kroku dzielony jest po równo i podania wykonywane są po kolei – piłka zawsze leci
     * od aktualnej pozycji podającego do aktualnej pozycji łapiącego.
     */
    fun positionsInStep(play: PlayData, stepIndex: Int, fraction: Float): Map<String, Point> {
        val start = stateAfterSteps(play, stepIndex)
        val ballId = play.ball?.id
        if (stepIndex !in play.steps.indices) return start.allPositions(ballId)
        val f = fraction.coerceIn(0f, 1f)
        val paths = stepPaths(play, stepIndex)

        val players = start.positions.mapValues { (id, pos) ->
            paths[id]?.let { PathMath.pointAt(it, f) } ?: pos
        }
        if (ballId == null) return players

        fun held(holder: String?, fallback: Point?): Point? =
            holder?.let { players[it] }?.plus(Court.BALL_OFFSET) ?: fallback

        val passes = stepPasses(play, stepIndex)
        val ball: Point? = if (passes.isEmpty()) {
            held(start.ballHolder, start.ballFree)
        } else {
            val k = passes.size
            val index = (f * k).toInt().coerceAtMost(k - 1)
            val local = f * k - index
            // Kto ma piłkę przed podaniem [index].
            var holder = start.ballHolder
            var free = start.ballFree
            for (j in 0 until index) {
                val r = passes[j].receiverId?.takeIf { it in players }
                holder = r
                if (r == null) free = passes[j].path.last()
            }
            val pass = passes[index]
            val from = held(holder, free) ?: pass.path.first()
            val to = held(pass.receiverId?.takeIf { it in players }, pass.path.last()) ?: pass.path.last()
            from + (to - from) * local
        }
        return if (ball != null) players + (ballId to ball) else players
    }

    /**
     * Pozycje w czasie [time] wyrażonym w krokach (0..steps.size), np. 1.5 = połowa drugiego kroku.
     */
    fun positionsAt(play: PlayData, time: Float): Map<String, Point> {
        val steps = play.steps.size
        if (steps == 0) return initialState(play).allPositions(play.ball?.id)
        val t = time.coerceIn(0f, steps.toFloat())
        val index = t.toInt().coerceAtMost(steps - 1)
        return positionsInStep(play, index, t - index)
    }
}
