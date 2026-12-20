package com.autoreply.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AiHub(pad: PaddingValues) {
    var sub by remember { mutableIntStateOf(0) }
    Column(Modifier.padding(pad)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = sub == 0, onClick = { sub = 0 }, label = { Text("إعدادات الذكاء") })
            FilterChip(selected = sub == 1, onClick = { sub = 1 }, label = { Text("🎓 التدريب") })
        }
        Box(Modifier.weight(1f)) {
            if (sub == 0) AiScreen(PaddingValues(0.dp)) else TrainScreen()
        }
    }
}

@Composable
fun TrainScreen() {
    var editing by remember { mutableStateOf<TrainEx?>(null) }
    var msg by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Section("أسلوبك") {
            SwitchRow("استخدم التدريب في الردود", S.trainOn, { S.trainOn = it })
            NumRow("أقصى عدد أمثلة بيتبعت للـ AI في كل رد", S.trainMax, { S.trainMax = it }, hint = "بيختار الأقرب لنص الرسالة")
            TextRow(
                "رسائل حقيقية من كتابتك", S.styleSamples, { S.styleSamples = it },
                singleLine = false, minLines = 5,
                hint = "الصق ردود كتبتها بنفسك، كل رد في سطر، عشان الـ AI يقلّد أسلوبك"
            )
        }

        Section("🎮 ملعب التدريب") {
            Text("اكتب رسالة كأنك عميل، شوف رد الـ AI، عدّله لو مش عاجبك، واحفظه كمثال.", style = MaterialTheme.typography.bodySmall)
            TextRow("رسالة العميل", msg, { msg = it }, singleLine = false, minLines = 2)
            Button(enabled = !busy && msg.isNotBlank(), onClick = {
                busy = true; status = ""
                val inc = Incoming("WA", "عميل تجريبي", null, msg.trim(), System.currentTimeMillis())
                Thread {
                    try { reply = Ai.reply(inc, null) } catch (e: Exception) { status = "❌ " + (e.message ?: "فشل") }
                    busy = false
                }.start()
            }) { Text(if (busy) "جاري التفكير…" else "اسأل الـ AI") }
            if (reply.isNotEmpty()) {
                TextRow("الرد (عدّل عليه براحتك)", reply, { reply = it }, singleLine = false, minLines = 3)
                Button(enabled = reply.isNotBlank(), onClick = {
                    Store.saveTrain(Store.train + TrainEx(System.nanoTime(), msg.trim(), reply.trim()))
                    status = "✅ اتحفظ كمثال تدريب"
                }) { Text("احفظ كمثال") }
            }
            if (status.isNotEmpty()) Text(status)
        }

        Section("الأمثلة المحفوظة (${Store.train.size})") {
            if (Store.train.isEmpty()) Text("لسه مفيش أمثلة. احفظ من الملعب، أو من السجل بزر «احفظ كمثال تدريب»، أو أضف يدوي.", style = MaterialTheme.typography.bodySmall)
            Store.train.forEach { ex ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("العميل: ${ex.q}", style = MaterialTheme.typography.bodyMedium)
                        Text("أنت: ${ex.a}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { editing = ex }) { Icon(Icons.Default.Edit, "تعديل") }
                    IconButton(onClick = { Store.saveTrain(Store.train.filter { it.id != ex.id }) }) { Icon(Icons.Default.Delete, "حذف") }
                    Switch(checked = ex.enabled, onCheckedChange = { v ->
                        Store.saveTrain(Store.train.map { if (it.id == ex.id) it.copy(enabled = v) else it })
                    })
                }
                HorizontalDivider()
            }
            OutlinedButton(onClick = { editing = TrainEx(System.nanoTime(), "", "") }) { Text("إضافة مثال يدوي") }
        }
    }

    editing?.let { ex ->
        var q by remember(ex.id) { mutableStateOf(ex.q) }
        var a by remember(ex.id) { mutableStateOf(ex.a) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("مثال تدريب") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextRow("لو العميل قال", q, { q = it }, singleLine = false, minLines = 2)
                    TextRow("ردك", a, { a = it }, singleLine = false, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(enabled = q.isNotBlank() && a.isNotBlank(), onClick = {
                    val n = ex.copy(q = q.trim(), a = a.trim())
                    Store.saveTrain(if (Store.train.any { it.id == ex.id }) Store.train.map { if (it.id == ex.id) n else it } else Store.train + n)
                    editing = null
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("إلغاء") } }
        )
    }
}
