package com.basketplaybook

import com.basketplaybook.engine.PathMath
import com.basketplaybook.model.Point
import org.junit.Assert.assertEquals
import org.junit.Test

class PathMathTest {
    private val eps = 1e-4f

    @Test fun lengthOfPolyline() {
        assertEquals(7f, PathMath.length(listOf(Point(0f, 0f), Point(3f, 0f), Point(3f, 4f))), eps)
    }

    @Test fun pointAtUsesArcLength() {
        val path = listOf(Point(0f, 0f), Point(3f, 0f), Point(3f, 4f))
        assertEquals(Point(0f, 0f), PathMath.pointAt(path, 0f))
        assertEquals(Point(3f, 4f), PathMath.pointAt(path, 1f))
        val half = PathMath.pointAt(path, 0.5f) // 3.5 m z 7 m
        assertEquals(3f, half.x, eps)
        assertEquals(0.5f, half.y, eps)
    }

    @Test fun pointAtClampsAndHandlesSinglePoint() {
        val single = listOf(Point(2f, 2f))
        assertEquals(Point(2f, 2f), PathMath.pointAt(single, 0.7f))
        val path = listOf(Point(0f, 0f), Point(1f, 0f))
        assertEquals(Point(1f, 0f), PathMath.pointAt(path, 5f))
        assertEquals(Point(0f, 0f), PathMath.pointAt(path, -1f))
    }

    @Test fun simplifyKeepsEndpoints() {
        val path = (0..100).map { Point(it * 0.01f, 0f) }
        val s = PathMath.simplify(path, 0.1f)
        assertEquals(path.first(), s.first())
        assertEquals(path.last(), s.last())
        assertEquals(11, s.size)
    }

    @Test fun concatRemovesDuplicateJoints() {
        val a = listOf(Point(0f, 0f), Point(1f, 0f))
        val b = listOf(Point(1f, 0f), Point(1f, 1f))
        assertEquals(listOf(Point(0f, 0f), Point(1f, 0f), Point(1f, 1f)), PathMath.concat(listOf(a, b)))
    }
}

class TrimEndTest {
    @Test fun trimsAcrossSegments() {
        val path = listOf(Point(0f, 0f), Point(2f, 0f), Point(2f, 0.5f))
        val trimmed = com.basketplaybook.ui.court.trimEnd(path, 1f)
        assertEquals(listOf(Point(0f, 0f), Point(1.5f, 0f)), trimmed)
    }

    @Test fun tooShortPathCollapses() {
        val trimmed = com.basketplaybook.ui.court.trimEnd(listOf(Point(0f, 0f), Point(0.3f, 0f)), 1f)
        assertEquals(1, trimmed.size)
    }
}
