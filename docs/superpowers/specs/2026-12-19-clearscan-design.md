# clearscan – Entwurf

Stand: 19.12.2026 · Status: freigegeben von Timo am 19.12.2026, mit der Ergänzung „PDFs bearbeiten“

**[Timo]** = vom Inhaber gesagt. **[Vorschlag]** = von Claude ergänzt, mit der Freigabe dieses Dokuments angenommen.

## Worum es geht

Ein Brief kommt an. Timo will ihn scannen, als PDF haben und in seiner Cloud speichern. [Timo]

Ein normales Handyfoto reicht dafür nicht: Der Brief soll sauber beschnitten im Format DIN A4 vorliegen, und zwar als PDF. Was danach mit dem Brief passiert, geschieht in anderen Tools. [Timo]

clearscan ist damit der Weg vom Papier zur PDF, keine Dokumentenverwaltung. Dazu liest und erstellt die App QR- und Barcodes. [Timo]

Außerdem ist clearscan der PDF-Betrachter des Handys: Android braucht zum Öffnen von PDFs eine eigene App, das iPhone zeigt sie einfach an. clearscan soll sich als Standard-App dafür festlegen lassen. [Timo]

## Ziele

1. Brief fotografieren, Rand automatisch erkennen, entzerren, als A4-PDF speichern. Auch mehrere Seiten in einem PDF.
2. PDF auf dem Handy speichern, teilen und in Google Drive, Dropbox oder Koofr hochladen. [Timo]
3. PDFs ansehen: eigene Scans und jede PDF, die man auf dem Handy öffnet, mit clearscan als Standard-App. [Timo]
4. QR- und Barcodes lesen und erstellen.

## Nicht-Ziele

- Texterkennung (OCR): vorerst nicht. [Timo]
- Ordner, Schlagwörter, Volltextsuche, Unterschreiben. [Vorschlag]
- PDFs bearbeiten in den ersten Stufen; einfache Seitenfunktionen kommen später (siehe „PDFs bearbeiten“). [Timo]
- Abgleich in beide Richtungen: Die App lädt nur hoch. [Vorschlag]
- Notizen in PDFs. [Timo]
- In den ersten Stufen: alles unter „Später“.
- Website, Store-Eintrag und Marketing: eigene Vorhaben nach der App.

## Anti-Ziele (Fehlschlag, auch wenn es technisch läuft)

- Googles fertiger Dokumentenscanner steckt in der App. [Timo, „auf keinen Fall“]
- Das Ergebnis sieht aus wie ein Foto von einem Brief: schief, Tischrand sichtbar, graues Papier.
- Ein Scan geht verloren, weil das Netz fehlt, die App geschlossen wird oder der Upload scheitert.
- Werbung, Tracking oder ein Konto bei uns.

## Ansätze

### Scanner

| Weg | Abwägung |
| --- | --- |
| **A: Live-Rahmen mit OpenCV (gewählt von Timo)** | Der Rahmen liegt schon im Kamerabild um den Brief, danach lassen sich die Ecken korrigieren. Muss auf älteren Handys flüssig laufen; bei wenig Kontrast unsicherer. |
| B: Erst Foto, dann Rahmen | Wenigster Aufwand, Fehler fallen aber erst nach dem Foto auf. |
| C: Eigenes KI-Modell | Voraussichtlich sicherer bei weißem Papier auf hellem Tisch. Braucht Trainingsbilder oder ein frei lizenziertes Modell. Später nachrüstbar, deshalb liegt die Erkennung hinter einer eigenen Schnittstelle. |

### Cloud

| Weg | Abwägung |
| --- | --- |
| **Direkte Anbindung je Dienst (von Timo gewünscht)** | Einmal verbinden, danach lädt jeder Scan von selbst hoch. Drei Anbindungen zu bauen und zu pflegen. |
| Nur Android-Speichern-Dialog | Wenig Aufwand, aber jedes Mal Ort suchen, kein automatisches Nachladen. Bleibt als „Auf dem Handy speichern“ erhalten. |

### Google Drive ohne Googles Bausteine?

Geht auf Android derzeit nicht sauber. Der Rücksprung aus dem Browser in die App lässt sich für neue Android-Clients bei Google nicht mehr einschalten (am 11.12.2026 für clearnotes geprüft, siehe `clearnotes/docs/superpowers/specs/2026-12-11-google-drive-android-play-design.md`). Es bleibt die Anmeldung über die Play-Dienste.

**Es gibt nur eine Fassung der App.** F-Droid wird nicht bedient. [Timo, 19.12.2026] Sie enthält als einzigen geschlossenen Baustein Googles Anmeldung für Drive. Auf Handys ohne Play-Dienste wird Google Drive nicht angezeigt, alles andere funktioniert dort normal.

## Ablauf: Brief scannen

```
┌────────────────────┐   ┌────────────────────┐   ┌────────────────────┐
│ Blitz          ⚙   │   │ ←  Seite 1         │   │ ←  Speichern       │
│  ┌──────────────┐  │   │  ○────────────○    │   │ Name               │
│  │  Live-Rahmen │  │   │  │   Brief    │    │   │ 2026-12-19 Brief   │
│  │  um den Brief│  │ → │  │            │    │ → │                    │
│  └──────────────┘  │   │  ○────────────○    │   │ 2 Seiten, A4       │
│                    │   │ Drehen Filter A4   │   │ Cloud: Koofr       │
│       ( ◉ )        │   │                    │   │                    │
│  Scannen   Scans   │   │ [+ Seite] [Fertig] │   │     [Speichern]    │
└────────────────────┘   └────────────────────┘   └────────────────────┘
```

- Die App startet direkt im Scan-Modus mit laufender Kamera. Nur beim ersten Start kommt vorher die Frage nach dem Kamerazugriff. [Timo]
- Nach dem Speichern landet man in der Liste „Scans“, der neue Scan steht oben. [Timo: „Dateiliste oder so“, noch nicht endgültig]
- Derselbe Scan-Modus erkennt auch QR- und Barcodes, ohne eigenen Menüpunkt (siehe „QR- und Barcodes“). [Timo]

Alle weiteren Einzelheiten hier sind [Vorschlag]:

- Unten zwei Bereiche: Scannen und Scans.
- Ohne Kamerazugriff erklärt der Scan-Modus, wofür er nötig ist, mit Knopf zu den Einstellungen. Liste und PDF-Betrachter funktionieren trotzdem.
- Ausgelöst wird von Hand. Wird kein Rand gefunden, geht das Foto trotzdem, der Rahmen liegt dann auf dem ganzen Bild.
- Die Erkennung läuft nach dem Auslösen noch einmal auf dem vollen Foto. Die vier Ecken sind mit einer Lupe verschiebbar.
- **Format:** A4 ist Standard (210 × 297 mm, Quer- und Hochformat nach der Form des Papiers). „Originalformat“ behält das erkannte Seitenverhältnis, etwa für Kassenbons. Weicht das Papier deutlich von A4 ab und bleibt A4 eingestellt, wird es unverzerrt mit weißem Rand auf die A4-Seite gesetzt, und die App schlägt „Originalformat“ vor. Verzerrt wird nie.
- **Filter:** Farbe (Standard; gleicht Schatten aus und macht das Papier hell), Graustufen, Schwarzweiß, Original.
- Seiten lassen sich vor dem Speichern umsortieren, neu aufnehmen und löschen.
- Ein angefangener Scan übersteht das Schließen der App. Beim nächsten Start wird gefragt: weitermachen oder verwerfen.
- **Name:** Vorschlag `JJJJ-MM-TT Brief` (englisch `Letter`). Gibt es den Namen schon, kommt ` (2)` dahinter. Überschrieben wird nie etwas.
- In der Liste bietet der neue Scan gleich an: Teilen, Auf dem Handy speichern (Android-Dateidialog).

## PDF

- Ziel etwa 200 dpi, also 1654 × 2339 Pixel je A4-Seite, wenn das Foto es hergibt; nicht künstlich hochrechnen.
- Höchstens etwa 1 MB je Farbseite. Androids eingebautes `PdfDocument` legt Bilder sehr groß ab; die JPEG-Daten sollen deshalb direkt ins PDF. Wie, entscheidet der Entwickler.
- Keine Standortdaten, keine Gerätedaten, kein Name im PDF.

## Scans ansehen

Liste nach Datum mit Vorschaubild, Name, Seitenzahl und Upload-Status. Öffnen, blättern, zoomen, teilen, umbenennen, löschen. Die PDFs liegen im privaten App-Speicher. Sie gehen nicht ins Google-Backup, weil Briefe dort sonst ungefragt landen; beim direkten Umzug von Handy zu Handy ziehen sie mit, wo Android das trennen kann. Wer die App ohne Cloud deinstalliert, verliert die Scans; darauf weist die Liste einmal hin, solange keine Cloud verbunden ist. Löschen und Umbenennen wirken nur auf dem Handy, nicht in der Cloud; das steht im Löschdialog. [Vorschlag]

## PDFs öffnen (Standard-App)

Gewünscht ist, dass PDFs einfach aufgehen, wie auf dem iPhone. [Timo] Das Weitere ist [Vorschlag]:

- clearscan meldet sich bei Android als App für PDFs an. Tippt man in Mail, Browser, Dateien oder einer Cloud-App auf eine PDF, zeigt clearscan sie sofort, ohne Kamera, Startseite oder Rückfragen dazwischen. Zurück führt in die App, aus der man kam.
- Zur Standard-App macht sie der Nutzer: Android fragt beim Öffnen einer PDF, dort wählt man clearscan und „Immer“. Eine App darf das nicht selbst festlegen. Ein kurzer Hinweis in den Einstellungen erklärt es, auch für den Fall, dass schon eine andere App Standard ist.
- Funktionen: blättern, zoomen, Seitenzahl, zu Seite springen, teilen, drucken, Kopie auf dem Handy speichern. Derselbe Betrachter zeigt auch die eigenen Scans.
- Geöffnete PDFs werden nur angezeigt: nicht in die Scan-Liste übernommen, nicht hochgeladen, nicht verändert.
- PDFs mit Passwort: Passwort abfragen, wo Android es unterstützt (neuere Versionen), sonst verständliche Meldung mit „In anderer App öffnen“. Beschädigte Dateien ergeben eine Meldung, keinen Absturz.
- Angezeigt wird mit Androids eingebauter PDF-Darstellung. Alternative wäre eine mitgelieferte PDF-Bibliothek: gleiches Verhalten auf allen Handys, aber größere App und eigene Pflege bei Sicherheitslücken. Nur nötig, wenn die eingebaute im Test nicht reicht.

## PDFs bearbeiten (später)

Ein paar einfache Funktionen, zum Beispiel eine einzelne Seite aus einer PDF löschen. Danach als neue Datei speichern oder die alte überschreiben. [Timo]

[Vorschlag], vor dem Bau dieser Stufe noch einmal zu besprechen:

- Umfang: Seiten löschen, drehen, umsortieren. Der Inhalt einer Seite wird nicht verändert.
- „Als neue Datei speichern“ ist die Vorauswahl. Überschreiben fragt einmal nach.
- Fremde PDFs lassen sich nur überschreiben, wenn die App, aus der sie kommen, das Schreiben erlaubt. Bei Mail-Anhängen geht das meist nicht, dann gibt es nur „Als neue Datei speichern“.
- Seiten werden unverändert übernommen und nicht als Bild neu gespeichert, damit Text scharf und markierbar bleibt. Das kann Androids eingebaute PDF-Darstellung nicht, es braucht eine quelloffene PDF-Bibliothek.

## Cloud

[Vorschlag], soweit nicht anders markiert:

- Die Cloud ist freiwillig. Es ist höchstens ein Dienst verbunden, wie bei clearnotes.
- Ist einer verbunden, lädt jeder neue Scan von selbst hoch. Vor dem Speichern lässt sich das für einen einzelnen Scan abschalten. Ältere Scans lädt man einzeln über „Hochladen“ hoch.
- Ohne Netz wartet der Upload und läuft später von selbst, auch wenn die App zu ist. Wahlweise nur im WLAN, Standard: jedes Netz.
- Status je Scan: wartet, hochgeladen, fehlgeschlagen mit verständlichem Grund und „Erneut versuchen“. Läuft die Anmeldung ab, fragt die App nach neuer Verbindung; die wartenden Scans bleiben erhalten.
- Wird ein Dienst getrennt, bleiben die PDFs auf dem Handy und in der Cloud. Wartende Uploads gehen an keinen anderen Dienst, ohne dass man es auslöst.
- Die PDFs liegen **unverschlüsselt** in der Cloud, anders als bei clearnotes. Sonst könnten andere Tools sie nicht öffnen, und genau dafür sind sie da.

| Dienst | Ablage | Zugriff | Anmeldung |
| --- | --- | --- | --- |
| Koofr | Ordner `/clearscan`, in den Einstellungen änderbar | Koofr kennt keine Beschränkung auf einen Ordner; die App erhält technisch Zugriff auf alle Dateien, nutzt aber nur den Zielordner. Das steht beim Verbinden dabei. | Browser, Rücksprung über `eu.clearscan.app://oauth/koofr`, Code-Ablauf mit Secret (laut Koofr vom 15.12.2026 für öffentliche Apps in Ordnung) |
| Dropbox | `Apps/clearscan` | nur dieser Ordner | Browser mit PKCE, kein Secret |
| Google Drive | Ordner `clearscan` | Recht `drive.file`: nur Dateien, die die App selbst angelegt hat | Play-Dienste |

Vorbild für Abläufe und Fehlerfälle: `webapp/core/{koofr,dropbox,gdrive}-*.mjs` und `android/…/NativeSession.java`, `PlayGdriveAuth.java` im clearnotes-Repo. clearnotes nutzt bei Drive das Recht `drive.appdata`, dessen Dateien für den Nutzer unsichtbar sind; für clearscan ungeeignet.

Zugangstoken liegen mit einem Schlüssel aus dem Android-Keystore verschlüsselt auf dem Handy. Sie stehen nie in Protokollen und sind vom Android-Backup ausgenommen.

## QR- und Barcodes

Kommen später, nach Scanner, Betrachter und Cloud. [Timo]

- **Lesen im normalen Scan-Modus:** Kamera auf den Code halten, der Inhalt wird angezeigt: beim Barcode der Text oder die Nummer, beim QR-Code der Link oder was er sonst enthält. Gespeichert wird nichts. [Timo]

Das Weitere ist [Vorschlag], mit ZXing:

- Ein erkannter Code erscheint als kleines Feld am unteren Bildrand und unterbricht den Scan nicht, denn viele Briefe tragen selbst einen QR-Code. Antippen zeigt den Inhalt.
- Formate: QR, Data Matrix, Aztec, PDF417, EAN-13, EAN-8, UPC-A, UPC-E, Code 128, Code 39, ITF.
- Mögliche Aktionen: kopieren, teilen, Link öffnen. Nichts öffnet sich von selbst, bei Links steht die volle Adresse da. WLAN-Codes zeigen Name und Passwort zum Kopieren.
- **Erstellen:** über das Menü der Liste „Scans“, kein eigener Menüpunkt. QR für Text, Link, WLAN und Kontakt; Barcode als EAN-13 (Prüfziffer wird berechnet) und Code 128. Speichern und teilen als PNG.

## Technik

| Thema | Entscheidung |
| --- | --- |
| Paket | `eu.clearscan.app`, Debug-Version `eu.clearscan.app.debug` [Vorschlag] |
| Sprache, UI | Kotlin, Jetpack Compose, Material 3, hell und dunkel; Hausfarbe Navy `#0f304a` |
| Android | ab 8.0 (API 26) wie clearclock, Zielversion 37 wie clearlauncher |
| Versionen | wie clearclock (`gradle/libs.versions.toml`) |
| Bibliotheken | AndroidX (CameraX, WorkManager), OpenCV, ZXing, Googles Anmeldung für Drive (ab Stufe 3) |
| Rechte | Kamera, Internet; kein Zugriff auf Fotos oder Dateien, kein Standort |
| Lizenz | Alle Rechte vorbehalten, Code öffentlich einsehbar, aber nicht frei nutzbar (wie avunelo und tolavio) [Timo, 19.12.2026]; Repo `C:\Users\localuser\code\clearscan`, auf GitHub öffentlich |
| Sprachen | Englisch (Standard) und Deutsch von Anfang an, die übrigen 14 der clear-Familie vor dem Store-Start |

Keine Absturzberichte oder Statistik nach außen. Verbindungen nur zum verbundenen Cloud-Dienst.

## Reihenfolge

0. **MVP:** nur Dokument scannen und als Datei speichern, als erste Version zum Selbsttesten. [Timo] Genauer Umfang im Plan zu Stufe 1.
1. **Scanner, vollständig:** Kamera, Erkennung, Ecken, Filter, PDF, Liste, Speichern und Teilen. Danach testet Timo mit echten Briefen. Erst wenn das Ergebnis gut ist, geht es weiter.
2. **PDF-Betrachter als Standard-App:** klein, weil der Betrachter aus Stufe 1 schon da ist.
3. **Cloud:** Koofr, dann Dropbox, dann Google Drive.
4. **Codes:** lesen, dann erstellen.
5. **PDFs bearbeiten:** einfache Seitenfunktionen. Kann auch nach dem Store-Start kommen.
6. **Reif für den Store:** übrige Sprachen, Barrierefreiheit, Prüfung auf älteren Geräten.

Jede Stufe bekommt einen eigenen Umsetzungsplan und ist für sich benutzbar.

## Später

- **Vorhandene Fotos importieren:** kommt auf jeden Fall. [Timo] Das Foto durchläuft dieselbe Erkennung und Prüfansicht wie ein frisch aufgenommenes. [Vorschlag]
- **Im Betrachter Text markieren und suchen, Formulare ausfüllen:** vielleicht, nicht im Fokus, wird noch entschieden. [Timo]

## Wann es gut ist

- Testsatz aus 20 Fotos von Briefen mit erfundenem Inhalt auf dunklem, mittlerem und hellem Untergrund. Auf dunklem und mittlerem Untergrund stimmen die Ecken in mindestens 9 von 10 Fällen ohne Korrektur. Für hellen Untergrund wird die Quote gemessen; sie entscheidet, ob Weg C nötig wird. [Vorschlag]
- Der Live-Rahmen folgt ohne sichtbares Ruckeln, mindestens 10 Erkennungen je Sekunde auf Timos Handy. [Vorschlag]
- Ein einseitiger Brief mit erkanntem Rand braucht ab offener App höchstens viermal Tippen bis zum gespeicherten PDF: Auslösen, Fertig, Speichern, dazu einmal Reserve. [Vorschlag]
- Flugmodus an, scannen, App schließen, Flugmodus aus: Das PDF kommt in der Cloud an.
- Mit clearscan als Standard-App öffnet ein Tipp auf eine PDF in Mail, Browser und Dateien direkt die erste Seite. Eine PDF mit 300 Seiten lässt sich flüssig blättern.
- Das PDF öffnet in Adobe Reader, im Browser und in der Koofr-App als A4.

Die Entwicklung beginnt mit künstlich erzeugten Testbildern. Die Quoten oben gelten für echte Fotos: Claude liefert Musterbriefe zum Ausdrucken, Timo fotografiert sie am Ende von Stufe 1 auf drei Untergründen. [Vorschlag]

Getestet wird im Emulator; Kameraqualität und Geschwindigkeit nur auf Timos Handy. Auf beiden nur die Debug-Version.

## Was Timo selbst erledigen muss

**Am Ende von Stufe 1:** Musterbriefe ausdrucken und 20 Fotos machen.

**Vor Stufe 3:**

- **Koofr:** eigene OAuth-App für clearscan anlegen und bei Koofr für alle Nutzer freigeben lassen (bei clearnotes reichte eine Nachricht).
- **Dropbox:** App mit „App folder“ anlegen; für mehr als eine Handvoll Nutzer später die Produktionsfreigabe beantragen.
- **Google:** Cloud-Projekt mit Zustimmungsseite und je Signaturschlüssel ein Android-Client (Debug, Play).

Claude liefert dafür jeweils eine Schritt-für-Schritt-Anleitung.

## Dem Entwickler überlassen

Aufbau der Module, Speicherung der Scan-Liste, Schwellwerte der Erkennung, Rechenweg der Filter, Aufbau des PDF-Schreibers, genaue Gestaltung innerhalb der Skizzen, Wiederholungsabstände beim Upload.
