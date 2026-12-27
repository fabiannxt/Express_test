"""Erzeugt die Audiodateien einer Stimme mit VieNeu-TTS v3 Turbo (Apache-Lizenz 2.0).

Kurze Wörter misslingen dem Modell oft. Darum entstehen mehrere Fassungen, und bei Einzelwörtern
gewinnt die, deren Tonverlauf der Zielkurve am nächsten kommt. Bei Sätzen gewinnt die Fassung,
die eine Spracherkennung am genauesten zurückschreibt.

Aufruf:  pip install vieneu faster-whisper soundfile numpy   (dazu ffmpeg)
         python erzeugen.py "Mỹ Duyên" my-duyen
Danach die Kennung der Stimme in app/src/main/assets/inhalt.json unter "stimmen" eintragen.
"""
import csv
import difflib
import json
import subprocess
import sys
import tempfile
import unicodedata
from pathlib import Path

import numpy as np
import soundfile as sf

HIER = Path(__file__).parent
ASSETS = HIER.parent.parent / "app/src/main/assets"
RATE = 48_000
FASSUNGEN_WORT, FASSUNGEN_SATZ = 32, 8


def yin(b, tiefste):
    if np.sqrt((b * b).mean()) < 0.006:
        return 0.0
    kleinster, groesster = RATE // 420, min(int(np.ceil(RATE / tiefste)), len(b) // 2)
    breite = len(b) - groesster
    schritte = np.arange(1, groesster + 1)
    versetzt = b[np.arange(0, breite, 2)[None] + schritte[:, None]]
    s = ((b[:breite:2][None] - versetzt) ** 2).sum(1)
    d = np.r_[0, s * schritte / np.maximum(np.cumsum(s), 1e-12)]
    for t in range(kleinster, groesster):
        if d[t] < 0.3:
            while t < groesster and d[t + 1] < d[t]:
                t += 1
            return RATE / t
    return 0.0


def tonhoehen(ton):
    """Gleiches Verfahren wie `Tonanalyse` in der App."""
    ton = ton * 0.5 / max(1e-6, np.abs(ton).max())
    fenster = [ton[i:i + 2048] for i in range(0, len(ton) - 2048, 576)]
    return np.array([yin(f, 50) or yin(f[1024:], 95) for f in fenster])


def kurve(hoehen, grundton):
    zeit = np.nonzero(hoehen)[0]
    if len(zeit) < 8:
        return None
    y = 12 * np.log2(hoehen[zeit] / grundton)
    y = np.array([np.median(y[max(0, i - 2):i + 3]) for i in range(len(y))])
    dauer = zeit[-1] - zeit[0]
    return np.interp(np.linspace(zeit[0] + dauer * 0.12, zeit[0] + dauer * 0.96, 24), zeit, y)


def abstand(y, ziel):
    u = np.linspace(0, 1, 24)
    a, b, c = ziel
    fehler = y - (a * 2 * (u - 0.5) * (u - 1) - b * 4 * u * (u - 1) + c * 2 * u * (u - 0.5))
    return 0.4 * np.sqrt((fehler ** 2).mean()) + 0.78 * fehler.std()


def tonnummer(wort):
    """Reihenfolge wie in inhalt.json: ngang, sắc, huyền, hỏi/ngã, nặng."""
    zeichen = {"\u0301": 1, "\u0300": 2, "\u0309": 3, "\u0303": 3, "\u0323": 4}
    return next((zeichen[z] for z in unicodedata.normalize("NFD", wort) if z in zeichen), 0)


def bestes_wort(fassungen, ton, grundton, ziele):
    def note(fassung):
        y = kurve(tonhoehen(fassung), grundton)
        if y is None:
            return (True, 99.0)
        abstaende = [abstand(y, z) for z in ziele]
        return (int(np.argmin(abstaende)) != ton, abstaende[ton])

    return min(fassungen, key=note)


def bester_satz(fassungen, text, erkennung):
    # Schreibweisen, die gleich klingen oder die das Modell am Satzanfang verwechselt
    gleich = {"dùm": "giùm", "còn": "con", "1": "một"}

    def woerter(t):
        t = unicodedata.normalize("NFC", t.lower())
        return [gleich.get(w, w) for w in "".join(z if z.isalnum() else " " for z in t).split()]

    def note(fassung):
        leise = np.convolve(fassung, np.ones(3) / 3, "same")[::3].astype("float32")
        gehoert = " ".join(s.text for s in erkennung.transcribe(leise, language="vi")[0])
        return difflib.SequenceMatcher(None, woerter(text), woerter(gehoert)).ratio()

    return max(fassungen, key=note)


def sichern(ton, ziel):
    """Stille am Rand weg, Lautheit angleichen, als AAC speichern."""
    def pegel(t):
        return np.array([np.sqrt((t[i:i + 480] ** 2).mean()) for i in range(0, len(t) - 480, 480)])

    p = pegel(ton)
    laut = np.nonzero(p > 0.02 * p.max())[0]
    ton = ton[max(0, laut[0] * 480 - 2400):(laut[-1] + 1) * 480 + 4800]
    p = pegel(ton)
    ton = ton * min(0.1 / np.sqrt((p[p > 0.1 * p.max()] ** 2).mean()), 0.89 / np.abs(ton).max())
    rand = min(480, len(ton) // 4)
    ton[:rand] *= np.linspace(0, 1, rand)
    ton[-rand:] *= np.linspace(1, 0, rand)
    with tempfile.NamedTemporaryFile(suffix=".wav") as wav:
        sf.write(wav.name, np.pad(ton, 2400), RATE)
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav.name, "-map_metadata", "-1",
                        "-c:a", "aac", "-b:a", "64k", "-movflags", "+faststart", str(ziel)], check=True)


def main():
    from faster_whisper import WhisperModel
    from vieneu import Vieneu

    stimme, kennung = sys.argv[1:3]
    ziel = ASSETS / "audio" / kennung
    ziel.mkdir(parents=True, exist_ok=True)
    ziele = [t["zielkurve_halbtoene"] for t in json.loads((ASSETS / "inhalt.json").read_text("utf-8"))["toene"]]
    zeilen = list(csv.DictReader((HIER / "audio-liste.csv").open(encoding="utf-8")))
    tts, erkennung = Vieneu(backend="onnx"), WhisperModel("small", compute_type="int8")

    def fassungen(text):
        anzahl = FASSUNGEN_SATZ if " " in text else FASSUNGEN_WORT
        return [np.asarray(tts.infer(text, voice=stimme), dtype=float) for _ in range(anzahl)]

    alle = {z["datei"]: fassungen(z["text"]) for z in zeilen}
    eben = [h for z in zeilen if " " not in z["text"] and tonnummer(z["text"]) == 0
            for f in alle[z["datei"]] for h in tonhoehen(f) if h > 0]
    grundton = float(np.median(eben))
    for z in zeilen:
        text, auswahl = z["text"], alle[z["datei"]]
        beste = (bester_satz(auswahl, text, erkennung) if " " in text
                 else bestes_wort(auswahl, tonnummer(text), grundton, ziele))
        sichern(beste, ziel / f"{z['datei']}.m4a")
        print(z["datei"], text)


if __name__ == "__main__":
    main()
