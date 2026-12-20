package com.autoreply.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val matchNames = listOf("يحتوي", "مطابق تماماً", "يبدأ بـ", "ينتهي بـ", "Regex")
private val targetNames = listOf("الكل", "خاص فقط", "جروبات فقط")
private val appNames = listOf("الاتنين", "واتساب", "واتساب بزنس")
private val actionNames = listOf("نص ثابت", "ذكاء اصطناعي", "تجاهل")

@Composable
fun RulesScreen(pad: PaddingValues) {
    var editing by remember { mutableStateOf<Rule?>(null) }
    var deleting by remember { mutableStateOf<Rule?>(null) }

    Box(Modifier.padding(pad).fillMaxSize()) {
        if (Store.rules.isEmpty()) {
            Text(
                "مفيش قواعد لسه.\nاضغط + عشان تضيف قاعدة، مثلاً: لو الرسالة فيها «السعر» رُد بقائمة الأسعار.\nلو مفيش قاعدة مطابقة، الذكاء الاصطناعي هو اللي بيرد.",
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
        }
        LazyColumn(
            contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 90.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(Store.rules, key = { _, r -> r.id }) { idx, r ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.name.ifBlank { "قاعدة بدون اسم" }, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${matchNames[r.matchType.coerceIn(0, 4)]}: ${r.pattern.ifBlank { "أي رسالة" }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "${actionNames[r.action.coerceIn(0, 2)]} • ${targetNames[r.target.coerceIn(0, 2)]} • ${appNames[r.app.coerceIn(0, 2)]} • استُخدمت ${r.hits} مرة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = r.enabled, onCheckedChange = { v ->
                                Store.saveRules(Store.rules.map { if (it.id == r.id) it.copy(enabled = v) else it })
                            })
                        }
                        Row {
                            IconButton(onClick = { editing = r }) { Icon(Icons.Default.Edit, "تعديل") }
                            IconButton(onClick = { deleting = r }) { Icon(Icons.Default.Delete, "حذف") }
                            IconButton(enabled = idx > 0, onClick = {
                                val l = Store.rules.toMutableList(); val x = l.removeAt(idx); l.add(idx - 1, x); Store.saveRules(l)
                            }) { Icon(Icons.Default.KeyboardArrowUp, "أعلى") }
                            IconButton(enabled = idx < Store.rules.size - 1, onClick = {
                                val l = Store.rules.toMutableList(); val x = l.removeAt(idx); l.add(idx + 1, x); Store.saveRules(l)
                            }) { Icon(Icons.Default.KeyboardArrowDown, "أسفل") }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = Rule(id = System.currentTimeMillis(), name = "", pattern = "") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Icon(Icons.Default.Add, "إضافة") }
    }

    editing?.let { r -> RuleDialog(r, onDismiss = { editing = null }) }

    deleting?.let { r ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("حذف القاعدة؟") },
            text = { Text(r.name.ifBlank { r.pattern }) },
            confirmButton = { TextButton(onClick = { Store.saveRules(Store.rules.filter { it.id != r.id }); deleting = null }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun RuleDialog(r: Rule, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(r.name) }
    var pattern by remember { mutableStateOf(r.pattern) }
    var matchType by remember { mutableIntStateOf(r.matchType) }
    var cs by remember { mutableStateOf(r.caseSensitive) }
    var target by remember { mutableIntStateOf(r.target) }
    var app by remember { mutableIntStateOf(r.app) }
    var senders by remember { mutableStateOf(r.senders) }
    var action by remember { mutableIntStateOf(r.action) }
    var reply by remember { mutableStateOf(r.reply) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (Store.rules.any { it.id == r.id }) "تعديل قاعدة" else "قاعدة جديدة") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextRow("اسم القاعدة", name, { name = it })
                TextRow(
                    "الكلمات المفتاحية", pattern, { pattern = it },
                    hint = "افصل بينهم بفاصلة. سيبها فاضية = أي رسالة. في Regex اكتب التعبير كامل."
                )
                ChoiceRow("نوع المطابقة", matchNames, matchType) { matchType = it }
                SwitchRow("حساسة لحالة الأحرف", cs, { cs = it })
                ChoiceRow("تنطبق على", targetNames, target) { target = it }
                ChoiceRow("الحساب", appNames, app) { app = it }
                TextRow("مرسلين محددين (اختياري)", senders, { senders = it }, hint = "أسماء أو أرقام، بفاصلة")
                ChoiceRow("الإجراء", actionNames, action) { action = it }
                if (action != 2) {
                    TextRow(
                        if (action == 0) "نص الرد" else "تعليمات إضافية للـ AI",
                        reply, { reply = it }, singleLine = false, minLines = 3,
                        hint = if (action == 0) "متغيرات: {name} {message} {time} {date} {day} {app} {group}. افصل بين أكتر من رد بـ |||  ويتم اختيار واحد عشوائي."
                        else "مثال: اشرح الأسعار بالتفصيل وأنهِ الرد بدعوة للشراء"
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val nr = r.copy(
                    name = name.trim(), pattern = pattern.trim(), matchType = matchType, caseSensitive = cs,
                    target = target, app = app, senders = senders.trim(), action = action, reply = reply
                )
                val exists = Store.rules.any { it.id == r.id }
                Store.saveRules(if (exists) Store.rules.map { if (it.id == r.id) nr else it } else Store.rules + nr)
                onDismiss()
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
