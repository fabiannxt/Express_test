package app.tonlage

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import app.tonlage.kern.Melodie
import app.tonlage.kern.Messpunkt
import app.tonlage.kern.Tonanalyse
import app.tonlage.kern.Zuhoerer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

private val sprachausgabe: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

/** Spielt die eingebauten Sätze und die Melodien des Tontrainers. Es läuft immer nur ein Klang. */
class Abspieler(private val context: Context) {
    private var spieler: MediaPlayer? = null
    private var melodie: AudioTrack? = null

    /** Falsch, wenn die Datei fehlt oder das Gerät sie nicht abspielen kann. */
    fun satz(stimme: String, kennung: String, langsam: Boolean = false): Boolean {
        anhalten()
        val neu = MediaPlayer()
        return try {
            context.assets.openFd("audio/$stimme/$kennung.m4a").use {
                neu.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            neu.setAudioAttributes(sprachausgabe)
            neu.prepare()
            if (langsam) neu.playbackParams = neu.playbackParams.setSpeed(LANGSAM)
            neu.start()
            spieler = neu
            true
        } catch (_: IOException) {
            neu.release()
            false
        } catch (_: IllegalStateException) {
            neu.release()
            false
        }
    }

    fun melodie(kurve: DoubleArray, grundton: Double) {
        anhalten()
        val proben = Melodie.erzeugen(kurve, grundton)
        val spur = AudioTrack(
            sprachausgabe,
            AudioFormat.Builder()
                .setSampleRate(Melodie.ABTASTRATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            proben.size * 2,
            AudioTrack.MODE_STATIC,
            AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        spur.write(proben, 0, proben.size)
        if (spur.state == AudioTrack.STATE_INITIALIZED) spur.play()
        melodie = spur
    }

    fun anhalten() {
        spieler?.release()
        spieler = null
        melodie?.release()
        melodie = null
    }

    private companion object {
        const val LANGSAM = .7f
    }
}

class MikrofonFehler : Exception()

/**
 * Misst die Tonhöhe am Mikrofon. Die Klangdaten bleiben in einem kurzen Zwischenspeicher
 * von gut 40 Millisekunden und werden laufend überschrieben. Nichts davon wird gespeichert.
 */
class Mikrofon(private val context: Context) {

    /** Hört zu, bis das Wort vorbei ist. Die Berechtigung muss vorher erteilt sein. */
    @SuppressLint("MissingPermission")
    suspend fun zuhoeren(
        hoechstdauer: Double,
        stille: Double,
        laufend: (Messpunkt) -> Unit = {},
    ): List<Messpunkt> = withContext(Dispatchers.Default) {
        val mindestens = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (mindestens <= 0) throw MikrofonFehler()
        val aufnahme = try {
            AudioRecord(
                quelle(), RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(mindestens, RATE), // eine halbe Sekunde Vorrat für langsame Geräte
            )
        } catch (_: IllegalArgumentException) {
            throw MikrofonFehler()
        }
        try {
            if (aufnahme.state != AudioRecord.STATE_INITIALIZED) throw MikrofonFehler()
            aufnahme.startRecording()
            if (aufnahme.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw MikrofonFehler()
            val zuhoerer = Zuhoerer(hoechstdauer, stille)
            val schritt = ShortArray(SCHRITT)
            val fenster = FloatArray(FENSTER)
            var gelesen = 0L
            while (!zuhoerer.fertig) {
                ensureActive()
                var n = 0
                while (n < SCHRITT) {
                    val neu = aufnahme.read(schritt, n, SCHRITT - n)
                    if (neu <= 0) throw MikrofonFehler()
                    n += neu
                }
                gelesen += SCHRITT
                fenster.copyInto(fenster, 0, SCHRITT)
                for (i in 0 until SCHRITT) fenster[FENSTER - SCHRITT + i] = schritt[i] / 32768f
                val punkt = Messpunkt(gelesen * 1000.0 / RATE, Tonanalyse.tonhoehe(fenster, RATE))
                zuhoerer.melden(punkt.zeit, punkt.hertz)
                laufend(punkt)
            }
            zuhoerer.ergebnis
        } catch (_: IllegalStateException) {
            ensureActive()
            throw MikrofonFehler()
        } finally {
            aufnahme.release()
        }
    }

    /** Möglichst unbearbeiteter Klang: Rauschfilter verbiegen die Tonhöhe. */
    private fun quelle(): Int {
        val audio = context.getSystemService(AudioManager::class.java)
        val roh = audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED)
        return if (roh.toBoolean()) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
    }

    private companion object {
        const val RATE = 48_000
        const val FENSTER = 2048
        const val SCHRITT = 576 // 12 Millisekunden
    }
}
