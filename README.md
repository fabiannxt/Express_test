# Tonlage (Arbeitsname)

Android-App zum Lernen von Vietnamesisch, wie es im Süden gesprochen wird. Läuft komplett offline, ohne Konto,
Werbung und Tracking.

- **Lektionen** für sieben Tage mit kurzen Spielen
- **Wiederholung**, bei der Schwieriges öfter kommt
- **Tontrainer**, der die Melodie deiner Stimme mit dem Ziel vergleicht
- **Drei Stimmen** zur Auswahl

Texte, Tonkurven und Aussprache sind noch nicht von Muttersprachlern geprüft.

## Bauen
`./gradlew :app:assembleDebug` mit Java 21 und dem Android SDK, oder das Projekt in Android Studio öffnen.
Aufbau: [docs/ARCHITEKTUR.md](docs/ARCHITEKTUR.md)

## Stimmen
Künstlich erzeugt mit [VieNeu-TTS v3 Turbo](https://huggingface.co/pnnbao-ump/VieNeu-TTS-v3-Turbo) von
Phạm Nguyễn Ngọc Bảo, Apache-Lizenz 2.0.
