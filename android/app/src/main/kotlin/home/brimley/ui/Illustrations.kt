package home.brimley.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import home.brimley.ui.theme.Ink
import home.brimley.ui.theme.Paper
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Solid silhouettes with white cut-outs, drawn in a 100x100 box and scaled to
// the canvas. These are the "woodcut" pictures from the mockups.

private fun DrawScope.inBox(block: DrawScope.() -> Unit) {
    val s = min(size.width, size.height) / 100f
    translate((size.width - 100f * s) / 2f, (size.height - 100f * s) / 2f) {
        scale(s, s, pivot = Offset.Zero) { block() }
    }
}

@Composable
fun CatIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper, happy: Boolean = false) {
    Canvas(modifier) {
        inBox {
            val body = Path().apply {
                moveTo(22f, 92f); cubicTo(16f, 70f, 20f, 48f, 32f, 36f)
                lineTo(28f, 16f); lineTo(44f, 28f); cubicTo(48f, 27f, 52f, 27f, 56f, 28f)
                lineTo(72f, 16f); lineTo(68f, 36f); cubicTo(80f, 48f, 84f, 70f, 78f, 92f); close()
            }
            drawPath(body, ink)
            if (happy) {
                val stroke = Stroke(width = 3f)
                drawPath(Path().apply { moveTo(34f, 48f); lineTo(40f, 52f); lineTo(46f, 48f) }, color = paper, style = stroke)
                drawPath(Path().apply { moveTo(54f, 48f); lineTo(60f, 52f); lineTo(66f, 48f) }, color = paper, style = stroke)
                drawPath(Path().apply { moveTo(40f, 62f); quadraticBezierTo(50f, 72f, 60f, 62f) }, color = paper, style = stroke)
            } else {
                drawCircle(paper, radius = 4f, center = Offset(40f, 48f))
                drawCircle(paper, radius = 4f, center = Offset(60f, 48f))
                drawPath(Path().apply { moveTo(44f, 62f); lineTo(56f, 62f); lineTo(50f, 68f); close() }, paper)
            }
        }
    }
}

@Composable
fun PencilIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            drawPath(Path().apply { moveTo(70f, 10f); lineTo(90f, 30f); lineTo(44f, 76f); lineTo(18f, 82f); lineTo(24f, 56f); close() }, ink)
            drawPath(Path().apply { moveTo(24f, 76f); lineTo(28f, 58f); lineTo(42f, 72f); close() }, paper)
        }
    }
}

@Composable
fun RecordIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            drawCircle(ink, radius = 46f, center = Offset(50f, 50f))
            drawCircle(paper, radius = 30f, center = Offset(50f, 50f), style = Stroke(width = 2f))
            drawCircle(paper, radius = 14f, center = Offset(50f, 50f))
            drawCircle(ink, radius = 3f, center = Offset(50f, 50f))
        }
    }
}

@Composable
fun TvIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            // antenna
            drawPath(Path().apply { moveTo(30f, 8f); lineTo(50f, 26f); lineTo(70f, 8f); lineTo(73f, 11f); lineTo(54f, 28f); lineTo(46f, 28f); lineTo(27f, 11f); close() }, ink)
            drawRoundRect(ink, topLeft = Offset(10f, 28f), size = Size(80f, 56f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f))
            drawRect(paper, topLeft = Offset(18f, 36f), size = Size(52f, 40f))
            // halftone screen
            var y = 39f
            while (y < 74f) { var x = 21f; while (x < 68f) { drawCircle(ink, 1.2f, Offset(x, y)); x += 5f }; y += 5f }
            drawCircle(paper, 4f, Offset(82f, 46f)); drawCircle(paper, 4f, Offset(82f, 60f))
        }
    }
}

// A bookshelf speaker: a tall box with a tweeter and a big woofer cut out,
// for the "where is it playing" picker.
@Composable
fun SpeakerIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            drawRoundRect(ink, topLeft = Offset(22f, 6f), size = Size(56f, 88f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
            drawCircle(paper, radius = 9f, center = Offset(50f, 26f))
            drawCircle(ink, radius = 4f, center = Offset(50f, 26f))
            drawCircle(paper, radius = 20f, center = Offset(50f, 64f))
            drawCircle(ink, radius = 14f, center = Offset(50f, 64f))
            drawCircle(paper, radius = 5f, center = Offset(50f, 64f))
        }
    }
}

// The Yoto player: a rounded box with two knobs on top, a card standing in
// its slot, and a pixel smile on the screen.
@Composable
fun YotoIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            val r = androidx.compose.ui.geometry.CornerRadius(3f)
            drawRoundRect(ink, topLeft = Offset(16f, 14f), size = Size(14f, 14f), cornerRadius = r)
            drawRoundRect(ink, topLeft = Offset(70f, 14f), size = Size(14f, 14f), cornerRadius = r)
            drawRoundRect(ink, topLeft = Offset(38f, 4f), size = Size(24f, 26f), cornerRadius = r)
            drawRect(paper, topLeft = Offset(42f, 9f), size = Size(16f, 3f))
            drawRoundRect(ink, topLeft = Offset(10f, 24f), size = Size(80f, 68f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(14f))
            drawRect(paper, topLeft = Offset(34f, 29f), size = Size(32f, 3f))
            drawRoundRect(paper, topLeft = Offset(28f, 42f), size = Size(44f, 34f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
            listOf(38f to 48f, 58f to 48f, 34f to 60f, 38f to 64f, 42f to 64f, 46f to 64f, 50f to 64f, 54f to 64f, 58f to 64f, 62f to 60f)
                .forEach { (x, y) -> drawRect(ink, Offset(x, y), Size(4f, 4f)) }
        }
    }
}

@Composable
fun BookIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            drawPath(Path().apply { moveTo(12f, 18f); lineTo(42f, 18f); quadraticBezierTo(50f, 18f, 50f, 26f); lineTo(50f, 84f); quadraticBezierTo(50f, 78f, 44f, 78f); lineTo(12f, 78f); close() }, ink)
            drawPath(Path().apply { moveTo(88f, 18f); lineTo(58f, 18f); quadraticBezierTo(50f, 18f, 50f, 26f); lineTo(50f, 84f); quadraticBezierTo(50f, 78f, 56f, 78f); lineTo(88f, 78f); close() }, ink)
            listOf(28f, 36f, 44f).forEachIndexed { i, y ->
                val w = if (i == 2) 12f else 18f
                drawRect(paper, Offset(18f, y), Size(w, 3f)); drawRect(paper, Offset(64f, y), Size(w, 3f))
            }
        }
    }
}

// The fridge: a tall box split into two doors, a handle cut out of each, and a
// drawing held to the top door by a round magnet.
@Composable
fun FridgeIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            val r = androidx.compose.ui.geometry.CornerRadius(8f)
            val knob = androidx.compose.ui.geometry.CornerRadius(2f)
            drawRoundRect(ink, topLeft = Offset(22f, 4f), size = Size(56f, 92f), cornerRadius = r)
            drawRect(paper, topLeft = Offset(22f, 40f), size = Size(56f, 3f))
            drawRoundRect(paper, topLeft = Offset(69f, 14f), size = Size(4f, 18f), cornerRadius = knob)
            drawRoundRect(paper, topLeft = Offset(69f, 50f), size = Size(4f, 26f), cornerRadius = knob)
            rotate(-8f, pivot = Offset(45f, 22f)) {
                drawRect(paper, topLeft = Offset(32f, 12f), size = Size(26f, 22f))
                drawRect(ink, topLeft = Offset(36f, 22f), size = Size(16f, 2.5f))
                drawRect(ink, topLeft = Offset(36f, 27f), size = Size(11f, 2.5f))
            }
            drawCircle(paper, radius = 5f, center = Offset(45f, 13f))
            drawCircle(ink, radius = 2.5f, center = Offset(45f, 13f))
        }
    }
}

// A home movie: a camcorder with its lens and a little flip-out screen.
@Composable
fun CamcorderIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            drawRoundRect(ink, topLeft = Offset(12f, 30f), size = Size(56f, 40f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
            drawPath(Path().apply { moveTo(68f, 42f); lineTo(90f, 30f); lineTo(90f, 70f); lineTo(68f, 58f); close() }, ink)
            drawCircle(paper, radius = 11f, center = Offset(36f, 50f))
            drawCircle(ink, radius = 5f, center = Offset(36f, 50f))
            drawCircle(paper, radius = 3f, center = Offset(58f, 38f))
            drawRoundRect(ink, topLeft = Offset(20f, 18f), size = Size(24f, 8f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f))
        }
    }
}

// School lunch: a divided tray with a fork, the cut-outs are its compartments.
@Composable
fun LunchTrayIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            val r = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            drawRoundRect(ink, topLeft = Offset(8f, 24f), size = Size(84f, 56f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f))
            drawRoundRect(paper, topLeft = Offset(16f, 32f), size = Size(40f, 40f), cornerRadius = r)
            drawRoundRect(paper, topLeft = Offset(62f, 32f), size = Size(22f, 17f), cornerRadius = r)
            drawRoundRect(paper, topLeft = Offset(62f, 55f), size = Size(22f, 17f), cornerRadius = r)
            drawCircle(ink, radius = 9f, center = Offset(36f, 52f))
            drawRect(ink, topLeft = Offset(46f, 8f), size = Size(4f, 14f))
            drawRect(ink, topLeft = Offset(40f, 8f), size = Size(16f, 4f))
        }
    }
}

fun starPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val rad = if (i % 2 == 0) r else r * 0.45f
        val a = Math.toRadians((-90 + i * 36).toDouble())
        val x = cx + (rad * cos(a)).toFloat()
        val y = cy + (rad * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
fun Star(modifier: Modifier = Modifier, filled: Boolean, ink: Color = Ink) {
    Canvas(modifier) {
        val r = min(size.width, size.height) / 2f
        val p = starPath(size.width / 2f, size.height / 2f, r * 0.95f)
        if (filled) drawPath(p, ink) else drawPath(p, ink, style = Stroke(width = r * 0.18f))
    }
}

@Composable
fun WeatherIllustration(icon: String, modifier: Modifier = Modifier, color: Color = Paper) {
    Canvas(modifier) {
        inBox {
            when (icon) {
                "sun" -> {
                    drawCircle(color, 16f, Offset(50f, 50f))
                    for (i in 0 until 8) {
                        val a = Math.toRadians((i * 45).toDouble())
                        val x1 = 50f + (26f * cos(a)).toFloat(); val y1 = 50f + (26f * sin(a)).toFloat()
                        val x2 = 50f + (38f * cos(a)).toFloat(); val y2 = 50f + (38f * sin(a)).toFloat()
                        drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 6f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                "rain", "storm" -> {
                    cloud(color)
                    for (x in listOf(34f, 50f, 66f)) drawLine(color, Offset(x, 76f), Offset(x - 6f, 94f), strokeWidth = 5f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
                "snow" -> {
                    cloud(color)
                    for (x in listOf(34f, 50f, 66f)) drawCircle(color, 4f, Offset(x, 86f))
                }
                else -> cloud(color)   // cloud, fog
            }
        }
    }
}

private fun DrawScope.cloud(color: Color) {
    drawCircle(color, 18f, Offset(40f, 50f))
    drawCircle(color, 24f, Offset(58f, 44f))
    drawCircle(color, 16f, Offset(74f, 56f))
    drawRect(color, Offset(22f, 50f), Size(68f, 22f))
}

// A medal on a ribbon: 1st place solid with a star cut out, 2nd with two stars, and
// a plain finisher's medal (place 0) with a check. For the chores week.
@Composable
fun MedalIllustration(place: Int, modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            drawPath(Path().apply { moveTo(30f, 4f); lineTo(46f, 4f); lineTo(56f, 40f); lineTo(42f, 44f); close() }, ink)
            drawPath(Path().apply { moveTo(70f, 4f); lineTo(54f, 4f); lineTo(44f, 40f); lineTo(58f, 44f); close() }, ink)
            drawCircle(ink, radius = 30f, center = Offset(50f, 64f))
            drawCircle(paper, radius = 24f, center = Offset(50f, 64f), style = Stroke(width = 3f))
            when (place) {
                1 -> drawPath(starPath(50f, 65f, 15f), paper)
                2 -> { drawPath(starPath(41f, 65f, 9f), paper); drawPath(starPath(59f, 65f, 9f), paper) }
                else -> drawPath(
                    Path().apply { moveTo(38f, 64f); lineTo(47f, 73f); lineTo(63f, 55f) },
                    paper, style = Stroke(width = 6f),
                )
            }
        }
    }
}

// A parcel with an arrow dropping into it: a new version of the dashboard.
@Composable
fun UpdateIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            // The box, open at the top.
            drawPath(Path().apply {
                moveTo(12f, 52f); lineTo(30f, 52f); lineTo(30f, 60f); lineTo(70f, 60f); lineTo(70f, 52f)
                lineTo(88f, 52f); lineTo(88f, 92f); lineTo(12f, 92f); close()
            }, ink)
            drawRect(paper, topLeft = Offset(22f, 72f), size = Size(56f, 5f))
            // The arrow coming down into it.
            drawPath(Path().apply {
                moveTo(42f, 6f); lineTo(58f, 6f); lineTo(58f, 30f); lineTo(70f, 30f)
                lineTo(50f, 54f); lineTo(30f, 30f); lineTo(42f, 30f); close()
            }, ink)
        }
    }
}

// Search: a magnifying glass, its lens cut out with a glint.
@Composable
fun MagnifierIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper) {
    Canvas(modifier) {
        inBox {
            rotate(-45f, pivot = Offset(66f, 66f)) {
                drawRoundRect(ink, topLeft = Offset(58f, 56f), size = Size(16f, 42f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f, 7f))
            }
            drawCircle(ink, radius = 34f, center = Offset(42f, 42f))
            drawCircle(paper, radius = 23f, center = Offset(42f, 42f))
            drawArc(ink, startAngle = 190f, sweepAngle = 70f, useCenter = false, topLeft = Offset(27f, 27f), size = Size(30f, 30f), style = Stroke(width = 5f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

// Refresh: a thick ring chasing its own arrowhead, a wedge cut out where it turns.
// turn spins it (degrees), so it can go round while the sheet is being read.
@Composable
fun RefreshIllustration(modifier: Modifier = Modifier, ink: Color = Ink, paper: Color = Paper, turn: Float = 0f) {
    Canvas(modifier) {
        inBox {
            rotate(turn, pivot = Offset(50f, 50f)) {
                drawCircle(ink, radius = 40f, center = Offset(50f, 50f))
                drawCircle(paper, radius = 24f, center = Offset(50f, 50f))
                drawArc(paper, startAngle = -78f, sweepAngle = 52f, useCenter = true, topLeft = Offset(0f, 0f), size = Size(100f, 100f))
                fun at(deg: Float, r: Float): Offset {
                    val a = Math.toRadians(deg.toDouble())
                    return Offset(50f + r * cos(a).toFloat(), 50f + r * sin(a).toFloat())
                }
                drawPath(Path().apply {
                    val inner = at(-80f, 14f); val outer = at(-80f, 50f); val tip = at(-50f, 32f)
                    moveTo(inner.x, inner.y); lineTo(outer.x, outer.y); lineTo(tip.x, tip.y); close()
                }, ink)
            }
        }
    }
}
