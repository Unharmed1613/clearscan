# Auto-Auslöser und Zuschnitt – Entwurf und Plan

Stand: 20.12.2026 · freigegeben von Timo am 20.12.2026

## Verhalten

- **Auto-Auslöser:** Schalter „Auto“ in der Kamera, anfangs an, die Wahl bleibt gespeichert. Liegt der Rahmen 1 Sekunde ruhig, löst die App aus; ein Ring um den Auslöser zeigt den Fortschritt. Danach Prüfansicht wie bisher. Erneut erst, wenn das Blatt weg war oder der Rahmen sich deutlich bewegt hat. Nach dem Löschen einer Seite sofort wieder. Nie, während ein Dialog offen ist oder wenn das Blatt am Bildrand abgeschnitten ist. Auslösen von Hand geht immer.
- **Frei (Standard):** Ecken einzeln, Kanten im Ganzen ziehen. Die PDF-Seite hat das Format des Ausschnitts, Papier mit fast genau A4-Form wird eine A4-Seite.
- **DIN A4:** Der Rahmen behält die A4-Form, auch schräg fotografiert. Ecke ziehen ändert die Größe, im Rahmen ziehen verschiebt. Die Seite ist immer A4.
- Wechsel zu A4 und unverändert zurück stellt den freien Ausschnitt wieder her.

## Ansätze

Gewählt: fester A4-Rahmen plus freies Ziehen. Verworfen: nur das Seitenformat umschalten (kein proportionaler Zuschnitt möglich). Löst ab: „A4 ist Standard, Originalformat wird vorgeschlagen“ und „Ausgelöst wird von Hand“ aus dem Entwurf vom 19.12.2026.

## Aufbau

| Datei | Aufgabe |
| --- | --- |
| `core/geometry/AutoShutter.kt` | Entscheidet aus der Folge der Rahmen, wann ausgelöst wird |
| `core/geometry/Sheet.kt` | Größe, Kanten und Lage in der Ebene des Papiers ändern; `Quad.toA4` |
| `Settings.kt` | Gespeicherte Wahl „Auto“ |
| `ui/camera/*`, `ui/edit/*` | Schalter, Ring, Umschalter, Gesten |
