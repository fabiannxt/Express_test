package app.tonlage.kern

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Eine Messung: Zeit in Millisekunden und Tonhöhe in Hertz. 0 Hertz heißt „keine Stimme“. */
data class Messpunkt(val zeit: Double, val hertz: Double)

data class Urteil(
    val erkannt: Int,
    /** 0 heißt: anderer Ton erkannt. Sonst 1 bis 3. */
    val sterne: Int,
    /** Abstand zwischen höchster und tiefster Stelle in Halbtönen. */
    val umfang: Double,
)

fun halbtoene(hertz: Double, grundton: Double): Double = 12 * ln(hertz / grundton) / ln(2.0)

fun hertz(halbtoene: Double, grundton: Double): Double = grundton * 2.0.pow(halbtoene / 12)

/** Vergleicht eine gesprochene Tonkurve mit den Zielkurven. Alles in Halbtönen relativ zur eigenen Grundtonhöhe. */
class Tonanalyse(zielkurven: List<List<Double>>) {
    val ziele: List<DoubleArray> = zielkurven.map { stuetzen ->
        require(stuetzen.size == 3) { "Eine Zielkurve braucht genau drei Stützpunkte" }
        DoubleArray(PUNKTE) { bogen(stuetzen, it / (PUNKTE - 1.0)) }
    }

    fun beurteilen(kurve: DoubleArray, ziel: Int): Urteil {
        val abstaende = ziele.map { abstand(kurve, it) }
        val erkannt = abstaende.indices.minBy { abstaende[it] }
        val treffer = (108 - abstaende[ziel] * 17).coerceIn(0.0, 100.0).roundToInt()
        val sterne = when {
            erkannt != ziel -> 0
            treffer >= 78 -> 3
            treffer >= 58 -> 2
            else -> 1
        }
        return Urteil(erkannt, sterne, kurve.max() - kurve.min())
    }

    private fun abstand(kurve: DoubleArray, ziel: DoubleArray): Double {
        val fehler = DoubleArray(PUNKTE) { kurve[it] - ziel[it] }
        val mitte = fehler.average()
        val form = DoubleArray(PUNKTE) { fehler[it] - mitte }
        return 0.4 * effektiv(fehler) + 0.78 * effektiv(form)
    }

    companion object {
        const val PUNKTE = 24

        /** Glatter Bogen durch Anfang, Mitte und Ende. */
        private fun bogen(s: List<Double>, u: Double): Double =
            s[0] * 2 * (u - .5) * (u - 1) - s[1] * 4 * u * (u - 1) + s[2] * 2 * u * (u - .5)

        /** Glättet die Messung und legt sie auf feste Stützpunkte. Null, wenn zu wenig Stimme dabei war. */
        fun kurve(messung: List<Messpunkt>, grundton: Double): DoubleArray? {
            val stimme = messung.filter { it.hertz > 0 }
            if (stimme.size < 8 || grundton <= 0) return null
            val werte = stimme.map { halbtoene(it.hertz, grundton) }
            val glatt = werte.indices.map { i ->
                val fenster = werte.subList(max(0, i - 2), min(werte.size, i + 3)).sorted()
                fenster[fenster.size / 2]
            }
            val beginn = stimme.first().zeit
            val dauer = stimme.last().zeit - beginn
            // Anfang und Ende wackeln bei jeder Stimme, darum zählen sie nicht mit.
            val von = beginn + dauer * .12
            val bis = beginn + dauer * .96
            var j = 0
            return DoubleArray(PUNKTE) { i ->
                val t = von + (bis - von) * i / (PUNKTE - 1)
                while (j < stimme.size - 2 && stimme[j + 1].zeit < t) j++
                val spanne = (stimme[j + 1].zeit - stimme[j].zeit).takeIf { it > 0 } ?: 1.0
                val anteil = ((t - stimme[j].zeit) / spanne).coerceIn(0.0, 1.0)
                glatt[j] + (glatt[j + 1] - glatt[j]) * anteil
            }
        }

        /** Mittlere Tonhöhe eines ruhigen „aaa“. Null, wenn es zu kurz oder zu leise war. */
        fun grundton(messung: List<Messpunkt>): Double? {
            val werte = messung.map { it.hertz }.filter { it > 0 }.sorted()
            return if (werte.size < 25) null else werte[werte.size / 2]
        }

        /** Tonhöhe eines Fensters in Hertz, 0 ohne erkennbare Stimme. */
        fun tonhoehe(fenster: FloatArray, abtastrate: Int): Double {
            val lang = yin(fenster, 0, fenster.size, abtastrate, 50)
            if (lang > 0) return lang
            // Schnelle Tonwechsel verwischen im langen Fenster. Ein kürzeres findet sie oft noch.
            return yin(fenster, fenster.size / 2, fenster.size - fenster.size / 2, abtastrate, 95)
        }

        /** Das bekannte YIN-Verfahren zur Bestimmung der Grundfrequenz. */
        private fun yin(b: FloatArray, start: Int, laenge: Int, rate: Int, tiefste: Int): Double {
            var energie = 0.0
            for (i in start until start + laenge) energie += b[i] * b[i]
            if (sqrt(energie / laenge) < LEISESTE) return 0.0
            val kleinster = floor(rate / 420.0).toInt()
            val groesster = min(ceil(rate / tiefste.toDouble()).toInt(), laenge / 2)
            val breite = laenge - groesster
            val d = DoubleArray(groesster + 1)
            var summe = 0.0
            for (t in 1..groesster) {
                var s = 0.0
                var i = 0
                while (i < breite) {
                    val x = b[start + i] - b[start + i + t]
                    s += x * x
                    i += 2
                }
                summe += s
                d[t] = if (summe > 0) s * t / summe else 1.0
            }
            var t = kleinster
            while (t < groesster) {
                if (d[t] < .3) {
                    while (t < groesster && d[t + 1] < d[t]) t++
                    val vorher = d[t - 1]
                    val nachher = d.getOrElse(t + 1) { d[t] }
                    val kruemmung = vorher + nachher - 2 * d[t]
                    val feinheit = if (abs(kruemmung) > 1e-12) (vorher - nachher) / (2 * kruemmung) else 0.0
                    return rate / (t + feinheit)
                }
                t++
            }
            return 0.0
        }

        private const val LEISESTE = .006

        private fun effektiv(a: DoubleArray): Double = sqrt(a.sumOf { it * it } / a.size)
    }
}

/**
 * Entscheidet beim Zuhören, wann ein Wort beginnt und wann es zu Ende ist.
 * Bekommt nur Tonhöhen, keine Aufnahme.
 */
class Zuhoerer(private val hoechstdauer: Double, private val stille: Double) {
    private val punkte = mutableListOf<Messpunkt>()
    private var beginn = -1.0
    private var zuletzt = 0.0

    var fertig = false
        private set

    /** Die ersten Augenblicke zählen nicht, dort knackt manches Mikrofon. */
    fun melden(zeit: Double, hertz: Double) {
        if (fertig) return
        val gehoert = if (zeit > 120) hertz else 0.0
        punkte += Messpunkt(zeit, gehoert)
        if (gehoert > 0) {
            if (beginn < 0) beginn = zeit
            zuletzt = zeit
        }
        val verstummt = beginn >= 0 && zeit - zuletzt > stille
        if (zeit > hoechstdauer || verstummt && punkte.count { it.hertz > 0 } > 7) {
            fertig = true
        } else if (verstummt) {
            // Nur ein kurzes Geräusch, weiter warten.
            beginn = -1.0
            punkte.clear()
        }
    }

    val ergebnis: List<Messpunkt>
        get() = if (beginn < 0) emptyList() else punkte.filter { it.zeit in beginn..zuletzt }
}
