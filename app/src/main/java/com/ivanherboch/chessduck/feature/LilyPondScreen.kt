package com.ivanherboch.chessduck.feature

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivanherboch.chessduck.R
import com.ivanherboch.chessduck.chess.fileOf
import com.ivanherboch.chessduck.chess.rankOf
import com.ivanherboch.chessduck.chess.sqName
import com.ivanherboch.chessduck.data.SettingsRepository
import com.ivanherboch.chessduck.ui.ButtonVariant
import com.ivanherboch.chessduck.ui.DuckButton
import com.ivanherboch.chessduck.ui.DuckIconButton
import com.ivanherboch.chessduck.ui.DuckRadius
import com.ivanherboch.chessduck.ui.LocalDuck
import com.ivanherboch.chessduck.ui.LocalFeedback
import com.ivanherboch.chessduck.ui.icons.Replay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Durées des animations (ms) : saut du canard, feuille qui coule. */
private const val HOP_MS = 380
private const val SINK_MS = 760

private val LilySaver = listSaver<LilyPondState, Long>(
    save = { listOf(it.duckSq.toLong(), it.sunkMask, it.lastFrom.toLong(), if (it.facingRight) 1L else 0L) },
    restore = { LilyPondState(it[0].toInt(), it[1], it[2].toInt(), it[3] == 1L) },
)

/**
 * La mare aux 64 nénuphars, en plein écran : la grille occupe toute la largeur (portrait) ou toute la hauteur
 * (paysage). Le score et le record restent visibles ; une seule commande, « Recommencer ».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LilyPondScreen(prefs: SettingsRepository, onClose: () -> Unit) {
    val c = LocalDuck.current
    val fb = LocalFeedback.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onClose)
    val storedBest by remember(prefs) { prefs.settings.map { it.lilyBest }.distinctUntilChanged() }.collectAsStateWithLifecycle(initialValue = -1)
    var game by rememberSaveable(stateSaver = LilySaver) { mutableStateOf(LilyPondState.start()) }
    // Record au lancement de la partie : « Nouveau record ! » dès qu'il est dépassé (pas dès la première partie).
    var bestAtStart by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(storedBest) { if (bestAtStart < 0 && storedBest >= 0) bestAtStart = storedBest }
    val hop = remember { Animatable(1f) }
    val sink = remember { Animatable(1f) }
    val endFx = remember { Animatable(if (game.finished) 1f else 0f) }
    val waves = rememberInfiniteTransition(label = "mare")
    val pulse = waves.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "halo")
    val bob = waves.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "flotte")
    val flow = waves.animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "reflets")
    val duck = ImageBitmap.imageResource(R.drawable.mascot)

    val score = game.visitedCount
    val record = max(max(storedBest, 0), score)
    val newRecord = bestAtStart > 0 && score > bestAtStart

    fun jump(to: Int) {
        val next = game.jumpTo(to)
        if (next === game) return
        val crossed = bestAtStart > 0 && next.visitedCount == bestAtStart + 1
        game = next
        fb?.pondJump()
        if (next.visitedCount > storedBest) scope.launch { withContext(NonCancellable) { prefs.setLilyBest(next.visitedCount) } }
        scope.launch { hop.snapTo(0f); hop.animateTo(1f, tween(HOP_MS, easing = FastOutSlowInEasing)) }
        scope.launch { sink.snapTo(0f); sink.animateTo(1f, tween(SINK_MS, easing = LinearEasing)) }
        if (crossed && !next.finished) fb?.pondRecord()
        if (next.finished) scope.launch {
            endFx.snapTo(0f)
            delay(HOP_MS.toLong())
            if (next.wonAll) fb?.pondRecord() else fb?.pondSplash()
            endFx.animateTo(1f, tween(if (next.wonAll) 2600 else 1400, easing = LinearOutSlowInEasing))
        }
    }

    fun restart() {
        game = LilyPondState.start()
        bestAtStart = max(storedBest, 0)
        scope.launch { hop.snapTo(1f); sink.snapTo(1f); endFx.snapTo(0f) }
    }

    val board: @Composable (Modifier) -> Unit = { m -> PondBoard(game, hop, sink, endFx, pulse, bob, flow, duck, ::jump, m) }
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DuckIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Quitter la mare", onClose)
            Text(
                "La Mare aux 64 Nénuphars", color = c.text, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 8.dp).weight(1f).semantics { heading() },
            )
        }
    }
    val scores: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Score : $score / 64", c.surfaceHi, c.text)
            Pill("Record : $record", if (newRecord) c.goldRole.fill else c.surfaceHi, if (newRecord) c.goldRole.onFill else c.text)
            if (newRecord) Pill("Nouveau record !", c.goldRole.fill, c.goldRole.onFill)
        }
    }
    val footer: @Composable ColumnScope.() -> Unit = {
        Text(
            when {
                game.finished -> LilyPondState.verdict(game)
                score == 1 -> "Sautez en L, comme le cavalier : touchez un nénuphar qui brille. Chaque nénuphar quitté coule !"
                else -> "Choisissez bien : un nénuphar quitté coule pour de bon."
            },
            color = if (game.finished) c.text else c.muted, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        DuckButton(
            "Recommencer", ::restart, Modifier.fillMaxWidth(), icon = Icons.Rounded.Replay,
            accent = if (game.finished) c.green else null, filled = game.finished,
            variant = if (game.finished) null else ButtonVariant.OUTLINED,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding()) {
        if (maxWidth > maxHeight) {
            // Paysage : la mare prend toute la hauteur à gauche ; score, message et bouton à droite.
            Row(Modifier.fillMaxSize().padding(8.dp)) {
                board(Modifier.fillMaxHeight().aspectRatio(1f))
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    header()
                    scores()
                    Spacer(Modifier.weight(1f))
                    footer()
                }
            }
        } else {
            // Portrait : la mare prend toute la largeur ; l'ensemble est groupé au centre de l'écran. Si la hauteur manque
            // (grande police), seule la grille se réduit.
            Column(
                Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                header()
                scores()
                Box(Modifier.fillMaxWidth().weight(1f, fill = false), contentAlignment = Alignment.Center) { board(Modifier.aspectRatio(1f)) }
                footer()
            }
        }
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Centre de la case [sq] (rangée 8 en haut, comme l'échiquier vu des Blancs). */
private fun center(sq: Int, cell: Float) = Offset((fileOf(sq) + 0.5f) * cell, (7 - rankOf(sq) + 0.5f) * cell)

/** Orientation de l'encoche d'un nénuphar : variée mais fixe pour chaque case. */
private fun notchAngle(sq: Int) = ((sq * 137 + 40) % 360).toFloat()

/** Quelques nénuphars portent une petite fleur de lotus. */
private fun hasLotus(sq: Int) = (sq * 7 + 3) % 11 == 0

/** Feuille ronde avec son encoche en V (pointe au centre). */
private fun leafPath(c: Offset, r: Float, angle: Float): Path = Path().apply {
    val notch = 28f
    arcTo(Rect(c, r), angle + notch / 2, 360f - notch, forceMoveTo = true)
    lineTo(c.x, c.y)
    close()
}

private fun DrawScope.drawLeaf(c: Offset, r: Float, sq: Int, alpha: Float = 1f, path: Path = leafPath(c, r, notchAngle(sq)), brush: Brush? = null) {
    drawCircle(PondColors.shadow, r, c + Offset(r * 0.08f, r * 0.14f), alpha = alpha)
    drawPath(path, brush ?: leafBrush(c, r), alpha = alpha)
    val a0 = notchAngle(sq)
    for (k in 1..6) {
        val a = Math.toRadians((a0 + k * 360f / 7f).toDouble())
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(PondColors.leafVein, c + d * (r * 0.14f), c + d * (r * 0.86f), strokeWidth = r * 0.045f, alpha = alpha)
    }
}

private fun leafBrush(c: Offset, r: Float) =
    Brush.radialGradient(listOf(PondColors.leafLight, PondColors.leafDark), center = c - Offset(r * 0.35f, r * 0.35f), radius = r * 1.6f)

private fun DrawScope.drawLotus(c: Offset, r: Float, sq: Int) {
    val p = c + Offset(r * 0.42f, -r * 0.38f)
    val petal = Size(r * 0.22f, r * 0.42f)
    for (k in 0 until 6) {
        rotate(k * 60f + sq * 11f, pivot = p) {
            drawOval(if (k % 2 == 0) PondColors.lotusPink else PondColors.lotusWhite, p - Offset(petal.width / 2, petal.height), petal)
        }
    }
    drawCircle(PondColors.gold, r * 0.09f, p)
}

private fun starPath(c: Offset, r: Float, turn: Float): Path = Path().apply {
    for (i in 0 until 10) {
        val a = Math.toRadians((turn + i * 36f - 90f).toDouble())
        val rr = if (i % 2 == 0) r else r * 0.45f
        val p = Offset(c.x + rr * cos(a).toFloat(), c.y + rr * sin(a).toFloat())
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

/**
 * La mare : une couche fixe (eau, damier, nénuphars à flot), dans son propre calque, redessinée seulement après un
 * saut ; une couche animée légère par-dessus (reflets, halos, canard, feuille qui coule, éclaboussures) ; enfin 64
 * cases sémantiques pour TalkBack et un unique détecteur de toucher.
 */
@Composable
private fun PondBoard(
    game: LilyPondState,
    hop: Animatable<Float, *>,
    sink: Animatable<Float, *>,
    endFx: Animatable<Float, *>,
    pulse: State<Float>,
    bob: State<Float>,
    flow: State<Float>,
    duck: ImageBitmap,
    onJump: (Int) -> Unit,
    modifier: Modifier,
) {
    val jumpNow by rememberUpdatedState(onJump)
    val current by rememberUpdatedState(game)
    Box(modifier.clip(RoundedCornerShape(DuckRadius.M))) {
        // Couche fixe : seuls les nénuphars à flot qui ne bougent pas (ni sous le canard, ni en train de couler).
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawWithCache {
                val cell = size.width / 8f
                val r = cell * 0.42f
                val water = Brush.verticalGradient(listOf(PondColors.waterLight, PondColors.waterDeep))
                val leaves = (0 until 64).filter { !game.isSunk(it) && it != game.duckSq }
                val paths = leaves.associateWith { leafPath(center(it, cell), r, notchAngle(it)) }
                val brushes = leaves.associateWith { leafBrush(center(it, cell), r) }
                onDrawBehind {
                    drawRect(water)
                    // Damier discret : la géométrie des sauts en L se lit d'un coup d'œil.
                    for (sq in 0 until 64) if ((fileOf(sq) + rankOf(sq)) % 2 == 0) {
                        drawRect(PondColors.waterCheck, Offset(fileOf(sq) * cell, (7 - rankOf(sq)) * cell), Size(cell, cell))
                    }
                    for (sq in leaves) {
                        val ctr = center(sq, cell)
                        drawLeaf(ctr, r, sq, path = paths.getValue(sq), brush = brushes.getValue(sq))
                        if (hasLotus(sq)) drawLotus(ctr, r, sq)
                    }
                }
            },
        )
        // Couche animée : redessinée à chaque image, mais quelques formes seulement.
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                val g = current
                val cell = size.width / 8f
                val r = cell * 0.42f
                // Reflets qui glissent sur l'eau.
                val fl = flow.value
                for (k in 0..2) {
                    val x = ((fl + k / 3f) % 1f) * size.width * 1.3f - size.width * 0.25f
                    drawOval(Color.White.copy(alpha = 0.07f), Offset(x, size.height * (0.18f + 0.3f * k)), Size(cell * 2.4f, cell * 0.3f))
                }
                // Nénuphars atteignables : halo doré qui respire.
                val p = pulse.value
                if (!g.finished) for (sq in g.legalJumps) {
                    val ctr = center(sq, cell)
                    drawCircle(PondColors.halo, r * (1.1f + 0.08f * p), ctr, alpha = 0.16f + 0.14f * p)
                    drawCircle(PondColors.halo, r * (1.04f + 0.08f * p), ctr, alpha = 0.75f + 0.25f * p, style = Stroke(cell * 0.055f))
                }
                // Nénuphar quitté : il s'enfonce, entouré de ronds dans l'eau et de bulles.
                val s = sink.value
                if (g.lastFrom >= 0 && s < 1f) {
                    val ctr = center(g.lastFrom, cell)
                    val k = ((s - 0.12f) / 0.88f).coerceIn(0f, 1f)
                    drawLeaf(ctr, r * (1f - 0.55f * k), g.lastFrom, alpha = 1f - k)
                    for (i in 0..2) {
                        val rp = (k * 1.3f - i * 0.18f).coerceIn(0f, 1f)
                        if (rp > 0f) drawCircle(PondColors.ripple, r * (0.6f + rp * 1.05f), ctr, alpha = (1f - rp) * 0.7f, style = Stroke(cell * 0.03f))
                    }
                    for (i in 0..3) {
                        val bx = ctr.x + (i - 1.5f) * r * 0.3f
                        val by = ctr.y + r * 0.2f - k * r * (0.6f + 0.15f * i)
                        drawCircle(PondColors.ripple, cell * (0.03f + 0.01f * (i % 2)), Offset(bx, by), alpha = (1f - k) * 0.9f)
                    }
                }
                val t = hop.value
                val e = endFx.value
                val plouf = g.finished && !g.wonAll
                // Nénuphar sous le canard : petit rebond à l'atterrissage, ou bascule quand il n'y a plus d'issue.
                run {
                    val ctr = center(g.duckSq, cell)
                    if (plouf) {
                        if (e < 1f) withTransform({ scale(1f, 1f - 0.65f * e, pivot = ctr) }) { drawLeaf(ctr, r, g.duckSq, alpha = 1f - e) }
                    } else {
                        val b = if (t > 0.78f) sin(PI * (t - 0.78f) / 0.22f).toFloat() else 0f
                        drawLeaf(ctr, r * (1f - 0.1f * b), g.duckSq)
                        if (hasLotus(g.duckSq)) drawLotus(ctr, r * (1f - 0.1f * b), g.duckSq)
                    }
                }
                // Le canard : saut en arc avec son ombre sur l'eau, puis il flotte.
                val to = center(g.duckSq, cell)
                val from = if (g.lastFrom >= 0 && t < 1f) center(g.lastFrom, cell) else to
                val pos = from + (to - from) * t
                val lift = if (from != to) sin(PI * t).toFloat() * cell * 0.55f else 0f
                val liftRatio = lift / (cell * 0.55f)
                drawOval(
                    PondColors.shadow.copy(alpha = 0.35f * (1f - 0.5f * liftRatio)),
                    pos + Offset(-cell * 0.28f * (1f - 0.35f * liftRatio), r * 0.5f), Size(cell * 0.56f * (1f - 0.35f * liftRatio), cell * 0.16f),
                )
                // Le canard tient dans sa case (rangée du haut comprise) : base un peu sous le centre du nénuphar.
                val side = cell * 0.9f
                val bobY = (bob.value - 0.5f) * cell * 0.04f
                val sinkY = if (plouf) cell * 0.2f * min(1f, e * 2f) else 0f
                val tilt = if (plouf) -14f * min(1f, e * 2f) else 0f
                val squash = if (t > 0.85f) 1f - 0.12f * sin(PI * (t - 0.85f) / 0.15f).toFloat() else 1f
                val anchor = Offset(pos.x, pos.y + side * 0.45f - lift + bobY + sinkY)
                withTransform({
                    rotate(tilt, pivot = anchor)
                    scale(if (g.facingRight) -1f else 1f, squash, pivot = anchor)
                }) {
                    drawImage(
                        duck, dstOffset = IntOffset((anchor.x - side / 2).toInt(), (anchor.y - side).toInt()),
                        dstSize = IntSize(side.toInt(), side.toInt()), filterQuality = FilterQuality.Medium,
                    )
                }
                if (plouf) {
                    // Il flotte, l'air penaud : la base dans l'eau, des ronds autour, et la gerbe du « Plouf ! ».
                    val w = min(1f, e * 2f)
                    drawOval(PondColors.waterLight.copy(alpha = 0.85f * w), Offset(anchor.x - side * 0.42f, anchor.y - side * 0.2f), Size(side * 0.84f, side * 0.34f))
                    for (i in 0..2) {
                        val rp = ((flow.value * 5f + i / 3f) % 1f)
                        drawCircle(PondColors.ripple, side * (0.45f + rp * 0.5f), Offset(anchor.x, anchor.y - side * 0.03f), alpha = (1f - rp) * 0.5f * w, style = Stroke(cell * 0.025f))
                    }
                    if (e < 1f) for (i in 0 until 12) {
                        val a = Math.toRadians((i * 30.0 + 15.0))
                        val v = cell * (0.55f + 0.08f * (i * 7 % 5))
                        val dp = Offset(anchor.x + cos(a).toFloat() * v * e, anchor.y - side * 0.1f - abs(sin(a).toFloat()) * v * 1.3f * e + cell * 1.4f * e * e)
                        drawCircle(PondColors.ripple, cell * 0.045f, dp, alpha = 1f - e)
                    }
                }
                if (g.wonAll) {
                    // Tour parfait : couronne dorée et pluie d'étoiles.
                    val top = Offset(anchor.x, anchor.y - side * 1.02f)
                    val cw = side * 0.42f
                    val crown = Path().apply {
                        moveTo(top.x - cw / 2, top.y)
                        lineTo(top.x - cw / 2, top.y - cw * 0.45f); lineTo(top.x - cw / 4, top.y - cw * 0.2f)
                        lineTo(top.x, top.y - cw * 0.55f); lineTo(top.x + cw / 4, top.y - cw * 0.2f)
                        lineTo(top.x + cw / 2, top.y - cw * 0.45f); lineTo(top.x + cw / 2, top.y); close()
                    }
                    drawPath(crown, PondColors.gold, alpha = min(1f, e * 3f))
                    if (e < 1f) for (i in 0 until 28) {
                        val x = ((i * 0.37f + 0.11f) % 1f) * size.width
                        val y = (-0.1f + e * 1.25f - (i * 0.29f % 0.4f)) * size.height
                        if (y > -cell && y < size.height + cell) {
                            drawPath(starPath(Offset(x, y), cell * 0.13f, e * 360f + i * 25f), if (i % 3 == 0) Color.White else PondColors.gold, alpha = 1f - max(0f, e - 0.8f) / 0.2f)
                        }
                    }
                }
            },
        )
        // 64 cases pour TalkBack (coordonnée et état) ; un seul détecteur de toucher pour toute la mare.
        Column(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures { o ->
                    val cell = size.width / 8f
                    val f = (o.x / cell).toInt()
                    val row = (o.y / cell).toInt()
                    if (f in 0..7 && row in 0..7) jumpNow((7 - row) * 8 + f)
                }
            },
        ) {
            val legal = game.legalJumps
            for (row in 0..7) Row(Modifier.weight(1f).fillMaxWidth()) {
                for (col in 0..7) {
                    val sq = (7 - row) * 8 + col
                    val state = when {
                        sq == game.duckSq -> "canard"
                        game.isSunk(sq) -> "eau"
                        sq in legal -> "nénuphar atteignable"
                        else -> "nénuphar"
                    }
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics {
                            contentDescription = "${sqName(sq)}, $state"
                            if (sq in legal) onClick("Sauter sur ce nénuphar") { jumpNow(sq); true }
                        },
                    )
                }
            }
        }
    }
}
