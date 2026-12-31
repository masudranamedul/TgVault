package com.masud.tgvault

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

class BoolPref(private val p: SharedPreferences, private val key: String, def: Boolean) {
    var value by mutableStateOf(p.getBoolean(key, def))
        private set

    fun set(v: Boolean) {
        value = v
        p.edit().putBoolean(key, v).apply()
    }
}

class IntPref(private val p: SharedPreferences, private val key: String, def: Int) {
    var value by mutableStateOf(p.getInt(key, def))
        private set

    fun set(v: Int) {
        value = v
        p.edit().putInt(key, v).apply()
    }
}

class StrPref(private val p: SharedPreferences, private val key: String, def: String) {
    var value by mutableStateOf(p.getString(key, def) ?: def)
        private set

    fun set(v: String) {
        value = v
        p.edit().putString(key, v).apply()
    }
}

/** ব্যবহারকারীর পছন্দ. সংবেদনশীল কিছু নয়, তাই সাধারণ SharedPreferences. */
class AppSettings(ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // চেহারা ও ভাষা
    val theme = IntPref(p, "theme", 0)            // 0 সিস্টেম, 1 লাইট, 2 ডার্ক
    val accent = IntPref(p, "accent", 0)          // 0..4 প্রিসেট, 5 কাস্টম
    val customColor = IntPref(p, "custom_color", 0xFF1E5FA8.toInt())
    val dynamic = BoolPref(p, "dynamic", false)
    val fontSize = IntPref(p, "font_size", 1)     // 0 ছোট, 1 ডিফল্ট, 2 বড়
    val lang = StrPref(p, "lang", "bn")

    // এক্সপ্লোরার
    val sortKey = IntPref(p, "sort_key", 1)       // 0 নাম, 1 তারিখ, 2 সাইজ, 3 ধরন
    val sortAsc = BoolPref(p, "sort_asc", false)
    val layout = IntPref(p, "layout", 0)          // 0 লিস্ট, 1 গ্রিড
    val gridCols = IntPref(p, "grid_cols", 2)
    val showExt = BoolPref(p, "show_ext", true)
    val showSize = BoolPref(p, "show_size", true)
    val showDate = BoolPref(p, "show_date", true)
    val showThumbs = BoolPref(p, "show_thumbs", true)
    val foldersFirst = BoolPref(p, "folders_first", true)
    val rememberView = BoolPref(p, "remember_view", true)
    val lastFolder = StrPref(p, "last_folder", "")

    // Telegram
    val autoBackup = BoolPref(p, "auto_backup", true)
    val uploadFolder = StrPref(p, "upload_folder", "")

    // আপলোড ও ডাউনলোড
    val dlTree = StrPref(p, "dl_tree", "")
    val confirmUp = BoolPref(p, "confirm_up", false)
    val confirmDown = BoolPref(p, "confirm_down", false)
    val wifiUp = BoolPref(p, "wifi_up", false)
    val wifiDown = BoolPref(p, "wifi_down", false)
    val retry = IntPref(p, "retry", 1)
    val notif = BoolPref(p, "notif", true)
    val hideNames = BoolPref(p, "hide_names", false)
    val sameName = IntPref(p, "same_name", 0)     // 0 জিজ্ঞেস, 1 দুটোই রাখো, 2 প্রতিস্থাপন, 3 বাদ

    // ক্যাশ ও বিন
    val cacheMb = IntPref(p, "cache_mb", 500)
    val trashTelegram = BoolPref(p, "trash_tg", false)
    val trashDays = IntPref(p, "trash_days", 30)
}

fun wrapLocale(base: Context): Context {
    val lang = base.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("lang", "bn") ?: "bn"
    val loc = Locale(lang)
    Locale.setDefault(loc)
    val cfg = Configuration(base.resources.configuration)
    cfg.setLocale(loc)
    return base.createConfigurationContext(cfg)
}

/** কোড থেকে (ViewModel, নোটিফিকেশন) নির্বাচিত ভাষায় লেখা আনে. */
object Strs {
    @Volatile
    private var ctx: Context? = null

    fun init(base: Context) {
        ctx = wrapLocale(base.applicationContext)
    }

    fun get(id: Int, vararg a: Any): String {
        val c = ctx ?: return ""
        val s = c.getString(id)
        return if (a.isEmpty()) s else String.format(Locale.US, s, *a)
    }
}
