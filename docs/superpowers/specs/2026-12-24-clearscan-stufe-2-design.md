# clearscan Stufe 2: Betrachter und Liste „Scans“ – Entwurf

Stand: 24.12.2026 · Status: freigegeben von Timo am 24.12.2026, mit Filtern, Umsortieren und Neu aufnehmen

**[Timo]** = vom Inhaber gesagt oder schon freigegeben. **[Vorschlag]** = von Claude ergänzt, mit der Freigabe angenommen.

Grundlage ist der [Entwurf vom 19.12.2026](2026-12-19-clearscan-design.md). Dieses Dokument legt fest, was davon jetzt gebaut wird und wo es abweicht.

## Worum es geht

Android braucht zum Öffnen von PDFs eine eigene App, das iPhone zeigt sie einfach an. clearscan soll das übernehmen und sich als Standard-App festlegen lassen. [Timo] Dazu behält clearscan die eigenen Scans und zeigt sie in einer Liste. [Timo, 24.12.2026]

## Ausgangslage

- Gebaut sind Kamera mit Auto-Auslöser, Prüfansicht mit Zuschnitt und Rückgängig sowie Speichern über Androids Dateidialog.
- Die App behält bisher nichts: Nach dem Speichern werden die Fotos gelöscht, „Öffnen“ startet eine fremde PDF-App.
- Version 0.1 liegt bei Google zur Prüfung für den geschlossenen Test. Stufe 2 wird Version 0.2.

## Ziele

1. Ein Tipp auf eine PDF zeigt sofort die erste Seite in clearscan, überall dort, wo die andere App die PDF an Android übergibt. Manche Apps zeigen PDFs selbst an, darauf hat clearscan auch als Standard-App keinen Einfluss.
2. Jeder gespeicherte Scan steht in der Liste „Scans“ und lässt sich ansehen, teilen, auf dem Handy speichern, umbenennen und löschen.
3. Vor dem Speichern lassen sich Filter wählen, Seiten umsortieren und neu aufnehmen. [Timo, 24.12.2026]
4. Die Ablage taugt für Stufe 3: Der Cloud-Upload kann später auf die gespeicherten PDFs zugreifen.

## Nicht-Ziele

- Cloud und Internetzugriff, QR- und Barcodes, PDFs bearbeiten: eigene Stufen. [Timo]
- Fotos importieren (als Nächstes, 0.3), Hinweise beim Auslösen, Namensvorlagen, Ausweis-Modus; WebDAV kommt mit der Cloud. [Timo, 24.12.2026]
- Ordner, Schlagwörter, Suche, Texterkennung. [Timo]
- Text markieren, Links antippen, Formulare ausfüllen im Betrachter. [Vorschlag]
- Fremde PDFs in die Liste übernehmen. Sie werden nur angezeigt. [Timo, Freigabe 19.12.]

## Anti-Ziele

- Vor einer geöffneten PDF erscheint die Kamera, eine Startseite oder eine Rückfrage.
- Ein Scan geht verloren, weil der Speicher voll ist oder die App beim Speichern beendet wird.
- Die App braucht ein neues Recht. Es bleibt bei der Kamera.

## Ansätze

### Umfang

| Weg | Abwägung |
| --- | --- |
| Nur Betrachter | Weniger Arbeit, Store-Text bleibt fast gleich. Eigene Scans findet man weiter nur über die Dateien-App. |
| **Betrachter und Liste (gewählt von Timo, 24.12.2026)** | Scans bleiben in der App auffindbar, die Ablage für die Cloud entsteht gleich mit. Mehr Arbeit, und die App speichert erstmals dauerhaft Briefe. |

### Wo ein Scan gespeichert wird

| Weg | Abwägung |
| --- | --- |
| **In der App, Kopie nach außen auf Wunsch (freigegeben am 19.12.2026)** | Speichern geht ohne Ortswahl, die Liste stimmt immer, der spätere Upload hat eine sichere Quelle. Beim Deinstallieren sind die Scans weg. |
| Weiter am selbst gewählten Ort, Liste merkt sich nur die Adresse | Überlebt das Deinstallieren. Einträge laufen ins Leere, sobald jemand die Datei verschiebt oder löscht. |

### Darstellung

| Weg | Abwägung |
| --- | --- |
| **Androids eingebaute Darstellung (freigegeben am 19.12.2026)** | Läuft ab Android 8, macht die App nicht größer. Kein Markieren und Suchen auf älteren Versionen. |
| Mitgelieferte PDF-Bibliothek | Gleiches Verhalten überall, aber größere App und eigene Pflege bei Sicherheitslücken. Nur falls die eingebaute im Test nicht reicht. |

## Ablauf

```
┌────────────────────┐   ┌────────────────────┐   ┌────────────────────┐
│ Blitz         Auto │   │ Scans              │   │ ←  2026-12-24 …  ⋮ │
│  ┌──────────────┐  │   │ ┌──┐ 2026-12-24    │   │ ┌────────────────┐ │
│  │    Kamera    │  │   │ │  │ Brief         │   │ │                │ │
│  │              │  │   │ └──┘ 2 Seiten    ⋮ │   │ │    Seite 1     │ │
│  └──────────────┘  │   │ [Teilen] [Auf dem  │   │ │                │ │
│ 2 Seiten  ( ◉ )    │   │      Handy speich.]│   │ └────────────────┘ │
│                    │   │ ┌──┐ 2026-12-19  ⋮ │   │ ┌────────────────┐ │
│ [Scannen]   Scans  │   │  Scannen   [Scans] │   │ │    1 von 2     │ │
└────────────────────┘   └────────────────────┘   └────────────────────┘
```

### Speichern

- Die App startet weiter direkt mit der Kamera. [Timo]
- „PDF speichern“ in der Prüfansicht öffnet statt des Dateidialogs ein kleines Feld mit dem Namen (Vorschlag `JJJJ-MM-TT Brief`) und „Speichern“. Danach erscheint die Liste, der neue Scan steht oben und bietet „Teilen“ und „Auf dem Handy speichern“ direkt an. [Vorschlag]
- **Das ändert die bisherige Gewohnheit:** Wer die PDF in „Downloads“ haben will, tippt danach auf „Auf dem Handy speichern“ und wählt dort den Ort wie bisher. [Vorschlag]
- Namen: Gibt es ihn schon, kommt ` (2)` dahinter. Für Dateien unzulässige Zeichen werden durch Leerzeichen ersetzt, ein leeres Feld nimmt den Vorschlag.
- Die PDF erscheint erst in der Liste, wenn sie vollständig geschrieben ist. Bei einem Fehler bleibt der angefangene Scan erhalten, wie heute.

### Seiten bearbeiten

- **Filter:** Farbe (Standard), Graustufen, Schwarzweiß, Original. Die Wahl gilt für die gezeigte Seite, „Für alle Seiten“ überträgt sie auf alle. Neue Seiten beginnen mit Farbe. Die Wirkung ist vor dem Speichern zu sehen.
- **Umsortieren:** Seiten lassen sich vor dem Speichern an eine andere Stelle setzen, auch mit TalkBack.
- **Neu aufnehmen:** führt zur Kamera, das neue Foto ersetzt die Seite an derselben Stelle und behält ihren Filter. Bricht man ab, bleibt die alte Seite.
- „Rückgängig“ nimmt auch einen Filterwechsel zurück, Umsortieren und Neu aufnehmen nicht.

### Liste „Scans“

- Neueste zuerst, mit Vorschaubild, Name, Datum und Seitenzahl. Tippen öffnet den Betrachter.
- Menü je Scan: Teilen, Auf dem Handy speichern, Umbenennen, Löschen. Löschen fragt einmal nach.
- Einmaliger Hinweis: Die Scans liegen nur auf diesem Handy und verschwinden, wenn man die App deinstalliert.
- Leere Liste: kurzer Satz und Knopf zum Scannen.
- „Zurück“ führt von der Liste zur Kamera, von der Kamera aus der App.
- Ein angefangener Scan bleibt beim Wechsel zwischen den Bereichen unangetastet.
- Die Liste funktioniert auch ohne Kamerazugriff.
- Scans, die mit 0.1 gespeichert wurden, erscheinen nicht: Die App weiß nicht, wo sie liegen.

### Betrachter

- Senkrecht blättern, zoomen bis 5-fach mit scharfem Nachladen, Doppeltipp zum Zoomen, Seitenzahl, zu Seite springen.
- Menü: Teilen, Drucken, Auf dem Handy speichern. Bei eigenen Scans auch Umbenennen und Löschen. Weitergegeben und gedruckt wird immer die unveränderte Originaldatei.
- Hoch- und Querformat, Position und Zoom überstehen das Drehen. Kamera und Prüfansicht bleiben auf Handys im Hochformat.
- Seiten bleiben auch im Dunkelmodus weiß.

### Fremde PDFs

- clearscan meldet sich bei Android für PDFs an (`ACTION_VIEW`, `application/pdf`, `content:`). „Zurück“ führt in die App, aus der man kam. Ein angefangener Scan wird dabei nicht erwähnt. Dateien, die eine App ohne den Typ PDF übergibt, bleiben außen vor, sonst böte sich clearscan auch für andere Dateien an. [Vorschlag]
- Teilen, Drucken und Kopie speichern gehen auch hier. Eine nötige Zwischenkopie liegt im Cache und wird beim Schließen gelöscht, Reste beim nächsten Start. Wurde sie geteilt, bleibt sie einen Tag liegen, weil Mail- und Cloud-Apps sie oft erst später lesen. [Vorschlag]
- Passwort: abfragen, wo Android es unterstützt. Sonst Meldung mit „In anderer App öffnen“. Das Passwort wird nie gespeichert. Drucken ist bei diesen PDFs aus, mit kurzer Erklärung: Android kann das Passwort nicht an den Druck weitergeben, und eine entschlüsselte Kopie soll nicht entstehen. [Vorschlag]
- „In anderer App öffnen“ zeigt eine Auswahl ohne clearscan, sonst landet man als Standard-App wieder hier.
- Beschädigte oder nicht mehr erreichbare Datei: verständliche Meldung. Bringt eine Datei Androids Darstellung selbst zum Absturz, darf das weder einen angefangenen Scan noch ein laufendes Speichern treffen.
- **Als Standard festlegen:** im Menü der Liste „Scans“ der Punkt „PDFs mit clearscan öffnen“ mit kurzer Anleitung: eine PDF antippen, clearscan und „Immer“ wählen. Ist schon eine andere App Standard, führt ein Knopf in die Einstellungen; dort muss man die Festlegung dieser anderen App aufheben. Ein Einstellungsbildschirm kommt erst mit der Cloud. [Vorschlag]

## Datenschutz

- Die PDFs liegen im privaten App-Speicher, unverschlüsselt über Androids eigene Geräteverschlüsselung hinaus.
- Kein Google-Backup. Beim direkten Umzug von Handy zu Handy ziehen die Scans ab Android 12 mit, der angefangene Scan nicht. [Timo, Freigabe 19.12.] Heute schließt die App beides aus (`allowBackup="false"`, `data_extraction_rules.xml`). Der Umzug muss gezielt für Scans und Liste geöffnet werden; für Android 8 bis 11 braucht es dann eigene Regeln, die alles ausschließen. Ein Test belegt, dass keine Scans ins Google-Backup gelangen.
- Andere Apps bekommen beim Teilen nur Lesezugriff auf die eine Datei.
- Keine Namen, Adressen oder Inhalte in Protokollen.

## Rahmen

- Kotlin, Compose und Material 3 wie bisher, ab Android 8. Kein Dienst von Google, kein `INTERNET`-Recht.
- Englisch und Deutsch. Schriftgröße 200 % und TalkBack funktionieren in Liste und Betrachter.
- Tests auf `emulator-5582` mit der Debug-Version „dev clearscan“.

## Was sich außerhalb der App ändert

Gehört zur Veröffentlichung von 0.2, nicht vorher online stellen:

- **Store-Text:** „clearscan creates PDFs, it does not manage them“ und „SAVE AS PDF“ stimmen dann nicht mehr. Betrachter und Liste kommen dazu, neue Screenshots ebenfalls.
- **Store-Text, neuer Satz:** „Ohne Wasserzeichen, Speichern kostet nichts.“ [Timo, 24.12.2026]
- **Datenschutzerklärung:** Scans bleiben in der App, bis man sie löscht. Die Angaben zur Datensicherheit bleiben gleich, weil nichts das Handy verlässt.
- **Website** nennt „keine Verwaltung der PDFs“ als Grenze und beschreibt den alten Speicherweg.

## Wann es gut ist

- Mit clearscan als Standard öffnet eine PDF aus der Dateien-App von Android und aus einer Test-App, die sie wie ein Mail-Anhang übergibt, direkt auf Seite 1. Gmail und Chrome werden ausprobiert und das Ergebnis festgehalten.
- 300 Seiten lassen sich flüssig blättern, der Speicher läuft nicht über.
- Brief scannen und speichern braucht ab offener App höchstens viermal Tippen.
- App während des Speicherns beendet: kein halber Eintrag in der Liste, der angefangene Scan ist noch da.
- Umbenannt und geteilt: Die Datei kommt mit dem neuen Namen an.
- Passwortgeschützte, beschädigte, leere und nicht mehr erreichbare PDFs ergeben je eine passende Meldung.

## Reihenfolge

1. Betrachter für fremde PDFs, für sich testbar.
2. Ablage und neuer Speicherablauf.
3. Liste „Scans“, Teilen, Kopie speichern, eigene Scans im Betrachter.
4. Filter, Umsortieren, Neu aufnehmen. Wird 0.2 zu groß, lässt sich dieser Schritt verschieben.
5. Prüfung im Emulator, danach testet Timo auf dem Handy.
6. Texte, Datenschutz und Screenshots, dann Version 0.2.

## Dem Entwickler überlassen

Datenbank oder einfache Indexdatei für die Liste, Aufteilung in Activities, Zwischenspeicher für gerenderte Seiten, Gestaltung innerhalb der Skizzen, genaue Texte.
