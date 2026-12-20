# Cozy-Launcher

Ein ruhiger, japanisch inspirierter Startbildschirm für Android TV. Ohne Werbung, ohne Konto, ohne Tracking.

*A calm, Japanese-inspired home screen for Android TV. No ads, no account, no tracking. The interface is in German.*

**Dieses Projekt wurde mit Claude (KI von Anthropic) entwickelt:** Code, Grafiken, Klänge und Texte sind größtenteils von der KI geschrieben. *Built with Claude, Anthropic's AI.*

![Startbildschirm](docs/screenshots/startbildschirm.png)

*Die Screenshots zeigen neutrale Beispiel-Apps.*

## Was er kann

- **Startbildschirm** mit Uhr, Datum, Wetter, Mondphase, Sonnenauf- und -untergang und eigenen Liniensymbolen
- **Ruhemodus** (Bildschirmschoner) mit Haiku des Tages und den 72 japanischen Mikro-Jahreszeiten
- **Kamin-Modus**, **Atempause**, Timer mit Gong
- **Klänge** (Regen, Kamin, Bach, Wind, Schnee) mit Laufzeit, dazu passende Bildeffekte
- **Alles anpassbar**: Positionen, Zeiten, Symbole, Hintergrund, Profile

Alle Bilder und Klänge werden zur Laufzeit vom Code erzeugt.

| Frühling | Herbst |
|---|---|
| ![Frühlingsszene](docs/screenshots/szene-fruehling.png) | ![Herbstszene](docs/screenshots/szene-herbst.png) |

| Ruhemodus | Anpassen |
|---|---|
| ![Ruhemodus](docs/screenshots/ruhemodus.png) | ![Einstellungen](docs/screenshots/anpassen.png) |

| Kamin | Atempause |
|---|---|
| ![Kamin](docs/screenshots/kamin.png) | ![Atempause](docs/screenshots/atempause.png) |

## Bauen

Es gibt nur den Quellcode, keine fertige APK.

Benötigt JDK 17, Android SDK 34 und Gradle 8.7.

```
gradle assembleRelease
```

Ohne eigenen Schlüssel in `keystore/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) wird mit dem Debug-Schlüssel signiert.

## Installieren

Am TV die Entwickleroptionen und USB-/Netzwerk-Debugging einschalten, dann:

```
adb connect <IP-des-TV>:5555
adb install -r app/build/outputs/apk/release/app-release.apk
```

Optional:

```
# als Startbildschirm setzen (klappt nicht auf jedem Gerät)
adb shell cmd package set-home-activity de.cozy.launcher/.MainActivity
# als Bildschirmschoner setzen
adb shell settings put secure screensaver_components de.cozy.launcher/.CozyDream
# Wartezeit bis zum Ruhemodus in der App einstellbar machen
adb shell appops set de.cozy.launcher WRITE_SETTINGS allow
# "Läuft gerade" anzeigen (Android 8.1+, nicht auf jedem Gerät)
adb shell cmd notification allow_listener de.cozy.launcher/de.cozy.launcher.MediaListener
```

Notiere dir vorher deinen bisherigen Startbildschirm und Bildschirmschoner, damit du zurückwechseln kannst. Entfernen: `adb uninstall de.cozy.launcher`.

Nutzung auf eigene Gefahr. Entwickelt für einen Android-TV-Stick; auf anderen Geräten nicht getestet.

## Datenschutz

Die App sammelt nichts. Ins Internet geht nur die Wetterabfrage an Open-Meteo: die Koordinaten des gewählten Ortes (Standard: Berlin) und bei der Ortssuche der eingegebene Ortsname. Wie bei jeder Verbindung sieht der Server dabei deine IP-Adresse. Die Wetteranzeige lässt sich abschalten. Geburtstage und Einstellungen bleiben auf dem Gerät. Die Freigabe für Benachrichtigungen dient nur dazu, den laufenden Titel zu lesen.

## Eigene Geburtstage

Textdatei `geburtstage.txt` im App-Ordner, eine Zeile pro Eintrag, z. B. `24.12. Oma Erna`.

## Quellen und Lizenzen

- Code: [MIT](LICENSE)
- Wetterdaten: [Weather data by Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0), Ortsdaten von [GeoNames](https://www.geonames.org) (CC BY 4.0)
- Schriften: Shippori Mincho und Zen Maru Gothic (SIL OFL 1.1), siehe [THIRD-PARTY.md](THIRD-PARTY.md)

Die kostenlose Open-Meteo-Schnittstelle ist nur für nicht-kommerzielle Nutzung gedacht ([Bedingungen](https://open-meteo.com/en/terms)).

Alle genannten Produkt- und App-Namen gehören ihren jeweiligen Inhabern. Dieses Projekt steht mit ihnen in keiner Verbindung.
