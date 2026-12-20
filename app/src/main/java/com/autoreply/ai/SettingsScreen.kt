package com.autoreply.ai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.widget.Toast

private val dayNames = listOf("الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

@Composable
fun SettingsScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }

    val exportL = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(Backup.export().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(ctx, "تم التصدير", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { Toast.makeText(ctx, "فشل التصدير", Toast.LENGTH_SHORT).show() }
        }
    }
    val importL = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ok = try {
                val t = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                Backup.import(t)
            } catch (e: Exception) { false }
            Toast.makeText(ctx, if (ok) "تم الاستيراد" else "ملف غير صالح", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {

        Section("المحادثات") {
            SwitchRow("الرد على المحادثات الخاصة", S.replyPrivate, { S.replyPrivate = it })
            SwitchRow("الرد على الجروبات", S.replyGroups, { S.replyGroups = it })
            if (S.replyGroups) {
                SwitchRow("في الجروبات: ارد بس لو اتعمل منشن", S.groupMentionOnly, { S.groupMentionOnly = it })
                TextRow("كلمات المنشن", S.mentionKeywords, { S.mentionKeywords = it }, hint = "اسمك كما يظهر في الجروب، مثلاً: @احمد, احمد (بفاصلة)")
            }
            SwitchRow("علّم الرسالة كمقروءة بعد الرد", S.markRead, { S.markRead = it })
            SwitchRow("امسح الإشعار بعد الرد", S.dismissAfter, { S.dismissAfter = it })
            SwitchRow("ارد بس والشاشة مقفولة", S.screenOffOnly, { S.screenOffOnly = it })
        }

        Section("التوقيت والحدود") {
            NumRow("أقل تأخير قبل الرد (ثانية)", S.delayMin, { S.delayMin = it })
            NumRow("أقصى تأخير (ثانية) — عشوائي بينهم", S.delayMax, { S.delayMax = it })
            NumRow("لا ترد على نفس الشخص قبل (دقيقة)", S.cooldownMin, { S.cooldownMin = it }, hint = "0 = بدون")
            NumRow("أقصى ردود لنفس الشخص يومياً", S.maxPerContactDay, { S.maxPerContactDay = it }, hint = "0 = بدون حد")
            NumRow("أقصى ردود إجمالي في الساعة", S.maxPerHour, { S.maxPerHour = it }, hint = "0 = بدون حد")
        }

        Section("الجدول الزمني") {
            SwitchRow("تفعيل الجدول (يرد فقط في الأوقات دي)", S.scheduleOn, { S.scheduleOn = it })
            if (S.scheduleOn) {
                TextRow("من الساعة (HH:MM)", S.schedStart, { S.schedStart = it })
                TextRow("إلى الساعة (HH:MM)", S.schedEnd, { S.schedEnd = it }, hint = "لو أصغر من البداية يعتبر عبر منتصف الليل")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    dayNames.forEachIndexed { idx, n ->
                        val d = (idx + 1).toString()
                        val on = Engine.split(S.schedDays).contains(d)
                        FilterChip(selected = on, onClick = {
                            val cur = Engine.split(S.schedDays).toMutableSet()
                            if (on) cur.remove(d) else cur.add(d)
                            S.schedDays = cur.joinToString(",")
                        }, label = { Text(n) })
                    }
                }
            }
        }

        Section("جهات الاتصال") {
            ChoiceRow("الرد على", listOf("الكل", "القائمة البيضاء فقط", "الكل ما عدا السوداء"), S.contactMode) { S.contactMode = it }
            if (S.contactMode == 1) TextRow("القائمة البيضاء", S.whitelist, { S.whitelist = it }, singleLine = false, minLines = 2, hint = "أسماء أو أرقام أو أسماء جروبات، بفاصلة أو سطر جديد")
            if (S.contactMode == 2) TextRow("القائمة السوداء", S.blacklist, { S.blacklist = it }, singleLine = false, minLines = 2)
            TextRow("VIP: رد فوري بدون تأخير", S.vip, { S.vip = it }, hint = "أسماء أو أرقام، بفاصلة")
            SwitchRow("تجاهل الأرقام غير المحفوظة", S.ignoreUnsaved, { S.ignoreUnsaved = it; if (it) S.onlyUnsaved = false })
            SwitchRow("ارد بس على الأرقام غير المحفوظة", S.onlyUnsaved, { S.onlyUnsaved = it; if (it) S.ignoreUnsaved = false })
        }

        Section("الوسائط والرد الافتراضي") {
            SwitchRow("تجاهل الصور والفويس والملصقات", S.skipMedia, { S.skipMedia = it })
            if (!S.skipMedia) TextRow("رد على الوسائط", S.mediaReplyText, { S.mediaReplyText = it }, singleLine = false, minLines = 2, hint = "فاضي = لا يرد على الوسائط")
            TextRow("رد افتراضي (لو الـ AI مقفول ومفيش قاعدة)", S.defaultReply, { S.defaultReply = it }, singleLine = false, minLines = 2)
        }

        Section("المظهر") {
            ChoiceRow("الثيم", listOf("حسب النظام", "فاتح", "داكن"), S.theme) { S.theme = it }
            SwitchRow("ألوان النظام (Material You)", S.dynamicColor, { S.dynamicColor = it }, "أندرويد 12+")
            if (!S.dynamicColor) {
                Text("لون التطبيق", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Ui.accents.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                                .then(if (S.accent == i) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable { S.accent = i }
                        )
                    }
                }
            }
            SwitchRow("واجهة من اليمين لليسار (RTL)", S.forceRtl, { S.forceRtl = it })
            SliderRow("حجم الخط", S.fontScale, 0.8f..1.4f, 5, { S.fontScale = it }) { "%.0f%%".format(it * 100) }
        }

        Section("السجل والخصوصية") {
            SwitchRow("تسجيل الرسائل والردود", S.logOn, { S.logOn = it }, "اقفله لو مش عايز أي رسائل تتخزن")
            NumRow("أقصى عدد سجلات محفوظة", S.maxLogs, { S.maxLogs = it })
            SwitchRow("سجّل الرسائل اللي اتخطت وسبب التخطي", S.logSkips, { S.logSkips = it })
        }

        Section("نسخ احتياطي") {
            Text("التصدير بيشمل الإعدادات والقواعد، بدون مفتاح الـ API.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportL.launch("autoreply-backup.json") }) { Text("تصدير") }
                OutlinedButton(onClick = { importL.launch(arrayOf("application/json", "*/*")) }) { Text("استيراد") }
            }
            OutlinedButton(onClick = { confirmReset = true }) { Text("إعادة ضبط كل الإعدادات") }
        }

        Section("عن التطبيق") {
            Text("رد آلي AI — الإصدار 1.0.0")
            Text("بيرد على إشعارات واتساب وواتساب بزنس عن طريق زر «رد» في الإشعار، بدون صلاحية Accessibility.", style = MaterialTheme.typography.bodySmall)
            Text("استخدمه بمسؤولية: الردود الآلية الكثيرة قد تخالف شروط واتساب.", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("إعادة الضبط؟") },
            text = { Text("هيتم مسح كل الإعدادات بما فيها مفتاح الـ API. القواعد والسجل مش هيتأثروا.") },
            confirmButton = { TextButton(onClick = { Backup.resetAll(); confirmReset = false }) { Text("إعادة ضبط") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("إلغاء") } }
        )
    }
}
