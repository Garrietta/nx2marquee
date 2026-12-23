package com.nx.android.feature.look

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.nx.android.R
import com.nx.android.core.ui.theme.PanelFace
import com.nx.android.core.ui.theme.ShelfRoom
import com.nx.android.feature.switch2.switchTap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/*
 * What the Shelf look is built of: the panelled wall, the lamps, the maple, the brass and the lacquer. All of it is
 * gradients and one picture of a board, worked out once for a size and then only drawn: nothing here costs a frame.
 */

/**
 * The board all the wood is cut from (drawable-nodpi/maple.webp, drawn for this app): read once, away from the main
 * thread. Until it is there the wood is a flat maple. (Not a hardware bitmap, as the covers are: a tile that repeats is
 * then sampled in a slow way, and the emulator's graphics did not survive it.)
 */
internal object Maple {
    /** How wide the board is, in dp: its grain has the same size on every screen. */
    private const val ACROSS = 900f

    private var kept by mutableStateOf<Bitmap?>(null)
    private val asked = AtomicBoolean()
    private val reader = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Composable
    fun board(): Bitmap? {
        val ctx = LocalContext.current.applicationContext
        if (kept == null) LaunchedEffect(Unit) { want(ctx) }
        return kept
    }

    private fun want(ctx: Context) {
        if (!asked.compareAndSet(false, true)) return
        reader.launch {
            val options = BitmapFactory.Options().apply { inScaled = false }
            val read = runCatching { BitmapFactory.decodeResource(ctx.resources, R.drawable.maple, options) }.getOrNull()
            if (read == null) asked.set(false) else withContext(Dispatchers.Main) { kept = read }
        }
    }

    /** A piece of the board that starts [x] and [y] dp into it; [upright]: its grain runs up and down. */
    fun cut(board: Bitmap?, density: Float, x: Float, y: Float, upright: Boolean = false): Brush {
        if (board == null) return SolidColor(ShelfRoom.Wood)
        val shader = BitmapShader(board, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val k = ACROSS * density / board.width
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(k, k)
                postTranslate(-x * density, -y * density)
                if (upright) postRotate(90f)
            },
        )
        return ShaderBrush(shader)
    }
}

/** A light with soft edges, [rx] by [ry] around ([x], [y]). */
internal fun softLight(x: Float, y: Float, rx: Float, ry: Float, vararg stops: Pair<Float, Color>): Brush {
    val shader = RadialGradient(0f, 0f, 1f, IntArray(stops.size) { stops[it].second.toArgb() }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(Matrix().apply { setScale(rx.coerceAtLeast(1f), ry.coerceAtLeast(1f)); postTranslate(x, y) })
    return ShaderBrush(shader)
}

private fun Color.at(alpha: Float) = copy(alpha = alpha)

/** The wall behind everything: tall painted panels, lighter towards the ceiling. */
internal fun Modifier.shelfWall(from: Color = ShelfRoom.WallLight, to: Color = ShelfRoom.WallDeep): Modifier = drawWithCache {
    val paint = Brush.verticalGradient(listOf(from, to))
    val panel = 79.dp.toPx()
    val line = 1.dp.toPx()
    onDrawBehind {
        drawRect(paint)
        var x = panel
        while (x < size.width) {
            drawRect(Color.Black.at(0.17f), Offset(x, 0f), Size(line, size.height))
            drawRect(Color.White.at(0.06f), Offset(x + line, 0f), Size(line, size.height))
            x += panel
        }
    }
}

// ---- a shelf ------------------------------------------------------------------------------------------------

/** A plank: its upper face, its front edge, and how far onto the face the boxes stand. */
internal val PlankFace = 9.dp
internal val PlankEdge = 18.dp
internal val Plank = PlankFace + PlankEdge
internal val StandIn = 6.dp

/** The room between a lamp and the top of the tallest box under it, and between a plank and the next lamp. */
internal val LampRoom = 28.dp
internal val UnderPlank = 22.dp

/** A plank [w] wide with its upper face at [y]: the wood, the light on its edge, and the shade under it. */
private fun CacheDrawScope.plankAt(board: Bitmap?, w: Float, y: Float, cut: Float): DrawScope.() -> Unit {
    val face = PlankFace.toPx()
    val edge = PlankEdge.toPx()
    val top = Maple.cut(board, density, 40f + cut, 44f)
    val front = Maple.cut(board, density, cut, 150f + cut * 0.37f)
    val faceShade = Brush.verticalGradient(listOf(ShelfRoom.Umber.at(0.50f), ShelfRoom.Lamp.at(0.30f)), startY = y, endY = y + face)
    val from = y + face
    val edgeShade = Brush.verticalGradient(
        0f to Color.White.at(0.10f), 0.6f to ShelfRoom.Umber.at(0.08f), 1f to ShelfRoom.Umber.at(0.50f), startY = from, endY = from + edge,
    )
    val under = from + edge
    val fall = 30.dp.toPx()
    val shade = Brush.verticalGradient(listOf(ShelfRoom.Night.at(0.52f), ShelfRoom.Night.at(0f)), startY = under, endY = under + fall)
    val line = 1.dp.toPx()
    return {
        drawRect(shade, Offset(0f, under), Size(w, fall))
        drawRect(top, Offset(0f, y), Size(w, face))
        drawRect(faceShade, Offset(0f, y), Size(w, face))
        drawRect(front, Offset(0f, from), Size(w, edge))
        drawRect(edgeShade, Offset(0f, from), Size(w, edge))
        // the light along the edge's upper corner
        drawRect(Color.White.at(0.5f), Offset(0f, from), Size(w, line))
    }
}

/** The plank alone, its upper face at the top of what this is on. */
internal fun Modifier.plank(board: Bitmap?, cut: Float = 0f): Modifier = drawWithCache {
    val draw = plankAt(board, size.width, 0f, cut)
    onDrawBehind { draw() }
}

/** The lamp under the plank above, [w] wide, and its light on the wall down to [foot]. */
private fun CacheDrawScope.lampOver(w: Float, foot: Float): DrawScope.() -> Unit {
    // each light and shade is painted as far as it reaches, not over the whole shelf
    val pool = Size(w * 0.487f, foot * 0.84f)
    val wall = softLight(w / 2, 0f, pool.width, pool.height, 0f to ShelfRoom.LampGlow.at(0.42f), 0.655f to ShelfRoom.LampGlow.at(0.13f), 1f to ShelfRoom.LampGlow.at(0f))
    val halo = softLight(w / 2, 2.dp.toPx(), w * 0.54f, 24.dp.toPx(), 0f to ShelfRoom.LampGlow.at(0.66f), 0.5f to ShelfRoom.LampGlow.at(0.30f), 1f to ShelfRoom.LampGlow.at(0f))
    val side = Size(w * 0.09f, foot)
    val left = Brush.horizontalGradient(listOf(ShelfRoom.Night.at(0.44f), ShelfRoom.Night.at(0f)), startX = 0f, endX = side.width)
    val right = Brush.horizontalGradient(listOf(ShelfRoom.Night.at(0f), ShelfRoom.Night.at(0.44f)), startX = w - side.width, endX = w)
    val inset = 14.dp.toPx()
    val thick = 3.dp.toPx()
    return {
        drawRect(left, size = side)
        drawRect(right, Offset(w - side.width, 0f), side)
        drawRect(wall, Offset(w / 2 - pool.width, 0f), Size(pool.width * 2, pool.height))
        drawRect(halo, size = Size(w, 26.dp.toPx()))
        drawRoundRect(ShelfRoom.Lamp, Offset(inset, 0f), Size(w - inset * 2, thick), CornerRadius(thick / 2))
    }
}

/**
 * One shelf of the bookcase: its lamp at the top, the light on the wall, and the plank with its upper face at [stand].
 * [cut] is where on the board the plank is cut from, so no two neighbours are alike. [across]: how wide the shelf is,
 * when it is drawn by something narrower than itself; [on]: whether it is drawn at all.
 */
internal fun Modifier.shelfBay(board: Bitmap?, stand: Dp, cut: Float, across: Dp = Dp.Unspecified, on: () -> Boolean = { true }): Modifier = drawWithCache {
    if (!on()) return@drawWithCache onDrawBehind { }
    val w = if (across.isSpecified) across.toPx() else size.width
    val lamp = lampOver(w, stand.toPx())
    val plank = plankAt(board, w, stand.toPx(), cut)
    onDrawBehind { lamp(); plank() }
}

/**
 * A grid's row as a shelf [across] wide: the row's first cell draws it whole, the others stand on it. (A cell knows
 * whether it is the first once it is placed: that is before it is drawn, in the same frame.)
 */
@Composable
internal fun Modifier.gridShelf(across: Dp, stand: Dp, at: Int): Modifier {
    val first = remember { mutableStateOf(false) }
    return onPlaced { first.value = it.positionInParent().x < 1f }
        .shelfBay(Maple.board(), stand, cut = ((at and 7) + 1) * 139f, across = across) { first.value }
}

/** What has scrolled up goes under the header's shade, not off a hard edge. */
@Composable
internal fun HeaderShade(scrolled: () -> Boolean) {
    Box(
        Modifier.fillMaxWidth().height(16.dp).drawBehind {
            if (scrolled()) drawRect(Brush.verticalGradient(listOf(ShelfRoom.Night.at(0.55f), ShelfRoom.Night.at(0f))))
        },
    )
}

/** A paper label hung under a box: its name on two lines' room, so the labels of a shelf are all as tall, and a word under it; [lit]: the gamepad is on it. */
@Composable
internal fun PaperTag(name: String, word: String, ink: Color, modifier: Modifier = Modifier, lit: Boolean = false) {
    Column(
        modifier.drawBehind {
            val down = 2.dp.toPx()
            drawRoundRect(ShelfRoom.Night.at(0.30f), Offset(-down / 2, down), Size(size.width + down, size.height + down / 2), CornerRadius(5.dp.toPx()))
        }.clip(RoundedCornerShape(4.dp)).background(if (lit) ShelfRoom.Yellow else ShelfRoom.Paper).padding(horizontal = 7.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            name, color = ShelfRoom.Ink, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            // (a short name stands in the middle of the room)
            modifier = Modifier.heightIn(min = with(LocalDensity.current) { 32.sp.toDp() }).wrapContentHeight(Alignment.CenterVertically),
        )
        Text(
            word, color = ink, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** The paper label on a plank's edge: a console and how many of its games stand here. */
@Composable
internal fun PlankTag(label: String, count: Int?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
    Row(
        modifier
            .height(PlankEdge)
            .drawBehind { drawRoundRect(ShelfRoom.Umber.at(0.34f), Offset(0f, 1.5.dp.toPx()), size, CornerRadius(4.dp.toPx())) }
            .clip(shape)
            .background(ShelfRoom.Paper)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(label, color = ShelfRoom.Ink, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        if (count != null) Text("$count", color = ShelfRoom.InkSoft, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

// ---- the drawer under the picked game -----------------------------------------------------------------------

/** The front of a drawer: maple with a groove round it, and the shade it throws on what is under it. */
@Composable
internal fun Drawer(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val board = Maple.board()
    Box(
        modifier.drawWithCache {
            val wood = Maple.cut(board, density, 70f, 26f)
            val round = Brush.verticalGradient(
                0f to ShelfRoom.Umber.at(0.36f), 0.09f to ShelfRoom.Lamp.at(0.08f), 0.6f to ShelfRoom.Umber.at(0f), 1f to ShelfRoom.Umber.at(0.40f),
            )
            val fall = 26.dp.toPx()
            val shade = Brush.verticalGradient(listOf(ShelfRoom.Night.at(0.44f), ShelfRoom.Night.at(0f)), startY = size.height, endY = size.height + fall)
            val x = 10.dp.toPx()
            val y = 9.dp.toPx()
            val from = Offset(x, y)
            val groove = Size(size.width - x * 2, size.height - y - 11.dp.toPx())
            val corner = CornerRadius(7.dp.toPx())
            val line = 1.dp.toPx()
            onDrawBehind {
                drawRect(shade, Offset(0f, size.height), Size(size.width, fall))
                drawRect(wood)
                drawRect(round)
                // the groove: its lower edge catches the light
                drawRoundRect(Color.White.at(0.42f), from + Offset(0f, line), groove, corner, Stroke(line))
                drawRoundRect(ShelfRoom.Umber.at(0.42f), from, groove, corner, Stroke(line * 1.4f))
            }
        },
        content = content,
    )
}

/** How wide the frame of a [slate] is. */
private val SlateFrame = 9.dp

/** The Shelf look's panels, on the workshop's page and the others: slates in maple frames. */
internal val SlateFace = PanelFace(SlateFrame) { Modifier.slate(Maple.board()) }

/** A slate in a maple frame hung on the wall: four mitred pieces, the uprights with their grain upright. */
private fun Modifier.slate(board: Bitmap?): Modifier = drawWithCache {
    val f = SlateFrame.toPx()
    val w = size.width
    val h = size.height
    val line = 1.dp.toPx()
    val across = Maple.cut(board, density, 30f, 210f)
    val upright = Maple.cut(board, density, 210f, 30f, upright = true)
    val outer = CornerRadius(8.dp.toPx())
    val inner = CornerRadius(2.dp.toPx())
    val whole = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), outer)) }
    val sides = Path().apply {
        moveTo(0f, 0f); lineTo(f, f); lineTo(f, h - f); lineTo(0f, h); close()
        moveTo(w, 0f); lineTo(w - f, f); lineTo(w - f, h - f); lineTo(w, h); close()
    }
    val at = Offset(f, f)
    val field = Size((w - f * 2).coerceAtLeast(0f), (h - f * 2).coerceAtLeast(0f))
    val ground = Brush.verticalGradient(listOf(ShelfRoom.Well, ShelfRoom.Panel), startY = f, endY = (h - f).coerceAtLeast(f + 1f))
    val fall = 12.dp.toPx().coerceAtMost(field.height)
    val shade = Brush.verticalGradient(listOf(ShelfRoom.Night.at(0.46f), ShelfRoom.Night.at(0f)), startY = f, endY = f + fall.coerceAtLeast(1f))
    onDrawBehind {
        // the shade it throws on the wall
        for (i in 1..4) {
            val out = i * 1.6.dp.toPx()
            drawRoundRect(ShelfRoom.Night.at(0.11f), Offset(-out * 0.6f, out * 0.5f), Size(w + out * 1.2f, h + out), CornerRadius(outer.x + out))
        }
        clipPath(whole) {
            drawRect(across)
            clipPath(sides) { drawRect(upright) }
            // the lower piece and the right one are out of the lamp's light
            drawRect(ShelfRoom.Umber.at(0.20f), Offset(0f, h - f), Size(w, f))
            drawRect(ShelfRoom.Umber.at(0.10f), Offset(w - f, 0f), Size(f, h - f))
            drawRect(Color.White.at(0.45f), size = Size(w, line))
            for ((x, y, dx, dy) in listOf(floatArrayOf(0f, 0f, f, f), floatArrayOf(w, 0f, -f, f), floatArrayOf(0f, h, f, -f), floatArrayOf(w, h, -f, -f))) {
                drawLine(ShelfRoom.Umber.at(0.42f), Offset(x, y), Offset(x + dx, y + dy), line)
            }
        }
        drawRoundRect(ground, at, field, inner)
        drawRect(shade, at, Size(field.width, fall))
        drawRoundRect(ShelfRoom.Umber.at(0.62f), at, field, inner, Stroke(line * 1.4f))
    }
}

/** A paper card in a brass frame. */
internal fun Modifier.brassFrame(): Modifier = drawWithCache {
    val frame = 3.5.dp.toPx()
    val rim = 1.dp.toPx()
    val round = 5.dp.toPx()
    val brass = Brush.verticalGradient(listOf(Color(0xFFE2BE76), ShelfRoom.Brass, Color(0xFFB4873A)), startY = -frame, endY = size.height + frame)
    val hollow = Brush.verticalGradient(listOf(ShelfRoom.Umber.at(0.26f), ShelfRoom.Umber.at(0f)), endY = 6.dp.toPx())
    fun DrawScope.grown(by: Float, down: Float, color: Color) =
        drawRoundRect(color, Offset(-by, -by + down), Size(size.width + by * 2, size.height + by * 2), CornerRadius(round + by))
    onDrawBehind {
        grown(frame + rim * 4, rim * 2, ShelfRoom.Umber.at(0.12f))
        grown(frame + rim * 2.4f, rim * 2, ShelfRoom.Umber.at(0.20f))
        grown(frame + rim, 0f, ShelfRoom.BrassDark)
        drawRoundRect(brass, Offset(-frame, -frame), Size(size.width + frame * 2, size.height + frame * 2), CornerRadius(round + frame))
        drawRoundRect(ShelfRoom.Paper, cornerRadius = CornerRadius(round))
        drawRoundRect(hollow, cornerRadius = CornerRadius(round))
    }
}

/** How thick the lacquered button is, and how far it goes in when pressed. */
private val Thick = 4.dp
private val Travel = 3.dp

/** The main button: yellow lacquer that goes into the wood when pressed. */
@Composable
internal fun LacquerButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val down by animateFloatAsState(if (pressed) 1f else 0f, tween(90), label = "lacquer")
    Row(
        modifier
            .height(60.dp + Thick)
            .drawWithCache {
                val round = CornerRadius(13.dp.toPx())
                val thick = Thick.toPx()
                val tall = size.height - thick
                val face = Brush.verticalGradient(listOf(ShelfRoom.YellowLight, ShelfRoom.YellowDark), endY = tall)
                val line = 1.dp.toPx()
                val soft = 3.dp.toPx()
                onDrawBehind {
                    val press = Travel.toPx() * down
                    // its shade on the wood
                    drawRoundRect(ShelfRoom.Umber.at(0.16f), Offset(-soft, thick + press), Size(size.width + soft * 2, tall + soft * 2.4f - press), round)
                    drawRoundRect(ShelfRoom.Umber.at(0.24f), Offset(-line, thick + press), Size(size.width + line * 2, tall + soft - press), round)
                    drawRoundRect(ShelfRoom.YellowSide, Offset(0f, thick), Size(size.width, tall), round)
                    drawRoundRect(face, Offset(0f, press), Size(size.width, tall), round)
                    drawRect(Color.White.at(0.62f), Offset(round.x, press), Size(size.width - round.x * 2, line))
                }
            }
            .clickable(touch, indication = null, role = Role.Button) { view.switchTap(); onClick() }
            .graphicsLayer { translationY = Travel.toPx() * down }
            .padding(start = 15.dp, end = 21.dp, bottom = Thick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(27.dp), tint = ShelfRoom.Ink)
        Spacer(Modifier.width(5.dp))
        Text(label, color = ShelfRoom.Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
    }
}

/** The drawer's brass knob: a game's options. */
@Composable
internal fun BrassKnob(label: String, onClick: () -> Unit) {
    val view = LocalView.current
    Box(
        Modifier
            .size(48.dp)
            .drawWithCache {
                val r = 23.dp.toPx()
                val c = Offset(size.width / 2, size.height / 2)
                val drop = 3.dp.toPx()
                val shade = softLight(c.x, c.y + drop, r * 1.22f, r * 1.22f, 0f to ShelfRoom.Umber.at(0.7f), 0.72f to ShelfRoom.Umber.at(0.55f), 1f to ShelfRoom.Umber.at(0f))
                val brass = Brush.radialGradient(
                    0f to ShelfRoom.BrassLight, 0.46f to Color(0xFFDDB05A), 1f to Color(0xFF9C6E22), center = c + Offset(-r * 0.3f, -r * 0.45f), radius = r * 1.6f,
                )
                onDrawBehind {
                    drawRect(shade, Offset(-drop * 2, -drop), Size(size.width + drop * 4, size.height + drop * 4))
                    drawCircle(brass, r, c)
                    drawCircle(ShelfRoom.Umber.at(0.35f), r, c, style = Stroke(0.8.dp.toPx()))
                }
            }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label) { view.switchTap(); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.MoreHoriz, label, Modifier.size(23.dp), tint = Color(0xFF4A3208)) }
}

// ---- the niche beside the shelves ---------------------------------------------------------------------------

/** The width of the board that stands between the shelves and the niche. */
internal val NichePost = 12.dp

/** The niche's wall, the lamp over it with its cone of light down to [foot], and the upright board at its left. */
internal fun Modifier.niche(board: Bitmap?, lampAt: Dp, foot: Dp): Modifier = shelfWall(ShelfRoom.Niche, Color(0xFF1E3A53)).drawWithCache {
    val post = NichePost.toPx()
    val mid = post + (size.width - post) / 2
    val y = lampAt.toPx()
    val reach = (size.height - foot.toPx() - y).coerceAtLeast(1f)
    val cone = softLight(
        mid, y, (size.width - post) * 0.62f, reach * 0.94f,
        0f to ShelfRoom.LampGlow.at(0.62f), 0.48f to ShelfRoom.LampGlow.at(0.20f), 0.92f to ShelfRoom.LampGlow.at(0f),
    )
    val wood = Maple.cut(board, density, 210f, 60f, upright = true)
    val round = Brush.horizontalGradient(listOf(Color.White.at(0.30f), ShelfRoom.Umber.at(0f), ShelfRoom.Umber.at(0.36f)), endX = post)
    val shade = Brush.horizontalGradient(listOf(ShelfRoom.Night.at(0.5f), ShelfRoom.Night.at(0f)), startX = post, endX = post + 18.dp.toPx())
    val bar = Size(86.dp.toPx(), 9.dp.toPx())
    val brass = Brush.verticalGradient(listOf(ShelfRoom.BrassDark, Color(0xFFE7C06E)), startY = y - bar.height, endY = y)
    val glow = softLight(mid, y, bar.width * 0.8f, 26.dp.toPx(), 0f to ShelfRoom.Lamp.at(0.85f), 1f to ShelfRoom.Lamp.at(0f))
    onDrawBehind {
        drawRect(shade, Offset(post, 0f), Size(18.dp.toPx(), size.height))
        drawRect(cone, Offset(post, y), Size(size.width - post, reach))
        drawRect(glow, Offset(mid - bar.width, y), Size(bar.width * 2, 28.dp.toPx()))
        drawRoundRect(brass, Offset(mid - bar.width / 2, y - bar.height), bar, CornerRadius(3.dp.toPx()))
        drawRect(wood, size = Size(post, size.height))
        drawRect(round, size = Size(post, size.height))
    }
}

/** The small plank the picked game stands on in the niche. */
internal fun Modifier.nicheStand(board: Bitmap?): Modifier = drawWithCache {
    val round = CornerRadius(3.dp.toPx())
    val wood = Maple.cut(board, density, 300f, 96f)
    val face = PlankFace.toPx() / size.height
    val light = Brush.verticalGradient(
        0f to ShelfRoom.Umber.at(0.42f), face to ShelfRoom.Lamp.at(0.40f), face + 0.01f to Color.White.at(0.12f), 1f to ShelfRoom.Umber.at(0.46f),
    )
    val fall = 20.dp.toPx()
    val shade = softLight(size.width / 2, size.height, size.width * 0.56f, fall, 0f to ShelfRoom.Night.at(0.6f), 1f to ShelfRoom.Night.at(0f))
    onDrawBehind {
        drawRect(shade, Offset(-fall, size.height), Size(size.width + fall * 2, fall))
        drawRoundRect(wood, cornerRadius = round)
        drawRoundRect(light, cornerRadius = round)
    }
}

// ---- small pieces -------------------------------------------------------------------------------------------

/** A piece of maple let into what is round it: the mark of the chosen one ([on]: how much of it is there). */
internal fun Modifier.mapleChip(board: Bitmap?, on: () -> Float): Modifier = drawWithCache {
    val wood = Maple.cut(board, density, 90f, 208f)
    val light = Brush.verticalGradient(0f to Color.White.at(0.36f), 0.3f to Color.White.at(0f), 1f to ShelfRoom.Umber.at(0.26f))
    onDrawBehind {
        val a = on()
        if (a < 0.01f) return@onDrawBehind
        drawRect(wood, alpha = a)
        drawRect(light, alpha = a)
    }
}

/** A square-cornered button of the Shelf look: the chosen one is maple. */
@Composable
internal fun ShelfChip(label: String, chosen: Boolean, ground: Color = ShelfRoom.Night.copy(alpha = 0.32f), onClick: () -> Unit) {
    val board = Maple.board()
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(if (chosen) Modifier.mapleChip(board) { 1f } else Modifier.background(ground))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (chosen) ShelfRoom.Ink else Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
