package app.tonlage.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tonlage.AppCore
import app.tonlage.BuildConfig
import java.time.LocalDate

private const val PROBESATZ = "a027"

@Composable
fun Einstellungsseite(core: AppCore, meldungen: SnackbarHostState) = Rahmen(
    titel = "Einstellungen",
    info = "Die Stimme gilt sofort für alle Lektionen und den Tontrainer.\n\n" +
        "Deine Daten liegen nur auf diesem Gerät. Mit einer Sicherung nimmst du sie auf ein anderes Handy mit. " +
        "Dein Name und dein Lernstand stehen lesbar in dieser Datei.",
    meldungen = meldungen,
    zurueck = core::zurueck,
) {
    var zuruecksetzen by rememberSaveable { mutableStateOf(false) }
    var laden by rememberSaveable { mutableStateOf(false) }
    val speichern = rememberLauncherForActivityResult(CreateDocument("application/json")) { ziel ->
        ziel?.let(core::sicherungSchreiben)
    }
    val oeffnen = rememberLauncherForActivityResult(OpenDocument()) { quelle ->
        quelle?.let(core::sicherungLaden)
    }

    Ueberschrift("Stimme")
    Text("Tippe auf eine Stimme, um sie zu hören und auszuwählen.")
    Column(Modifier.selectableGroup()) {
        core.inhalt.stimmen.forEach { stimme ->
            val gewaehlt = core.inhalt.stimme(core.stand.stimme) == stimme
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(gewaehlt, role = Role.RadioButton) {
                    core.stimmeWaehlen(stimme.id)
                    core.sprechen(PROBESATZ)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(gewaehlt, onClick = null, Modifier.padding(end = 12.dp))
                Column {
                    Viet(stimme.name, stil = MaterialTheme.typography.titleMedium)
                    Text(stimme.beschreibung)
                }
            }
        }
    }

    HorizontalDivider()
    Ueberschrift("Dein Name")
    OutlinedTextField(
        core.stand.name,
        core::nameAendern,
        Modifier.fillMaxWidth(),
        label = { Text("Name (freiwillig)") },
        supportingText = { Text("Steht dann im Satz „Con tên là …“. Die Stimme lässt ihn aus.") },
        singleLine = true,
    )

    HorizontalDivider()
    Ueberschrift("Lernstand")
    Nebenknopf("Sicherung speichern", Modifier.fillMaxWidth()) {
        speichern.launch("tonlage-sicherung-${LocalDate.now()}.json")
    }
    Nebenknopf("Sicherung laden", Modifier.fillMaxWidth()) { laden = true }
    Nebenknopf("Von vorn beginnen", Modifier.fillMaxWidth()) { zuruecksetzen = true }

    HorizontalDivider()
    Ueberschrift("Über diese App")
    Text(
        "Version ${BuildConfig.VERSION_NAME}. Die App hat keinen Internetzugriff und enthält weder Werbung noch Tracking.",
    )
    Text(
        "Die Stimmen sind künstlich erzeugt, mit VieNeu-TTS v3 Turbo von Phạm Nguyễn Ngọc Bảo (Apache-Lizenz 2.0). " +
            "Kein Muttersprachler hat Texte und Aussprache bisher geprüft.",
    )

    if (zuruecksetzen) {
        Rueckfrage(
            "Von vorn beginnen?",
            "Punkte, Lerntage, Sterne und der Stand aller Karten werden gelöscht. Stimme, Name und deine Tonlage bleiben.",
            "Löschen",
            abbrechen = { zuruecksetzen = false },
        ) {
            zuruecksetzen = false
            core.zuruecksetzen()
        }
    }
    if (laden) {
        Rueckfrage(
            "Sicherung laden?",
            "Dein jetziger Lernstand auf diesem Gerät wird durch den Stand aus der Datei ersetzt.",
            "Datei auswählen",
            abbrechen = { laden = false },
        ) {
            laden = false
            // Manche Dateiverwaltungen kennen den Typ JSON nicht, darum alles anbieten und selbst prüfen.
            oeffnen.launch(arrayOf("*/*"))
        }
    }
}

@Composable
private fun Ueberschrift(text: String) =
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
