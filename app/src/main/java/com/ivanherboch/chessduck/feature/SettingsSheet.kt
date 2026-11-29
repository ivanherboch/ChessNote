package com.ivanherboch.chessduck.feature

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ivanherboch.chessduck.ui.icons.Download
import com.ivanherboch.chessduck.ui.icons.SystemUpdate
import com.ivanherboch.chessduck.ui.icons.Folder
import androidx.compose.foundation.layout.IntrinsicSize
import com.ivanherboch.chessduck.ui.icons.Replay
import com.ivanherboch.chessduck.ui.ConfirmDialog
import com.ivanherboch.chessduck.data.DEFAULT_ELO
import com.ivanherboch.chessduck.ui.DuckPalette
import com.ivanherboch.chessduck.ui.DuckRadius
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.ivanherboch.chessduck.ui.icons.ChildCare
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivanherboch.chessduck.data.SettingsRepository
import com.ivanherboch.chessduck.data.AppUpdates
import com.ivanherboch.chessduck.data.AppRelease
import com.ivanherboch.chessduck.data.UpdateCheck
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import com.ivanherboch.chessduck.ui.Narrator
import com.ivanherboch.chessduck.ui.ButtonVariant
import com.ivanherboch.chessduck.ui.DuckButton
import androidx.compose.foundation.layout.fillMaxHeight
import com.ivanherboch.chessduck.ui.BoardTheme
import android.content.Intent
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import com.ivanherboch.chessduck.ui.DuckSegmentedRow
import com.ivanherboch.chessduck.ui.DuckSheet
import com.ivanherboch.chessduck.ui.DuckTextField
import com.ivanherboch.chessduck.ui.LocalDuck
import com.ivanherboch.chessduck.ui.SectionTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ligne de réglage M3 : titre, description et interrupteur. */
@Composable
internal fun SwitchRow(title: String, description: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val c = LocalDuck.current
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall) },
        supportingContent = description?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        trailingContent = {
            Switch(
                checked = checked, onCheckedChange = null, enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = c.goldRole.onFill, checkedTrackColor = c.goldRole.fill,
                    uncheckedThumbColor = c.outlineStrong, uncheckedTrackColor = c.surfaceHi, uncheckedBorderColor = c.outlineStrong,
                ),
            )
        },
        colors = ListItemDefaults.colors(containerColor = c.surface, headlineColor = c.text, supportingColor = c.muted),
        // Toute la ligne bascule le réglage (cible large, annoncée comme un interrupteur par TalkBack).
        modifier = Modifier.padding(vertical = 2.dp).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    )
}

/**
 * Champ de pseudo : libellé flottant, compteur, validation par la touche « OK » du clavier.
 * L'écriture DataStore est différée de 300 ms pendant la frappe (une transaction par pause et non par lettre),
 * puis forcée à la validation, à la perte du focus et à la fermeture du tiroir : aucune saisie n'est perdue.
 */
@Composable
internal fun PseudoField(label: String, initial: String, fallback: String, onSave: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var value by remember { mutableStateOf(initial) }
    var dirty by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val save by rememberUpdatedState(onSave)
    fun flush() {
        if (!dirty) return
        dirty = false
        save(value.trim().ifEmpty { fallback })
    }
    // Changement venu d'ailleurs (autre écran, restauration) : appliqué seulement hors saisie.
    LaunchedEffect(initial) {
        if (!focused && !dirty && initial != value.trim().ifEmpty { fallback }) value = initial
    }
    LaunchedEffect(value, dirty) {
        if (dirty) { delay(300); flush() }
    }
    DisposableEffect(Unit) { onDispose { flush() } }
    DuckTextField(
        value = value,
        onValueChange = { v -> value = v.take(16); dirty = true },
        label = label,
        supportingText = { Text("${value.length}/16", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { flush(); focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().onFocusChanged { st ->
            val was = focused
            focused = st.isFocused
            if (was && !st.isFocused) flush()
        },
    )
}

/**
 * Interrupteur d'une voix : neutre (grisé) tant que le moteur vocal n'a pas répondu, grisé avec une explication
 * si aucune voix française hors-ligne n'est installée.
 */
@Composable
private fun VoiceSwitch(title: String, description: String, checked: Boolean, voice: Boolean?, onChange: (Boolean) -> Unit) =
    SwitchRow(
        title,
        when (voice) {
            false -> "Aucune voix française hors-ligne n'est installée sur ce téléphone."
            null -> "Recherche d'une voix française…"
            true -> description
        },
        checked && voice != false, enabled = voice == true, onChange = onChange,
    )

/**
 * Paramètres globaux (persistés via DataStore), collectés uniquement pendant que le tiroir est ouvert.
 * Les réglages sont écrits dans [scope], la portée de l'application : fermer le tiroir n'annule jamais l'écriture.
 */
@Composable
fun SettingsSheet(prefs: SettingsRepository, narrator: Narrator, scope: CoroutineScope, updates: AppUpdates, onClose: () -> Unit) {
    val settings by prefs.settings.collectAsStateWithLifecycle(initialValue = null)
    // Une voix française hors-ligne est-elle installée ? (null tant que le moteur n'a pas répondu)
    val voice by narrator.available.collectAsStateWithLifecycle()
    LaunchedEffect(narrator) { narrator.prepare() }
    val context = LocalContext.current
    val st = settings ?: return
    val c = LocalDuck.current
    var resetElo by remember { mutableStateOf(false) }
    // Sauvegarde hors-ligne : fichier JSON choisi par l'utilisateur (aucune permission de stockage).
    val backup = remember { (context.applicationContext as? com.ivanherboch.chessduck.ChessDuckApp)?.container?.backup }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && backup != null) scope.launch {
            backupStatus = runCatching {
                val json = backup.exportJson(version)
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } ?: error("fichier") }
                "Progression exportée : gardez ce fichier en lieu sûr (cloud, ordinateur)."
            }.getOrElse { "L'export n'a pas abouti : choisissez un autre emplacement." }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) pendingImport = uri }
    // Mise à jour : ChessDuck n'est pas sur le Play Store ; chaque version est publiée sur GitHub avec son APK.
    val uiScope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<AppRelease?>(null) }
    val checkNow: () -> Unit = {
        if (!checking) uiScope.launch {
            checking = true
            updateMessage = null
            val r = updates.check()
            val now = System.currentTimeMillis()
            when (r) {
                is UpdateCheck.Available -> {
                    prefs.setUpdateCheck(now, r.release.version)
                    prefs.setUpdateSeen(r.release.version)
                    found = r.release
                }
                UpdateCheck.UpToDate -> {
                    prefs.setUpdateCheck(now, "")
                    updateMessage = "Vous avez la dernière version (${updates.currentVersion})."
                }
                UpdateCheck.Offline -> updateMessage = "Pas de connexion : réessayez plus tard."
                UpdateCheck.Failed -> updateMessage = "La recherche n'a pas abouti : réessayez plus tard."
            }
            checking = false
        }
    }
    val newer = st.updateAvailable.takeIf { AppUpdates.isNewer(it, updates.currentVersion) }
    // Les Paramètres ouverts, la nouvelle version est vue : la pastille de l'icône s'efface.
    LaunchedEffect(newer) { if (newer != null && newer != st.updateSeen) prefs.setUpdateSeen(newer) }
    // Ordre : le mode enfant (il change toute l'application), qui joue, comment se passe la partie, à quoi elle
    // ressemble, ce qu'on entend ; puis la progression et sa sauvegarde, les mises à jour et, tout en bas, l'à-propos.
    DuckSheet("Paramètres", onClose) {
        if (newer != null) UpdateBanner(newer, checking, checkNow)
        SectionTitle("Mode enfant")
        DuckButton(
            "Activer le mode enfant", { onClose(); scope.launch { prefs.setKidMode(true) } }, Modifier.fillMaxWidth(),
            accent = c.green, filled = true, icon = Icons.Rounded.ChildCare,
        )
        Text(
            "Un écran joyeux et coloré pour jouer à deux avec un enfant : grand échiquier, cavalier en forme de girafe, " +
                "animations qui montrent comment chaque pièce bouge, sans ordinateur ni historique.",
            color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
        )

        SectionTitle("Joueurs")
        PseudoField("Pseudo du joueur", st.pseudo, "Joueur") { v -> scope.launch { prefs.setPseudo(v) } }
        PseudoField("Pseudo du joueur 2 (mode 2 joueurs)", st.pseudo2, "Joueur 2") { v -> scope.launch { prefs.setPseudo2(v) } }

        SectionTitle("Pendant la partie")
        SwitchRow("Afficher les coordonnées", "Lettres a–h et chiffres 1–8 sur l'échiquier. Masquez-les pour vous entraîner à la notation.", st.coords) { v ->
            scope.launch { prefs.setCoords(v) }
        }
        SwitchRow("Confirmer l'abandon et la nouvelle partie", "Demande une confirmation quand une partie est en cours.", st.confirmActions) { v ->
            scope.launch { prefs.setConfirmActions(v) }
        }

        // Apparence : thème et disposition, puis les deux choix de couleurs, à la suite.
        SectionTitle("Affichage")
        DuckSegmentedRow(listOf("Système", "Jour", "Nuit"), st.themeMode, { i -> scope.launch { prefs.setThemeMode(i) } }, Modifier.fillMaxWidth())
        SwitchRow(
            "Échiquier à droite (gaucher)",
            "En paysage, l'échiquier passe à droite et les boutons à gauche, sous le pouce gauche. Dans tous les modes.",
            st.boardRight,
        ) { v -> scope.launch { prefs.setBoardRight(v) } }
        SectionTitle("Couleurs de l'application")
        Column(Modifier.selectableGroup()) {
            for (palette in DuckPalette.entries) {
                PaletteOption(palette, selected = st.palette == palette.ordinal) { scope.launch { prefs.setPalette(palette.ordinal) } }
            }
        }
        SectionTitle("Couleurs de l'échiquier")
        BoardThemePicker(BoardTheme.of(st.boardTheme)) { t -> scope.launch { prefs.setBoardTheme(t.ordinal) } }

        // Tout ce qui s'entend ou se sent ; les deux voix ensemble, au-dessus du bouton qui en installe une.
        SectionTitle("Son, voix et vibrations")
        SwitchRow("Bruit des pièces", "Petit bruit de bois quand une pièce se pose.", st.sound) { v -> scope.launch { prefs.setSound(v) } }
        SwitchRow("Vibrations", "Retour haptique au toucher, aux erreurs et aux réussites.", st.haptics) { v -> scope.launch { prefs.setHaptics(v) } }
        VoiceSwitch("Lecture vocale des leçons", "L'Académie lit à voix haute les commentaires de Comprendre.", st.narration, voice) { v ->
            scope.launch { prefs.setNarration(v) }
        }
        VoiceSwitch(
            "Voix en mode enfant", "Lit chaque façon de bouger au moment où l'enfant la voit, une seule fois. Rien n'est lu pendant les parties.",
            st.kidNarration, voice,
        ) { v -> scope.launch { prefs.setKidNarration(v) } }
        if (voice == false) {
            DuckButton(
                "Installer une voix française",
                { runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                Modifier.fillMaxWidth(), variant = ButtonVariant.OUTLINED,
            )
        }

        // Sauvegarde Android : la base des problèmes (plus de 25 Mo) en est exclue ; ce fichier garde toute la progression.
        // La réinitialisation, irréversible, ferme la section, à l'écart des réglages courants.
        SectionTitle("Progression et sauvegarde")
        Text(
            "Votre ELO : ${st.elo}. Un seul niveau pour tout ChessDuck : il évolue avec vos problèmes (au premier essai de " +
                "chacun) et vos parties classées contre l'Ordinateur (formule FIDE, K = 32). Il sert à « Mon niveau » dans les Problèmes.",
            color = c.muted, style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "Le fichier de sauvegarde garde toute votre progression : leçons, problèmes, parties, tests, ELO et réglages. " +
                "Pour changer de téléphone ou réinstaller sans rien perdre.",
            color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
        )
        DuckButton(
            "Exporter ma progression", { backupStatus = null; exportLauncher.launch("chessduck-sauvegarde-${java.time.LocalDate.now()}.json") },
            Modifier.fillMaxWidth().padding(top = 6.dp), enabled = backup != null, icon = Icons.Rounded.Download,
        )
        DuckButton(
            "Importer une sauvegarde", { backupStatus = null; importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            Modifier.fillMaxWidth().padding(top = 6.dp), enabled = backup != null, variant = ButtonVariant.OUTLINED, icon = Icons.Rounded.Folder,
        )
        backupStatus?.let { Text(it, color = c.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        DuckButton(
            "Réinitialiser mon ELO", { resetElo = true }, Modifier.fillMaxWidth().padding(top = 6.dp),
            enabled = st.elo != DEFAULT_ELO, variant = ButtonVariant.OUTLINED, icon = Icons.Rounded.Replay,
        )

        SectionTitle("Mises à jour")
        Text("Version installée : $version", color = c.text, style = MaterialTheme.typography.titleSmall)
        DuckButton(
            if (checking) "Recherche en cours…" else "Rechercher une mise à jour", checkNow, Modifier.fillMaxWidth().padding(top = 6.dp),
            enabled = !checking, variant = ButtonVariant.OUTLINED, icon = Icons.Rounded.SystemUpdate,
        )
        updateMessage?.let { Text(it, color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
        SwitchRow(
            "Rechercher les mises à jour chaque semaine",
            "Au lancement, au plus une fois par semaine. ChessDuck lit seulement le numéro de la dernière version publiée sur GitHub ; rien n'est envoyé.",
            st.autoUpdateCheck,
        ) { v -> scope.launch { prefs.setAutoUpdateCheck(v) } }

        SectionTitle("À propos")
        Text(
            "ChessDuck fonctionne hors-ligne : seule la recherche de mise à jour contacte GitHub. Moteur : Stockfish 11 (GPLv3). Problèmes : base ouverte Lichess (CC0). " +
                "Pièces : série classique de Cburnett et pièce féerique Girafe, Wikimedia Commons (CC BY-SA 3.0). " +
                "Icônes : Material Icons (Apache 2.0). Police du mode enfant : Fredoka (OFL).",
            color = c.muted, style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "© Ivan Herboch, 2026 · v$version", color = c.muted, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        )
    }
    found?.let { r -> UpdateDialog(r, onDownload = { openLink(context, r.apkUrl); found = null }, onDismiss = { found = null }) }
    if (resetElo) ConfirmDialog(
        "Réinitialiser votre ELO ?", "Votre ELO repartira de $DEFAULT_ELO. L'historique des parties et les problèmes résolus sont conservés.",
        "Réinitialiser", { resetElo = false; scope.launch { prefs.setElo(DEFAULT_ELO) } }, { resetElo = false },
    )
    pendingImport?.let { uri ->
        ConfirmDialog(
            "Importer cette sauvegarde ?", "Votre progression actuelle sur ce téléphone sera remplacée par celle du fichier. Exportez-la d'abord si vous voulez la garder.",
            "Importer", {
                pendingImport = null
                if (backup != null) scope.launch {
                    backupStatus = try {
                        val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } } ?: error("fichier")
                        "Sauvegarde importée : ${backup.importJson(text).summary()}."
                    } catch (e: com.ivanherboch.chessduck.data.BackupFormatException) {
                        e.message
                    } catch (e: Exception) {
                        "Impossible de lire ce fichier : rien n'a été modifié."
                    }
                }
            }, { pendingImport = null },
        )
    }
}

/** Matière de l'échiquier : quatre aperçus de 2 × 2 cases, sélection unique. */
@Composable
private fun BoardThemePicker(current: BoardTheme, onSelect: (BoardTheme) -> Unit) {
    val c = LocalDuck.current
    // Hauteur commune : toutes les boîtes s'alignent sur la plus haute (libellé sur deux lignes).
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (t in BoardTheme.entries) {
            val selected = t == current
            val shape = RoundedCornerShape(DuckRadius.M)
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(shape).background(if (selected) c.surfaceHi else c.surface)
                    .border(if (selected) 2.dp else 1.dp, if (selected) c.goldRole.fill else c.outline, shape)
                    .selectable(selected = selected, role = Role.RadioButton) { onSelect(t) }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.size(44.dp).clip(RoundedCornerShape(DuckRadius.S))) {
                    for (r in 0..1) Row(Modifier.weight(1f)) {
                        for (f in 0..1) Box(Modifier.weight(1f).fillMaxHeight().background(if ((r + f) % 2 == 0) t.light else t.dark))
                    }
                }
                Text(t.label, color = c.text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/**
 * Choix d'une palette : aperçu fidèle (fond, carte, accent principal et pastilles propres à la palette) dans le mode
 * d'affichage courant (Jour ou Nuit), nom et description ; toute la ligne est sélectionnable.
 */
@Composable
private fun PaletteOption(palette: DuckPalette, selected: Boolean, onSelect: () -> Unit) {
    val c = LocalDuck.current
    val p = palette.colors(c.dark)
    val shape = RoundedCornerShape(DuckRadius.L)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape)
            .background(if (selected) c.surfaceHi else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.goldRole.fill else c.outline, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Mini-écran : fond de la palette, carte, bouton principal et pastilles des couleurs de sens.
        Box(Modifier.size(width = 92.dp, height = 60.dp).clip(RoundedCornerShape(DuckRadius.M)).background(p.bg).border(1.dp, p.outline, RoundedCornerShape(DuckRadius.M)).padding(6.dp)) {
            Column(Modifier.fillMaxSize().clip(RoundedCornerShape(DuckRadius.S)).background(p.surface).padding(5.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(DuckRadius.S)).background(p.goldRole.fill))
                // Pastilles propres à la palette : ses couleurs de réussite / information / erreur si elle les redéfinit
                // (Bleu-Orange), sinon les nuances de son accent. Les cases d'échiquier se choisissent à part.
                val base = DuckPalette.SLATE_GOLD.colors(c.dark)
                val own = listOf(p.greenRole.fill, p.blueRole.fill, p.redRole.fill)
                val dots = if (palette == DuckPalette.SLATE_GOLD || own != listOf(base.greenRole.fill, base.blueRole.fill, base.redRole.fill)) own
                else listOf(p.goldRole.text, p.surfaceHi, p.outlineStrong)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (col in dots) Box(Modifier.size(10.dp).clip(CircleShape).background(col).border(0.5.dp, p.outline, CircleShape))
                }
            }
        }
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(palette.label, color = c.text, style = MaterialTheme.typography.titleSmall)
            Text(palette.description, color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
        RadioButton(
            selected = selected, onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = c.goldRole.fill, unselectedColor = c.outlineStrong),
        )
    }
}

/** Bandeau en tête des Paramètres : une nouvelle version a été trouvée ; « Voir » affiche ses nouveautés. */
@Composable
private fun UpdateBanner(version: String, checking: Boolean, onSee: () -> Unit) {
    val c = LocalDuck.current
    val shape = RoundedCornerShape(DuckRadius.M)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(shape).background(c.greenRole.fill.copy(alpha = if (c.dark) 0.18f else 0.12f))
            .border(1.dp, c.green, shape).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "ChessDuck $version est disponible", color = c.text, style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        DuckButton(if (checking) "…" else "Voir", onSee, enabled = !checking, accent = c.green, filled = true, icon = Icons.Rounded.SystemUpdate)
    }
}

/** Nouvelle version : ses nouveautés, et le téléchargement de l'APK (dans le navigateur). */
@Composable
private fun UpdateDialog(release: AppRelease, onDownload: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalDuck.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ChessDuck ${release.version} est disponible", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (release.notes.isNotEmpty()) {
                    Text("Nouveautés", style = MaterialTheme.typography.titleSmall)
                    for (n in release.notes) Text("• $n", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
                Text(
                    "Le fichier s'ouvre dans votre navigateur. Une fois téléchargé, touchez-le puis « Mettre à jour » : votre " +
                        "progression est conservée. La première fois, Android demande d'autoriser l'installation depuis le navigateur.",
                    color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDownload) { Text("Télécharger", color = c.greenRole.text, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Plus tard", color = c.text, style = MaterialTheme.typography.labelLarge) } },
        containerColor = c.surface,
        titleContentColor = c.text,
        textContentColor = c.text,
    )
}

/** Ouvre [url] dans le navigateur (sans effet si aucun navigateur n'est installé). */
private fun openLink(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
