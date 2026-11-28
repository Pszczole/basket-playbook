package com.basketplaybook

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.basketplaybook.data.AppDatabase
import com.basketplaybook.data.PlayRepository
import com.basketplaybook.editor.PlayEditor
import com.basketplaybook.model.Play
import com.basketplaybook.model.Point
import com.basketplaybook.ui.editor.EditorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: PlayRepository

    @Before fun setUp() {
        db = AppDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repo = PlayRepository(db.playDao())
    }

    @After fun tearDown() = db.close()

    private fun samplePlay(i: Int): Play {
        var d = PlayEditor.addStep(EditorViewModel.newPlayTemplate())
        val pos = PlayEditor.currentPositions(d)
        d = PlayEditor.commitDrag(d, "o2", listOf(pos.getValue("o2"), Point(3f + i * 0.5f, 3f)))
        d = PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), Point(3.3f + i * 0.5f, 3.3f)))
        return Play(name = "Zagrywka $i", data = d)
    }

    @Test fun savesAndLoadsTenPlays() = runBlocking {
        val ids = (1..10).map { repo.save(samplePlay(it)) }
        assertEquals(10, ids.toSet().size)
        assertEquals(10, repo.count())
        val summaries = repo.observeSummaries().first()
        assertEquals(10, summaries.size)
        ids.forEachIndexed { index, id ->
            val loaded = repo.get(id)!!
            assertEquals("Zagrywka ${index + 1}", loaded.name)
            assertEquals(samplePlay(index + 1).data, loaded.data)
        }
    }

    @Test fun updateKeepsIdAndDeleteRemoves() = runBlocking {
        val id = repo.save(samplePlay(1))
        val loaded = repo.get(id)!!
        val sameId = repo.save(loaded.copy(name = "Nowa nazwa"))
        assertEquals(id, sameId)
        assertEquals(1, repo.count())
        assertEquals("Nowa nazwa", repo.get(id)!!.name)
        repo.delete(id)
        assertNull(repo.get(id))
    }
}
