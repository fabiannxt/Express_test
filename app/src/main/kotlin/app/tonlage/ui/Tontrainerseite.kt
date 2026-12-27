package app.tonlage.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tonlage.AppCore
import app.tonlage.Tontrainer

@Composable
fun Tontrainerseite(core: AppCore, meldungen: SnackbarHostState) = Rahmen(
    titel = "Tontrainer",
    info = "Du sprichst ein Wort und siehst, wie deine Stimme steigt und fällt. Die breite Bahn ist das Ziel, " +
        "die schmale Linie bist du.\n\n" +
        "Geprüft wird nur der Ton, nicht die Vokale und Konsonanten. Die Bewertung ist eine Schätzung und noch nicht " +
        "mit Muttersprachlern abgeglichen. Bei mà und mạ irrt sie sich am ehesten.\n\n" +
        "Dein Mikrofon läuft nur, solange „Ich höre zu“ zu sehen ist. Es wird nichts aufgenommen oder verschickt. " +
        "Gemerkt werden nur Punkte, Sterne und deine Grundtonhöhe.",
    meldungen = meldungen,
    zurueck = core::zurueck,
) {
    var quiz by rememberSaveable { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!quiz, { core.verlassen(); quiz = false }, { Text("Sprechen") })
        FilterChip(quiz, { core.verlassen(); quiz = true }, { Text("Hörquiz") })
    }
    if (quiz) Hoerquiz(core, core.tontrainer) else Sprechen(core, core.tontrainer)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sprechen(core: AppCore, trainer: Tontrainer) {
    val context = LocalContext.current
    var neuEinstellen by rememberSaveable { mutableStateOf(false) }
    fun loslegen() = if (neuEinstellen || !trainer.eingestellt) trainer.einstellen() else trainer.sprechen()
    val frage = rememberLauncherForActivityResult(RequestPermission()) { erlaubt ->
        if (erlaubt) loslegen() else trainer.ohneMikrofon()
    }
    fun mitMikrofon(einstellen: Boolean) {
        neuEinstellen = einstellen
        val erlaubt = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (erlaubt) loslegen() else frage.launch(Manifest.permission.RECORD_AUDIO)
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        core.inhalt.toene.forEachIndexed { i, ton ->
            val sterne = core.stand.tonSterne[ton.ton] ?: 0
            FilterChip(
                selected = i == trainer.ton,
                onClick = { trainer.tonWaehlen(i) },
                label = { Text("${ton.ton} ${"★".repeat(sterne)}${"☆".repeat(3 - sterne)}") },
                modifier = Modifier.semantics { contentDescription = "Ton ${ton.ton}, $sterne von 3 Sternen" },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Viet(trainer.wort.vi, Modifier.alignByBaseline(), MaterialTheme.typography.displaySmall)
        Text(trainer.wort.de, Modifier.alignByBaseline())
    }
    Text(core.inhalt.toene[trainer.ton].anleitung)
    Tonbild(trainer.ziel, trainer.eigene)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Nebenknopf("Stimme", Modifier.weight(1f), !trainer.hoertZu) { trainer.wortHoeren() }
        Nebenknopf("Melodie", Modifier.weight(1f), !trainer.hoertZu) { trainer.melodieHoeren() }
    }
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(16.dp)) {
            Text(trainer.titel, style = MaterialTheme.typography.titleMedium)
            Text(trainer.hinweis)
        }
    }
    val aufschrift = when {
        trainer.hoertZu -> "Ich höre zu …"
        trainer.eingestellt -> "Sprechen"
        else -> "Stimme einstellen"
    }
    Hauptknopf(aufschrift, aktiv = !trainer.hoertZu) { mitMikrofon(einstellen = !trainer.eingestellt) }
    Nebenknopf("Anderes Wort", Modifier.fillMaxWidth(), !trainer.hoertZu) { trainer.anderesWort() }
    if (trainer.eingestellt) {
        Nebenknopf("Stimme neu einstellen", Modifier.fillMaxWidth(), !trainer.hoertZu) { mitMikrofon(einstellen = true) }
    }
}

@Composable
private fun Hoerquiz(core: AppCore, trainer: Tontrainer) {
    val frage = trainer.frage
    val gewaehlt = trainer.gewaehlt
    Text("Welcher Ton ist das?", style = MaterialTheme.typography.titleMedium)
    Text("Die Melodie ist ein künstlicher Ton. So hörst du nur auf das Steigen und Fallen.")
    Hauptknopf(
        when {
            frage == null -> "Melodie abspielen"
            gewaehlt == null -> "Noch einmal hören"
            else -> "Nächste Melodie"
        },
    ) { trainer.quizHoeren() }
    core.inhalt.toene.forEachIndexed { i, ton ->
        val zeichen = when {
            gewaehlt == null -> ""
            i == frage -> "✓ "
            i == gewaehlt -> "✗ "
            else -> ""
        }
        OutlinedCard(
            onClick = { trainer.quizAntworten(i) },
            modifier = Modifier.fillMaxWidth(),
            enabled = frage != null && gewaehlt == null,
        ) { Text("$zeichen${ton.woerter.first().vi} · ${ton.ton}", Modifier.padding(16.dp)) }
    }
    if (frage != null && gewaehlt != null) {
        val ton = core.inhalt.toene[frage]
        Text(
            if (gewaehlt == frage) "Richtig, +5 Punkte." else "Das war ${ton.ton}. ${ton.anleitung}",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        trainer.frageKurve?.let { Tonbild(it, emptyList()) }
    }
    if (trainer.gefragt > 0) Text("${trainer.gewusst} von ${trainer.gefragt} richtig")
}

/** Zeigt Zielbahn und eigene Tonkurve. Oben ist hoch, unten ist tief. */
@Composable
private fun Tonbild(ziel: DoubleArray, eigene: List<Pair<Double, Double>>) {
    val bahn = MaterialTheme.colorScheme.primary.copy(alpha = .3f)
    val linie = MaterialTheme.colorScheme.tertiary
    val raster = MaterialTheme.colorScheme.outlineVariant
    Column {
        Text("hoch", style = MaterialTheme.typography.labelMedium)
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(2f)
                .semantics { contentDescription = "Tonkurve: breite Bahn ist das Ziel, schmale Linie deine Stimme" },
        ) {
            fun punkt(stelle: Double, hoehe: Double): Offset {
                val rand = 16.dp.toPx()
                // Sichtbar sind 9 Halbtöne nach unten und 7 nach oben, der Rest klebt am Rand.
                val anteil = ((OBEN - hoehe) / (OBEN - UNTEN)).coerceIn(0.0, 1.0)
                return Offset(
                    (rand + stelle * (size.width - 2 * rand)).toFloat(),
                    (rand + anteil * (size.height - 2 * rand)).toFloat(),
                )
            }

            fun pfad(punkte: List<Pair<Double, Double>>) = Path().apply {
                punkte.forEachIndexed { i, (stelle, hoehe) ->
                    val p = punkt(stelle, hoehe)
                    if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
            }

            val gestrichelt = PathEffect.dashPathEffect(floatArrayOf(8f, 12f))
            for (hoehe in listOf(OBEN, 0.0, UNTEN)) {
                drawLine(raster, punkt(0.0, hoehe), punkt(1.0, hoehe), 1.dp.toPx(), pathEffect = gestrichelt)
            }
            drawPath(
                pfad(ziel.mapIndexed { i, hoehe -> i / (ziel.size - 1.0) to hoehe }),
                bahn,
                style = Stroke(22.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                pfad(eigene),
                linie,
                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        Text("tief", style = MaterialTheme.typography.labelMedium)
    }
}

private const val OBEN = 7.0
private const val UNTEN = -9.0
