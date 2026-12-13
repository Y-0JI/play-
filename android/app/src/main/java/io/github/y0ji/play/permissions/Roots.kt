package io.github.y0ji.play.permissions

object Roots {
    fun dedupe(paths: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        for (path in paths) {
            val normalized = normalize(path)
            if (normalized.isNotEmpty()) {
                seen.add(normalized)
            }
        }
        return seen.toList()
    }

    private fun normalize(path: String): String {
        if (path.isBlank()) return ""
        val trimmed = path.trimEnd('/')
        return trimmed.ifEmpty { "/" }
    }
}
