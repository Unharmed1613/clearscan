# clearscan Stufe 2 (Betrachter und Liste) – Umsetzungsplan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Ziel:** clearscan zeigt PDFs aus anderen Apps an, behält eigene Scans in einer Liste und kann vor dem Speichern Filter setzen, Seiten umsortieren und neu aufnehmen.

**Aufbau:** Der Betrachter läuft in einem eigenen Prozess (`:viewer`), damit eine PDF, die Androids Darstellung zum Absturz bringt, keinen Scan trifft. Jeder Scan ist ein eigener Ordner mit PDF, Vorschaubild und Angaben; es gibt keine gemeinsame Indexdatei, deshalb kommen sich die beiden Prozesse nicht in die Quere. Rechenlogik (Seitenlage, Namen, Ablage) ist reines Kotlin und wird auf dem PC getestet.

**Technik:** wie bisher (Kotlin, Compose, Material 3, kotlinx.serialization, OpenCV), dazu Androids `PdfRenderer`, `PrintManager` und `FileProvider`. Keine neue Bibliothek.

**Spec:** [2026-12-24-clearscan-stufe-2-design.md](../specs/2026-12-24-clearscan-stufe-2-design.md)

## Global Constraints

- Repo `C:\Users\localuser\code\clearscan`, Zweig `stufe-2` von `main`. Commits lokal, kein Push ohne Zusage.
- minSdk 26, targetSdk 37. Einziges Recht bleibt `CAMERA`, kein `INTERNET`. `ManifestTest` bleibt grün.
- Code im Prozess `:viewer` benutzt **nie** `context.graph`: `Graph` räumt beim Start den Arbeitsordner auf und `DraftStore` löscht unbenutzte Fotos. Beides würde einen laufenden Scan zerstören.
- Im Hauptprozess kein `PdfRenderer`.
- Alle Texte in `values` (Englisch) und `values-de`; `StringsTest` prüft beide. Code, Kommentare und Commits auf Englisch.
- Hell und dunkel, PDF-Seiten immer weiß. Schriftgröße 200 % und TalkBack.
- Keine Namen, Adressen oder Inhalte in Protokollen. Passwörter nur im Arbeitsspeicher.
- Geräte: nur `emulator-5582`, immer mit `-s` bzw. `ANDROID_SERIAL=emulator-5582`, nur die Debug-Version. Vor dem Tippen prüfen, welche App vorn ist.
- PC-Tests: `./gradlew.bat testDebugUnitTest`. Gerätetests: `ANDROID_SERIAL=emulator-5582 ./gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=<Klasse>`. „Rot“ und „Grün“ unten meinen diese Befehle für die genannten Testklassen.

## Review Focus

1. PDF öffnen, während die App gerade einen Scan speichert: Speichern und Entwurf bleiben unberührt. → Task 3
2. PDF mit gemischten Formaten oder riesiger Seite (A0-Plan): richtige Proportionen, kein Speicherüberlauf. → Task 1
3. Fremde Datei ohne Namen, ohne Endung oder mit `/` im Namen: Teilen und Speichern liefern trotzdem einen gültigen Namen mit `.pdf`. → Task 3
4. „Auf dem Handy speichern“ auf eine ältere Datei scheitert beim Öffnen: Die ältere Datei bleibt unversehrt. → Task 3
5. Seite neu aufnehmen, dann „Rückgängig“: kein Rückfall auf das gelöschte alte Foto. → Task 9

## Dateien

Unter `app/src/main/java/eu/clearscan/app/`:

| Datei | Aufgabe |
| --- | --- |
| `viewer/PdfPages.kt` | PDF öffnen, Seitengrößen, Seiten und Ausschnitte rendern |
| `viewer/PdfSource.kt` | Woher die PDF kommt (fremde Adresse oder eigener Scan), Zwischenkopien |
| `viewer/ViewerActivity.kt`, `OpenPdfActivity.kt` | Eigene Scans (nicht exportiert) und fremde PDFs (exportiert) |
| `viewer/ViewerViewModel.kt`, `ViewerScreen.kt`, `ViewerDialogs.kt` | Zustand, Darstellung, Passwort und Seitensprung |
| `viewer/PdfPrint.kt` | Originaldatei an Androids Druckdienst geben |
| `core/viewer/PageLayout.kt` | Lage der Seiten, Zoom, sichtbarer Bereich (reines Kotlin) |
| `share/PdfShare.kt`, `share/PdfExport.kt` | Teilen, andere App, Kopie am gewählten Ort |
| `scans/Scan.kt`, `scans/ScanStore.kt` | Ablage der Scans (reines Kotlin) |
| `save/SaveScan.kt`, `ui/save/SaveDialog.kt` | Entwurf → Scan, Namensfeld; ersetzt `SavePdf.kt` |
| `ui/scans/ScansScreen.kt`, `ScansViewModel.kt`, `DefaultAppHelp.kt` | Liste und Anleitung zur Standard-App |
| `ui/edit/FilterSheet.kt`, `PagesSheet.kt` | Filter und Reihenfolge |

---

### Task 1: PDF öffnen und Seiten rendern

**Files:** Create: `viewer/PdfPages.kt`; `androidTest/.../viewer/PdfPagesTest.kt`, `androidTest/.../TestPdf.kt`, `androidTest/assets/{three,password,broken,empty}.pdf`. Copy: Entwurf und Plan nach `docs/superpowers/specs|plans/` (Verweis auf den App-Vergleich dort weglassen, das Repo ist öffentlich).

**Interfaces – Produces:**

```kotlin
data class PageSize(val width: Int, val height: Int)               // points
sealed class PdfProblem : Exception() { class Password(val supported: Boolean) : PdfProblem(); class Damaged : PdfProblem() }
class PdfPages private constructor(...) : Closeable {
    val count: Int
    suspend fun size(index: Int): PageSize
    /** The page [widthPx] wide, or only [region] of it. White background. */
    suspend fun render(index: Int, widthPx: Int, region: IntRect? = null): Bitmap
    companion object { suspend fun open(file: ParcelFileDescriptor, password: String? = null): PdfPages }  // throws PdfProblem, closes [file] on failure
}
fun testPdf(file: File, vararg pages: PagePlan)                    // TestPdf.kt, built on PdfWriter
```

- [ ] **Step 1: Testdateien.** Einmalig mit PDFBox in einem Wegwerf-JVM-Test erzeugen: `three.pdf` (3 Seiten A4 mit Text „Page 1“ bis „Page 3“), `password.pdf` (AES-128, Nutzerpasswort `test`), `broken.pdf` (erste 200 Byte von `three.pdf`), `empty.pdf` (0 Byte).
- [ ] **Step 2: Fehlschlagende Tests**

```kotlin
@Test fun countsAndMeasuresMixedPages()      // A4 portrait, A4 landscape, 80 x 200 mm -> 3 sizes with matching ratio (+-1 %)
@Test fun rendersFromSeveralCoroutines()     // 20 parallel render calls over 3 pages, no exception
@Test fun regionMatchesTheWholePage()        // region (100,100,200,200) at width 800 equals that crop of the full render (+-2 per channel)
@Test fun hugePageStaysBounded()             // 841 x 1189 mm, widthPx 20_000 -> bitmap has at most 16 million pixels
@Test fun brokenAndEmptyAreDamaged()         // both -> PdfProblem.Damaged
@Test fun passwordIsAskedFor()               // no password -> PdfProblem.Password(supported = SDK_INT >= 35)
@Test fun rightPasswordOpens(); @Test fun wrongPasswordAsksAgain()   // assumeTrue(SDK_INT >= 35)
```

- [ ] **Step 3: Rot sehen.**
- [ ] **Step 4: Umsetzen.** `PdfRenderer` ist nicht threadsicher: ein `Mutex` um jeden Zugriff, `close()` wartet darauf. Ab API 35 mit `LoadParams.Builder().setPassword`. `SecurityException` → `Password`, `IOException`, `IllegalStateException` und 0 Seiten → `Damaged`. Über 16 Mio. Pixel wird die ganze Seite verkleinert gerendert; Ausschnitte sind nie größer als angefordert.
- [ ] **Step 5: Grün sehen.**
- [ ] **Step 6: Commit** `feat: open and render PDF files`

---

### Task 2: Blättern und Zoomen

**Files:** Create: `core/viewer/PageLayout.kt`, `viewer/ViewerScreen.kt`, `viewer/ViewerDialogs.kt`. Test: `test/.../core/viewer/PageLayoutTest.kt`, `androidTest/.../viewer/ViewerScreenTest.kt`

**Interfaces – Consumes:** `PageSize`, `PdfPages`. **Produces:**

```kotlin
data class ViewerTransform(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f)  // top left of the window in zoomed content pixels
data class ViewerAnchor(val page: Int, val fraction: Float, val xFraction: Float, val zoom: Float)  // the centre of the window
class PageLayout(sizes: List<PageSize>, windowWidth: Int, windowHeight: Int, gap: Int) {
    fun clamp(t: ViewerTransform): ViewerTransform
    fun zoomBy(t: ViewerTransform, factor: Float, focusX: Float, focusY: Float): ViewerTransform  // zoom 1..5
    fun visible(t: ViewerTransform): IntRange
    fun bounds(index: Int, t: ViewerTransform): PageBounds         // left, top, width, height in the window
    fun currentPage(t: ViewerTransform): Int                       // the page at the centre
    fun toPage(index: Int, t: ViewerTransform): ViewerTransform
    fun anchor(t: ViewerTransform): ViewerAnchor
    fun restore(anchor: ViewerAnchor): ViewerTransform
}
class ViewerActions(val back: () -> Unit = {}, val share: () -> Unit = {}, val print: () -> Unit = {}, val export: () -> Unit = {},
    val rename: (() -> Unit)? = null, val delete: (() -> Unit)? = null)   // null hides the entry
@Composable fun ViewerScreen(name: String, pages: PdfPages, sizes: List<PageSize>, canPrint: Boolean, actions: ViewerActions)
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun zoomKeepsThePointUnderTheFingers()   // content point at the focus is the same before and after (+-0.5 px)
@Test fun zoomStaysBetween1And5()
@Test fun firstAndLastPageCannotLeaveTheWindow(); @Test fun shortDocumentIsCentred()
@Test fun onlyAFewPagesAreVisible()            // 300 A4 pages at zoom 1 in 1080 x 2200 -> at most 3 indices anywhere
@Test fun positionSurvivesRotation()           // anchor from 1080 x 2200, restore in 2200 x 1080 -> same page, fraction +-0.01, same zoom
// ViewerScreenTest
@Test fun showsPageNumberAndJumps()            // jump to 3 -> "3 / 3" is displayed
@Test fun jumpOutsideTheDocumentIsRefused()    // 0, 4 and empty keep the button disabled
@Test fun printEntryExplainsProtectedFiles()   // canPrint false -> text shown, print not called
@Test fun entriesForOwnScansAreHiddenForOthers()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Ein eigenes Layout zeichnet nur `visible` plus je eine Seite davor und dahinter. Grundbild je Seite in Fensterbreite, `LruCache` mit höchstens 1/8 des App-Speichers; 150 ms nach der letzten Bewegung wird bei Zoom > 1 der sichtbare Ausschnitt scharf nachgeladen, veraltete Aufträge werden abgebrochen. Gesten: Ziehen mit Ausrollen, zwei Finger, Doppeltipp wechselt zwischen 1-fach und 2,5-fach. Tippen auf „3 / 12“ öffnet den Seitensprung. Position als `ViewerAnchor` in `rememberSaveable`. Für TalkBack: `verticalScrollAxisRange`, `scrollBy` und je Seite „Seite 3 von 12“. Lässt sich eine einzelne Seite nicht rendern, steht dort „Diese Seite lässt sich nicht anzeigen“.
- [ ] **Step 4: Grün sehen.**
- [ ] **Step 5: Commit** `feat: scroll and zoom through PDF pages`

---

### Task 3: PDFs aus anderen Apps

**Files:** Create: `viewer/PdfSource.kt`, `ViewerViewModel.kt`, `ViewerActivity.kt`, `OpenPdfActivity.kt`, `PdfPrint.kt`, `share/PdfShare.kt`, `share/PdfExport.kt`, `core/name/FileName.kt`, `res/xml/file_paths.xml`. Modify: `AndroidManifest.xml`, `ClearscanApp.kt`. Test: `test/.../core/name/FileNameTest.kt`, `androidTest/.../share/PdfExportTest.kt`, `PdfShareTest.kt`, `viewer/OpenPdfActivityTest.kt`, `androidTest/java/.../TestPdfProvider.java`, `androidTest/AndroidManifest.xml`

**Interfaces – Consumes:** `PdfPages`, `ViewerScreen`. **Produces:**

```kotlin
fun cleanName(input: String, fallback: String): String             // \ / : * ? " < > | and control characters -> one space, trimmed, no trailing dot, max 120
fun pdfFileName(displayName: String?, fallback: String): String    // always ends in exactly one ".pdf"
interface PdfSource { val name: String                             // without ".pdf"
    suspend fun descriptor(): ParcelFileDescriptor                 // seekable
    fun stream(): InputStream
    suspend fun shareable(): Uri }                                 // from our FileProvider
class ForeignPdf(context: Context, uri: Uri) : PdfSource
class PdfExport(context: Context) { suspend fun copy(source: PdfSource, target: Uri): ExportResult }   // enum DONE, NO_SPACE, FAILED
fun shareIntent(uri: Uri): Intent; fun otherAppIntent(context: Context, uri: Uri): Intent
sealed interface ViewerState { object Loading; class Password(val wrong: Boolean); class Ready(val pages: PdfPages, val sizes: List<PageSize>, val protected: Boolean)
    class Failed(val reason: Reason) }                             // enum Reason { DAMAGED, GONE, PASSWORD_UNSUPPORTED, NO_SPACE }
open class ViewerActivity : ComponentActivity() { protected open fun source(): PdfSource? }
```

- [ ] **Step 1: Test-Provider.** `TestPdfProvider` in **Java** (im Test-Paket fehlt die Kotlin-Bibliothek), exportiert, liefert die Dateien aus Task 1 unter `content://eu.clearscan.app.test.pdf/<file|pipe|gone>/<datei>`: seekbar, als Pipe, oder `FileNotFoundException`.
- [ ] **Step 2: Fehlschlagende Tests**

```kotlin
assertEquals("Amt Bescheid", cleanName(" Amt/Bescheid. ", "x")); assertEquals("x", cleanName("  /  ", "x")); assertEquals(120, cleanName("a".repeat(500), "x").length)
assertEquals("Rechnung.pdf", pdfFileName("Rechnung.PDF", "x")); assertEquals("Rechnung.pdf", pdfFileName("Rechnung", "x")); assertEquals("x.pdf", pdfFileName(null, "x"))
// PdfExportTest
@Test fun copyHasTheSameBytes(); @Test fun olderLongerFileIsReplacedCompletely()
@Test fun failureRemovesOnlyAFileWeCreated()   // empty target deleted; older document that cannot be opened still has its bytes
// PdfShareTest
@Test fun sharedFileHasNameAndBytes()          // OpenableColumns.DISPLAY_NAME "Brief.pdf", type application/pdf, read grant only
@Test fun otherAppLeavesOutClearscan()         // EXTRA_EXCLUDE_COMPONENTS contains OpenPdfActivity
@Test fun sharedCopiesLiveForADay()            // 25 h old removed, 23 h old kept
// OpenPdfActivityTest: starts the real activity, looks at it through UiAutomation
@Test fun opensOnPageOne()                     // file and pipe -> "1 / 3" within 5 s
@Test fun missingFileIsExplained(); @Test fun brokenFileIsExplained()
@Test fun openingLeavesASaveInProgressAlone()  // marker files in noBackupFilesDir/save and filesDir/draft still exist afterwards
```

- [ ] **Step 3: Rot sehen.**
- [ ] **Step 4: Manifest.** `ViewerActivity`: `exported=false`, `process=":viewer"`. `OpenPdfActivity`: `exported=true`, `process=":viewer"`, `taskAffinity=""` (sonst landet „Zurück“ bei clearscans Kamera), Filter `VIEW`, `DEFAULT`, `scheme=content`, `mimeType=application/pdf`. Beide ohne feste Ausrichtung. `FileProvider` mit `${applicationId}.files`, Pfade `files/scans/` und `cache/shared/`.
- [ ] **Step 5: Umsetzen.** Seekbare Dateien direkt öffnen, sonst nach `cacheDir/view/<uuid>.pdf` kopieren und beim Schließen löschen. Teilen und „In anderer App öffnen“ legen eine Kopie unter `cacheDir/shared/<uuid>/` an. `ClearscanApp.onCreate` räumt nur im Prozess `:viewer` auf: `view/` ganz, `shared/` ab 24 Stunden. `OpenPdfActivity` nimmt nur `content:`-Adressen und keine Extras. `ViewerViewModel` hält `PdfPages` über das Drehen und schließt es in `onCleared`; die Größen aller Seiten werden im Hintergrund gelesen, bis dahin gilt die Größe der ersten. Drucken über `PrintDocumentAdapter`, der die Originalbytes schreibt; aus, sobald ein Passwort nötig war. Kopie speichern mit `CreateDocument("application/pdf")`, öffnen mit `"wt"`; die Regeln zum Schutz älterer Dateien aus `SavePdf.kt` übernehmen.
- [ ] **Step 6: Grün sehen.**
- [ ] **Step 7: Im Emulator ansehen:** PDF aus der Dateien-App, Zurück, Drehen, Dunkelmodus, `password.pdf` falsch und richtig, Druckvorschau.
- [ ] **Step 8: Commit** `feat: open PDFs from other apps`

---

### Task 4: Ablage für Scans

**Files:** Create: `scans/Scan.kt`, `scans/ScanStore.kt`, `res/xml/backup_rules.xml`. Modify: `core/name/ScanName.kt`, `res/xml/data_extraction_rules.xml`, `AndroidManifest.xml`. Test: `test/.../scans/ScanStoreTest.kt`, `core/name/ScanNameTest.kt`, `BackupRulesTest.kt`

**Interfaces – Consumes:** `cleanName`. **Produces:**

```kotlin
data class Scan(val id: String, val name: String, val createdAt: Long, val pageCount: Int)   // pageCount 0: unknown
fun uniqueName(wanted: String, taken: Collection<String>): String  // ignores case
class ScanStore(dir: File) {
    val scans: StateFlow<List<Scan>>                               // newest first
    suspend fun refresh()
    suspend fun add(work: File, name: String, createdAt: Long, pageCount: Int): Scan   // work holds scan.pdf and thumb.jpg, moved as a whole
    suspend fun rename(id: String, name: String): Scan?; suspend fun delete(id: String)
    fun find(id: String): Scan?; fun pdf(id: String): File; fun thumbnail(id: String): File
    suspend fun removeLeftovers()                                  // folders without scan.pdf; main process only
}
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
assertEquals("2026-12-19 Brief (3)", uniqueName("2026-12-19 Brief", listOf("2026-12-19 Brief", "2026-12-19 brief (2)")))
@Test fun addedScanIsFirstAndSurvivesANewStore(); @Test fun addMovesTheFolderAndMakesTheNameUnique()
@Test fun renameKeepsItsOwnName()              // rename to the same name -> no " (2)"
@Test fun renameToOnlySymbolsKeepsTheOldName()
@Test fun changesOfAnotherStoreAppearAfterRefresh()   // two stores on one dir, as in the two processes
@Test fun damagedInfoStillListsThePdf()        // garbage info.json -> name "Scan", pageCount 0, date of the file
@Test fun deletedScanIsGone(); @Test fun idsThatAreNoUuidAreRefused()   // find("../draft") == null
// BackupRulesTest reads the XML files
@Test fun cloudBackupExcludesEverything(); @Test fun transferTakesOnlyScans(); @Test fun oldAndroidBacksUpNothing()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** `filesDir/scans/<uuid>/` mit `scan.pdf`, `thumb.jpg`, `info.json`. `info.json` entsteht im Arbeitsordner, dann wird der ganze Ordner mit `ATOMIC_MOVE` verschoben: Ein halber Eintrag ist nicht möglich. Änderungen an `info.json` über Temp-Datei wie in `DraftStore`. Löschen beginnt mit `scan.pdf`.
  Manifest: `allowBackup="true"`, `fullBackupContent="@xml/backup_rules"` (alles ausgeschlossen, Android 8 bis 11), `cloud-backup` schließt weiter alles aus, `device-transfer` enthält nur `<include domain="file" path="scans/" />`.
- [ ] **Step 4: Grün sehen.**
- [ ] **Step 5: Backup am Emulator belegen.** Bisherigen Transport mit `bmgr list transports` notieren, auf `com.android.localtransport/.LocalTransport` stellen, `bmgr backupnow eu.clearscan.app.debug` und im Log prüfen, dass keine Datei gesichert wurde. Danach `bmgr wipe` für dieses Paket und den alten Transport wieder einstellen. Keine anderen Pakete sichern.
- [ ] **Step 6: Commit** `feat: keep scans in the app`

---

### Task 5: Entwurf als Scan speichern

**Files:** Create: `save/SaveScan.kt`, `ui/save/SaveDialog.kt`. Test: `androidTest/.../save/SaveScanTest.kt`, `ui/SaveDialogTest.kt`

**Interfaces – Consumes:** `DraftStore`, `PageRenderer`, `PdfWriter`, `ScanStore`. **Produces:**

```kotlin
sealed interface SaveResult { data class Done(val scan: Scan) : SaveResult; data object NoSpace : SaveResult; data object Failed : SaveResult }
class SaveScan(draft: DraftStore, renderer: PageRenderer, scans: ScanStore, workDir: File) {
    suspend operator fun invoke(name: String, onPage: (done: Int, total: Int) -> Unit): SaveResult
    suspend fun removeLeftovers() }
@Composable fun SaveDialog(suggestion: String, onSave: (String) -> Unit, onDismiss: () -> Unit)   // an empty field saves the suggestion
```

- [ ] **Step 1: Fehlschlagende Tests.** Aus `SavePdfTest` übernehmen: Reihenfolge, 30 Seiten zu 12 MP, während des Speicherns ergänzte Seite bleibt, Entwurf nicht löschbar zählt trotzdem als gespeichert. Neu:

```kotlin
@Test fun failureKeepsDraftAndLeavesNoScan()   // second photo deleted -> Failed, 2 draft pages, no scan, workDir empty
@Test fun thumbnailShowsTheFirstPage()         // long side 320 px
@Test fun killedSaveLeavesNothing()            // half folder in workDir, removeLeftovers() -> no scan, workDir empty, draft intact
@Test fun emptyNameUsesTheSuggestion()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Arbeitsordner bleibt `noBackupFilesDir/save`, darin je Speichern ein Ordner. Vorschaubild mit `PageRenderer.preview`. `NoSpace` wie in `SavePdf` erkennen.
- [ ] **Step 4: Grün sehen.**
- [ ] **Step 5: Commit** `feat: save the draft as a scan`

---

### Task 6: Liste „Scans“ und neuer Ablauf

**Files:** Create: `ui/scans/ScansScreen.kt`, `ScansViewModel.kt`. Modify: `MainActivity.kt`, `Graph.kt`, `Settings.kt`, `ui/edit/EditScreen.kt`, `EditViewModel.kt`, `ui/camera/CameraScreen.kt`. Delete: `save/SavePdf.kt`, `SavePdfTest.kt`, `viewPdf`, Texte `open_pdf`, `no_viewer`. Test: `androidTest/.../ui/ScansScreenTest.kt`, `EditViewModelTest.kt` anpassen

**Interfaces – Consumes:** `ScanStore`, `SaveScan`, `SaveDialog`, `PdfExport`, `shareIntent`. **Produces:**

```kotlin
class StoredPdf(context: Context, store: ScanStore, scan: Scan) : PdfSource   // in viewer/PdfSource.kt, shared through FileProvider with displayName "<name>.pdf"
fun viewScan(context: Context, id: String): Intent                 // ViewerActivity, extra "scan"
class ScansActions(val open: (Scan) -> Unit = {}, val share: (Scan) -> Unit = {}, val export: (Scan) -> Unit = {}, val rename: (Scan, String) -> Unit = { _, _ -> },
    val delete: (Scan) -> Unit = {}, val scan: () -> Unit = {}, val hintSeen: () -> Unit = {}, val defaultApp: () -> Unit = {})
@Composable fun ScansScreen(scans: List<Scan>, justSaved: String?, showHint: Boolean, thumbnail: suspend (Scan) -> ImageBitmap?, actions: ScansActions)
var Settings.localHintSeen: Boolean                                // member, default false
fun EditViewModel.save(name: String)                               // member; Message gets scanId: String? instead of pdf
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun savedScanOffersShareAndExport()      // buttons only at justSaved
@Test fun deleteAsksFirst(); @Test fun renameStartsWithTheOldName()
@Test fun emptyListLeadsToTheCamera(); @Test fun hintDisappearsForGood()
@Test fun unknownPageCountIsLeftOut()
@Test fun sharedScanHasItsNewName()            // rename, share -> DISPLAY_NAME "<new>.pdf", same bytes
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Untere Leiste mit „Scannen“ und „Scans“ in Kamera und Liste, nicht in der Prüfansicht. „PDF speichern“ öffnet `SaveDialog` mit `defaultName`; nach `Done` erscheint die Liste mit `justSaved`. Zurück: Liste → Kamera → App verlassen. Beim ersten Start bleibt die Kamera vorn. `ScansViewModel` ruft `refresh()` bei jedem `ON_RESUME`, weil der Betrachter im anderen Prozess umbenennen und löschen kann. Die Liste ist ohne Kamerazugriff erreichbar. `Graph` ruft beim Start `SaveScan.removeLeftovers()` und `ScanStore.removeLeftovers()`.
  Löschdialog: „‚Name‘ löschen? Der Scan wird von diesem Handy entfernt.“ Hinweis: „Deine Scans liegen nur auf diesem Handy. Wenn du clearscan deinstallierst, werden sie gelöscht.“
- [ ] **Step 4: Grün sehen,** alle Tests laufen lassen.
- [ ] **Step 5: Im Emulator durchspielen** mit `DebugCaptureReceiver`: zwei Seiten, speichern, teilen, exportieren; dann speichern und dabei `am force-stop`, neu öffnen: kein halber Eintrag, Entwurf da.
- [ ] **Step 6: Commit** `feat: list of scans`

---

### Task 7: Eigene Scans im Betrachter, Standard-App

**Files:** Create: `ui/scans/DefaultAppHelp.kt`. Modify: `viewer/ViewerActivity.kt`, `ViewerViewModel.kt`, `ui/scans/ScansScreen.kt`, `AndroidManifest.xml`. Test: `androidTest/.../viewer/ViewerActivityTest.kt`, `ui/DefaultAppHelpTest.kt`

**Interfaces – Consumes:** `StoredPdf`, `viewScan`, `ScanStore`. **Produces:**

```kotlin
sealed interface DefaultPdfApp { data object None : DefaultPdfApp; data object Clearscan : DefaultPdfApp; data class Other(val label: String, val packageName: String) : DefaultPdfApp }
fun defaultPdfApp(context: Context): DefaultPdfApp
@Composable fun DefaultAppHelp(current: DefaultPdfApp, openSettings: (packageName: String) -> Unit, onDismiss: () -> Unit)
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun ownScanOpensWithItsName(); @Test fun unknownScanIsExplained()   // reason GONE
@Test fun renameInTheViewerReachesTheList()    // after refresh()
@Test fun helpNamesTheOtherAppAndOffersSettings(); @Test fun helpSaysWhenClearscanIsTheDefault()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** `ViewerActivity` erzeugt für den Scan einen eigenen `ScanStore(filesDir/scans)`. Löschen schließt den Betrachter. `defaultPdfApp` über `resolveActivity` mit `MATCH_DEFAULT_ONLY`; Paket `android` bedeutet keine Festlegung. Dafür im Manifest `<queries>` mit genau diesem Intent. Knopf öffnet `ACTION_APPLICATION_DETAILS_SETTINGS` der anderen App. Punkt „PDFs mit clearscan öffnen“ im Menü der Liste.
- [ ] **Step 4: Grün sehen** und im Emulator clearscan als Standard setzen, PDF öffnen, danach die Festlegung wieder aufheben.
- [ ] **Step 5: Commit** `feat: view own scans and explain the default app`

---

### Task 8: Filter wählen

**Files:** Create: `ui/edit/FilterSheet.kt`. Modify: `ui/edit/EditScreen.kt`, `EditViewModel.kt`. Test: `EditViewModelTest.kt`, `EditScreenTest.kt`

**Interfaces – Produces:**

```kotlin
fun EditViewModel.setFilter(page: DraftPage, filter: PageFilter)   // member
fun EditViewModel.setFilterForAll(filter: PageFilter)              // member
suspend fun EditViewModel.preview(page: DraftPage): ImageBitmap?   // member, PageRenderer.preview, long side 1000
@Composable fun FilterSheet(page: DraftPage, preview: suspend (DraftPage) -> ImageBitmap?, pageCount: Int, onFilter: (PageFilter) -> Unit, onAll: (PageFilter) -> Unit, onDismiss: () -> Unit)
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun filterCanBeUndone(); @Test fun filterForAllChangesEveryPageAndEachCanBeUndone()
@Test fun sameFilterAddsNoUndoStep()
@Test fun allPagesIsOfferedOnlyFromTwoPages()
@Test fun sheetShowsTheChosenFilter()
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Knopf neben „Drehen“ mit dem Namen des aktuellen Filters. Er öffnet unten ein Blatt mit der fertigen Seite als Vorschau, den vier Filtern „Farbe“, „Graustufen“, „Schwarzweiß“, „Original“ und „Für alle Seiten“. Ältere Vorschauen werden abgebrochen, sobald eine neue Wahl kommt.
- [ ] **Step 4: Grün sehen** und mit Musterfoto ansehen, auch bei Schriftgröße 200 %.
- [ ] **Step 5: Commit** `feat: choose a filter`

---

### Task 9: Seiten umsortieren und neu aufnehmen

**Files:** Create: `ui/edit/PagesSheet.kt`. Modify: `draft/PhotoIntake.kt`, `ui/camera/CameraViewModel.kt`, `CameraScreen.kt`, `ui/edit/EditScreen.kt`, `EditViewModel.kt`, `MainActivity.kt`. Test: `PhotoIntakeTest.kt`, `EditViewModelTest.kt`, `EditScreenTest.kt`, `CameraViewModelTest.kt`

**Interfaces – Produces:**

```kotlin
suspend operator fun PhotoIntake.invoke(photo: File, replaceId: String? = null): String   // member; always a new page id
fun CameraViewModel.photoTaken(photo: File, replaceId: String? = null)                    // member
fun EditViewModel.movePage(id: String, by: Int)                                           // member, by = -1 or 1
@Composable fun PagesSheet(pages: List<DraftPage>, preview: suspend (DraftPage) -> ImageBitmap?, move: (DraftPage, Int) -> Unit, open: (DraftPage) -> Unit, onDismiss: () -> Unit)
```

- [ ] **Step 1: Fehlschlagende Tests**

```kotlin
@Test fun retakenPageKeepsPlaceAndFilter()     // b of a,b,c in GRAY -> new photo at index 1, GRAY, old photo file deleted
@Test fun retakeOfADeletedPageIsAdded()        // photo is not lost
@Test fun unreadableRetakeKeepsTheOldPage()
@Test fun retakenPageHasNothingToUndo()
@Test fun quickMovesAllCount()                 // a moved twice by +1 in a,b,c -> b,c,a
@Test fun firstPageCannotMoveForward()         // button disabled, movePage(first, -1) changes nothing
```

- [ ] **Step 2: Rot sehen.**
- [ ] **Step 3: Umsetzen.** Reihenfolge: Tippen auf „Seite 2 von 3“ öffnet ein Blatt mit Vorschaubildern und je zwei Knöpfen „Nach vorn“ und „Nach hinten“. Knöpfe statt Ziehen, damit es mit TalkBack gleich funktioniert.
  Neu aufnehmen: Menüpunkt in der Prüfansicht. `MainActivity` merkt sich `replacing` in `rememberSaveable`; die Kamera zeigt dann „Seite 2 neu aufnehmen“ mit „Abbrechen“ und keine untere Leiste. Zurück und „Abbrechen“ führen zur alten Seite. Vorher `allowSameSheet()`, sonst löst „Auto“ beim selben Blatt nicht aus.
- [ ] **Step 4: Grün sehen,** alle Tests laufen lassen.
- [ ] **Step 5: Commit** `feat: reorder and retake pages`

---

### Task 10: Abnahme

**Files:** Create: `androidTest/.../viewer/LargePdfTest.kt`. Modify: `app/build.gradle.kts` (`versionCode = 2`, `versionName = "0.2"`)

- [ ] **Step 1: 300 Seiten.** `LargePdfTest`: `testPdf` mit 300 Bildseiten, jede Seite einmal rendern, Speicher wächst um höchstens 100 MB. Im Emulator von Seite 1 bis 300 blättern und springen.
- [ ] **Step 2: Bedienung.** Schriftgröße 200 %, TalkBack-Beschriftungen, hell und dunkel, Querformat im Betrachter, Englisch und Deutsch. Einstellungen danach zurückstellen.
- [ ] **Step 3: Tipps zählen.** Ab offener Kamera bis zum gespeicherten Scan höchstens 4.
- [ ] **Step 4: Chrome im Emulator:** Verhält sich ein PDF-Link so, dass clearscan aufgeht? Ergebnis in den Entwurf unter „Wann es gut ist“ eintragen.
- [ ] **Step 5: Trial-Build** (`assembleTrial`, R8 an) auf dem Emulator starten: Scannen, Speichern, Öffnen, Drucken.
- [ ] **Step 6: Code-Review** der ganzen Änderung, Funde beheben, alle Tests grün. **Commit** `chore: version 0.2`
- [ ] **Step 7: Timo testet auf dem Handy.** Vorher Bescheid geben. Zu prüfen: echter Brief, Gmail-Anhang, Dateien-App, Drucken. Erst nach seinem OK geht es weiter.

---

### Task 11: Veröffentlichung vorbereiten

**Files** im Projektordner: `02 Play Store/texte/{en-US,de-DE}.txt`, `versionshinweise-0.2.txt`, `CHECKLISTE.md`, `grafiken/`; `03 Website/.code/src/app/privacy.md` und die Seiten, die „keine Verwaltung der PDFs“ oder den alten Speicherweg nennen.

- [ ] **Step 1: Store-Texte.** „SAVE AS PDF“ und „GOOD TO KNOW“ an Liste und Betrachter anpassen, Filter und Reihenfolge ergänzen, dazu „Ohne Wasserzeichen, Speichern kostet nichts.“ / “No watermark, and saving costs nothing.” Längen mit `make-import.py` prüfen.
- [ ] **Step 2: Screenshots** von Liste und Betrachter mit `capture-screens.py`, nur erfundene Musterbriefe.
- [ ] **Step 3: Datenschutz.** Scans bleiben in der App, bis man sie löscht oder die App deinstalliert; kein Google-Backup; beim direkten Handywechsel ab Android 12 ziehen sie mit. Gilt für die neue Seite und, solange sie in der Play Console steht, für `clearapps.eu/privacy-clearscan.html`.
- [ ] **Step 4: Website** lokal anpassen und prüfen. Nicht hochladen, bevor 0.2 verfügbar ist.
- [ ] **Step 5: `bundleRelease`,** Pfad des AAB und Versionshinweise in den Chat. Hochladen macht Timo.
