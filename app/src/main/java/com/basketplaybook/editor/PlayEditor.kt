package com.basketplaybook.editor

import com.basketplaybook.engine.PathMath
import com.basketplaybook.engine.PlayEngine
import com.basketplaybook.model.Court
import com.basketplaybook.model.Move
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.PlayerLabel
import com.basketplaybook.model.Point
import com.basketplaybook.model.Step
import com.basketplaybook.model.Token
import com.basketplaybook.model.TokenType

/**
 * Operacje edycji zagrywki (czyste funkcje: PlayData -> PlayData).
 *
 * Tryby:
 *  - brak kroków ⇒ „Ustawienie”: przeciąganie zmienia pozycje startowe,
 *  - są kroki ⇒ przeciąganie nagrywa ruch w ostatnim kroku.
 */
object PlayEditor {
    const val MAX_PER_TEAM = 5
    const val MAX_PLAYERS = 10
    const val BALL_ID = "ball"

    /** Odległość (m) środka zawodnika od piłki, przy której piłka „przykleja się” do zawodnika. */
    const val CATCH_DISTANCE = 1.3f

    /** Minimalny odstęp punktów zapisywanej ścieżki (m). */
    const val PATH_RESOLUTION = 0.12f

    /** Minimalna długość ruchu (m), żeby został zapisany. */
    const val MIN_MOVE_LENGTH = 0.25f

    private val offenseSpots = listOf(
        Point(7.5f, 9.0f), Point(2.2f, 6.0f), Point(12.8f, 6.0f), Point(1.3f, 1.2f), Point(13.7f, 1.2f),
    )
    private val defenseSpots = listOf(
        Point(7.5f, 7.6f), Point(3.3f, 5.0f), Point(11.7f, 5.0f), Point(2.4f, 1.9f), Point(12.6f, 1.9f),
    )

    fun isSetupMode(play: PlayData) = play.steps.isEmpty()

    fun count(play: PlayData, type: TokenType) = play.tokens.count { it.type == type }

    fun canAdd(play: PlayData, type: TokenType): Boolean = when (type) {
        TokenType.BALL -> play.ball == null
        else -> count(play, type) < MAX_PER_TEAM && play.players.size < MAX_PLAYERS
    }

    /** Dodaje zawodnika/piłkę. Nowy zawodnik dostaje pierwszy wolny numer 1–5 i domyślną pozycję. */
    fun addToken(play: PlayData, type: TokenType): PlayData {
        if (!canAdd(play, type)) return play
        if (type == TokenType.BALL) {
            val holder = play.tokens.firstOrNull { it.type == TokenType.OFFENSE }?.id
            val pos = holder?.let { PlayEngine.finalState(play).positions[it] }?.plus(Court.BALL_OFFSET)
                ?: Point(Court.CENTER_X, 10f)
            return play.copy(
                tokens = play.tokens + Token(BALL_ID, TokenType.BALL, ""),
                initialPositions = play.initialPositions + (BALL_ID to pos),
                // Piłka startowo przy pierwszym zawodniku ataku tylko w trybie ustawienia.
                initialBallHolder = if (isSetupMode(play)) holder else null,
            )
        }
        val sameTeam = play.tokens.filter { it.type == type }
        val usedLabels = sameTeam.map { it.label }.toSet()
        val label = (1..99).first { it.toString() !in usedLabels }.toString()
        val spots = if (type == TokenType.OFFENSE) offenseSpots else defenseSpots
        val occupied = PlayEngine.finalState(play).positions.values
        val pos = spots.firstOrNull { s -> occupied.none { it.distanceTo(s) < 0.5f } } ?: spots[sameTeam.size % spots.size]
        val prefix = if (type == TokenType.OFFENSE) "o" else "d"
        val id = generateSequence(1) { it + 1 }.map { "$prefix$it" }.first { play.token(it) == null }
        return play.copy(
            tokens = play.tokens + Token(id, type, label),
            initialPositions = play.initialPositions + (id to pos),
        )
    }

    /** Usuwa element wraz z jego ruchami (i przypisaniem piłki). */
    fun removeToken(play: PlayData, id: String): PlayData {
        if (play.token(id) == null) return play
        val steps = play.steps.map { step ->
            Step(step.moves.filter { it.tokenId != id }.map { if (it.receiverId == id) it.copy(receiverId = null) else it })
        }
        return play.copy(
            tokens = play.tokens.filter { it.id != id },
            initialPositions = play.initialPositions - id,
            initialBallHolder = play.initialBallHolder.takeIf { it != id && id != BALL_ID },
            steps = steps,
        )
    }

    fun setLabel(play: PlayData, id: String, label: String): PlayData {
        val token = play.token(id) ?: return play
        if (token.type == TokenType.BALL || !PlayerLabel.isValid(label)) return play
        return play.copy(tokens = play.tokens.map { if (it.id == id) it.copy(label = label) else it })
    }

    /** Czy etykieta jest już zajęta w tej samej drużynie (przez inny element). */
    fun isLabelTaken(play: PlayData, id: String, label: String): Boolean {
        val type = play.token(id)?.type ?: return false
        return play.tokens.any { it.id != id && it.type == type && it.label == label }
    }

    /** Nowy krok można dodać, gdy ostatni krok nie jest pusty. Liczba kroków nie jest ograniczona. */
    fun canAddStep(play: PlayData): Boolean =
        play.steps.isEmpty() || play.steps.last().moves.isNotEmpty()

    fun addStep(play: PlayData): PlayData =
        if (canAddStep(play)) play.copy(steps = play.steps + Step()) else play

    fun removeLastStep(play: PlayData): PlayData =
        if (play.steps.isEmpty()) play else play.copy(steps = play.steps.dropLast(1))

    /** Najbliższy zawodnik w promieniu [CATCH_DISTANCE] od punktu (do łapania piłki). */
    fun findReceiver(positions: Map<String, Point>, at: Point, exclude: String? = null): String? =
        positions.filterKeys { it != exclude }
            .mapValues { it.value.distanceTo(at) }
            .filterValues { it <= CATCH_DISTANCE }
            .minByOrNull { it.value }?.key

    /**
     * Zatwierdza przeciągnięcie elementu [id] po ścieżce [rawPath] (pierwszy punkt = pozycja startowa).
     * W trybie ustawienia zmienia pozycję startową, w przeciwnym razie dodaje ruch do ostatniego kroku.
     */
    fun commitDrag(play: PlayData, id: String, rawPath: List<Point>): PlayData {
        val token = play.token(id) ?: return play
        if (rawPath.isEmpty()) return play
        val path = PathMath.simplify(rawPath.map(Court::clamp), PATH_RESOLUTION)
        val end = path.last()
        val current = PlayEngine.finalState(play)
        val isBall = token.type == TokenType.BALL

        if (isSetupMode(play)) {
            if (isBall) {
                val receiver = findReceiver(current.positions, end)
                return play.copy(
                    initialPositions = play.initialPositions + (id to end),
                    initialBallHolder = receiver,
                )
            }
            return play.copy(initialPositions = play.initialPositions + (id to end))
        }

        if (PathMath.length(path) < MIN_MOVE_LENGTH) return play
        val move = if (isBall) {
            val receiver = findReceiver(current.positions, end)
            Move(id, path, receiver)
        } else {
            Move(id, path)
        }
        val last = play.steps.last()
        return play.copy(steps = play.steps.dropLast(1) + last.copy(moves = last.moves + move))
    }

    /** Pozycje wszystkich elementów (z piłką) w aktualnym stanie edycji. */
    fun currentPositions(play: PlayData): Map<String, Point> =
        PlayEngine.finalState(play).allPositions(play.ball?.id)

    /** Pozycje podczas przeciągania: element [id] w punkcie [at], piłka podąża za trzymającym. */
    fun positionsWhileDragging(play: PlayData, id: String, at: Point): Map<String, Point> {
        val state = PlayEngine.finalState(play)
        val ballId = play.ball?.id
        return if (id == ballId) {
            state.allPositions(ballId) + (id to at)
        } else {
            state.copy(positions = state.positions + (id to at)).allPositions(ballId)
        }
    }
}
