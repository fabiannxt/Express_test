package app.tonlage.kern

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class UebungenTest {
    private val inhalt = testInhalt()

    private fun alleUebungen() = (0 until 50).flatMap { saat ->
        val plan = Uebungsplan(inhalt, Random(saat))
        inhalt.tage.flatMap { plan.lektion(it) } + plan.wiederholung(inhalt.karten)
    }

    @Test
    fun `Lektion stellt jede Karte vor, bevor sie abgefragt wird`() {
        inhalt.tage.forEach { tag ->
            val gesehen = mutableSetOf<Karte>()
            Uebungsplan(inhalt, Random(1)).lektion(tag).forEach { uebung ->
                if (uebung is Uebung.Kennenlernen) gesehen += uebung.karte
                uebung.bewerteteKarte?.let { assertTrue(it.vi, it in gesehen) }
            }
            assertEquals(tag.karten.toSet(), gesehen)
        }
    }

    @Test
    fun `Antworten enthalten die richtige genau einmal und nichts gleich Klingendes`() {
        alleUebungen().forEach { uebung ->
            val (karte, antworten) = when (uebung) {
                is Uebung.Bedeutung -> uebung.karte to uebung.antworten
                is Uebung.Hoeren -> uebung.karte to uebung.antworten
                else -> return@forEach
            }
            assertEquals(4, antworten.size)
            assertEquals(1, antworten.count { it == karte })
            assertEquals(4, antworten.distinctBy { klang(it.vi) }.size)
            assertEquals(1, antworten.count { it.de == karte.de })
        }
    }

    @Test
    fun `der erste Tag fragt nur nach Woertern vom ersten Tag`() {
        val tag = inhalt.tage.first()
        Uebungsplan(inhalt, Random(1)).lektion(tag).filterIsInstance<Uebung.Bedeutung>().forEach {
            assertTrue(tag.karten.containsAll(it.antworten))
        }
    }

    @Test
    fun `Satzpuzzle ist gemischt und loesbar`() {
        alleUebungen().filterIsInstance<Uebung.Satzpuzzle>().forEach {
            assertNotEquals(it.karte.woerter, it.steine)
            assertEquals(it.karte.woerter.sorted(), it.steine.sorted())
        }
    }

    @Test
    fun `nur der letzte Tag endet mit einem Gespraech`() {
        val plan = Uebungsplan(inhalt, Random(1))
        assertTrue(plan.lektion(inhalt.tage.last()).last() is Uebung.Gespraech)
        assertFalse(plan.lektion(inhalt.tage.first()).any { it is Uebung.Gespraech })
    }

    @Test
    fun `Falsches kommt noch einmal und bringt weniger Punkte`() {
        val uebungen = Uebungsplan(inhalt, Random(1)).wiederholung(inhalt.karten.take(2))
        var sitzung = Sitzung(uebungen).weiter(false)
        assertEquals(uebungen.reversed(), sitzung.offen)
        sitzung = sitzung.weiter(true)
        assertEquals(10, sitzung.punkte)
        assertFalse(sitzung.ersterVersuch)
        sitzung = sitzung.weiter(true)
        assertTrue(sitzung.fertig)
        assertEquals(15, sitzung.punkte)
        assertEquals(1f, sitzung.fortschritt)
    }
}
