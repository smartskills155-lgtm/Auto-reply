package com.autoreply.ai

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import kotlin.reflect.KProperty

object Cfg {
    lateinit var sp: SharedPreferences
    lateinit var ctx: Context
    val registry = mutableListOf<Pref<*>>()

    fun init(c: Context) {
        ctx = c.applicationContext
        sp = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
    }
}

/** إعداد واحد محفوظ في SharedPreferences ومرتبط بحالة Compose (يحدّث الواجهة تلقائياً). */
class Pref<T : Any>(val key: String, val def: T, val secret: Boolean = false) {
    private var st: MutableState<T>? = null

    init { Cfg.registry.add(this) }

    @Suppress("UNCHECKED_CAST")
    private fun load(): T {
        val d: Any = def
        val r: Any = when (d) {
            is Boolean -> Cfg.sp.getBoolean(key, d)
            is Int -> Cfg.sp.getInt(key, d)
            is Long -> Cfg.sp.getLong(key, d)
            is Float -> Cfg.sp.getFloat(key, d)
            is String -> Cfg.sp.getString(key, d) ?: d
            else -> d
        }
        return r as T
    }

    @Synchronized
    private fun s(): MutableState<T> {
        val cur = st
        if (cur != null) return cur
        val n = mutableStateOf(load())
        st = n
        return n
    }

    operator fun getValue(r: Any?, p: KProperty<*>): T = s().value
    operator fun setValue(r: Any?, p: KProperty<*>, v: T) = set(v)

    fun set(v: T) {
        s().value = v
        val a: Any = v
        val e = Cfg.sp.edit()
        when (a) {
            is Boolean -> e.putBoolean(key, a)
            is Int -> e.putInt(key, a)
            is Long -> e.putLong(key, a)
            is Float -> e.putFloat(key, a)
            is String -> e.putString(key, a)
            else -> {}
        }
        e.apply()
    }

    fun reset() = set(def)

    fun export(o: JSONObject) {
        if (!secret) o.put(key, s().value)
    }

    @Suppress("UNCHECKED_CAST")
    fun import(o: JSONObject) {
        if (secret || !o.has(key)) return
        val v = o.get(key)
        val d: Any = def
        val nv: Any? = when (d) {
            is Boolean -> v as? Boolean
            is Int -> (v as? Number)?.toInt()
            is Long -> (v as? Number)?.toLong()
            is Float -> (v as? Number)?.toFloat()
            is String -> v as? String
            else -> null
        }
        if (nv != null) set(nv as T)
    }
}

/** كل إعدادات التطبيق. */
object S {
    fun touch() {}

    // ---- أساسيات ----
    var enabled by Pref("enabled", false)
    var useWA by Pref("useWA", true)
    var useWAB by Pref("useWAB", false)
    var replyPrivate by Pref("replyPrivate", true)
    var replyGroups by Pref("replyGroups", false)
    var groupMentionOnly by Pref("groupMentionOnly", true)
    var mentionKeywords by Pref("mentionKeywords", "")

    // ---- توقيت وحدود ----
    var delayMin by Pref("delayMin", 2)
    var delayMax by Pref("delayMax", 6)
    var cooldownMin by Pref("cooldownMin", 0)
    var maxPerContactDay by Pref("maxPerContactDay", 0)
    var maxPerHour by Pref("maxPerHour", 0)
    var screenOffOnly by Pref("screenOffOnly", false)
    var markRead by Pref("markRead", false)
    var dismissAfter by Pref("dismissAfter", false)
    var pausedUntil by Pref("pausedUntil", 0L)

    // ---- جدول ----
    var scheduleOn by Pref("scheduleOn", false)
    var schedStart by Pref("schedStart", "09:00")
    var schedEnd by Pref("schedEnd", "23:00")
    var schedDays by Pref("schedDays", "1,2,3,4,5,6,7")

    // ---- اختيار المحادثات والتدريب ----
    var chatMode by Pref("chatMode", 0) // 0 كل المحادثات، 1 المحددة فقط، 2 الكل ما عدا المحددة
    var trainOn by Pref("trainOn", true)
    var trainMax by Pref("trainMax", 8)
    var styleSamples by Pref("styleSamples", "")

    // ---- جهات الاتصال ----
    var contactMode by Pref("contactMode", 0) // 0 الكل، 1 قائمة بيضاء، 2 قائمة سوداء
    var whitelist by Pref("whitelist", "")
    var blacklist by Pref("blacklist", "")
    var vip by Pref("vip", "")
    var ignoreUnsaved by Pref("ignoreUnsaved", false)
    var onlyUnsaved by Pref("onlyUnsaved", false)

    // ---- وسائط وردود احتياطية ----
    var skipMedia by Pref("skipMedia", false)
    var mediaReplyText by Pref("mediaReplyText", "")
    var defaultReply by Pref("defaultReply", "")

    // ---- الذكاء الاصطناعي ----
    var aiEnabled by Pref("aiEnabled", true)
    var provider by Pref("provider", 0) // 0 OpenAI-متوافق، 1 Anthropic، 2 Gemini
    var apiKey by Pref("apiKey", "", secret = true)
    var baseUrl by Pref("baseUrl", "")
    var model by Pref("model", "gpt-4o-mini")
    var temperature by Pref("temperature", 0.7f)
    var maxTokens by Pref("maxTokens", 400)
    var timeoutSec by Pref("timeoutSec", 30)
    var retries by Pref("retries", 1)
    var persona by Pref("persona", 0)
    var language by Pref("language", 0)
    var length by Pref("length", 0)
    var emoji by Pref("emoji", 1)
    var memoryOn by Pref("memoryOn", true)
    var memoryN by Pref("memoryN", 6)
    var includeName by Pref("includeName", true)
    var includeTime by Pref("includeTime", false)
    var includeGroup by Pref("includeGroup", true)
    var bizInfo by Pref("bizInfo", "")
    var knowledge by Pref("knowledge", "")
    var systemPrompt by Pref("systemPrompt", "")
    var prefix by Pref("prefix", "")
    var suffix by Pref("suffix", "")
    var forbidden by Pref("forbidden", "")
    var fallbackText by Pref("fallbackText", "")
    var maxChars by Pref("maxChars", 0)

    // ---- مظهر ----
    var theme by Pref("theme", 0)
    var dynamicColor by Pref("dynamicColor", false)
    var accent by Pref("accent", 0)
    var forceRtl by Pref("forceRtl", true)
    var fontScale by Pref("fontScale", 1.0f)

    // ---- سجل وخصوصية ----
    var logOn by Pref("logOn", true)
    var maxLogs by Pref("maxLogs", 300)
    var logSkips by Pref("logSkips", false)

    // ---- عدّادات ----
    var totalSent by Pref("totalSent", 0L)
    var totalAi by Pref("totalAi", 0L)
    var totalRule by Pref("totalRule", 0L)
    var todayKey by Pref("todayKey", 0)
    var todaySent by Pref("todaySent", 0)
}
