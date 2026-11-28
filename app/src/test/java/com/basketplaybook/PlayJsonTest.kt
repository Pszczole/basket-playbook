package com.basketplaybook

import com.basketplaybook.data.PlayJson
import com.basketplaybook.editor.PlayEditor
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.Point
import com.basketplaybook.model.TokenType
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayJsonTest {
    @Test fun roundTripPreservesEverything() {
        var d = PlayData()
        repeat(5) { d = PlayEditor.addToken(d, TokenType.OFFENSE) }
        repeat(5) { d = PlayEditor.addToken(d, TokenType.DEFENSE) }
        d = PlayEditor.addToken(d, TokenType.BALL)
        d = PlayEditor.setLabel(d, "o1", "00")
        d = PlayEditor.addStep(d)
        val pos = PlayEditor.currentPositions(d)
        d = PlayEditor.commitDrag(d, "o2", listOf(pos.getValue("o2"), Point(5f, 5f), Point(6f, 3f)))
        d = PlayEditor.commitDrag(d, "ball", listOf(pos.getValue("ball"), Point(6.3f, 3.3f)))
        val decoded = PlayJson.decode(PlayJson.encode(d))
        assertEquals(d, decoded)
        assertEquals("o2", decoded.steps[0].moves[1].receiverId)
    }

    @Test fun ignoresUnknownFieldsForForwardCompatibility() {
        val json = """{"tokens":[{"id":"o1","type":"OFFENSE","label":"5","color":"red"}],"futureField":1}"""
        assertEquals("5", PlayJson.decode(json).tokens.single().label)
    }
}
