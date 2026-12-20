# TeamSpeak 6 1.0.0 · Prüfung vom 20. Dezember 2026

**Ergebnis** · Die lokale Prüfung hat keinen eindeutigen Verstoß gegen die veröffentlichten Addon-Richtlinien ergeben. Vor der Einreichung das Artefakt des zugehörigen GitHub-Laufs im normalen Client prüfen. Die Verfügbarkeit des Namens „TeamSpeak 6“ und die Freigabe durch Laby sind offen. Die Beschreibung kennzeichnet das Projekt als unabhängiges Community-Addon.

| Punkt der [Laby-Richtlinien](https://dev.labymod.net/pages/addon/publishing/guidelines/) | Befund | Noch zu prüfen |
| --- | --- | --- |
| 1 · Leistung | Das HUD speichert Layout, Symbole und Rundungen zwischen Frames. Bei Statusänderungen wird neu berechnet. Netzwerk und optionale Windows-Abfragen laufen außerhalb des Renderthreads. Keine Java-Streams im Addon. Keine eigenen Befehle. | Bildrate und Reaktionszeit in großen Channels mit und ohne Rangabfrage messen. |
| 2 · Privatsphäre | Remote.java verwendet ausschließlich 127.0.0.1 ohne Proxy. Das Addon sendet zur Kopplung App-Daten und den lokalen Schlüssel an TeamSpeak. Keine Minecraft-Sitzungsdaten, Audioaufzeichnung oder Telemetrie durch das Addon. Der Windows-Leser ist standardmäßig aus und in TsAccessibility.java dokumentiert. | Der Windows-Leser nutzt JNA und UI Automation für sichtbare TeamSpeak-Einträge. Das ist der wichtigste Punkt für die manuelle Prüfung durch Laby. Bei gleichen Namen oder geänderter Baumansicht sind fehlende oder falsche Ränge möglich. |
| 3 · Dateien | Der Kopplungsschlüssel und der optionale Rang-Cache werden lokal pro Port außerhalb geteilter Profile gespeichert. Einstellungen laufen über Laby. Die Notwendigkeit ist im Code erläutert. | Der lokale Schlüssel ist unverschlüsselt. Nie in Support- oder Quellarchive aufnehmen. |
| 4 · Abschalten | AddonConfig.enabled(), Aktivierungs- und Deaktivierungsereignisse, Beenden der Verbindung, Stoppen der Rangabfrage und Ausblenden des Widgets sind implementiert. | Serverbedingte Sperre und erneute Freigabe im Produktionsclient praktisch prüfen. Ein schon laufender Windows-Aufruf kann noch zu Ende laufen. |
| 5 · Kompatibilität | Keine direkte Reflection, keine Mixins, keine internen Laby-Core- oder Minecraft-Imports, keine Konsolenausgabe. Das Zeichen für alte Farbcodes kommt nur in Bereinigungsfiltern vor. Java-Lint meldet keine veralteten Aufrufe im eigenen Code. | Der Marker `*` beruht auf der versionsunabhängigen API. Die optionale JNA-Verfügbarkeit und der Live-Betrieb sind nicht für jede Minecraft-Version geprüft. Falls nötig die Freigabe auf getestete Versionen begrenzen. |
| 6 · Sprache | Einstellungs- und HUD-Texte in de_de und en_us. Nutzernamen, Ränge, Produktname und Zahlen bleiben unverändert. | Beide Sprachen im normalen Client auf abgeschnittenen Text prüfen. |
| 7 · Build | Workflow und Wrapper-Konfiguration mit der offiziellen Vorlage abgeglichen. LabyGradle 0.12.3, Gradle 9.7.1 mit SHA-256, JDK 25, Ziel Java 21. | Den tatsächlichen GitHub-Actions-Lauf und dessen Artefakt bei der Einreichung verknüpfen. |

## Prüfumfang

- In der vorherigen Testversion wurde am 16. Dezember 2026 im Laby Client unter Windows die automatische Rangzuordnung mit sechs Teilnehmern nach erneutem Beitritt zum TS-Server bestätigt. Der Windows-Fensterabgleich war ausgeschaltet. Ein separater Ladetest hat die Rangzuordnung aus dem lokalen Speicher bestätigt. Linux und macOS wurden nicht im Spiel getestet.

- Lokaler Gradle-Build und `createReleaseJar` erfolgreich. 41 JUnit-Tests mit synthetischen Daten bestanden. Die Fälle decken auch die automatische Übernahme von Kopplungsschlüsseln und Rangdateien, Stummschaltungen, das Leeren eigener Rangnamen, Gruppenwechsel, gleichnamige Channels, mehrdeutige Namen und das Ablaufen einzelner Rangtexte ab. Keine Aussage über die Leistung bei realen Sprachereignissen.
- Der Entwicklungsclient für Minecraft 1.21.11 hat vor der Umbenennung in einer separaten Testkopie das Addon initialisiert und die Ressourcen geladen. Es wurde keine echte Kopplung in dieser Testkopie durchgeführt. Die Kopie mit Beispieldaten ist weder Teil der Release-JAR noch des Quellpakets.
- Der Build meldet Hinweise zu Gradle-Funktionen, nativem Zugriff der Build-Werkzeuge und Java-17-Annotationsprozessoren. Diese stellen keine fehlgeschlagenen Tests dar.
- Die Release-Metadaten enthalten `file_system`, `external_servers_access` und `external_servers_get`. Die Gründe stehen in [PRIVACY.md](../PRIVACY.md).
- Die Store-Vorschauen beruhen auf drei vom Autor bereitgestellten Spielaufnahmen. Die HUD-Elemente mit fiktiven Namen wurden separat aus dem Widget-Layout und den Originalsymbolen dargestellt.

## Offizielle Vergleichsquellen

[Workflow](https://github.com/LabyMod/addon-template/blob/master/.github/workflows/build.yml) · [Wrapper](https://github.com/LabyMod/addon-template/blob/master/gradle/wrapper/gradle-wrapper.properties) · [LabyGradle 0.12.3](https://maven.laby.net/api/v1/maven/release/net/labymod/labygradle/settings/net.labymod.labygradle.settings.gradle.plugin/0.12.3/net.labymod.labygradle.settings.gradle.plugin-0.12.3.pom) · [Produktionstest](https://dev.labymod.net/pages/addon/publishing/testing/) · [Veröffentlichung](https://dev.labymod.net/pages/addon/publishing/publish/)

Die Dateien des Templates wurden am Prüftag mit den Git-Blobs `ec34dd1da4e717139cfa45ddad73ee8c6186548e` (Workflow) und `730b926addd9e56ac192ab8dbeaa866d369e3e0e` (Wrapper-Konfiguration) verglichen. Vor einer späteren Einreichung nochmals auf Änderungen prüfen.
