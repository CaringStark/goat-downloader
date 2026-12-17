package dev.snag.app

/** Download folder and file-name template handling. */
object Naming {
    const val DEFAULT_FOLDER = "Snag"
    const val DEFAULT_TEMPLATE = "{platform}_{id}_{quality}.{ext}"

    /**
     * Keep the folder under Download/, as safe path segments.
     * Empty or unsafe input falls back to "Snag".
     */
    fun sanitizeFolder(raw: String): String {
        val cleaned = raw.trim().replace('\\', '/').split('/')
            .map { segment -> segment.trim().replace(Regex("[^A-Za-z0-9 _-]"), "_").trim('_') }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .take(4)
            .joinToString("/")
        return cleaned.ifEmpty { DEFAULT_FOLDER }.take(80)
    }

    /**
     * Expand a template with {platform} {id} {quality} {author} {title} {ext}.
     * Unsafe characters become underscores; the extension is always present.
     */
    fun buildFileName(
        template: String,
        platform: String,
        id: String,
        quality: String?,
        author: String,
        title: String,
        ext: String,
    ): String {
        val raw = template.ifBlank { DEFAULT_TEMPLATE }
            .replace("{platform}", platform)
            .replace("{id}", id)
            .replace("{quality}", quality.orEmpty())
            .replace("{author}", author)
            .replace("{title}", title)
            .replace("{ext}", ext)
        var safe = raw.replace(' ', '_')
            .replace(Regex("[^A-Za-z0-9._/-]"), "_")
            .replace(Regex("/+"), "_")
            .replace(Regex("_{2,}"), "_")
            .replace(Regex("_\\.(?=[A-Za-z0-9]+$)"), ".")
            .replace(Regex("^\\.+"), "")
            .replace(Regex("[.]+$"), "")
            .trim('_', '-', '.')
            .take(80)
        if (safe.isEmpty()) safe = "${platform}_${id}"
        val suffix = ".$ext"
        return if (safe.lowercase().endsWith(suffix.lowercase())) safe else "$safe$suffix"
    }
}
