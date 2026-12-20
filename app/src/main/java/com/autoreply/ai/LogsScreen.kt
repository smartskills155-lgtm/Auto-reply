package com.autoreply.ai

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val kindKeys = listOf("", "RULE", "AI", "FIXED", "MEDIA", "ERROR", "SKIP")
private val kindNames = listOf("الكل", "قاعدة", "AI", "ثابت", "وسائط", "خطأ", "تخطّي")
private val appFilter = listOf("الكل", "واتساب", "بزنس")

@Composable
fun LogsScreen(pad: PaddingValues) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var appF by remember { mutableIntStateOf(0) }
    var kindF by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    val list = Store.logs.filter {
        (appF == 0 || (appF == 1 && it.app == "WA") || (appF == 2 && it.app == "WAB")) &&
            (kindF == 0 || it.kind == kindKeys[kindF]) &&
            (q.isBlank() || it.sender.contains(q, true) || it.group.contains(q, true) ||
                it.incoming.contains(q, true) || it.reply.contains(q, true))
    }

    Column(Modifier.padding(pad).padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("بحث في السجل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        ChoiceRow("الحساب", appFilter, appF) { appF = it }
        ChoiceRow("النوع", kindNames, kindF) { kindF = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${list.size} سجل", Modifier.weight(1f))
            OutlinedButton(onClick = {
                val txt = list.joinToString("\n\n") {
                    "${fmt.format(Date(it.ts))} | ${it.app} | ${it.sender}${if (it.group.isNotEmpty()) " @ " + it.group else ""}\n← ${it.incoming}\n→ ${it.reply}\n[${Engine.kindLabel(it.kind)}] ${it.note}"
                }
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt)
                ctx.startActivity(Intent.createChooser(i, "مشاركة السجل").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("مشاركة") }
            OutlinedButton(onClick = { confirm = true }) { Text("مسح الكل") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list) { l ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${fmt.format(Date(l.ts))} • ${if (l.app == "WAB") "بزنس" else "واتساب"} • ${l.sender}${if (l.group.isNotEmpty()) " في ${l.group}" else ""}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text("← ${l.incoming}", style = MaterialTheme.typography.bodyMedium)
                        if (l.reply.isNotEmpty()) Text("→ ${l.reply}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "[${Engine.kindLabel(l.kind)}] ${l.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (l.kind == "ERROR") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (l.reply.isNotEmpty() && l.kind != "ERROR") {
                            TextButton(onClick = {
                                Store.saveTrain(Store.train + TrainEx(System.nanoTime(), l.incoming, l.reply))
                                Toast.makeText(ctx, "اتحفظ كمثال تدريب", Toast.LENGTH_SHORT).show()
                            }) { Text("🎓 احفظ كمثال تدريب") }
                        }
                    }
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("مسح السجل بالكامل؟") },
            confirmButton = { TextButton(onClick = { Store.clearLogs(); confirm = false }) { Text("مسح") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } }
        )
    }
}
