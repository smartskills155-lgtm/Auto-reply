package com.autoreply.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat

@Composable
fun HomeScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    val tick = Ui.tick
    val access = remember(tick) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    val battery = remember(tick) {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }
    val nowMs = System.currentTimeMillis()
    val left = S.pausedUntil - nowMs

    Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        // المفتاح الرئيسي
        Card(
            Modifier.fillMaxWidth().padding(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (S.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("الرد الآلي بالذكاء الاصطناعي", style = MaterialTheme.typography.titleLarge)
                    Text(if (S.enabled) "شغّال ✅" else "متوقف", style = MaterialTheme.typography.bodyMedium)
                    if (left > 0) Text("إيقاف مؤقت: باقي ${left / 60000 + 1} دقيقة", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = S.enabled, onCheckedChange = { S.enabled = it })
            }
        }

        // الصلاحيات
        if (!access) {
            Section("⚠️ مطلوب: صلاحية الإشعارات") {
                Text("التطبيق بيقرأ إشعارات واتساب ويرد عليها. فعّل الصلاحية من الزر.")
                Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
                    Text("فتح إعدادات الوصول للإشعارات")
                }
                Text(
                    "لو الخيار رمادي (أندرويد 13+): افتح «معلومات التطبيق» ← ⋮ ← «السماح بالإعدادات المقيّدة» ثم ارجع فعّله.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("معلومات التطبيق") }
            }
        }
        if (!battery) {
            Section("🔋 استثناء من توفير البطارية") {
                Text("عشان أندرويد ما يقتلش التطبيق في الخلفية.")
                OutlinedButton(onClick = {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { }
                }) { Text("استثناء التطبيق") }
            }
        }

        // الحسابات
        Section("الحسابات المشتغل عليها") {
            SwitchRow("واتساب (WhatsApp)", S.useWA, { S.useWA = it })
            SwitchRow("واتساب بزنس (WhatsApp Business)", S.useWAB, { S.useWAB = it })
        }

        // الإيقاف المؤقت
        Section("إيقاف مؤقت سريع") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { S.pausedUntil = System.currentTimeMillis() + 30 * 60_000L }, label = { Text("30 دقيقة") })
                AssistChip(onClick = { S.pausedUntil = System.currentTimeMillis() + 60 * 60_000L }, label = { Text("ساعة") })
                AssistChip(onClick = { S.pausedUntil = System.currentTimeMillis() + 3 * 60 * 60_000L }, label = { Text("3 ساعات") })
                AssistChip(onClick = { S.pausedUntil = Engine.startOfDay(System.currentTimeMillis()) + 86_400_000L }, label = { Text("لبكرة") })
                AssistChip(onClick = { S.pausedUntil = 0L }, label = { Text("إلغاء الإيقاف") })
            }
        }

        // إحصائيات
        val todayCount = if (S.todayKey == Engine.todayKey()) S.todaySent else 0
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard("اليوم", todayCount.toString(), Modifier.weight(1f))
            StatCard("الإجمالي", S.totalSent.toString(), Modifier.weight(1f))
            StatCard("بالـ AI", S.totalAi.toString(), Modifier.weight(1f))
            StatCard("القواعد", Store.rules.size.toString(), Modifier.weight(1f))
        }

        val top = Store.logs.filter { it.kind != "ERROR" && it.kind != "SKIP" }
            .groupBy { if (it.group.isNotEmpty()) it.group else it.sender }
            .map { it.key to it.value.size }.sortedByDescending { it.second }.take(3)
        if (top.isNotEmpty()) {
            Section("أكتر ناس تم الرد عليهم") {
                top.forEach { Text("• ${it.first}  (${it.second})") }
            }
        }

        // المحاكي
        var simName by remember { mutableStateOf("أحمد") }
        var simMsg by remember { mutableStateOf("السلام عليكم، السعر كام؟") }
        var simGroup by remember { mutableStateOf(false) }
        var simOut by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        Section("🧪 جرّب الرد قبل ما يوصل لحد") {
            TextRow("اسم المرسل", simName, { simName = it })
            TextRow("نص الرسالة", simMsg, { simMsg = it }, singleLine = false, minLines = 2)
            SwitchRow("كأنها جاية من جروب", simGroup, { simGroup = it })
            Button(
                enabled = !busy,
                onClick = {
                    busy = true; simOut = ""
                    val inc = Incoming("WA", simName, if (simGroup) "جروب تجريبي" else null, simMsg, System.currentTimeMillis())
                    Thread {
                        val d = try { Engine.decide(inc, true) } catch (e: Exception) { Decision("ERROR", null, error = e.message) }
                        simOut = when {
                            d.skip != null -> "⏭️ هيتم التخطي: ${d.skip}"
                            d.text != null -> "✅ [${Engine.kindLabel(d.kind)}]\n${d.text}"
                            else -> "❌ ${d.error}"
                        }
                        busy = false
                    }.start()
                }
            ) { Text(if (busy) "جاري التجربة…" else "جرّب") }
            if (simOut.isNotEmpty()) Text(simOut)
            Text("المحاكاة تتجاهل الجدول والإيقاف المؤقت وحدود الردود، لكنها تطبق باقي الفلاتر والقواعد وتتصل بالـ AI فعلاً.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
