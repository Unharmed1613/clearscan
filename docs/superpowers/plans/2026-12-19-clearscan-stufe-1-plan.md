# clearscan Stufe 1 (Scanner) – Umsetzungsplan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Ziel:** Eine Android-App, die mit laufender Kamera startet, einen Brief erkennt, entzerrt und als A4-PDF speichert, teilt und wieder anzeigt.

**Aufbau:** Die Rechenlogik (Geometrie, PDF, Namen) ist reines Kotlin ohne Android und wird auf dem PC getestet. Die Bildverarbeitung mit OpenCV liegt hinter zwei kleinen Schnittstellen und wird im Emulator getestet. Die Oberfläche arbeitet auf einem Entwurf, der laufend auf der Platte liegt, damit kein Scan verloren geht.

**Technik:** Kotlin 2.4.21, AGP 9.5.3, Gradle 9.9.3, Compose-BOM 2026.12.00, Material3 1.5.0, Room 2.8.5, CameraX 1.7.0, OpenCV 4.14.0 (`org.opencv:opencv`), kotlinx.serialization; nur für Tests PDFBox 3.0.8.

**Spec:** [2026-12-19-clearscan-design.md](../specs/2026-12-19-clearscan-design.md)

## Global Constraints

- Paket und Namespace `eu.clearscan.app`, Debug `eu.clearscan.app.debug`; minSdk 26, targetSdk 37, compileSdk 37.1.
- Kein Googles Dokumentenscanner, kein ML Kit. In Stufe 1 nur AndroidX, OpenCV, kotlinx; Googles Anmeldung für Drive kommt erst mit Stufe 3. Nur eine Fassung der App, keine Build-Flavors.
- OpenCV bleibt auf 4.x; 5.x hat die Module umgebaut und bringt hier keinen Nutzen.
- Einziges Recht in Stufe 1: `CAMERA`. Kein `INTERNET`; das kommt mit Stufe 3.
- ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64`. OpenCV ist groß, das App-Bundle trennt nach ABI.
- Alle Texte in `values/strings.xml` (Englisch) und `values-de/strings.xml`. Code, Kommentare und Commits auf Englisch.
- Hell und dunkel, Hausfarbe `#0f304a`.
- Kein Netzwerk, keine Statistik, keine Bilder oder Namen in Protokollen.
- Geräte: Emulator `emulator-5580`, immer mit `-s` bzw. `ANDROID_SERIAL=emulator-5580`. Timos Handy erst in Task 9 und nur nach Bescheid. Nur die Debug-Version installieren.
- Commit-Autor `Timo Genzen <328656559+Unharmed1613@users.noreply.github.com>` (nur lokal im Repo setzen).
- Noch nicht Teil von Stufe 1: fremde PDFs öffnen, Cloud, Codes, Seitenfunktionen, Einstellungen (das Zahnrad aus der Skizze kommt mit Stufe 3).

## Review Focus

1. Foto im Hochformat mit EXIF-Drehung: Die Seite erscheint aufrecht, die Ecken passen. → Task 5
2. Speicher voll oder App beendet mitten im Speichern: kein halbes PDF in der Liste, der Entwurf bleibt. → Task 7
3. Name mit `/`, leer oder sehr lang: gültiger Dateiname statt Absturz. → Task 3
4. Ecken beim Ziehen überkreuzt: Die letzte gültige Form bleibt stehen. → Task 1 und 6
5. 30 Seiten in einem Scan: kein Speicherüberlauf, Seiten werden einzeln verarbeitet. → Task 7

## MVP zuerst

Die erste Version, die Timo selbst testet, kann nur eins: Dokument scannen und als Datei speichern. [Timo] Alle Tasks unten bleiben gültig, werden aber in zwei Durchgängen gebaut. Durchgang 2 beginnt erst nach Timos Rückmeldung zum MVP.

**Ablauf:** App öffnen → Kamera mit Live-Rahmen → Auslösen → Ecken prüfen → „+ Seite“ oder „Speichern“ → Androids Speichern-Dialog mit vorgeschlagenem Namen → PDF liegt am gewählten Ort → zurück zur Kamera.

| Reihenfolge | Im MVP | Erst in Durchgang 2 |
| --- | --- | --- |
| Task 1 | ganz | – |
| Task 2 | ganz | – |
| Task 4 | ganz | – |
| Task 5 | ganz; die Oberfläche nutzt nur `COLOR` und `A4` | – |
| Task 3 | `ScanName.kt` (nur `defaultName`), `Draft.kt`, `DraftStore.kt` mit ihren Tests; Backup komplett aus | Room, `ScanRepository`, `cleanName`, `uniqueName`, Backup-Regeln |
| Task 6 | Scan-Modus, Kamerazugriff, Ecken ziehen, Drehen, „+ Seite“, Debug-Testbild | Auswahl von Filter und Format, Hinweis „Originalformat“, untere Leiste |
| Task 7 | `SavePdf` (unten), Fortschritt, angefangener Scan nach Neustart | `SaveScan`, Namensbildschirm, Seiten umsortieren, neu aufnehmen |
| Task 8 | – | ganz |
| Task 9 | Debug-Paket mit R8 auf Timos Handy, Timo scannt eigene Briefe und sagt, was stört | Musterbriefe, 20 Fotos, Messung, Kerndateien |

Statt `SaveScan` gibt es im MVP `save/SavePdf.kt`, Test `androidTest/.../save/SavePdfTest.kt`:

```kotlin
sealed interface SavePdfResult { object Done : SavePdfResult; object NoSpace : SavePdfResult; object Failed : SavePdfResult }
class SavePdf(context: Context, draft: DraftStore, renderer: PageRenderer, workDir: File) {
    suspend operator fun invoke(target: Uri, onPage: (done: Int, total: Int) -> Unit): SavePdfResult }

@Test fun writesPagesInOrderAndClearsDraft()
@Test fun failureKeepsDraftAndRemovesTarget()  // second photo file deleted -> Failed, no half PDF at the target
@Test fun thirtyPagesFinish()                  // 30 pages of 12 MP -> Done
```

Erst vollständig in `workDir` schreiben, dann an den gewählten Ort kopieren (`ACTION_CREATE_DOCUMENT`, Typ `application/pdf`, Vorschlag `defaultName` + `.pdf`). Bricht man den Dialog ab, bleibt der Entwurf offen.

**Fertig ist das MVP,** wenn alle Tests seiner Tasks grün sind, der Ablauf im Emulator mit Testbild durchläuft und Timo auf dem Handy einen mehrseitigen Brief als A4-PDF gespeichert hat.

## Dateien

Unter `app/src/main/java/eu/clearscan/app/`:

| Datei | Aufgabe |
| --- | --- |
| `core/geometry/Quad.kt` | Vier Ecken, normiert auf 0..1 |
| `core/geometry/PaperRatio.kt` | Echtes Seitenverhältnis aus dem schrägen Foto |
| `core/geometry/PagePlan.kt` | Papier auf A4 oder Originalformat setzen |
| `core/geometry/QuadSmoother.kt` | Live-Rahmen beruhigen |
| `core/pdf/PdfWriter.kt` | PDF aus fertigen Bildern schreiben |
| `core/name/ScanName.kt` | Namen vorschlagen, säubern, eindeutig machen |
| `draft/Draft.kt`, `draft/DraftStore.kt` | Angefangener Scan auf der Platte |
| `scans/ScanEntity.kt`, `ScanDao.kt`, `AppDatabase.kt`, `ScanRepository.kt` | Gespeicherte Scans |
| `imaging/DocumentDetector.kt`, `OpenCvDocumentDetector.kt` | Ecken finden |
| `imaging/PageRenderer.kt`, `Filters.kt` | Entzerren, Filter, Kodieren |
| `save/SaveScan.kt` | Entwurf → PDF → Liste |
| `ui/camera/`, `ui/edit/`, `ui/save/`, `ui/scans/`, `ui/viewer/`, `ui/theme/` | je Bildschirm ein Screen und ein ViewModel |
| `MainActivity.kt`, `ClearscanApp.kt`, `Graph.kt` | Start, Navigation, Objekte verdrahten |

---

### Task 1: Projekt und Geometrie

**Files:** Create: Gradle-Projekt in `C:\Users\localuser\code\clearscan` nach dem Muster von `C:\Users\localuser\code\clearclock` (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, Wrapper, `.gitignore`, `LICENSE`, eigener Debug-Schlüssel), `Quad.kt`, `PaperRatio.kt`, `PagePlan.kt`, `QuadSmoother.kt`. Test: `app/src/test/java/eu/clearscan/app/core/geometry/*Test.kt`

**Interfaces – Produces:**

```kotlin
data class Corner(val x: Float, val y: Float)            // 0..1 of the upright image
data class Quad(val topLeft: Corner, val topRight: Corner, val bottomRight: Corner, val bottomLeft: Corner) {
    val corners: List<Corner>                            // order as in the constructor
    fun isValid(): Boolean                               // convex, inside 0..1, area >= 0.01
    fun moved(index: Int, to: Corner): Quad              // clamps to 0..1; returns this if the result is invalid
    companion object { val FULL: Quad; fun ordered(points: List<Corner>): Quad }
}
fun paperRatio(quad: Quad, imageWidth: Int, imageHeight: Int): Float   // width / height of the real paper
enum class PageFormat { A4, ORIGINAL }
data class MmRect(val left: Float, val top: Float, val width: Float, val height: Float)
data class PagePlan(val widthMm: Float, val heightMm: Float, val image: MmRect, val suggestOriginal: Boolean)
fun planPage(format: PageFormat, ratio: Float): PagePlan
class QuadSmoother(holdMillis: Long = 300) { fun next(found: Quad?, nowMillis: Long): Quad? }
```

- [ ] **Step 1: Projekt anlegen.** Entwurf und Plan nach `docs/superpowers/specs/` und `docs/superpowers/plans/` ins Repo kopieren. `./gradlew.bat assembleDebug` endet mit `BUILD SUCCESSFUL`.
- [ ] **Step 2: Fehlschlagende Tests schreiben**

```kotlin
@Test fun ordersCornersFromAnyOrder()      // shuffled corners of a tilted quad -> topLeft..bottomLeft
@Test fun crossedDragKeepsLastValidQuad() {
    val q = Quad.FULL; assertEquals(q, q.moved(0, Corner(1f, 1f)))
}
@Test fun frontalA4() = assertEquals(0.707f, paperRatio(projectA4(tiltX = 0f, tiltY = 0f), 3000, 4000), 0.01f)
@Test fun tiltedA4()  = assertEquals(0.707f, paperRatio(projectA4(tiltX = 25f, tiltY = 10f), 3000, 4000), 0.015f)
@Test fun a4PaperFillsPortraitPage() {
    val p = planPage(PageFormat.A4, 0.72f)
    assertEquals(MmRect(0f, 0f, 210f, 297f), p.image); assertFalse(p.suggestOriginal)
}
@Test fun landscapePaperGetsLandscapePage()   // ratio 1.41 -> 297 x 210
@Test fun receiptIsCentredUndistorted() {     // ratio 0.35
    val p = planPage(PageFormat.A4, 0.35f)
    assertEquals(0.35f, p.image.width / p.image.height, 0.001f); assertTrue(p.suggestOriginal)
}
@Test fun usLetterIsNotStretched()            // ratio 0.773 -> suggestOriginal, ratio kept
@Test fun originalHasNoMargins()              // long side 297 mm, image == whole page
@Test fun smootherHoldsShortGapsOnly()        // null after 200 ms -> last quad, after 400 ms -> null
```

`projectA4` ist eine Testhilfe: Lochkamera mit Brennweite `0.6 * Bilddiagonale`, Blatt 210 × 297 mittig, um die beiden Achsen gekippt.

- [ ] **Step 3: Rot sehen.** `./gradlew.bat testDebugUnitTest` → FAIL, Namen unbekannt.
- [ ] **Step 4: Umsetzen.** `planPage`: Weicht `ratio` (bzw. der Kehrwert bei Querformat) höchstens 6 % von 210/297 ab, gilt das Papier als A4 und füllt die Seite; sonst mittig einpassen. `paperRatio` mit angenommener Brennweite, weil sie sich bei Kippung um nur eine Achse nicht aus dem Bild bestimmen lässt:

```
pixel coordinates centred on the image centre, homogeneous (x, y, 1); f = 0.6 * diagonal
m1=TL m2=TR m3=BL m4=BR
k2 = ((m1 x m4) . m3) / ((m2 x m4) . m3);  k3 = ((m1 x m4) . m2) / ((m3 x m4) . m2)
n2 = k2*m2 - m1;  n3 = k3*m3 - m1
ratio = |(n2.x/f, n2.y/f, n2.z)| / |(n3.x/f, n3.y/f, n3.z)|
```

- [ ] **Step 5: Grün sehen.** Gleicher Befehl → PASS.
- [ ] **Step 6: Commit und Repo.** `feat: project setup and page geometry`, dann laut Projektordner-Standard privates Repo: `gh repo create clearscan --private --source . --remote origin --push`.

---

### Task 2: PDF schreiben

**Files:** Create: `core/pdf/PdfWriter.kt`. Test: `core/pdf/PdfWriterTest.kt`

**Interfaces – Consumes:** `PagePlan`, `MmRect`. **Produces:**

```kotlin
sealed interface PageImage { val width: Int; val height: Int
    class Jpeg(val bytes: ByteArray, override val width: Int, override val height: Int, val gray: Boolean) : PageImage
    class Bilevel(val packed: ByteArray, override val width: Int, override val height: Int) : PageImage } // 1 bit, 1 = white, rows padded to bytes
class PdfWriter(out: OutputStream) : Closeable { fun addPage(plan: PagePlan, image: PageImage); override fun close() }
```

- [ ] **Step 1: Fehlschlagende Tests,** Ergebnis jeweils mit PDFBox gelesen:

```kotlin
@Test fun a4PageSize()            // mediaBox 595.28 x 841.89, tolerance 0.1
@Test fun jpegBytesAreUntouched() // raw stream of the image equals the input bytes, filter DCTDecode
@Test fun bilevelRoundTrip()      // 10 x 3 pattern renders with the same black pixels
@Test fun marginsStayWhite()      // receipt plan: rendered corner pixel is white
@Test fun threePagesInOrder()
@Test fun noMetadata()            // documentInformation is empty, no XMP
```

- [ ] **Step 2: Rot sehen,** `./gradlew.bat testDebugUnitTest --tests "*PdfWriterTest"` → FAIL.
- [ ] **Step 3: Umsetzen.** PDF 1.4, jede Seite wird sofort geschrieben und nur ihre Position gemerkt, damit nie mehr als ein Bild im Speicher liegt. `Bilevel` mit `FlateDecode`. Zahlen immer mit `Locale.ROOT`.
- [ ] **Step 4: Grün sehen,** gleicher Befehl → PASS.
- [ ] **Step 5: Commit** `feat: write image pages to PDF`

---

### Task 3: Namen, Entwurf und Scan-Liste speichern

**Files:** Create: `ScanName.kt`, `Draft.kt`, `DraftStore.kt`, `scans/*.kt`, `res/xml/data_extraction_rules.xml`, `res/xml/full_backup_content.xml`. Modify: `AndroidManifest.xml`. Test: `core/name/ScanNameTest.kt`, `draft/DraftStoreTest.kt` (PC), `androidTest/.../ScanRepositoryTest.kt`

**Interfaces – Produces:**

```kotlin
fun defaultName(date: LocalDate, word: String): String          // "2026-12-19 Brief"
fun cleanName(input: String, fallback: String): String
fun uniqueName(wanted: String, taken: Set<String>): String

enum class PageFilter { COLOR, GRAY, BLACK_WHITE, NONE }
@Serializable data class DraftPage(val id: String, val photo: String, val width: Int, val height: Int,
    val quad: Quad, val rotation: Int = 0, val filter: PageFilter = PageFilter.COLOR, val format: PageFormat = PageFormat.A4)
class DraftStore(dir: File) {
    val pages: StateFlow<List<DraftPage>>
    fun newPhotoFile(): File
    suspend fun add(page: DraftPage); suspend fun update(page: DraftPage); suspend fun replace(id: String, page: DraftPage)
    suspend fun move(from: Int, to: Int); suspend fun remove(id: String); suspend fun clear()
    fun photoFile(page: DraftPage): File
}
data class Scan(val id: String, val name: String, val createdAt: Long, val pageCount: Int)
class ScanRepository(dao: ScanDao, dir: File) {
    val scans: Flow<List<Scan>>                                  // newest first
    suspend fun add(name: String, pageCount: Int, pdf: File, thumbnail: File): Scan   // moves both files in, makes the name unique
    suspend fun rename(id: String, name: String): Scan; suspend fun delete(id: String)
    fun pdfFile(id: String): File; fun thumbnailFile(id: String): File
}
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
assertEquals("2026-12-19 Brief (3)", uniqueName("2026-12-19 Brief", setOf("2026-12-19 Brief", "2026-12-19 brief (2)")))
assertEquals("Amt Bescheid", cleanName(" Amt/Bescheid. ", "x"))   // \ / : * ? " < > | and control characters -> one space
assertEquals("x", cleanName("  /  ", "x"))
assertEquals(120, cleanName("a".repeat(500), "x").length)
@Test fun draftSurvivesNewStore()         // second DraftStore on the same dir sees the same pages in order
@Test fun brokenDraftFileGivesEmptyDraft() // garbage draft.json -> empty list, no exception
@Test fun removeDeletesPhoto(); @Test fun replaceDeletesOldPhoto()
@Test fun addMovesFilesAndKeepsNamesUnique(); @Test fun deleteRemovesRowAndFiles()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Entwurf in `filesDir/draft/`, `draft.json` erst als `.tmp` schreiben, dann umbenennen. Scans in `filesDir/scans/<id>.pdf` und `<id>.webp`, Liste in Room. Backup-Regeln: Cloud-Backup schließt alles aus, `device-transfer` nimmt `scans/` und die Datenbank mit; vor Android 12 kein Backup.
- [ ] **Step 4: Grün sehen.** `./gradlew.bat testDebugUnitTest` und `ANDROID_SERIAL=emulator-5580 ./gradlew.bat connectedDebugAndroidTest` → PASS.
- [ ] **Step 5: Commit** `feat: store drafts and scans`

---

### Task 4: Brief erkennen

**Files:** Create: `imaging/DocumentDetector.kt`, `imaging/OpenCvDocumentDetector.kt`. Test: `androidTest/.../imaging/PaperScene.kt` (Testbilder), `OpenCvDocumentDetectorTest.kt`

**Interfaces – Produces:**

```kotlin
class GrayImage(val bytes: ByteArray, val width: Int, val height: Int, val rowStride: Int)
interface DocumentDetector { fun detect(image: GrayImage): Quad? }   // upright image in, normalised corners out
data class PaperScene(val background: Int, val paper: Int = 235, val tiltX: Float, val tiltY: Float, val rotate: Float,
    val shadow: Boolean, val text: Boolean = true) { fun render(width: Int, height: Int): Pair<GrayImage, Quad> }
```

- [ ] **Step 1: Fehlschlagende Tests.** Größter Eckenfehler höchstens 0,015 der langen Bildseite:

```kotlin
@Test fun darkTable()    // background 60; tilts (0,0), (20,0), (15,15); rotate 0 and 8; shadow on and off
@Test fun mediumTable()  // background 130, same cases
@Test fun paperWithoutText(); @Test fun paperWithLogoBox() // inner frame must not win over the sheet
@Test fun emptyTableGivesNull(); @Test fun noiseGivesNull()
@Test fun lightTableIsReported() // background 215: logs the hit rate, does not fail
```

- [ ] **Step 2: Rot sehen.** `ANDROID_SERIAL=emulator-5580 ./gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=eu.clearscan.app.imaging.OpenCvDocumentDetectorTest`
- [ ] **Step 3: Umsetzen.** Auf 640 px lange Seite verkleinern, Gauß 5×5, dann zwei Kandidatenquellen: Canny mit Schwellen aus dem Median plus Dilatation, und Otsu. Konturen → `approxPolyDP` mit 2 % Umfang → nur konvexe Vierecke ab 15 % Bildfläche mit Winkeln von 45° bis 135°. Es gewinnt Fläche mal Anteil der Kanten, die auf Canny-Pixeln liegen. Alle `Mat` freigeben.
- [ ] **Step 4: Grün sehen,** Trefferquote bei hellem Untergrund ins Commit schreiben.
- [ ] **Step 5: Commit** `feat: detect paper edges`

---

### Task 5: Seite entzerren und aufhellen

**Files:** Create: `imaging/PageRenderer.kt`, `imaging/Filters.kt`. Test: `androidTest/.../imaging/PageRendererTest.kt`

**Interfaces – Consumes:** `DraftPage`, `paperRatio`, `planPage`, `PageImage`. **Produces:**

```kotlin
class RenderedPage(val plan: PagePlan, val image: PageImage)
class PageRenderer {
    fun uprightSize(photo: File): Pair<Int, Int>                        // after EXIF rotation
    fun luma(photo: File, longSide: Int = 1280): GrayImage              // upright, for DocumentDetector
    fun render(photo: File, page: DraftPage): RenderedPage              // for the PDF
    fun preview(photo: File, page: DraftPage, longSide: Int): Bitmap    // for screen and thumbnail, incl. white margins
}
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun exifRotatedPhotoIsUpright()     // same scene stored with orientation 6: output text upright, corners match
@Test fun a4At200Dpi()                    // 4000 px photo -> 1654 x 2339 (+-1)
@Test fun smallPhotoIsNotUpscaled()       // 1000 px photo -> output no wider than the paper in the photo
@Test fun colorRemovesShadow()            // shadow scene: median of paper >= 245 in all four quadrants, ink <= 90
@Test fun redStampStaysRed()              // COLOR keeps R - G >= 60 on a red stamp
@Test fun blackWhiteIsBilevel(); @Test fun grayIsOneChannelJpeg()
@Test fun noneKeepsTones()                // paper stays within +-5 of the photo
@Test fun rotationTurnsThePage()          // rotation 90 on portrait A4 -> plan 297 x 210
@Test fun colorPageStaysBelow1MB()        // <= 1_000_000 bytes for a noisy full page
@Test fun outputHasNoExif()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** `warpPerspective` auf die Größe von `plan.image` bei 200 dpi, begrenzt durch die Pixel im Foto. Aufhellen: Bild durch den geschätzten Papierhintergrund teilen (Closing und Median auf verkleinertem Bild, je Farbkanal). Schwarzweiß mit `adaptiveThreshold`. JPEG über `Imgcodecs.imencode`, Qualität 85, bei Überschreitung 75, dann 65. `rotation` wirkt nach dem Entzerren, der `PagePlan` gilt für die gedrehte Seite.
- [ ] **Step 4: Grün sehen.**
- [ ] **Step 5: Commit** `feat: rectify and clean pages`

---

### Task 6: Scan-Modus und Seite prüfen

**Files:** Create: `MainActivity.kt`, `ClearscanApp.kt`, `Graph.kt`, `ui/theme/`, `ui/camera/CameraScreen.kt`, `CameraViewModel.kt`, `ui/camera/FrameOverlay.kt`, `ui/edit/EditScreen.kt`, `EditViewModel.kt`, `ui/edit/CornerEditor.kt`, `src/debug/.../DebugCaptureReceiver.kt`, `strings.xml` (en, de). Test: `StringsTest.kt` (gleiche Schlüssel und Platzhalter in beiden Sprachen), `androidTest/.../EditScreenTest.kt`

**Interfaces – Consumes:** alles aus Task 1, 3, 4, 5. **Produces:**

```kotlin
class CameraViewModel { val frame: StateFlow<Quad?>; fun analyse(image: GrayImage, nowMillis: Long)
    suspend fun photoTaken(photo: File, replaceId: String? = null): String }   // detects on the photo, adds to the draft, returns the page id
@Composable fun CornerEditor(image: ImageBitmap, quad: Quad, onChange: (Quad) -> Unit)
sealed interface Route { Camera(replaceId: String?), Edit(pageId: String), Save, Scans, Viewer(scanId: String) }
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun photoWithoutPaperUsesFullImage()   // photoTaken on an empty table -> quad == Quad.FULL
@Test fun draggingCornerUpdatesQuad(); @Test fun magnifierShowsWhileDragging()
@Test fun receiptShowsOriginalHint()         // plan.suggestOriginal -> hint with button that sets ORIGINAL
@Test fun stringsMatch()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** CameraX mit `Preview`, `ImageAnalysis` (Y-Ebene, nur das neueste Bild) und `ImageCapture` (beste Qualität), alle 4:3, Vorschau `FIT_CENTER`, damit die normierten Ecken direkt auf die Vorschau passen. Blitz aus/an/automatisch. Auslösen → `photoTaken` → Prüfen. Die Prüfansicht zeigt das Foto mit vier Griffen (mindestens 48 dp) und Lupe, dazu Drehen, Filter, Format; „+ Seite“ zurück zur Kamera, „Fertig“ zum Speichern.
  Kamerazugriff: beim ersten Start fragen. Abgelehnt → Erklärung mit Knopf (erneut fragen bzw. App-Einstellungen), „Scans“ bleibt erreichbar. Kamera belegt oder nicht vorhanden → Meldung mit „Erneut versuchen“.
  `DebugCaptureReceiver` (nur Debug) nimmt ein Testbild an, als käme es aus der Kamera. So lässt sich alles ab der Prüfansicht im Emulator testen.
- [ ] **Step 4: Grün sehen** und im Emulator ansehen: erster Start mit Frage, Ablehnen, Prüfansicht mit Testbild, hell und dunkel.
- [ ] **Step 5: Commit** `feat: scan mode and page editing`

---

### Task 7: Mehrere Seiten und Speichern

**Files:** Create: `save/SaveScan.kt`, `ui/save/SaveScreen.kt`, `SaveViewModel.kt`, `ui/edit/PageStrip.kt`. Test: `androidTest/.../save/SaveScanTest.kt`

**Interfaces – Consumes:** `DraftStore`, `PageRenderer`, `PdfWriter`, `ScanRepository`, `cleanName`. **Produces:**

```kotlin
sealed interface SaveResult { class Done(val scan: Scan) : SaveResult; object NoSpace : SaveResult; object Failed : SaveResult }
class SaveScan(draft: DraftStore, renderer: PageRenderer, scans: ScanRepository, workDir: File) {
    suspend operator fun invoke(name: String, onPage: (done: Int, total: Int) -> Unit): SaveResult }
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun savesPagesInDraftOrderAndClearsDraft()
@Test fun failureKeepsDraftAndLeavesNoScan()  // second photo file deleted -> Failed, draft intact, workDir empty, list empty
@Test fun thirtyPagesFinish()                 // 30 pages of 12 MP, Done, pageCount 30
@Test fun doubleTapSavesOnce()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Seite für Seite rendern und schreiben, in `workDir`, erst zum Schluss in die Liste verschieben, danach den Entwurf leeren. Reste in `workDir` beim Start löschen. Namensfeld mit Vorschlag aus `defaultName`, Fortschritt „Seite 2 von 5“. Seitenleiste: umsortieren, neu aufnehmen (`replace`), löschen mit „Rückgängig“.
  Entwurf beim Start vorhanden → Dialog „Angefangenen Scan weiterführen?“ mit „Weitermachen“ und „Verwerfen“; nur nach einem Neustart der App, nicht beim Wechsel zwischen den Bereichen.
- [ ] **Step 4: Grün sehen,** dann im Emulator: zwei Seiten, App per `adb -s emulator-5580 shell am force-stop eu.clearscan.app.debug` beenden, neu öffnen, weitermachen, speichern.
- [ ] **Step 5: Commit** `feat: save multi-page scans`

---

### Task 8: Scans ansehen, teilen, speichern

**Files:** Create: `ui/scans/ScansScreen.kt`, `ScansViewModel.kt`, `ui/viewer/ViewerScreen.kt`, `ui/viewer/PdfPages.kt`, `scans/ScanExport.kt`, `res/xml/file_paths.xml`. Test: `androidTest/.../ScanExportTest.kt`, `PdfPagesTest.kt`, `ScansScreenTest.kt`

**Interfaces – Consumes:** `ScanRepository`. **Produces** (`PdfPages` nutzt Stufe 2 für fremde PDFs weiter):

```kotlin
class PdfPages(descriptor: ParcelFileDescriptor) : Closeable { val count: Int
    fun size(index: Int): Pair<Int, Int>; suspend fun render(index: Int, widthPx: Int): Bitmap }
class ScanExport(context: Context, scans: ScanRepository) {
    fun shareIntent(scan: Scan): Intent                          // application/pdf, file name "<name>.pdf"
    suspend fun copyTo(scan: Scan, target: Uri): Boolean }
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun sharedFileHasScanNameAndSameBytes(); @Test fun copyToWritesSameBytes()
@Test fun rendersFromSeveralCoroutines()     // PdfRenderer is not thread safe: calls are serialised
@Test fun savedScanIsFirstWithShareAndSaveButtons()
@Test fun deleteAsksFirst(); @Test fun emptyListLeadsToScanMode()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Liste mit Vorschaubild, Name, Datum, Seitenzahl; Menü: Teilen, Auf dem Handy speichern (`ACTION_CREATE_DOCUMENT`), Umbenennen, Löschen. Nach dem Speichern landet man hier, der neue Scan steht oben mit „Teilen“ und „Auf dem Handy speichern“. Einmaliger Hinweis: Scans liegen nur auf diesem Handy und verschwinden beim Deinstallieren. Betrachter: senkrecht blättern, zoomen bis 5-fach mit scharfem Nachladen, Seitenzahl.
- [ ] **Step 4: Grün sehen** und im Emulator durchspielen; Schriftgröße 200 % und TalkBack-Beschriftungen prüfen, Einstellungen danach zurückstellen.
- [ ] **Step 5: Commit** `feat: scan list, viewer and sharing`

---

### Task 9: Abnahme mit echten Briefen

**Files:** Create: `tools/sample-letters/` (Skript und PDF mit 5 erfundenen Briefen), `androidTest/.../RealPhotoTest.kt`, Kerndateien im Projektordner nach `01 Vorlagen/app` (`clearscan.md`, `-changelog.md`, `-entscheidungen.md`, `-funktionen.md`)

- [ ] **Step 1: Musterbriefe** als A4-PDF: dichter Text, Tabelle mit Logo, wenig Text, farbiger Kopf, Querformat.
- [ ] **Step 2: Release-Build** mit Debug-Paketnamen bauen (R8 an, damit die Geschwindigkeit stimmt), Regeln für OpenCV prüfen, im Emulator starten.
- [ ] **Step 3: Timo Bescheid geben:** Wireless Debugging an, App installieren, Briefe ausdrucken und 20 Fotos machen: je 7 auf dunklem und mittlerem, 6 auf hellem Untergrund. Anleitung in einfachen Worten.
- [ ] **Step 4: Messen.** `RealPhotoTest` vergleicht die Erkennung mit von Hand gesetzten Ecken (Fehler höchstens 0,02). Dunkel und mittel zusammen mindestens 13 von 14. Hell: Quote festhalten und Timo vorlegen, ob Weg C nötig ist. Live-Erkennung mindestens 10 je Sekunde auf Timos Handy, höchstens 4 Tipper bis zum PDF.
- [ ] **Step 5: PDFs prüfen:** In Adobe Reader und im Browser wird A4 angezeigt.
- [ ] **Step 6: Werte nachstellen,** falls ein Ziel verfehlt ist, und Task 4 und 5 erneut laufen lassen. Fotos nur ins Repo, wenn außer den Musterbriefen nichts zu sehen ist.
- [ ] **Step 7: Kerndateien schreiben, Commit** `test: real photo acceptance`, pushen.
