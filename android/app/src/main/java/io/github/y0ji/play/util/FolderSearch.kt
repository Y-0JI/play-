package io.github.y0ji.play.util

/**
 * Folder-tab search matches the full path so users can search either a folder
 * name ("Film") or a parent path ("Movies").
 */
fun folderSearchResults(folders: List<String>, query: String): List<String> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return folders
    return folders.filter { it.contains(trimmed, ignoreCase = true) }
}
