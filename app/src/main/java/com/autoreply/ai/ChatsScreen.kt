package com.autoreply.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ChatsScreen(pad: PaddingValues) {
    var q by remember { mutableStateOf("") }
    var f by remember { mutableIntStateOf(0) }
    var noteFor by remember { mutableStateOf<ChatInfo?>(null) }
    var delFor by remember { mutableStateOf<ChatInfo?>(null) }
    var adding by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    val list = Store.chats.sortedByDescending { it.last }.filter {
        (f == 0 || (f == 1 && !it.isGroup) || (f == 2 && it.isGroup)) && (q.isBlank() || it.name.contains(q, true))
    }

    Column(Modifier.padding(pad).padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceRow("الرد على", listOf("كل المحادثات", "المحددة فقط", "الكل ما عدا المحددة"), S.chatMode) { S.chatMode = it }
                Text(
                    when (S.chatMode) {
                        1 -> "هيرد بس على المحادثات اللي عليها علامة. الجروبات المحددة بيرد فيها على كل الرسائل بدون ما يحتاج منشن."
                        2 -> "هيرد على الكل ما عدا المحادثات اللي عليها علامة."
                        else -> "التحديد متجاهَل حالياً. غيّر الوضع عشان يشتغل."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("بحث") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        ChoiceRow("النوع", listOf("الكل", "خاص", "جروبات"), f) { f = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${list.size} محادثة", Modifier.weight(1f))
            OutlinedButton(onClick = { adding = true }) { Text("إضافة يدوي") }
        }
        if (Store.chats.isEmpty()) {
            Text("المحادثات بتظهر هنا تلقائياً أول ما تيجي رسالة من أي محادثة (حتى لو الرد الآلي مقفول). أو أضفها يدوياً.", Modifier.padding(16.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.key }) { c ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${if (c.isGroup) "جروب" else "خاص"} • ${if (c.app == "WAB") "بزنس" else "واتساب"} • ${c.count} رسالة" +
                                    (if (c.last > 0) " • ${fmt.format(c.last)}" else ""),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (c.note.isNotBlank()) Text("📝 ${c.note}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { noteFor = c }) { Icon(Icons.Default.Edit, "ملاحظات") }
                        IconButton(onClick = { delFor = c }) { Icon(Icons.Default.Delete, "حذف") }
                        Switch(checked = c.selected, onCheckedChange = { v ->
                            Store.saveChats(Store.chats.map { if (it.key == c.key) it.copy(selected = v) else it })
                        })
                    }
                }
            }
        }
    }

    noteFor?.let { c ->
        var t by remember(c.key) { mutableStateOf(c.note) }
        AlertDialog(
            onDismissRequest = { noteFor = null },
            title = { Text("تدريب خاص بـ ${c.name}") },
            text = {
                TextRow("ملاحظات للـ AI عن المحادثة دي", t, { t = it }, singleLine = false, minLines = 4,
                    hint = "مثال: ده أخويا، كلمه بالعامية. / ده عميل مهم، كن رسمي ومحترم.")
            },
            confirmButton = {
                TextButton(onClick = {
                    Store.saveChats(Store.chats.map { if (it.key == c.key) it.copy(note = t.trim()) else it }); noteFor = null
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { noteFor = null }) { Text("إلغاء") } }
        )
    }
    delFor?.let { c ->
        AlertDialog(
            onDismissRequest = { delFor = null },
            title = { Text("حذف ${c.name} من القائمة؟") },
            text = { Text("هترجع تظهر تلقائياً لو وصلت منها رسالة جديدة.") },
            confirmButton = { TextButton(onClick = { Store.saveChats(Store.chats.filter { it.key != c.key }); delFor = null }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { delFor = null }) { Text("إلغاء") } }
        )
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var grp by remember { mutableStateOf(false) }
        var app by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("إضافة محادثة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextRow("الاسم", name, { name = it }, hint = "نفس الاسم اللي بيظهر في إشعار واتساب")
                    SwitchRow("جروب", grp, { grp = it })
                    ChoiceRow("الحساب", listOf("واتساب", "واتساب بزنس"), app) { app = it }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val a = if (app == 1) "WAB" else "WA"
                    val key = a + "|" + name.trim()
                    if (Store.chats.none { it.key == key }) Store.saveChats(Store.chats + ChatInfo(key, name.trim(), a, grp, selected = true))
                    adding = false
                }) { Text("إضافة") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("إلغاء") } }
        )
    }
}
