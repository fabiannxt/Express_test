package app.tonlage.kern

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LernstandTest {
    @get:Rule
    val ordner = TemporaryFolder()

    private val heute = 20_000L

    @Test
    fun `neue Karten kommen am naechsten Tag`() {
        val stand = Lernstand().kennengelernt(listOf("a", "b"), heute)
        assertEquals(emptyList<String>(), stand.faellige(heute))
        assertEquals(listOf("a", "b"), stand.faellige(heute + 1))
    }

    @Test
    fun `erneutes Kennenlernen setzt nichts zurueck`() {
        val stand = Lernstand(karten = mapOf("a" to Kartenstand(4, heute + 9)))
        assertEquals(stand, stand.kennengelernt(listOf("a"), heute))
    }

    @Test
    fun `richtige Antworten vergroessern den Abstand`() {
        var stand = Lernstand().kennengelernt(listOf("a"), heute)
        var tag = heute + 1
        val abstaende = List(7) {
            stand = stand.beantwortet("a", true, tag)
            (stand.karten.getValue("a").faellig - tag).also { tag += it }
        }
        assertEquals(listOf(3L, 7L, 14L, 30L, 60L, 60L, 60L), abstaende)
    }

    @Test
    fun `Falsches bleibt heute faellig und kommt zuerst dran`() {
        val stand = Lernstand(karten = mapOf("alt" to Kartenstand(3, heute - 5), "b" to Kartenstand(5, heute + 20)))
            .beantwortet("b", false, heute)
        assertEquals(listOf("b", "alt"), stand.faellige(heute))
        assertEquals(1, stand.karten.getValue("b").falsch)
    }

    @Test
    fun `zu fruehes Ueben verschiebt die Wiederholung nicht`() {
        val stand = Lernstand().kennengelernt(listOf("a"), heute).beantwortet("a", true, heute)
        assertEquals(heute + 1, stand.karten.getValue("a").faellig)
    }

    @Test
    fun `Pausen loeschen keine Lerntage`() {
        val stand = Lernstand().mitPunkten(10, heute).mitPunkten(10, heute).mitPunkten(10, heute + 30)
        assertEquals(2, stand.lerntage.size)
        assertEquals(30, stand.punkte)
    }

    @Test
    fun `Tonsterne werden nie weniger`() {
        assertEquals(3, Lernstand().mitTonSternen("sắc", 3).mitTonSternen("sắc", 1).tonSterne["sắc"])
    }

    @Test
    fun `Sicherung laesst sich wieder einlesen`() {
        val stand = Lernstand(name = "Test", stimme = "thuc-doan", grundton = 123.4)
            .kennengelernt(listOf("a"), heute).mitPunkten(15, heute).mitTonSternen("sắc", 2)
        assertEquals(stand, Lernstand.lesen(Lernstand.schreiben(stand)))
    }

    @Test
    fun `aeltere und neuere Dateien bleiben lesbar`() {
        assertEquals(Lernstand(punkte = 5), Lernstand.lesen("""{"version":1,"punkte":5,"neuesFeld":[1]}"""))
    }

    @Test
    fun `fremde Dateien werden abgelehnt`() {
        for (text in listOf("", "Hallo", "[]", "{}", """{"a":1}""", """{"version":1,"punkte":-3}""",
            """{"version":1,"karten":{"a":{"fach":99,"faellig":1}}}""")) {
            assertNull(text, Lernstand.lesen(text))
        }
    }

    @Test
    fun `Speicher sichert und legt Kaputtes beiseite`() {
        val speicher = Speicher(ordner.root)
        assertEquals(Lernstand(), speicher.laden())
        speicher.sichern(Lernstand(punkte = 7))
        speicher.sichern(Lernstand(punkte = 8))
        assertEquals(8, Speicher(ordner.root).laden().punkte)
        repeat(2) { i ->
            File(ordner.root, "lernstand.json").writeText("kaputt $i")
            assertEquals(Lernstand(), speicher.laden())
        }
        assertEquals("kaputt 0", File(ordner.root, "lernstand-defekt-1.json").readText())
        assertEquals("kaputt 1", File(ordner.root, "lernstand-defekt-2.json").readText())
        assertTrue(!File(ordner.root, "lernstand.json").exists())
    }
}
