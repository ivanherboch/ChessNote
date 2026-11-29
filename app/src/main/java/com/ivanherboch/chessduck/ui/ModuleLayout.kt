package com.ivanherboch.chessduck.ui

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.onPlaced
import android.content.pm.ApplicationInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import com.ivanherboch.chessduck.ui.icons.ErrorOutline
import com.ivanherboch.chessduck.ui.icons.HourglassTop
import androidx.compose.material.icons.rounded.Info
import com.ivanherboch.chessduck.ui.icons.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Carte pédagogique affichée sous l'échiquier (jamais par-dessus la grille).
 * Elle ne défile jamais : le texte réduit d'abord sa taille (de bodyMedium jusqu'à 12 sp) pour tenir dans
 * la place disponible, et [ModuleLayout] réduit légèrement l'échiquier si nécessaire (la carte annonce sa
 * hauteur utile à 12 sp via ses dimensions intrinsèques). En dernier recours (très petits écrans, grande
 * police système), le texte se termine par « … » et un lien « Lire la suite » ouvre le message complet.
 * Les changements sont annoncés par TalkBack (région « polie »).
 */
@Composable
fun FeedbackCard(
    text: String,
    tone: Tone,
    modifier: Modifier = Modifier,
    title: String? = null,
    /** Commande placée sous le texte, dans la carte ; sa hauteur réelle est prise sur celle du texte. */
    action: (@Composable () -> Unit)? = null,
    /** L'Ordinateur travaille (jugement d'un coup) : un petit indicateur remplace l'icône, sans changer la hauteur. */
    busy: Boolean = false,
) {
    val c = LocalDuck.current
    val role = toneRole(tone)
    val icon = when (tone) {
        Tone.INFO -> Icons.Rounded.Info
        Tone.GOOD -> Icons.Rounded.CheckCircle
        Tone.BAD -> Icons.Rounded.ErrorOutline
        Tone.GOLD -> Icons.Rounded.Lightbulb
        Tone.NEUTRAL -> Icons.Rounded.HourglassTop
    }
    val font = LocalDuckFont.current
    val titleStyle = MaterialTheme.typography.titleSmall.copy(color = role.text)
    val base = MaterialTheme.typography.bodyMedium
    val maxSize = if (base.fontSize.isSp && base.fontSize.value > FEEDBACK_MIN.value) base.fontSize else FEEDBACK_MIN
    val bodyStyle = base.copy(color = c.text, lineHeight = 1.3.em, fontFamily = base.fontFamily ?: font)
    var overflow by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()
    // Résultat de la mesure (débordement à 12 sp), noté sans écrire d'état pendant la passe de mesure ;
    // il est publié après le placement (onPlaced), ce qui ne déclenche aucune boucle de mise en page.
    val measuredOverflow = remember { BooleanArray(1) }
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .onPlaced { if (measuredOverflow[0] != overflow) overflow = measuredOverflow[0] }
            .clip(RoundedCornerShape(DuckRadius.M))
            .background(c.surface)
            .drawBehind { drawRect(role.text, size = Size(4.dp.toPx(), size.height)) }
            .then(if (overflow) Modifier.clickable(onClickLabel = "Lire le message complet") { full = true } else Modifier)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite; contentDescription = listOfNotNull(title, text).joinToString(". ") }
            .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        content = {
            // Enfant 0 : icône, titre, texte et, si besoin, le lien « Lire la suite ».
            Column {
                Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.Top) {
                    if (busy) CircularProgressIndicator(Modifier.padding(top = 1.dp, end = 8.dp).size(18.dp), color = role.text, strokeWidth = 2.dp)
                    else Icon(icon, contentDescription = null, tint = role.text, modifier = Modifier.padding(top = 1.dp, end = 8.dp).size(18.dp))
                    Column(Modifier.weight(1f)) {
                        if (title != null) Text(title, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 2.dp))
                        BasicText(
                            text,
                            style = bodyStyle,
                            overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(minFontSize = FEEDBACK_MIN, maxFontSize = maxSize, stepSize = 0.5.sp),
                        )
                    }
                }
                if (overflow) {
                    // Affordance explicite : la carte entière s'ouvre, le libellé et le chevron l'annoncent.
                    Row(Modifier.align(Alignment.End).padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Lire la suite", color = role.text, style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = role.text, modifier = Modifier.size(18.dp))
                    }
                }
            }
            // Enfant 1 (facultatif) : la commande, mesurée à sa vraie hauteur.
            if (action != null) Box(Modifier.padding(top = 6.dp)) { action() }
        },
        measurePolicy = object : MeasurePolicy {
            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                val w = constraints.maxWidth
                val act = measurables.getOrNull(1)?.measure(Constraints(maxWidth = w))
                val actH = act?.height ?: 0
                val bodyMax = if (constraints.hasBoundedHeight) (constraints.maxHeight - actH).coerceAtLeast(0) else Constraints.Infinity
                // Lien « Lire la suite » seulement si le texte ne tient pas, même à 12 sp.
                measuredOverflow[0] = constraints.hasBoundedHeight && textNeeded(w) > bodyMax + 2
                val body = measurables[0].measure(Constraints(minWidth = w, maxWidth = w, maxHeight = bodyMax))
                val h = (body.height + actH).coerceIn(constraints.minHeight, constraints.maxHeight)
                return layout(w, h) {
                    body.place(0, 0)
                    act?.place(0, body.height)
                }
            }

            /** Hauteur du titre et du texte affichés à la taille minimale (12 sp), sans défilement. */
            private fun IntrinsicMeasureScope.textNeeded(width: Int): Int {
                val inner = (width - (18 + 8).dp.roundToPx()).coerceAtLeast(1)
                val cs = Constraints(maxWidth = inner)
                var hgt = 0
                if (title != null) hgt += measurer.measure(title, titleStyle, maxLines = 2, constraints = cs, density = this, layoutDirection = layoutDirection).size.height + 2.dp.roundToPx()
                hgt += measurer.measure(text, bodyStyle.copy(fontSize = FEEDBACK_MIN), constraints = cs, density = this, layoutDirection = layoutDirection).size.height
                return hgt
            }

            /** Hauteur utile annoncée à [ModuleLayout] : texte à 12 sp et vraie hauteur de la commande. */
            private fun IntrinsicMeasureScope.needed(measurables: List<IntrinsicMeasurable>, width: Int) =
                textNeeded(width) + (measurables.getOrNull(1)?.minIntrinsicHeight(width) ?: 0)

            override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = needed(measurables, width)
            override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = needed(measurables, width)
            override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = measurables[0].minIntrinsicWidth(height)
            override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = measurables[0].maxIntrinsicWidth(height)
        },
    )
    if (full) {
        DuckSheet(title ?: "Message", onClose = { full = false }) {
            Text(text, color = c.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Taille plancher du texte des cartes sous l'échiquier. */
private val FEEDBACK_MIN = 12.sp

/** Une ligne de [AlignedLabelRows] : libellé, description TalkBack de toute la ligne, éléments qui suivent. */
class LabeledRow(val label: String, val description: String, val trailing: @Composable () -> Unit)

/**
 * Lignes « libellé + éléments » (ex. joueur et compteurs d'annotations), cohérentes entre elles :
 * - si chaque ligne tient en entier, tout est sur une ligne et les éléments commencent tous à la même position
 *   (colonne alignée à gauche, juste après le libellé le plus long) ;
 * - sinon, pour toutes les lignes, le libellé est seul sur sa ligne (en entier) et les éléments passent dessous,
 *   alignés à gauche. Le libellé n'est jamais tronqué : sa largeur naturelle est mesurée exactement.
 */
@Composable
fun AlignedLabelRows(
    rows: List<LabeledRow>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    gap: Dp = 10.dp,
    rowGap: Dp = 6.dp,
) {
    val measurer = rememberTextMeasurer()
    Layout(
        content = {
            for (r in rows) {
                Text(r.label, color = color, style = style, modifier = Modifier.semantics { contentDescription = r.description })
                Box(Modifier.clearAndSetSemantics { }) { r.trailing() }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val n = rows.size
        val gapPx = gap.roundToPx()
        val rowGapPx = rowGap.roundToPx()
        val under = 2.dp.roundToPx()
        val trailing = List(n) { measurables[2 * it + 1].measure(Constraints(maxWidth = w)) }
        val natural = List(n) {
            measurer.measure(rows[it].label, style, maxLines = 1, softWrap = false, density = this, layoutDirection = layoutDirection).size.width
        }
        val column = (natural.maxOrNull() ?: 0) + gapPx
        val oneLine = trailing.all { column + it.width <= w }
        val labels = List(n) {
            measurables[2 * it].measure(if (oneLine) Constraints(maxWidth = natural[it].coerceAtMost(w)) else Constraints(maxWidth = w))
        }
        val heights = List(n) { if (oneLine) maxOf(labels[it].height, trailing[it].height) else labels[it].height + under + trailing[it].height }
        val total = heights.sum() + rowGapPx * (n - 1).coerceAtLeast(0)
        layout(w, total) {
            var y = 0
            for (i in 0 until n) {
                if (oneLine) {
                    labels[i].place(0, y + (heights[i] - labels[i].height) / 2)
                    trailing[i].place(column, y + (heights[i] - trailing[i].height) / 2)
                } else {
                    labels[i].place(0, y)
                    trailing[i].place(0, y + labels[i].height + under)
                }
                y += heights[i] + rowGapPx
            }
        }
    }
}

/**
 * Affiche [content] en entier ou pas du tout : s'il ne tient pas dans la hauteur disponible, il est masqué
 * plutôt que coupé (texte d'aide facultatif). Sa hauteur intrinsèque reste annoncée, si bien que
 * [ModuleLayout] peut libérer la place nécessaire.
 */
@Composable
fun WholeOrNothing(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val p = measurables.firstOrNull()?.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            ?: return@Layout layout(0, 0) {}
        if (p.height <= constraints.maxHeight) layout(p.width, p.height) { p.place(0, 0) } else layout(p.width, 0) {}
    }
}

/**
 * Gabarit d'un module : bandeau haut, [overBoard], échiquier carré adaptatif, [underBoard], zone du pouce.
 * En portrait, l'échiquier prend toute la largeur tant que la zone basse conserve [bottomMin].
 * En paysage, l'échiquier occupe la hauteur à gauche (à droite avec le réglage gaucher, [LocalBoardRight]) et les
 * commandes forment une seconde colonne.
 * [underBoardFullWidth] : en portrait, [underBoard] occupe toute la largeur (pastilles) au lieu de celle de l'échiquier.
 */
@Composable
fun ModuleLayout(
    bottomMin: Dp,
    top: @Composable ColumnScope.() -> Unit,
    board: @Composable () -> Unit,
    underBoard: @Composable () -> Unit = {},
    overBoard: @Composable () -> Unit = {},
    adaptive: Boolean = true,
    underBoardFullWidth: Boolean = false,
    /**
     * Change quand l'écran change de nature (leçon, finale, série…) : la place réservée aux textes du bas repart alors de
     * zéro aussitôt, au lieu de garder quelques secondes celle de l'écran précédent (échiquier trop petit qui regrandit).
     */
    reserveKey: Any? = null,
    bottom: @Composable ColumnScope.() -> Unit,
) {
    // Place supplémentaire prise à l'échiquier pour que les textes du bas tiennent sans défilement.
    // Elle grandit aussitôt qu'un texte en a besoin, et ne se relâche que si au moins RESERVE_RELEASE se libère
    // durablement : la grille ne « respire » pas à chaque coup, mais retrouve sa taille après un long message.
    val twoPane = LocalIsTwoPane.current
    val boardRight = LocalBoardRight.current
    var reserve by remember(reserveKey) { mutableIntStateOf(0) }
    var target by remember(reserveKey) { mutableIntStateOf(0) }
    val releasePx = with(LocalDensity.current) { RESERVE_RELEASE.roundToPx() }
    LaunchedEffect(target, reserveKey) {
        if (target > reserve) reserve = target
        else if (reserve - target >= releasePx) { delay(RESERVE_RELEASE_DELAY_MS); reserve = target }
    }
    // Nouvel écran : la réserve s'applique d'emblée (sans animation depuis celle de l'écran précédent).
    var lastKey by remember { mutableStateOf(reserveKey) }
    val animReserve by animateIntAsState(reserve, if (lastKey == reserveKey) tween(260) else snap(), label = "reserve")
    LaunchedEffect(reserveKey) { lastKey = reserveKey }
    // Besoin calculé pendant la mesure (sans écriture d'état), publié après le placement.
    val wanted = remember { IntArray(1) }
    // Version de débogage (tests compris) : une zone basse qui ne sait pas annoncer sa hauteur fait échouer la mesure
    // au lieu de désactiver la réserve en silence ; en production, on garde l'échiquier entier sans réserve.
    val context = LocalContext.current
    val strict = remember(context) { (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    Layout(
        modifier = Modifier.onPlaced { if (wanted[0] != target) target = wanted[0] },
        content = {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = top)
            Box(contentAlignment = Alignment.Center) { board() }
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = bottom)
            Box { underBoard() }
            Box { overBoard() }
        }
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        if (twoPane) {
            // Paysage : échiquier sur toute la hauteur d'un côté (gauche, ou droite pour les gauchers), commandes de l'autre.
            val gap = 12.dp.roundToPx()
            val probe = minOf(h, (w * 0.6f).toInt())
            val underH0 = measurables[3].minIntrinsicHeight(probe)
            val overH0 = measurables[4].minIntrinsicHeight(probe)
            var side = minOf(h - underH0 - overH0, w - 320.dp.roundToPx(), (w * 0.62f).toInt()).coerceAtLeast(0)
            val overAt = measurables[4].minIntrinsicHeight(side)
            if (overAt > overH0) side = (side - (overAt - overH0)).coerceAtLeast(0)
            val overH1 = maxOf(overH0, measurables[4].minIntrinsicHeight(side))
            val boardP = measurables[1].measure(Constraints.fixed(side, side))
            val underP = measurables[3].measure(Constraints(minWidth = side, maxWidth = side, minHeight = 0, maxHeight = underH0))
            val overP = measurables[4].measure(Constraints(minWidth = side, maxWidth = side, minHeight = 0, maxHeight = overH1))
            val panelW = (w - side - gap).coerceAtLeast(0)
            val topP = measurables[0].measure(Constraints(minWidth = panelW, maxWidth = panelW, minHeight = 0, maxHeight = h))
            val bottomP = measurables[2].measure(Constraints.fixed(panelW, (h - topP.height).coerceAtLeast(0)))
            val y0 = ((h - side - underP.height - overP.height) / 2).coerceAtLeast(0)
            val boardX = if (boardRight) w - side else 0
            val panelX = if (boardRight) 0 else side + gap
            return@Layout layout(w, h) {
                overP.place(boardX, y0)
                boardP.place(boardX, y0 + overP.height)
                underP.place(boardX, y0 + overP.height + side)
                topP.place(panelX, 0)
                bottomP.place(panelX, topP.height)
            }
        }
        val topP = measurables[0].measure(Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = h))
        val underH = measurables[3].minIntrinsicHeight(w)
        val overH = measurables[4].minIntrinsicHeight(maxOf(0, w - 16.dp.roundToPx()))
        val baseSide = minOf(w, h - topP.height - underH - overH - bottomMin.roundToPx()).coerceAtLeast(0)
        if (adaptive) {
            val avail = h - topP.height - underH - overH - baseSide
            // La zone basse annonce sa hauteur nécessaire par les mesures intrinsèques. Les listes paresseuses
            // (bande des coups : LazyRow) n'en fournissent pas : elles sont toujours placées sous une hauteur fixe
            // (MoveStrip : 48 dp), qui répond à leur place.
            val needed = try {
                measurables[2].minIntrinsicHeight(w)
            } catch (e: IllegalStateException) {
                if (strict) throw e
                0
            }
            wanted[0] = (needed - avail).coerceIn(0, (baseSide * 0.22f).toInt())
        }
        val side = (baseSide - if (adaptive) animReserve else 0).coerceAtLeast(0)
        // La ligne au-dessus de l'échiquier garde toute la largeur de l'écran (marges comprises), quelle que soit la taille
        // de l'échiquier : sa hauteur ne dépend pas de la grille, si bien qu'elle ne passe pas à la ligne quand l'échiquier
        // rétrécit (ce qui le ferait rétrécir encore, puis regrandir quelques secondes plus tard).
        val overW = (w - 16.dp.roundToPx()).coerceAtLeast(0)
        val boardP = measurables[1].measure(Constraints.fixed(side, side))
        val underW = if (underBoardFullWidth) w else side
        val underP = measurables[3].measure(Constraints(minWidth = underW, maxWidth = underW, minHeight = 0, maxHeight = underH))
        val overP = measurables[4].measure(Constraints(minWidth = overW, maxWidth = overW, minHeight = 0, maxHeight = overH))
        val rest = (h - topP.height - side - underP.height - overP.height).coerceAtLeast(0)
        val bottomP = measurables[2].measure(Constraints.fixed(w, rest))
        layout(w, h) {
            topP.place(0, 0)
            overP.place((w - overP.width) / 2, topP.height)
            boardP.place((w - side) / 2, topP.height + overP.height)
            underP.place((w - underP.width) / 2, topP.height + overP.height + side)
            bottomP.place(0, topP.height + overP.height + side + underP.height)
        }
    }
}

/** Écart de besoin à partir duquel la réserve se relâche, et délai avant de rendre la place à l'échiquier. */
private val RESERVE_RELEASE = 24.dp
private const val RESERVE_RELEASE_DELAY_MS = 1500L
