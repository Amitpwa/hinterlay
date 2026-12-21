package com.hinterlay.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A folder in Library. Only a name: creations stay where they are on disk, a folder just groups them. */
data class LibFolder(val id: String, val name: String)

/**
 * Library folders, kept on this phone in one small file (`filesDir/library_folders.json`). [assign] maps a
 * Library entry key ("p<id>" for a photo creation, "v<id>" for an exported video) to its folder id; an entry
 * with no folder is simply not in the map. Deleting a folder never deletes what was in it.
 */
data class FolderState(val folders: List<LibFolder> = emptyList(), val assign: Map<String, String> = emptyMap()) {
    fun folderOf(key: String) = assign[key]?.let { id -> folders.firstOrNull { it.id == id } }
    fun count(folderId: String) = assign.values.count { it == folderId }

    fun add(name: String): Pair<FolderState, LibFolder> {
        val f = LibFolder("f" + System.currentTimeMillis().toString(36), name.trim().ifEmpty { "Folder" })
        return copy(folders = folders + f) to f
    }
    fun rename(id: String, name: String) = copy(folders = folders.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it })
    fun remove(id: String) = copy(folders = folders.filterNot { it.id == id }, assign = assign.filterValues { it != id })
    /** [folderId] null = take it out of its folder. */
    fun move(key: String, folderId: String?) = copy(assign = if (folderId == null) assign - key else assign + (key to folderId))
    /** Drops entries that no longer exist (deleted creations). */
    fun prune(keys: Set<String>) = copy(assign = assign.filterKeys { it in keys })
}

object LibraryFolders {
    private fun file(context: Context) = File(context.filesDir, "library_folders.json")

    fun load(context: Context): FolderState = runCatching {
        val o = JSONObject(file(context).readText())
        val fa = o.getJSONArray("folders")
        val folders = List(fa.length()) { i -> fa.getJSONObject(i).let { LibFolder(it.getString("id"), it.getString("name")) } }
        val ao = o.getJSONObject("assign")
        val ids = folders.map { it.id }.toSet()
        FolderState(folders, ao.keys().asSequence().associateWith { ao.getString(it) }.filterValues { it in ids })
    }.getOrDefault(FolderState())

    /** Written to a temporary file first and then renamed, so a crash never leaves half a file. */
    fun save(context: Context, s: FolderState) {
        val o = JSONObject()
            .put("folders", JSONArray(s.folders.map { JSONObject().put("id", it.id).put("name", it.name) }))
            .put("assign", JSONObject(s.assign))
        val tmp = File(context.filesDir, "library_folders.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file(context))) { file(context).writeText(o.toString()); tmp.delete() }
    }
}

/** What Library search looks through for one creation: the words written on it, its date and its kind. */
class SearchText(val words: List<String>, val date: String, val isVideo: Boolean, val folder: String?)

object LibrarySearch {
    /** Words written on a photo creation (its text layers; pictures have none). */
    fun photoWords(item: HistoryItem): List<String> = runCatching {
        val a = JSONObject(File(item.dir, "meta.json").readText()).getJSONArray("layers")
        List(a.length()) { i -> a.getJSONObject(i) }
            .filter { l -> l.optString("image").let { it.isEmpty() || it == "null" } }
            .map { it.optString("text") }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    /** Words in an exported video's texts and captions, read from its saved project. */
    fun videoWords(project: File): List<String> = runCatching {
        val a = JSONObject(project.readText()).getJSONArray("texts")
        List(a.length()) { i -> a.getJSONObject(i) }
            .filter { t -> t.optString("image").let { it.isEmpty() || it == "null" } } // pictures: their text is only a placeholder
            .map { it.optJSONObject("style")?.optString("text").orEmpty() }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    /**
     * Whether a creation matches what was typed in the search box. Every typed word has to be found somewhere
     * (the written words, the date like "Dec 14", "photo"/"video", or the folder name), so "boss video" finds
     * the videos that say "Boss mode". Accents and case are ignored ("cafe" finds "Café").
     */
    fun matches(query: String, s: SearchText): Boolean {
        val hay = fold((s.words + s.date + (if (s.isVideo) "video" else "photo") + (s.folder ?: "")).joinToString(" \n "))
        return fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }.all { hay.contains(it) }
    }

    private fun fold(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").lowercase()
}
