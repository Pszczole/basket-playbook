package com.basketplaybook.model

/** Wymiary połowy boiska FIBA w metrach. Kosz u góry (y = 0 to linia końcowa). */
object Court {
    const val WIDTH = 15f
    const val HALF_LENGTH = 14f

    /** Margines poza boiskiem (np. na wybicia z autu). */
    const val MARGIN = 1f

    const val BASKET_Y = 1.575f
    const val BACKBOARD_Y = 1.2f
    const val BACKBOARD_WIDTH = 1.8f
    const val RIM_RADIUS = 0.225f
    const val KEY_WIDTH = 4.9f
    const val FREE_THROW_Y = 5.8f
    const val CIRCLE_RADIUS = 1.8f
    const val THREE_POINT_RADIUS = 6.75f
    const val THREE_POINT_SIDE = 0.9f
    const val NO_CHARGE_RADIUS = 1.25f

    const val PLAYER_RADIUS = 0.6f
    const val BALL_RADIUS = 0.36f
    val BALL_OFFSET = Point(0.5f, 0.5f)

    val CENTER_X get() = WIDTH / 2f

    const val MIN_X = -MARGIN
    const val MAX_X = WIDTH + MARGIN
    const val MIN_Y = -MARGIN
    const val MAX_Y = HALF_LENGTH + MARGIN

    fun clamp(p: Point): Point = Point(p.x.coerceIn(MIN_X, MAX_X), p.y.coerceIn(MIN_Y, MAX_Y))
}
