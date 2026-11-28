package com.basketplaybook.engine

import com.basketplaybook.model.Court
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
            val step = play.steps[i]
            val positions = state.positions.toMutableMap()
            var ballFree = state.ballFree
            var holder = state.ballHolder
            for (move in step.moves) {
                if (move.path.isEmpty()) continue
                if (move.tokenId == ballId) {
                    ballFree = move.path.last()
                    holder = move.receiverId?.takeIf { it in positions }
                } else if (move.tokenId in positions) {
                    positions[move.tokenId] = move.path.last()
                }
            }
            state = BoardState(positions, ballFree, holder)
        }
        return state
    }

    fun finalState(play: PlayData): BoardState = stateAfterSteps(play, play.steps.size)

    /** Ścieżki każdego elementu w kroku (połączone, jeśli element był przesuwany kilka razy). */
    fun stepPaths(play: PlayData, stepIndex: Int): Map<String, List<Point>> =
        play.steps[stepIndex].moves.groupBy { it.tokenId }
            .mapValues { (_, moves) -> PathMath.concat(moves.map { it.path }) }
            .filterValues { it.isNotEmpty() }

    /**
     * Pozycje wszystkich elementów (z piłką) w kroku [stepIndex] przy postępie [fraction] (0..1).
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

        val ballPath = paths[ballId]
        val ball: Point? = if (ballPath != null) {
            val receiver = play.steps[stepIndex].moves.last { it.tokenId == ballId }.receiverId
            val raw = PathMath.pointAt(ballPath, f)
            val startAnchor = start.ballHolder?.let { players[it] }?.plus(Court.BALL_OFFSET) ?: ballPath.first()
            val endAnchor = receiver?.let { players[it] }?.plus(Court.BALL_OFFSET) ?: ballPath.last()
            // Płynne „przyklejenie” piłki do podającego na starcie i do łapiącego na końcu.
            raw + (startAnchor - ballPath.first()) * (1f - f) + (endAnchor - ballPath.last()) * f
        } else {
            start.ballHolder?.let { players[it] }?.plus(Court.BALL_OFFSET) ?: start.ballFree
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
