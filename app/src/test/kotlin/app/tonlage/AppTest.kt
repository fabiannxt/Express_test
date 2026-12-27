package app.tonlage

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import app.tonlage.kern.Speicher
import app.tonlage.kern.Uebung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaPlayer
import java.io.File

/** Bedient die echte App-Oberfläche ohne Handy. Mit der Systemeigenschaft `bilder` entstehen Bildschirmfotos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "de-w400dp-h800dp-xhdpi")
class AppTest {
    /** Jeder Test beginnt mit leerem Speicher und einem Abspieler, der alle eingebauten Dateien kennt. */
    @get:Rule(order = 0)
    val vorbereitung = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.getApplication().filesDir.listFiles()?.forEach { it.deleteRecursively() }
            ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(1000, 0) }
        }
    }

    @get:Rule(order = 1)
    val regel = createAndroidComposeRule<MainActivity>()

    private val core: AppCore
        get() = ViewModelProvider(regel.activity)[AppCore::class.java]

    private fun tippe(text: String) {
        val knopf = regel.onNodeWithText(text)
        // Knöpfe in Rückfragen und Meldungen liegen nicht im scrollbaren Teil.
        if (regel.onAllNodes(hasText(text) and hasAnyAncestor(hasScrollAction())).fetchSemanticsNodes().isNotEmpty()) {
            knopf.performScrollTo()
        }
        knopf.performClick()
        regel.waitForIdle()
    }

    private fun foto(name: String) {
        val ordner = System.getProperty("bilder")?.takeIf { it.isNotEmpty() } ?: return
        File(ordner).mkdirs()
        val bild = regel.onRoot().captureToImage().asAndroidBitmap()
        File(ordner, "$name.png").outputStream().use { bild.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Löst die aktuelle Übung über die Oberfläche. */
    private fun loesen(uebung: Uebung) {
        when (uebung) {
            is Uebung.Kennenlernen -> Unit
            is Uebung.Bedeutung -> tippe(core.mitName(uebung.karte.de))
            is Uebung.Hoeren -> tippe(core.mitName(uebung.karte.vi))
            is Uebung.Satzpuzzle -> {
                val uebrig = uebung.steine.toMutableList()
                uebung.karte.woerter.forEach { wort ->
                    // Gelegte Steine stehen oben, darum immer den letzten gleichnamigen nehmen.
                    val knoten = regel.onAllNodes(hasText(wort))
                    val n = knoten.fetchSemanticsNodes().size
                    knoten[n - uebrig.count { it == wort }].performScrollTo().performClick()
                    uebrig.remove(wort)
                    regel.waitForIdle()
                }
                tippe("Prüfen")
            }
            is Uebung.Paare -> uebung.karten.forEach {
                tippe(core.mitName(it.vi))
                tippe(core.mitName(it.de))
            }
            is Uebung.Gespraech -> {
                uebung.zeilen.forEachIndexed { i, zeile ->
                    if (zeile.eigene) tippe("Aufdecken und anhören")
                    if (i < uebung.zeilen.lastIndex) tippe("Weiter im Gespräch")
                }
                foto("gespraech")
                tippe("Gespräch beenden")
                return
            }
        }
        foto(uebung::class.simpleName!!.lowercase())
        tippe("Weiter")
    }

    @Test
    fun `alle sieben Lektionen lassen sich durchspielen`() {
        foto("start")
        core.inhalt.tage.forEach { tag ->
            tippe("Tag ${tag.tag}: ${tag.titel}")
            while (true) loesen(core.lauf!!.sitzung.aktuelle ?: break)
            foto("fertig")
            tippe("Zur Übersicht")
        }
        assertEquals((1..7).toSet(), core.stand.erledigteTage)
        assertEquals(core.inhalt.karten.map { it.id }.toSet(), core.stand.karten.keys)
        assertEquals(emptyList<Any>(), core.faellige)
        assertEquals(core.stand, Speicher(regel.activity.filesDir).laden())
        foto("start-fertig")
    }

    @Test
    fun `falsche Antwort kommt noch einmal und landet in der Wiederholung`() {
        tippe("Tag 1: Töne")
        repeat(3) { tippe("Weiter") }
        val uebung = core.lauf!!.sitzung.aktuelle as Uebung.Bedeutung
        tippe(uebung.antworten.first { it != uebung.karte }.de)
        regel.onNodeWithText("Noch nicht. Das kommt gleich noch einmal.").assertExists()
        foto("falsch")
        tippe("Weiter")
        assertEquals(uebung, core.lauf!!.sitzung.offen.last())
        // Verlassen und zurückkommen: Es geht an derselben Stelle weiter.
        val vorher = core.lauf
        regel.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        regel.waitForIdle()
        assertEquals(listOf(uebung.karte), core.faellige)
        tippe("Tag 1: Töne")
        assertEquals(vorher, core.lauf)
        regel.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        regel.waitForIdle()
        tippe("1 Karte wiederholen")
        loesen(core.lauf!!.sitzung.aktuelle!!)
        assertTrue(core.lauf!!.sitzung.fertig)
        assertEquals(emptyList<Any>(), core.faellige)
    }

    @Test
    fun `Stimme und Name lassen sich einstellen`() {
        tippe("Einstellungen")
        core.inhalt.stimmen.reversed().forEach {
            tippe(it.name)
            regel.onNodeWithText(it.name).assertIsSelected()
            assertEquals(it.id, core.stand.stimme)
        }
        regel.onNodeWithText("Name (freiwillig)").performScrollTo().performTextInput("Kim")
        assertEquals("Con tên là Kim.", core.mitName("Con tên là …"))
        foto("einstellungen")
    }

    @Test
    fun `Zuruecksetzen fragt nach und laesst sich rueckgaengig machen`() {
        core.mitPunkten(30)
        val vorher = core.stand
        tippe("Einstellungen")
        tippe("Von vorn beginnen")
        tippe("Abbrechen")
        assertEquals(vorher, core.stand)
        tippe("Von vorn beginnen")
        tippe("Löschen")
        assertEquals(0, core.stand.punkte)
        tippe("Rückgängig")
        assertEquals(vorher, core.stand)
    }

    @Test
    fun `Tontrainer und Hoerquiz`() {
        tippe("Tontrainer")
        regel.onNodeWithText("Stimme einstellen").assertExists()
        core.inhalt.toene.forEachIndexed { i, _ ->
            core.tontrainer.tonWaehlen(i)
            regel.waitForIdle()
            regel.onNodeWithText(core.tontrainer.wort.vi).assertExists()
            foto("ton-$i")
        }
        tippe("Hörquiz")
        tippe("Melodie abspielen")
        val ton = core.inhalt.toene[core.tontrainer.frage!!]
        tippe("${ton.woerter.first().vi} · ${ton.ton}")
        regel.onNodeWithText("Richtig, +5 Punkte.").assertExists()
        assertEquals(5, core.stand.punkte)
        foto("hoerquiz")
    }

    @Test
    @Config(qualifiers = "de-w320dp-h640dp-night-xhdpi", fontScale = 1.5f)
    fun `kleines Handy, dunkel, grosse Schrift`() {
        foto("klein-start")
        tippe("Tontrainer")
        foto("klein-ton")
    }

    @Test
    fun `die App verlangt nur das Mikrofon und kein Internet`() {
        val app = regel.activity
        val rechte = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().filterNot { it.startsWith(app.packageName) }
        assertFalse(Manifest.permission.INTERNET in rechte)
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), rechte - "android.permission.REORDER_TASKS")
    }
}
