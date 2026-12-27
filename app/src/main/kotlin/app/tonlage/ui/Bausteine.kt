package app.tonlage.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Vorläufige, schlichte Farben. Das eigentliche Design kommt später und ersetzt nur diese Stelle. */
private val hell = lightColorScheme(
    primary = Color(0xFF1C5D6B),
    primaryContainer = Color(0xFFCBE8EE),
    onPrimaryContainer = Color(0xFF06262E),
    secondaryContainer = Color(0xFFE3EBED),
    onSecondaryContainer = Color(0xFF1A2A2E),
)
private val dunkel = darkColorScheme(
    primary = Color(0xFF8CD2E2),
    onPrimary = Color(0xFF06262E),
    primaryContainer = Color(0xFF1C5D6B),
    onPrimaryContainer = Color(0xFFDDF4F9),
    secondaryContainer = Color(0xFF2B3A3E),
    onSecondaryContainer = Color(0xFFDCE7EA),
)

@Composable
fun TonlageTheme(inhalt: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dunkel else hell, content = inhalt)

/** Gemeinsamer Rahmen: Titel, Zurück, Info-Knopf und Meldungen. Der Inhalt scrollt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Rahmen(
    titel: String,
    info: String,
    meldungen: SnackbarHostState,
    zurueck: (() -> Unit)?,
    inhalt: @Composable ColumnScope.() -> Unit,
) {
    var infoOffen by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titel, Modifier.semantics { heading() }) },
                navigationIcon = {
                    if (zurueck != null) {
                        TextButton(zurueck, Modifier.semantics { contentDescription = "Zurück" }) {
                            Text("‹", style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                },
                actions = { TextButton({ infoOffen = true }) { Text("Info") } },
            )
        },
        snackbarHost = { SnackbarHost(meldungen) },
    ) { rand ->
        Column(
            Modifier.padding(rand).imePadding().fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = inhalt,
            )
        }
    }
    if (infoOffen) {
        AlertDialog(
            onDismissRequest = { infoOffen = false },
            confirmButton = { TextButton({ infoOffen = false }) { Text("Verstanden") } },
            title = { Text(titel) },
            text = { Text(info, Modifier.verticalScroll(rememberScrollState())) },
        )
    }
}

/** Vietnamesischer Text. Die Sprachangabe sorgt dafür, dass Vorleseprogramme ihn richtig aussprechen. */
@Composable
fun Viet(text: String, modifier: Modifier = Modifier, stil: TextStyle = MaterialTheme.typography.headlineMedium) =
    Text(
        text,
        modifier,
        style = stil.copy(localeList = LocaleList("vi"), fontWeight = FontWeight.SemiBold),
    )

@Composable
fun Hauptknopf(text: String, modifier: Modifier = Modifier, aktiv: Boolean = true, klick: () -> Unit) =
    Button(klick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = aktiv) {
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }

@Composable
fun Nebenknopf(text: String, modifier: Modifier = Modifier, aktiv: Boolean = true, klick: () -> Unit) =
    OutlinedButton(klick, modifier.heightIn(min = 48.dp), enabled = aktiv) {
        Text(text, textAlign = TextAlign.Center)
    }

@Composable
fun Hoerknoepfe(hoeren: (langsam: Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Nebenknopf("Anhören", Modifier.weight(1f)) { hoeren(false) }
        Nebenknopf("Langsam", Modifier.weight(1f)) { hoeren(true) }
    }

@Composable
fun Rueckfrage(titel: String, text: String, ja: String, abbrechen: () -> Unit, bestaetigen: () -> Unit) =
    AlertDialog(
        onDismissRequest = abbrechen,
        confirmButton = { TextButton(bestaetigen) { Text(ja) } },
        dismissButton = { TextButton(abbrechen) { Text("Abbrechen") } },
        title = { Text(titel) },
        text = { Text(text) },
    )
