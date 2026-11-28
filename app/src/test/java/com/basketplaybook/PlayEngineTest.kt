package com.basketplaybook

import com.basketplaybook.engine.PlayEngine
import com.basketplaybook.model.Court
import com.basketplaybook.model.Move
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.Point
import com.basketplaybook.model.Step
import com.basketplaybook.model.Token
import com.basketplaybook.model.TokenType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayEngineTest {
    private val eps = 1e-4f

    private fun assertPoint(expected: Point, actual: Point?) {
        requireNotNull(actual)
        assertEquals("x", expected.x, actual.x, eps)
        assertEquals("y", expected.y, actual.y, eps)
    }

    private val a1 = Point(2f, 2f)
    private val a2 = Point(10f, 2f)
    private val d1 = Point(4f, 4f)

    /** Dwóch atakujących, obrońca i piłka u o1. Krok 1: o1 biegnie, d1 goni. Krok 2: podanie do o2. */
    private val play = PlayData(
        tokens = listOf(
            Token("o1", TokenType.OFFENSE, "1"),
            Token("o2", TokenType.OFFENSE, "2"),
            Token("d1", TokenType.DEFENSE, "1"),
            Token("ball", TokenType.BALL, ""),
        ),
        initialPositions = mapOf("o1" to a1, "o2" to a2, "d1" to d1, "ball" to a1 + Court.BALL_OFFSET),
        initialBallHolder = "o1",
        steps = listOf(
            Step(listOf(
                Move("o1", listOf(a1, Point(2f, 6f))),
                Move("d1", listOf(d1, Point(4f, 8f))),
            )),
            Step(listOf(
                Move("ball", listOf(Point(2f, 6f) + Court.BALL_OFFSET, a2 + Court.BALL_OFFSET), receiverId = "o2"),
            )),
        ),
    )

    @Test fun initialStateUsesInitialPositions() {
        val s = PlayEngine.initialState(play)
        assertEquals(a1, s.positions["o1"])
        assertEquals("o1", s.ballHolder)
        assertPoint(a1 + Court.BALL_OFFSET, s.ballPosition())
    }

    @Test fun stateAfterStepsAppliesMovesAndPasses() {
        val s1 = PlayEngine.stateAfterSteps(play, 1)
        assertEquals(Point(2f, 6f), s1.positions["o1"])
        assertEquals(Point(4f, 8f), s1.positions["d1"])
        assertEquals("o1", s1.ballHolder)
        val s2 = PlayEngine.finalState(play)
        assertEquals("o2", s2.ballHolder)
        assertPoint(a2 + Court.BALL_OFFSET, s2.ballPosition())
    }

    @Test fun movesInStepAreSimultaneous() {
        val mid = PlayEngine.positionsInStep(play, 0, 0.5f)
        assertPoint(Point(2f, 4f), mid["o1"])
        assertPoint(Point(4f, 6f), mid["d1"])
        assertPoint(a2, mid["o2"]) // nie rusza się
    }

    @Test fun ballFollowsHolderDuringDribble() {
        val mid = PlayEngine.positionsInStep(play, 0, 0.25f)
        assertPoint(mid.getValue("o1") + Court.BALL_OFFSET, mid["ball"])
    }

    @Test fun passStartsAtPasserAndEndsAtReceiver() {
        val start = PlayEngine.positionsInStep(play, 1, 0f)
        assertPoint(Point(2f, 6f) + Court.BALL_OFFSET, start["ball"])
        val end = PlayEngine.positionsInStep(play, 1, 1f)
        assertPoint(a2 + Court.BALL_OFFSET, end["ball"])
        val mid = PlayEngine.positionsInStep(play, 1, 0.5f)
        assertPoint(Point(6f, 4f) + Court.BALL_OFFSET, mid["ball"])
    }

    @Test fun passToMovingReceiverLandsOnReceiver() {
        // o2 wybiega w tym samym kroku, w którym leci do niego piłka.
        val cut = Point(10f, 6f)
        val p = play.copy(steps = listOf(Step(listOf(
            Move("o2", listOf(a2, cut)),
            Move("ball", listOf(a1 + Court.BALL_OFFSET, cut + Court.BALL_OFFSET), receiverId = "o2"),
        ))))
        for (f in listOf(0f, 0.3f, 0.7f, 1f)) {
            val pos = PlayEngine.positionsInStep(p, 0, f)
            if (f == 0f) assertPoint(a1 + Court.BALL_OFFSET, pos["ball"])
            if (f == 1f) assertPoint(cut + Court.BALL_OFFSET, pos["ball"])
        }
    }

    @Test fun positionsAtTimeIsContinuousAcrossSteps() {
        val endOfFirst = PlayEngine.positionsAt(play, 0.9999f)
        val startOfSecond = PlayEngine.positionsAt(play, 1f)
        for (id in listOf("o1", "o2", "d1", "ball")) {
            val a = endOfFirst.getValue(id)
            val b = startOfSecond.getValue(id)
            assertEquals(id, 0f, a.distanceTo(b), 0.01f)
        }
        assertEquals(PlayEngine.finalState(play).allPositions("ball"), PlayEngine.positionsAt(play, 99f).mapValues { it.value })
    }

    @Test fun playWithoutStepsShowsInitialPositions() {
        val p = play.copy(steps = emptyList())
        assertEquals(PlayEngine.initialState(p).allPositions("ball"), PlayEngine.positionsAt(p, 3f))
    }

    @Test fun twoPassesInOneStepAreSequential() {
        val o3 = Point(13f, 8f)
        val p = play.copy(
            tokens = play.tokens + Token("o3", TokenType.OFFENSE, "3"),
            initialPositions = play.initialPositions + ("o3" to o3),
            steps = listOf(Step(listOf(
                Move("ball", listOf(a1 + Court.BALL_OFFSET, a2 + Court.BALL_OFFSET), receiverId = "o2"),
                Move("ball", listOf(a2 + Court.BALL_OFFSET, o3 + Court.BALL_OFFSET), receiverId = "o3"),
            ))),
        )
        assertPoint(a1 + Court.BALL_OFFSET, PlayEngine.positionsInStep(p, 0, 0f)["ball"])
        assertPoint(Point(6f, 2f) + Court.BALL_OFFSET, PlayEngine.positionsInStep(p, 0, 0.25f)["ball"])
        assertPoint(a2 + Court.BALL_OFFSET, PlayEngine.positionsInStep(p, 0, 0.5f)["ball"])
        assertPoint(o3 + Court.BALL_OFFSET, PlayEngine.positionsInStep(p, 0, 1f)["ball"])
        assertEquals("o3", PlayEngine.finalState(p).ballHolder)
    }

    @Test fun passAfterDribbleFollowsBothPlayers() {
        // o1 kozłuje w górę, a w tym samym kroku podaje do o2 – piłka leci od biegnącego o1.
        val p = play.copy(steps = listOf(Step(listOf(
            Move("o1", listOf(a1, Point(2f, 6f))),
            Move("ball", listOf(Point(2f, 6f) + Court.BALL_OFFSET, a2 + Court.BALL_OFFSET), receiverId = "o2"),
        ))))
        assertPoint(a1 + Court.BALL_OFFSET, PlayEngine.positionsInStep(p, 0, 0f)["ball"])
        assertPoint(a2 + Court.BALL_OFFSET, PlayEngine.positionsInStep(p, 0, 1f)["ball"])
        val mid = PlayEngine.positionsInStep(p, 0, 0.5f)
        val expected = (Point(2f, 4f) + a2) * 0.5f + Court.BALL_OFFSET
        assertPoint(expected, mid["ball"])
    }

    @Test fun looseBallStaysWhereDropped() {
        val spot = Point(7f, 12f)
        val p = play.copy(steps = listOf(Step(listOf(Move("ball", listOf(a1 + Court.BALL_OFFSET, spot))))))
        val s = PlayEngine.finalState(p)
        assertNull(s.ballHolder)
        assertEquals(spot, s.ballPosition())
    }
}
