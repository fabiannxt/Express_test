# Regeln für dieses Projekt

Android-App zum Lernen von Südvietnamesisch. Arbeitsname „Tonlage“ (`app/src/main/res/values/strings.xml`).

## Haltung
- **Datenschutz geht vor allem.** Kein Internetzugriff, kein Konto, kein Server, kein Tracking, keine Absturzmelder,
  keine Google Play Services, kein Firebase. Einzige Berechtigung: Mikrofon. Ein Test wacht darüber.
- Mikrofondaten werden nur im Arbeitsspeicher ausgewertet und nie gespeichert.
- Kostenlos und quelloffen.
- In Code, Doku, Commits und Tests stehen keine persönlichen Angaben. Testdaten sind künstlich.
- Schlüssel, Passwörter und echte Sicherungen gehören nie ins Repository.

## Zusammenarbeit
- Deutsch, Du-Form, kurz, ohne Fachsprache.
- Eine Frage ist kein Auftrag: erst antworten, dann auf das Ok warten.
- Ehrlich sagen, was nicht getestet ist.
- Zu jedem gemeldeten Fehler gehört ein Test.
- Klein halten: erst ausprobieren, dann erweitern. Keine Funktion entfernen, ohne zu fragen.
- Release nur auf Ansage: `versionCode` und `versionName` erhöhen, `CHANGELOG.md` ergänzen, dann den Ablauf „Release“ starten.
- **GitHub-Minuten sparen** (27.12.2026): Tests laufen auf dem Entwicklungsrechner, nicht bei jedem Push. Der Ablauf
  „Tests“ mit Emulator nur vor größeren Änderungen. Änderungen gebündelt pushen.

## Daten
- Neue Felder im `Lernstand` brauchen Standardwerte. Unbekannte Felder werden ignoriert.
- Eine kaputte Datei wird beiseitegelegt, nie überschrieben.
- Löschen und Ersetzen mit Rückfrage, danach „Rückgängig“.

## Technik
- `kern`: reine Logik ohne Android. `app`: Oberfläche mit Compose. Die Oberfläche ruft nur `AppCore` auf.
- Farben und Schriften stehen nur in `ui/Bausteine.kt`. Das eigentliche Design folgt später.
- Prüfen: `./gradlew :kern:test :app:testDebugUnitTest :app:lintDebug`
- Fertig ist eine Funktion mit Test, Info-Text, Eintrag im `CHANGELOG.md` und in `docs/TESTSCHRITTE.md`.
- Commits auf Deutsch: Was ändert sich beim Benutzen?
