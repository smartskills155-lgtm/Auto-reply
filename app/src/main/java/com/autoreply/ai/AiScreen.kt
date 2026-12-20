package com.autoreply.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AiScreen(pad: PaddingValues) {
    var testOut by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Section("المزوّد والاتصال") {
            SwitchRow("تفعيل الرد بالذكاء الاصطناعي", S.aiEnabled, { S.aiEnabled = it },
                "لو مقفول: القواعد والرد الافتراضي فقط")
            Text("اختيار سريع (بيملأ الرابط والموديل):", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ai.presets.forEach { p ->
                    AssistChip(onClick = { S.provider = p.provider; S.baseUrl = p.baseUrl; S.model = p.model }, label = { Text(p.name) })
                }
            }
            ChoiceRow("نوع الـ API", Ai.providers, S.provider) { S.provider = it }
            TextRow("API Key", S.apiKey, { S.apiKey = it }, secret = true, hint = "بيتخزن على جهازك فقط ولا يدخل في النسخ الاحتياطي")
            TextRow("Base URL (اختياري)", S.baseUrl, { S.baseUrl = it }, hint = "للسيرفرات المحلية أو المزودين المتوافقين مع OpenAI")
            TextRow("اسم الموديل", S.model, { S.model = it }, hint = "استخدم موديل سريع وغير تفكيري (non-reasoning) لردود الشات")
            Button(enabled = !testing, onClick = {
                testing = true
                Thread {
                    testOut = try { "✅ " + Ai.test() } catch (e: Exception) { "❌ " + (e.message ?: "فشل") }
                    testing = false
                }.start()
            }) { Text(if (testing) "جاري الاختبار…" else "اختبار الاتصال") }
        }

        Section("ضبط الإجابة") {
            SliderRow("Temperature", S.temperature, 0f..1.5f, 14, { S.temperature = it }) { "%.1f".format(it) }
            NumRow("أقصى عدد توكنز", S.maxTokens, { S.maxTokens = it })
            NumRow("مهلة الاتصال (ثانية)", S.timeoutSec, { S.timeoutSec = it })
            NumRow("عدد إعادة المحاولة عند الفشل", S.retries, { S.retries = it })
            NumRow("حد أقصى لعدد الحروف (0 = بدون)", S.maxChars, { S.maxChars = it })
        }

        Section("الشخصية والأسلوب") {
            ChoiceRow("الشخصية", Ai.personas, S.persona) { S.persona = it }
            ChoiceRow("لغة الرد", Ai.languages, S.language) { S.language = it }
            ChoiceRow("طول الرد", Ai.lengths, S.length) { S.length = it }
            ChoiceRow("الإيموجي", Ai.emojis, S.emoji) { S.emoji = it }
            TextRow("بادئة قبل كل رد", S.prefix, { S.prefix = it }, hint = "مثال: 🤖 ")
            TextRow("توقيع بعد كل رد", S.suffix, { S.suffix = it }, hint = "مثال: (رد آلي)")
        }

        Section("السياق والمعرفة") {
            TextRow("معلومات عنك / عن شغلك", S.bizInfo, { S.bizInfo = it }, singleLine = false, minLines = 3,
                hint = "الاسم، المجال، مواعيد العمل، العنوان…")
            TextRow("قاعدة المعرفة (أسعار، أسئلة شائعة…)", S.knowledge, { S.knowledge = it }, singleLine = false, minLines = 5)
            TextRow("تعليمات إضافية (System Prompt)", S.systemPrompt, { S.systemPrompt = it }, singleLine = false, minLines = 3)
            SwitchRow("إرسال اسم المرسل للـ AI", S.includeName, { S.includeName = it })
            SwitchRow("إرسال اسم الجروب للـ AI", S.includeGroup, { S.includeGroup = it })
            SwitchRow("إرسال التاريخ والوقت الحالي", S.includeTime, { S.includeTime = it })
        }

        Section("ذاكرة المحادثة") {
            SwitchRow("تذكّر آخر الرسائل مع كل شخص", S.memoryOn, { S.memoryOn = it })
            NumRow("عدد التبادلات المحفوظة", S.memoryN, { S.memoryN = it })
            Text("عدد المحادثات المحفوظة: ${Store.memCount()}")
            OutlinedButton(onClick = { confirmClear = true }) { Text("مسح ذاكرة كل المحادثات") }
        }

        Section("الأمان والاحتياط") {
            TextRow("كلمات ممنوعة في رد الـ AI", S.forbidden, { S.forbidden = it }, hint = "لو ظهرت في الرد يتم إلغاؤه (بفاصلة)")
            TextRow("رد احتياطي لو الـ AI فشل", S.fallbackText, { S.fallbackText = it }, singleLine = false, minLines = 2)
        }
    }

    testOut?.let {
        AlertDialog(
            onDismissRequest = { testOut = null },
            title = { Text("نتيجة الاختبار") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { testOut = null }) { Text("تمام") } }
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("مسح الذاكرة؟") },
            text = { Text("هيتم نسيان كل المحادثات السابقة.") },
            confirmButton = { TextButton(onClick = { Store.memClear(); confirmClear = false }) { Text("مسح") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("إلغاء") } }
        )
    }
}
