package app.tonlage

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.tonlage.kern.Inhalt
import app.tonlage.kern.Karte
import app.tonlage.kern.Lernstand
import app.tonlage.kern.Lerntag
import app.tonlage.kern.Messpunkt
import app.tonlage.kern.Sitzung
import app.tonlage.kern.Speicher
import app.tonlage.kern.Tonanalyse
import app.tonlage.kern.Tonwort
import app.tonlage.kern.Uebung
import app.tonlage.kern.Uebungsplan
import app.tonlage.kern.bewerteteKarte
import app.tonlage.kern.halbtoene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import kotlin.random.Random

sealed interface Seite {
    data object Start : Seite
    data class Lektion(val tag: Int) : Seite
    data object Wiederholung : Seite
    data object Tontrainer : Seite
    data object Einstellungen : Seite
}

/** Ein begonnener Durchgang. [antwort] ist gesetzt, solange die Rückmeldung zu sehen ist. */
data class Lauf(val sitzung: Sitzung, val antwort: Boolean? = null)

data class Meldung(val text: String, val rueckgaengig: (() -> Unit)? = null)

/** Die eine Steuerung der App. Die Oberfläche zeigt ihren Zustand und ruft nur ihre Funktionen auf. */
class AppCore(app: Application) : AndroidViewModel(app) {
    val inhalt: Inhalt = Inhalt.lesen(app.assets.open("inhalt.json").bufferedReader().use { it.readText() })

    private val speicher = Speicher(app.filesDir)
    private val plan = Uebungsplan(inhalt)
    private val abspieler = Abspieler(app)

    var stand by mutableStateOf(speicher.laden())
        private set
    var seite by mutableStateOf<Seite>(Seite.Start)
        private set
    var meldung by mutableStateOf<Meldung?>(null)
        private set

    /** Begonnene Durchgänge bleiben erhalten, wenn man die Seite verlässt. */
    private var laeufe by mutableStateOf<Map<Seite, Lauf>>(emptyMap())
    val lauf: Lauf? get() = laeufe[seite]

    val tontrainer = Tontrainer(this, viewModelScope, abspieler, Mikrofon(app))

    private val heute: Long get() = LocalDate.now().toEpochDay()

    val faellige: List<Karte>
        get() {
            val karten = inhalt.karten.associateBy { it.id }
            return stand.faellige(heute).mapNotNull { karten[it] }
        }

    val naechsterTag: Lerntag? get() = inhalt.tage.firstOrNull { it.tag !in stand.erledigteTage }

    fun begonnen(tag: Lerntag): Boolean =
        laeufe[Seite.Lektion(tag.tag)]?.sitzung?.let { it.erledigt > 0 && !it.fertig } == true

    // --- Wege durch die App ---

    fun oeffnen(ziel: Seite) {
        val fertig = laeufe[ziel]?.sitzung?.fertig ?: true
        if (fertig) {
            val uebungen = when (ziel) {
                is Seite.Lektion -> inhalt.tage.firstOrNull { it.tag == ziel.tag }?.let(plan::lektion)
                Seite.Wiederholung -> plan.wiederholung(faellige.take(KARTEN_JE_WIEDERHOLUNG))
                else -> null
            }
            if (uebungen != null) laeufe = laeufe + (ziel to Lauf(Sitzung(uebungen)))
        }
        if (ziel == Seite.Tontrainer) tontrainer.bereit()
        seite = ziel
    }

    fun zurueck() {
        verlassen()
        seite = Seite.Start
    }

    /** Beim Verlassen einer Seite oder der App verstummt alles, auch das Mikrofon. */
    fun verlassen() {
        abspieler.anhalten()
        tontrainer.abbrechen()
    }

    override fun onCleared() = verlassen()

    // --- Üben ---

    /** Wertet die Antwort aus und merkt sie sich sofort. */
    fun antworten(richtig: Boolean) {
        val jetzt = lauf ?: return
        val uebung = jetzt.sitzung.aktuelle ?: return
        if (jetzt.antwort != null) return
        var neu = stand
        val karte = uebung.bewerteteKarte
        if (karte != null && jetzt.sitzung.ersterVersuch) neu = neu.beantwortet(karte.id, richtig, heute)
        if (richtig) neu = neu.mitPunkten(jetzt.sitzung.moeglichePunkte, heute)
        merken(neu)
        laeufe = laeufe + (seite to jetzt.copy(antwort = richtig))
    }

    fun weiter() {
        val jetzt = lauf ?: return
        val uebung = jetzt.sitzung.aktuelle ?: return
        abspieler.anhalten()
        if (uebung is Uebung.Kennenlernen) merken(stand.kennengelernt(listOf(uebung.karte.id), heute))
        val sitzung = jetzt.sitzung.weiter(jetzt.antwort ?: true)
        laeufe = laeufe + (seite to Lauf(sitzung))
        val ort = seite
        if (sitzung.fertig && ort is Seite.Lektion) merken(stand.copy(erledigteTage = stand.erledigteTage + ort.tag))
    }

    fun sprechen(audio: String, langsam: Boolean = false, stimme: String = stand.stimme) {
        if (!abspieler.satz(inhalt.stimme(stimme).id, audio, langsam)) {
            melden("Der Ton lässt sich gerade nicht abspielen.")
        }
    }

    /** Setzt den eigenen Namen ein, wo der Satz eine Lücke hat. */
    fun mitName(text: String): String =
        if (stand.name.isBlank()) text else text.replace("…", stand.name.trim() + ".")

    // --- Einstellungen ---

    fun stimmeWaehlen(id: String) = merken(stand.copy(stimme = id))

    fun nameAendern(name: String) = merken(stand.copy(name = name.take(30)))

    fun zuruecksetzen() {
        // Wer von vorn beginnt, will nur das Gelernte vergessen, nicht Stimme, Name und Tonlage.
        ersetzen(
            Lernstand(stimme = stand.stimme, name = stand.name, grundton = stand.grundton),
            "Dein Lernstand ist zurückgesetzt.",
        )
    }

    fun sicherungSchreiben(ziel: Uri) {
        try {
            // "wt" kürzt eine vorhandene, längere Datei.
            val ausgabe = getApplication<Application>().contentResolver.openOutputStream(ziel, "wt")
                ?: throw IOException()
            ausgabe.use { it.write(Lernstand.schreiben(stand).toByteArray()) }
            melden("Deine Sicherung ist gespeichert.")
        } catch (_: IOException) {
            melden("Die Sicherung konnte nicht gespeichert werden. Versuch es mit einem anderen Ordner.")
        } catch (_: SecurityException) {
            melden("Die Sicherung konnte nicht gespeichert werden. Versuch es mit einem anderen Ordner.")
        }
    }

    fun sicherungLaden(quelle: Uri) {
        val text = try {
            getApplication<Application>().contentResolver.openInputStream(quelle)?.use { eingabe ->
                val puffer = ByteArray(GROESSTE_SICHERUNG)
                var n = 0
                while (n < puffer.size) {
                    val neu = eingabe.read(puffer, n, puffer.size - n)
                    if (neu < 0) break
                    n += neu
                }
                String(puffer, 0, n)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
        val neu = text?.let(Lernstand::lesen)
        if (neu == null) {
            melden("Das ist keine lesbare Sicherung dieser App. Dein Lernstand ist unverändert.")
        } else {
            ersetzen(neu, "Deine Sicherung ist geladen.")
        }
    }

    private fun ersetzen(neu: Lernstand, text: String) {
        val alterStand = stand
        val alteLaeufe = laeufe
        laeufe = emptyMap()
        merken(neu)
        meldung = Meldung(text) {
            laeufe = alteLaeufe
            merken(alterStand)
        }
    }

    // --- Merken und Melden ---

    fun merken(neu: Lernstand) {
        if (neu == stand) return
        stand = neu
        try {
            speicher.sichern(neu)
        } catch (_: IOException) {
            melden("Dein Lernstand konnte nicht gespeichert werden. Ist der Speicher voll?")
        }
    }

    fun mitPunkten(mehr: Int) = merken(stand.mitPunkten(mehr, heute))

    fun melden(text: String) {
        meldung = Meldung(text)
    }

    fun meldungGesehen() {
        meldung = null
    }

    private companion object {
        const val KARTEN_JE_WIEDERHOLUNG = 15
        const val GROESSTE_SICHERUNG = 1_000_000
    }
}

/** Zustand und Ablauf des Tontrainers. */
class Tontrainer(
    private val core: AppCore,
    private val scope: CoroutineScope,
    private val abspieler: Abspieler,
    private val mikrofon: Mikrofon,
) {
    private val toene get() = core.inhalt.toene
    private val analyse = Tonanalyse(toene.map { it.zielkurve })
    private var arbeit: Job? = null

    var ton by mutableIntStateOf(0)
        private set
    private var wortNummer by mutableIntStateOf(0)
    val wort: Tonwort get() = toene[ton].woerter[wortNummer % toene[ton].woerter.size]
    val ziel: DoubleArray get() = analyse.ziele[ton]

    /** Die eigene Kurve: Anteil der Breite und Höhe in Halbtönen. */
    var eigene by mutableStateOf<List<Pair<Double, Double>>>(emptyList())
        private set
    var hoertZu by mutableStateOf(false)
        private set
    var titel by mutableStateOf("")
        private set
    var hinweis by mutableStateOf("")
        private set

    val eingestellt: Boolean get() = core.stand.grundton > 0

    init {
        bereit()
    }

    fun tonWaehlen(neu: Int) {
        if (hoertZu) return
        ton = neu
        wortNummer = 0
        eigene = emptyList()
        bereit()
    }

    fun anderesWort() {
        if (hoertZu) return
        wortNummer++
        eigene = emptyList()
        bereit()
    }

    fun bereit() {
        if (eingestellt) {
            sagen("Bereit", "Tippe auf „Sprechen“ und sag das Wort einmal, ruhig und etwas gedehnt.")
        } else {
            sagen(
                "Zuerst deine Stimme einstellen",
                "Tippe auf den Knopf und sag etwa zwei Sekunden lang ein ruhiges, gleich hohes „aaa“.",
            )
        }
    }

    fun melodieHoeren() {
        if (!hoertZu) abspieler.melodie(ziel, melodieLage)
    }

    fun wortHoeren(langsam: Boolean = false) {
        if (!hoertZu) core.sprechen(wort.audio, langsam)
    }

    fun ohneMikrofon() =
        sagen("Ohne Mikrofon geht das nicht", "Erlaube es in den Android-Einstellungen der App. Das Hörquiz geht auch so.")

    fun einstellen() = zuhoeren {
        sagen("Jetzt „aaa“", "Ruhig und gleich hoch, etwa zwei Sekunden.")
        val grundton = Tonanalyse.grundton(mikrofon.zuhoeren(hoechstdauer = 6000.0, stille = 500.0))
        if (grundton == null) {
            sagen("Zu kurz oder zu leise", "Versuch es noch einmal, etwas näher am Handy.")
        } else {
            core.merken(core.stand.copy(grundton = grundton))
            sagen("Deine Stimme ist eingestellt", "Jetzt tippe auf „Sprechen“ und sag „${wort.vi}“.")
        }
    }

    fun sprechen() = zuhoeren {
        val grundton = core.stand.grundton
        sagen("Jetzt sprechen", "Sag „${wort.vi}“.")
        var beginn = -1.0
        val messung = mikrofon.zuhoeren(hoechstdauer = 5000.0, stille = 300.0) { punkt: Messpunkt ->
            // Kommt vom Messfaden, die Anzeige gehört auf den Hauptfaden.
            if (punkt.hertz > 0) scope.launch {
                if (hoertZu) {
                    if (beginn < 0) beginn = punkt.zeit
                    val stelle = ((punkt.zeit - beginn) / 900).coerceIn(0.0, 1.0)
                    eigene = eigene + (stelle to halbtoene(punkt.hertz, grundton))
                }
            }
        }
        val kurve = Tonanalyse.kurve(messung, grundton)
        if (kurve == null) {
            eigene = emptyList()
            sagen("Ich habe nichts Klares gehört", "Sprich etwas lauter und zieh den Vokal länger.")
        } else {
            hoertZu = false
            eigene = kurve.mapIndexed { i, hoehe -> i / (kurve.size - 1.0) to hoehe }
            urteilen(kurve)
        }
    }

    private fun urteilen(kurve: DoubleArray) {
        val urteil = analyse.beurteilen(kurve, ton)
        val anleitung = toene[ton].anleitung
        if (urteil.sterne > 0) {
            val punkte = urteil.sterne * 10
            core.mitPunkten(punkte)
            core.merken(core.stand.mitTonSternen(toene[ton].ton, urteil.sterne))
            val lob = listOf("Erkannt", "Gut getroffen", "Sehr gut getroffen")[urteil.sterne - 1]
            sagen(
                "$lob · +$punkte Punkte",
                if (urteil.sterne == 3) {
                    "Deine Kurve liegt nah am Ziel. Probier ein anderes Wort oder den nächsten Ton."
                } else {
                    "Der Ton stimmt. Folge der breiten Bahn noch genauer: $anleitung"
                },
            )
        } else {
            val flach = if (urteil.umfang < 2.5 && ton != 0) "Deine Stimme blieb fast gleich hoch, übertreib ruhig. " else ""
            sagen("Das klang eher wie ${toene[urteil.erkannt].ton}", "${flach}Ziel: $anleitung")
        }
    }

    private fun zuhoeren(ablauf: suspend () -> Unit) {
        if (hoertZu) return
        abspieler.anhalten()
        eigene = emptyList()
        hoertZu = true
        arbeit = scope.launch {
            try {
                ablauf()
            } catch (_: MikrofonFehler) {
                sagen("Das Mikrofon antwortet nicht", "Benutzt es gerade eine andere App? Versuch es danach noch einmal.")
            } finally {
                // Nach einem Abbruch hört vielleicht schon der nächste Durchgang zu.
                if (isActive) hoertZu = false
            }
        }
    }

    fun abbrechen() {
        if (arbeit?.isActive != true) return
        arbeit?.cancel()
        hoertZu = false
        eigene = emptyList()
        bereit()
    }

    private fun sagen(titel: String, hinweis: String) {
        this.titel = titel
        this.hinweis = hinweis
    }

    // --- Hörquiz ---

    var frage by mutableStateOf<Int?>(null)
        private set
    var gewaehlt by mutableStateOf<Int?>(null)
        private set
    var gefragt by mutableIntStateOf(0)
        private set
    var gewusst by mutableIntStateOf(0)
        private set
    val frageKurve: DoubleArray? get() = frage?.takeIf { gewaehlt != null }?.let { analyse.ziele[it] }

    /** Spielt eine neue Melodie, oder die aktuelle noch einmal, solange sie offen ist. */
    fun quizHoeren() {
        if (frage == null || gewaehlt != null) {
            frage = toene.indices.filter { it != frage }.random(Random.Default)
            gewaehlt = null
        }
        frage?.let { abspieler.melodie(analyse.ziele[it], melodieLage) }
    }

    fun quizAntworten(antwort: Int) {
        val richtig = frage ?: return
        if (gewaehlt != null) return
        gewaehlt = antwort
        gefragt++
        if (antwort == richtig) {
            gewusst++
            core.mitPunkten(5)
        }
    }

    private val melodieLage: Double get() = if (eingestellt) core.stand.grundton else 150.0
}
