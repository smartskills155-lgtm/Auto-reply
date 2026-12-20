package com.autoreply.ai

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object Parser {
    fun parse(n: Notification, app: String): Incoming? {
        val ex = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val sender: String
        val group: String?
        val text: String
        val ts: Long
        if (style != null && style.messages.isNotEmpty()) {
            val m = style.messages.last()
            val person = m.person ?: return null              // person == null يعني رسالتي أنا
            sender = person.name?.toString()?.trim() ?: return null
            group = if (style.isGroupConversation) (style.conversationTitle?.toString() ?: "Group") else null
            text = m.text?.toString() ?: return null
            ts = m.timestamp
        } else {
            sender = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return null
            text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return null
            group = if (ex.getBoolean("android.isGroupConversation", false))
                ex.getCharSequence("android.conversationTitle")?.toString() else null
            ts = n.`when`
        }
        if (text.isBlank() || sender.isBlank()) return null
        if (sender.equals("You", true) || sender == "أنت") return null
        if (Regex("^\\d+ (new )?messages?.*", RegexOption.IGNORE_CASE).matches(text.trim())) return null
        if (Regex("^\\d+ (رسالة|رسائل).*").matches(text.trim())) return null
        return Incoming(app, sender, group, text.trim(), ts)
    }
}

object Sender {
    private fun findReply(n: Notification): NotificationCompat.Action? {
        for (i in 0 until NotificationCompat.getActionCount(n)) {
            val a = NotificationCompat.getAction(n, i) ?: continue
            if (!a.remoteInputs.isNullOrEmpty()) return a
        }
        for (a in NotificationCompat.WearableExtender(n).actions) {
            if (!a.remoteInputs.isNullOrEmpty()) return a
        }
        return null
    }

    fun send(ctx: Context, n: Notification, text: String): Boolean {
        val a = findReply(n) ?: return false
        val ris = a.remoteInputs ?: return false
        return try {
            val intent = Intent()
            val b = Bundle()
            for (ri in ris) b.putCharSequence(ri.resultKey, text)
            RemoteInput.addResultsToIntent(ris, intent, b)
            val pi = a.actionIntent ?: return false
            pi.send(ctx, 0, intent)
            true
        } catch (e: Exception) { false }
    }

    fun markRead(n: Notification) {
        try {
            for (i in 0 until NotificationCompat.getActionCount(n)) {
                val a = NotificationCompat.getAction(n, i) ?: continue
                val t = a.title?.toString().orEmpty()
                val isRead = a.semanticAction == NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ ||
                    t.contains("read", true) || t.contains("مقروء")
                if (isRead && a.remoteInputs.isNullOrEmpty()) { a.actionIntent?.send(); return }
            }
        } catch (e: Exception) { }
    }
}

class NotifListener : NotificationListenerService() {
    companion object {
        private val exec = Executors.newCachedThreadPool()
        private val seen = LinkedHashSet<String>()
        private val inFlight: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    }

    override fun onListenerDisconnected() {
        try {
            NotificationListenerService.requestRebind(ComponentName(this, NotifListener::class.java))
        } catch (e: Exception) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try { handle(sbn) } catch (e: Throwable) { }
    }

    private fun handle(sbn: StatusBarNotification) {
        val app = when (sbn.packageName) {
            "com.whatsapp" -> "WA"
            "com.whatsapp.w4b" -> "WAB"
            else -> return
        }
        val n = sbn.notification
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        val inc = Parser.parse(n, app) ?: return

        val dk = "${sbn.key}|${inc.ts}|${inc.text.hashCode()}"
        synchronized(seen) {
            if (!seen.add(dk)) return
            if (seen.size > 400) seen.remove(seen.iterator().next())
        }
        try { Store.touchChat(inc) } catch (e: Throwable) { }
        if (!S.enabled) return
        val ck = Engine.contactKey(inc)
        if (!inFlight.add(ck)) return

        exec.execute {
            try {
                process(sbn, inc)
            } catch (e: Throwable) {
                Store.addLog(LogEntry(System.currentTimeMillis(), inc.app, inc.sender, inc.group ?: "", inc.text, "", "ERROR", e.message ?: "خطأ"))
            } finally {
                inFlight.remove(ck)
            }
        }
    }

    private fun process(sbn: StatusBarNotification, inc: Incoming) {
        val t0 = System.currentTimeMillis()
        val d = Engine.decide(inc, false)
        val grp = inc.group ?: ""

        if (d.skip != null) {
            if (S.logSkips) Store.addLog(LogEntry(t0, inc.app, inc.sender, grp, inc.text, "", "SKIP", d.skip))
            return
        }
        val text = d.text
        if (text.isNullOrBlank()) {
            Store.addLog(LogEntry(t0, inc.app, inc.sender, grp, inc.text, "", "ERROR", d.error ?: "رد فارغ"))
            return
        }

        val wait = (if (d.vip) 0 else Engine.randomDelay()) * 1000L - (System.currentTimeMillis() - t0)
        if (wait > 0) Thread.sleep(wait)

        val live = try { activeNotifications?.firstOrNull { it.key == sbn.key } } catch (e: Exception) { null }
        val notif = (live ?: sbn).notification
        val ok = Sender.send(applicationContext, notif, text)

        if (ok) {
            Store.addLog(LogEntry(System.currentTimeMillis(), inc.app, inc.sender, grp, inc.text, text, d.kind, d.error?.let { "رد احتياطي بعد خطأ: $it" } ?: ""))
            Engine.recordSent(inc, d, text)
            if (S.markRead) Sender.markRead(notif)
            if (S.dismissAfter) { Thread.sleep(600); try { cancelNotification(sbn.key) } catch (e: Exception) { } }
        } else {
            Store.addLog(LogEntry(System.currentTimeMillis(), inc.app, inc.sender, grp, inc.text, text, "ERROR", "لا يوجد زر رد في الإشعار (ربما تم مسحه)"))
        }
    }
}
