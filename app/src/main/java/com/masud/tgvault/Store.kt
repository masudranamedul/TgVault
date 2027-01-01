package com.masud.tgvault

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Entry(
    val name: String,
    val size: Long,
    val mime: String,
    val date: Long,
    val fileId: String,
    val messageId: Long,
    val folderId: String = "",
    val parts: List<Part> = emptyList(),
    val thumbId: String = "",
    val fav: Boolean = false,
    val opened: Long = 0L,
    val trashed: Long = 0L
)

/** সব তথ্য ডিভাইসে এনক্রিপ্টেড অবস্থায় থাকে (AES-256). */
class Store(ctx: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        ctx, "tgvault_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    val token: String? get() = prefs.getString("token", null)
    val chatId: String? get() = prefs.getString("chat", null)
    val botName: String get() = prefs.getString("bot", "") ?: ""

    var backupMsgId: Long
        get() = prefs.getLong("bk_msg", 0L)
        set(v) { prefs.edit().putLong("bk_msg", v).apply() }

    var lastBackup: Long
        get() = prefs.getLong("bk_time", 0L)
        set(v) { prefs.edit().putLong("bk_time", v).apply() }

    fun saveAccount(token: String, chat: String, bot: String) {
        prefs.edit().putString("token", token).putString("chat", chat).putString("bot", bot).apply()
    }

    fun clearAll() = prefs.edit().clear().apply()

    fun loadCatalog(): List<Entry> = try {
        Json.decodeFromString(prefs.getString("catalog", "[]") ?: "[]")
    } catch (e: Exception) { emptyList() }

    fun saveCatalog(list: List<Entry>) {
        prefs.edit().putString("catalog", Json.encodeToString(list)).apply()
    }

    fun loadFolders(): List<Folder> = try {
        Json.decodeFromString(prefs.getString("folders", "[]") ?: "[]")
    } catch (e: Exception) { emptyList() }

    fun saveFolders(list: List<Folder>) {
        prefs.edit().putString("folders", Json.encodeToString(list)).apply()
    }
}
