package com.ivanherboch.chessduck.feature

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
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
import com.ivanherboch.chessduck.ui.LocalBoardRight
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Durée du saut du canard (ms) ; celles de la feuille qui coule et du « Plouf ! » sont avec les ondes (PondWaves.kt). */
private const val HOP_MS = 380

/** Cueillette d'une fleur (ms), et instant (0 à 1) où elle se pose sur le chapeau. */
private const val PICK_MS = 700
private const val PICK_LAND = 0.72f

/** Grenouille surfeuse : arrivée (jaillit de l'eau), surf jusqu'à la nouvelle case d'eau et son départ après le saut. */
private const val FROG_IN_MS = 900
private const val SURF_MS = 900
private const val SURF_DELAY_MS = 120L

/** Après le plouf, la grenouille chipe les fleurs du chapeau : début (fraction du plouf) et durée de sa tournée (ms). */
private const val STEAL_START = 0.7f
private const val STEAL_MS = 2700

private val LilySaver = listSaver<LilyPondState, Long>(
    save = { listOf(it.duckSq.toLong(), it.sunkMask, it.lastFrom.toLong(), if (it.facingRight) 1L else 0L, it.flowerMask) },
    restore = { LilyPondState(it[0].toInt(), it[1], it[2].toInt(), it[3] == 1L, it.getOrElse(4) { LilyPondState.DEFAULT_FLOWERS }) },
)

/** Textes en Fredoka, comme le mode enfant ; [z] agrandit tout sur tablette. */
private fun pondText(size: Int, weight: FontWeight = FontWeight.Bold, color: Color = PondColors.ink, z: Float = 1f) =
    TextStyle(fontFamily = Fredoka, fontWeight = weight, fontSize = (size * z).sp, color = color)

/** Agrandissement du décor sur tablette (plus petit côté d'au moins 600 dp) : textes, cartes, bulle et bouton. */
private const val TABLET_ZOOM = 1.3f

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
    val boardRight = LocalBoardRight.current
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
    val pick = remember { Animatable(1f) }
    val surf = remember { Animatable(1f) }
    val frogIn = remember { Animatable(1f) }
    val steal = remember { Animatable(if (game.finished && !game.wonAll && game.frogCell >= 0) 1f else 0f) }
    // Case d'eau d'où la grenouille part surfer : celle que le canard avait quittée au saut précédent.
    var frogFrom by rememberSaveable { mutableIntStateOf(-1) }
    val waves = rememberInfiniteTransition(label = "mare")
    val pulse = waves.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "halo")
    // Phase du balancement (0 à 1, en boucle) : l'enfoncement en découle (floatDepth), et les ondes du canard qui flotte aussi.
    val bob = waves.animateFloat(0f, 1f, infiniteRepeatable(tween(BOB_MS, easing = LinearEasing)), label = "flotte")
    val flow = waves.animateFloat(0f, 1f, infiniteRepeatable(tween(FLOW_MS, easing = LinearEasing)), label = "reflets")

    val score = game.visitedCount
    val record = max(max(storedBest, 0), score)
    val newRecord = bestAtStart > 0 && score > bestAtStart

    fun jump(to: Int) {
        val next = game.jumpTo(to)
        if (next === game) return
        val crossed = bestAtStart > 0 && next.visitedCount == bestAtStart + 1
        val frogHere = game.frogCell >= 0
        frogFrom = game.lastFrom
        game = next
        fb?.pondJump()
        if (next.visitedCount > storedBest) scope.launch { withContext(NonCancellable) { prefs.setLilyBest(next.visitedCount) } }
        scope.launch { hop.snapTo(0f); hop.animateTo(1f, tween(HOP_MS, easing = FastOutSlowInEasing)) }
        scope.launch { sink.snapTo(0f); sink.animateTo(1f, tween(SINK_MS, easing = LinearEasing)) }
        if (crossed && !next.finished) fb?.pondRecord()
        // Nénuphar à fleur : à l'atterrissage, le canard la cueille et elle s'envole sur son chapeau.
        val picked = next.hasFlower(next.duckSq)
        if (picked) scope.launch {
            pick.snapTo(0f)
            delay((HOP_MS * 0.85f).toLong())
            fb?.pondFlower()
            pick.animateTo(1f, tween(PICK_MS, easing = LinearEasing))
        }
        if (frogHere) scope.launch {
            // La grenouille surfe sur la vague du nénuphar qui coule jusqu'à sa nouvelle case d'eau.
            frogIn.snapTo(1f)
            surf.snapTo(0f)
            delay(SURF_DELAY_MS)
            surf.animateTo(1f, tween(SURF_MS, easing = LinearEasing))
        } else if (next.frogCell >= 0) scope.launch {
            // Dernière fleur posée sur le chapeau : la grenouille jaillit de l'eau, derrière le canard.
            frogIn.snapTo(0f)
            delay((HOP_MS * 0.85f).toLong() + PICK_MS)
            launch { delay((FROG_IN_MS * 0.62f).toLong()); fb?.frogCroak() }
            frogIn.animateTo(1f, tween(FROG_IN_MS, easing = LinearEasing))
        }
        if (next.finished) scope.launch {
            endFx.snapTo(0f)
            steal.snapTo(0f)
            // La fin attend que la dernière fleur soit sur le chapeau.
            delay(HOP_MS.toLong() + if (picked) PICK_MS.toLong() else 0L)
            // Salto de la grenouille à la fin de la partie, ponctué d'un « croâ ! ».
            if (next.frogCell >= 0) launch { delay(if (next.wonAll) 500L else (PLOUF_MS * 0.62f).toLong()); fb?.frogCroak() }
            if (next.frogCell >= 0 && !next.wonAll) launch {
                // Une fois les fleurs du chapeau retombées sur l'eau, la grenouille va les chiper une à une.
                val start = (PLOUF_MS * STEAL_START).toLong()
                val legs = next.flowers + 1
                for (j in 0 until next.flowers) launch { delay(start + (STEAL_MS * (j + 0.65f) / legs).toLong()); fb?.pondFlower(0.35f) }
                launch { delay(start + STEAL_MS); fb?.frogCroak() }
                delay(start)
                steal.animateTo(1f, tween(STEAL_MS, easing = LinearEasing))
            }
            if (next.wonAll) {
                fb?.pondRecord()
                endFx.animateTo(1f, tween(2600, easing = LinearOutSlowInEasing))
            } else {
                // « Coin ! » affolé quand le nénuphar se dérobe, puis le « Plouf ! » au moment exact du plongeon
                // (annulé avec l'animation si l'on recommence entre-temps).
                fb?.quack(5)
                launch { delay((PLOUF_MS * PLOUF_IMPACT).toLong()); fb?.pondSplash() }
                endFx.animateTo(1f, tween(PLOUF_MS, easing = LinearEasing))
            }
        }
    }

    fun restart() {
        game = LilyPondState.start()
        bestAtStart = max(storedBest, 0)
        frogFrom = -1
        scope.launch { hop.snapTo(1f); sink.snapTo(1f); endFx.snapTo(0f); pick.snapTo(1f); surf.snapTo(1f); frogIn.snapTo(1f); steal.snapTo(0f) }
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
            PondBoard(game, hop, sink, endFx, pick, surf, frogIn, steal, frogFrom, pulse, bob, flow, ::jump, Modifier.fillMaxSize().clip(RoundedCornerShape(DuckRadius.Kid - 6.dp)))
        }
    }
    val header: @Composable (Float) -> Unit = { z ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Bouton rond blanc, comme la pilule « Quitter » du mode enfant.
            Box(
                Modifier.size(48.dp * z).shadow(4.dp, CircleShape).clip(CircleShape).background(Color.White).border(2.dp, PondColors.bubbleEdge, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Quitter la mare") { askQuit() }
                    .semantics { contentDescription = "Quitter la mare" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = PondColors.inkSoft, modifier = Modifier.size(24.dp * z)) }
            Text(
                "La Mare aux 64 Nénuphars", style = pondText(22, z = z),
                modifier = Modifier.padding(start = 12.dp).weight(1f).semantics { heading() },
            )
        }
    }
    val scores: @Composable (Float) -> Unit = { z ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScoreCard("🦆 Score", "$score / 64", PondColors.scoreEdge, Color.White, PondColors.ink, Modifier.weight(1f), z)
            ScoreCard(
                if (newRecord) "✨ Nouveau record !" else "🏆 Record", "$record",
                PondColors.recordEdge, if (newRecord) PondColors.recordFill else Color.White,
                if (newRecord) PondColors.recordInk else PondColors.ink, Modifier.weight(1f), z,
            )
        }
    }
    val footer: @Composable ColumnScope.(Float) -> Unit = { z ->
        // La mascotte commente la partie dans une bulle, comme dans le mode enfant.
        val bubble = RoundedCornerShape(DuckRadius.Kid)
        val edge = when {
            game.wonAll || newRecord -> PondColors.recordEdge
            game.finished -> PondColors.waterLight
            else -> PondColors.bubbleEdge
        }
        Row(
            Modifier.fillMaxWidth().shadow(6.dp, bubble).clip(bubble).background(Color.White).border(3.dp, edge, bubble)
                .heightIn(min = 64.dp * z).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.mascot), contentDescription = null, modifier = Modifier.size(44.dp * z))
            Text(
                when {
                    game.wonAll -> "👑 " + LilyPondState.verdict(game)
                    game.finished -> "💦 " + LilyPondState.verdict(game)
                    score == 1 -> "Sautez en L, comme le cavalier, sur un nénuphar qui brille. Chaque nénuphar quitté coule ; cueillez les fleurs au passage !"
                    game.hasFlower(game.duckSq) ->
                        when (game.flowers) {
                            1 -> "🌸 Une jolie fleur pour votre chapeau !"
                            LilyPondState.FLOWER_COUNT -> "🐸 Bouquet complet ! Une grenouille surfeuse vous suit."
                            else -> "🌸 Encore une fleur : ${game.flowers} sur le chapeau !"
                        }
                    newRecord -> "Nouveau record ! Continuez, la mare est encore grande."
                    else -> "Choisissez bien : un nénuphar quitté coule pour de bon."
                },
                style = pondText(16, FontWeight.Medium, z = z), modifier = Modifier.padding(start = 10.dp),
            )
        }
        KidButton(
            "Recommencer", if (game.finished) KidGreen else KidBlue, askRestart, Modifier.fillMaxWidth().padding(top = 10.dp),
            height = 54.dp * z, maxSize = 18.sp * z, icon = Icons.Rounded.Replay,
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
        val z = if (min(maxWidth.value, maxHeight.value) >= 600f) TABLET_ZOOM else 1f
        if (maxWidth > maxHeight) {
            // Paysage : la mare prend toute la hauteur à gauche ; score, bulle et bouton à droite (côtés inversés pour
            // les gauchers, comme l'échiquier des autres modes).
            Row(Modifier.fillMaxSize().padding(8.dp)) {
                if (!boardRight) board(Modifier.fillMaxHeight().aspectRatio(1f))
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(start = if (boardRight) 0.dp else 14.dp, end = if (boardRight) 14.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    header(z)
                    scores(z)
                    Spacer(Modifier.weight(1f))
                    footer(z)
                }
                if (boardRight) board(Modifier.fillMaxHeight().aspectRatio(1f))
            }
        } else {
            // Portrait : la mare prend toute la largeur ; l'ensemble est groupé au centre. Si la hauteur manque
            // (grande police), seule la grille se réduit.
            Column(
                Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Box(Modifier.padding(horizontal = 4.dp)) { header(z) }
                Box(Modifier.padding(horizontal = 4.dp)) { scores(z) }
                Box(Modifier.fillMaxWidth().weight(1f, fill = false), contentAlignment = Alignment.Center) { board(Modifier.aspectRatio(1f)) }
                Column(Modifier.padding(horizontal = 4.dp)) { footer(z) }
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
private fun ScoreCard(label: String, value: String, edge: Color, fill: Color, ink: Color, modifier: Modifier, z: Float = 1f) {
    val shape = RoundedCornerShape(DuckRadius.Kid)
    Column(
        modifier.shadow(6.dp, shape).clip(shape).background(fill).border(3.dp, edge, shape).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AutoLine(label, pondText(15, FontWeight.Medium, ink, z), 11)
        AutoLine(value, pondText(28, FontWeight.Bold, ink, z), 14)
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
private fun slitAngle(sq: Int) = noise(sq, 5) * 360f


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

/** Pétale pointu tourné vers le haut depuis l'origine, en unités de fleur : longueur [length], demi-largeur [half]. */
private fun petalPath(length: Float, half: Float): Path = Path().apply {
    moveTo(0f, -0.05f)
    cubicTo(-half, -0.05f - 0.25f * length, -half * 0.8f, -0.78f * length, 0f, -length)
    cubicTo(half * 0.8f, -0.78f * length, half, -0.05f - 0.25f * length, 0f, -0.05f)
    close()
}

// Formes et dégradés des fleurs, en unités de fleur (mis à l'échelle au dessin) : créés une fois pour toutes.
private val PETAL_OUTER = petalPath(1f, 0.34f)
private val PETAL_MID = petalPath(0.78f, 0.28f)
private val PETAL_INNER = petalPath(0.52f, 0.22f)
private val PETAL_SIDE = petalPath(1f, 0.36f)
private val LOTUS_BRUSH = Brush.radialGradient(
    0f to Color.White, 0.38f to PondColors.lotusLight, 1f to PondColors.lotusDeep, center = Offset.Zero, radius = 1f,
)
private val LOTUS_INNER_BRUSH = Brush.radialGradient(0f to Color.White, 1f to PondColors.lotusLight, center = Offset.Zero, radius = 0.55f)
private val LOTUS_HEART_BRUSH = Brush.radialGradient(
    0f to PondColors.lotusHeart, 1f to PondColors.lotusHeartDeep, center = Offset(-0.05f, -0.05f), radius = 0.24f,
)
private val LOTUS_SIDE_BRUSH = Brush.verticalGradient(
    0f to Color.White, 0.45f to PondColors.lotusLight, 1f to PondColors.lotusDeep, startY = 0f, endY = -1f,
)

/**
 * Fleur de nénuphar vue de dessus, centrée sur [c], de rayon [radius] : trois couronnes de pétales pointus (blancs au
 * cœur, rose vif à la pointe, nervure claire), un cœur doré piqué d'étamines, une ombre douce. [turn] : orientation.
 */
private fun DrawScope.drawLotusTop(c: Offset, radius: Float, turn: Float, alpha: Float = 1f) {
    withTransform({
        translate(c.x, c.y)
        scale(radius, radius, pivot = Offset.Zero)
    }) {
        drawCircle(Color.Black, 0.9f, Offset(0.1f, 0.14f), alpha = 0.16f * alpha)
        rotate(turn, pivot = Offset.Zero) {
            for (k in 0 until 8) rotate(k * 45f, pivot = Offset.Zero) {
                drawPath(PETAL_OUTER, LOTUS_BRUSH, alpha = alpha)
                drawPath(PETAL_OUTER, PondColors.lotusEdge, alpha = alpha, style = Stroke(0.035f))
                drawLine(Color.White, Offset(0f, -0.22f), Offset(0f, -0.8f), strokeWidth = 0.03f, alpha = 0.45f * alpha)
            }
            for (k in 0 until 8) rotate(k * 45f + 22.5f, pivot = Offset.Zero) {
                drawPath(PETAL_MID, LOTUS_BRUSH, alpha = alpha)
                drawPath(PETAL_MID, PondColors.lotusEdge, alpha = alpha, style = Stroke(0.03f))
            }
            for (k in 0 until 5) rotate(k * 72f + 12f, pivot = Offset.Zero) {
                drawPath(PETAL_INNER, LOTUS_INNER_BRUSH, alpha = alpha)
                drawPath(PETAL_INNER, PondColors.lotusEdge, alpha = 0.6f * alpha, style = Stroke(0.025f))
            }
        }
        drawCircle(LOTUS_HEART_BRUSH, 0.2f, Offset.Zero, alpha = alpha)
        for (k in 0 until 10) {
            val a = (k * 36f + turn) * PI.toFloat() / 180f
            drawCircle(PondColors.lotusStamen, 0.032f, Offset(cos(a) * 0.14f, sin(a) * 0.14f), alpha = alpha)
        }
        drawCircle(Color.White, 0.05f, Offset(-0.06f, -0.07f), alpha = 0.7f * alpha)
    }
}

/** Centre de la fleur d'un nénuphar (un peu décentrée, comme posée par la nature). */
private fun lotusCenter(c: Offset, r: Float) = c + Offset(r * 0.08f, -r * 0.06f)

/** Fleur sur le nénuphar [sq] (feuille de centre [c] et de rayon [r]) : plus de la moitié de la feuille, bien visible. */
private fun DrawScope.drawLotus(c: Offset, r: Float, sq: Int, scale: Float = 1f, alpha: Float = 1f) =
    drawLotusTop(lotusCenter(c, r), r * 0.6f * scale, noise(sq, 8) * 45f, alpha)

/**
 * Fleur vue de profil (celles du chapeau), posée sur [base], haute de [height] : collerette verte, pétales en éventail
 * (blancs à la base, rose vif à la pointe), cœur doré entre les pétales. [angle] : inclinaison ; [squashY] : écrasement.
 */
private fun DrawScope.drawLotusSide(base: Offset, height: Float, angle: Float = 0f, squashY: Float = 1f, alpha: Float = 1f) {
    withTransform({
        translate(base.x, base.y)
        rotate(angle, pivot = Offset.Zero)
        scale(height, height * squashY, pivot = Offset.Zero)
    }) {
        fun petal(a: Float, l: Float) = withTransform({
            rotate(a, pivot = Offset.Zero)
            scale(l, l, pivot = Offset.Zero)
        }) {
            drawPath(PETAL_SIDE, LOTUS_SIDE_BRUSH, alpha = alpha)
            drawPath(PETAL_SIDE, PondColors.lotusEdge, alpha = alpha, style = Stroke(0.045f))
        }
        petal(-72f, 0.62f); petal(72f, 0.62f); petal(-46f, 0.84f); petal(46f, 0.84f)
        drawCircle(PondColors.lotusHeartDeep, 0.17f, Offset(0f, -0.4f), alpha = alpha)
        drawCircle(PondColors.lotusHeart, 0.11f, Offset(-0.03f, -0.44f), alpha = alpha)
        petal(-20f, 0.88f); petal(20f, 0.88f); petal(0f, 1f)
        // Petite collerette verte sous la fleur.
        drawOval(PondColors.leafDark, Offset(-0.3f, -0.07f), Size(0.6f, 0.13f), alpha = alpha)
    }
}

/** Petite étincelle à quatre branches incurvées, centrée sur [c]. */
private fun sparklePath(c: Offset, r: Float): Path = Path().apply {
    moveTo(c.x, c.y - r)
    quadraticTo(c.x, c.y, c.x + r, c.y)
    quadraticTo(c.x, c.y, c.x, c.y + r)
    quadraticTo(c.x, c.y, c.x - r, c.y)
    quadraticTo(c.x, c.y, c.x, c.y - r)
    close()
}

/**
 * Pile de [n] fleurs sur la tête (voir [forEachHatFlower]). La plus haute s'écrase en se posant ([bounce]). Tour parfait
 * ([wreath] : 0 à 1) : les fleurs quittent la pile pour se ranger en couronne autour de la tête.
 */
private fun DrawScope.drawFlowerHat(n: Int, sway: Float, bounce: Float, wreath: Float, fall: Float) {
    forEachHatFlower(n, sway, fall) { i, p, angle ->
        val dx = (i - (n - 1) / 2f) * 0.09f
        val ring = Offset(HEAD.x + dx, HEAD.y + 0.04f - sqrt(max(0f, HAT_LIFT * HAT_LIFT - dx * dx)))
        val at = p + (ring - p) * wreath
        val squash = if (i == n - 1) 1f - 0.35f * sin(PI.toFloat() * bounce) else 1f
        drawLotusSide(at, HAT_FLOWER * (1f - 0.4f * wreath), angle * (1f - wreath), squash)
    }
}

/**
 * Fleur cueillie ([p] : 0 à 1 sur [PICK_MS]) : elle s'élève du nénuphar ([from]) en tournoyant, vole en cloche jusqu'au
 * sommet du chapeau ([to]) en rapetissant, puis s'y pose dans une gerbe d'étincelles.
 */
private fun DrawScope.drawPick(p: Float, from: Offset, to: Offset, startH: Float, endH: Float, endAngle: Float, cell: Float) {
    if (p >= 0.1f && p < PICK_LAND) {
        val k = span(p, 0.1f, PICK_LAND)
        val ke = k * k * (3f - 2f * k)
        val pos = from + (to - from) * ke + Offset(0f, -sin(PI.toFloat() * k) * cell * 0.9f)
        drawLotusSide(pos, startH + (endH - startH) * ke, (360f + endAngle) * ke, alpha = span(p, 0.1f, 0.2f))
    }
    val b = span(p, PICK_LAND, 1f)
    if (b > 0f && b < 1f) for (j in 0 until 6) {
        val a = (j * 60f + 30f) * PI.toFloat() / 180f
        val d = cell * (0.12f + 0.38f * b)
        val c = to + Offset(cos(a) * d, sin(a) * d - endH * 0.5f)
        drawPath(sparklePath(c, cell * 0.09f * (1f - 0.6f * b)), if (j % 2 == 0) Color.White else PondColors.gold, alpha = 1f - b)
    }
}

/**
 * Poses du canard (images détourées, res/drawable-nodpi/pond_duck_*.webp, toutes à la même échelle, tournées vers la
 * droite). [ax], [ay] : point d'appui sous le ventre, en pixels de l'image ; [headShift] : déplacement du haut de la tête
 * par rapport à la pose standard, en unités du canard tourné vers la gauche (pour y poser le chapeau et la couronne).
 */
internal enum class DuckPose(@DrawableRes val res: Int, val ax: Float, val ay: Float, val headShift: Offset) {
    /** Au repos, joyeux. */
    STANDARD(R.drawable.pond_duck_standard, 163.1f, 420.0f, Offset(0.0000f, 0.0000f)),
    /** En plein saut : étiré, ailes levées, bec grand ouvert. */
    JUMP(R.drawable.pond_duck_jump, 137.1f, 466.0f, Offset(0.0598f, -0.0990f)),
    /** À l'atterrissage : écrasé, yeux plissés de plaisir. */
    LAND(R.drawable.pond_duck_land, 159.0f, 369.0f, Offset(0.0188f, 0.1103f)),
    /** Étonné : yeux ronds, bec en « o » (le plouf). */
    SURPRISED(R.drawable.pond_duck_surprised, 151.2f, 400.0f, Offset(0.0037f, 0.0429f)),
    /** Battant des ailes, ravi (fleur cueillie, tour parfait). */
    FLAP(R.drawable.pond_duck_flap, 173.4f, 447.0f, Offset(0.0451f, -0.0570f)),
    /** Clin d'œil complice (de temps en temps, au repos). */
    WINK(R.drawable.pond_duck_wink, 155.3f, 396.0f, Offset(-0.0457f, 0.0516f)),
}

/** Échelle commune des poses : la pose standard (420 px de haut) mesure 0,91 unité de canard. */
private const val DUCK_K = 0.91f / 420f

/**
 * Le canard de la mare, dans la pose [pose] : l'image de la pose ([sprites], dans l'ordre de [DuckPose]), dessinée telle
 * quelle. Tourné vers la gauche (les images, qui regardent à droite, sont retournées), posé sur [anchor] (sous son
 * ventre). [unit] : hauteur de référence ; la pose standard mesure 0,91 × [unit] de haut et 0,78 × [unit] de large.
 * [tilt] : inclinaison à l'écran (degrés, sens horaire) ; [squash] : étirement vertical ; [crown] : 0 à 1, couronne du tour parfait.
 * [flowers] fleurs empilées sur la tête (voir [drawFlowerHat]).
 */
private fun DrawScope.drawDuckling(
    sprites: List<ImageBitmap>,
    pose: DuckPose,
    anchor: Offset,
    unit: Float,
    facingRight: Boolean,
    tilt: Float,
    squash: Float,
    crown: Float,
    flowers: Int = 0,
    sway: Float = 0f,
    bounce: Float = 0f,
    fall: Float = 0f,
) {
    withTransform({
        translate(anchor.x, anchor.y)
        rotate(tilt, pivot = Offset.Zero)
        scale(if (facingRight) -unit else unit, unit * squash, pivot = Offset.Zero)
    }) {
        // L'image de la pose, ramenée sous les pieds du canard ; retournée, elle regarde à gauche.
        withTransform({
            scale(-DUCK_K, DUCK_K, pivot = Offset.Zero)
            translate(-pose.ax, -pose.ay)
        }) {
            drawImage(sprites[pose.ordinal], filterQuality = FilterQuality.High)
        }
        // Couronne et chapeau suivent le haut de la tête de la pose.
        withTransform({ translate(pose.headShift.x, pose.headShift.y) }) {
        if (crown > 0f) {
            val cw = 0.34f
            val top = Offset(HEAD.x, HEAD.y - HAT_LIFT + 0.01f)
            val path = Path().apply {
                moveTo(top.x - cw / 2, top.y)
                lineTo(top.x - cw / 2, top.y - cw * 0.5f); lineTo(top.x - cw / 4, top.y - cw * 0.22f)
                lineTo(top.x, top.y - cw * 0.6f); lineTo(top.x + cw / 4, top.y - cw * 0.22f)
                lineTo(top.x + cw / 2, top.y - cw * 0.5f); lineTo(top.x + cw / 2, top.y); close()
            }
            drawPath(path, PondColors.gold, alpha = crown)
            drawPath(path, PondColors.duckEdge, alpha = crown, style = Stroke(0.02f))
        }
        if (flowers > 0) drawFlowerHat(flowers, sway, bounce, crown, fall)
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

/** Arrivée qui dépasse un peu sa taille puis revient, comme une bulle de bande dessinée qui éclate à l'écran. */
private fun backOut(x: Float): Float {
    val c = 2.4f
    val y = x - 1f
    return 1f + (c + 1f) * y * y * y + c * y * y
}

/** Bulle « explosion » de bande dessinée centrée sur l'origine : 16 pointes irrégulières autour d'une ellipse [rx] × [ry]. */
private fun burstPath(rx: Float, ry: Float): Path = Path().apply {
    val n = 16
    for (i in 0 until 2 * n) {
        val a = PI.toFloat() * i / n
        val k = if (i % 2 == 0) 1f + 0.12f * noise(i, 13) else 0.8f
        if (i == 0) moveTo(cos(a) * rx * k, sin(a) * ry * k) else lineTo(cos(a) * rx * k, sin(a) * ry * k)
    }
    close()
}

/** Ombre du canard sur sa feuille (ou sur l'eau), plus petite et plus pâle quand il est en l'air ([liftRatio] : 0 à 1). */
private fun DrawScope.drawHopShadow(pos: Offset, cell: Float, liftRatio: Float, alpha: Float) {
    val l = liftRatio.coerceIn(0f, 1f)
    val k = 1f - 0.35f * l
    drawOval(
        PondColors.shadow.copy(alpha = 0.4f * (1f - 0.5f * l) * alpha),
        pos + Offset(-cell * 0.26f * k, cell * 0.14f), Size(cell * 0.52f * k, cell * 0.14f),
    )
}

/**
 * Le « Plouf ! » quand plus aucun nénuphar n'est à portée ([e] : 0 à 1 sur [PLOUF_MS]).
 * 1. Le nénuphar tangue sous le canard affolé (gouttes de sueur), puis s'enfonce ; le canard sursaute, bec en l'air.
 * 2. Il retombe bec en avant et plonge à [PLOUF_IMPACT] : couronne d'eau, gouttes qui retombent tout autour, et le
 *    mot « PLOUF ! » qui éclate dans sa bulle de bande dessinée. Les ondes et l'écume sont dessinées sous les nénuphars
 *    (voir [pondWaves]).
 * 3. Il remonte en dodelinant, étourdi (trois étoiles tournent au-dessus de sa tête), puis flotte, penaud, la tête
 *    basse ; sous la ligne d'eau, on devine son corps par transparence.
 * Le chapeau ([hat] fleurs) se dandine pendant l'affolement ; au plongeon, les fleurs s'envolent et retombent flotter
 * autour du canard. [leafFlower] / [leafFlowerScale] : fleur encore sur la feuille (cueillette en cours).
 * [splash] : point de chute (voir [ploufCenter]). Une fois remonté, le canard se balance en s'enfonçant un peu dans l'eau
 * ([depth] : 0 au plus haut, 1 au plus bas ; voir [floatDepth]) : l'eau reste en place, c'est lui qui bouge, et chaque
 * enfoncement fait partir une onde (voir [pondWaves]) et gonfle le bourrelet d'eau autour de lui.
 * Quelques dizaines de formes par image au plus, et seulement pendant la gerbe.
 */
private fun DrawScope.drawPlouf(
    g: LilyPondState,
    e: Float,
    cell: Float,
    home: Offset,
    homeR: Float,
    pos: Offset,
    lift: Float,
    bobY: Float,
    depth: Float,
    word: TextLayoutResult,
    burst: Path,
    ghost: Paint,
    hat: Int,
    hatBounce: Float,
    hatDir: Float,
    leafFlower: Float,
    leafFlowerScale: Float,
    stolen: Int,
    sprites: List<ImageBitmap>,
    restPose: DuckPose,
    splash: Offset,
) {
    val unit = cell * 0.74f
    val pi = PI.toFloat()
    // Le canard regarde à gauche par défaut : « bec vers le haut » change de sens de rotation quand il regarde à droite.
    val side = if (g.facingRight) -1f else 1f
    // Balancement de la flottaison : −1 au plus haut, 1 au plus enfoncé.
    val dip = (depth - 0.5f) * 2f * ploufFloat(e)

    // 1. Le nénuphar tangue, puis s'enfonce en laissant remonter quelques bulles.
    val ls = span(e, 0.06f, 0.34f)
    if (ls < 1f) {
        val sway = sin(span(e, 0f, 0.3f) * 8f * pi) * 9f * (1f - ls)
        val c = home + Offset(0f, cell * 0.04f * ls)
        val r = homeR * (1f - 0.5f * ls)
        rotate(sway, pivot = c) {
            drawLeaf(g.duckSq, c, r, alpha = 1f - ls)
            if (leafFlower > 0f) drawLotus(c, r, g.duckSq, leafFlowerScale, leafFlower * (1f - ls))
        }
    }
    for (i in 0..3) {
        val k = span(e, 0.14f + 0.05f * i, 0.36f + 0.05f * i)
        if (k > 0f && k < 1f) {
            val b = home + Offset((i - 1.5f) * cell * 0.17f, cell * (0.12f - 0.1f * (i % 2)) - k * cell * 0.2f)
            drawCircle(PondColors.ripple, cell * (0.03f + 0.03f * k), b, alpha = (1f - k) * 0.9f, style = Stroke(cell * 0.014f))
        }
    }

    // Pose du canard : décalage vertical (en cases, vers le bas) et inclinaison (degrés, bec vers le haut).
    val rest = 0.15f // flotte, enfoncé d'un cinquième de sa hauteur
    val deep = 0.5f // au fond du plongeon : seule la tête dépasse
    var dy: Float
    var beakUp: Float
    var squash = 1f - 0.07f * sin(pi * hatBounce)
    var jitter = 0f
    var hatSway = 0f
    when {
        e < 0.12f -> { // affolement sur la feuille qui tangue (le chapeau se dandine à contretemps)
            val a = e / 0.12f
            dy = 0.05f * a
            beakUp = sin(a * 6f * pi) * 11f
            jitter = sin(a * 14f * pi) * 0.025f * (1f - a)
            squash = 1f - 0.05f * abs(sin(a * 6f * pi))
            hatSway = sin(a * 6f * pi + 1.2f) * 9f * min(1f, a * 4f)
        }
        e < PLOUF_IMPACT -> { // sursaut, bec en l'air, puis chute bec en avant
            val u = span(e, 0.12f, PLOUF_IMPACT)
            dy = 0.05f * (1f - u) - 0.42f * sin(pi * u)
            beakUp = 22f * sin(pi * u) - 30f * u * u
            squash = 1f + 0.1f * sin(pi * u)
            hatSway = 10f * sin(pi * u)
        }
        e < 0.4f -> { // plongeon
            val v = span(e, PLOUF_IMPACT, 0.4f)
            dy = deep * (1f - (1f - v) * (1f - v))
            beakUp = -30f + 10f * v
        }
        else -> { // remontée amortie, puis flottaison penaude : il se balance en s'enfonçant un peu
            val k = span(e, 0.4f, 1f)
            dy = rest + (deep - rest) * exp(-4f * k) * cos(2.5f * pi * k) + 0.035f * dip
            beakUp = -12f - 8f * (1f - k) * exp(-3f * k) * cos(4f * pi * k)
        }
    }
    val tilt = beakUp * side
    // Pose : celle du moment tant que le plouf n'a pas commencé ; puis étonné, sauf pendant le sursaut (étiré).
    val pose = when {
        e <= 0f -> restPose
        e >= 0.12f && e < PLOUF_IMPACT -> DuckPose.JUMP
        else -> DuckPose.SURPRISED
    }
    if (pose == DuckPose.JUMP || pose == DuckPose.LAND) squash = 1f
    val wl = splash.y // ligne d'eau au pied du canard : immobile, c'est le canard qui s'enfonce et remonte
    // Sur sa feuille, il suit encore le léger balancement du jeu, qui s'efface pendant l'affolement.
    val anchor = Offset(pos.x + jitter * cell, pos.y + cell * 0.21f - lift + bobY * (1f - span(e, 0f, 0.12f)) + dy * cell)
    val surface = Offset(anchor.x, wl)
    val inWater = e >= PLOUF_IMPACT

    if (!inWater) drawHopShadow(pos, cell, (lift - min(0f, dy) * cell) / (cell * 0.5f), 1f - span(e, 0.2f, PLOUF_IMPACT))

    // Les fleurs du chapeau, envolées au plongeon : en vol (dessinées après le canard), puis posées sur l'eau, où elles
    // flottent en s'éloignant doucement (dessinées avant lui). Celles que la grenouille a déjà chipées ([stolen], un bit
    // par fleur) ne sont plus sur l'eau.
    val flight = { i: Int -> span(e, PLOUF_IMPACT + 0.03f * i, ploufFlowerLands(i)) }
    fun flowerSpot(i: Int) = ploufFlowerAt(i, hat, surface, cell, size, 0f)
    if (inWater) for (i in 0 until hat) if (flight(i) >= 1f && (stolen ushr i) and 1 == 0) {
        drawLotusTop(ploufFlowerAt(i, hat, surface, cell, size, e), cell * 0.17f, i * 40f)
    }

    // Le canard : entier tant qu'il est hors de l'eau ; ensuite coupé à la ligne d'eau, le dessous vu par transparence,
    // entre les deux moitiés d'un bourrelet d'eau (l'arrière derrière lui, l'avant devant), épais au milieu et effilé
    // aux bouts, qui respire doucement.
    if (inWater) {
        val ringW = unit * 1.2f * (1f + 0.35f * (1f - span(e, PLOUF_IMPACT, 0.55f)) + 0.06f * dip)
        val ringH = unit * 0.24f
        val ringTL = Offset(anchor.x + side * unit * 0.04f - ringW / 2f, wl - ringH / 2f)
        drawPath(waterLip(ringTL, Size(ringW, ringH), front = false), Color.White, alpha = 0.5f)
        clipRect(top = wl, bottom = wl + unit) {
            drawContext.canvas.saveLayer(Rect(anchor.x - unit, wl, anchor.x + unit, wl + unit), ghost)
            drawDuckling(sprites, pose, anchor, unit, g.facingRight, tilt, squash, 0f)
            drawContext.canvas.restore()
        }
        clipRect(bottom = wl) { drawDuckling(sprites, pose, anchor, unit, g.facingRight, tilt, squash, 0f) }
        val lipH = ringH * (1f + 0.15f * dip)
        drawPath(waterLip(Offset(ringTL.x, wl - lipH / 2f), Size(ringW, lipH), front = true), Color.White, alpha = 0.92f)
    } else {
        val fall = hatFall(g.flowers, hatSway, (cell * 0.03f - anchor.y) / unit, hatDir)
        drawDuckling(sprites, pose, anchor, unit, g.facingRight, tilt, squash, 0f, hat, hatSway, hatBounce, fall)
    }
    if (inWater) {
        // Position de chaque fleur sur le chapeau à l'instant du plongeon (bec en avant), point de départ de son vol.
        val dive = Offset(pos.x, wl)
        val diveFall = hatFall(hat, 0f, (cell * 0.03f - wl) / unit, hatDir)
        for (i in 0 until hat) {
            val k = flight(i)
            if (k >= 1f) continue
            val b = hatFlowerBase(i, hat, 0f, diveFall)
            val from = dive + turn(Offset(side * b.x * unit, b.y * unit), -30f * side)
            val pos2 = from + (flowerSpot(i) - from) * k + Offset(0f, -sin(pi * k) * cell * 0.8f)
            drawLotusSide(pos2, HAT_FLOWER * unit, 420f * k * (if (i % 2 == 0) 1f else -1f))
        }
    }

    // Gouttes de sueur de l'affolement, de part et d'autre de la tête.
    val head = anchor + turn(Offset(side * HEAD.x * unit, (HEAD.y - 0.03f) * unit), tilt)
    for (i in 0..1) {
        val k = span(e, 0.02f + 0.06f * i, 0.2f + 0.06f * i)
        if (k > 0f && k < 1f) {
            val dir = if (i == 0) side else -side
            val d = head + Offset(dir * (0.24f * unit + 0.3f * cell * k), -0.2f * unit - 0.25f * cell * k + 0.5f * cell * k * k)
            drawCircle(PondColors.splashLight, cell * 0.06f, d, alpha = 1f - k)
            drawCircle(Color.White, cell * 0.06f, d, alpha = 1f - k, style = Stroke(cell * 0.014f))
            drawCircle(Color.White, cell * 0.018f, d + Offset(-cell * 0.018f, -cell * 0.018f), alpha = 1f - k)
        }
    }

    // 2. La gerbe : couronne d'eau (langues effilées qui s'ouvrent en corolle sur un dôme d'écume), puis gouttes en
    // éventail qui retombent dans la mare.
    val kc = span(e, PLOUF_IMPACT, PLOUF_IMPACT + 0.24f)
    if (kc > 0f && kc < 1f) {
        val rise = sin(pi * kc)
        val a = 0.9f * (1f - 0.45f * kc)
        val pw = cell * 0.075f
        for (i in 0..10) {
            val rel = (i - 5) / 5f
            val x = anchor.x + rel * unit * 0.6f
            val h = cell * 0.8f * rise * (1f - 0.45f * abs(rel)) * (0.75f + 0.5f * noise(i, 9))
            val tongue = Path().apply {
                moveTo(x - pw, wl)
                quadraticTo(x - pw * 0.5f, wl - h * 0.55f, x, wl - h)
                quadraticTo(x + pw * 0.5f, wl - h * 0.55f, x + pw, wl)
                close()
            }
            rotate(rel * 34f, pivot = Offset(x, wl)) {
                drawPath(tongue, if (i % 2 == 0) Color.White else PondColors.spray, alpha = a)
                drawCircle(Color.White, pw * 0.6f, Offset(x, wl - h - pw * 0.9f), alpha = a)
            }
        }
        drawOval(Color.White, Offset(anchor.x - unit * 0.72f, wl - unit * 0.16f * rise), Size(unit * 1.44f, unit * 0.32f * rise), alpha = a)
    }
    // Chaque goutte file en cloche vers son point de chute, tout autour du canard (les plus hautes retombent en
    // dernier) ; dans l'eau, elle y fait son petit rond.
    for (i in 0 until PLOUF_DROPS) {
        val kd = span(e, PLOUF_IMPACT, ploufDropLands(i))
        if (kd <= 0f || kd >= 1f) continue
        val spot = ploufDropSpot(i, splash, cell)
        val out = spot - splash
        val ground = splash + out * (0.2f + 0.8f * kd)
        val up = cell * (0.7f + 0.9f * noise(i, 13)) * 4f * kd * (1f - kd)
        drawCircle(if (i % 3 == 0) PondColors.spray else Color.White, cell * (0.026f + 0.028f * noise(i, 12)) * (1f - 0.3f * kd), ground - Offset(0f, up), alpha = 1f - span(kd, 0.85f, 1f))
    }

    // 3. Étourdi : trois étoiles tournent au-dessus de sa tête pendant qu'il remonte.
    val dz = span(e, 0.48f, 0.56f) * (1f - span(e, 0.88f, 1f))
    if (dz > 0f) {
        val c = anchor + turn(Offset(side * HEAD.x * unit, (HEAD.y - HAT_LIFT - 0.1f) * unit), tilt)
        for (j in 0..2) {
            val ang = 2f * pi * (j / 3f + (e - 0.48f) * 2.4f)
            val star = starPath(c + Offset(cos(ang) * unit * 0.36f, sin(ang) * unit * 0.11f), cell * 0.095f * (0.8f + 0.2f * sin(ang)), ang * 180f / pi)
            drawPath(star, PondColors.gold, alpha = dz)
            drawPath(star, PondColors.duckEdge, alpha = dz, style = Stroke(cell * 0.012f))
        }
    }

    // Le mot « PLOUF ! » éclate au-dessus de la gerbe (en dessous si le canard est tout en haut), sans sortir de la mare.
    val kp = span(e, PLOUF_IMPACT, PLOUF_IMPACT + 0.09f)
    val fade = 1f - span(e, 0.76f, 0.86f)
    if (kp > 0f && fade > 0f) {
        val rx = word.size.width * 0.75f * 1.2f
        val ry = word.size.height * 1.05f * 1.2f
        val pad = cell * 0.08f
        var cy = wl - cell * 1.45f
        if (cy - ry < pad) cy = wl + cell * 1.1f
        cy = cy.coerceIn(ry + pad, max(ry + pad, size.height - ry - pad)) - cell * 0.2f * span(e, PLOUF_IMPACT + 0.09f, 0.86f)
        val cx = anchor.x.coerceIn(rx + pad, max(rx + pad, size.width - rx - pad))
        val pop = backOut(kp) * (1f - 0.2f * (1f - fade)) // éclate, puis se dégonfle en s'effaçant
        withTransform({
            translate(cx, cy)
            rotate(-7f, pivot = Offset.Zero)
            scale(pop, pop, pivot = Offset.Zero)
        }) {
            drawPath(burst, Color.White, alpha = fade)
            drawPath(burst, PondColors.splashEdge, alpha = fade, style = Stroke(cell * 0.05f, join = StrokeJoin.Round))
            val tl = Offset(-word.size.width / 2f, -word.size.height / 2f)
            drawText(word, PondColors.splashLight, tl + Offset(cell * 0.04f, cell * 0.04f), alpha = fade)
            drawText(word, PondColors.splashInk, tl, alpha = fade)
        }
    }
}

/** Tête de la grenouille : une large ellipse et deux bosses rondes pour les yeux, d'un seul tenant (sans couture). */
private val FROG_HEAD: Path = Path().apply {
    val head = Path().apply { addOval(Rect(-0.48f, -0.95f, 0.48f, -0.36f)) }
    val eyes = Path().apply {
        addOval(Rect(-0.42f, -1.08f, -0.02f, -0.68f))
        addOval(Rect(0.02f, -1.08f, 0.42f, -0.68f))
    }
    op(head, eyes, PathOperation.Union)
}
private val FROG_SKIN = Brush.radialGradient(
    0f to PondColors.frogLight, 0.55f to PondColors.frogMid, 1f to PondColors.frogDark, center = Offset(-0.18f, -0.9f), radius = 0.95f,
)
private val FROG_BODY = Brush.radialGradient(
    0f to PondColors.frogLight, 0.6f to PondColors.frogMid, 1f to PondColors.frogDark, center = Offset(-0.1f, -0.5f), radius = 0.62f,
)
private val FROG_BELLY = Brush.radialGradient(
    0f to PondColors.frogBelly, 1f to PondColors.frogBellyShade, center = Offset(-0.04f, -0.36f), radius = 0.3f,
)

/** Feuille morte qui sert de planche : ellipse pointue aux deux bouts, en unités de demi-longueur. */
private val SURF_LEAF: Path = Path().apply {
    moveTo(-1f, 0f)
    cubicTo(-0.5f, -0.42f, 0.5f, -0.42f, 1f, 0f)
    cubicTo(0.5f, 0.42f, -0.5f, 0.42f, -1f, 0f)
    close()
}
private val SURF_BRUSH = Brush.verticalGradient(
    0f to PondColors.boardLight, 1f to PondColors.boardDark, startY = -0.35f, endY = 0.35f,
)

/**
 * Grenouille vectorisée (d'après un jouet en vinyle tout rond), vue de face et assise, pieds sur [base], haute de [size] :
 * grosse tête aux yeux brillants posés sur le dessus, ventre et menton crème, joues roses, pattes palmées.
 * [arms] : 0 bras le long du corps, 1 bras écartés (équilibre du surf, joie) ; [mouth] : 0 sourire, 1 bouche grande
 * ouverte (« croâ ! ») ; [blink] : yeux fermés ; [squash] : écrasement vertical (élan, atterrissage).
 */
private fun DrawScope.drawFrog(base: Offset, size: Float, angle: Float, arms: Float, mouth: Float, blink: Boolean, squash: Float) {
    withTransform({
        translate(base.x, base.y)
        rotate(angle, pivot = Offset.Zero)
        scale(size, size * squash, pivot = Offset.Zero)
    }) {
        for (sx in floatArrayOf(-1f, 1f)) {
            // Cuisse repliée et pied palmé, de chaque côté du corps.
            drawOval(FROG_BODY, Offset(sx * 0.33f - 0.19f, -0.38f), Size(0.38f, 0.34f))
            drawOval(PondColors.frogMid, Offset(sx * 0.42f - 0.14f, -0.1f), Size(0.28f, 0.11f))
            drawCircle(PondColors.frogMid, 0.038f, Offset(sx * 0.55f, -0.08f))
            drawCircle(PondColors.frogMid, 0.038f, Offset(sx * 0.57f, -0.03f))
            drawCircle(PondColors.frogMid, 0.038f, Offset(sx * 0.53f, 0.01f))
        }
        drawOval(FROG_BODY, Offset(-0.31f, -0.6f), Size(0.62f, 0.58f))
        drawOval(FROG_BELLY, Offset(-0.2f, -0.48f), Size(0.4f, 0.42f))
        for (sx in floatArrayOf(-1f, 1f)) {
            // Bras : le long du corps, ou écartés à l'horizontale, mains bien visibles de part et d'autre de la tête.
            val shoulder = Offset(sx * 0.17f, -0.44f)
            rotate(-sx * 100f * arms, pivot = shoulder) {
                drawOval(FROG_BODY, Offset(shoulder.x - 0.065f, -0.46f), Size(0.13f, 0.4f))
                drawOval(PondColors.frogMid, Offset(shoulder.x - 0.1f, -0.1f), Size(0.2f, 0.09f))
                for (t in -1..1) drawCircle(PondColors.frogMid, 0.03f, Offset(shoulder.x + t * 0.075f, -0.015f + 0.012f * abs(t)))
            }
        }
        drawPath(FROG_HEAD, FROG_SKIN)
        rotate(-14f, pivot = Offset(-0.2f, -0.86f)) { drawOval(Color.White.copy(alpha = 0.22f), Offset(-0.36f, -0.9f), Size(0.32f, 0.11f)) }
        drawOval(PondColors.frogBelly, Offset(-0.33f, -0.63f), Size(0.66f, 0.26f))
        drawCircle(PondColors.cheek, 0.06f, Offset(-0.31f, -0.57f))
        drawCircle(PondColors.cheek, 0.06f, Offset(0.31f, -0.57f))
        drawCircle(PondColors.frogDark, 0.018f, Offset(-0.05f, -0.69f))
        drawCircle(PondColors.frogDark, 0.018f, Offset(0.05f, -0.69f))
        if (mouth > 0.05f) {
            drawOval(PondColors.frogMouth, Offset(-0.03f - 0.12f * mouth, -0.6f), Size(0.06f + 0.24f * mouth, 0.02f + 0.15f * mouth))
            drawOval(PondColors.frogTongue, Offset(-0.07f * mouth, -0.6f + 0.09f * mouth), Size(0.14f * mouth, 0.06f * mouth))
        } else {
            drawArc(PondColors.frogInk, 20f, 140f, false, Offset(-0.17f, -0.68f), Size(0.34f, 0.14f), style = Stroke(0.026f, cap = StrokeCap.Round))
        }
        for (sx in floatArrayOf(-1f, 1f)) {
            val c = Offset(sx * 0.22f, -0.9f)
            if (blink) {
                drawArc(PondColors.frogInk, 20f, 140f, false, Offset(c.x - 0.11f, c.y - 0.06f), Size(0.22f, 0.1f), style = Stroke(0.03f, cap = StrokeCap.Round))
            } else {
                // Grand œil brillant, la pupille un peu vers le centre : elle regarde droit devant elle.
                drawCircle(Color.White, 0.15f, c)
                drawCircle(Color.Black.copy(alpha = 0.13f), 0.15f, c, style = Stroke(0.015f))
                val pupil = c + Offset(-sx * 0.015f, 0.01f)
                drawCircle(PondColors.eye, 0.11f, pupil)
                drawCircle(Color.White, 0.042f, pupil + Offset(-0.04f, -0.035f))
                drawCircle(Color.White, 0.018f, pupil + Offset(0.04f, 0.045f))
            }
        }
    }
}

/** Planche de surf (feuille morte) centrée sur [c], longue de [length], orientée selon [heading] (degrés). */
private fun DrawScope.drawSurfLeaf(c: Offset, length: Float, heading: Float) {
    withTransform({
        translate(c.x, c.y)
        rotate(heading, pivot = Offset.Zero)
        scale(length / 2f, length / 2f * 0.55f, pivot = Offset.Zero)
    }) {
        drawPath(SURF_LEAF, Color.Black, alpha = 0.18f)
        withTransform({ translate(-0.03f, -0.08f) }) {
            drawPath(SURF_LEAF, SURF_BRUSH)
            drawPath(SURF_LEAF, PondColors.boardVein, alpha = 0.6f, style = Stroke(0.05f))
            drawLine(PondColors.boardVein, Offset(-0.85f, 0f), Offset(0.85f, 0f), strokeWidth = 0.05f, alpha = 0.7f)
            for (k in -2..2) if (k != 0) {
                val x = k * 0.3f
                drawLine(PondColors.boardVein, Offset(x, 0f), Offset(x + 0.18f, -0.2f), strokeWidth = 0.035f, alpha = 0.5f)
                drawLine(PondColors.boardVein, Offset(x, 0f), Offset(x + 0.18f, 0.2f), strokeWidth = 0.035f, alpha = 0.5f)
            }
        }
    }
}

/** Position de la planche sur sa course ([ke] : 0 à 1, adouci) : de [a] vers [a] + [d], en légère courbe ([bow], px). */
private fun surfPos(a: Offset, d: Offset, bow: Float, ke: Float): Offset {
    val u = d / d.getDistance()
    return a + d * ke + Offset(-u.y, u.x) * (sin(PI.toFloat() * ke) * bow)
}

/** Direction de la planche (unitaire) au même point de sa course : elle suit la tangente de la courbe (carve). */
private fun surfDir(d: Offset, bow: Float, ke: Float): Offset {
    val u = d / d.getDistance()
    val tg = d + Offset(-u.y, u.x) * (PI.toFloat() * cos(PI.toFloat() * ke) * bow)
    return tg / tg.getDistance()
}

/** Demi-angle du sillage en V de tout ce qui file sur l'eau (angle de Kelvin, 19,5°), en tangente. */
private const val KELVIN = 0.354f

/** Longueur du sillage derrière la planche, en cases. */
private const val WAKE_CELLS = 1.5f

/** Un point du sillage : l'arrière de la planche à un instant passé ([at]), sa direction alors, sa distance (px) derrière. */
private class WakePoint(val at: Offset, val dir: Offset, val behind: Float)

/**
 * Trace laissée par l'arrière de la planche ([stern] px derrière son centre) : ses positions passées le long de la
 * course, de maintenant vers le départ, sur au plus [length] px (rien avant le départ).
 */
private fun surfTrail(a: Offset, d: Offset, bow: Float, ke: Float, stern: Float, length: Float): List<WakePoint> {
    val out = ArrayList<WakePoint>()
    val n = 40
    var behind = 0f
    var last: Offset? = null
    for (j in 0..n) {
        val kk = ke * (1f - j.toFloat() / n)
        val dir = surfDir(d, bow, kk)
        val at = surfPos(a, d, bow, kk) - dir * stern
        last?.let { behind += (at - it).getDistance() }
        if (behind > length && last != null) {
            // Dernier point ramené pile à la longueur du sillage.
            val over = behind - length
            val seg = (at - last).getDistance().coerceAtLeast(1e-3f)
            out += WakePoint(at + (last - at) * (over / seg), dir, length)
            break
        }
        out += WakePoint(at, dir, behind)
        last = at
    }
    return out
}

/**
 * Sillage de la planche de surf ([k] : 0 à 1 sur la course), dans l'eau, sous les nénuphars. Comme derrière tout ce
 * qui file sur l'eau, c'est un V (angle de Kelvin, 19,5° de chaque côté) qui part de l'arrière de la planche et suit la
 * course déjà parcourue ([trail]), donc se courbe avec elle :
 * - chaque bras est une vague : eau turquoise soulevée côté intérieur, creux sombre dehors, crête d'écume continue
 *   près de la planche qui se défait plus loin en courtes vaguelettes en échelon, plus ouvertes que le bras ;
 * - entre les bras, des vagues transversales en arc, et au milieu une traînée d'écume qui bouillonne ;
 * - tout s'efface vers l'arrière, se forme au départ et retombe à l'arrivée.
 */
private fun DrawScope.drawSurfWake(trail: List<WakePoint>, k: Float, cell: Float) {
    fun smooth(x: Float) = x * x * (3f - 2f * x)
    val amp = smooth(span(k, 0f, 0.15f)) * (1f - smooth(span(k, 0.8f, 1f)))
    if (amp <= 0.01f || trail.size < 2) return
    val length = cell * WAKE_CELLS
    val head = trail.first().at
    // Fondu le long du sillage (de l'arrière de la planche vers le bout du sillage, même s'il est encore court).
    val tail = head + (trail.last().at - head) * (length / trail.last().behind.coerceAtLeast(1f))
    fun fading(c: Color, vararg stops: Pair<Float, Float>) =
        Brush.linearGradient(*stops.map { (at, a) -> at to c.copy(alpha = a) }.toTypedArray(), start = head, end = tail)
    fun across(p: WakePoint) = Offset(-p.dir.y, p.dir.x)
    for (arm in floatArrayOf(-1f, 1f)) {
        // Bras du V : à [extra] px de sa ligne, vers l'extérieur (positif) ou l'intérieur (négatif) ; la ligne ondule un
        // peu, et ses ondulations glissent avec le temps.
        fun armAt(p: WakePoint, extra: Float): Offset {
            val b = p.behind / cell
            val wave = cell * (0.008f * sin(b * 9f + arm * 1.3f - k * 6f) + 0.005f * sin(b * 23f + arm * 2.1f + k * 9f))
            return p.at + across(p) * (arm * (cell * 0.09f + p.behind * KELVIN + extra + wave))
        }
        // Largeur irrégulière de l'écume : épaisse par endroits, presque rompue à d'autres.
        fun froth(p: WakePoint) = 0.65f + 0.35f * sin(p.behind / cell * 14f + arm * 0.7f + k * 5f)
        fun line(extra: Float) = Path().apply { trail.forEachIndexed { i, p -> val q = armAt(p, extra); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
        fun ribbon(outer: (Float) -> Float, inner: (Float) -> Float) = Path().apply {
            trail.forEachIndexed { i, p -> val q = armAt(p, outer(p.behind / length)); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }
            for (i in trail.indices.reversed()) { val q = armAt(trail[i], inner(trail[i].behind / length)); lineTo(q.x, q.y) }
            close()
        }
        drawPath(line(cell * 0.045f), fading(PondColors.rippleShade, 0f to 0.3f * amp, 0.6f to 0.12f * amp, 1f to 0f), style = Stroke(cell * 0.03f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(ribbon({ 0f }, { f -> -cell * (0.025f + 0.06f * (1f - f)) }), fading(PondColors.surfWave, 0f to 0.55f * amp, 0.45f to 0.18f * amp, 1f to 0f))
        fun frothAt(f: Float) = froth(trail.minBy { abs(it.behind / length - f) })
        drawPath(
            ribbon({ f -> cell * (0.004f + 0.02f * (1f - f)) * frothAt(f) }, { f -> -cell * (0.004f + 0.014f * (1f - f)) * frothAt(f) }),
            fading(Color.White, 0f to 0.95f * amp, 0.3f to 0.5f * amp, 0.55f to 0f),
        )
        // Vaguelettes en échelon : quelques courtes crêtes, irrégulières, qui s'écartent du bras vers l'arrière, surtout
        // au milieu du sillage.
        val salt = if (arm > 0f) 57 else 59
        for (i in 2 until trail.size step 3) {
            if (noise(i, salt + 1) < 0.3f) continue
            val p = trail[i]
            val f = p.behind / length
            val vis = span(f, 0.12f, 0.35f) * (1f - span(f, 0.6f, 1f))
            if (vis <= 0f) continue
            val dash = -p.dir * 0.57f + across(p) * (arm * 0.82f)
            val c = armAt(p, cell * 0.006f)
            val len = cell * (0.05f + 0.09f * noise(i, salt))
            drawLine(Color.White, c - dash * (len * 0.2f), c + dash * len, strokeWidth = cell * 0.012f, alpha = 0.45f * amp * vis, cap = StrokeCap.Round)
        }
    }
    // Vagues transversales : arcs d'un bras à l'autre, bombés vers l'arrière.
    for (frac in floatArrayOf(0.3f, 0.55f, 0.8f)) {
        val p = trail.minBy { abs(it.behind - frac * length) }
        if (abs(p.behind - frac * length) > cell * 0.1f) continue
        val half = cell * 0.09f + p.behind * KELVIN
        val l = p.at + across(p) * half
        val r = p.at - across(p) * half
        val ctl = p.at - p.dir * (half * 0.5f)
        val arc = Path().apply { moveTo(l.x, l.y); quadraticTo(ctl.x, ctl.y, r.x, r.y) }
        drawPath(arc, Color.White, alpha = 0.2f * amp * (1f - frac), style = Stroke(cell * 0.014f, cap = StrokeCap.Round))
    }
    // Traînée d'écume au milieu : une bande qui bouillonne, piquée de bulles.
    val churn = Path().apply {
        trail.forEachIndexed { i, p ->
            val b = p.behind / cell
            val q = p.at + across(p) * (cell * (0.007f * sin(b * 11f + k * 25f) + 0.005f * sin(b * 29f - k * 40f)))
            if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
        }
    }
    drawPath(churn, fading(Color.White, 0f to 0.7f * amp, 0.35f to 0.25f * amp, 0.7f to 0f), style = Stroke(cell * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    for (i in 0 until 14) {
        val p = trail[(noise(i, 54) * 0.55f * (trail.size - 1)).toInt()]
        val f = p.behind / length
        val q = p.at + across(p) * (cell * 0.05f * (noise(i, 55) - 0.5f) * 2f * (0.4f + f))
        drawCircle(Color.White, cell * (0.007f + 0.011f * noise(i, 56)), q, alpha = 0.75f * amp * (1f - f) * (1f - f))
    }
    // Bouillon à l'arrière de la planche.
    for (i in 0 until 10) {
        val p = trail[min(trail.size - 1, i / 3)]
        val q = p.at - p.dir * (cell * 0.04f * noise(i, 51)) + across(p) * (cell * 0.07f * (noise(i, 52) - 0.5f) * 2f + cell * 0.01f * sin(i * 2.1f + k * 30f))
        drawCircle(Color.White, cell * (0.014f + 0.018f * noise(i, 53)), q, alpha = 0.9f * amp)
    }
}

/**
 * Au-dessus de l'eau, autour de la planche ([pos], direction [t], perpendiculaire [side]) : embruns arrachés à
 * l'arrière, projetés vers l'arrière et vers le haut, et petites gerbes au nez, selon la vitesse.
 */
private fun DrawScope.drawSurfSpray(pos: Offset, t: Offset, side: Offset, k: Float, board: Float, cell: Float) {
    val pi = PI.toFloat()
    val speed = 4f * k * (1f - k)
    val up = Offset(0f, -1f)
    val stern = pos - t * (board * 0.42f)
    for (i in 0 until 8) {
        val ph = (k * 3f + i * 0.137f) % 1f
        val arm = if (i % 2 == 0) 1f else -1f
        val q = stern + side * (arm * cell * (0.07f + 0.08f * ph)) - t * (cell * 0.18f * ph) + up * (cell * 0.16f * sin(pi * ph))
        drawCircle(Color.White, cell * 0.016f * (1f - 0.5f * ph), q, alpha = (1f - ph) * speed)
    }
    val nose = pos + t * (board * 0.45f)
    for (sd in floatArrayOf(-1f, 1f)) for (j in 0..2) {
        val p = nose + side * (sd * cell * (0.05f + 0.05f * j)) - t * (cell * 0.03f * j) + up * (cell * 0.03f * (2 - j))
        drawCircle(Color.White, cell * (0.022f - 0.004f * j), p, alpha = 0.8f * speed)
    }
}

/** Case d'eau de la grenouille : sa feuille morte y flotte, un peu sous le centre de la case. */
private fun frogSpot(sq: Int, cell: Float) = cellCenter(sq, cell) + Offset(0f, cell * 0.16f)

// Course de la grenouille surfeuse : courbure (en cases) et longueur de sa planche (en cases) ; celles de la voleuse.
private const val SURF_BOW = 0.22f
private const val THIEF_BOW = 0.12f
private const val SURF_BOARD = 0.8f

/** Sillage de la grenouille qui surfe de la case [from] à la case [at] ([surf] : 0 à 1 ; voir [drawFrogScene]). */
private fun DrawScope.drawFrogWake(cell: Float, at: Int, from: Int, surf: Float) {
    if (surf >= 1f || from < 0 || from == at) return
    val k = span(surf, 0.1f, 0.85f)
    if (k <= 0f || k >= 1f) return
    val a = frogSpot(from, cell)
    val ke = k * k * (3f - 2f * k)
    drawSurfWake(surfTrail(a, frogSpot(at, cell) - a, cell * SURF_BOW, ke, cell * SURF_BOARD * 0.42f, cell * WAKE_CELLS), k, cell)
}

/** Sillage de la voleuse d'une fleur à l'autre ([steal] : avancement de sa tournée ; voir [drawFrogThief]). */
private fun DrawScope.drawThiefWake(cell: Float, home: Offset, spots: List<Offset>, steal: Float) {
    val n = spots.size
    val (leg, u) = thiefLeg(steal, n)
    val from = if (leg == 0) home else spots[leg - 1]
    val to = if (leg < n) spots[leg] else home
    val travel = span(u, 0f, if (leg < n) 0.65f else 0.85f)
    val d = to - from
    if (d.getDistance() <= 1f || travel <= 0f || travel >= 1f) return
    val ke = travel * travel * (3f - 2f * travel)
    drawSurfWake(surfTrail(from, d, cell * THIEF_BOW, ke, cell * SURF_BOARD * 0.42f, cell * WAKE_CELLS), travel, cell)
}

/**
 * Tournée de la voleuse après le plouf : où sont les fleurs sur l'eau à l'instant [e], dans l'ordre où elle les
 * cueille, et cet ordre (de chez elle, la plus proche, puis la plus proche de celle-ci…).
 */
private fun thiefPlan(g: LilyPondState, cell: Float, area: Size, e: Float, bobY: Float): Pair<List<Offset>, IntArray> {
    val surface = ploufCenter(g.duckSq, cell) + Offset(0f, bobY)
    val spots = List(g.flowers) { ploufFlowerAt(it, g.flowers, surface, cell, area, e) }
    val route = thiefRoute(frogSpot(g.frogCell, cell), List(g.flowers) { ploufFlowerAt(it, g.flowers, surface, cell, area, 0f) })
    return route.map { spots[it] } to route
}

/** Tournée de la grenouille voleuse : de chez elle, la fleur la plus proche, puis la plus proche de celle-ci, etc. */
private fun thiefRoute(home: Offset, spots: List<Offset>): IntArray {
    val left = spots.indices.toMutableList()
    var at = home
    return IntArray(spots.size) {
        val next = left.minBy { (spots[it] - at).getDistanceSquared() }
        left.remove(next)
        at = spots[next]
        next
    }
}

/** Avancement de la tournée ([steal] : 0 à 1) : étape en cours (une par fleur, plus le retour) et progrès dans l'étape. */
private fun thiefLeg(steal: Float, n: Int): Pair<Int, Float> {
    val seg = steal * (n + 1)
    val leg = min(n, seg.toInt())
    return leg to (seg - leg)
}

/** Fleurs que la grenouille a déjà retirées de l'eau (en début de cueillette de chaque étape). */
private fun thiefTaken(steal: Float, n: Int): Int {
    val (leg, u) = thiefLeg(steal, n)
    return min(n, leg + if (leg < n && u >= 0.65f) 1 else 0)
}

/**
 * Chapeau de fleurs de la grenouille, posé sur le haut de sa tête ([crown]) : même tour que celle du canard, à la même
 * taille, qui se couche aussi plutôt que de sortir de la mare. La fleur du sommet s'écrase en se posant ([bounce]).
 */
private fun DrawScope.drawFrogHat(crown: Offset, lean: Float, n: Int, sway: Float, bounce: Float, cell: Float) {
    val unit = cell * 0.74f
    // Canard « virtuel » dont le chapeau partirait exactement du haut de la tête de la grenouille.
    val a = crown - Offset(HEAD.x, HEAD.y - HAT_LIFT) * unit
    val fall = hatFall(n, sway, (cell * 0.03f - a.y) / unit, if (crown.x < size.width / 2f) 1f else -1f) + lean
    forEachHatFlower(n, sway, fall) { i, b, angle ->
        val squash = if (i == n - 1) 1f - 0.35f * sin(PI.toFloat() * bounce) else 1f
        drawLotusSide(a + b * unit, HAT_FLOWER * unit, angle, squash)
    }
}

/** Haut de la tête de la grenouille assise sur [base], haute de [size], penchée de [lean] degrés. */
private fun frogCrown(base: Offset, size: Float, lean: Float) = base + turn(Offset(0f, -0.98f * size), lean)

/**
 * La voleuse de fleurs, après le plouf ([steal] : 0 à 1) : de sa case d'eau ([home]), elle surfe jusqu'à chaque fleur
 * du chapeau retombée sur l'eau ([spots], dans l'ordre de sa tournée), la ramasse d'un geste (la fleur s'envole sur sa
 * tête, où la tour grandit), puis rentre chez elle, fièrement coiffée, pendant que le canard flotte, tête nue.
 */
private fun DrawScope.drawFrogThief(cell: Float, home: Offset, spots: List<Offset>, steal: Float, bobY: Float) {
    val pi = PI.toFloat()
    val n = spots.size
    val size = cell * 0.56f
    val board = cell * SURF_BOARD
    val unit = cell * 0.74f
    val (leg, u) = thiefLeg(steal, n)
    val from = if (leg == 0) home else spots[leg - 1]
    val to = if (leg < n) spots[leg] else home
    val travel = span(u, 0f, if (leg < n) 0.65f else 0.85f)
    val ke = travel * travel * (3f - 2f * travel)
    val d = to - from
    val dist = d.getDistance()
    var pos = from + d * ke
    var heading = -8f
    var lean = 0f
    var arms = 0f
    var squash = 1f
    if (dist > 1f && travel > 0f && travel < 1f) {
        val t = d / dist
        val side = Offset(-t.y, t.x)
        pos = surfPos(from, d, cell * THIEF_BOW, ke)
        var motion = atan2(t.y, t.x) * 180f / pi
        if (motion > 90f) motion -= 180f else if (motion < -90f) motion += 180f
        heading = motion
        lean = 12f * (if (t.x >= 0f) 1f else -1f) * sin(pi * travel)
        arms = sin(pi * travel)
        drawSurfSpray(pos, t, side, travel, board, cell) // son sillage : voir [drawThiefWake]
    } else if (dist <= 1f || travel >= 1f) {
        pos = to + Offset(0f, bobY)
    }
    // Cueillette : elle se penche, attrape la fleur, qui s'envole jusqu'au sommet de sa tour.
    val taken = if (leg >= n) n else leg + if (u >= 0.95f) 1 else 0
    val grab = if (leg < n) span(u, 0.65f, 0.95f) else 0f
    if (grab > 0f && grab < 1f) {
        squash = 1f - 0.18f * sin(pi * grab)
        arms = sin(pi * grab)
    }
    drawOval(PondColors.ripple, pos - Offset(board * 0.62f, board * 0.14f), Size(board * 1.24f, board * 0.34f), alpha = 0.45f, style = Stroke(cell * 0.02f))
    drawSurfLeaf(pos, board, heading)
    val base = pos + Offset(0f, board * 0.02f)
    drawFrog(base, size, lean, arms, 0f, false, squash)
    val sway = (if (travel > 0f && travel < 1f) 6f * sin(pi * travel) else 0f) + bobY / cell * 40f
    // La dernière fleur posée fait ployer la tour au début de l'étape suivante.
    val bounce = if (leg in 1..n && u < 0.25f) span(u, 0f, 0.25f) else 0f
    if (taken > 0) drawFrogHat(frogCrown(base, size * squash, lean), lean, taken, sway, bounce, cell)
    if (grab > 0f && grab < 1f) {
        // La fleur quitte l'eau en tournoyant et vole en cloche jusqu'au sommet de la tour.
        val crown = frogCrown(base, size, lean)
        val top = crown + Offset(0f, -HAT_STEP * unit * taken)
        val g = grab * grab * (3f - 2f * grab)
        val p = to + (top - to) * g + Offset(0f, -sin(pi * grab) * cell * 0.6f)
        drawLotusSide(p, HAT_FLOWER * unit, 360f * g)
    }
}

/**
 * La grenouille surfeuse, arrivée avec la 5e fleur. Au repos, elle est assise sur sa feuille morte dans la case d'eau
 * que le canard vient de quitter ([at]) ; elle flotte, cligne des yeux de temps en temps. À chaque saut du canard
 * ([surf] : 0 à 1), elle se lève, bras écartés, et surfe sur la vague du nénuphar qui coule, de son ancienne case
 * ([from]) jusqu'à la nouvelle, en laissant derrière elle un sillage en V. Elle jaillit de l'eau en tournoyant
 * à son arrivée ([enter]) et fait un salto à la fin de la partie ([salto]), puis rit ou se réjouit ([cheer]).
 */
private fun DrawScope.drawFrogScene(
    cell: Float,
    at: Int,
    from: Int,
    surf: Float,
    enter: Float,
    salto: Float,
    cheer: Float,
    bobY: Float,
    flow: Float,
    e: Float,
    hat: Int = 0,
) {
    val pi = PI.toFloat()
    val size = cell * 0.56f
    val board = cell * SURF_BOARD
    fun spot(sq: Int) = frogSpot(sq, cell)
    var pos = spot(at) + Offset(0f, bobY)
    var heading = -8f
    var lean = 0f
    var arms = cheer
    var mouth = cheer * (0.55f + 0.45f * sin(e * 70f))
    var squash = 1f
    var lift = 0f
    var spin = 0f
    var scale = 1f
    var resting = true
    if (surf < 1f && from >= 0 && from != at) {
        resting = false
        val a = spot(from)
        val d = spot(at) - a
        val u = d / d.getDistance()
        val k = span(surf, 0.1f, 0.85f)
        val ke = k * k * (3f - 2f * k)
        // Trajectoire en légère courbe ; la planche suit sa tangente (carve), puis revient au repos en fin de course.
        val bow = cell * SURF_BOW
        pos = surfPos(a, d, bow, ke)
        val t = surfDir(d, bow, ke)
        val side = Offset(-t.y, t.x)
        var motion = atan2(t.y, t.x) * 180f / pi
        if (motion > 90f) motion -= 180f else if (motion < -90f) motion += 180f
        heading = motion + (-8f - motion) * span(surf, 0.85f, 1f)
        lean = 14f * (if (u.x >= 0f) 1f else -1f) * sin(pi * k)
        arms = span(surf, 0f, 0.12f) * (1f - span(surf, 0.85f, 1f))
        squash = when {
            surf < 0.1f -> 1f - 0.12f * sin(pi * surf / 0.1f)
            surf > 0.85f -> 1f - 0.15f * sin(pi * (surf - 0.85f) / 0.15f)
            else -> 1f
        }
        // Son sillage est dans l'eau, sous les nénuphars (voir [drawFrogWake]) ; ici, les embruns.
        if (k > 0f && k < 1f) drawSurfSpray(pos, t, side, k, board, cell)
        // Arrivée : la vague s'écroule en une couronne d'écume qui s'étale, puis un rond dans l'eau.
        val ka = span(surf, 0.85f, 1f)
        if (ka > 0f && ka < 1f) {
            drawCircle(PondColors.ripple, cell * (0.3f + 0.3f * ka), pos, alpha = (1f - ka) * 0.8f, style = Stroke(cell * 0.03f))
            for (j in 0 until 12) {
                val ang = (j * 30f + 15f * sin(j * 1.3f)) * pi / 180f
                val rr = cell * (0.22f + 0.28f * ka) * (0.85f + 0.3f * noise(j, 31))
                drawCircle(Color.White, cell * 0.032f * (1f - 0.6f * ka), pos + Offset(cos(ang) * rr, sin(ang) * rr * 0.6f), alpha = (1f - ka) * 0.9f)
            }
        }
    } else if (enter < 1f) {
        // Arrivée : des bulles, puis elle jaillit de l'eau en tournoyant et atterrit sur sa planche, « croâ ! ».
        val kb = span(enter, 0f, 0.18f)
        if (enter < 0.18f) {
            if (kb > 0f) for (j in 0..2) {
                drawCircle(PondColors.ripple, cell * (0.03f + 0.02f * j), pos + Offset((j - 1) * cell * 0.12f, -kb * cell * 0.1f * (j + 1)), alpha = 0.9f, style = Stroke(cell * 0.012f))
            }
            return
        }
        val k = span(enter, 0.18f, 0.62f)
        lift = sin(pi * k) * cell * 0.7f
        spin = 360f * k
        scale = 0.6f + 0.4f * k
        if (k < 0.25f) for (j in 0 until 8) {
            val a = (j * 45f + 20f) * pi / 180f
            drawCircle(Color.White, cell * 0.035f, pos + Offset(cos(a), sin(a) * 0.5f) * (cell * (0.2f + 0.8f * k)), alpha = 1f - k * 4f)
        }
        val kl = span(enter, 0.62f, 0.85f)
        if (kl > 0f && kl < 1f) drawCircle(PondColors.ripple, cell * (0.3f + 0.3f * kl), pos, alpha = (1f - kl) * 0.8f, style = Stroke(cell * 0.03f))
        if (enter >= 0.62f) {
            arms = 1f - span(enter, 0.85f, 1f)
            mouth = span(enter, 0.62f, 0.68f) * (1f - span(enter, 0.82f, 0.9f))
            squash = 1f - 0.15f * sin(pi * span(enter, 0.62f, 0.75f))
        }
    }
    if (salto > 0f && salto < 1f) {
        // Salto : la vague du plongeon (ou la joie du tour parfait) la soulève, elle tourne sur elle-même avec sa planche.
        resting = false
        lift = sin(pi * salto) * cell * 0.9f
        spin = 360f * salto
        arms = 1f
        mouth = 0.6f
    }
    if (resting) drawOval(PondColors.ripple, pos - Offset(board * 0.62f, board * 0.14f), Size(board * 1.24f, board * 0.34f), alpha = 0.45f, style = Stroke(cell * 0.02f))
    val pivot = pos - Offset(0f, lift + size * 0.4f)
    withTransform({
        rotate(spin, pivot = pivot)
        scale(scale, scale, pivot = pivot)
    }) {
        val top = pos - Offset(0f, lift)
        drawSurfLeaf(top, board, heading)
        val blink = resting && cheer == 0f && (flow * 3.3f) % 1f < 0.03f
        drawFrog(top + Offset(0f, board * 0.02f), size, lean, arms, mouth, blink, squash)
        // Chapeau chipé au canard : elle le porte fièrement, il se dandine au gré de l'eau.
        if (hat > 0) drawFrogHat(frogCrown(top + Offset(0f, board * 0.02f), size * squash, lean), lean, hat, bobY / cell * 40f, 0f, cell)
    }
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
    pick: Animatable<Float, *>,
    surf: Animatable<Float, *>,
    frogIn: Animatable<Float, *>,
    steal: Animatable<Float, *>,
    frogFrom: Int,
    pulse: State<Float>,
    bob: State<Float>,
    flow: State<Float>,
    onJump: (Int) -> Unit,
    modifier: Modifier,
) {
    val jumpNow by rememberUpdatedState(onJump)
    val current by rememberUpdatedState(game)
    // Images des poses du canard, décodées une fois ; mipmaps : nettes même réduites à la taille d'une case.
    val duckSprites = DuckPose.entries.map { ImageBitmap.imageResource(it.res) }
    remember(duckSprites) { duckSprites.forEach { it.asAndroidBitmap().setHasMipMap(true); it.prepareToDraw() } }
    val measurer = rememberTextMeasurer()
    Box(modifier) {
        // Les ondes du moment : feuille quittée qui coule, plouf (et, après lui, celles du canard qui s'enfonce en flottant).
        // Les animations ne sont lues que si elles jouent : au repos, les couches de l'eau et des nénuphars restent figées.
        fun DrawScope.liveWaves(g: LilyPondState, cell: Float, calm: Boolean): List<PondWave> {
            val plouf = g.finished && !g.wonAll
            val e = if (plouf) endFx.value else -1f
            return pondWaves(g, cell, size, if (g.lastFrom >= 0) sink.value else 1f, e, if (calm && plouf && e > PLOUF_IMPACT) bob.value else null)
        }
        // Couche fixe : l'eau et son damier discret (la géométrie des sauts en L se lit d'un coup d'œil).
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawWithCache {
                val cell = size.width / 8f
                val water = Brush.verticalGradient(listOf(PondColors.waterLight, PondColors.waterDeep))
                onDrawBehind {
                    drawRect(water)
                    for (sq in 0 until 64) if ((fileOf(sq) + rankOf(sq)) % 2 == 0) {
                        drawRect(PondColors.waterCheck, Offset(fileOf(sq) * cell, (7 - rankOf(sq)) * cell), Size(cell, cell))
                    }
                }
            },
        )
        // Ondes, écume et sillages, sous les nénuphars (qui cachent l'eau qu'ils recouvrent), et clapotis contre leurs bords.
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                val g = current
                val cell = size.width / 8f
                // Sillage de la grenouille surfeuse (en partie, à chaque saut du canard ; après le plouf, la voleuse).
                if (g.frogCell >= 0) {
                    val st = if (g.finished && !g.wonAll) steal.value else 0f
                    if (st > 0f && st < 1f) {
                        val bobY = (floatDepth(bob.value) - 0.5f) * cell * 0.035f
                        drawThiefWake(cell, frogSpot(g.frogCell, cell), thiefPlan(g, cell, size, endFx.value, bobY).first, st)
                    } else drawFrogWake(cell, g.frogCell, frogFrom, surf.value)
                }
                val waves = liveWaves(g, cell, calm = true)
                if (waves.isEmpty()) return@drawBehind
                val e = if (g.finished && !g.wonAll) endFx.value else -1f
                if (e > PLOUF_IMPACT && e < 1f) drawPloufFoam(ploufCenter(g.duckSq, cell), (e - PLOUF_IMPACT) * PLOUF_MS / 1000f, cell)
                for (w in waves) drawPondWave(w, cell)
                val passing = waves.filter { it.power >= 0.15f }
                if (passing.isNotEmpty()) for (sq in 0 until 64) if (!g.isSunk(sq) && sq != g.duckSq) {
                    val c = leafCenter(sq, cell)
                    val sway = padSway(passing, c, cell)
                    drawPadLap(passing, c + (sway?.shift ?: Offset.Zero), leafRadius(sq, cell) * (sway?.scale ?: 1f), cell)
                }
            },
        )
        // Nénuphars à flot (ni sous le canard, ni en train de couler) : immobiles, sauf quand une onde passe et les berce.
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawWithCache {
                val cell = size.width / 8f
                val leaves = (0 until 64).filter { !game.isSunk(it) && it != game.duckSq }
                val paths = leaves.associateWith { leafPath(leafCenter(it, cell), leafRadius(it, cell), slitAngle(it)) }
                val brushes = leaves.associateWith { leafBrush(it, leafCenter(it, cell), leafRadius(it, cell)) }
                onDrawBehind {
                    val waves = liveWaves(game, cell, calm = false)
                    for (sq in leaves) {
                        val ctr = leafCenter(sq, cell)
                        val r = leafRadius(sq, cell)
                        val sway = if (waves.isEmpty()) null else padSway(waves, ctr, cell)
                        if (sway == null) {
                            drawLeaf(sq, ctr, r, path = paths.getValue(sq), brush = brushes.getValue(sq))
                            if (game.hasFlower(sq)) drawLotus(ctr, r, sq)
                        } else withTransform({
                            translate(sway.shift.x, sway.shift.y)
                            scale(sway.scale, sway.scale, pivot = ctr)
                        }) {
                            drawLeaf(sq, ctr, r, path = paths.getValue(sq), brush = brushes.getValue(sq))
                            if (game.hasFlower(sq)) drawLotus(ctr, r, sq)
                        }
                    }
                }
            },
        )
        // Couche animée : redessinée à chaque image, mais quelques formes seulement. Le mot « PLOUF ! » et sa bulle
        // sont mesurés une fois pour la taille de la mare.
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawWithCache {
                val cell = size.width / 8f
                val word = measurer.measure("PLOUF !", TextStyle(fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = (cell * 0.5f).toSp()))
                val burst = burstPath(word.size.width * 0.75f, word.size.height * 1.05f)
                val ghost = Paint().apply { alpha = 0.32f }
                onDrawBehind {
                    val g = current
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
                    // Fleurs encore à cueillir : une étincelle brille de temps en temps sur chacune, pour attirer l'œil.
                    var bloom = g.flowerMask and (g.sunkMask or (1L shl g.duckSq)).inv()
                    while (bloom != 0L) {
                        val sq = java.lang.Long.numberOfTrailingZeros(bloom)
                        bloom = bloom and (bloom - 1)
                        val w = sin(2f * PI.toFloat() * (fl * 6f + noise(sq, 7)))
                        if (w > 0.55f) {
                            val k = (w - 0.55f) / 0.45f
                            val r = leafRadius(sq, cell)
                            val fc = lotusCenter(leafCenter(sq, cell), r)
                            drawPath(sparklePath(fc + Offset(r * 0.5f, -r * 0.55f), cell * 0.11f * k), Color.White, alpha = k)
                        }
                    }
                    // Nénuphar quitté : il s'enfonce en laissant remonter des bulles (son onde est sous les nénuphars).
                    val s = sink.value
                    if (g.lastFrom >= 0 && s < 1f) {
                        val ctr = leafCenter(g.lastFrom, cell)
                        val r = leafRadius(g.lastFrom, cell)
                        val k = ((s - 0.12f) / 0.88f).coerceIn(0f, 1f)
                        drawLeaf(g.lastFrom, ctr, r * (1f - 0.55f * k), alpha = 1f - k)
                        for (i in 0..3) {
                            val bx = ctr.x + (i - 1.5f) * r * 0.3f
                            val by = ctr.y + r * 0.2f - k * r * (0.6f + 0.15f * i)
                            drawCircle(PondColors.ripple, cell * (0.03f + 0.01f * (i % 2)), Offset(bx, by), alpha = (1f - k) * 0.9f)
                        }
                    }
                    val t = hop.value
                    val e = endFx.value
                    val home = leafCenter(g.duckSq, cell)
                    val homeR = leafRadius(g.duckSq, cell)
                    // Le caneton saute en arc ; il tient toujours dans sa case.
                    val from = if (g.lastFrom >= 0 && t < 1f) leafCenter(g.lastFrom, cell) else home
                    val pos = from + (home - from) * t
                    val lift = if (from != home) sin(PI * t).toFloat() * cell * 0.5f else 0f
                    val unit = cell * 0.74f
                    val depth = floatDepth(bob.value)
                    val bobY = (depth - 0.5f) * cell * 0.035f
                    // Chapeau à fleurs : la fleur en cours de cueillette n'y est pas encore ; elle s'y pose à PICK_LAND.
                    val pk = pick.value
                    val picking = g.hasFlower(g.duckSq) && pk < 1f
                    val leafFlower = if (picking) 1f - span(pk, 0.1f, 0.2f) else 0f
                    val leafFlowerScale = 1f + 0.25f * span(pk, 0f, 0.2f)
                    val hat = g.flowers - if (picking && pk < PICK_LAND) 1 else 0
                    val hatBounce = if (picking) span(pk, PICK_LAND, 1f) else 0f
                    val anchor = Offset(pos.x, pos.y + cell * 0.21f - lift + bobY)
                    val plouf = g.finished && !g.wonAll
                    // Grenouille surfeuse (bouquet complet), dans l'eau, sous le canard et ses éclaboussures.
                    // Après le plouf, elle chipe les fleurs du chapeau retombées sur l'eau, dans l'ordre de sa tournée.
                    val st = if (plouf && g.frogCell >= 0) steal.value else 0f
                    val frogHome = frogSpot(g.frogCell.coerceAtLeast(0), cell)
                    val thief = if (st > 0f) thiefPlan(g, cell, size, e, bobY) else null
                    var stolen = 0
                    if (thief != null) for (j in 0 until thiefTaken(st, g.flowers)) stolen = stolen or (1 shl thief.second[j])
                    if (g.frogCell >= 0 && thief == null) {
                        val salto = if (plouf) span(e, 0.38f, 0.62f) else if (g.wonAll) span(e, 0.12f, 0.4f) else 0f
                        val cheer = when {
                            plouf && e >= 0.62f -> 1f - span(e, 0.66f, STEAL_START)
                            g.wonAll && e >= 0.4f -> 1f - span(e, 0.7f, 0.9f)
                            else -> 0f
                        }
                        drawFrogScene(cell, g.frogCell, frogFrom, surf.value, frogIn.value, salto, cheer, bobY, fl, e)
                    }
                    // Le chapeau penche vers l'arrière pendant le saut et se dandine doucement au repos ; près du haut de la
                    // mare, il se couche du côté où il y a de la place (vers la queue de préférence).
                    val mirror = if (g.facingRight) -1f else 1f
                    val sway = if (plouf) 0f else 6f * sin(PI * t).toFloat() * (if (from != home) 1f else 0f) + (depth - 0.5f) * 5f
                    val hatDir = if ((if (mirror > 0f) size.width - anchor.x else anchor.x) >= cell * 1.5f) 1f else -1f
                    val fall = hatFall(g.flowers, sway, (cell * 0.03f - anchor.y) / unit, hatDir)
                    // Pose du moment : saut (étiré), atterrissage (écrasé), fleur posée sur le chapeau ou tour parfait
                    // (il bat des ailes), sinon repos joyeux avec, de temps en temps, un clin d'œil complice.
                    val jumping = from != home
                    val pose = when {
                        g.wonAll && e > 0f -> if (e < 0.95f) DuckPose.FLAP else DuckPose.WINK
                        picking && pk >= PICK_LAND -> DuckPose.FLAP
                        jumping && t < 0.85f -> DuckPose.JUMP
                        g.lastFrom >= 0 && t >= 0.85f && sink.value < 0.75f -> DuckPose.LAND
                        fl % 1f in 0.5f..0.535f -> DuckPose.WINK
                        else -> DuckPose.STANDARD
                    }
                    if (plouf) {
                        drawPlouf(g, e, cell, home, homeR, pos, lift, bobY, depth, word, burst, ghost, hat, hatBounce, hatDir, leafFlower, leafFlowerScale, stolen, duckSprites, pose, ploufCenter(g.duckSq, cell))
                        // La voleuse passe devant tout le monde ; tournée finie, elle se repose chez elle, coiffée du chapeau.
                        if (thief != null) {
                            if (st < 1f) drawFrogThief(cell, frogHome, thief.first, st, bobY)
                            else drawFrogScene(cell, g.frogCell, frogFrom, 1f, 1f, 0f, 0f, bobY, fl, e, hat = g.flowers)
                        }
                    } else {
                        // Nénuphar sous le caneton : petit rebond à l'atterrissage.
                        val b = if (t > 0.78f) sin(PI * (t - 0.78f) / 0.22f).toFloat() else 0f
                        drawLeaf(g.duckSq, home, homeR * (1f - 0.1f * b))
                        if (leafFlower > 0f) drawLotus(home, homeR * (1f - 0.1f * b), g.duckSq, leafFlowerScale, leafFlower)
                        drawHopShadow(pos, cell, lift / (cell * 0.5f), 1f)
                        // Les poses saut et atterrissage sont déjà étirée et écrasée : seul le petit « bonk » de la fleur.
                        val squash = 1f - 0.07f * sin(PI.toFloat() * hatBounce)
                        drawDuckling(duckSprites, pose, anchor, unit, g.facingRight, 0f, squash, if (g.wonAll) min(1f, e * 3f) else 0f, hat, sway, hatBounce, fall)
                    }
                    if (picking) {
                        // La fleur vole jusqu'à sa place au sommet de la pile, avec l'inclinaison qu'elle y aura.
                        val n = g.flowers
                        val b = hatFlowerBase(n - 1, n, sway, fall)
                        val top = anchor + Offset(mirror * (b.x + pose.headShift.x) * unit, (b.y + pose.headShift.y) * unit)
                        val endAngle = (fall + sway * (n - 0.5f)) * mirror
                        drawPick(pk, lotusCenter(home, homeR) + Offset(0f, cell * 0.2f), top, cell * 0.45f, HAT_FLOWER * unit, endAngle, cell)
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
                        sq == game.duckSq -> when (game.flowers) {
                            0 -> "canard"
                            1 -> "canard, 1 fleur sur la tête"
                            else -> "canard, ${game.flowers} fleurs sur la tête"
                        }
                        sq == game.frogCell -> if (game.finished && !game.wonAll) "eau, une grenouille coiffée de vos fleurs" else "eau, une grenouille"
                        game.isSunk(sq) -> "eau"
                        sq in legal -> if (game.hasFlower(sq)) "nénuphar atteignable, avec une fleur" else "nénuphar atteignable"
                        else -> if (game.hasFlower(sq)) "nénuphar, avec une fleur" else "nénuphar"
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
