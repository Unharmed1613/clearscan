package eu.clearscan.app.draft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** The scan in progress. Every change is on disk before it is visible, so closing the app loses nothing. */
class DraftStore(private val dir: File) {
    private val file = File(dir, "draft.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val state: MutableStateFlow<List<DraftPage>>
    val pages: StateFlow<List<DraftPage>>

    init {
        dir.mkdirs()
        state = MutableStateFlow(load())
        pages = state.asStateFlow()
    }

    fun newPhotoFile(): File = File(dir, "${UUID.randomUUID()}.jpg")

    fun photoFile(page: DraftPage): File = File(dir, page.photo)

    suspend fun add(page: DraftPage) = change { it + page }

    /** [edit] gets the stored page, not the one on the screen, so quick edits do not undo each other. */
    suspend fun update(id: String, edit: (DraftPage) -> DraftPage) = change { list -> list.map { if (it.id == id) edit(it) else it } }

    /** Puts a new photo in the place of an old page, with the same filter. If the old page is gone, the new one is added. */
    suspend fun replace(id: String, page: DraftPage) = change { list ->
        if (list.none { it.id == id }) list + page else list.map { if (it.id == id) page.copy(filter = it.filter) else it }
    }

    /** Moves a page [by] places, at most to either end. */
    suspend fun moveBy(id: String, by: Int) = change { list ->
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) list else list.toMutableList().apply { add((from + by).coerceIn(list.indices), removeAt(from)) }
    }

    suspend fun move(from: Int, to: Int) = change { list -> list.toMutableList().apply { add(to, removeAt(from)) } }

    suspend fun remove(id: String) = remove(setOf(id))

    suspend fun remove(ids: Set<String>) = change { list -> list.filterNot { it.id in ids } }

    suspend fun clear() = change { emptyList() }

    private suspend fun change(edit: (List<DraftPage>) -> List<DraftPage>) = lock.withLock {
        withContext(Dispatchers.IO) {
            val before = state.value
            val after = edit(before)
            write(after)
            state.value = after
            val used = after.mapTo(HashSet()) { it.photo }
            before.filter { it.photo !in used }.forEach { photoFile(it).delete() }
        }
    }

    private fun write(pages: List<DraftPage>) {
        val temp = File(dir, "draft.json.tmp")
        FileOutputStream(temp).use {
            it.write(json.encodeToString(pages).toByteArray())
            it.fd.sync()
        }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private fun load(): List<DraftPage> {
        val pages = try {
            if (file.exists()) json.decodeFromString<List<DraftPage>>(file.readText()) else emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        val present = pages.filter { photoFile(it).exists() }
        val used = present.mapTo(HashSet()) { it.photo }
        dir.listFiles()?.filter { it.extension == "jpg" && it.name !in used }?.forEach { it.delete() }
        return present
    }
}
