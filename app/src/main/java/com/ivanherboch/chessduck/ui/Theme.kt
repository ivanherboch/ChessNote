package com.ivanherboch.chessduck.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ivanherboch.chessduck.R

/**
 * Rôle d'un accent :
 * - [text] : texte, icône ou bordure posés sur une surface du thème (≥ 4,5:1) ;
 * - [fill] : couleur de remplissage d'un bouton principal ;
 * - [onFill] : texte posé sur ce remplissage (≥ 4,5:1).
 */
data class AccentRole(val text: Color, val fill: Color, val onFill: Color)

/**
 * Palette sémantique ChessDuck « Ardoise & Or ».
 * Les couleurs de base [gold], [green], [blue], [red] servent aux éléments graphiques (flèches, surlignages,
 * jauges) ; tout texte d'accent passe par [goldText], [greenText]… ou par [role], qui garantissent le contraste.
 */
data class DuckColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val surfaceHi: Color,
    val text: Color,
    val muted: Color,
    /** Séparateurs décoratifs. */
    val outline: Color,
    /** Bordures de composants interactifs (≥ 3:1 sur les surfaces). */
    val outlineStrong: Color,
    val gold: Color,
    val green: Color,
    val blue: Color,
    val red: Color,
    val goldRole: AccentRole,
    val greenRole: AccentRole,
    val blueRole: AccentRole,
    val redRole: AccentRole,
    val squareLight: Color = Color(0xFFF0D9B5),
    val squareDark: Color = Color(0xFFB58863),
    /** Coordonnées de l'échiquier : texte et pastille de fond (lisibles même sous une pièce). */
    val coordInk: Color = Color(0xFF5C3D24),
    val coordPill: Color = Color(0xD9F0D9B5),
    /** Couleur de sélection et des destinations légales. */
    val select: Color = Color(0xFF10B981),
    /** Surlignage du dernier coup et halo du roi en échec. */
    val lastMoveTint: Color = Color(0x66F7EC5E),
    val checkGlow: Color = Color(0xFFEF4444),
    val kid: Boolean = false,
    /** Palette adaptée au daltonisme (Bleu-Orange) : les couleurs codées (annotations…) passent en bleu / vermillon. */
    val colorBlind: Boolean = false,
) {
    val goldText get() = goldRole.text
    val greenText get() = greenRole.text
    val blueText get() = blueRole.text
    val redText get() = redRole.text

    /** Texte posé sur un remplissage or (badge ELO, bouton principal or). */

    val neutralRole get() = AccentRole(text, surfaceHi, text)

    /** Rôle correspondant à une couleur d'accent de base (or, vert, bleu, rouge) ; neutre si null. */
    fun role(accent: Color?): AccentRole = when (accent) {
        null -> neutralRole
        gold -> goldRole
        green -> greenRole
        blue -> blueRole
        red -> redRole
        else -> AccentRole(accent, accent, if (accent.luminance() > 0.4f) Color(0xFF0F172A) else Color.White)
    }
}

/**
 * Échelle des rayons de coins : petits éléments (badges, pastilles de case), contrôles et cartes,
 * grands conteneurs, mode enfant. Exceptions voulues : l'échiquier (4 dp, pour ne pas rogner les cases
 * d'angle) et les fines barres de progression (entièrement arrondies).
 */
object DuckRadius {
    val S = 8.dp
    val M = 12.dp
    val L = 16.dp
    val Kid = 24.dp
}

private val Ink = Color(0xFF0F172A)

val NightColors = DuckColors(
    dark = true,
    bg = Color(0xFF0F172A), surface = Color(0xFF1E293B), surfaceSubtle = Color(0xFF172033), surfaceHi = Color(0xFF334155),
    text = Color(0xFFF8FAFC), muted = Color(0xFFCBD5E1), outline = Color(0xFF475569), outlineStrong = Color(0xFF94A3B8),
    gold = Color(0xFFF59E0B), green = Color(0xFF10B981), blue = Color(0xFF38BDF8), red = Color(0xFFF87171),
    goldRole = AccentRole(Color(0xFFF59E0B), Color(0xFFF59E0B), Ink),
    greenRole = AccentRole(Color(0xFF34D399), Color(0xFF10B981), Ink),
    blueRole = AccentRole(Color(0xFF38BDF8), Color(0xFF38BDF8), Ink),
    redRole = AccentRole(Color(0xFFFCA5A5), Color(0xFFF87171), Ink),
)

val DayColors = DuckColors(
    dark = false,
    bg = Color(0xFFF8FAFC), surface = Color(0xFFFFFFFF), surfaceSubtle = Color(0xFFEEF2F6), surfaceHi = Color(0xFFE2E8F0),
    text = Color(0xFF0F172A), muted = Color(0xFF475569), outline = Color(0xFFCBD5E1), outlineStrong = Color(0xFF64748B),
    gold = Color(0xFFF59E0B), green = Color(0xFF10B981), blue = Color(0xFF0284C7), red = Color(0xFFDC2626),
    // Accents foncés pour le texte sur fond clair ; remplissages choisis pour un texte ≥ 4,5:1.
    goldRole = AccentRole(Color(0xFF92400E), Color(0xFFF59E0B), Ink),
    greenRole = AccentRole(Color(0xFF065F46), Color(0xFF047857), Color.White),
    blueRole = AccentRole(Color(0xFF075985), Color(0xFF0369A1), Color.White),
    redRole = AccentRole(Color(0xFFB91C1C), Color(0xFFDC2626), Color.White),
)

/**
 * Palettes au choix (Paramètres) : chacune décline les surfaces et l'accent principal en Nuit et en Jour, sans toucher
 * à l'échiquier en bois ; toutes respectent les contrastes WCAG AA (ContrastTest). [BLUE_ORANGE] remplace le couple
 * vert / rouge (réussite / erreur) par bleu / vermillon (palette Okabe-Ito), lisible avec un daltonisme rouge-vert.
 */
/**
 * Matières d'échiquier au choix (Paramètres) : cases claires et foncées, encre et pastille des coordonnées.
 * Les coordonnées restent lisibles (≥ 4,5:1) sur les deux couleurs de cases (ContrastTest).
 */
enum class BoardTheme(val label: String, val light: Color, val dark: Color, val coordInk: Color) {
    WOOD("Bois classique", Color(0xFFF0D9B5), Color(0xFFB58863), Color(0xFF5C3D24)),
    SLATE("Ardoise", Color(0xFFDEE3E6), Color(0xFF8CA2AD), Color(0xFF2B3A42)),
    TOURNAMENT("Vert tournoi", Color(0xFFEEEED2), Color(0xFF769656), Color(0xFF34481F)),
    AMETHYST("Améthyste et lin", Color(0xFFF1E9DC), Color(0xFF9F86C0), Color(0xFF45305F));

    fun applyTo(c: DuckColors) = c.copy(
        squareLight = light, squareDark = dark, coordInk = coordInk, coordPill = light.copy(alpha = 0.85f),
        // Vert tournoi : la sélection verte se confondrait avec les cases foncées olive ; bleu franc à la place
        // (la palette daltonienne a déjà sa propre sélection bleue).
        select = if (this == TOURNAMENT && !c.colorBlind) TOURNAMENT_SELECT else c.select,
    )

    companion object {
        fun of(index: Int): BoardTheme = entries.getOrElse(index) { WOOD }

        /** Sélection sur l'échiquier Vert tournoi : bleu franc, distinct des cases olive comme des cases crème. */
        val TOURNAMENT_SELECT = Color(0xFF1E40AF)
    }
}

enum class DuckPalette(val label: String, val description: String, val night: DuckColors, val day: DuckColors) {
    SLATE_GOLD("Ardoise & Or", "La charte ChessDuck : ardoise et or.", NightColors, DayColors),
    AMETHYST(
        "Améthyste", "Violet profond, assorti à l'icône.",
        NightColors.copy(
            bg = Color(0xFF120F24), surface = Color(0xFF1F1A38), surfaceSubtle = Color(0xFF18142E), surfaceHi = Color(0xFF322B55),
            muted = Color(0xFFD4CDEB), outline = Color(0xFF4C4378), outlineStrong = Color(0xFF9B92C9),
            gold = Color(0xFFA78BFA), goldRole = AccentRole(Color(0xFFC4B5FD), Color(0xFFA78BFA), Ink),
        ),
        DayColors.copy(
            bg = Color(0xFFF8F6FE), surface = Color(0xFFFFFFFF), surfaceSubtle = Color(0xFFF0ECFC), surfaceHi = Color(0xFFE2DCF7),
            text = Color(0xFF1E1538), muted = Color(0xFF4E4470), outline = Color(0xFFCFC6EC), outlineStrong = Color(0xFF6E62A0),
            gold = Color(0xFF7C3AED), goldRole = AccentRole(Color(0xFF5B21B6), Color(0xFF6D28D9), Color.White),
        ),
    ),
    WALNUT(
        "Noyer", "Bois chaleureux et orange, comme l'échiquier.",
        NightColors.copy(
            bg = Color(0xFF17110D), surface = Color(0xFF261C16), surfaceSubtle = Color(0xFF1F1712), surfaceHi = Color(0xFF3A2C22),
            text = Color(0xFFFBF5EF), muted = Color(0xFFE2D3C4), outline = Color(0xFF5A463A), outlineStrong = Color(0xFFA8927F),
            gold = Color(0xFFFB923C), goldRole = AccentRole(Color(0xFFFDBA74), Color(0xFFFB923C), Ink),
        ),
        DayColors.copy(
            bg = Color(0xFFFBF7F2), surface = Color(0xFFFFFFFF), surfaceSubtle = Color(0xFFF6F0E8), surfaceHi = Color(0xFFE9DDCF),
            text = Color(0xFF24170F), muted = Color(0xFF5E4B3D), outline = Color(0xFFDCCBB9), outlineStrong = Color(0xFF8A7360),
            gold = Color(0xFFC2410C), goldRole = AccentRole(Color(0xFF9A3412), Color(0xFFC2410C), Color.White),
        ),
    ),
    GRAPHITE_ROSE(
        "Graphite & Rose", "Gris neutre et rose vif.",
        NightColors.copy(
            bg = Color(0xFF121214), surface = Color(0xFF1E1E22), surfaceSubtle = Color(0xFF18181B), surfaceHi = Color(0xFF323238),
            text = Color(0xFFFAFAFA), muted = Color(0xFFD4D4DC), outline = Color(0xFF4B4B55), outlineStrong = Color(0xFF9C9CA8),
            gold = Color(0xFFF472B6), goldRole = AccentRole(Color(0xFFF9A8D4), Color(0xFFF472B6), Ink),
        ),
        DayColors.copy(
            bg = Color(0xFFF7F7F8), surface = Color(0xFFFFFFFF), surfaceSubtle = Color(0xFFEFEFF2), surfaceHi = Color(0xFFE2E2E7),
            text = Color(0xFF18181B), muted = Color(0xFF52525B), outline = Color(0xFFD4D4D8), outlineStrong = Color(0xFF71717A),
            gold = Color(0xFFDB2777), goldRole = AccentRole(Color(0xFF9D174D), Color(0xFFBE185D), Color.White),
        ),
    ),
    BLUE_ORANGE(
        "Bleu-Orange", "Adaptée au daltonisme : réussite en bleu, erreur en vermillon.",
        NightColors.copy(
            gold = Color(0xFFF0E442), goldRole = AccentRole(Color(0xFFF0E442), Color(0xFFF0E442), Ink),
            green = Color(0xFF56B4E9), greenRole = AccentRole(Color(0xFF7CC6F0), Color(0xFF56B4E9), Ink),
            blue = Color(0xFFCC79A7), blueRole = AccentRole(Color(0xFFE3A5C7), Color(0xFFCC79A7), Ink),
            red = Color(0xFFE07A3F), redRole = AccentRole(Color(0xFFF3A06E), Color(0xFFE07A3F), Ink),
            select = Color(0xFF0072B2), colorBlind = true,
        ),
        DayColors.copy(
            gold = Color(0xFFF0E442), goldRole = AccentRole(Color(0xFF6B5D00), Color(0xFFF0E442), Ink),
            green = Color(0xFF0072B2), greenRole = AccentRole(Color(0xFF005A8C), Color(0xFF0072B2), Color.White),
            blue = Color(0xFFA64D7E), blueRole = AccentRole(Color(0xFF8E3A68), Color(0xFFA64D7E), Color.White),
            red = Color(0xFFD55E00), redRole = AccentRole(Color(0xFFA63F00), Color(0xFFB34D00), Color.White),
            select = Color(0xFF0072B2), colorBlind = true,
        ),
    );

    fun colors(dark: Boolean): DuckColors = if (dark) night else day

    companion object {
        fun of(index: Int): DuckPalette = entries.getOrElse(index) { SLATE_GOLD }
    }
}

/** Mode enfant : bleu ciel très doux, cases menthe et vanille, boutons denses à texte blanc lisible. */
val KidColors = DuckColors(
    dark = false,
    bg = Color(0xFFEBF6FF), surface = Color(0xFFFFFFFF), surfaceSubtle = Color(0xFFF4FAFF), surfaceHi = Color(0xFFD6ECFF),
    text = Color(0xFF1F3B57), muted = Color(0xFF4A6785), outline = Color(0xFF9CC9F0), outlineStrong = Color(0xFF4A6785),
    gold = Color(0xFFF59E0B), green = Color(0xFF237A36), blue = Color(0xFF0369A1), red = Color(0xFFD93829),
    goldRole = AccentRole(Color(0xFF8A5A00), Color(0xFFF59E0B), Color(0xFF1F3B57)),
    greenRole = AccentRole(Color(0xFF17602A), Color(0xFF237A36), Color.White),
    blueRole = AccentRole(Color(0xFF075985), Color(0xFF0369A1), Color.White),
    redRole = AccentRole(Color(0xFFA12A1E), Color(0xFFD93829), Color.White),
    squareLight = Color(0xFFFFFDF2), squareDark = Color(0xFF98DDCA),
    coordInk = Color(0xFF17594B), coordPill = Color(0xCCFFFFFF),
    select = Color(0xFFFF9F1C),
    kid = true,
)

val LocalDuck = staticCompositionLocalOf { NightColors }

/** Police imposée à tous les textes (Fredoka en mode enfant, police système sinon). */
val LocalDuckFont = staticCompositionLocalOf<FontFamily?> { null }

/**
 * Mise en page à deux colonnes (échiquier d'un côté, commandes de l'autre) : source de vérité unique, calculée une
 * fois à la racine à partir de la taille de la fenêtre et lue par la navigation, ModuleLayout et la revue.
 */
val LocalIsTwoPane = staticCompositionLocalOf { false }

/** Réglage « gaucher » : en deux colonnes, l'échiquier passe à droite et les commandes à gauche (le rail reste à gauche). */
val LocalBoardRight = staticCompositionLocalOf { false }

/** Règle unique : la fenêtre est nettement plus large que haute (tablette ou téléphone en paysage). */
fun isTwoPane(width: Dp, height: Dp): Boolean = width > height * 1.15f

/**
 * Paysage compact (téléphone tourné) : deux colonnes, mais moins de 480 dp de haut. L'en-tête global disparaît
 * (Paramètres passe dans le rail) et les écrans resserrent leurs rangées pour garder leurs textes visibles.
 */
val LocalCompactHeight = staticCompositionLocalOf { false }

fun isCompactHeight(height: Dp): Boolean = height < 480.dp

/** Affichage des coordonnées a–h / 1–8 sur l'échiquier (réglage utilisateur). */
val LocalShowCoords = staticCompositionLocalOf { true }

/** Police Fredoka (Google Fonts, licence OFL), en graisses variables. */
@OptIn(ExperimentalTextApi::class)
val Fredoka = FontFamily(
    Font(R.font.fredoka, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.fredoka, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.fredoka, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.fredoka, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.fredoka, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

/** Chiffres tabulaires : scores, ELO, numéros de coups et compteurs restent alignés. */
const val TNUM = "tnum"

/** Style des coups en notation algébrique (bande des coups, tableau de la revue) : chiffres tabulaires, semi-gras. */
val Typography.chessMove: TextStyle get() = labelLarge.copy(fontWeight = FontWeight.SemiBold)

/** Échelle typographique M3 de ChessDuck ; aucun texte sous 11 sp. */
fun duckTypography(font: FontFamily?): Typography {
    val f = font ?: FontFamily.Default
    fun s(size: Int, weight: FontWeight, line: Int) =
        TextStyle(fontFamily = f, fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, fontFeatureSettings = TNUM)
    return Typography(
        displaySmall = s(28, FontWeight.Bold, 34),
        headlineSmall = s(22, FontWeight.Bold, 28),
        titleLarge = s(20, FontWeight.Bold, 26),
        titleMedium = s(16, FontWeight.SemiBold, 22),
        titleSmall = s(14, FontWeight.SemiBold, 20),
        bodyLarge = s(16, FontWeight.Normal, 24),
        bodyMedium = s(14, FontWeight.Normal, 20),
        bodySmall = s(12, FontWeight.Normal, 16),
        labelLarge = s(13, FontWeight.SemiBold, 18),
        labelMedium = s(12, FontWeight.Medium, 16),
        labelSmall = s(11, FontWeight.Medium, 14),
    )
}

private fun schemeOf(c: DuckColors): ColorScheme {
    val base = if (c.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c.goldRole.fill, onPrimary = c.goldRole.onFill,
        primaryContainer = c.goldRole.fill.copy(alpha = 0.18f).compositeOver(c.surface), onPrimaryContainer = c.goldRole.text,
        secondary = c.blueRole.fill, onSecondary = c.blueRole.onFill,
        secondaryContainer = c.surfaceHi, onSecondaryContainer = c.text,
        tertiary = c.greenRole.fill, onTertiary = c.greenRole.onFill,
        error = c.redRole.fill, onError = c.redRole.onFill,
        background = c.bg, onBackground = c.text, surface = c.surface, onSurface = c.text,
        surfaceVariant = c.surfaceHi, onSurfaceVariant = c.muted, outline = c.outlineStrong, outlineVariant = c.outline,
        surfaceContainerLowest = c.bg, surfaceContainerLow = c.surfaceSubtle, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surfaceHi, surfaceContainerHighest = c.surfaceHi,
        inverseSurface = c.text, inverseOnSurface = c.bg,
    )
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

/**
 * Thème ChessDuck : [dark] Nuit/Jour, [kid] mode enfant (palette dédiée et police Fredoka),
 * [palette] palette choisie dans les Paramètres (sans effet en mode enfant).
 */
@Composable
fun ChessDuckTheme(
    dark: Boolean,
    kid: Boolean = false,
    palette: DuckPalette = DuckPalette.SLATE_GOLD,
    board: BoardTheme = BoardTheme.WOOD,
    content: @Composable () -> Unit,
) {
    // Le mode enfant garde son échiquier ; ailleurs, la matière choisie remplace les cases et les coordonnées.
    val c = if (kid) KidColors else board.applyTo(palette.colors(dark))
    val font = if (kid) Fredoka else null
    CompositionLocalProvider(LocalDuck provides c, LocalDuckFont provides font) {
        MaterialTheme(colorScheme = schemeOf(c), typography = duckTypography(font), content = content)
    }
}
