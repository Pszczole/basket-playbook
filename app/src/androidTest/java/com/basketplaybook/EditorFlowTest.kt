package com.basketplaybook

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.basketplaybook.model.Court
import com.basketplaybook.model.Point
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Test end-to-end: tworzenie zagrywki, nagrywanie ruchów, zapis i odtworzenie. */
@RunWith(AndroidJUnit4::class)
class EditorFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<BasketPlayBookApp>()

    @Before fun clearDb() {
        app.database.clearAllTables()
    }

    /** Pozycja w metrach -> offset w pikselach węzła „court”. */
    private fun courtOffset(width: Int, p: Point): Offset {
        val scale = width / (Court.MAX_X - Court.MIN_X)
        return Offset((p.x - Court.MIN_X) * scale, (p.y - Court.MIN_Y) * scale)
    }

    private fun dragOnCourt(from: Point, to: Point) {
        rule.onNodeWithTag("court").performTouchInput {
            swipe(courtOffset(width, from), courtOffset(width, to), durationMillis = 600)
        }
        rule.waitForIdle()
    }

    @Test fun createRecordSaveAndReplayPlay() {
        rule.onNodeWithTag("newPlay").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("modeLabel").assertTextContains("Ustawienie", substring = true)

        // Dodaj 5 obrońców – łącznie 10 zawodników, dalej nie można.
        repeat(5) { rule.onNodeWithTag("addDefense").performClick() }
        rule.onNodeWithText("Obrona 5/5").assertIsDisplayed()

        // Ustawienie: przesuń zawodnika 2 (domyślnie na lewym skrzydle 2.2, 6.0).
        dragOnCourt(Point(2.2f, 6.0f), Point(3.0f, 7.0f))

        // Krok 1: zawodnik 2 ścina pod kosz, krok 2: podanie od 1 do 2.
        rule.onNodeWithTag("addStep").performClick()
        rule.onNodeWithTag("modeLabel").assertTextContains("krok 1", substring = true)
        dragOnCourt(Point(3.0f, 7.0f), Point(6.0f, 2.5f))
        rule.onNodeWithText("1 ruch").assertIsDisplayed()

        rule.onNodeWithTag("addStep").performClick()
        rule.onNodeWithTag("modeLabel").assertTextContains("krok 2", substring = true)
        // Piłka jest przy zawodniku 1 (7.5, 9.0) z przesunięciem (0.5, 0.5).
        dragOnCourt(Point(8.0f, 9.5f), Point(6.3f, 2.8f))

        rule.onNodeWithTag("save").performClick()
        rule.waitUntil(5_000) { runBlocking { app.playRepository.count() } == 1 }

        val saved = runBlocking {
            val id = app.database.playDao().getAll().single().id
            app.playRepository.get(id)!!
        }
        assertEquals(10, saved.data.players.size)
        assertEquals(2, saved.data.steps.size)
        assertEquals("o2", saved.data.steps[0].moves.single().tokenId)
        val pass = saved.data.steps[1].moves.single()
        assertEquals("ball", pass.tokenId)
        assertEquals("o2", pass.receiverId)
        assertNotEquals(Point(2.2f, 6.0f), saved.data.initialPositions["o2"])

        // Powrót do listy i odtworzenie.
        rule.onNodeWithContentDescription("Wstecz").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("playRow")[0].performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("court").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(5_000)
        rule.onNodeWithTag("stepLabel").assertTextContains("Krok 2 z 2")
    }

    @Test fun undoRevertsLastMove() {
        rule.onNodeWithTag("newPlay").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("addStep").performClick()
        dragOnCourt(Point(2.2f, 6.0f), Point(5f, 4f))
        rule.onNodeWithText("1 ruch").assertIsDisplayed()
        rule.onNodeWithTag("undo").performClick()
        rule.onNodeWithText("0 ruchów").assertIsDisplayed()
    }

    @Test fun recordFifteenStepsSaveAndReplay() {
        rule.onNodeWithTag("newPlay").performClick()
        rule.waitForIdle()
        // Zawodnik 2 (start 2.2, 6.0) biega między dwoma punktami – po jednym ruchu na krok.
        val a = Point(2.2f, 6.0f)
        val b = Point(5.0f, 3.0f)
        for (i in 1..15) {
            rule.onNodeWithTag("addStep").performClick()
            rule.onNodeWithTag("modeLabel").assertTextContains("krok $i", substring = true)
            if (i % 2 == 1) dragOnCourt(a, b) else dragOnCourt(b, a)
            rule.onNodeWithText("1 ruch").assertIsDisplayed()
        }
        rule.onNodeWithTag("addStep").assertIsEnabled() // brak limitu kroków

        rule.onNodeWithTag("save").performClick()
        rule.waitUntil(5_000) { runBlocking { app.playRepository.count() } == 1 }
        val saved = runBlocking { app.playRepository.get(app.database.playDao().getAll().single().id)!! }
        assertEquals(15, saved.data.steps.size)
        assertTrue(saved.data.steps.all { it.moves.single().tokenId == "o2" })

        rule.onNodeWithContentDescription("Wstecz").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithTag("playRow")[0].performClick()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(30_000)
        rule.onNodeWithTag("stepLabel").assertTextContains("Krok 15 z 15")
    }

    /** Zgłoszony scenariusz: zawodnik z piłką biegnie, potem podaje – w kolejnych krokach wielokrotnie. */
    @Test fun dribbleThenPassRepeatedly() {
        rule.onNodeWithTag("newPlay").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("addStep").performClick()
        // 1 (7.5, 9.0) kozłuje w prawo, potem podaje do 3 (12.8, 6.0).
        dragOnCourt(Point(7.5f, 9.0f), Point(10f, 7.5f))
        dragOnCourt(Point(10.5f, 8.0f), Point(12.8f, 6.0f))
        rule.onNodeWithText("2 ruchy").assertIsDisplayed()
        // Krok 2: 3 biegnie pod kosz z piłką i podaje do 5 (13.7, 1.2).
        rule.onNodeWithTag("addStep").performClick()
        dragOnCourt(Point(12.8f, 6.0f), Point(10f, 3f))
        dragOnCourt(Point(10.5f, 3.5f), Point(13.7f, 1.2f))
        // Krok 3: 5 biegnie i oddaje do 1.
        rule.onNodeWithTag("addStep").performClick()
        dragOnCourt(Point(13.7f, 1.2f), Point(11f, 1f))
        dragOnCourt(Point(11.5f, 1.5f), Point(10f, 7.5f))
        rule.onNodeWithText("2 ruchy").assertIsDisplayed()

        rule.onNodeWithTag("save").performClick()
        rule.waitUntil(5_000) { runBlocking { app.playRepository.count() } == 1 }
        val saved = runBlocking { app.playRepository.get(app.database.playDao().getAll().single().id)!! }
        val receivers = saved.data.steps.map { s -> s.moves.single { it.tokenId == "ball" }.receiverId }
        assertEquals(listOf("o3", "o5", "o1"), receivers)
    }

    @Test fun ballDroppedAwayFromPlayersReturnsToHolder() {
        rule.onNodeWithTag("newPlay").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("addStep").performClick()
        dragOnCourt(Point(8.0f, 9.5f), Point(7.5f, 13.5f))
        rule.onNodeWithText("0 ruchów").assertIsDisplayed()
        rule.onNodeWithText("Upuść piłkę przy zawodniku", substring = true).assertIsDisplayed()
    }
}
