package com.mozammil.verieon.data.cache

/**
 * Download file naming (Slice 2.3, ARCHITECTURE.md §7.3): the file
 * extension comes from the container/mime — never guessed from the
 * itag alone. Itag 251 is WebM/Opus (`.webm`), NOT `.m4a`; 140 is
 * `.m4a`; 18/22 are `.mp4`. Pure functions — unit-tested on the JVM.
 */
object DownloadFileNames {

    /**
     * Extension for a resolved stream format. The mime type wins
     * when it names a container; the itag is the fallback for
     * servers that send a vague mime. Unknown both ways → "bin"
     * (ExoPlayer still sniffs the content, but the file is honestly
     * labelled as unknown instead of pretending to be an .m4a).
     */
    fun extensionFor(mimeType: String, itag: Int): String {
        val mime = mimeType.substringBefore(";").trim().lowercase()
        return when {
            mime == "audio/webm" -> "webm"
            mime == "audio/mp4" -> "m4a"
            mime == "video/mp4" -> "mp4"
            itag == 251 -> "webm"
            itag == 140 || itag == 141 -> "m4a"
            itag == 18 || itag == 22 -> "mp4"
            else -> "bin"
        }
    }

    /** `files/downloads/<videoId>.<ext>` — one file per track. */
    fun fileNameFor(videoId: String, mimeType: String, itag: Int): String =
        "$videoId.${extensionFor(mimeType, itag)}"

    /**
     * The mime type a downloaded itag is (used to rebuild the codec
     * line for offline playback, where there is no fresh /player
     * response to read it from).
     */
    fun mimeTypeForItag(itag: Int): String = when (itag) {
        251 -> "audio/webm"
        140, 141 -> "audio/mp4"
        18, 22 -> "video/mp4"
        else -> "audio/mp4"
    }
}
