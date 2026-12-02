package com.mas.stories

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalContext

private fun fmt(s: Int): String {
    val m = s / 60
    val r = s % 60
    return "$m:${if (r < 10) "0$r" else "$r"}"
}

/* ---------------- shared pieces ---------------- */

@Composable
fun StoryCover(story: Story, modifier: Modifier = Modifier, radius: Int = 20) {
    Box(modifier.clip(RoundedCornerShape(radius.dp)).glass(radius)) {
        Image(
            painter = painterResource(story.cover),
            contentDescription = story.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.72f)
                )
            )
        )
    }
}

@Composable
fun StoryCard(story: Story, onOpen: (String) -> Unit) {
    Column(Modifier.pressScale { onOpen(story.id) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.78f)) {
            StoryCover(story, Modifier.fillMaxSize())
            Row(Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Pill(if (story.soon) "قريبًا" else "${story.episodes.size} حلقة", story.color)
            }
            Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                Text(story.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(story.tagline, color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(story.category, color = accent(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(" • ", color = subColor(), fontSize = 11.sp)
            Text(story.audience, color = subColor(), fontSize = 11.sp)
        }
    }
}

@Composable
fun HeroCard(story: Story, onOpen: (String) -> Unit, onPlay: (String, Int) -> Unit) {
    Box(Modifier.fillMaxWidth().height(232.dp).clip(RoundedCornerShape(26.dp)).pressScale { onOpen(story.id) }) {
        Image(
            painter = painterResource(R.drawable.hero_hh),
            contentDescription = story.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.10f),
                    0.55f to Color.Black.copy(alpha = 0.28f),
                    1f to Color.Black.copy(alpha = 0.90f)
                )
            )
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(14.dp).clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("مميز", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(story.category, story.color)
                Spacer(Modifier.width(6.dp))
                Pill("${story.episodes.size} حلقات", Color(0xFF4ADE80))
            }
            Spacer(Modifier.height(8.dp))
            Text(story.title, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
            Text(story.tagline, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.height(42.dp).clip(RoundedCornerShape(50)).background(Grad)
                        .pressScale { onPlay(story.id, 1) }
                        .padding(horizontal = 22.dp),
                    contentAlignment = Alignment.Center
                ) { Text("▶  شاهد الآن", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.height(42.dp).clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                        .pressScale { onOpen(story.id) }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) { Text("التفاصيل", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
fun CategoryRow(selected: String, onSelect: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Lib.categories) { c ->
            val on = c == selected
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) Grad else Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f))))
                    .border(0.8.dp, if (on) Color.Transparent else hairline(), RoundedCornerShape(50))
                    .pressScale { onSelect(c) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { Text(c, color = if (on) Color.White else textColor(), fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium) }
        }
    }
}

@Composable
fun ContinueCard(story: Story, ep: Episode, onPlay: (String, Int) -> Unit) {
    val d = Prefs.dur(story.id, ep.n)
    val p = if (d > 0) Prefs.pos(story.id, ep.n).toFloat() / d else 0f
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).glass(18).pressScale { onPlay(story.id, ep.n) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            Image(painterResource(ep.thumb), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
            Box(Modifier.align(Alignment.Center).size(30.dp).clip(CircleShape).background(Grad), contentAlignment = Alignment.Center) {
                Text("▶", color = Color.White, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(story.title, color = textColor(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(ep.title, color = subColor(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(if (LocalDark.current) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f))) {
                Box(Modifier.fillMaxWidth(p.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Grad))
            }
            Spacer(Modifier.height(4.dp))
            Text(if (p > 0.01f) "كمّلت ${(p * 100).toInt()}%" else "لسه ما بدأتش", color = accent(), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/* ---------------- home ---------------- */

@Composable
fun HomeScreen(onOpen: (String) -> Unit, onPlay: (String, Int) -> Unit, onTheme: () -> Unit) {
    var cat by remember { mutableStateOf("الكل") }
    val list = if (cat == "الكل") Lib.stories else Lib.stories.filter { it.category == cat }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("MAS STORIES", color = accent(), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text("حكايات", color = textColor(), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Text("قصص مصورة بصوت وصورة، للأطفال والكبار", color = subColor(), fontSize = 12.sp)
            }
            Box(
                Modifier.size(38.dp).clip(CircleShape).glass(50).pressScale(onTheme),
                contentAlignment = Alignment.Center
            ) { Text(if (LocalDark.current) "☀️" else "🌙", fontSize = 15.sp) }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.padding(horizontal = 20.dp)) { Reveal(0) { HeroCard(Lib.hh, onOpen, onPlay) } }
        Spacer(Modifier.height(18.dp))
        val last = Prefs.lastStory()
        if (last != null && Lib.stories.any { it.id == last }) {
            val st = Lib.byId(last)
            val ep = st.episodes.firstOrNull { it.n == Prefs.lastEp() } ?: st.episodes.firstOrNull()
            if (ep != null) {
                SectionTitle("⏱", "كمّل من حيث ما وقفت")
                Spacer(Modifier.height(8.dp))
                Reveal(1) { ContinueCard(st, ep, onPlay) }
                Spacer(Modifier.height(18.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("الأقسام", color = textColor(), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(8.dp))
        CategoryRow(cat) { cat = it }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("المكتبة", color = textColor(), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            Text("${list.size} حكاية", color = subColor(), fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        val rows = list.chunked(2)
        rows.forEachIndexed { ri, pair ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { st ->
                    Box(Modifier.weight(1f)) { Reveal(ri) { StoryCard(st, onOpen) } }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}

/* ---------------- detail ---------------- */

@Composable
fun DetailScreen(id: String, onBack: () -> Unit, onPlay: (Int) -> Unit) {
    val story = Lib.byId(id)
    var fav by remember { mutableStateOf(Prefs.fav(id)) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(250.dp)) {
            Image(painterResource(story.cover), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.6f to Color.Black.copy(alpha = 0.25f), 1f to bgColor())
                )
            )
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f)).pressScale(onBack), contentAlignment = Alignment.Center) {
                    Text("→", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f)).pressScale {
                        Prefs.toggleFav(id); fav = !fav
                    }, contentAlignment = Alignment.Center
                ) { Text(if (fav) "❤️" else "🤍", fontSize = 15.sp) }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(story.category, story.color)
                    Spacer(Modifier.width(6.dp))
                    Pill(story.audience, Color(0xFF4ADE80))
                    Spacer(Modifier.width(6.dp))
                    Pill(if (story.soon) "قريبًا" else "${story.episodes.size} حلقات", Color(0xFFF5C77E))
                }
                Spacer(Modifier.height(8.dp))
                Text(story.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(story.tagline, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp)
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(story.desc, color = subColor(), fontSize = 13.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(18.dp))
            if (story.soon) {
                Box(Modifier.fillMaxWidth().glass(20).padding(18.dp)) {
                    Column {
                        Text("الحلقات قادمة", color = textColor(), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(4.dp))
                        Text("بنشتغل على الحلقة الأولى من الحكاية دي. أول ما تجهز هتلاقيها هنا.", color = subColor(), fontSize = 12.5.sp)
                    }
                }
            } else {
                SectionTitle("🎬", "الحلقات")
                Spacer(Modifier.height(10.dp))
                story.episodes.forEach { ep ->
                    EpisodeRow(story, ep) { onPlay(ep.n) }
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun EpisodeRow(story: Story, ep: Episode, onPlay: () -> Unit) {
    val d = Prefs.dur(story.id, ep.n)
    val p = if (d > 0) Prefs.pos(story.id, ep.n).toFloat() / d else 0f
    Row(Modifier.fillMaxWidth().glass(18).pressScale(onPlay).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(126.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            Image(painterResource(ep.thumb), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.20f)))
            Box(Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape).background(Grad), contentAlignment = Alignment.Center) {
                Text("▶", color = Color.White, fontSize = 13.sp)
            }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(5.dp).clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 7.dp, vertical = 2.dp)
            ) { Text(fmt(ep.seconds), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(ep.title, color = textColor(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(ep.sub, color = subColor(), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (p > 0.01f) {
                Spacer(Modifier.height(7.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Grad))
                }
            }
        }
    }
}

/* ---------------- player ---------------- */

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(id: String, epN: Int, onBack: () -> Unit) {
    val story = Lib.byId(id)
    val ep = story.episodes.firstOrNull { it.n == epN } ?: story.episodes.first()
    val ctx = LocalContext.current
    val startAt = Prefs.pos(id, ep.n)
    var ended by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri("asset:///" + ep.video))
            prepare()
            if (startAt > 3000) seekTo(startAt.toLong())
            playWhenReady = true
        }
    }
    LaunchedEffect(Unit) { Prefs.setLast(id, ep.n) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    ended = true
                    Prefs.save(id, ep.n, 0, 0)
                }
            }
        }
        player.addListener(l)
        onDispose {
            if (!ended) {
                val pos = player.currentPosition.toInt()
                val dur = player.duration
                Prefs.save(id, ep.n, pos, if (dur > 0) dur.toInt() else 0)
            }
            player.release()
        }
    }
    val exo = player
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    keepScreenOn = true
                    setPlayer(exo)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).pressScale(onBack), contentAlignment = Alignment.Center) {
                Text("→", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(story.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(ep.title + " • " + fmt(ep.seconds), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
            }
        }
        if (ended) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.86f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("خلصت الحلقة", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(6.dp))
                    Text("تحب تشوف اللي بعدها؟", color = Color.White.copy(alpha = 0.7f), fontSize = 12.5.sp)
                    Spacer(Modifier.height(16.dp))
                    val next = story.episodes.firstOrNull { it.n == ep.n + 1 }
                    if (next != null) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(Grad).pressScale {
                                ended = false
                                onBack()
                            }.padding(horizontal = 26.dp, vertical = 13.dp)
                        ) { Text("الحلقة اللي بعدها", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).pressScale {
                            ended = false
                            player.seekTo(0); player.play()
                        }.padding(horizontal = 22.dp, vertical = 11.dp)
                    ) { Text("من الأول", color = Color.White, fontSize = 13.sp) }
                }
            }
        }
    }
}

/* ---------------- favourites + settings ---------------- */

@Composable
fun FavoritesScreen(onOpen: (String) -> Unit) {
    val favs = Lib.stories.filter { Prefs.fav(it.id) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
        PageHeader("MAS STORIES", "المفضلة", "الحكايات اللي حبيتها")
        if (favs.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🤍", fontSize = 40.sp)
                Spacer(Modifier.height(10.dp))
                Text("لسه مفيش حكايات في المفضلة", color = textColor(), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(4.dp))
                Text("دوس على القلب في أي حكاية وهتلاقيها هنا", color = subColor(), fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        } else {
            favs.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { st -> Box(Modifier.weight(1f)) { StoryCard(st, onOpen) } }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun SettingsScreen(mode: Int, onMode: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState())) {
        PageHeader("MAS STORIES", "إعدادات", "شكل التطبيق ومعلومات عنه")
        Column(Modifier.padding(horizontal = 20.dp)) {
            SectionTitle("🎨", "المظهر")
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().glass(18).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("تلقائي", "غامق", "فاتح").forEachIndexed { i, label ->
                    val on = mode == i
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (on) Grad else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                            .pressScale { onMode(i) }.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(label, color = if (on) Color.White else subColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(20.dp))
            SectionTitle("📚", "المكتبة")
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().glass(18).padding(16.dp)) {
                Column {
                    Text("${Lib.stories.count { !it.soon }} حكاية متاحة • ${Lib.stories.sumOf { it.episodes.size }} حلقة", color = textColor(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("بنضيف حلقات جديدة كل فترة. التطبيق بيشتغل من غير إنترنت.", color = subColor(), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            SectionTitle("ℹ️", "عن التطبيق")
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().glass(18).padding(16.dp)) {
                Column {
                    Text("حكايات MAS", color = textColor(), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text("قصص مصورة بالصوت والصورة بالعامية المصرية، مقسمة لأقسام: قيم، مغامرات، ديني، وأطفال. من MAS STORE.", color = subColor(), fontSize = 12.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("الإصدار 1.0", color = accent(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
