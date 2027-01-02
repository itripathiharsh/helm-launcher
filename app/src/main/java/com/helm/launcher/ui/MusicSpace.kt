package com.helm.launcher.ui

import kotlinx.coroutines.flow.collectLatest
import com.helm.launcher.Beats
import com.helm.launcher.BuildConfig
import com.helm.launcher.Curtain
import com.helm.launcher.data.Words
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.*
import com.helm.launcher.data.*
import com.helm.launcher.map.*
import com.helm.launcher.system.*
import com.helm.launcher.theme.*

import android.os.SystemClock
import kotlinx.coroutines.delay

@Composable
fun rememberTick(now: NowPlaying): Long {
    var tick by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val shown = LocalShown.current
    LaunchedEffect(now.playing, now.positionAt) { snapshotFlow { shown.value }.collectLatest { while (it) { tick = SystemClock.elapsedRealtime(); if (!now.playing) break; delay(1000) } } }
    return tick
}

fun clockOf(ms: Long): String = (ms / 1000).let { s -> if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }

@Composable
fun AlbumArt(now: NowPlaying, size: Dp, modifier: Modifier = Modifier, lift: Dp = 0.dp) {
    val t = LocalHelm.current
    if (t.look.art != ArtStyle.Cover || t.look.crisp) return ThemedArt(now, size, modifier, lift)
    val c = t.colors
    val shape = if (size > 140.dp) t.shape else t.smallShape
    Box(modifier.size(size).shadow(lift, shape).clip(shape).background(Brush.linearGradient(listOf(c.surfaceHigh, lerp(c.surfaceHigh, c.primary, 0.22f)))), Alignment.Center) {
        val art = now.art
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else HelmIcon(Icon.Music, c.primary, size * 0.40f)
    }
}

/** The song's own colours fill the room behind the player, kept dim enough for the text on top. */
@Composable
private fun Modifier.artLight(now: NowPlaying): Modifier {
    val t = LocalHelm.current
    val c = t.colors
    val glow = now.glow
    // Paper has no light behind it, and a coarse screen only shows the blur as bands.
    if (t.look.crisp || t.tile == TileStyle.Paper) return this
    return drawWithCache {
        // In the modern themes this is a card like the others, not the wall behind them.
        val base = if (t.look.family == Family.Modern || t.look.family == Family.Premium) c.surface else c.bg
        val shade = Brush.verticalGradient(listOf(base.copy(alpha = if (c.isLight) 0.80f else 0.66f), base.copy(alpha = if (c.isLight) 0.90f else 0.88f)))
        onDrawBehind {
            if (glow != null) {
                val s = maxOf(size.width, size.height)
                drawImage(glow, dstOffset = IntOffset(((size.width - s) / 2).toInt(), ((size.height - s) / 2).toInt()), dstSize = IntSize(s.toInt(), s.toInt()), filterQuality = FilterQuality.High)
                drawRect(shade)
            }
        }
    }
}

@Composable
fun SeekBar(k: Cockpit, now: NowPlaying, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val tick = rememberTick(now)
    val accent = c.primary
    val change by rememberUpdatedState(k::seek)
    Column(modifier.fillMaxWidth()) {
        Spacer(
            Modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = Words.tr("Song position") }
                .then(Modifier.dragLevel { change(it) })
                .drawBehind {
                    if (t.look.bar != BarStyle.Round) return@drawBehind level(t, now.progress(tick), 10.dp.toPx(), true)
                    val y = size.height / 2
                    val h = 10.dp.toPx()
                    val x = (size.width - h) * now.progress(tick)
                    drawLine(c.text.copy(alpha = 0.20f), Offset(h / 2, y), Offset(size.width - h / 2, y), h, StrokeCap.Round)
                    if (x > 0f) drawLine(accent, Offset(h / 2, y), Offset(h / 2 + x, y), h, StrokeCap.Round)
                    drawCircle(c.text, h * 1.05f, Offset(h / 2 + x, y))
                },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { HText(clockOf(now.position(tick)), t.body(19.sp, c.muted)); HText(clockOf(now.durationMs), t.body(19.sp, c.muted)) }
    }
}

@Composable
fun Transport(k: Cockpit, now: NowPlaying, big: Dp, side: Dp, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(big * 0.18f, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    val t = LocalHelm.current
    val c = t.colors
    if (t.look.face != FaceStyle.Flat || t.look.crisp) {
        // Round where the theme is round; otherwise the same keys as everywhere else in it.
        val shape = if (t.look.face == FaceStyle.Chrome || t.look.face == FaceStyle.Ink || t.look.face >= FaceStyle.Gel) CircleShape else t.smallShape
        val back = if (t.look.face == FaceStyle.Chrome || t.look.face == FaceStyle.Ink || t.look.face == FaceStyle.Neon) Color.Transparent else c.surfaceHigh
        val keys = t.look.face == FaceStyle.Key
        IconButton(Icon.Previous, "Previous track", if (keys) Modifier.weight(1f, false) else Modifier, size = side, iconSize = if (t.look.crisp) 36.dp else side * 0.48f, fill = back, onClick = k::mediaPrevious)
        Box(Modifier.size(if (keys) big * 1.15f else big, if (keys) side else big).tap(if (now.playing) "Pause" else "Play", shape, onClick = k::mediaPlayPause).semantics { contentDescription = Words.tr(if (now.playing) "Pause" else "Play") }.face(c.primary, shape), Alignment.Center) {
            HelmIcon(if (now.playing) Icon.Pause else Icon.Play, c.onPrimary, big * 0.46f)
        }
        return@Row IconButton(Icon.Next, "Next track", if (keys) Modifier.weight(1f, false) else Modifier, size = side, iconSize = if (t.look.crisp) 36.dp else side * 0.48f, fill = back, onClick = k::mediaNext)
    }
    IconButton(Icon.Previous, "Previous track", size = side, iconSize = side * 0.52f, onClick = k::mediaPrevious)
    Box(
        Modifier.size(big).tap(if (now.playing) "Pause" else "Play", CircleShape, onClick = k::mediaPlayPause).semantics { contentDescription = Words.tr(if (now.playing) "Pause" else "Play") }
            .shadow(if (big > 90.dp) 10.dp else 0.dp, CircleShape).background(Brush.verticalGradient(listOf(lerp(c.primary, Color.White, 0.14f), c.primary)), CircleShape),
        Alignment.Center,
    ) { HelmIcon(if (now.playing) Icon.Pause else Icon.Play, c.onPrimary, big * 0.46f) }
    IconButton(Icon.Next, "Next track", size = side, iconSize = side * 0.52f, onClick = k::mediaNext)
}

@Composable
fun MusicSpace(k: Cockpit, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    val now = k.now()
    val fresh = t.look.family != Family.Classic
    BoxWithConstraints(modifier.fillMaxSize().tileBody(t).clip(t.shape).artLight(now).padding(24.dp, if (fresh && LocalConfiguration.current.screenHeightDp < 560) 14.dp else 24.dp)) {
        val w = maxWidth
        val songs = k.songs().take(Plays.TOP)
        // The favourites get their own row only where the player keeps enough room; the star opens them everywhere.
        val strip = songs.isNotEmpty() && (maxHeight >= 640.dp || (maxHeight >= 480.dp && w > 470.dp && w > (maxHeight - STRIP) * 1.05f))
        val h = if (strip) maxHeight - STRIP else maxHeight
        if (!now.connected && !now.hasTrack) return@BoxWithConstraints Ask(Icon.Music, "Let Dashscape see what is playing. It then controls Spotify, YouTube Music, JioSaavn, radio and every other player from here.", "Allow", k::grantMedia)
        if (!now.hasTrack) return@BoxWithConstraints Players(k)
        var queue by remember { mutableStateOf(false) }
        var often by remember { mutableStateOf(false) }
        val sideBySide = w > h * 1.05f && w > 470.dp
        val list = now.queue.drop(if (now.queue.firstOrNull()?.current == true) 1 else 0)
        val roomForList = w > 900.dp && list.isNotEmpty()

        @Composable fun Words(m: Modifier, size: Int) = Column(m, Arrangement.spacedBy(6.dp)) {
            if (now.resting) Label("Last played", color = c.primary)
            Plain(now.title, t.title(size.sp), maxLines = if (fresh && h < 340.dp) 1 else 2)
            if (now.artist.isNotBlank()) Plain(now.artist, t.body((size * 0.66f).coerceAtLeast(21f).sp, c.muted))
        }

        @Composable fun Tools(m: Modifier = Modifier) = BoxWithConstraints(m.fillMaxWidth()) { val named = maxWidth > 400.dp; Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            val mine = songs.firstOrNull { it.pkg == now.pkg && it.title == now.title && it.artist == now.artist }
            if (mine?.pinned == true) IconButton(Icon.Bookmark, "Unpin this song", tint = c.primary, fill = c.text.copy(alpha = 0.12f)) { k.pinSong(mine, false) }
            else IconButton(Icon.Bookmark, "Pin this song") { k.pinCurrent() }
            now.sources.mapNotNull(k::appOf).take(4).forEachIndexed { i, app ->
                Row(
                    Modifier.height(Touch).tap(if (i == 0) "Open ${app.label}" else "Switch to ${app.label}") { if (i == 0) k.openPlayer() else k.useSource(app.pkg) }
                        .face(if (i == 0) c.text.copy(alpha = 0.12f) else Color.Transparent).padding(horizontal = 14.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) { AppIcon(app, 44.dp, k); if (i == 0 && named) Plain(app.label, t.body(20.sp)) }
            }
            if (songs.isNotEmpty()) IconButton(Icon.Star, "Most played") { often = true }
            IconButton(Icon.Sound, "Sound DNA", onClick = k::openSoundDna)
            now.extras.forEach { e -> Box(Modifier.size(Touch).tap(e.label) { k.extra(e.id) }.semantics { contentDescription = e.label }, Alignment.Center) { if (e.icon != null) Image(e.icon, null, Modifier.size(34.dp), colorFilter = ColorFilter.tint(c.text)) else HelmIcon(Icon.Star, c.text, 34.dp) } }
            if (list.isNotEmpty() && !roomForList) IconButton(Icon.Queue, if (queue) "Hide what is next" else "Show what is next", filled = queue) { queue = !queue }
        } }

        if (often) return@BoxWithConstraints Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { HText("Most played", t.title(28.sp), Modifier.weight(1f)); IconButton(Icon.Close, "Back to the player") { often = false } }
            Favourites(k, songs, Modifier.weight(1f)) { often = false }
        }
        if (queue && !roomForList) return@BoxWithConstraints Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { HText("Up next", t.title(28.sp), Modifier.weight(1f)); IconButton(Icon.Close, "Hide what is next") { queue = false } }
            UpNext(k, list, Modifier.weight(1f))
        }
        Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(36.dp)) {
            if (sideBySide) {
                val art = minOf(h, (if (roomForList) w - 340.dp else w) * 0.42f, 520.dp)
                val tight = h < 420.dp
                Row(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(32.dp), Alignment.CenterVertically) {
                    AlbumArt(now, art, Modifier.tap("Open player", t.shape, onClick = k::openPlayer), 18.dp)
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceEvenly) {
                        Words(Modifier.fillMaxWidth(), if (tight) 28 else 38)
                        if (now.durationMs > 0) SeekBar(k, now)
                        val room = w - art - 32.dp - if (roomForList) 340.dp else 0.dp
                        val big = minOf(if (tight) 88.dp else 116.dp, room * 0.32f).let { if (fresh) minOf(it, h - 226.dp).coerceAtLeast(64.dp) else it }
                        Transport(k, now, big, minOf(big * 0.80f, 92.dp).coerceAtLeast(64.dp), Modifier.fillMaxWidth())
                        Tools()
                    }
                }
            } else Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                val art = minOf(w, h - 370.dp)
                if (art > 110.dp) {
                    AlbumArt(now, art, Modifier.tap("Open player", t.shape, onClick = k::openPlayer), 18.dp)
                    Words(Modifier.fillMaxWidth(), 32)
                } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { AlbumArt(now, minOf(112.dp, w * 0.3f)); Words(Modifier.weight(1f), 26) }
                if (now.durationMs > 0) SeekBar(k, now)
                val big = if (fresh) minOf(104.dp, h - 276.dp).coerceAtLeast(72.dp) else 104.dp
                Transport(k, now, big, min(80.dp, big), Modifier.fillMaxWidth())
                Tools()
            }
            if (roomForList) Column(Modifier.width(304.dp).fillMaxHeight(), Arrangement.spacedBy(8.dp)) { Label("Up next"); UpNext(k, list, Modifier.weight(1f)) }
        }
        if (strip) FavouriteStrip(k, songs, Modifier.padding(top = 14.dp))
        }
    }
}

private val STRIP = 154.dp

@Composable
private fun Cover(k: Cockpit, song: Song, size: Dp) {
    val t = LocalHelm.current
    val c = t.colors
    val art by produceState<ImageBitmap?>(null, song.key, song.plays) { value = k.cover(song) }
    Box(Modifier.size(size).clip(t.smallShape).background(Brush.linearGradient(listOf(c.surfaceHigh, lerp(c.surfaceHigh, c.primary, 0.30f)))), Alignment.Center) {
        val a = art
        if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = t.artFilter()) else HelmIcon(if (song.isList) Icon.Queue else Icon.Music, c.primary, size * 0.42f)
        if (song.pinned && size < 100.dp) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).background(c.primary, CircleShape), Alignment.Center) { HelmIcon(Icon.Bookmark, c.onPrimary, 15.dp) }
    }
}

/** "Playlist" and "Album" are Dashscape's own words; an artist's name stays as it is. */
private val Song.by get() = if (isList) Words.tr(artist) else artist

/** The songs played most, one tap from playing. */
@Composable
private fun FavouriteStrip(k: Cockpit, songs: List<Song>, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Label(if (songs.any { it.pinned }) "Pinned and most played" else "Most played")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(songs, key = Song::key) { s ->
                Column(Modifier.width(112.dp).tap("Play ${s.title}") { k.playSong(s) }, Arrangement.spacedBy(4.dp)) { Cover(k, s, 80.dp); Plain(s.shortTitle, t.body(18.sp)) }
            }
        }
    }
}

/** Moves for as long as something is being started. */
@Composable
private fun Beating(curtain: Curtain?) {
    val c = LocalHelm.current.colors
    val ms by if (LocalMotion.current && LocalShown.current.value) produceState(0L) { while (true) withInfiniteAnimationFrameMillis { value = SystemClock.uptimeMillis() } } else remember { mutableLongStateOf(0L) }
    DisposableEffect(curtain) { onDispose { curtain?.beat = null } }
    Spacer(
        Modifier.size(62.dp, 34.dp).onGloballyPositioned { p ->
            val at = p.positionInWindow()
            curtain?.beat = Curtain.Beat(android.graphics.Rect(at.x.toInt(), at.y.toInt(), at.x.toInt() + p.size.width, at.y.toInt() + p.size.height), c.primary.toArgb())
        }.drawBehind {
            if (curtain?.posing?.value == true) return@drawBehind
            val w = size.width / (Beats.BARS * 2 - 1)
            for (i in 0 until Beats.BARS) { val h = size.height * Beats.height(i, ms); drawRoundRect(c.primary, Offset(i * 2 * w, (size.height - h) / 2), Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2)) }
        },
    )
}

/**
 * Says that a song or another navigation app is on its way. With [opening] another app is coming to the front: then the card
 * covers the cockpit, and Dashscape holds a picture of it before that app. Otherwise the cockpit can still be used around it.
 */
@Composable
fun Starting(k: Cockpit, song: Song?, place: com.helm.launcher.data.Place? = null, opening: Boolean = true, curtain: Curtain? = null) {
    val t = LocalHelm.current
    val c = t.colors
    var last by remember { mutableStateOf(song to place) }
    if (song != null || place != null) last = song to place
    AnimatedVisibility(song != null || place != null, enter = if (t.light) EnterTransition.None else fadeIn(tween(110)), exit = if (t.light) ExitTransition.None else fadeOut(tween(220))) {
        val (s, p) = last
        val cover = opening || s == null
        Box(Modifier.fillMaxSize().then(if (!cover) Modifier else Modifier.background(c.bg.copy(alpha = 0.72f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }), Alignment.Center) {
            Row(Modifier.widthIn(max = 680.dp).padding(24.dp).tileBody(t.copy(tileOpacity = 1f), highlighted = true).padding(24.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
                if (s != null) Cover(k, s, 148.dp) else Box(Modifier.size(148.dp).face(c.primary), Alignment.Center) { HelmIcon(Icon.Navigate, c.onPrimary, 64.dp) }
                Column(Modifier.weight(1f, false), Arrangement.spacedBy(8.dp)) {
                    HText(if (s != null) "Please wait, your music is starting" else "Please wait, your route is starting", t.title(28.sp), maxLines = 2)
                    Plain(if (s != null) listOf(s.shortTitle, s.by).filter(String::isNotBlank).joinToString(" · ") else Words.name(p?.name.orEmpty()), t.body(22.sp, c.muted), maxLines = 2)
                    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Beating(curtain)
                        s?.let { k.appOf(it.pkg)?.label }?.let { Plain(if (opening) Words.tr("Opening $it") else it, t.body(20.sp, c.muted)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Favourites(k: Cockpit, songs: List<Song>, modifier: Modifier, onPlay: () -> Unit) {
    val t = LocalHelm.current
    val c = t.colors
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "how") { HText("To pin a Spotify playlist or album, open it in Spotify, tap Share, then Dashscape.", t.label(), Modifier.padding(bottom = 6.dp), maxLines = 2) }
        items(songs, key = Song::key) { s ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = Touch).tap("Play ${s.title}") { k.playSong(s); onPlay() }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Cover(k, s, 68.dp)
                    Column(Modifier.weight(1f)) { Plain(s.title, t.body(22.sp)); PlainLabel(listOf(if (s.plays == 0) Words.tr("Pinned") else Words.tr(if (s.plays == 1) "1 play" else "${s.plays} plays"), s.by).filter(String::isNotBlank).joinToString(" · ")) }
                }
                IconButton(Icon.Bookmark, if (s.pinned) "Unpin ${s.title}" else "Pin ${s.title}", tint = if (s.pinned) c.primary else c.muted) { k.pinSong(s, !s.pinned) }
                IconButton(Icon.Close, "Remove ${s.title} from most played") { k.forgetSong(s) }
            }
        }
    }
}

@Composable
private fun UpNext(k: Cockpit, list: List<NowPlaying.Track>, modifier: Modifier) {
    val t = LocalHelm.current
    LazyColumn(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(list) { s ->
            Column(Modifier.fillMaxWidth().heightIn(min = Touch).tap("Play ${s.title}") { k.playItem(s.id) }.padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.Center) {
                Plain(s.title, t.body(21.sp)); if (s.artist.isNotBlank()) PlainLabel(s.artist)
            }
        }
    }
}

/** The light Dashscape can't know whether something plays, so it doesn't say that nothing does. */
internal val NOTHING_ON = if (BuildConfig.LIGHT) "Press play" else "Nothing playing"

/** Nothing on yet: every music app on the unit, one tap from playing. */
@Composable
private fun Players(k: Cockpit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp)) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { HText(if (BuildConfig.LIGHT) "Music" else "Nothing playing", t.title(34.sp)); HText("Press play, or pick a player", t.body(color = t.colors.muted), maxLines = 2) }
        if (!BuildConfig.LIGHT) IconButton(Icon.Play, "Play", size = 88.dp, iconSize = 42.dp, filled = true, onClick = k::mediaPlayPause)
    }
    if (BuildConfig.LIGHT) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        IconButton(Icon.Previous, "Previous track", iconSize = 38.dp, onClick = k::mediaPrevious)
        IconButton(Icon.Play, "Play or pause", size = 88.dp, iconSize = 42.dp, filled = true, onClick = k::mediaPlayPause)
        IconButton(Icon.Next, "Next track", iconSize = 38.dp, onClick = k::mediaNext)
    }
    val songs = k.songs().take(Plays.TOP)
    if (songs.isNotEmpty()) FavouriteStrip(k, songs)
    if (k.musicApps.isEmpty()) PillButton("Choose a music app", onClick = k::openPlayer)
    else FlowRow(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) {
        k.musicApps.forEach { app ->
            Column(Modifier.size(148.dp, 140.dp).tap(app.label) { k.launch(app) }.face(t.colors.surfaceHigh.copy(alpha = 0.7f)).padding(12.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                AppIcon(app, 68.dp, k); Plain(app.label, t.body(19.sp))
            }
        }
    }
}
