package com.autoreply.ai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Preset(val name: String, val provider: Int, val baseUrl: String, val model: String)

object Ai {
    val presets = listOf(
        Preset("OpenAI", 0, "https://api.openai.com/v1", "gpt-4o-mini"),
        Preset("Groq", 0, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        Preset("OpenRouter", 0, "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
        Preset("DeepSeek", 0, "https://api.deepseek.com/v1", "deepseek-chat"),
        Preset("Anthropic", 1, "https://api.anthropic.com/v1", "claude-haiku-5-5"),
        Preset("Gemini", 2, "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash")
    )
    val providers = listOf("OpenAI-متوافق", "Anthropic", "Gemini")

    val personas = listOf("ودود ومحترم", "احترافي رسمي", "مرح وخفيف الظل", "مختصر ومباشر", "خدمة عملاء", "مندوب مبيعات")
    private val personaPrompts = listOf(
        "You are a warm, friendly and respectful person replying to WhatsApp messages on behalf of the phone's owner.",
        "You are a professional, polite and formal assistant replying to WhatsApp messages on behalf of the phone's owner.",
        "You are a cheerful, witty and light-hearted person replying to WhatsApp messages on behalf of the phone's owner.",
        "You reply to WhatsApp messages on behalf of the phone's owner in a very brief and direct way.",
        "You are a helpful customer-support agent replying to WhatsApp messages on behalf of a business.",
        "You are a persuasive but honest sales representative replying to WhatsApp messages on behalf of a business."
    )

    val languages = listOf("نفس لغة الرسالة", "عربي فصحى مبسطة", "لهجة مصرية", "English", "Français", "Español", "Deutsch", "Türkçe")
    private val langPrompts = listOf(
        "Reply in the same language and dialect as the incoming message.",
        "Reply in simple Modern Standard Arabic.",
        "Reply in Egyptian Arabic dialect (اللهجة المصرية).",
        "Reply in English.", "Reply in French.", "Reply in Spanish.", "Reply in German.", "Reply in Turkish."
    )

    val lengths = listOf("قصير جداً", "متوسط", "مفصّل")
    private val lengthPrompts = listOf(
        "Keep the reply to one or two short sentences.",
        "Keep the reply to two to four sentences.",
        "You may give a detailed reply, but stay concise and useful."
    )

    val emojis = listOf("بدون", "قليل", "كثير")
    private val emojiPrompts = listOf(
        "Do not use any emojis.", "Use at most one emoji, only when natural.", "Use emojis freely to sound expressive."
    )

    private fun <T> List<T>.at(i: Int): T = this[i.coerceIn(0, size - 1)]

    private fun tokens(t: String): Set<String> =
        t.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.toSet()

    private fun examples(i: Incoming): List<TrainEx> {
        val words = tokens(i.text)
        return Store.train.filter { it.enabled && it.q.isNotBlank() && it.a.isNotBlank() }
            .sortedByDescending { tokens(it.q).intersect(words).size }
            .take(S.trainMax.coerceIn(0, 30))
    }

    private fun systemPrompt(i: Incoming, extra: String?): String {
        val sb = StringBuilder()
        sb.append(personaPrompts.at(S.persona))
        sb.append("\nYou are writing inside WhatsApp: plain chat text only, no markdown, no headings.")
        sb.append("\n").append(langPrompts.at(S.language))
        sb.append("\n").append(lengthPrompts.at(S.length))
        sb.append("\n").append(emojiPrompts.at(S.emoji))
        if (S.includeTime) sb.append("\nCurrent date and time: ")
            .append(SimpleDateFormat("EEEE dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date()))
        if (S.includeName) sb.append("\nThe sender's name is: ").append(i.sender)
        if (i.group != null && S.includeGroup) sb.append("\nThis message is in the WhatsApp group: ").append(i.group)
        if (S.bizInfo.isNotBlank()) sb.append("\n\nAbout the owner / business:\n").append(S.bizInfo)
        if (S.knowledge.isNotBlank()) sb.append("\n\nKnowledge base (answer from it; if the answer is not here, say you will get back to them instead of inventing facts):\n").append(S.knowledge)
        if (S.trainOn && S.styleSamples.isNotBlank()) sb.append("\n\nThe owner's own writing style. Imitate the tone, vocabulary and length. Samples of messages the owner wrote:\n").append(S.styleSamples)
        val note = Store.chatFor(i)?.note.orEmpty()
        if (note.isNotBlank()) sb.append("\n\nNotes about this specific chat (follow them):\n").append(note)
        if (S.trainOn) {
            val ex = examples(i)
            if (ex.isNotEmpty()) {
                sb.append("\n\nTraining examples of how the owner prefers to reply. Follow their tone and facts:")
                ex.forEach { sb.append("\nCustomer: ").append(it.q).append("\nOwner: ").append(it.a) }
            }
        }
        if (S.systemPrompt.isNotBlank()) sb.append("\n\nAdditional instructions:\n").append(S.systemPrompt)
        if (!extra.isNullOrBlank()) sb.append("\n\nInstruction for this specific reply:\n").append(extra)
        sb.append("\n\nOutput only the exact message text to send.")
        return sb.toString()
    }

    fun reply(i: Incoming, extra: String?): String {
        val hist = if (S.memoryOn) Store.memGet(Engine.contactKey(i), S.memoryN) else emptyList()
        var out = complete(systemPrompt(i, extra), hist, i.text).trim()
        if (out.length > 1 && out.first() == '"' && out.last() == '"') out = out.substring(1, out.length - 1).trim()
        if (out.isEmpty()) throw Exception("الرد فارغ")
        val bad = Engine.split(S.forbidden)
        if (bad.any { out.contains(it, ignoreCase = true) }) throw Exception("الرد يحتوي كلمة ممنوعة")
        if (S.maxChars > 0 && out.length > S.maxChars) out = out.take(S.maxChars).trimEnd() + "…"
        return S.prefix + out + S.suffix
    }

    /** اختبار سريع من شاشة الذكاء الاصطناعي. */
    fun test(): String {
        val r = complete("Reply with one short friendly sentence confirming you work. " + langPrompts.at(S.language), emptyList(), "Hello")
        return r.trim()
    }

    private fun complete(system: String, hist: List<Pair<String, String>>, user: String): String {
        var last: Exception? = null
        for (attempt in 0..S.retries.coerceIn(0, 5)) {
            try {
                return when (S.provider) {
                    1 -> anthropic(system, hist, user)
                    2 -> gemini(system, hist, user)
                    else -> openai(system, hist, user)
                }
            } catch (e: Exception) {
                last = e
                if (attempt < S.retries) Thread.sleep(800)
            }
        }
        throw last ?: Exception("فشل الاتصال")
    }

    private fun http(url: String, headers: Map<String, String>, body: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = S.timeoutSec.coerceAtLeast(5) * 1000
            c.readTimeout = S.timeoutSec.coerceAtLeast(5) * 1000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val txt = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw Exception("HTTP $code: ${txt.take(300)}")
            return txt
        } finally {
            c.disconnect()
        }
    }

    private fun openai(system: String, hist: List<Pair<String, String>>, user: String): String {
        val base = S.baseUrl.trim().trimEnd('/').ifBlank { "https://api.openai.com/v1" }
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", system))
        hist.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", S.model).put("messages", msgs)
        val official = base.contains("api.openai.com")
        body.put(if (official) "max_completion_tokens" else "max_tokens", S.maxTokens)
        val reasoning = official && (S.model.startsWith("gpt-5") || S.model.startsWith("o"))
        if (!reasoning) body.put("temperature", S.temperature.toDouble())
        val headers = mutableMapOf<String, String>()
        if (S.apiKey.isNotBlank()) headers["Authorization"] = "Bearer " + S.apiKey.trim()
        val res = JSONObject(http("$base/chat/completions", headers, body.toString()))
        val txt = res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
        if (txt.isBlank()) throw Exception("الرد فارغ من المزود")
        return txt
    }

    private fun anthropic(system: String, hist: List<Pair<String, String>>, user: String): String {
        val base = S.baseUrl.trim().trimEnd('/').ifBlank { "https://api.anthropic.com/v1" }
        val msgs = JSONArray()
        hist.forEach { msgs.put(JSONObject().put("role", it.first).put("content", it.second)) }
        msgs.put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", S.model).put("max_tokens", S.maxTokens)
            .put("system", system).put("messages", msgs)
            .put("temperature", S.temperature.toDouble().coerceIn(0.0, 1.0))
        val headers = mapOf("x-api-key" to S.apiKey.trim(), "anthropic-version" to "2023-06-01")
        val res = JSONObject(http("$base/messages", headers, body.toString()))
        val arr = res.getJSONArray("content")
        val sb = StringBuilder()
        for (k in 0 until arr.length()) {
            val b = arr.getJSONObject(k)
            if (b.optString("type") == "text") sb.append(b.optString("text"))
        }
        if (sb.isBlank()) throw Exception("الرد فارغ من المزود")
        return sb.toString()
    }

    private fun gemini(system: String, hist: List<Pair<String, String>>, user: String): String {
        val base = S.baseUrl.trim().trimEnd('/').ifBlank { "https://generativelanguage.googleapis.com/v1beta" }
        val contents = JSONArray()
        fun part(role: String, t: String) = JSONObject().put("role", role)
            .put("parts", JSONArray().put(JSONObject().put("text", t)))
        hist.forEach { contents.put(part(if (it.first == "assistant") "model" else "user", it.second)) }
        contents.put(part("user", user))
        val gen = JSONObject().put("temperature", S.temperature.toDouble()).put("maxOutputTokens", S.maxTokens)
        if (S.model.contains("2.5-flash")) gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        val body = JSONObject().put("contents", contents)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("generationConfig", gen)
        val headers = mapOf("x-goog-api-key" to S.apiKey.trim())
        val res = JSONObject(http("$base/models/${S.model}:generateContent", headers, body.toString()))
        val parts = res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (k in 0 until parts.length()) sb.append(parts.getJSONObject(k).optString("text"))
        if (sb.isBlank()) throw Exception("الرد فارغ من المزود")
        return sb.toString()
    }
}
