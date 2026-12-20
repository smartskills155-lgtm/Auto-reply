package com.autoreply.ai

import android.content.Context
import android.os.PowerManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

data class Incoming(val app: String, val sender: String, val group: String?, val text: String, val ts: Long) {
    val isGroup: Boolean get() = group != null
}

data class Decision(
    val kind: String,            // RULE, AI, FIXED, MEDIA, ERROR, SKIP
    val text: String?,
    val ruleId: Long? = null,
    val skip: String? = null,
    val vip: Boolean = false,
    val error: String? = null
)

object Engine {
    private val sent = ConcurrentHashMap<String, MutableList<Long>>()
    private val allSent = CopyOnWriteArrayList<Long>()
    private val rnd = Random()

    fun contactKey(i: Incoming) = i.app + "|" + (i.group ?: i.sender)

    fun kindLabel(k: String) = when (k) {
        "RULE" -> "قاعدة"; "AI" -> "ذكاء اصطناعي"; "FIXED" -> "رد ثابت"
        "MEDIA" -> "وسائط"; "ERROR" -> "خطأ"; else -> "تخطّي"
    }

    // ---------- أدوات ----------
    fun split(s: String): List<String> =
        s.split(",", "،", "\n").map { it.trim() }.filter { it.isNotEmpty() }

    private fun norm(s: String) =
        s.lowercase().replace(Regex("[\\s\\u200e\\u200f\\u202a-\\u202e+\\-()]"), "")

    private fun inList(list: String, name: String?): Boolean {
        if (name == null) return false
        val n = norm(name)
        return split(list).any { val e = norm(it); e.isNotEmpty() && (n == e || n.contains(e)) }
    }

    private fun looksUnsaved(name: String) =
        Regex("^[+\\d\\s\\-()\\u200e\\u200f\\u202a-\\u202e]{6,}$").matches(name.trim())

    fun startOfDay(now: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun todayKey(): Int = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()).toInt()

    private fun hm(s: String): Int? {
        val p = s.trim().split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun inSchedule(): Boolean {
        val c = Calendar.getInstance()
        val days = split(S.schedDays).mapNotNull { it.toIntOrNull() }
        if (c.get(Calendar.DAY_OF_WEEK) !in days) return false
        val st = hm(S.schedStart) ?: 0
        val en = hm(S.schedEnd) ?: 1439
        val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return if (st <= en) now in st..en else (now >= st || now <= en)
    }

    private fun screenOn(): Boolean =
        (Cfg.ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    fun isMedia(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty() || t.length > 45) return false
        val core = t.trimStart { !it.isLetterOrDigit() }
        if (core.isEmpty()) return false
        return Regex("^(photo|image|video|voice message|audio|sticker|gif|document|صورة|فيديو|رسالة صوتية|ملصق|مستند|ملف)(\\s.*|\\(.*)?$", RegexOption.IGNORE_CASE).matches(core)
    }

    fun randomDelay(): Int {
        val lo = S.delayMin.coerceAtLeast(0)
        val hi = S.delayMax.coerceAtLeast(lo)
        return if (hi == lo) lo else lo + rnd.nextInt(hi - lo + 1)
    }

    fun pick(s: String): String {
        val parts = s.split("|||").map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.isEmpty()) "" else parts[rnd.nextInt(parts.size)]
    }

    fun fill(t: String, i: Incoming): String {
        val now = Date()
        return t.replace("{name}", i.sender).replace("{message}", i.text).replace("{group}", i.group ?: "")
            .replace("{app}", if (i.app == "WAB") "WhatsApp Business" else "WhatsApp")
            .replace("{time}", SimpleDateFormat("hh:mm a", Locale.getDefault()).format(now))
            .replace("{date}", SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(now))
            .replace("{day}", SimpleDateFormat("EEEE", Locale.getDefault()).format(now))
    }

    // ---------- البوابة: هل نرد أصلاً؟ ----------
    fun gate(i: Incoming, dry: Boolean): String? {
        val now = System.currentTimeMillis()
        if (!dry) {
            if (!S.enabled) return "التطبيق متوقف"
            if (now < S.pausedUntil) return "إيقاف مؤقت"
            if (S.screenOffOnly && screenOn()) return "الشاشة شغّالة"
            if (S.scheduleOn && !inSchedule()) return "خارج الجدول الزمني"
        }
        if (i.app == "WA" && !S.useWA) return "واتساب غير مفعّل"
        if (i.app == "WAB" && !S.useWAB) return "واتساب بزنس غير مفعّل"
        val chat = Store.chatFor(i)
        val chosen = chat?.selected == true
        if (!dry && S.chatMode == 1 && !chosen) return "المحادثة غير محددة"
        if (!dry && S.chatMode == 2 && chosen) return "المحادثة مستثناة"
        val explicitGroup = S.chatMode == 1 && chosen
        if (i.isGroup) {
            if (!S.replyGroups && !explicitGroup) return "الرد على الجروبات متوقف"
            if (S.groupMentionOnly && !explicitGroup) {
                val kws = split(S.mentionKeywords)
                if (kws.isEmpty() || kws.none { i.text.contains(it, ignoreCase = true) }) return "الجروب: لا يوجد منشن"
            }
        } else if (!S.replyPrivate) return "الرد على الخاص متوقف"

        val who = i.group ?: i.sender
        when (S.contactMode) {
            1 -> if (!inList(S.whitelist, who) && !inList(S.whitelist, i.sender)) return "ليس في القائمة البيضاء"
            2 -> if (inList(S.blacklist, who) || inList(S.blacklist, i.sender)) return "في القائمة السوداء"
        }
        if (!i.isGroup) {
            if (S.ignoreUnsaved && looksUnsaved(i.sender)) return "رقم غير محفوظ"
            if (S.onlyUnsaved && !looksUnsaved(i.sender)) return "جهة محفوظة (مفعّل: غير المحفوظ فقط)"
        }
        if (!dry) rateLimit(contactKey(i), now)?.let { return it }
        return null
    }

    private fun rateLimit(key: String, now: Long): String? {
        val l = sent[key].orEmpty()
        if (S.cooldownMin > 0 && l.isNotEmpty() && now - l.last() < S.cooldownMin * 60_000L) return "فترة الانتظار لنفس الشخص"
        if (S.maxPerContactDay > 0 && l.count { it >= startOfDay(now) } >= S.maxPerContactDay) return "وصلت الحد اليومي لهذا الشخص"
        if (S.maxPerHour > 0 && allSent.count { now - it < 3_600_000L } >= S.maxPerHour) return "وصلت الحد الأقصى في الساعة"
        return null
    }

    // ---------- القواعد ----------
    fun matches(r: Rule, i: Incoming): Boolean {
        if (!r.enabled) return false
        if (r.app == 1 && i.app != "WA") return false
        if (r.app == 2 && i.app != "WAB") return false
        if (r.target == 1 && i.isGroup) return false
        if (r.target == 2 && !i.isGroup) return false
        if (r.senders.isNotBlank() && !inList(r.senders, i.sender) && !inList(r.senders, i.group)) return false
        if (r.pattern.isBlank()) return true
        if (r.matchType == 4) {
            return try {
                val opts: Set<RegexOption> = if (r.caseSensitive) emptySet<RegexOption>() else setOf(RegexOption.IGNORE_CASE)
                Regex(r.pattern, opts).containsMatchIn(i.text)
            } catch (e: Exception) { false }
        }
        val t = if (r.caseSensitive) i.text else i.text.lowercase()
        return split(r.pattern).any { p0 ->
            val p = if (r.caseSensitive) p0 else p0.lowercase()
            when (r.matchType) {
                0 -> t.contains(p)
                1 -> t.trim() == p
                2 -> t.startsWith(p)
                3 -> t.endsWith(p)
                else -> false
            }
        }
    }

    // ---------- القرار ----------
    fun decide(i: Incoming, dry: Boolean): Decision {
        gate(i, dry)?.let { return Decision("SKIP", null, skip = it) }
        val vip = inList(S.vip, i.sender) || inList(S.vip, i.group)

        if (isMedia(i.text)) {
            if (S.skipMedia || S.mediaReplyText.isBlank()) return Decision("SKIP", null, skip = "رسالة وسائط")
            return Decision("MEDIA", fill(pick(S.mediaReplyText), i), vip = vip)
        }

        val rule = Store.rules.firstOrNull { matches(it, i) }
        if (rule != null) {
            return when (rule.action) {
                2 -> Decision("SKIP", null, rule.id, skip = "قاعدة تجاهل: ${rule.name}")
                0 -> Decision("RULE", fill(pick(rule.reply), i), rule.id, vip = vip)
                else -> aiDecision(i, rule.reply, rule.id, vip)
            }
        }
        if (S.aiEnabled) return aiDecision(i, null, null, vip)
        if (S.defaultReply.isNotBlank()) return Decision("FIXED", fill(pick(S.defaultReply), i), vip = vip)
        return Decision("SKIP", null, skip = "لا توجد قاعدة مطابقة")
    }

    private fun aiDecision(i: Incoming, extra: String?, ruleId: Long?, vip: Boolean): Decision {
        if (S.apiKey.isBlank() && S.baseUrl.isBlank()) return failed(i, "ضع مفتاح الـ API أولاً", ruleId, vip)
        return try {
            Decision("AI", Ai.reply(i, extra), ruleId, vip = vip)
        } catch (e: Exception) {
            failed(i, e.message ?: "خطأ غير معروف", ruleId, vip)
        }
    }

    private fun failed(i: Incoming, msg: String, ruleId: Long?, vip: Boolean): Decision =
        if (S.fallbackText.isNotBlank())
            Decision("FIXED", fill(pick(S.fallbackText), i), ruleId, vip = vip, error = msg)
        else Decision("ERROR", null, ruleId, vip = vip, error = msg)

    // ---------- تسجيل ما تم إرساله ----------
    fun recordSent(i: Incoming, d: Decision, replyText: String) {
        val now = System.currentTimeMillis()
        sent.getOrPut(contactKey(i)) { CopyOnWriteArrayList<Long>() }.add(now)
        allSent.add(now)
        allSent.removeAll { now - it > 86_400_000L }

        val k = todayKey()
        if (S.todayKey != k) { S.todayKey = k; S.todaySent = 0 }
        S.todaySent = S.todaySent + 1
        S.totalSent = S.totalSent + 1
        if (d.kind == "AI") S.totalAi = S.totalAi + 1
        if (d.kind == "RULE") S.totalRule = S.totalRule + 1
        d.ruleId?.let { Store.bumpRule(it) }
        if (S.memoryOn) Store.memAdd(contactKey(i), i.text, replyText, S.memoryN)
    }
}
