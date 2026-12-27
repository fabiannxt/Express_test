"""Startet die fertige App auf einem Emulator und tippt sich einmal durch.

Fängt, was Tests ohne Gerät nicht sehen: fehlende Klassen nach dem Verkleinern, echter Ton, echtes Mikrofon.
Aufruf: python3 werkzeuge/starttest.py pfad/zur/app.apk
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PAKET = "app.tonlage"


def adb(*befehl):
    return subprocess.run(["adb", *befehl], check=True, capture_output=True, text=True).stdout


def knoten():
    for _ in range(10):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/ansicht.xml")
            return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ansicht.xml")).iter("node"))
        except (subprocess.CalledProcessError, ET.ParseError):
            time.sleep(1)  # Während einer Bewegung gibt es keine Ansicht.
    raise SystemExit("Keine Ansicht vom Gerät bekommen")


def suche(text, sekunden=20):
    ende = time.time() + sekunden
    while True:
        alle = knoten()
        for k in alle:
            if k.get("text", "").startswith(text) or k.get("content-desc", "") == text:
                return k
        if time.time() > ende:
            raise SystemExit(f"„{text}“ nicht gefunden. Zu sehen: {[k.get('text') for k in alle if k.get('text')]}")
        time.sleep(1)


def tippe(text):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", suche(text).get("bounds")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def main():
    adb("install", "-r", sys.argv[1])
    adb("shell", "pm", "grant", PAKET, "android.permission.RECORD_AUDIO")
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", f"{PAKET}/.MainActivity")
    try:
        tippe("Tag 1")
        suche("Neu")
        for _ in range(3):
            tippe("Weiter")
            time.sleep(1)
        suche("Was heißt das?")
        if any("nicht abspielen" in k.get("text", "") for k in knoten()):
            raise SystemExit("Die Tondateien lassen sich nicht abspielen")
        tippe("Zurück")
        tippe("Tontrainer")
        tippe("Melodie")
        time.sleep(1)
        # Bei großen Schriften liegt der Knopf weiter unten.
        adb("shell", "input", "swipe", "500", "1500", "500", "700")
        time.sleep(1)
        tippe("Stimme einstellen")
        # Der Emulator hört nur Stille. Wichtig ist, dass das Mikrofon öffnet und die App sauber antwortet.
        suche("Zu kurz oder zu leise", 30)
        # Neustart: Der Lernstand muss lesbar sein.
        adb("shell", "am", "force-stop", PAKET)
        adb("shell", "am", "start", "-W", "-n", f"{PAKET}/.MainActivity")
        suche("Tag 1")
    finally:
        absturz = adb("logcat", "-d", "-b", "crash")
        if PAKET in absturz:
            print(absturz)
            raise SystemExit("Die App ist abgestürzt")
    print("App startet, spielt Ton ab und öffnet das Mikrofon.")


if __name__ == "__main__":
    main()
