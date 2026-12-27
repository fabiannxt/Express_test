package app.tonlage.kern

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Wie gut eine Karte sitzt. Tage sind fortlaufende Kalendertage (`LocalDate.toEpochDay`). */
@Serializable
data class Kartenstand(val fach: Int = 0, val faellig: Long, val richtig: Int = 0, val falsch: Int = 0)

/**
 * Alles, was die App sich merkt. Neue Felder brauchen immer einen Standardwert,
 * damit alte Sicherungen lesbar bleiben.
 */
@Serializable
data class Lernstand(
    val version: Int = 1,
    val punkte: Int = 0,
    val erledigteTage: Set<Int> = emptySet(),
    val karten: Map<String, Kartenstand> = emptyMap(),
    val lerntage: Set<Long> = emptySet(),
    val tonSterne: Map<String, Int> = emptyMap(),
    val grundton: Double = 0.0,
    val stimme: String = "my-duyen",
    val name: String = "",
) {
    fun faellige(heute: Long): List<String> =
        karten.filterValues { it.faellig <= heute }.entries
            .sortedWith(compareBy({ it.value.fach }, { it.value.faellig }))
            .map { it.key }

    /** Eine neu gelernte Karte kommt morgen wieder. Bekannte Karten behalten ihren Stand. */
    fun kennengelernt(karten: List<String>, heute: Long): Lernstand =
        copy(karten = karten.associateWith { Kartenstand(fach = 1, faellig = heute + 1) } + this.karten)

    /**
     * Zählt den ersten Versuch bei einer Karte. Richtig: Der Abstand wächst, aber nur wenn sie dran war.
     * Falsch: Sie beginnt von vorn und bleibt heute fällig.
     */
    fun beantwortet(karte: String, richtig: Boolean, heute: Long): Lernstand {
        val alt = karten[karte] ?: Kartenstand(faellig = heute)
        val neu = when {
            !richtig -> alt.copy(fach = 0, faellig = heute, falsch = alt.falsch + 1)
            alt.faellig > heute -> alt.copy(richtig = alt.richtig + 1)
            else -> {
                val fach = min(alt.fach + 1, ABSTAENDE.lastIndex)
                alt.copy(fach = fach, faellig = heute + ABSTAENDE[fach], richtig = alt.richtig + 1)
            }
        }
        return copy(karten = karten + (karte to neu), lerntage = lerntage + heute)
    }

    fun mitPunkten(mehr: Int, heute: Long): Lernstand = copy(punkte = punkte + mehr, lerntage = lerntage + heute)

    fun mitTonSternen(ton: String, sterne: Int): Lernstand =
        copy(tonSterne = tonSterne + (ton to maxOf(sterne, tonSterne[ton] ?: 0)))

    companion object {
        /** Abstand bis zur nächsten Wiederholung in Tagen, je Fach. */
        val ABSTAENDE = listOf(0L, 1L, 3L, 7L, 14L, 30L, 60L)

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun schreiben(stand: Lernstand): String = json.encodeToString(serializer(), stand)

        /** Liest einen Stand oder eine Sicherung. Null, wenn die Datei keine ist. */
        fun lesen(text: String): Lernstand? = try {
            json.decodeFromString(serializer(), text).takeIf { "version" in text && it.gueltig }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        private fun min(a: Int, b: Int) = if (a < b) a else b
    }

    private val gueltig: Boolean
        get() = punkte >= 0 && grundton.isFinite() && grundton >= 0 &&
            karten.values.all { it.fach in ABSTAENDE.indices }
}

/** Legt den Lernstand auf dem Gerät ab. */
class Speicher(private val ordner: File) {
    private val datei = File(ordner, "lernstand.json")

    /** Eine unlesbare Datei wird beiseitegelegt, nie überschrieben. */
    fun laden(): Lernstand {
        if (!datei.exists()) return Lernstand()
        Lernstand.lesen(datei.readText())?.let { return it }
        var nummer = 1
        while (File(ordner, "lernstand-defekt-$nummer.json").exists()) nummer++
        datei.renameTo(File(ordner, "lernstand-defekt-$nummer.json"))
        return Lernstand()
    }

    /** Erst vollständig daneben schreiben, dann tauschen. So bleibt bei einem Absturz der alte Stand heil. */
    @Throws(IOException::class)
    fun sichern(stand: Lernstand) {
        val neu = File(ordner, "lernstand.neu")
        neu.writeText(Lernstand.schreiben(stand))
        Files.move(neu.toPath(), datei.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
    }
}
