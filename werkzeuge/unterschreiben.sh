#!/usr/bin/env bash
# Unterschreibt die gebaute App mit dem echten Schlüssel.
# Braucht SCHLUESSEL (Schlüsseldatei als Base64-Text), PASSWORT und ANDROID_HOME.
# Aufruf: werkzeuge/unterschreiben.sh ziel.apk
set -euo pipefail

# Fingerabdruck des Schlüssels, öffentlich in jeder App enthalten. Mit einem anderen Schlüssel
# würde Android Updates ablehnen, darum bricht der Ablauf dann lieber ab.
ERWARTET=abb82beae1bed43fdeee717c0eecc168015418e633f2a8ca5e60ca1e4c9cfe05
QUELLE=app/build/outputs/apk/release/app-release-unsigned.apk

if [[ -z "${SCHLUESSEL:-}" || -z "${PASSWORT:-}" ]]; then
  echo "SIGNATUR_SCHLUESSEL oder SIGNATUR_PASSWORT fehlt bei den Secrets." >&2
  exit 1
fi

arbeit=$(mktemp -d)
trap 'rm -rf "$arbeit"' EXIT
# Beim Kopieren am Handy rutschen leicht Leerzeichen oder Umbrüche hinein.
printf %s "$SCHLUESSEL" | tr -d '[:space:]' | base64 -d > "$arbeit/schluessel.jks" || {
  echo "SIGNATUR_SCHLUESSEL ist unvollständig. Bitte noch einmal ganz kopieren." >&2
  exit 1
}
PASSWORT=$(printf %s "$PASSWORT" | tr -d '[:space:]')
export PASSWORT

werkzeug=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
"$werkzeug/zipalign" -f -P 16 4 "$QUELLE" "$arbeit/ausgerichtet.apk"
"$werkzeug/apksigner" sign --ks "$arbeit/schluessel.jks" --ks-key-alias tonlage --ks-pass env:PASSWORT \
  --v4-signing-enabled false --out "$1" "$arbeit/ausgerichtet.apk"

"$werkzeug/apksigner" verify --print-certs "$1" | grep -q "$ERWARTET" || {
  rm -f "$1"
  echo "Das ist nicht der Schlüssel der bisherigen App." >&2
  exit 1
}
