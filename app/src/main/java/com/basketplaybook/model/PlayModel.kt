package com.basketplaybook.model

import kotlinx.serialization.Serializable
import kotlin.math.hypot

/** Punkt na boisku w metrach. x: 0..15 (szerokość), y: 0..14 (od linii końcowej do linii środkowej). */
@Serializable
data class Point(val x: Float, val y: Float) {
    operator fun plus(o: Point) = Point(x + o.x, y + o.y)
    operator fun minus(o: Point) = Point(x - o.x, y - o.y)
    operator fun times(f: Float) = Point(x * f, y * f)
    fun distanceTo(o: Point): Float = hypot(x - o.x, y - o.y)
}

@Serializable
enum class TokenType { OFFENSE, DEFENSE, BALL }

/** Element na boisku: zawodnik ataku, obrony lub piłka. */
@Serializable
data class Token(val id: String, val type: TokenType, val label: String)

/**
 * Pojedynczy ruch nagrany jednym przeciągnięciem palca.
 * [receiverId] ma sens tylko dla piłki – zawodnik, który złapał piłkę na końcu ruchu.
 */
@Serializable
data class Move(val tokenId: String, val path: List<Point>, val receiverId: String? = null)

/** Krok zagrywki – wszystkie ruchy w kroku są odtwarzane jednocześnie. */
@Serializable
data class Step(val moves: List<Move> = emptyList())

/** Pełny zapis zagrywki: zawodnicy, ustawienie początkowe i kolejne kroki. */
@Serializable
data class PlayData(
    val tokens: List<Token> = emptyList(),
    val initialPositions: Map<String, Point> = emptyMap(),
    val initialBallHolder: String? = null,
    val steps: List<Step> = emptyList(),
) {
    val ball: Token? get() = tokens.firstOrNull { it.type == TokenType.BALL }
    val players: List<Token> get() = tokens.filter { it.type != TokenType.BALL }
    fun token(id: String): Token? = tokens.firstOrNull { it.id == id }
}

/** Zapisana zagrywka. */
data class Play(
    val id: Long = 0,
    val name: String,
    val data: PlayData,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
