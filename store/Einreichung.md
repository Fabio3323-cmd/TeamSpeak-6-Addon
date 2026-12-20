# TeamSpeak 6 einreichen

## Daten für das Portal

| Feld | Inhalt |
| --- | --- |
| Anzeigename | TeamSpeak 6 |
| Autor | Fabio3323 |
| Namespace | `tsvoice` |
| Hauptklasse | `dev.voicepanel.core.VoiceAddon` |
| Version | 1.0.0 |
| Kategorie als Vorschlag | HUD oder Kommunikation |
| Sprachen | Englisch als Standard, Deutsch |
| Suchbegriffe als Vorschlag | TeamSpeak, TS6, voice, channel, overlay, HUD |
| Beschreibung und Versionshinweise | [Deutsch und Englisch](Listing.md) |
| Icon | [512 px](icon-512.png) · [256 px](icon-256.png) · [128 px](icon-128.png) |
| Berechtigungen | [Technische Erläuterung](../PRIVACY.md) |

Die PNG-Dateien unter [de_de](de_de/) und [en_us](en_us/) verwenden echte Minecraft-Aufnahmen mit einem nachträglich gesetzten HUD aus der Layoutlogik des Addons und Beispieldaten. Schriftart und Skalierung können im Spiel abweichen. Als Vorschauen verwenden. Für Felder, die unveränderte Ingame-Aufnahmen verlangen, direkt im Spiel neue Bilder mit aktivem Widget aufnehmen.

Die Datei Listing.md zeigt, wo die Bilder in den Text passen. Im Portal zuerst die gewünschten Bilder hochladen. Relative Dateipfade funktionieren nur im lokalen Paket oder Repository. Für getrennte Felder gibt es auch die [deutsche](de_de/Description.txt) und [englische](en_us/Description.txt) Beschreibung ohne Bildverweise.

Siehe [Prüfbericht](Richtliniencheck.md) für Nachweise und offene Punkte.

## 1. Mit dem normalen Client testen

Den [Produktionstest](https://dev.labymod.net/pages/addon/publishing/testing/) vor dem Einreichen mit der neuen Version durchführen. Den Laby Client schließen und von TeamSpeak 6 nur die neue Release-JAR in `%APPDATA%\.minecraft\labymod-neo\addons` belassen. Andere Addons unverändert lassen. Auch Testversionen mit demselben Namespace vorher aus diesem Ordner nehmen. Den bisherigen Build außerhalb des Addon-Ordners sichern. Im normalen Launcher starten und die folgenden Punkte prüfen.

- [ ] In der Addon-Liste steht Version 1.0.0. Das Widget lässt sich bewegen und skalieren.
- [ ] Remote Apps verbindet sich. Channelwechsel, zwei gleichzeitige Sprecher, Mikrofon aus, Ton aus und AFK verändern die passenden Zeilen.
- [ ] Beide Layouts mit Deckkraft 0 und 100 testen. Der Hintergrund bleibt beim Verschieben am Widget. Der Channelname und der Zähler lassen sich unabhängig schalten.
- [ ] Bei einem Teilnehmerlimit von eins wird ein aktiver Sprecher bevorzugt. Die Restzahl stimmt. Allein im Channel und bei Stille funktionieren die Filter.
- [ ] Der Streamer-Modus zeigt keine echten Namen, Ränge oder Channelnamen. Auch die Editor-Vorschau prüfen.
- [ ] „Ränge anzeigen“ und „Rangnamen lokal merken“ einschalten. Bei deaktiviertem Fensterabgleich nach der Kopplung erneut dem TS-Server beitreten. Sichtbare Ränge und Teilnehmerzahl prüfen. Beim nächsten Start mit bereits verbundenem TeamSpeak sollten die gespeicherten Rangnamen wieder erscheinen.
- [ ] Auf Windows optional den Fensterabgleich mit offenem und minimiertem TeamSpeak testen. Fehlende Rangtexte dürfen die Sprachliste nicht unterbrechen.
- [ ] TeamSpeak schließen und wieder öffnen. Danach das Addon deaktivieren, erneut aktivieren und die Einstellungen nach einem Neustart kontrollieren.
- [ ] Bei einer Veröffentlichung kontrollieren, dass die Vorschaubilder und der Text in der passenden Sprache erscheinen.

## 2. Quellcode und Build bereitstellen

Den [Quellcode](https://github.com/Fabio3323-cmd/TS6-Voice-Overlay) mindestens bis zum Ende der Prüfung öffentlich halten. Den [Actions-Lauf](https://github.com/Fabio3323-cmd/TS6-Voice-Overlay/actions/workflows/build.yml) des eingereichten Commits öffnen, das Artefakt „Artifacts“ herunterladen und die enthaltene Datei `TeamSpeak-6-release.jar` im normalen Client prüfen.

Vor dem Einreichen den [offiziellen Workflow](https://github.com/LabyMod/addon-template/blob/master/.github/workflows/build.yml) und die [Veröffentlichungsanleitung](https://dev.labymod.net/pages/addon/publishing/publish/) erneut abgleichen.

## 3. Im Portal eintragen

Im [Laby Developer Portal](https://laby.net/organizations) mit dem gewünschten Konto anmelden. Verfügbarkeit von Name und Namespace prüfen. Repository, Commit und passenden CI-Lauf für den Review angeben. Texte und Icon aus diesem Ordner übernehmen. Eine Freigabe durch Laby steht bis zum Abschluss der Prüfung aus.

### Reviewer note

The two network permissions cover a local TeamSpeak Remote Apps WebSocket restricted to IPv4 loopback. File access covers the local pairing key and an optional cache of visible group names and IDs per server outside shared profiles. The addon briefly opens another loopback connection to refresh the roster after a reconnect or channel change. The optional Windows rank reader uses JNA and read-only Windows UI Automation for visible TeamSpeak channel labels. It does not take screenshots, change focus or simulate input. New users opt in. Streamer mode pauses the reader. See PRIVACY.md and TsAccessibility.java for details.
