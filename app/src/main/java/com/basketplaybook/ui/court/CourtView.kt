package com.basketplaybook.ui.court

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.basketplaybook.model.Court
import com.basketplaybook.model.PlayData
import com.basketplaybook.model.Point
import com.basketplaybook.model.Token
import com.basketplaybook.model.TokenType
import com.basketplaybook.ui.theme.CourtColors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Ścieżka ruchu do narysowania na boisku. */
data class PathDrawing(val type: TokenType, val points: List<Point>)

/** Proporcje obszaru rysowania (boisko + marginesy). */
const val COURT_ASPECT = (Court.MAX_X - Court.MIN_X) / (Court.MAX_Y - Court.MIN_Y)

/** Przelicza metry ↔ piksele dla danego rozmiaru płótna. */
class CourtTransform(size: Size) {
    val scale = size.width / (Court.MAX_X - Court.MIN_X)
    fun toPx(p: Point) = Offset((p.x - Court.MIN_X) * scale, (p.y - Court.MIN_Y) * scale)
    fun toPx(x: Float, y: Float) = toPx(Point(x, y))
    fun toMeters(o: Offset) = Point(o.x / scale + Court.MIN_X, o.y / scale + Court.MIN_Y)
    fun m(meters: Float) = meters * scale
}

/**
 * Połowa boiska z zawodnikami.
 * Gdy [onDragStart] != null, elementy można przeciągać; [onDragMove] dostaje nową pozycję w metrach.
 */
@Composable
fun CourtView(
    play: PlayData,
    positions: Map<String, Point>,
    modifier: Modifier = Modifier,
    paths: List<PathDrawing> = emptyList(),
    activeId: String? = null,
    highlightId: String? = null,
    onDragStart: ((id: String) -> Unit)? = null,
    onDragMove: ((Point) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onLongPress: ((id: String) -> Unit)? = null,
) {
    val textMeasurer = rememberTextMeasurer()
    val currentPositions by rememberUpdatedState(positions)
    val currentPlay by rememberUpdatedState(play)
    val dragStart by rememberUpdatedState(onDragStart)
    val dragMove by rememberUpdatedState(onDragMove)
    val dragEnd by rememberUpdatedState(onDragEnd)
    val longPress by rememberUpdatedState(onLongPress)

    var gestures = modifier
        .aspectRatio(COURT_ASPECT)
        .testTag("court")
        .semantics { contentDescription = "Boisko" }
    if (onDragStart != null) {
        gestures = gestures.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val t = CourtTransform(Size(size.width.toFloat(), size.height.toFloat()))
                val touch = t.toMeters(down.position)
                // Trafienie liczone w miejscu dotknięcia (a nie po przekroczeniu progu przesunięcia).
                val id = hitTest(currentPlay, currentPositions, touch) ?: return@awaitEachGesture
                val start = currentPositions[id] ?: return@awaitEachGesture
                val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    ?: return@awaitEachGesture
                // Element trzyma się palca z zachowaniem miejsca, w którym go złapano.
                val grab = start - touch
                fun at(position: Offset) = Court.clamp(t.toMeters(position) + grab)
                dragStart?.invoke(id)
                dragMove?.invoke(at(slop.position))
                drag(slop.id) { change ->
                    change.consume()
                    dragMove?.invoke(at(change.position))
                }
                dragEnd?.invoke()
            }
        }
    }
    if (onLongPress != null) {
        gestures = gestures.pointerInput(Unit) {
            detectTapGestures(onLongPress = { offset ->
                val t = CourtTransform(Size(size.width.toFloat(), size.height.toFloat()))
                hitTest(currentPlay, currentPositions, t.toMeters(offset))?.let { longPress?.invoke(it) }
            })
        }
    }

    Canvas(gestures) {
        val t = CourtTransform(size)
        drawCourt(t)
        paths.forEach { drawMovePath(t, it) }
        highlightId?.let { positions[it] }?.let { p ->
            val c = t.toPx(p)
            drawCircle(CourtColors.Ball.copy(alpha = 0.35f), t.m(Court.PLAYER_RADIUS * 1.7f), c)
            drawCircle(CourtColors.Ball, t.m(Court.PLAYER_RADIUS * 1.7f), c, style = Stroke(t.m(0.1f)))
        }
        // Zawodnicy pod spodem, piłka na wierzchu.
        play.players.forEach { token ->
            positions[token.id]?.let { drawToken(t, token, it, textMeasurer, token.id == activeId) }
        }
        play.ball?.let { ball -> positions[ball.id]?.let { drawToken(t, ball, it, textMeasurer, ball.id == activeId) } }
    }
}

/**
 * Element pod palcem: piłka, jeśli palec jest bliżej piłki niż środka jakiegokolwiek zawodnika,
 * w przeciwnym razie najbliższy zawodnik.
 */
fun hitTest(play: PlayData, positions: Map<String, Point>, at: Point): String? {
    val player = play.players
        .mapNotNull { tok -> positions[tok.id]?.let { tok.id to it.distanceTo(at) } }
        .filter { it.second <= Court.PLAYER_RADIUS * 1.8f }
        .minByOrNull { it.second }
    val ball = play.ball?.let { b -> positions[b.id]?.let { b.id to it.distanceTo(at) } }
        ?.takeIf { it.second <= Court.BALL_RADIUS * 2.2f }
    return when {
        ball != null && (player == null || ball.second < player.second) -> ball.first
        else -> player?.first
    }
}

private fun DrawScope.drawCourt(t: CourtTransform) {
    drawRect(CourtColors.Margin)
    val topLeft = t.toPx(0f, 0f)
    val courtSize = Size(t.m(Court.WIDTH), t.m(Court.HALF_LENGTH))
    drawRect(CourtColors.Floor, topLeft, courtSize)

    val line = Stroke(width = t.m(0.08f), cap = StrokeCap.Butt)
    val cx = Court.CENTER_X

    // Pole trzech sekund.
    val keyLeft = cx - Court.KEY_WIDTH / 2
    drawRect(CourtColors.Paint, t.toPx(keyLeft, 0f), Size(t.m(Court.KEY_WIDTH), t.m(Court.FREE_THROW_Y)))
    drawRect(CourtColors.Line, t.toPx(keyLeft, 0f), Size(t.m(Court.KEY_WIDTH), t.m(Court.FREE_THROW_Y)), style = line)

    // Koło rzutów wolnych: dolna połowa ciągła, górna przerywana.
    val ftCenter = t.toPx(cx, Court.FREE_THROW_Y)
    val r = t.m(Court.CIRCLE_RADIUS)
    drawArc(CourtColors.Line, 0f, 180f, false, ftCenter - Offset(r, r), Size(2 * r, 2 * r), style = line)
    drawArc(
        CourtColors.Line, 180f, 180f, false, ftCenter - Offset(r, r), Size(2 * r, 2 * r),
        style = Stroke(width = t.m(0.08f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(t.m(0.35f), t.m(0.3f)))),
    )

    // Linia rzutów za 3 punkty.
    val basket = t.toPx(cx, Court.BASKET_Y)
    val dx = cx - Court.THREE_POINT_SIDE
    val dy = sqrt(Court.THREE_POINT_RADIUS * Court.THREE_POINT_RADIUS - dx * dx)
    val cornerY = Court.BASKET_Y + dy
    drawLine(CourtColors.Line, t.toPx(Court.THREE_POINT_SIDE, 0f), t.toPx(Court.THREE_POINT_SIDE, cornerY), line.width)
    drawLine(CourtColors.Line, t.toPx(Court.WIDTH - Court.THREE_POINT_SIDE, 0f), t.toPx(Court.WIDTH - Court.THREE_POINT_SIDE, cornerY), line.width)
    val theta = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    val r3 = t.m(Court.THREE_POINT_RADIUS)
    drawArc(CourtColors.Line, theta, 180f - 2 * theta, false, basket - Offset(r3, r3), Size(2 * r3, 2 * r3), style = line)

    // Półkole bez szarży, tablica i obręcz.
    val rn = t.m(Court.NO_CHARGE_RADIUS)
    drawArc(CourtColors.Line, 0f, 180f, false, basket - Offset(rn, rn), Size(2 * rn, 2 * rn), style = line)
    drawLine(
        CourtColors.Line,
        t.toPx(cx - Court.BACKBOARD_WIDTH / 2, Court.BACKBOARD_Y),
        t.toPx(cx + Court.BACKBOARD_WIDTH / 2, Court.BACKBOARD_Y),
        t.m(0.12f),
    )
    drawCircle(Color(0xFFE65100), t.m(Court.RIM_RADIUS), basket, style = Stroke(t.m(0.07f)))

    // Koło środkowe (połowa widoczna) i linie ograniczające.
    val center = t.toPx(cx, Court.HALF_LENGTH)
    drawArc(CourtColors.Line, 180f, 180f, false, center - Offset(r, r), Size(2 * r, 2 * r), style = line)
    drawRect(CourtColors.Line, topLeft, courtSize, style = line)
}

/** Skraca łamaną o [distance] metrów od końca (żeby grot strzałki nie chował się pod żetonem). */
internal fun trimEnd(points: List<Point>, distance: Float): List<Point> {
    if (points.size < 2 || distance <= 0f) return points
    var remaining = distance
    val out = points.toMutableList()
    while (out.size >= 2) {
        val last = out[out.size - 1]
        val prev = out[out.size - 2]
        val seg = prev.distanceTo(last)
        if (seg > remaining) {
            val t = (seg - remaining) / seg
            out[out.size - 1] = Point(prev.x + (last.x - prev.x) * t, prev.y + (last.y - prev.y) * t)
            return out
        }
        remaining -= seg
        out.removeAt(out.size - 1)
    }
    return out
}

private fun DrawScope.drawMovePath(t: CourtTransform, drawing: PathDrawing) {
    val isPass = drawing.type == TokenType.BALL
    val path = drawing.copy(points = trimEnd(drawing.points, if (isPass) Court.BALL_RADIUS else Court.PLAYER_RADIUS + 0.05f))
    if (path.points.size < 2) return
    val color = when (path.type) {
        TokenType.OFFENSE -> CourtColors.Offense
        TokenType.DEFENSE -> CourtColors.Defense
        TokenType.BALL -> CourtColors.PassPath
    }.copy(alpha = 0.85f)
    val width = t.m(if (isPass) 0.09f else 0.11f)
    val p = Path()
    path.points.forEachIndexed { i, pt ->
        val o = t.toPx(pt)
        if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
    }
    drawPath(
        p, color,
        style = Stroke(
            width = width, cap = StrokeCap.Round, join = StrokeJoin.Round,
            pathEffect = if (isPass) PathEffect.dashPathEffect(floatArrayOf(t.m(0.3f), t.m(0.22f))) else null,
        ),
    )
    // Grot strzałki – kierunek z punktu oddalonego o ~0.5 m od końca.
    val end = path.points.last()
    val from = path.points.asReversed().firstOrNull { it.distanceTo(end) >= 0.5f } ?: path.points.first()
    if (from == end) return
    val angle = atan2(end.y - from.y, end.x - from.x)
    val len = 0.55f
    val spread = 0.45f
    val tip = t.toPx(end)
    val a = t.toPx(end.x - len * cos(angle - spread), end.y - len * sin(angle - spread))
    val b = t.toPx(end.x - len * cos(angle + spread), end.y - len * sin(angle + spread))
    val head = Path().apply { moveTo(tip.x, tip.y); lineTo(a.x, a.y); lineTo(b.x, b.y); close() }
    drawPath(head, color)
}

private fun DrawScope.drawToken(t: CourtTransform, token: Token, pos: Point, tm: TextMeasurer, active: Boolean) {
    val c = t.toPx(pos)
    val grow = if (active) 1.15f else 1f
    when (token.type) {
        TokenType.BALL -> {
            val r = t.m(Court.BALL_RADIUS) * grow
            drawCircle(Color.Black.copy(alpha = 0.25f), r, c + Offset(t.m(0.05f), t.m(0.07f)))
            drawCircle(CourtColors.Ball, r, c)
            val seam = Stroke(width = t.m(0.04f))
            drawCircle(CourtColors.BallSeam, r, c, style = seam)
            drawLine(CourtColors.BallSeam, c - Offset(r, 0f), c + Offset(r, 0f), seam.width)
            drawLine(CourtColors.BallSeam, c - Offset(0f, r), c + Offset(0f, r), seam.width)
        }
        TokenType.OFFENSE, TokenType.DEFENSE -> {
            val r = t.m(Court.PLAYER_RADIUS) * grow
            val offense = token.type == TokenType.OFFENSE
            drawCircle(Color.Black.copy(alpha = 0.28f), r, c + Offset(t.m(0.06f), t.m(0.09f)))
            if (offense) {
                drawCircle(CourtColors.Offense, r, c)
                drawCircle(Color.White, r, c, style = Stroke(t.m(0.08f)))
            } else {
                drawCircle(Color.White, r, c)
                drawCircle(CourtColors.Defense, r - t.m(0.06f), c, style = Stroke(t.m(0.13f)))
            }
            val fontPx = t.m(if (token.label.length > 1) 0.6f else 0.72f)
            val layout = tm.measure(
                token.label,
                TextStyle(
                    color = if (offense) Color.White else CourtColors.Defense,
                    fontSize = fontPx.toSp(),
                    fontWeight = FontWeight.Bold,
                ),
            )
            drawText(layout, topLeft = c - Offset(layout.size.width / 2f, layout.size.height / 2f))
        }
    }
}
