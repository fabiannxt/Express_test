package app.tonlage.kern

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer

val inhaltJson = Json { ignoreUnknownKeys = true }

@Serializable
data class Inhalt(
    val tage: List<Lerntag>,
    val toene: List<Ton>,
    val stimmen: List<Stimme>,
) {
    val karten: List<Karte> get() = tage.flatMap { it.karten }

    fun stimme(id: String): Stimme = stimmen.firstOrNull { it.id == id } ?: stimmen.first()

    /** Alle Kennungen, zu denen jede Stimme eine Audiodatei braucht. */
    val audioKennungen: Set<String>
        get() = buildSet {
            tage.forEach { tag ->
                tag.karten.forEach { add(it.audio) }
                tag.dialog.forEach { add(it.audio) }
            }
            toene.forEach { ton -> ton.woerter.forEach { add(it.audio) } }
        }

    companion object {
        fun lesen(text: String): Inhalt = inhaltJson.decodeFromString(text)
    }
}

@Serializable
data class Stimme(val id: String, val name: String, val beschreibung: String)

@Serializable
data class Lerntag(
    val tag: Int,
    val titel: String,
    val ziel: String,
    val erklaerungen: List<String> = emptyList(),
    val karten: List<Karte>,
    val dialog: List<Dialogzeile> = emptyList(),
)

@Serializable
data class Karte(
    val id: String,
    val vi: String,
    val de: String,
    val hinweis: String = "",
    val audio: String,
) {
    /** Einzelne Wörter ohne Satzzeichen, für das Satzpuzzle. */
    val woerter: List<String>
        get() = vi.split(" ").map { it.trim('.', ',', '?', '!', '…') }.filter { it.isNotEmpty() }
}

@Serializable
data class Dialogzeile(val rolle: String, val vi: String, val de: String, val audio: String) {
    val eigene: Boolean get() = rolle == "du"
}

@Serializable
data class Ton(
    val ton: String,
    @SerialName("zielkurve_halbtoene") val zielkurve: List<Double>,
    val anleitung: String,
    val woerter: List<Tonwort>,
)

@Serializable
data class Tonwort(val vi: String, val de: String, val audio: String)

/**
 * Wie ein Wort im Süden klingt, so weit die Schreibweise das hergibt: hỏi und ngã sind gleich.
 * Zwei Wörter mit gleichem Klang dürfen beim Hören nie als richtige und falsche Antwort nebeneinanderstehen.
 */
fun klang(vi: String): String {
    val zerlegt = Normalizer.normalize(vi.lowercase(), Normalizer.Form.NFD).replace('\u0303', '\u0309')
    return zerlegt.filter { it.isLetter() || it.isWhitespace() || Character.getType(it) == Character.NON_SPACING_MARK.toInt() }
        .trim()
}
