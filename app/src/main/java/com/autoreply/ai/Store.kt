package com.autoreply.ai

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Rule(
    val id: Long,
    val name: String,
    val pattern: String,
    val enabled: Boolean = true,
    val matchType: Int = 0,      // 0 يحتوي، 1 مطابق تماماً، 2 يبدأ بـ، 3 ينتهي بـ، 4 Regex
    val caseSensitive: Boolean = false,
    val target: Int = 0,         // 0 الكل، 1 خاص فقط، 2 جروبات فقط
    val app: Int = 0,            // 0 الاتنين، 1 واتساب، 2 واتساب بزنس
    val senders: String = "",
    val action: Int = 0,         // 0 نص ثابت، 1 ذكاء اصطناعي، 2 تجاهل
    val reply: String = "",
    val hits: Int = 0
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("pattern", pattern).put("enabled", enabled)
        .put("matchType", matchType).put("caseSensitive", caseSensitive).put("target", target)
        .put("app", app).put("senders", senders).put("action", action).put("reply", reply)
        .put("hits", hits)

    companion object {
        fun fromJson(o: JSONObject) = Rule(
            id = o.optLong("id", System.nanoTime()),
            name = o.optString("name"),
            pattern = o.optString("pattern"),
            enabled = o.optBoolean("enabled", true),
            matchType = o.optInt("matchType", 0),
            caseSensitive = o.optBoolean("caseSensitive", false),
            target = o.optInt("target", 0),
            app = o.optInt("app", 0),
            senders = o.optString("senders"),
            action = o.optInt("action", 0),
            reply = o.optString("reply"),
            hits = o.optInt("hits", 0)
        )
    }
}

data class LogEntry(
    val ts: Long, val app: String, val sender: String, val group: String,
    val incoming: String, val reply: String, val kind: String, val note: String
) {
    fun toJson(): JSONObject = JSONObject().put("ts", ts).put("app", app).put("sender", sender)
        .put("group", group).put("in", incoming).put("out", reply).put("kind", kind).put("note", note)

    companion object {
        fun fromJson(o: JSONObject) = LogEntry(
            o.optLong("ts"), o.optString("app"), o.optString("sender"), o.optString("group"),
            o.optString("in"), o.optString("out"), o.optString("kind"), o.optString("note")
        )
    }
}

data class ChatInfo(
    val key: String, val name: String, val app: String, val isGroup: Boolean,
    val selected: Boolean = false, val note: String = "", val last: Long = 0L, val count: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().put("key", key).put("name", name).put("app", app)
        .put("isGroup", isGroup).put("selected", selected).put("note", note).put("last", last).put("count", count)

    companion object {
        fun fromJson(o: JSONObject) = ChatInfo(
            o.optString("key"), o.optString("name"), o.optString("app"), o.optBoolean("isGroup"),
            o.optBoolean("selected"), o.optString("note"), o.optLong("last"), o.optInt("count")
        )
    }
}

data class TrainEx(val id: Long, val q: String, val a: String, val enabled: Boolean = true) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("q", q).put("a", a).put("enabled", enabled)

    companion object {
        fun fromJson(o: JSONObject) = TrainEx(o.optLong("id", System.nanoTime()), o.optString("q"), o.optString("a"), o.optBoolean("enabled", true))
    }
}

object Store {
    private lateinit var dir: File
    var rules by mutableStateOf(listOf<Rule>())
        private set
    var logs by mutableStateOf(listOf<LogEntry>())
        private set
    var chats by mutableStateOf(listOf<ChatInfo>())
        private set
    var train by mutableStateOf(listOf<TrainEx>())
        private set
    private var mem = JSONObject()

    fun init(c: Context) {
        dir = c.filesDir
        rules = readArr("rules.json").map { Rule.fromJson(it) }
        logs = readArr("logs.json").map { LogEntry.fromJson(it) }
        chats = readArr("chats.json").map { ChatInfo.fromJson(it) }
        train = readArr("train.json").map { TrainEx.fromJson(it) }
        mem = try {
            val f = File(dir, "memory.json")
            if (f.exists()) JSONObject(f.readText()) else JSONObject()
        } catch (e: Exception) { JSONObject() }
    }

    private fun readArr(name: String): List<JSONObject> = try {
        val f = File(dir, name)
        if (!f.exists()) emptyList() else {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it) }
        }
    } catch (e: Exception) { emptyList() }

    @Synchronized
    fun saveRules(l: List<Rule>) {
        rules = l
        File(dir, "rules.json").writeText(JSONArray(l.map { it.toJson() }).toString())
    }

    @Synchronized
    fun bumpRule(id: Long) = saveRules(rules.map { if (it.id == id) it.copy(hits = it.hits + 1) else it })

    @Synchronized
    fun addLog(e: LogEntry) {
        if (!S.logOn) return
        var l = listOf(e) + logs
        if (l.size > S.maxLogs) l = l.take(S.maxLogs)
        logs = l
        saveLogs()
    }

    @Synchronized
    fun clearLogs() { logs = emptyList(); saveLogs() }

    private fun saveLogs() {
        File(dir, "logs.json").writeText(JSONArray(logs.map { it.toJson() }).toString())
    }

    // ---- المحادثات المكتشفة ----
    @Synchronized
    fun saveChats(l: List<ChatInfo>) {
        chats = l
        File(dir, "chats.json").writeText(JSONArray(l.map { it.toJson() }).toString())
    }

    @Synchronized
    fun touchChat(i: Incoming) {
        val key = Engine.contactKey(i)
        val now = System.currentTimeMillis()
        val ex = chats.firstOrNull { it.key == key }
        if (ex == null) saveChats(chats + ChatInfo(key, i.group ?: i.sender, i.app, i.isGroup, last = now, count = 1))
        else saveChats(chats.map { if (it.key == key) it.copy(last = now, count = it.count + 1) else it })
    }

    fun chatFor(i: Incoming): ChatInfo? = chats.firstOrNull { it.key == Engine.contactKey(i) }

    // ---- أمثلة التدريب ----
    @Synchronized
    fun saveTrain(l: List<TrainEx>) {
        train = l
        File(dir, "train.json").writeText(JSONArray(l.map { it.toJson() }).toString())
    }

    // ---- ذاكرة المحادثات ----
    @Synchronized
    fun memGet(key: String, n: Int): List<Pair<String, String>> {
        val a = mem.optJSONArray(key) ?: return emptyList()
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            out.add(o.getString("r") to o.getString("t"))
        }
        return out.takeLast(n * 2)
    }

    @Synchronized
    fun memAdd(key: String, user: String, assistant: String, n: Int) {
        if (n <= 0) return
        val a = mem.optJSONArray(key) ?: JSONArray().also { mem.put(key, it) }
        a.put(JSONObject().put("r", "user").put("t", user))
        a.put(JSONObject().put("r", "assistant").put("t", assistant))
        while (a.length() > n * 2) a.remove(0)
        File(dir, "memory.json").writeText(mem.toString())
    }

    @Synchronized
    fun memClear() {
        mem = JSONObject()
        File(dir, "memory.json").writeText("{}")
    }

    @Synchronized
    fun memCount(): Int = mem.length()
}

object Backup {
    fun export(): String {
        S.touch()
        val s = JSONObject()
        Cfg.registry.forEach { it.export(s) }
        return JSONObject().put("v", 1).put("settings", s)
            .put("rules", JSONArray(Store.rules.map { it.toJson() }))
            .put("chats", JSONArray(Store.chats.map { it.toJson() }))
            .put("train", JSONArray(Store.train.map { it.toJson() })).toString(2)
    }

    fun import(text: String): Boolean = try {
        S.touch()
        val o = JSONObject(text)
        val s = o.getJSONObject("settings")
        Cfg.registry.forEach { it.import(s) }
        val a = o.optJSONArray("rules") ?: JSONArray()
        Store.saveRules((0 until a.length()).map { Rule.fromJson(a.getJSONObject(it)) })
        o.optJSONArray("chats")?.let { c -> Store.saveChats((0 until c.length()).map { ChatInfo.fromJson(c.getJSONObject(it)) }) }
        o.optJSONArray("train")?.let { t -> Store.saveTrain((0 until t.length()).map { TrainEx.fromJson(t.getJSONObject(it)) }) }
        true
    } catch (e: Exception) { false }

    fun resetAll() {
        S.touch()
        Cfg.registry.forEach { it.reset() }
    }
}
