package com.masud.tgvault

import kotlinx.serialization.Serializable

@Serializable
data class Folder(
    val id: String,
    val name: String,
    val parentId: String = "",
    val date: Long,
    val fav: Boolean = false,
    val color: Int = 0
)

/** বড় ফাইলের একেকটি অংশ (Telegram এ আলাদা মেসেজ). */
@Serializable
data class Part(val fileId: String, val messageId: Long, val size: Long)

@Serializable
data class Backup(
    val v: Int = 2,
    val date: Long,
    val folders: List<Folder>,
    val entries: List<Entry>
)

enum class Cat(val labelRes: Int, val color: Long) {
    ALL(R.string.cat_all, 0xFF5F6B7A),
    IMAGE(R.string.cat_image, 0xFF378ADD),
    VIDEO(R.string.cat_video, 0xFF7F77DD),
    PDF(R.string.cat_pdf, 0xFFD85A30),
    DOC(R.string.cat_doc, 0xFFBA7517),
    AUDIO(R.string.cat_audio, 0xFF1D9E75),
    ARCHIVE(R.string.cat_archive, 0xFF8A6D3B),
    OTHER(R.string.cat_other, 0xFF7A8794)
}

private val imageExt = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
private val videoExt = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "flv")
private val audioExt = setOf("mp3", "wav", "m4a", "ogg", "aac", "flac", "opus")
private val docExt = setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "odt", "ods", "rtf", "md", "json", "xml", "log")
private val archiveExt = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz")

fun catOf(name: String, mime: String): Cat {
    val ext = name.substringAfterLast('.', "").lowercase()
    val m = mime.lowercase()
    return when {
        m.startsWith("image/") || ext in imageExt -> Cat.IMAGE
        m.startsWith("video/") || ext in videoExt -> Cat.VIDEO
        m == "application/pdf" || ext == "pdf" -> Cat.PDF
        m.startsWith("audio/") || ext in audioExt -> Cat.AUDIO
        ext in archiveExt || m.contains("zip") || m.contains("rar") || m.contains("7z") || m.contains("tar") -> Cat.ARCHIVE
        ext in docExt || m.startsWith("text/") || m.contains("word") ||
            m.contains("excel") || m.contains("spreadsheet") ||
            m.contains("presentation") || m.contains("officedocument") -> Cat.DOC
        else -> Cat.OTHER
    }
}

fun catOf(e: Entry): Cat = catOf(e.name, e.mime)

private val textExt = setOf("txt", "md", "csv", "json", "log", "xml", "ini", "yaml", "yml")

fun isTextFile(e: Entry): Boolean {
    val ext = e.name.substringAfterLast('.', "").lowercase()
    return (ext in textExt || e.mime.lowercase().startsWith("text/")) && e.size <= 2_000_000L
}
