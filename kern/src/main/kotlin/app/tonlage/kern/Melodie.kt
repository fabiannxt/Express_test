package app.tonlage.kern

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Erzeugt einen summenden Ton, der einer Tonkurve folgt. Klanglich neutral, damit nur die Melodie zählt. */
object Melodie {
    const val ABTASTRATE = 48_000
    private const val DAUER = .8
    private const val RAND = .05

    fun erzeugen(kurve: DoubleArray, grundton: Double): ShortArray {
        val proben = (ABTASTRATE * DAUER).toInt()
        var phase = 0.0
        return ShortArray(proben) { i ->
            val stelle = i.toDouble() / proben * (kurve.size - 1)
            val links = stelle.toInt().coerceAtMost(kurve.size - 2)
            val halbton = kurve[links] + (kurve[links + 1] - kurve[links]) * (stelle - links)
            phase += 2 * PI * hertz(halbton, grundton) / ABTASTRATE
            val klang = (1..8).sumOf { sin(phase * it) / (it * it) }
            val zeit = i.toDouble() / ABTASTRATE
            // Weich ein- und ausblenden, sonst knackt es.
            val lautstaerke = min(1.0, min(zeit, DAUER - zeit) / RAND)
            (klang * lautstaerke * .5 * Short.MAX_VALUE).toInt().toShort()
        }
    }
}
