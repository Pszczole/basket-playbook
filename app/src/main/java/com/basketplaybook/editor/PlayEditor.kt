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
 *
 * Piłka jest zawsze przypisana do jednego z zawodników: nie można jej usunąć,
 * a przeciągnięcie piłki jest podaniem do zawodnika, przy którym ją upuszczono.
 */
object PlayEditor {
    const val MAX_PER_TEAM = 5
    const val MAX_PLAYERS = 10
    const val BALL_ID = "ball"

    /** Odległość (m) od środka zawodnika, w której upuszczona piłka trafia do niego. */
    const val CATCH_DISTANCE = 1.8f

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

    /** Można dodawać tylko zawodników – piłka jest w każdej zagrywce. */
    fun canAdd(play: PlayData, type: TokenType): Boolean =
        type != TokenType.BALL && count(play, type) < MAX_PER_TEAM && play.players.size < MAX_PLAYERS

    /** Dodaje zawodnika z pierwszym wolnym numerem i domyślną pozycją. */
    fun addToken(play: PlayData, type: TokenType): PlayData {
        if (!canAdd(play, type)) return play
        val sameTeam = play.tokens.filter { it.type == type }
        val usedLabels = sameTeam.map { it.label }.toSet()
        val label = (1..99).first { it.toString() !in usedLabels }.toString()
        val spots = if (type == TokenType.OFFENSE) offenseSpots else defenseSpots
        val occupied = PlayEngine.finalState(play).positions.values
        val pos = spots.firstOrNull { s -> occupied.none { it.distanceTo(s) < 0.5f } } ?: spots[sameTeam.size % spots.size]
        val prefix = if (type == TokenType.OFFENSE) "o" else "d"
        val id = generateSequence(1) { it + 1 }.map { "$prefix$it" }.first { play.token(it) == null }
        return ensureBall(
            play.copy(
                tokens = play.tokens + Token(id, type, label),
                initialPositions = play.initialPositions + (id to pos),
            ),
        )
    }

    /**
     * Gwarantuje, że zagrywka z zawodnikami ma piłkę, a piłka ma właściciela
     * (także w każdym podaniu). Naprawia też zagrywki zapisane starszą wersją aplikacji.
     */
    fun ensureBall(play: PlayData): PlayData {
        if (play.players.isEmpty()) return play
        var d = play
        if (d.ball == null) {
            d = d.copy(tokens = d.tokens + Token(BALL_ID, TokenType.BALL, ""))
        }
        val ballId = d.ball!!.id
        if (d.initialBallHolder == null || d.players.none { it.id == d.initialBallHolder }) {
            val initial = PlayEngine.initialState(d)
            val near = d.initialPositions[ballId]?.let { nearestPlayer(initial.positions, it) }
            val holder = near ?: d.players.firstOrNull { it.type == TokenType.OFFENSE }?.id ?: d.players.first().id
            d = d.copy(initialBallHolder = holder)
        }
        // Podania bez odbiorcy -> do najbliższego zawodnika w danym momencie.
        if (d.steps.any { s -> s.moves.any { it.tokenId == ballId && (it.receiverId == null || d.token(it.receiverId) == null) } }) {
            val steps = d.steps.toMutableList()
            for (i in steps.indices) {
                val moves = steps[i].moves.toMutableList()
                for (m in moves.indices) {
                    val mv = moves[m]
                    if (mv.tokenId != ballId || (mv.receiverId != null && d.token(mv.receiverId) != null)) continue
                    val partial = d.copy(steps = steps.take(i) + Step(moves.take(m)))
                    val positions = PlayEngine.finalState(partial).positions
                    moves[m] = mv.copy(receiverId = nearestPlayer(positions, mv.path.last()))
                }
                steps[i] = Step(moves)
            }
            d = d.copy(steps = steps)
        }
        return d
    }

    private fun nearestPlayer(positions: Map<String, Point>, at: Point): String? =
        positions.minByOrNull { it.value.distanceTo(at) }?.key

    /** Czy element można usunąć: piłki nie, ostatniego zawodnika też nie (piłka musi mieć właściciela). */
    fun canRemove(play: PlayData, id: String): Boolean {
        val token = play.token(id) ?: return false
        return token.type != TokenType.BALL && play.players.size > 1
    }

    /** Usuwa zawodnika wraz z jego ruchami. Podania do niego są usuwane, a piłka startowa przechodzi na innego. */
    fun removeToken(play: PlayData, id: String): PlayData {
        if (!canRemove(play, id)) return play
        val ballId = play.ball?.id
        val steps = play.steps.map { step ->
            Step(step.moves.filter { it.tokenId != id && !(it.tokenId == ballId && it.receiverId == id) })
        }
        var d = play.copy(
            tokens = play.tokens.filter { it.id != id },
            initialPositions = play.initialPositions - id,
            steps = steps,
        )
        if (play.initialBallHolder == id) {
            val holderPos = play.initialPositions[id]
            val others = PlayEngine.initialState(d).positions
            d = d.copy(initialBallHolder = holderPos?.let { nearestPlayer(others, it) } ?: d.players.first().id)
        }
        return ensureBall(d)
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

    /**
     * Zawodnik, który złapie piłkę upuszczoną w punkcie [at] (najbliższy w promieniu [CATCH_DISTANCE]).
     * Null, gdy nikt nie stoi w pobliżu albo najbliżej jest obecny właściciel piłki.
     */
    fun findReceiver(play: PlayData, at: Point): String? {
        val state = PlayEngine.finalState(play)
        return state.positions
            .mapValues { it.value.distanceTo(at) }
            .filterValues { it <= CATCH_DISTANCE }
            .minByOrNull { it.value }?.key
            ?.takeIf { it != state.ballHolder }
    }

    /**
     * Zatwierdza przeciągnięcie elementu [id] po ścieżce [rawPath] (pierwszy punkt = pozycja startowa).
     * W trybie ustawienia zmienia pozycję startową, w przeciwnym razie dodaje ruch do ostatniego kroku.
     * Piłka upuszczona z dala od zawodników wraca do właściciela (zagrywka się nie zmienia).
     */
    fun commitDrag(play: PlayData, id: String, rawPath: List<Point>): PlayData {
        val token = play.token(id) ?: return play
        if (rawPath.isEmpty()) return play
        val path = PathMath.simplify(rawPath.map(Court::clamp), PATH_RESOLUTION)
        val end = path.last()

        if (token.type == TokenType.BALL) {
            val receiver = findReceiver(play, end) ?: return play
            if (isSetupMode(play)) return play.copy(initialBallHolder = receiver)
            val state = PlayEngine.finalState(play)
            val from = state.ballPosition() ?: path.first()
            val to = state.positions.getValue(receiver) + Court.BALL_OFFSET
            val last = play.steps.last()
            return play.copy(steps = play.steps.dropLast(1) + last.copy(moves = last.moves + Move(id, listOf(from, to), receiver)))
        }

        if (isSetupMode(play)) return play.copy(initialPositions = play.initialPositions + (id to end))
        if (PathMath.length(path) < MIN_MOVE_LENGTH) return play
        val last = play.steps.last()
        return play.copy(steps = play.steps.dropLast(1) + last.copy(moves = last.moves + Move(id, path)))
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
