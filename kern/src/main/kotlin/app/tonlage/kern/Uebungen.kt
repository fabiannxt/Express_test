package app.tonlage.kern

import kotlin.random.Random

sealed interface Uebung {
    /** Neue Karte ansehen und anhören, ohne Bewertung. */
    data class Kennenlernen(val karte: Karte) : Uebung

    /** Vietnamesisch lesen und hören, Bedeutung wählen. */
    data class Bedeutung(val karte: Karte, val antworten: List<Karte>) : Uebung

    /** Nur hören, das Gehörte wählen. */
    data class Hoeren(val karte: Karte, val antworten: List<Karte>) : Uebung

    /** Satz aus Wörtern legen. */
    data class Satzpuzzle(val karte: Karte, val steine: List<String>) : Uebung

    /** Vietnamesisch und Deutsch zusammenbringen. */
    data class Paare(val karten: List<Karte>, val deutsch: List<Karte>) : Uebung

    /** Gespräch mit verteilten Rollen, ohne Bewertung. */
    data class Gespraech(val zeilen: List<Dialogzeile>) : Uebung
}

/** Die Karte, deren Wiederholung eine Übung beeinflusst. */
val Uebung.bewerteteKarte: Karte?
    get() = when (this) {
        is Uebung.Bedeutung -> karte
        is Uebung.Hoeren -> karte
        is Uebung.Satzpuzzle -> karte
        else -> null
    }

class Uebungsplan(private val inhalt: Inhalt, private val zufall: Random = Random.Default) {

    /** Erst alles kennenlernen, dann spielen. Tage mit Gespräch enden damit. */
    fun lektion(tag: Lerntag): List<Uebung> = buildList {
        val vorrat = inhalt.tage.filter { it.tag <= tag.tag }.flatMap { it.karten }
        // In kleinen Portionen, damit das Neue gleich benutzt wird.
        tag.karten.chunked(3).forEach { portion ->
            portion.forEach { add(Uebung.Kennenlernen(it)) }
            portion.shuffled(zufall).forEach { add(bedeutung(it, vorrat)) }
        }
        if (tag.karten.size >= 3) add(paare(tag.karten))
        tag.karten.shuffled(zufall).forEach { add(satzOderHoeren(it, vorrat)) }
        if (tag.dialog.isNotEmpty()) add(Uebung.Gespraech(tag.dialog))
    }

    fun wiederholung(karten: List<Karte>): List<Uebung> = karten.map { karte ->
        if (zufall.nextBoolean()) bedeutung(karte, inhalt.karten) else satzOderHoeren(karte, inhalt.karten)
    }

    private fun satzOderHoeren(karte: Karte, vorrat: List<Karte>): Uebung =
        if (karte.woerter.size >= 3) {
            Uebung.Satzpuzzle(karte, gemischt(karte.woerter))
        } else {
            Uebung.Hoeren(karte, antworten(karte, vorrat))
        }

    private fun bedeutung(karte: Karte, vorrat: List<Karte>) = Uebung.Bedeutung(karte, antworten(karte, vorrat))

    private fun paare(karten: List<Karte>): Uebung.Paare {
        val auswahl = karten.distinctBy { it.de }.shuffled(zufall).take(5)
        return Uebung.Paare(auswahl, auswahl.shuffled(zufall))
    }

    /** Falsche Antworten ähneln der richtigen in der Länge, sind möglichst schon bekannt und klingen nie gleich. */
    private fun antworten(richtig: Karte, vorrat: List<Karte>): List<Karte> {
        val kandidaten = (vorrat + inhalt.karten).distinctBy { it.id }
            .filter { klang(it.vi) != klang(richtig.vi) && it.de != richtig.de }
            .shuffled(zufall)
            .sortedWith(compareBy({ (it.woerter.size > 1) != (richtig.woerter.size > 1) }, { it !in vorrat }))
        return (kandidaten.distinctBy { klang(it.vi) }.take(3) + richtig).shuffled(zufall)
    }

    private fun gemischt(woerter: List<String>): List<String> {
        if (woerter.distinct().size < 2) return woerter
        while (true) woerter.shuffled(zufall).let { if (it != woerter) return it }
    }
}

/**
 * Ein Durchgang. Was falsch war, kommt am Ende noch einmal, bis es stimmt.
 * Unveränderlich, damit die Oberfläche immer einen stimmigen Stand zeigt.
 */
data class Sitzung(
    val offen: List<Uebung>,
    val erledigt: Int = 0,
    val falsch: Set<Uebung> = emptySet(),
    val punkte: Int = 0,
) {
    val aktuelle: Uebung? get() = offen.firstOrNull()
    val fertig: Boolean get() = offen.isEmpty()
    val fortschritt: Float get() = if (offen.isEmpty()) 1f else erledigt.toFloat() / (erledigt + offen.size)

    /** Nur der erste Versuch zählt für die Wiederholung. */
    val ersterVersuch: Boolean get() = aktuelle !in falsch

    /** Punkte, die eine richtige Antwort auf die aktuelle Übung bringt. */
    val moeglichePunkte: Int
        get() = when (aktuelle) {
            null, is Uebung.Kennenlernen -> 0
            else -> if (ersterVersuch) 10 else 5
        }

    fun weiter(richtig: Boolean): Sitzung {
        val jetzt = aktuelle ?: return this
        return if (richtig) {
            copy(offen = offen.drop(1), erledigt = erledigt + 1, punkte = punkte + moeglichePunkte)
        } else {
            copy(offen = offen.drop(1) + jetzt, falsch = falsch + jetzt)
        }
    }
}
