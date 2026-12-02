package com.mas.stories

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color

val ArFont = FontFamily(
    Font(R.font.almarai_regular, FontWeight.Normal),
    Font(R.font.almarai_regular, FontWeight.Medium),
    Font(R.font.almarai_bold, FontWeight.Bold),
    Font(R.font.almarai_extrabold, FontWeight.ExtraBold)
)

private fun androidx.compose.ui.text.TextStyle.f() = copy(fontFamily = ArFont)

val Typo: Typography = Typography().let { b ->
    Typography(
        displayLarge = b.displayLarge.f(), displayMedium = b.displayMedium.f(), displaySmall = b.displaySmall.f(),
        headlineLarge = b.headlineLarge.f(), headlineMedium = b.headlineMedium.f(), headlineSmall = b.headlineSmall.f(),
        titleLarge = b.titleLarge.f(), titleMedium = b.titleMedium.f(), titleSmall = b.titleSmall.f(),
        bodyLarge = b.bodyLarge.f(), bodyMedium = b.bodyMedium.f(), bodySmall = b.bodySmall.f(),
        labelLarge = b.labelLarge.f(), labelMedium = b.labelMedium.f(), labelSmall = b.labelSmall.f()
    )
}

object Prefs {
    lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("stories", Context.MODE_PRIVATE) }
    fun pos(id: String, ep: Int) = sp.getInt("p_${id}_$ep", 0)
    fun dur(id: String, ep: Int) = sp.getInt("d_${id}_$ep", 0)
    fun save(id: String, ep: Int, position: Int, duration: Int) {
        sp.edit().putInt("p_${id}_$ep", position).putInt("d_${id}_$ep", duration).apply()
    }
    fun fav(id: String) = sp.getBoolean("f_$id", false)
    fun toggleFav(id: String) { sp.edit().putBoolean("f_$id", !fav(id)).apply() }
    fun theme() = sp.getInt("theme", 0)
    fun setTheme(t: Int) { sp.edit().putInt("theme", t).apply() }
    fun lastStory(): String? = sp.getString("last", null)
    fun setLast(id: String, ep: Int) { sp.edit().putString("last", id).putInt("lastep", ep).apply() }
    fun lastEp() = sp.getInt("lastep", 0)
    fun progress(id: String): Float {
        val s = Lib.byId(id)
        var done = 0f
        s.episodes.forEach { e ->
            val d = dur(id, e.n)
            if (d > 0) done += (pos(id, e.n).toFloat() / d).coerceIn(0f, 1f)
        }
        return if (s.episodes.isEmpty()) 0f else done / s.episodes.size
    }
}

sealed interface Route {
    data object Home : Route
    data class Detail(val id: String) : Route
    data class Play(val id: String, val ep: Int) : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        Prefs.init(this)
        val jump = intent.getStringExtra("open")
        val jumpEp = intent.getStringExtra("ep")?.toIntOrNull()
        val scr = intent.getStringExtra("scr")
        setContent {
            val systemDark = isSystemInDarkTheme()
            var mode by remember { mutableStateOf(Prefs.theme()) }
            val dark = when (mode) { 1 -> true; 2 -> false; else -> systemDark }
            var route by remember {
                mutableStateOf<Route>(
                    when {
                        jump != null && scr == "player" -> Route.Play(jump, jumpEp ?: 1)
                        jump != null && scr == "detail" -> Route.Detail(jump)
                        else -> Route.Home
                    }
                )
            }
            var tab by remember { mutableIntStateOf(if (scr == "fav") 1 else if (scr == "set") 2 else 0) }
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalDark provides dark
            ) {
                MaterialTheme(typography = Typo) {
                    Box(Modifier.fillMaxSize().background(bgColor())) {
                        when (val r = route) {
                            is Route.Play -> {
                                BackHandler { route = Route.Detail(r.id) }
                                PlayerScreen(r.id, r.ep) { route = Route.Detail(r.id) }
                            }
                            is Route.Detail -> {
                                BackHandler { route = Route.Home }
                                DetailScreen(r.id, onBack = { route = Route.Home }, onPlay = { ep -> route = Route.Play(r.id, ep) })
                            }
                            else -> Column(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) {
                                    when (tab) {
                                        0 -> HomeScreen(
                                            onOpen = { route = Route.Detail(it) },
                                            onPlay = { id, ep -> route = Route.Play(id, ep) },
                                            onTheme = { mode = if (mode == 1) 2 else 1; Prefs.setTheme(mode) }
                                        )
                                        1 -> FavoritesScreen(onOpen = { route = Route.Detail(it) })
                                        else -> SettingsScreen(mode) { m -> mode = m; Prefs.setTheme(m) }
                                    }
                                }
                                DockBar(
                                    listOf("🏠" to "الرئيسية", "❤️" to "المفضلة", "⚙️" to "إعدادات"),
                                    tab
                                ) { tab = it }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun shade(c: Color, a: Float) = c.copy(alpha = a)
