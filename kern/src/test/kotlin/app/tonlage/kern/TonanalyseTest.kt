package app.tonlage.kern

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class TonanalyseTest {
    private val inhalt = testInhalt()
    private val analyse = Tonanalyse(inhalt.toene.map { it.zielkurve })
    private val rate = 48_000

    /** Künstliche Stimme mit Obertönen, die einer Tonkurve folgt. */
    private fun stimme(grundton: Double, dauer: Double, kurve: (Double) -> Double): FloatArray {
        val zufall = Random(1)
        var phase = 0.0
        val proben = (rate * dauer).toInt()
        return FloatArray(proben) { i ->
            phase += 2 * PI * hertz(kurve(i / proben.toDouble()), grundton) / rate
            val ton = (1..6).sumOf { sin(phase * it) / it }
            (ton * .15 + (zufall.nextDouble() - .5) * .01).toFloat()
        }
    }

    private fun messen(ton: FloatArray): List<Messpunkt> =
        (0..ton.size - 2048 step 576).map { i ->
            Messpunkt(i * 1000.0 / rate, Tonanalyse.tonhoehe(ton.copyOfRange(i, i + 2048), rate))
        }

    @Test
    fun `erkennt die Tonhoehe von tiefen und hohen Stimmen`() {
        for (hz in listOf(80.0, 110.0, 160.0, 220.0, 330.0)) {
            val gemessen = Tonanalyse.tonhoehe(stimme(hz, .06) { 0.0 }.copyOf(2048), rate)
            assertEquals(hz, gemessen, hz * .01)
        }
    }

    @Test
    fun `Stille und Rauschen sind keine Stimme`() {
        assertEquals(0.0, Tonanalyse.tonhoehe(FloatArray(2048), rate), 0.0)
        val zufall = Random(3)
        val rauschen = FloatArray(2048) { (zufall.nextFloat() - .5f) * .3f }
        assertEquals(0.0, Tonanalyse.tonhoehe(rauschen, rate), 0.0)
    }

    @Test
    fun `erkennt alle Toene bei verschiedenen Stimmen`() {
        for (grundton in listOf(95.0, 130.0, 210.0)) {
            inhalt.toene.indices.forEach { ziel ->
                val ton = stimme(grundton, .5) { u -> analyse.ziele[ziel][(u * 23).toInt()] }
                val kurve = Tonanalyse.kurve(messen(ton), grundton)
                assertNotNull(kurve)
                val urteil = analyse.beurteilen(kurve!!, ziel)
                assertEquals("${inhalt.toene[ziel].ton} bei $grundton Hz", ziel, urteil.erkannt)
                assertTrue(urteil.sterne >= 2)
            }
        }
    }

    @Test
    fun `falscher Ton gibt keine Sterne`() {
        val urteil = analyse.beurteilen(analyse.ziele[1], 2)
        assertEquals(1, urteil.erkannt)
        assertEquals(0, urteil.sterne)
    }

    @Test
    fun `zu wenig Stimme ergibt keine Kurve`() {
        assertNull(Tonanalyse.kurve(List(7) { Messpunkt(it * 12.0, 120.0) }, 120.0))
        assertNull(Tonanalyse.grundton(List(24) { Messpunkt(it * 12.0, 120.0) }))
    }

    @Test
    fun `Zuhoerer wartet auf das Wort und hoert danach auf`() {
        val zuhoerer = Zuhoerer(hoechstdauer = 5000.0, stille = 300.0)
        var t = 0.0
        fun phase(dauer: Int, hz: Double) = repeat(dauer / 12) { zuhoerer.melden(t, hz); t += 12 }
        phase(108, 200.0) // Knacken beim Einschalten
        phase(400, 0.0)
        phase(36, 300.0) // kurzes Geräusch
        phase(400, 0.0)
        assertTrue(!zuhoerer.fertig)
        val beginn = t
        phase(480, 130.0)
        assertTrue(!zuhoerer.fertig)
        phase(400, 0.0)
        assertTrue(zuhoerer.fertig)
        assertEquals(beginn, zuhoerer.ergebnis.first().zeit, .01)
        assertTrue(zuhoerer.ergebnis.all { it.hertz == 130.0 })
    }

    @Test
    fun `Zuhoerer gibt nach der Hoechstdauer auf`() {
        val zuhoerer = Zuhoerer(hoechstdauer = 1000.0, stille = 300.0)
        repeat(100) { zuhoerer.melden(it * 12.0, 0.0) }
        assertTrue(zuhoerer.fertig)
        assertTrue(zuhoerer.ergebnis.isEmpty())
    }
}
