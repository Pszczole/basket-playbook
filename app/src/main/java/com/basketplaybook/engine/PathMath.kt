package com.basketplaybook.engine

import com.basketplaybook.model.Point

object PathMath {
    fun length(path: List<Point>): Float {
        var sum = 0f
        for (i in 1 until path.size) sum += path[i - 1].distanceTo(path[i])
        return sum
    }

    /** Punkt na łamanej odpowiadający ułamkowi [fraction] jej długości (0..1). */
    fun pointAt(path: List<Point>, fraction: Float): Point {
        require(path.isNotEmpty()) { "Ścieżka nie może być pusta" }
        if (path.size == 1) return path[0]
        val f = fraction.coerceIn(0f, 1f)
        val total = length(path)
        if (total <= 0f) return path.last()
        var remaining = total * f
        for (i in 1 until path.size) {
            val a = path[i - 1]
            val b = path[i]
            val seg = a.distanceTo(b)
            if (remaining <= seg) {
                if (seg == 0f) return b
                val t = remaining / seg
                return Point(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
            remaining -= seg
        }
        return path.last()
    }

    /** Usuwa punkty leżące bliżej niż [minDistance] od poprzedniego (ostatni punkt zawsze zostaje). */
    fun simplify(path: List<Point>, minDistance: Float): List<Point> {
        if (path.size <= 2) return path
        val out = ArrayList<Point>(path.size)
        out += path.first()
        for (i in 1 until path.size - 1) {
            if (out.last().distanceTo(path[i]) >= minDistance) out += path[i]
        }
        val last = path.last()
        if (out.last() != last) out += last
        return out
    }

    /** Łączy kilka ścieżek w jedną (pomija zdublowane punkty na stykach). */
    fun concat(paths: List<List<Point>>): List<Point> {
        val out = ArrayList<Point>()
        for (p in paths) for (pt in p) if (out.isEmpty() || out.last() != pt) out += pt
        return out
    }
}
