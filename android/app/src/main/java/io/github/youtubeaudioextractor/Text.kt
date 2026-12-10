package io.github.youtubeaudioextractor

/** First web link in [text]. The YouTube app shares either the bare link or "Title https://youtu.be/…". */
fun findUrl(text: String): String? = Regex("""https?://\S+""").find(text)?.value

/** What to show when yt-dlp fails: its last ERROR line, without the prefix. */
fun errorLine(stderr: String?): String {
    val lines = stderr.orEmpty().lines().map(String::trim).filter(String::isNotEmpty)
    return lines.lastOrNull { it.startsWith("ERROR:") }?.removePrefix("ERROR:")?.trim()
        ?: lines.lastOrNull()
        ?: "Download failed."
}
