package com.autoreply.ai

import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection

object Ui {
    var tick by mutableIntStateOf(0)
    val accents = listOf(0xFF25D366L, 0xFF1E88E5L, 0xFF8E24AAL, 0xFFF4511EL, 0xFFE91E63L, 0xFF00897BL)
    val accentNames = listOf("أخضر", "أزرق", "بنفسجي", "برتقالي", "وردي", "تيل")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { Root() } }
    }

    override fun onResume() {
        super.onResume()
        Ui.tick++
        try {
            NotificationListenerService.requestRebind(ComponentName(this, NotifListener::class.java))
        } catch (e: Exception) { }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = when (S.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    val accent = Color(Ui.accents[S.accent.coerceIn(0, Ui.accents.size - 1)])
    val scheme = when {
        S.dynamicColor && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = accent, secondary = accent, tertiary = accent)
        else -> lightColorScheme(primary = accent, secondary = accent, tertiary = accent)
    }
    val dir = if (S.forceRtl) LayoutDirection.Rtl else LocalLayoutDirection.current
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalLayoutDirection provides dir,
        LocalDensity provides Density(d.density, S.fontScale)
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

@Composable
fun Root() {
    var tab by remember { mutableIntStateOf(0) }
    val items: List<Pair<String, ImageVector>> = listOf(
        "الرئيسية" to Icons.Default.Home,
        "المحادثات" to Icons.Default.Person,
        "القواعد" to Icons.Default.List,
        "الذكاء" to Icons.Default.Star,
        "السجل" to Icons.Default.Email,
        "الإعدادات" to Icons.Default.Settings
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                items.forEachIndexed { i, it ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(it.second, contentDescription = it.first) },
                        label = { Text(it.first) }
                    )
                }
            }
        }
    ) { pad ->
        when (tab) {
            0 -> HomeScreen(pad)
            1 -> ChatsScreen(pad)
            2 -> RulesScreen(pad)
            3 -> AiHub(pad)
            4 -> LogsScreen(pad)
            else -> SettingsScreen(pad)
        }
    }
}
