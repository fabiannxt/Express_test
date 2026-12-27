package app.tonlage.kern

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

private val assets = File(System.getProperty("assets"))

fun testInhalt(): Inhalt = Inhalt.lesen(File(assets, "inhalt.json").readText())

class InhaltTest {
    private val inhalt = testInhalt()

    @Test
    fun `sieben Tage mit eindeutigen Karten`() {
        assertEquals((1..7).toList(), inhalt.tage.map { it.tag })
        assertEquals(inhalt.karten.size, inhalt.karten.distinctBy { it.id }.size)
        assertEquals(5, inhalt.toene.size)
    }

    @Test
    fun `jede Stimme hat jede Audiodatei`() {
        assertEquals(3, inhalt.stimmen.size)
        val fehlend = inhalt.stimmen.flatMap { stimme ->
            inhalt.audioKennungen.map { "audio/${stimme.id}/$it.m4a" }
        }.filterNot { File(assets, it).length() > 1000 }
        assertEquals(emptyList<String>(), fehlend)
    }

    @Test
    fun `hoi und nga klingen gleich, andere Toene nicht`() {
        assertEquals(klang("mả"), klang("mã"))
        assertNotEquals(klang("má"), klang("mà"))
        assertNotEquals(klang("tôi"), klang("thôi"))
        assertNotEquals(klang("nhớ"), klang("nhó"))
        assertEquals(klang("Dạ."), klang("dạ"))
    }

    @Test
    fun `Satzzeichen gehoeren nicht zu den Woertern`() {
        val karte = Karte("x", "Dạ, con ăn rồi.", "", audio = "a")
        assertEquals(listOf("Dạ", "con", "ăn", "rồi"), karte.woerter)
        assertTrue(inhalt.karten.all { it.woerter.isNotEmpty() })
    }
}
