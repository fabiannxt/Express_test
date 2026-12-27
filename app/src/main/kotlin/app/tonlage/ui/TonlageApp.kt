package app.tonlage.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tonlage.AppCore
import app.tonlage.R
import app.tonlage.Seite

@Composable
fun TonlageApp(core: AppCore) = TonlageTheme {
    val meldungen = remember { SnackbarHostState() }
    val meldung = core.meldung
    LaunchedEffect(meldung) {
        if (meldung == null) return@LaunchedEffect
        val rueckgaengig = meldung.rueckgaengig
        val ergebnis = meldungen.showSnackbar(
            meldung.text,
            actionLabel = rueckgaengig?.let { "Rückgängig" },
            duration = if (rueckgaengig != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        core.meldungGesehen()
        if (ergebnis == SnackbarResult.ActionPerformed) rueckgaengig?.invoke()
    }
    BackHandler(core.seite != Seite.Start) { core.zurueck() }
    // Jede Seite beginnt oben und mit eigenem Zustand.
    key(core.seite) {
        when (val seite = core.seite) {
            Seite.Start -> Startseite(core, meldungen)
            is Seite.Lektion -> {
                val tag = core.inhalt.tage.first { it.tag == seite.tag }
                Uebungsseite(core, meldungen, "Tag ${tag.tag}: ${tag.titel}", tag)
            }
            Seite.Wiederholung -> Uebungsseite(core, meldungen, "Wiederholung", null)
            Seite.Tontrainer -> Tontrainerseite(core, meldungen)
            Seite.Einstellungen -> Einstellungsseite(core, meldungen)
        }
    }
}

@Composable
private fun Startseite(core: AppCore, meldungen: SnackbarHostState) = Rahmen(
    titel = stringResource(R.string.app_name),
    info = "Jeden Tag eine Lektion, dazu die Wiederholung. Du kannst jede Lektion so oft machen, wie du willst.\n\n" +
        "Punkte gibt es für richtige Antworten. Lerntage zählen die Tage, an denen du geübt hast. " +
        "Pausen nehmen dir nichts weg.",
    meldungen = meldungen,
    zurueck = null,
) {
    val lerntage = core.stand.lerntage.size
    Text(
        "${core.stand.punkte} Punkte · $lerntage ${if (lerntage == 1) "Lerntag" else "Lerntage"}",
        style = MaterialTheme.typography.titleMedium,
    )
    val faellig = core.faellige.size
    if (faellig > 0) {
        Hauptknopf(if (faellig == 1) "1 Karte wiederholen" else "$faellig Karten wiederholen") {
            core.oeffnen(Seite.Wiederholung)
        }
    } else if (core.stand.karten.isNotEmpty()) {
        Text("Heute ist nichts mehr zu wiederholen.")
    }
    Nebenknopf("Tontrainer", Modifier.fillMaxWidth()) { core.oeffnen(Seite.Tontrainer) }

    val naechster = core.naechsterTag
    core.inhalt.tage.forEach { tag ->
        val farben = if (tag == naechster) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        }
        Card({ core.oeffnen(Seite.Lektion(tag.tag)) }, Modifier.fillMaxWidth(), colors = farben) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tag ${tag.tag}: ${tag.titel}", style = MaterialTheme.typography.titleMedium)
                Text(tag.ziel)
                val zustand = when {
                    core.begonnen(tag) -> "Angefangen, hier geht es weiter"
                    tag.tag in core.stand.erledigteTage -> "✓ Geschafft"
                    tag == naechster -> "Als Nächstes dran"
                    else -> null
                }
                if (zustand != null) Text(zustand, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Nebenknopf("Einstellungen", Modifier.fillMaxWidth()) { core.oeffnen(Seite.Einstellungen) }
}
