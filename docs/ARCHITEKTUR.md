# Aufbau

| Ort | Aufgabe |
|---|---|
| `kern/…/Inhalt.kt` | Lektionen, Karten und Töne aus `inhalt.json` |
| `kern/…/Uebungen.kt` | stellt Übungen zusammen, `Sitzung` ist ein Durchgang |
| `kern/…/Lernstand.kt` | Punkte, Wiederholung, Speichern und Sichern |
| `kern/…/Tonanalyse.kt` | Tonhöhe messen (YIN), Kurve bilden, mit den Zielkurven vergleichen |
| `kern/…/Melodie.kt` | künstlicher Ton für Tontrainer und Hörquiz |
| `app/…/AppCore.kt` | die eine Steuerung, dazu der Ablauf des Tontrainers |
| `app/…/Ton.kt` | Abspielen und Mikrofon |
| `app/…/ui/` | Oberfläche |
| `app/src/main/assets/` | Inhalte und Audiodateien je Stimme |
| `werkzeuge/stimme/` | erzeugt die Audiodateien |

## Wiederholung
Karten liegen in sieben Fächern mit 0, 1, 3, 7, 14, 30 und 60 Tagen Abstand. Richtig: ein Fach weiter.
Falsch: zurück ins erste Fach und noch heute wieder dran. Nur der erste Versuch zählt.

## Tonerkennung
Alle 12 ms wird die Tonhöhe gemessen und in Halbtöne über oder unter der eigenen ruhigen Stimme umgerechnet.
Die geglättete Kurve wird mit fünf Zielkurven verglichen, Form zählt mehr als Lage. Die Zielkurven stammen aus
Beschreibungen, nicht aus Messungen.

## Stimmen tauschen
Jede Stimme ist ein Ordner unter `assets/audio/` mit gleichen Dateinamen und ein Eintrag unter `stimmen` in
`inhalt.json`. Ein Test meldet fehlende Dateien.
