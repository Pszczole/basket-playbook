package com.basketplaybook

import com.basketplaybook.editor.PlayEditor
import com.basketplaybook.engine.PlayEngine
import com.basketplaybook.model.Court
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.PlayerLabel
import com.basketplaybook.model.Point
import com.basketplaybook.model.TokenType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayEditorTest {

    private fun full(): PlayData {
        var d = PlayData()
        repeat(5) { d = PlayEditor.addToken(d, TokenType.OFFENSE) }
        repeat(5) { d = PlayEditor.addToken(d, TokenType.DEFENSE) }
        return PlayEditor.addToken(d, TokenType.BALL)
    }

    @Test fun maxFivePerTeamAndTenPlayers() {
        var d = full()
        assertEquals(10, d.players.size)
        assertFalse(PlayEditor.canAdd(d, TokenType.OFFENSE))
        assertFalse(PlayEditor.canAdd(d, TokenType.DEFENSE))
        assertFalse(PlayEditor.canAdd(d, TokenType.BALL))
        d = PlayEditor.addToken(d, TokenType.OFFENSE)
        assertEquals(10, d.players.size)
    }

    @Test fun newPlayersGetUniqueLabelsAndPositions() {
        val d = full()
        val off = d.tokens.filter { it.type == TokenType.OFFENSE }.map { it.label }
        assertEquals(listOf("1", "2", "3", "4", "5"), off)
        assertEquals(d.tokens.size, d.tokens.map { it.id }.toSet().size)
        val pos = d.players.map { d.initialPositions.getValue(it.id) }
        assertEquals(pos.size, pos.toSet().size)
    }

    @Test fun ballStartsWithFirstOffensivePlayer() {
        val d = full()
        assertEquals("o1", d.initialBallHolder)
        val positions = PlayEditor.currentPositions(d)
        assertEquals(positions.getValue("o1") + Court.BALL_OFFSET, positions.getValue("ball"))
    }

    @Test fun labelValidation() {
        listOf("00", "0", "7", "10", "99").forEach { assertTrue(it, PlayerLabel.isValid(it)) }
        listOf("", "000", "01", "100", "-1", "a", "5a").forEach { assertFalse(it, PlayerLabel.isValid(it)) }
    }

    @Test fun setLabelAndDetectDuplicates() {
        var d = full()
        d = PlayEditor.setLabel(d, "o1", "00")
        assertEquals("00", d.token("o1")!!.label)
        assertTrue(PlayEditor.isLabelTaken(d, "o2", "00"))
        assertFalse(PlayEditor.isLabelTaken(d, "d1", "00")) // inna drużyna
        assertEquals(d, PlayEditor.setLabel(d, "o2", "123")) // niepoprawny numer ignorowany
    }

    @Test fun setupDragChangesInitialPositionOnly() {
        val d = full()
        val target = Point(5f, 5f)
        val after = PlayEditor.commitDrag(d, "o3", listOf(d.initialPositions.getValue("o3"), target))
        assertEquals(target, after.initialPositions["o3"])
        assertTrue(after.steps.isEmpty())
    }

    @Test fun dragIsClampedToCourtArea() {
        val d = full()
        val after = PlayEditor.commitDrag(d, "o3", listOf(Point(1f, 1f), Point(-10f, 40f)))
        assertEquals(Point(Court.MIN_X, Court.MAX_Y), after.initialPositions["o3"])
    }

    @Test fun recordingAddsMovesToLastStep() {
        var d = PlayEditor.addStep(full())
        val start = PlayEditor.currentPositions(d).getValue("o2")
        val path = listOf(start, Point(start.x + 1f, start.y), Point(start.x + 2f, start.y + 1f))
        d = PlayEditor.commitDrag(d, "o2", path)
        assertEquals(1, d.steps.size)
        assertEquals(1, d.steps[0].moves.size)
        assertEquals("o2", d.steps[0].moves[0].tokenId)
        assertEquals(path.last(), PlayEditor.currentPositions(d)["o2"])
        // Pozycja startowa nie zmienia się w trybie nagrywania.
        assertEquals(start, d.initialPositions["o2"])
    }

    @Test fun tinyMovesAreIgnoredWhileRecording() {
        val d = PlayEditor.addStep(full())
        val start = PlayEditor.currentPositions(d).getValue("o2")
        assertEquals(d, PlayEditor.commitDrag(d, "o2", listOf(start, Point(start.x + 0.05f, start.y))))
    }

    @Test fun cannotAddStepWhenLastIsEmpty() {
        val d = PlayEditor.addStep(full())
        assertEquals(d, PlayEditor.addStep(d))
    }

    @Test fun passToPlayerSetsReceiver() {
        var d = PlayEditor.addStep(full())
        val pos = PlayEditor.currentPositions(d)
        d = PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), pos.getValue("o2") + Point(0.3f, 0.3f)))
        val move = d.steps[0].moves.single()
        assertEquals("o2", move.receiverId)
        val after = PlayEditor.currentPositions(d)
        assertEquals(after.getValue("o2") + Court.BALL_OFFSET, after.getValue("ball"))
    }

    @Test fun passToEmptySpotIsRejected() {
        val d = PlayEditor.addStep(full())
        val pos = PlayEditor.currentPositions(d)
        assertEquals(d, PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), Point(7.5f, 13.5f))))
    }

    @Test fun passBackToHolderIsIgnored() {
        val d = PlayEditor.addStep(full())
        val pos = PlayEditor.currentPositions(d)
        assertEquals(d, PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), pos.getValue("o1"))))
    }

    @Test fun passAfterMovingHolderStartsFromNewPosition() {
        // Scenariusz zgłoszony przez trenera: rozgrywający z piłką biegnie, potem podaje.
        var d = PlayEditor.addStep(full())
        val pos = PlayEditor.currentPositions(d)
        val dribbleEnd = Point(10f, 7.5f)
        d = PlayEditor.commitDrag(d, "o1", listOf(pos.getValue("o1"), dribbleEnd))
        assertEquals(dribbleEnd + Court.BALL_OFFSET, PlayEditor.currentPositions(d)["ball"])
        d = PlayEditor.commitDrag(d, "ball", listOf(dribbleEnd + Court.BALL_OFFSET, pos.getValue("o3")))
        val pass = d.steps[0].moves.last()
        assertEquals("o3", pass.receiverId)
        assertEquals(dribbleEnd + Court.BALL_OFFSET, pass.path.first())
        // Kolejny krok: odbiorca biegnie z piłką i podaje dalej.
        d = PlayEditor.addStep(d)
        val run = Point(10f, 3f)
        d = PlayEditor.commitDrag(d, "o3", listOf(pos.getValue("o3"), run))
        d = PlayEditor.commitDrag(d, "ball", listOf(run + Court.BALL_OFFSET, pos.getValue("o5")))
        assertEquals("o5", d.steps[1].moves.last().receiverId)
        // I jeszcze raz w tym samym kroku.
        d = PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("o5") + Court.BALL_OFFSET, pos.getValue("o4")))
        assertEquals("o4", PlayEngine.finalState(d).ballHolder)
    }

    @Test fun ballCannotBeAddedOrRemoved() {
        val d = full()
        assertFalse(PlayEditor.canAdd(d, TokenType.BALL))
        assertFalse(PlayEditor.canRemove(d, "ball"))
        assertEquals(d, PlayEditor.removeToken(d, "ball"))
    }

    @Test fun lastPlayerCannotBeRemoved() {
        var d = PlayEditor.addToken(PlayData(), TokenType.OFFENSE)
        assertEquals("o1", d.initialBallHolder)
        assertFalse(PlayEditor.canRemove(d, "o1"))
        d = PlayEditor.removeToken(d, "o1")
        assertEquals(1, d.players.size)
    }

    @Test fun removingBallHolderPassesBallToNearestPlayer() {
        val d = PlayEditor.removeToken(full(), "o1")
        val holder = d.initialBallHolder
        assertTrue(holder != null && d.token(holder) != null)
        assertEquals("d1", holder) // obrońca 1 stoi najbliżej rozgrywającego
    }

    @Test fun setupBallDragChangesStartingHolder() {
        val d = full()
        val pos = PlayEditor.currentPositions(d)
        val after = PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), pos.getValue("o2")))
        assertEquals("o2", after.initialBallHolder)
        assertEquals(d, PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), Point(7.5f, 13.5f))))
    }

    @Test fun ensureBallRepairsOldPlays() {
        val noBall = full().let { it.copy(tokens = it.tokens.filter { t -> t.type != TokenType.BALL }, initialBallHolder = null) }
        val fixed = PlayEditor.ensureBall(noBall)
        assertTrue(fixed.ball != null)
        assertEquals("o1", fixed.initialBallHolder)

        // Stara zagrywka z piłką upuszczoną bez odbiorcy -> piłka trafia do najbliższego zawodnika.
        val loose = full().copy(steps = listOf(com.basketplaybook.model.Step(listOf(
            com.basketplaybook.model.Move("ball", listOf(Point(8f, 9.5f), Point(12.5f, 6.2f))),
        ))))
        val repaired = PlayEditor.ensureBall(loose)
        assertEquals("o3", repaired.steps[0].moves.single().receiverId)
    }

    @Test fun removingPlayerRemovesHisMovesAndPassesToHim() {
        var d = PlayEditor.addStep(full())
        val pos = PlayEditor.currentPositions(d)
        d = PlayEditor.commitDrag(d, "o2", listOf(pos.getValue("o2"), Point(7f, 3f)))
        d = PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), Point(7.2f, 3.2f)))
        assertEquals("o2", d.steps[0].moves.last().receiverId)
        d = PlayEditor.removeToken(d, "o2")
        assertNull(d.token("o2"))
        assertTrue(d.steps[0].moves.isEmpty())
        assertEquals("o1", PlayEngine.finalState(d).ballHolder)
    }

    @Test fun removeLastStepGoesBackToSetup() {
        var d = PlayEditor.addStep(full())
        d = PlayEditor.removeLastStep(d)
        assertTrue(PlayEditor.isSetupMode(d))
    }

    @Test fun ballFollowsDraggedHolder() {
        val d = full()
        val at = Point(9f, 9f)
        val positions = PlayEditor.positionsWhileDragging(d, "o1", at)
        assertEquals(at, positions["o1"])
        assertEquals(at + Court.BALL_OFFSET, positions["ball"])
    }

    /** Nagrywa [steps] kroków: w każdym zawodnik 2 przebiega w inne miejsce, co 3. krok – podanie. */
    private fun recordSteps(steps: Int): PlayData {
        var d = full()
        val spots = listOf(Point(3f, 3f), Point(11f, 3f), Point(7.5f, 6f), Point(4f, 9f), Point(11f, 9f))
        for (i in 0 until steps) {
            d = PlayEditor.addStep(d)
            val pos = PlayEditor.currentPositions(d)
            d = PlayEditor.commitDrag(d, "o2", listOf(pos.getValue("o2"), spots[i % spots.size]))
            if (i % 3 == 2) {
                val holder = PlayEngine.finalState(d).ballHolder
                val target = if (holder == "o2") "o1" else "o2"
                val p2 = PlayEditor.currentPositions(d)
                d = PlayEditor.commitDrag(d, "ball", listOf(p2.getValue("ball"), p2.getValue(target)))
            }
        }
        return d
    }

    @Test fun manyStepsCanBeRecordedWithoutLimit() {
        val d = recordSteps(30)
        assertEquals(30, d.steps.size)
        assertTrue(d.steps.all { it.moves.isNotEmpty() })
        assertTrue(PlayEditor.canAddStep(d))
        assertEquals(31, PlayEditor.addStep(d).steps.size)
    }

    @Test fun fifteenStepPlaybackIsContinuousAndEndsInFinalState() {
        val d = recordSteps(15)
        for (step in 1 until d.steps.size) {
            val before = PlayEngine.positionsAt(d, step - 0.0001f)
            val after = PlayEngine.positionsAt(d, step.toFloat())
            before.forEach { (id, p) -> assertEquals("$id @ $step", 0f, p.distanceTo(after.getValue(id)), 0.01f) }
        }
        assertEquals(PlayEditor.currentPositions(d), PlayEngine.positionsAt(d, 15f))
        assertEquals(d, com.basketplaybook.data.PlayJson.decode(com.basketplaybook.data.PlayJson.encode(d)))
    }
}
