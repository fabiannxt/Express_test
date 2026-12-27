package app.tonlage.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tonlage.AppCore
import app.tonlage.Seite
import app.tonlage.kern.Karte
import app.tonlage.kern.Lerntag
import app.tonlage.kern.Uebung

@Composable
fun Uebungsseite(core: AppCore, meldungen: SnackbarHostState, titel: String, tag: Lerntag?) = Rahmen(
    titel = titel,
    info = "Neue Karten schaust und hörst du dir erst an, danach kommen kurze Spiele. " +
        "Was falsch war, kommt am Ende noch einmal.\n\n" +
        "Eine richtige Antwort bringt 10 Punkte, im zweiten Anlauf 5. " +
        "Richtige Karten kommen in immer größeren Abständen wieder, falsche noch am selben Tag.\n\n" +
        "Du kannst jederzeit zurück. Solange die App geöffnet bleibt, geht es an derselben Stelle weiter.",
    meldungen = meldungen,
    zurueck = core::zurueck,
) {
    val lauf = core.lauf ?: return@Rahmen
    val sitzung = lauf.sitzung
    if (sitzung.fertig) {
        Fertig(core, sitzung.punkte, tag)
        return@Rahmen
    }
    LinearProgressIndicator({ sitzung.fortschritt }, Modifier.fillMaxWidth())
    if (tag != null && sitzung.erledigt == 0) {
        tag.erklaerungen.forEach { Text(it) }
    }
    val uebung = sitzung.aktuelle ?: return@Rahmen
    // Dieselbe Übung kann nach einem Fehler sofort wiederkommen und muss dann frisch beginnen.
    key(uebung, sitzung.erledigt, sitzung.offen.size, sitzung.falsch.size, sitzung.offen.indexOf(uebung)) {
        when (uebung) {
            is Uebung.Kennenlernen -> Kennenlernen(core, uebung.karte)
            is Uebung.Bedeutung -> Bedeutung(core, uebung, lauf.antwort)
            is Uebung.Hoeren -> Hoeren(core, uebung, lauf.antwort)
            is Uebung.Satzpuzzle -> Satzpuzzle(core, uebung, lauf.antwort)
            is Uebung.Paare -> Paare(core, uebung, lauf.antwort)
            is Uebung.Gespraech -> Gespraech(core, uebung, lauf.antwort)
        }
    }
}

@Composable
private fun Fertig(core: AppCore, punkte: Int, tag: Lerntag?) {
    Text("Geschafft!", style = MaterialTheme.typography.headlineMedium)
    Text(if (punkte > 0) "Das waren $punkte Punkte." else "Für heute bist du mit der Wiederholung durch.")
    if (tag != null) Text("Die Karten von heute kommen ab morgen in der Wiederholung dran.")
    if (tag?.tag == 1) Nebenknopf("Die Töne jetzt selbst sprechen", Modifier.fillMaxWidth()) {
        core.oeffnen(Seite.Tontrainer)
    }
    Hauptknopf("Zur Übersicht") { core.zurueck() }
}

@Composable
private fun Kennenlernen(core: AppCore, karte: Karte) {
    LaunchedEffect(Unit) { core.sprechen(karte.audio) }
    Text("Neu", style = MaterialTheme.typography.labelLarge)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Viet(core.mitName(karte.vi))
            Text(core.mitName(karte.de), style = MaterialTheme.typography.titleMedium)
            if (karte.hinweis.isNotEmpty()) Text(karte.hinweis)
        }
    }
    Hoerknoepfe { core.sprechen(karte.audio, it) }
    Text("Hör zu und sprich laut nach.")
    Hauptknopf("Weiter") { core.weiter() }
}

@Composable
private fun Bedeutung(core: AppCore, uebung: Uebung.Bedeutung, antwort: Boolean?) {
    LaunchedEffect(Unit) { core.sprechen(uebung.karte.audio) }
    Text("Was heißt das?", style = MaterialTheme.typography.titleMedium)
    Viet(core.mitName(uebung.karte.vi))
    Hoerknoepfe { core.sprechen(uebung.karte.audio, it) }
    Auswahl(uebung.antworten, uebung.karte, antwort, core) { Text(core.mitName(it.de)) }
    Rueckmeldung(core, uebung.karte, antwort)
}

@Composable
private fun Hoeren(core: AppCore, uebung: Uebung.Hoeren, antwort: Boolean?) {
    LaunchedEffect(Unit) { core.sprechen(uebung.karte.audio) }
    Text("Was hörst du?", style = MaterialTheme.typography.titleMedium)
    Hoerknoepfe { core.sprechen(uebung.karte.audio, it) }
    Auswahl(uebung.antworten, uebung.karte, antwort, core) {
        Viet(core.mitName(it.vi), stil = MaterialTheme.typography.titleLarge)
    }
    Rueckmeldung(core, uebung.karte, antwort)
}

@Composable
private fun Auswahl(
    antworten: List<Karte>,
    richtige: Karte,
    antwort: Boolean?,
    core: AppCore,
    beschriftung: @Composable (Karte) -> Unit,
) {
    var gewaehlt by remember { mutableStateOf<Karte?>(null) }
    antworten.forEach { karte ->
        val farbe = when {
            antwort == null -> MaterialTheme.colorScheme.surface
            karte == richtige -> MaterialTheme.colorScheme.primaryContainer
            karte == gewaehlt -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surface
        }
        OutlinedCard(
            onClick = {
                if (antwort == null) {
                    gewaehlt = karte
                    core.antworten(karte == richtige)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            colors = CardDefaults.outlinedCardColors(containerColor = farbe),
        ) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Nicht nur über die Farbe zeigen, was stimmt.
                if (antwort != null && karte == richtige) Text("✓")
                if (antwort != null && karte == gewaehlt && karte != richtige) Text("✗")
                beschriftung(karte)
            }
        }
    }
}

@Composable
private fun Rueckmeldung(core: AppCore, karte: Karte, antwort: Boolean?) {
    if (antwort == null) return
    Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (antwort) "Richtig!" else "Noch nicht. Das kommt gleich noch einmal.",
                style = MaterialTheme.typography.titleMedium,
            )
            Viet(core.mitName(karte.vi), stil = MaterialTheme.typography.titleLarge)
            Text(core.mitName(karte.de))
            if (karte.hinweis.isNotEmpty()) Text(karte.hinweis, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Hauptknopf("Weiter") { core.weiter() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Satzpuzzle(core: AppCore, uebung: Uebung.Satzpuzzle, antwort: Boolean?) {
    // Positionen statt Wörter, denn ein Wort kann im Satz zweimal vorkommen.
    var gelegt by remember { mutableStateOf(emptyList<Int>()) }
    Text("Leg den Satz", style = MaterialTheme.typography.titleMedium)
    Text(core.mitName(uebung.karte.de), style = MaterialTheme.typography.titleLarge)
    OutlinedCard(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (gelegt.isEmpty()) Text("Tippe unten auf die Wörter.", Modifier.padding(8.dp))
            gelegt.forEach { i ->
                Nebenknopf(uebung.steine[i], aktiv = antwort == null) { gelegt = gelegt - i }
            }
        }
    }
    if (antwort == null) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uebung.steine.forEachIndexed { i, wort ->
                if (i !in gelegt) Nebenknopf(wort) { gelegt = gelegt + i }
            }
        }
        Hoerknoepfe { core.sprechen(uebung.karte.audio, it) }
        Hauptknopf("Prüfen", aktiv = gelegt.size == uebung.steine.size) {
            core.antworten(gelegt.map { uebung.steine[it] } == uebung.karte.woerter)
            core.sprechen(uebung.karte.audio)
        }
    }
    Rueckmeldung(core, uebung.karte, antwort)
}

@Composable
private fun Paare(core: AppCore, uebung: Uebung.Paare, antwort: Boolean?) {
    var gefunden by remember { mutableStateOf(if (antwort == null) emptySet() else uebung.karten.toSet()) }
    var links by remember { mutableStateOf<Karte?>(null) }
    var rechts by remember { mutableStateOf<Karte?>(null) }
    var daneben by remember { mutableStateOf(false) }

    fun pruefen() {
        val l = links ?: return
        val r = rechts ?: return
        daneben = l != r
        if (l == r) gefunden = gefunden + l
        links = null
        rechts = null
        if (gefunden.size == uebung.karten.size) core.antworten(true)
    }

    Text("Finde die Paare", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Paarspalte(uebung.karten, gefunden, links, { links = it; core.sprechen(it.audio); pruefen() }) {
            Viet(core.mitName(it.vi), stil = MaterialTheme.typography.titleMedium)
        }
        Paarspalte(uebung.deutsch, gefunden, rechts, { rechts = it; pruefen() }) { Text(core.mitName(it.de)) }
    }
    if (antwort != null) {
        Text("Alle gefunden!", style = MaterialTheme.typography.titleMedium)
        Hauptknopf("Weiter") { core.weiter() }
    } else {
        Text(
            if (daneben) "Das passt nicht zusammen. Versuch es noch einmal." else "Tippe links und rechts auf das passende Feld.",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun RowScope.Paarspalte(
    karten: List<Karte>,
    gefunden: Set<Karte>,
    gewaehlt: Karte?,
    waehlen: (Karte) -> Unit,
    beschriftung: @Composable (Karte) -> Unit,
) = Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    karten.forEach { karte ->
        val farbe = if (karte == gewaehlt) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        OutlinedCard(
            onClick = { waehlen(karte) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            enabled = karte !in gefunden,
            colors = CardDefaults.outlinedCardColors(containerColor = farbe),
        ) {
            Column(Modifier.padding(12.dp)) { beschriftung(karte) }
        }
    }
}

@Composable
private fun Gespraech(core: AppCore, uebung: Uebung.Gespraech, antwort: Boolean?) {
    var gezeigt by remember { mutableIntStateOf(if (antwort == null) 1 else uebung.zeilen.size) }
    var aufgedeckt by remember { mutableStateOf(antwort != null) }
    Text("Ein kurzes Gespräch", style = MaterialTheme.typography.titleMedium)
    Text("Sprich deine Sätze erst selbst, dann deck sie auf.")
    uebung.zeilen.take(gezeigt).forEachIndexed { i, zeile ->
        val offen = !zeile.eigene || i < gezeigt - 1 || aufgedeckt
        LaunchedEffect(zeile, offen) { if (offen && antwort == null && i == gezeigt - 1) core.sprechen(zeile.audio) }
        val farbe = if (zeile.eigene) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
        Card(
            onClick = { if (offen) core.sprechen(zeile.audio) },
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = farbe),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(if (zeile.eigene) "Du" else "Mama", style = MaterialTheme.typography.labelLarge)
                if (offen) Viet(zeile.vi, stil = MaterialTheme.typography.titleLarge)
                Text(zeile.de)
            }
        }
    }
    val letzte = uebung.zeilen[gezeigt - 1]
    when {
        letzte.eigene && !aufgedeckt -> Hauptknopf("Aufdecken und anhören") { aufgedeckt = true }
        gezeigt < uebung.zeilen.size -> Hauptknopf("Weiter im Gespräch") {
            gezeigt++
            aufgedeckt = false
        }
        antwort == null -> Hauptknopf("Gespräch beenden") {
            core.antworten(true)
            core.weiter()
        }
        else -> Hauptknopf("Weiter") { core.weiter() }
    }
}
