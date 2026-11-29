package com.ivanherboch.chessduck.feature

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivanherboch.chessduck.R
import com.ivanherboch.chessduck.chess.fileOf
import com.ivanherboch.chessduck.chess.rankOf
import com.ivanherboch.chessduck.chess.sqName
import com.ivanherboch.chessduck.data.SettingsRepository
import com.ivanherboch.chessduck.ui.DuckRadius
import com.ivanherboch.chessduck.ui.Fredoka
import com.ivanherboch.chessduck.ui.ChessDuckTheme
import com.ivanherboch.chessduck.ui.LocalDuck
import com.ivanherboch.chessduck.ui.icons.Logout
import androidx.compose.ui.draw.blur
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

/** Textes en Fredoka, comme le mode enfant. */
private fun pondText(size: Int, weight: FontWeight = FontWeight.Bold, color: Color = PondColors.ink) =
    TextStyle(fontFamily = Fredoka, fontWeight = weight, fontSize = size.sp, color = color)

/**
 * La mare aux 64 nénuphars, en plein écran, dans un décor de ciel et d'herbe inspiré du mode enfant : la grille
 * occupe toute la largeur (portrait) ou toute la hauteur (paysage) ; score et record dans deux cartes ; la mascotte
 * commente la partie ; une seule commande, « Recommencer ».
 */
@Composable
internal fun LilyPondScreen(prefs: SettingsRepository, onClose: () -> Unit) {
    // La mare vit dans le thème du mode enfant (couleurs claires, police Fredoka), quel que soit le thème choisi ;
    // seule la barre d'état suit le thème de l'application (ses icônes claires en Nuit).
    val darkBars = LocalDuck.current.dark
    ChessDuckTheme(dark = false, kid = true) { PondContent(prefs, onClose, darkBars) }
}

/** Confirmation demandée (comme dans le mode enfant) avant de perdre une partie en cours. */
private enum class PondAsk { RESTART, QUIT }

@Composable
private fun PondContent(prefs: SettingsRepository, onClose: () -> Unit, darkBars: Boolean) {
    val fb = LocalFeedback.current
    val scope = rememberCoroutineScope()
    var ask by rememberSaveable { mutableStateOf<PondAsk?>(null) }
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

    // Une partie entamée et pas finie : on demande avant de la perdre (sinon, rien à perdre, on agit tout de suite).
    val inProgress = score > 1 && !game.finished
    val askQuit: () -> Unit = { if (inProgress) ask = PondAsk.QUIT else onClose() }
    val askRestart: () -> Unit = { if (inProgress) ask = PondAsk.RESTART else restart() }
    BackHandler(onBack = askQuit)

    val board: @Composable (Modifier) -> Unit = { m ->
        // Mare encadrée d'herbe, comme l'échiquier du mode enfant dans son cadre.
        val frame = RoundedCornerShape(DuckRadius.Kid)
        Box(m.shadow(8.dp, frame).clip(frame).background(PondColors.grass).border(3.dp, PondColors.grassDark, frame).padding(6.dp)) {
            PondBoard(game, hop, sink, endFx, pulse, bob, flow, ::jump, Modifier.fillMaxSize().clip(RoundedCornerShape(DuckRadius.Kid - 6.dp)))
        }
    }
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Bouton rond blanc, comme la pilule « Quitter » du mode enfant.
            Box(
                Modifier.size(48.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(Color.White).border(2.dp, PondColors.bubbleEdge, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Quitter la mare") { askQuit() }
                    .semantics { contentDescription = "Quitter la mare" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = PondColors.inkSoft) }
            Text(
                "La Mare aux 64 Nénuphars", style = pondText(22),
                modifier = Modifier.padding(start = 12.dp).weight(1f).semantics { heading() },
            )
        }
    }
    val scores: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScoreCard("🦆 Score", "$score / 64", PondColors.scoreEdge, Color.White, PondColors.ink, Modifier.weight(1f))
            ScoreCard(
                if (newRecord) "✨ Nouveau record !" else "🏆 Record", "$record",
                PondColors.recordEdge, if (newRecord) PondColors.recordFill else Color.White,
                if (newRecord) PondColors.recordInk else PondColors.ink, Modifier.weight(1f),
            )
        }
    }
    val footer: @Composable ColumnScope.() -> Unit = {
        // La mascotte commente la partie dans une bulle, comme dans le mode enfant.
        val bubble = RoundedCornerShape(DuckRadius.Kid)
        val edge = when {
            game.wonAll || newRecord -> PondColors.recordEdge
            game.finished -> PondColors.waterLight
            else -> PondColors.bubbleEdge
        }
        Row(
            Modifier.fillMaxWidth().shadow(6.dp, bubble).clip(bubble).background(Color.White).border(3.dp, edge, bubble)
                .heightIn(min = 64.dp).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.mascot), contentDescription = null, modifier = Modifier.size(44.dp))
            Text(
                when {
                    game.wonAll -> "👑 " + LilyPondState.verdict(game)
                    game.finished -> "💦 " + LilyPondState.verdict(game)
                    score == 1 -> "Sautez en L, comme le cavalier : touchez un nénuphar qui brille. Chaque nénuphar quitté coule !"
                    newRecord -> "Nouveau record ! Continuez, la mare est encore grande."
                    else -> "Choisissez bien : un nénuphar quitté coule pour de bon."
                },
                style = pondText(16, FontWeight.Medium), modifier = Modifier.padding(start = 10.dp),
            )
        }
        KidButton(
            "Recommencer", if (game.finished) KidGreen else KidBlue, askRestart, Modifier.fillMaxWidth().padding(top = 10.dp),
            icon = Icons.Rounded.Replay,
        )
    }

    // Bandeau sous la barre d'état en thème Nuit : ses icônes claires restent visibles au-dessus du ciel.
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()
    Box(Modifier.fillMaxSize()) {
    BoxWithConstraints(
        Modifier.fillMaxSize().then(if (ask != null) Modifier.blur(14.dp) else Modifier).drawWithCache {
            val sky = Brush.verticalGradient(listOf(PondColors.skyTop, PondColors.skyBottom))
            onDrawBehind {
                drawRect(sky)
                drawClouds(size)
                if (darkBars && statusBar > 0f) drawRect(KidBlue.first, size = Size(size.width, statusBar))
            }
        }.safeDrawingPadding(),
    ) {
        if (maxWidth > maxHeight) {
            // Paysage : la mare prend toute la hauteur à gauche ; score, bulle et bouton à droite.
            Row(Modifier.fillMaxSize().padding(8.dp)) {
                board(Modifier.fillMaxHeight().aspectRatio(1f))
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    header()
                    scores()
                    Spacer(Modifier.weight(1f))
                    footer()
                }
            }
        } else {
            // Portrait : la mare prend toute la largeur ; l'ensemble est groupé au centre. Si la hauteur manque
            // (grande police), seule la grille se réduit.
            Column(
                Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Box(Modifier.padding(horizontal = 4.dp)) { header() }
                Box(Modifier.padding(horizontal = 4.dp)) { scores() }
                Box(Modifier.fillMaxWidth().weight(1f, fill = false), contentAlignment = Alignment.Center) { board(Modifier.aspectRatio(1f)) }
                Column(Modifier.padding(horizontal = 4.dp)) { footer() }
            }
        }
    }
    // Confirmations au style du mode enfant : l'écran se floute derrière la boîte.
    when (ask) {
        PondAsk.QUIT -> KidConfirm(
            "Quitter la mare ?", "La partie en cours sera perdue. Votre record est gardé.",
            "Oui, quitter", Icons.AutoMirrored.Rounded.Logout, onStay = { ask = null }, onGo = { ask = null; onClose() },
        )
        PondAsk.RESTART -> KidConfirm(
            "Recommencer la partie ?", "Le canard repart d'un nouveau nénuphar : la partie en cours sera perdue.",
            "Oui, recommencer", Icons.Rounded.Replay, onStay = { ask = null }, onGo = { ask = null; restart() },
        )
        null -> Unit
    }
    }
}

/** Nuages ronds et doux en haut du ciel. */
private fun DrawScope.drawClouds(size: Size) {
    val u = min(size.width, size.height) * 0.06f
    for ((cx, cy, k) in listOf(Triple(0.18f, 0.06f, 1f), Triple(0.72f, 0.12f, 1.25f), Triple(0.9f, 0.34f, 0.8f), Triple(0.08f, 0.42f, 0.7f))) {
        val o = Offset(size.width * cx, size.height * cy)
        val r = u * k
        drawCircle(PondColors.cloud, r, o)
        drawCircle(PondColors.cloud, r * 0.8f, o + Offset(-r * 1.0f, r * 0.25f))
        drawCircle(PondColors.cloud, r * 0.85f, o + Offset(r * 1.05f, r * 0.2f))
        drawCircle(PondColors.cloud, r * 0.6f, o + Offset(r * 0.3f, -r * 0.55f))
    }
}

/** Carte de score, façon carte de pièce du mode enfant : fond blanc, bordure colorée, petite ombre. */
@Composable
private fun ScoreCard(label: String, value: String, edge: Color, fill: Color, ink: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(DuckRadius.Kid)
    Column(
        modifier.shadow(6.dp, shape).clip(shape).background(fill).border(3.dp, edge, shape).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AutoLine(label, pondText(15, FontWeight.Medium, ink), 11)
        AutoLine(value, pondText(28, FontWeight.Bold, ink), 14)
    }
}

/** Une ligne qui se réduit (jusqu'à [minSp]) plutôt que d'être coupée. */
@Composable
private fun AutoLine(text: String, style: TextStyle, minSp: Int) {
    BasicText(
        text, style = style.copy(textAlign = TextAlign.Center), maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = minSp.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

/** Centre de la case [sq] (rangée 8 en haut, comme l'échiquier vu des Blancs). */
private fun cellCenter(sq: Int, cell: Float) = Offset((fileOf(sq) + 0.5f) * cell, (7 - rankOf(sq) + 0.5f) * cell)

/** Nombre pseudo-aléatoire fixe (0..1) par case : chaque nénuphar a sa taille, sa teinte et sa place, toujours les mêmes. */
private fun noise(sq: Int, salt: Int): Float {
    var x = sq * 374_761_393 + salt * 668_265_263
    x = (x xor (x ushr 13)) * 1_274_126_177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65_535f
}

/** Nénuphar de la case [sq] : légèrement décalé et de taille variable, pour un aspect naturel. */
private fun leafCenter(sq: Int, cell: Float) = cellCenter(sq, cell) + Offset((noise(sq, 1) - 0.5f) * cell * 0.08f, (noise(sq, 2) - 0.5f) * cell * 0.08f)
private fun leafRadius(sq: Int, cell: Float) = cell * (0.40f + 0.04f * noise(sq, 3))
private fun slitAngle(sq: Int) = noise(sq, 5) * 360f

/** Quelques nénuphars portent une petite fleur de lotus. */
private fun hasLotus(sq: Int) = (sq * 7 + 3) % 11 == 0

/** Feuille ronde fendue jusqu'au centre par une fente fine (comme un vrai nénuphar, pas une part de fromage). */
private fun leafPath(c: Offset, r: Float, angle: Float): Path = Path().apply {
    val slit = 9f
    arcTo(Rect(c, r), angle + slit / 2, 360f - slit, forceMoveTo = true)
    lineTo(c.x, c.y)
    close()
}

private fun leafBrush(sq: Int, c: Offset, r: Float) = Brush.radialGradient(
    0f to lerp(PondColors.leafLight, PondColors.leafLight2, noise(sq, 4)), 0.62f to PondColors.leafMid, 1f to PondColors.leafDark,
    center = c - Offset(r * 0.3f, r * 0.35f), radius = r * 1.45f,
)

private fun DrawScope.drawLeaf(sq: Int, c: Offset, r: Float, alpha: Float = 1f, path: Path = leafPath(c, r, slitAngle(sq)), brush: Brush = leafBrush(sq, c, r)) {
    drawCircle(PondColors.shadow, r, c + Offset(r * 0.06f, r * 0.12f), alpha = alpha)
    drawPath(path, brush, alpha = alpha)
    // Nervures claires et discrètes, qui partent du centre sans toucher le bord.
    val a0 = slitAngle(sq)
    for (k in 1..7) {
        val a = Math.toRadians((a0 + k * 45f).toDouble())
        val d = Offset(cos(a).toFloat(), sin(a).toFloat())
        drawLine(PondColors.leafVein, c + d * (r * 0.1f), c + d * (r * 0.78f), strokeWidth = r * 0.035f, alpha = alpha)
    }
    // Bord légèrement relevé et reflet de lumière.
    drawPath(path, PondColors.leafRim, alpha = alpha, style = Stroke(r * 0.07f))
    rotate(-30f, pivot = c) { drawOval(Color.White.copy(alpha = 0.16f * alpha), c + Offset(-r * 0.6f, -r * 0.62f), Size(r * 0.75f, r * 0.32f)) }
}

private fun DrawScope.drawLotus(c: Offset, r: Float, sq: Int) {
    val p = c + Offset(r * 0.42f, -r * 0.34f)
    val petal = Size(r * 0.2f, r * 0.4f)
    for (k in 0 until 6) {
        rotate(k * 60f + sq * 11f, pivot = p) {
            drawOval(if (k % 2 == 0) PondColors.lotusPink else PondColors.lotusWhite, p - Offset(petal.width / 2, petal.height), petal)
        }
    }
    drawCircle(PondColors.gold, r * 0.08f, p)
}

/**
 * Canard en plastique vectorisé (d'après le jouet de bain classique), adouci : grosse tête ronde, poitrail bombé,
 * queue relevée, aile en relief, bec orange en deux parties, œil brillant, dégradés et reflets doux.
 * Tourné vers la gauche, posé sur [anchor] (sous son ventre). [unit] : hauteur de référence ; le dessin tient dans
 * 0,91 × [unit] de haut et 1,24 × [unit] de large (bec −0,65, queue +0,59).
 * [floating] : 0 à 1, sa base s'enfonce dans l'eau ; [crown] : 0 à 1, couronne du tour parfait.
 */
private fun DrawScope.drawDuckling(anchor: Offset, unit: Float, facingRight: Boolean, tilt: Float, squash: Float, floating: Float, crown: Float) {
    withTransform({
        translate(anchor.x, anchor.y)
        rotate(tilt, pivot = Offset.Zero)
        scale(if (facingRight) -unit else unit, unit * squash, pivot = Offset.Zero)
    }) {
        val soft = Stroke(0.02f)
        // Corps dodu : poitrail rond à l'avant, fond plat, dos qui remonte en petite queue arrondie.
        val body = Path().apply {
            moveTo(-0.45f, -0.3f)
            cubicTo(-0.5f, -0.1f, -0.36f, 0f, -0.14f, 0f)
            lineTo(0.24f, 0f)
            cubicTo(0.44f, 0f, 0.56f, -0.14f, 0.58f, -0.4f)
            cubicTo(0.59f, -0.5f, 0.54f, -0.56f, 0.5f, -0.58f)
            cubicTo(0.46f, -0.5f, 0.36f, -0.47f, 0.22f, -0.47f)
            cubicTo(0.06f, -0.47f, -0.04f, -0.49f, -0.12f, -0.5f)
            cubicTo(-0.32f, -0.52f, -0.44f, -0.44f, -0.45f, -0.3f)
            close()
        }
        drawPath(
            body,
            Brush.radialGradient(
                0f to PondColors.duckLight, 0.42f to PondColors.duckMid, 1f to PondColors.duckDeep,
                center = Offset(-0.2f, -0.36f), radius = 0.8f,
            ),
        )
        drawPath(body, PondColors.duckEdge.copy(alpha = 0.5f), style = soft)
        // Ombre douce du cou, sous la tête.
        drawOval(PondColors.duckEdge.copy(alpha = 0.22f), Offset(-0.38f, -0.54f), Size(0.4f, 0.1f))
        // Aile en relief le long du flanc, un peu plus soutenue que le corps, relevée vers l'arrière.
        val wing = Path().apply {
            moveTo(-0.02f, -0.26f)
            cubicTo(0.08f, -0.38f, 0.32f, -0.38f, 0.44f, -0.33f)
            cubicTo(0.4f, -0.2f, 0.22f, -0.14f, 0.06f, -0.15f)
            cubicTo(-0.02f, -0.16f, -0.05f, -0.21f, -0.02f, -0.26f)
            close()
        }
        drawPath(wing, Brush.verticalGradient(listOf(PondColors.duckMid, PondColors.duckDeep), startY = -0.38f, endY = -0.14f))
        drawPath(wing, PondColors.duckEdge.copy(alpha = 0.4f), style = soft)
        drawOval(Color.White.copy(alpha = 0.28f), Offset(0.06f, -0.345f), Size(0.22f, 0.035f))
        // Reflet sur le poitrail.
        drawOval(Color.White.copy(alpha = 0.38f), Offset(-0.41f, -0.36f), Size(0.12f, 0.05f))
        // Tête ronde.
        val headC = Offset(-0.18f, -0.66f)
        drawCircle(
            Brush.radialGradient(
                0f to PondColors.duckLight, 0.5f to PondColors.duckMid, 1f to PondColors.duckDeep,
                center = Offset(-0.27f, -0.77f), radius = 0.36f,
            ),
            0.25f, headC,
        )
        drawCircle(PondColors.duckEdge.copy(alpha = 0.5f), 0.25f, headC, style = soft)
        rotate(-35f, pivot = Offset(-0.28f, -0.82f)) { drawOval(Color.White.copy(alpha = 0.55f), Offset(-0.34f, -0.85f), Size(0.13f, 0.06f)) }
        // Joue rosée.
        drawCircle(PondColors.cheek, 0.05f, Offset(-0.1f, -0.61f))
        // Bec large et plat : partie haute (dégradé orange) et partie basse plus foncée.
        val lower = Path().apply {
            moveTo(-0.37f, -0.592f)
            cubicTo(-0.47f, -0.585f, -0.57f, -0.58f, -0.61f, -0.57f)
            cubicTo(-0.53f, -0.535f, -0.44f, -0.535f, -0.37f, -0.55f)
            close()
        }
        drawPath(lower, PondColors.beakDark)
        val upper = Path().apply {
            moveTo(-0.36f, -0.69f)
            cubicTo(-0.48f, -0.7f, -0.6f, -0.65f, -0.65f, -0.595f)
            cubicTo(-0.57f, -0.578f, -0.46f, -0.585f, -0.36f, -0.59f)
            close()
        }
        drawPath(upper, Brush.verticalGradient(listOf(PondColors.beakLight, PondColors.beak), startY = -0.7f, endY = -0.59f))
        drawPath(upper, PondColors.beakDark.copy(alpha = 0.5f), style = Stroke(0.012f))
        drawOval(Color.White.copy(alpha = 0.35f), Offset(-0.56f, -0.65f), Size(0.13f, 0.024f))
        // Œil noir brillant.
        drawOval(PondColors.eye, Offset(-0.285f, -0.765f), Size(0.07f, 0.09f))
        drawCircle(Color.White, 0.018f, Offset(-0.258f, -0.742f))
        drawCircle(Color.White.copy(alpha = 0.7f), 0.008f, Offset(-0.272f, -0.7f))
        if (floating > 0f) {
            // Dans l'eau : la base du canard disparaît sous une vaguelette.
            drawOval(PondColors.waterLight.copy(alpha = 0.92f * floating), Offset(-0.66f, -0.16f), Size(1.32f, 0.3f))
            drawOval(PondColors.ripple.copy(alpha = 0.5f * floating), Offset(-0.5f, -0.15f), Size(1.0f, 0.06f))
        }
        if (crown > 0f) {
            val cw = 0.34f
            val top = Offset(-0.18f, -0.9f)
            val path = Path().apply {
                moveTo(top.x - cw / 2, top.y)
                lineTo(top.x - cw / 2, top.y - cw * 0.5f); lineTo(top.x - cw / 4, top.y - cw * 0.22f)
                lineTo(top.x, top.y - cw * 0.6f); lineTo(top.x + cw / 4, top.y - cw * 0.22f)
                lineTo(top.x + cw / 2, top.y - cw * 0.5f); lineTo(top.x + cw / 2, top.y); close()
            }
            drawPath(path, PondColors.gold, alpha = crown)
            drawPath(path, PondColors.duckEdge, alpha = crown, style = Stroke(0.02f))
        }
    }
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
 * saut ; une couche animée légère par-dessus (reflets, halos, caneton, feuille qui coule, éclaboussures) ; enfin 64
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
    onJump: (Int) -> Unit,
    modifier: Modifier,
) {
    val jumpNow by rememberUpdatedState(onJump)
    val current by rememberUpdatedState(game)
    Box(modifier) {
        // Couche fixe : seuls les nénuphars à flot qui ne bougent pas (ni sous le canard, ni en train de couler).
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawWithCache {
                val cell = size.width / 8f
                val water = Brush.verticalGradient(listOf(PondColors.waterLight, PondColors.waterDeep))
                val leaves = (0 until 64).filter { !game.isSunk(it) && it != game.duckSq }
                val paths = leaves.associateWith { leafPath(leafCenter(it, cell), leafRadius(it, cell), slitAngle(it)) }
                val brushes = leaves.associateWith { leafBrush(it, leafCenter(it, cell), leafRadius(it, cell)) }
                onDrawBehind {
                    drawRect(water)
                    // Damier discret : la géométrie des sauts en L se lit d'un coup d'œil.
                    for (sq in 0 until 64) if ((fileOf(sq) + rankOf(sq)) % 2 == 0) {
                        drawRect(PondColors.waterCheck, Offset(fileOf(sq) * cell, (7 - rankOf(sq)) * cell), Size(cell, cell))
                    }
                    for (sq in leaves) {
                        val ctr = leafCenter(sq, cell)
                        val r = leafRadius(sq, cell)
                        drawLeaf(sq, ctr, r, path = paths.getValue(sq), brush = brushes.getValue(sq))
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
                // Reflets qui glissent sur l'eau.
                val fl = flow.value
                for (k in 0..2) {
                    val x = ((fl + k / 3f) % 1f) * size.width * 1.3f - size.width * 0.25f
                    drawOval(Color.White.copy(alpha = 0.07f), Offset(x, size.height * (0.18f + 0.3f * k)), Size(cell * 2.4f, cell * 0.3f))
                }
                // Nénuphars atteignables : halo doré qui respire.
                val p = pulse.value
                if (!g.finished) for (sq in g.legalJumps) {
                    val ctr = leafCenter(sq, cell)
                    val r = leafRadius(sq, cell)
                    // Lueur douce autour, puis un anneau doré net : la feuille garde sa couleur.
                    drawCircle(PondColors.halo, r * (1.12f + 0.06f * p), ctr, alpha = 0.22f + 0.22f * p, style = Stroke(cell * 0.12f))
                    drawCircle(PondColors.halo, r * 1.05f, ctr, alpha = 0.95f, style = Stroke(cell * 0.045f))
                }
                // Nénuphar quitté : il s'enfonce, entouré de ronds dans l'eau et de bulles.
                val s = sink.value
                if (g.lastFrom >= 0 && s < 1f) {
                    val ctr = leafCenter(g.lastFrom, cell)
                    val r = leafRadius(g.lastFrom, cell)
                    val k = ((s - 0.12f) / 0.88f).coerceIn(0f, 1f)
                    drawLeaf(g.lastFrom, ctr, r * (1f - 0.55f * k), alpha = 1f - k)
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
                val home = leafCenter(g.duckSq, cell)
                val homeR = leafRadius(g.duckSq, cell)
                // Nénuphar sous le caneton : petit rebond à l'atterrissage, ou il s'enfonce quand il n'y a plus d'issue.
                if (plouf) {
                    if (e < 1f) drawLeaf(g.duckSq, home, homeR * (1f - 0.5f * e), alpha = 1f - e)
                } else {
                    val b = if (t > 0.78f) sin(PI * (t - 0.78f) / 0.22f).toFloat() else 0f
                    drawLeaf(g.duckSq, home, homeR * (1f - 0.1f * b))
                    if (hasLotus(g.duckSq)) drawLotus(home, homeR * (1f - 0.1f * b), g.duckSq)
                }
                // Le caneton : saut en arc avec son ombre sur l'eau ; il tient toujours dans sa case.
                val from = if (g.lastFrom >= 0 && t < 1f) leafCenter(g.lastFrom, cell) else home
                val pos = from + (home - from) * t
                val lift = if (from != home) sin(PI * t).toFloat() * cell * 0.5f else 0f
                val liftRatio = lift / (cell * 0.5f)
                if (!plouf) drawOval(
                    PondColors.shadow.copy(alpha = 0.4f * (1f - 0.5f * liftRatio)),
                    pos + Offset(-cell * 0.26f * (1f - 0.35f * liftRatio), cell * 0.14f), Size(cell * 0.52f * (1f - 0.35f * liftRatio), cell * 0.14f),
                )
                val unit = cell * 0.74f
                val bobY = (bob.value - 0.5f) * cell * 0.035f
                val w = if (plouf) min(1f, e * 2f) else 0f
                val squash = if (t > 0.85f) 1f - 0.12f * sin(PI * (t - 0.85f) / 0.15f).toFloat() else 1f
                val anchor = Offset(pos.x, pos.y + cell * 0.21f - lift + bobY + cell * 0.12f * w)
                drawDuckling(anchor, unit, g.facingRight, -12f * w, squash, w, if (g.wonAll) min(1f, e * 3f) else 0f)
                if (plouf) {
                    // Il flotte, l'air penaud : des ronds autour, et la gerbe du « Plouf ! ».
                    for (i in 0..2) {
                        val rp = ((flow.value * 5f + i / 3f) % 1f)
                        drawCircle(PondColors.ripple, cell * (0.35f + rp * 0.4f), Offset(anchor.x, anchor.y - cell * 0.02f), alpha = (1f - rp) * 0.5f * w, style = Stroke(cell * 0.025f))
                    }
                    if (e < 1f) for (i in 0 until 12) {
                        val a = Math.toRadians(i * 30.0 + 15.0)
                        val v = cell * (0.55f + 0.08f * (i * 7 % 5))
                        val dp = Offset(anchor.x + cos(a).toFloat() * v * e, anchor.y - cell * 0.1f - abs(sin(a).toFloat()) * v * 1.3f * e + cell * 1.4f * e * e)
                        drawCircle(PondColors.ripple, cell * 0.045f, dp, alpha = 1f - e)
                    }
                }
                if (g.wonAll && e < 1f) {
                    // Tour parfait : pluie d'étoiles.
                    for (i in 0 until 28) {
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
