package com.helm.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.helm.launcher.data.Space
import com.helm.launcher.data.Words
import com.helm.launcher.map.Guide
import com.helm.launcher.map.Trek
import com.helm.launcher.theme.CabinStyle
import com.helm.launcher.theme.GaugeStyle
import com.helm.launcher.theme.HelmTheme
import com.helm.launcher.theme.LocalHelm
import com.helm.launcher.theme.face
import com.helm.launcher.theme.kept
import com.helm.launcher.theme.still
import com.helm.launcher.theme.tileBody

/** The arrangements of the premium themes. As everywhere: what Dashscape doesn't know, it leaves out. */
@Composable
internal fun ShowCabin(c: Cabin, style: CabinStyle, w: Dp, h: Dp, bar: Dp) = when (style) {
    CabinStyle.Visor -> Visor(c, w, h)
    CabinStyle.Showroom -> Showroom(c, w, h)
    CabinStyle.Quarters -> Quarters(c, w, h, bar)
    CabinStyle.Parade -> Parade(c, w, h, bar)
    CabinStyle.Arena -> Arena(c, w, h, bar)
    CabinStyle.Trio -> Trio(c, w, h, bar)
    CabinStyle.Lens -> Lens(c, w, h, bar)
    CabinStyle.Atelier -> Atelier(c, w, h, bar)
    else -> Track(c, w, h, bar)
}

// Small parts.

/** An icon with a value and a word under it, as in the corners of a cockpit. */
@Composable
private fun Spot(icon: Icon, tint: Color, value: String, under: String, modifier: Modifier = Modifier) {
    val t = LocalHelm.current
    Row(modifier, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        HelmIcon(icon, tint, 34.dp)
        Column { Plain(value, t.title(21.sp)); HText(under, t.label(16.sp)) }
    }
}

@Composable
private fun ClockSpot(c: Cabin) { val (clock, date) = time(c.k); Spot(Icon.Clock, LocalHelm.current.colors.text, clock, date) }

@Composable
private fun SkySpot(c: Cabin) {
    // Without weather the corner stays empty and the other one stays where it is.
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled } ?: return Spacer(Modifier.size(1.dp))
    Spot(sky.sky.icon(sky.isDay), Color(0xFFF5B63F), c.k.config.temp(sky.tempC), sky.sky.label)
}

/** The first thing the car or the satellites really tell: fuel, battery, height. */
@Composable
private fun CarSpot(c: Cabin) {
    val t = LocalHelm.current
    val h = c.k.health()
    val up = c.k.drive().altitudeM
    val fuel = h.fuelPercent
    val volts = h.volts
    when {
        fuel != null -> Spot(Icon.Fuel, t.colors.primary, "$fuel%", "Fuel left")
        volts != null -> Spot(Icon.Battery, t.colors.primary, "%.1f V".format(volts), "Battery")
        up != null -> Spot(Icon.Compass, t.colors.primary, "${Math.round(up)} m", "Altitude")
    }
}

/** A small square of colour with a picture on it, at the head of a card. */
@Composable
private fun Badge(icon: Icon, color: Color, size: Dp = 44.dp) = Box(Modifier.size(size).background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.16f), color)), RoundedCornerShape(size * 0.24f)), Alignment.Center) { HelmIcon(icon, Color.White, size * 0.60f) }

/** One line at the top: date on the left, weather and clock on the right. */
@Composable
private fun Head(c: Cabin, high: Dp, modifier: Modifier = Modifier, middle: (@Composable () -> Unit)? = null) {
    val t = LocalHelm.current
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    val (clock, date) = time(c.k)
    Row(modifier.fillMaxWidth().height(high).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Plain(date, t.body(20.sp), Modifier.weight(1f))
        if (middle != null) middle()
        Row(Modifier.weight(1f), Arrangement.spacedBy(12.dp, Alignment.End), Alignment.CenterVertically) {
            if (sky != null) { HelmIcon(sky.sky.icon(sky.isDay), t.colors.muted, 28.dp, description = sky.sky.label); HText(c.k.config.temp(sky.tempC), t.body(20.sp)) }
            HText(clock, t.title(24.sp), Modifier.padding(start = 10.dp))
        }
    }
}

private val Cabin.choosing get() = onMap && (k.desk.searching || !k.drive().hasPermission || k.trek() is Trek.Ready || k.trek() is Trek.Failed)

/** Speed and what is playing in one panel, for screens too low for more. */
@Composable
private fun Side(c: Cabin, modifier: Modifier, framed: Boolean = true) = Tall(c, modifier, framed, clock = false)

@Composable
private fun InfoTile(icon: Icon, value: String, name: String, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    Column(modifier.face(c.surfaceHigh).padding(12.dp), Arrangement.SpaceBetween) {
        Box(Modifier.size(36.dp).background(if (c.isLight) c.text else c.primary, CircleShape), Alignment.Center) { HelmIcon(icon, if (c.isLight) Color.White else c.onPrimary, 22.dp) }
        Column { Plain(value, t.title(20.sp)); HText(name, t.label(16.sp)) }
    }
}

// The arrangements.

@Composable
private fun Showroom(c: Cabin, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val col = t.colors
    val gap = t.gap.dp
    val low = h < 560.dp
    val rail = if (low) 76.dp else 92.dp
    val side = (w * 0.27f).coerceIn(236.dp, 420.dp)
    val mapWide = w - rail - side - gap * 3
    val over = !low && mapWide >= 600.dp
    Sides(c.left, Modifier.fillMaxSize(), 0.dp,
        { ThemedRail(c.items, true, Modifier.width(rail).fillMaxHeight().background(if (col.isLight) Color.White.copy(alpha = 0.92f) else lerp(col.surface, col.surfaceHigh, 0.25f)).padding(vertical = if (h > 640.dp) 40.dp else if (low) 1.dp else 6.dp)) },
        {
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = gap, end = gap, bottom = gap)) {
                Head(c, if (low) 40.dp else 54.dp)
                Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
                    if (!c.panelled) null else ({
                        if (low) Side(c, Modifier.width(side).fillMaxHeight())
                        else Column(Modifier.width(side).fillMaxHeight().tileBody(t).padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = if (t.gauge == GaugeStyle.Garage) 14.dp else 0.dp), Arrangement.spacedBy(16.dp)) {
                            Speed(c, Modifier.weight(1f).fillMaxWidth())
                            if (c.onMap && over) Row(Modifier.fillMaxWidth().height(116.dp), Arrangement.spacedBy(12.dp)) {
                                val up = c.k.drive().altitudeM
                                InfoTile(Icon.Route, c.tripText(), "Trip", Modifier.weight(1f).fillMaxHeight())
                                if (up != null && side < 260.dp) InfoTile(Icon.Compass, "${Math.round(up)} m", "Altitude", Modifier.weight(1f).fillMaxHeight()) else InfoTile(Icon.Gauge, c.averageText(), "Average", Modifier.weight(1f).fillMaxHeight())
                            } else Box(Modifier.fillMaxWidth().shelf().padding(horizontal = 6.dp)) { Shelf(c.k, c.space, false, false) }
                        }
                    }),
                    {
                        if (!c.onMap) c.main(Modifier.weight(1f).fillMaxHeight().enter(c.space))
                        else Box(Modifier.weight(1f).fillMaxHeight()) {
                            val busy by remember(c.k, c.space) { derivedStateOf { c.choosing } }
                            val song = over && c.panelled && !busy
                            val wide = (mapWide * 0.34f).coerceIn(256.dp, 340.dp)
                            FramedMap(c, Modifier.fillMaxSize(), if (song) wide + 12.dp else 0.dp)
                            val m = Modifier.align(Alignment.BottomEnd).padding(14.dp).width(wide).height(if (h >= 690.dp) 184.dp else 100.dp).tileBody(t).padding(if (h >= 690.dp) 14.dp else 10.dp)
                            if (song) { if (h >= 690.dp) SongCard(c, m) else Player(c, m) }
                        }
                    },
                )
            }
        },
    )
}

/** Title, singer, keys and position, one under the other. */
@Composable
private fun SongCard(c: Cabin, modifier: Modifier) = Column(modifier, Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
    val t = LocalHelm.current
    val now = c.k.now()
    Column(Modifier.fillMaxWidth().tap("Open music") { c.k.show(Space.Music) }, horizontalAlignment = Alignment.CenterHorizontally) { Plain(now.title.ifBlank { Words.tr("Music") }, t.title(21.sp), align = TextAlign.Center); Plain(now.artist.ifBlank { Words.tr(NOTHING_ON) }, t.label(18.sp), align = TextAlign.Center) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        IconButton(Icon.Previous, "Previous track", iconSize = 30.dp, onClick = c.k::mediaPrevious)
        IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", filled = true, onClick = c.k::mediaPlayPause)
        IconButton(Icon.Next, "Next track", iconSize = 30.dp, onClick = c.k::mediaNext)
    }
    Position(now)
}

/** The song on its own cover, darkened so the words stay clear. */
@Composable
private fun CoverCard(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier) {
    val t = LocalHelm.current
    val now = c.k.now()
    val art = now.art
    val two = maxWidth < 250.dp
    Box(Modifier.fillMaxSize().kept().clip(t.shape).background(t.colors.surface)) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.62f)
        Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xC20A0B0D), Color(0x8C0A0B0D), Color(0xB80A0B0D)))))
        Spacer(Modifier.fillMaxSize().drawBehind { drawOutline(this, t) })
    }
    Column(Modifier.fillMaxSize().padding(14.dp), Arrangement.SpaceBetween) {
        Column(Modifier.fillMaxWidth().tap("Open music") { c.k.show(Space.Music) }, Arrangement.spacedBy(2.dp)) {
            if (this@BoxWithConstraints.maxHeight >= 230.dp) Box(Modifier.padding(bottom = 10.dp)) { Badge(Icon.Music, Color(0xFF1FA653)) }
            Plain(now.title.ifBlank { Words.tr("Music") }, t.title(22.sp, Color.White)); Plain(now.artist.ifBlank { Words.tr(NOTHING_ON) }, t.label(18.sp, Color(0xFFC9CCD2)))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            if (!two) IconButton(Icon.Previous, "Previous track", iconSize = 32.dp, tint = Color.White, onClick = c.k::mediaPrevious)
            IconButton(if (now.playing) Icon.Pause else Icon.Play, if (now.playing) "Pause" else "Play", iconSize = 42.dp, tint = Color.White, onClick = c.k::mediaPlayPause)
            IconButton(Icon.Next, "Next track", iconSize = 32.dp, tint = Color.White, onClick = c.k::mediaNext)
        }
    }
}

private fun drawOutline(d: androidx.compose.ui.graphics.drawscope.DrawScope, t: HelmTheme) = with(d) {
    drawRoundRect(lerp(t.colors.outline, t.colors.text, 0.12f), style = Stroke(1.6f * density), cornerRadius = CornerRadius(t.radius * density))
}

/** Places and people one tap away, as round keys in a card. */
@Composable
private fun GoCard(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier) {
    val t = LocalHelm.current
    val roomy = maxHeight >= 236.dp
    val across = if (maxWidth >= 78.dp * 3) 3 else 2
    Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween) {
        if (roomy) { Badge(Icon.Navigate, Color(0xFFF07A1E)); HText("Go to", t.title(22.sp)) }
        val keys = buildList<Triple<Icon, String, () -> Unit>> {
            listOf(Icon.Home to "Home", Icon.Work to "Work").forEachIndexed { i, (icon, plain) ->
                val p = c.k.config.places.getOrNull(i)
                add(Triple(icon, Words.name(p?.name?.ifBlank { null } ?: plain)) { if (p?.isSet == true) { c.k.show(Space.Map); c.k.navigate(p) } else c.k.editPlaces() })
            }
            nearby.take(3).forEach { n -> add(Triple(n.icon, Words.tr(n.title)) { c.k.show(Space.Map); c.k.desk.open(n.tag) }) }
            add(Triple(Icon.Phone, "Phone") { c.k.show(Space.Phone) })
        }
        for (r in 0..1) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { keys.drop(r * across).take(across).forEach { (icon, name, go) -> IconButton(icon, name, iconSize = 34.dp, onClick = go) } }
    }
}

/** The hour over a small earth. The dark half of it follows the time of day. */
@Composable
private fun EarthCard(c: Cabin, modifier: Modifier) = Box(modifier) {
    val t = LocalHelm.current
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    val (clock, date) = time(c.k)
    val part = remember(c.k.minute() / 600_000L) { java.util.Calendar.getInstance().run { timeInMillis = c.k.minute(); (get(java.util.Calendar.HOUR_OF_DAY) * 60 + get(java.util.Calendar.MINUTE)) / 1440f } }
    Spacer(Modifier.fillMaxSize().kept().clip(t.shape).drawWithCache {
        val r = minOf(size.width * 0.52f, size.height * 0.62f)
        val o = Offset(size.width * 0.56f, size.height + r * 0.22f)
        val ball = Path().apply { addOval(Rect(o, r)) }
        val all = still("earth ${(part * 144).toInt()}", t, 0f) {
            drawCircle(Brush.radialGradient(0.80f to Color(0xFF4FA8FF).copy(alpha = 0.50f), 0.90f to Color(0xFF2E7BE0).copy(alpha = 0.18f), 1f to Color.Transparent, center = o, radius = r * 1.22f), r * 1.22f, o)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF3E9BFF), Color(0xFF0F4FA8), Color(0xFF06265C)), o + Offset(-r * 0.3f, -r * 0.5f), r * 1.4f), r, o)
            clipPath(ball) {
                val rnd = kotlin.random.Random(21)
                for ((x, y, k) in listOf(Triple(-0.45f, -0.55f, 0.34f), Triple(-0.10f, -0.72f, 0.22f), Triple(0.30f, -0.40f, 0.36f), Triple(0.62f, -0.62f, 0.20f), Triple(-0.72f, -0.20f, 0.24f))) repeat(9) {
                    drawOval(Color(0xFF2F7F55).copy(alpha = 0.34f), Offset(o.x + r * (x + (rnd.nextFloat() - 0.5f) * k * 1.2f), o.y + r * (y + (rnd.nextFloat() - 0.5f) * k * 0.9f)), Size(r * k * (0.4f + rnd.nextFloat() * 0.5f), r * k * (0.25f + rnd.nextFloat() * 0.4f)))
                }
                repeat(26) { drawOval(Color.White.copy(alpha = 0.06f + rnd.nextFloat() * 0.14f), Offset(o.x - r + rnd.nextFloat() * 1.8f * r, o.y - r * 0.95f + rnd.nextFloat() * r), Size(r * (0.2f + rnd.nextFloat() * 0.5f), r * (0.02f + rnd.nextFloat() * 0.05f))) }
                // Noon is lit all over, midnight is a thin rim.
                val sun = 0.5f - part
                drawCircle(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0xF2020611), center = o + Offset(-sun * r * 2.6f, -r * 0.25f), radius = r * 1.55f), r * 1.6f, o)
            }
            drawCircle(Color(0xFF9AD0FF).copy(alpha = 0.65f), r, o, style = Stroke(1.6f * density))
        }
        onDrawBehind { all() }
    })
    Column(Modifier.padding(14.dp), Arrangement.spacedBy(3.dp)) {
        HText(clock, t.number(40.sp)); Plain(date, t.label(18.sp))
        if (sky != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { HelmIcon(sky.sky.icon(sky.isDay), t.colors.primary, 28.dp, description = sky.sky.label); HText(c.k.config.temp(sky.tempC), t.title(21.sp)) }
    }
}

@Composable
private fun Quarters(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val cards = w * (if (low && w < 960.dp) 0.34f else 0.44f)
    val going by remember(c.k) { derivedStateOf { c.k.trek() is Trek.Going } }
    val song = @Composable { m: Modifier -> if (c.onMap || c.space != Space.Music && !going) CoverCard(c, m) else Second(c, m) }
    val speed = @Composable { m: Modifier -> Speed(c, m.tileBody(t).padding(14.dp)) }
    Column(Modifier.fillMaxSize()) {
        Head(c, if (low) 40.dp else 50.dp, Modifier.padding(horizontal = 6.dp))
        // The speed stays at the driver's end of the cards.
        Sides(c.left, Modifier.weight(1f).fillMaxWidth().padding(start = gap, end = gap, bottom = gap), gap,
            if (!c.panelled) null else ({
                if (low && w < 960.dp) Column(Modifier.width(cards.coerceAtLeast(250.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) { speed(Modifier.weight(1f).fillMaxWidth()); song(Modifier.weight(1f).fillMaxWidth()) }
                else Sides(c.left, Modifier.width(cards.coerceIn(430.dp, 640.dp)).fillMaxHeight(), gap,
                    { Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) { speed(Modifier.weight(1f).fillMaxWidth()); EarthCard(c, Modifier.weight(1f).fillMaxWidth().tileBody(t)) } },
                    { Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) { song(Modifier.weight(1f).fillMaxWidth()); GoCard(c, Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(12.dp)) } },
                )
            }),
            { Centre(c, Modifier.weight(1f).fillMaxHeight()) },
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar - if (low) 0.dp else 6.dp))
    }
}

/** Today, as a leaf from a calendar. */
@Composable
private fun DateLeaf(c: Cabin, size: Dp) {
    val t = LocalHelm.current
    val at = java.util.Date(c.k.minute())
    val l = Words.locale
    Column(Modifier.size(size).clip(RoundedCornerShape(size * 0.22f)).background(Color(0xFFF3F4F6)), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(size * 0.32f).background(Color(0xFFD9453B)), Alignment.Center) { Plain(java.text.SimpleDateFormat("MMM", l).format(at), t.body(15.sp, Color.White)) }
        Box(Modifier.weight(1f), Alignment.Center) { Plain(java.text.SimpleDateFormat("d", l).format(at), t.number((size.value * 0.48f).sp, Color(0xFF1B1E24))) }
    }
}

@Composable
private fun Parade(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val col = t.colors
    val gap = t.gap.dp
    val low = h < 560.dp
    val strip = w >= 960.dp
    val pill = @Composable { Box(Modifier.background(col.bg.copy(alpha = 0.75f), CircleShape).padding(horizontal = 18.dp, vertical = 7.dp)) { Plain("${Words.tr("Trip")}  ${c.tripText()}", t.body(18.sp)) } }
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap)) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                if (low) Side(c, Modifier.width((w * 0.31f).coerceIn(236.dp, 380.dp)).fillMaxHeight())
                else Column(Modifier.width((w * 0.265f).coerceIn(250.dp, 420.dp)).fillMaxHeight().tileBody(t).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CompositionLocalProvider(LocalDialNote provides pill) { Speed(c, Modifier.weight(1f).fillMaxWidth()) }
                }
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (c.panelled && !low) SongBar(c, Modifier.fillMaxWidth().height(if (h > 680.dp) 112.dp else 98.dp))
                }
            },
            if (!strip) null else ({
                BoxWithConstraints(Modifier.width(92.dp).fillMaxHeight().background(lerp(col.surfaceHigh, col.primary, 0.10f), t.shape).padding(vertical = 10.dp), Alignment.TopCenter) {
                    val fit = ((maxHeight - 78.dp) / 84.dp).toInt().coerceIn(0, 5)
                    Column(Modifier.fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                        DateLeaf(c, 68.dp)
                        c.k.dockApps.take(fit).forEach { app -> Box(Modifier.size(Touch).tap(app.label) { c.k.launch(app) }, Alignment.Center) { AppIcon(app, 62.dp, c.k) } }
                    }
                }
            }),
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar + if (low) 0.dp else 4.dp), lead = if (w >= 960.dp) ({ BarClock(c) }) else null)
    }
}

/** Cover, song and keys in one low panel; on the music page the way takes its place. */
@Composable
private fun SongBar(c: Cabin, modifier: Modifier) {
    Second(c, modifier, 12.dp)
}

@Composable
private fun Arena(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    val three = c.panelled && c.onMap && w >= 1180.dp && !low
    Column(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        Head(c, if (low) 38.dp else 48.dp)
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!three) null else ({
                Column(Modifier.width((w * 0.225f).coerceIn(250.dp, 360.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Second(c, Modifier.weight(1f).fillMaxWidth())
                    RingCard(c, Modifier.fillMaxWidth().height(190.dp).tileBody(t).padding(14.dp))
                }
            }),
            if (!c.panelled) null else ({
                if (low) Side(c, Modifier.width((w * 0.33f).coerceIn(240.dp, 420.dp)).fillMaxHeight(), framed = false)
                else if (three) Speed(c, Modifier.width((w * 0.30f).coerceIn(340.dp, 560.dp)).fillMaxHeight())
                else Column(Modifier.width((w * 0.36f).coerceIn(300.dp, 420.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) { Speed(c, Modifier.weight(1f).fillMaxWidth()); Second(c, Modifier.fillMaxWidth().height(96.dp), 12.dp) }
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (three && h >= 640.dp) TrailCard(c, Modifier.fillMaxWidth().height(104.dp))
                }
            },
        )
        ThemedRail(c.items, false, Modifier.widthIn(max = 760.dp).fillMaxWidth().height(bar))
    }
}

/** A small ring with a value in it. */
@Composable
private fun Ring(part: Float, color: Color, value: String, name: String, size: Dp) {
    val t = LocalHelm.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(size), Alignment.Center) {
            Spacer(Modifier.fillMaxSize().kept(6.dp).drawBehind {
                val s = Stroke(this.size.minDimension * 0.075f, cap = StrokeCap.Round)
                val i = s.width / 2
                val box = Size(this.size.width - 2 * i, this.size.height - 2 * i)
                drawArc(lerp(t.colors.surfaceHigh, t.colors.outline, 0.4f), 0f, 360f, false, Offset(i, i), box, style = s)
                val a = 360f * part.coerceIn(0.01f, 1f)
                drawArc(color, -90f, a, false, Offset(i, i), box, alpha = 0.2f, style = Stroke(s.width * 2f, cap = StrokeCap.Round))
                drawArc(color, -90f, a, false, Offset(i, i), box, style = s)
            })
            Plain(value, t.title((size.value * 0.23f).coerceIn(17f, 34f).sp), align = TextAlign.Center)
        }
        HText(name, t.label(17.sp))
    }
}

/** What the ring on the far left can honestly show: the way done, else fuel, else the hour. */
@Composable
private fun WayRing(c: Cabin, size: Dp) {
    val col = LocalHelm.current.colors
    val trek = c.k.trek() as? Trek.Going
    val fuel = c.k.health().fuelPercent
    when {
        trek != null -> { val f = (trek.progress.done / (trek.progress.done + trek.progress.left).coerceAtLeast(1.0)).toFloat(); Ring(f, col.primary, "${Math.round(f * 100)}%", "Way done", size) }
        fuel != null -> Ring(fuel / 100f, col.primary, "$fuel%", "Fuel left", size)
        else -> { val m = (c.k.minute() / 60_000L % 60).toInt(); Ring(m / 60f, col.primary, time(c.k).first, "Time", size) }
    }
}

@Composable
private fun RingCard(c: Cabin, modifier: Modifier) = BoxWithConstraints(modifier) {
    val t = LocalHelm.current
    val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    val d = minOf(maxHeight - 32.dp, maxWidth * 0.44f)
    Row(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        WayRing(c, d)
        if (sky != null) Ring((sky.tempC + 10f) / 60f, t.map.route, c.k.config.temp(sky.tempC), sky.sky.label, d) else Ring((c.k.trip().averageMps * 3.6f / 120f).toFloat(), t.map.route, c.averageText(), "Average", d)
    }
}

/** The car in lines, with what is known about the drive at its four corners. */
@Composable
private fun CarLines(c: Cabin, modifier: Modifier, waves: Boolean) = BoxWithConstraints(modifier) {
    val t = LocalHelm.current
    val col = t.colors
    val beside = maxWidth >= 270.dp
    Spacer(Modifier.fillMaxSize().kept(16.dp).drawWithCache {
        val o = Offset(size.width / 2, size.height / 2)
        val high = minOf(size.height * (if (waves) 0.72f else 0.94f), size.width * (if (beside) 1.15f else 1.9f))
        val all = still("car lines $waves", t, 16 * density) {
            pool(o, minOf(high * 0.5f, size.width / 2 + 14 * density), col.primary.copy(alpha = 0.20f), 1f)
            CarTop(o, high, t.look.paint, t.look.signs).outline(this, lerp(col.muted, Color.White, 0.2f), lerp(col.bg, col.surface, 0.6f), col.primary, Color(0xFFFF3B34))
            if (waves) for (i in 0..2) {
                val r = high * (0.17f + 0.075f * i)
                for ((s, a) in listOf(-1f to -90f, 1f to 90f)) { val at = Offset(o.x, o.y + s * high * 0.42f); drawArc((if (s < 0) col.primary else Color(0xFFFF3B34)).copy(alpha = 0.85f - i * 0.27f), a - 42f, 84f, false, Offset(at.x - r, at.y - r * 0.62f), Size(2 * r, 1.24f * r), style = Stroke((3f - i * 0.6f) * density, cap = StrokeCap.Round)) }
            }
        }
        onDrawBehind { all() }
    })
    if (beside) {
        val up = c.k.drive().altitudeM
        val at = c.k.drive().headingDeg
        @Composable fun Say(v: String, n: String, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) { Plain(v, t.title(19.sp, col.primary)); HText(n, t.label(16.sp)) }
        Say(c.tripText(), "Trip", Modifier.align(Alignment.CenterStart).offset(y = -this.maxHeight * 0.20f)); Say(c.averageText(), "Average", Modifier.align(Alignment.CenterEnd).offset(y = -this.maxHeight * 0.20f))
        if (up != null) Say("${Math.round(up)} m", "Altitude", Modifier.align(Alignment.CenterStart).offset(y = this.maxHeight * 0.20f))
        if (at != null) Say("%03d°".format(Math.round(at).mod(360)), "Heading", Modifier.align(Alignment.CenterEnd).offset(y = this.maxHeight * 0.20f))
    }
}

@Composable
private fun Trio(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    // On a lower screen the song goes under the dial and leaves the map its height.
    val under = h < 690.dp
    val three = c.panelled && c.onMap && w >= 1180.dp && !low
    Column(Modifier.fillMaxSize().padding(gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                if (low) Side(c, Modifier.width((w * 0.32f).coerceIn(240.dp, 380.dp)).fillMaxHeight(), framed = false)
                else Column(Modifier.width((w * (if (three) 0.275f else 0.34f)).coerceIn(290.dp, 480.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    TopLine(c, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), 34f)
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    if (under) Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp) else WayStrip(c, Modifier.fillMaxWidth().tileBody(t).padding(horizontal = 18.dp, vertical = 12.dp))
                }
            }),
            if (!three) null else ({ CarLines(c, Modifier.width((w * 0.21f).coerceIn(230.dp, 340.dp)).fillMaxHeight(), true) }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (c.panelled && !under) Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp)
                }
            },
        )
        ThemedRail(c.items, false, Modifier.widthIn(max = 860.dp).fillMaxWidth().height(bar))
    }
}

@Composable
private fun WayStrip(c: Cabin, modifier: Modifier) = Box(modifier, Alignment.Center) {
    if (c.k.trek() is Trek.Going || c.k.health().fuelPercent != null) WayBar(c) else Stats(c, Modifier.fillMaxWidth())
}

@Composable
private fun Fact(icon: Icon, tint: Color, value: String, name: String) {
    val t = LocalHelm.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { HelmIcon(icon, tint, 38.dp); Column { Plain(value, t.title(23.sp)); HText(name, t.label(17.sp)) } }
}

@Composable
private fun Lens(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val col = t.colors
    val low = h < 560.dp
    val gap = if (low) 8.dp else t.gap.dp
    val three = c.panelled && w >= 1100.dp && !low
    val edge = if (low) 8.dp else 14.dp
    val round = if (low) 54.dp else 96.dp
    val head = if (low) 42.dp else 62.dp
    Spacer(Modifier.fillMaxSize().kept().drawWithCache {
        val e = edge.toPx()
        val r = CornerRadius(round.toPx())
        val body = Size(size.width - e, size.height - e)
        val glow = Brush.verticalGradient(listOf(lerp(col.primary, col.bg, 0.25f), lerp(col.primary, col.bg, 0.86f)), e, head.toPx() + e)
        val half = size.width * 0.36f
        val lip = Path().apply { val y = e; val b = head.toPx() + e * 0.5f; moveTo(size.width / 2 - half - b, y); lineTo(size.width / 2 + half + b, y); cubicTo(size.width / 2 + half + b * 0.4f, y, size.width / 2 + half + b * 0.4f, b, size.width / 2 + half - b * 0.4f, b); lineTo(size.width / 2 - half + b * 0.4f, b); cubicTo(size.width / 2 - half - b * 0.4f, b, size.width / 2 - half - b * 0.4f, y, size.width / 2 - half - b, y); close() }
        onDrawBehind {
            drawRoundRect(Brush.verticalGradient(listOf(col.bg, lerp(col.bg, col.surface, 0.6f))), Offset(e / 2, e / 2), body, r)
            drawPath(lip, glow)
            for ((k, a) in listOf(2.2f to 0.14f, 1f to 1f)) drawRoundRect(col.primary, Offset(e / 2, e / 2), body, r, style = Stroke(e * 0.75f * k), alpha = a)
        }
    })
    Column(Modifier.fillMaxSize().padding(horizontal = edge + 6.dp, vertical = edge), horizontalAlignment = Alignment.CenterHorizontally) {
        val sky = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
        val (clock, date) = time(c.k)
        Row(Modifier.fillMaxWidth(0.66f).height(head - 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (sky != null) { HelmIcon(sky.sky.icon(sky.isDay), Color.White, 28.dp, description = sky.sky.label); HText(c.k.config.temp(sky.tempC), t.title(21.sp, Color.White)) } }
            HText(clock, t.number(if (low) 26.sp else 32.sp, Color.White))
            Plain(date, t.title(20.sp, Color.White), Modifier.weight(1f), align = TextAlign.End)
        }
        Sides(c.left, Modifier.weight(1f).fillMaxWidth().padding(horizontal = if (low) 6.dp else 14.dp, vertical = 6.dp), gap,
            if (!three) null else ({
                Column(Modifier.width((w * 0.185f).coerceIn(200.dp, 300.dp)).fillMaxHeight().padding(vertical = 10.dp), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                    WayRing(c, minOf(w * 0.145f, h * 0.24f))
                    Column(Modifier.padding(start = 18.dp), Arrangement.spacedBy(if (h > 690.dp) 22.dp else 12.dp)) {
                        Fact(Icon.Route, col.secondary, c.tripText(), "Trip"); Fact(Icon.Gauge, col.text, c.averageText(), "Average")
                        c.k.drive().altitudeM?.let { Fact(Icon.Compass, col.text, "${Math.round(it)} m", "Altitude") }
                    }
                }
            }),
            if (!c.panelled) null else ({
                if (three) Speed(c, Modifier.width((w * 0.25f).coerceIn(280.dp, 440.dp)).fillMaxHeight())
                else Side(c, Modifier.width((w * 0.33f).coerceIn(236.dp, 400.dp)).fillMaxHeight(), framed = false)
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (three) Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp)
                }
            },
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth(if (low) 0.90f else 0.74f).height(if (low) 72.dp else bar - 6.dp))
    }
}

@Composable
private fun Atelier(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val gap = t.gap.dp
    val low = h < 560.dp
    // On a lower screen the song goes under the dial and leaves the map its height.
    val under = h < 690.dp
    val hour = remember(c.k.minute() / 3_600_000L) { java.util.Calendar.getInstance().run { timeInMillis = c.k.minute(); get(java.util.Calendar.HOUR_OF_DAY) } }
    Column(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = gap), Arrangement.spacedBy(gap), Alignment.CenterHorizontally) {
        Head(c, if (low) 38.dp else 52.dp) { if (w >= 900.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.size(14.dp).background(t.colors.primary, CircleShape)); HText(when (hour) { in 4..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }, t.body(20.sp, t.colors.muted)) } }
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!c.panelled) null else ({
                if (low) Side(c, Modifier.width((w * 0.32f).coerceIn(240.dp, 420.dp)).fillMaxHeight(), framed = false)
                else Column(Modifier.width((w * 0.41f).coerceIn(330.dp, 700.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    if (under) Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp) else WayStrip(c, Modifier.fillMaxWidth().tileBody(t).padding(horizontal = 20.dp, vertical = 14.dp))
                }
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (c.panelled && !under) Row(Modifier.fillMaxWidth().height(100.dp), Arrangement.spacedBy(gap)) {
                        Second(c, Modifier.weight(1.7f).fillMaxHeight(), 10.dp)
                        if (w >= 1100.dp) GoTiles(c, Modifier.weight(1f).fillMaxHeight(), 2)
                    }
                }
            },
        )
        ThemedRail(c.items, false, Modifier.widthIn(max = 940.dp).fillMaxWidth().height(bar))
    }
}

@Composable
private fun Track(c: Cabin, w: Dp, h: Dp, bar: Dp) {
    val t = LocalHelm.current
    val col = t.colors
    val gap = t.gap.dp
    val low = h < 560.dp
    // On a lower screen the song goes under the dial and leaves the map its height.
    val under = h < 690.dp
    val three = c.panelled && c.onMap && w >= 1180.dp && !low
    Column(Modifier.fillMaxSize().padding(start = gap, end = gap, bottom = gap), Arrangement.spacedBy(gap)) {
        Head(c, if (low) 38.dp else 46.dp) {
            val at = c.k.drive().headingDeg
            if (at != null) Row(Modifier.background(col.surfaceHigh, CircleShape).padding(horizontal = 20.dp, vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { HelmIcon(Icon.Compass, col.primary, 24.dp); HText(listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[Math.round(at / 45f).mod(8)] + " %03d°".format(Math.round(at).mod(360)), t.title(19.sp)) }
        }
        Sides(c.left, Modifier.weight(1f).fillMaxWidth(), gap,
            if (!three) null else ({
                Column(Modifier.width((w * 0.18f).coerceIn(210.dp, 320.dp)).fillMaxHeight().tileBody(t).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    HText("Drive", t.title(20.sp))
                    Spacer(Modifier.fillMaxWidth().height(3.dp).drawBehind { drawRect(col.outline, Offset(0f, size.height * 0.6f), Size(size.width, density)); drawRect(col.primary, size = Size(size.width * 0.24f, size.height)) })
                    CarLines(c, Modifier.weight(1f).fillMaxWidth(), false)
                    if (h > 640.dp) Rose({ c.k.drive().headingDeg }, Modifier.fillMaxWidth().height(134.dp))
                    Stats(c, Modifier.fillMaxWidth(), size = 19)
                }
            }),
            if (!c.panelled) null else ({
                if (low) Side(c, Modifier.width((w * 0.34f).coerceIn(250.dp, 440.dp)).fillMaxHeight(), framed = false)
                else Column(Modifier.width(minOf(w * (if (three) 0.36f else 0.40f), h - bar - gap * 2 - 46.dp)).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Speed(c, Modifier.weight(1f).fillMaxWidth())
                    if (under) Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp)
                }
            }),
            {
                Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(gap)) {
                    Centre(c, Modifier.weight(1f).fillMaxWidth())
                    if (c.panelled && !under) Second(c, Modifier.fillMaxWidth().height(100.dp), 12.dp)
                }
            },
        )
        ThemedRail(c.items, false, Modifier.fillMaxWidth().height(bar))
    }
}

// The six-sided cockpit.

/** The frame, worked out once for the whole screen in pixels. */
private class Shell(val w: Float, val h: Float, d: Float, val cut: Float, notch: Boolean) {
    /** No slant at all: a frame along the edge of the screen. */
    private val full = cut == 0f
    val m = (if (full) 3f else 7f) * d
    val nw = minOf(w * 0.135f, 190f * d)
    val nh = if (notch) minOf(h * 0.135f, 92f * d) else 0f
    val inner = shape(m + 5f * d, d)
    val outer = shape(m - 1f * d, d)
    /** Everything that is not cockpit. */
    val around = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(-2f, -2f, w + 2f, h + 2f)); addPath(inner) }
    private fun shape(e: Float, d: Float) = Path().apply {
        val c = w / 2
        val y = h / 2
        val r = if (full) 34f * d else minOf(cut * 0.42f, 62f * d) + 18f * d
        val s = r * 0.62f
        // Along the slanted side, the same length measured on the slope.
        val dx = cut / kotlin.math.hypot(cut, y - e); val dy = (y - e) / kotlin.math.hypot(cut, y - e)
        moveTo(e + cut + r, e)
        if (nh > 0) { val b = e + nh; val q = nh * 1.25f; lineTo(c - nw - q, e); cubicTo(c - nw - q * 0.35f, e, c - nw - q * 0.35f, b, c - nw + q * 0.25f, b); lineTo(c + nw - q * 0.25f, b); cubicTo(c + nw + q * 0.35f, b, c + nw + q * 0.35f, e, c + nw + q, e) }
        lineTo(w - e - cut - r, e); quadraticTo(w - e - cut, e, w - e - cut + dx * r, e + dy * r)
        lineTo(w - e - dx * s, y - dy * s); quadraticTo(w - e, y, w - e - dx * s, y + dy * s)
        lineTo(w - e - cut + dx * r, h - e - dy * r); quadraticTo(w - e - cut, h - e, w - e - cut - r, h - e)
        lineTo(e + cut + r, h - e); quadraticTo(e + cut, h - e, e + cut - dx * r, h - e - dy * r)
        lineTo(e + dx * s, y + dy * s); quadraticTo(e, y, e + dx * s, y - dy * s)
        lineTo(e + cut - dx * r, e + dy * r); quadraticTo(e + cut, e, e + cut + r, e); close()
    }
}

/**
 * The bezel and the line of light, painted once and then shown as a picture: its wide strokes run around the whole screen, and
 * a weak graphics chip needed a tenth of a second for them each time the map came or went. [from] is where this piece starts on the screen: over the map only that part is drawn again. */
@Composable
private fun ShellFrame(shell: (Float) -> Shell, whole: Boolean, from: Dp, top: Dp, modifier: Modifier) {
    val t = LocalHelm.current
    val c = t.colors
    Spacer(modifier.kept().clipToBounds().drawWithCache {
        val s = shell(density)
        val slate = Brush.verticalGradient(listOf(lerp(c.surfaceHigh, Color.White, 0.10f), c.surfaceHigh, lerp(c.surfaceHigh, c.bg, 0.6f)), 0f, s.h)
        val out = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(-2f, -2f, s.w + 2f, s.h + 2f)); addPath(s.outer) }
        val lip = Path().apply { val e = s.m + 5f * density; val b = s.h - e; val a = s.w * 0.20f; val y = b - (if (s.h < 560 * density) 7f else 17f) * density; moveTo(s.w / 2 - a, b); cubicTo(s.w / 2 - a * 0.7f, b, s.w / 2 - a * 0.7f, y, s.w / 2 - a * 0.45f, y); lineTo(s.w / 2 + a * 0.45f, y); cubicTo(s.w / 2 + a * 0.7f, y, s.w / 2 + a * 0.7f, b, s.w / 2 + a, b); close() }
        val x = from.toPx(); val y = top.toPx()
        val all = still("shell $whole $x $y ${s.w} ${s.h} ${s.cut}", t, 0f, large = true) {
            translate(-x, -y) {
                if (whole) { drawRect(c.bg, size = Size(s.w, s.h)); drawPath(s.inner, c.dusk(s.w, s.h)) }
                drawPath(s.around, slate)
                drawPath(out, lerp(c.bg, Color.Black, 0.45f))
                for ((k, a) in listOf(26f to 0.035f, 15f to 0.06f, 7f to 0.13f)) drawPath(s.inner, c.primary, alpha = a, style = Stroke(k * density))
                drawPath(s.inner, c.primary, style = Stroke(2.4f * density))
                if (whole) drawPath(lip, Brush.verticalGradient(listOf(c.primary, lerp(c.primary, Color.Black, 0.15f)), s.h - 34f * density, s.h))
            }
        }
        onDrawBehind { all() }
    })
}

/** The light inside the shell. */
private fun com.helm.launcher.theme.HelmColors.dusk(w: Float, h: Float) = Brush.radialGradient(listOf(lerp(bg, surface, 0.9f), bg), Offset(w / 2, h / 2), w * 0.5f)

/** The map runs out into the dark instead of ending at an edge: the light inside the shell, laid over the streets with a hole in it. */
@Composable
private fun Fade(shell: (Float) -> Shell, x: Dp, y: Dp, edge: Int = 0) {
    val t = LocalHelm.current
    val c = t.colors
    Spacer(Modifier.fillMaxSize().kept().drawWithCache {
        val s = shell(density)
        val dusk = c.dusk(s.w, s.h)
        val w = size.width; val h = size.height
        val clear = Color.Black.copy(alpha = 0f)
        // [edge] is the side where the map meets the frame itself (-1 left, 1 right): there it runs on to the very end.
        val sides = listOfNotNull(Brush.horizontalGradient(listOf(Color.Black, clear), 0f, w * 0.24f).takeIf { edge != -1 }, Brush.horizontalGradient(listOf(clear, Color.Black.copy(alpha = 0.8f)), w * 0.74f, w).takeIf { edge != 1 }, Brush.verticalGradient(listOf(Color.Black, clear), 0f, h * 0.22f), Brush.verticalGradient(listOf(clear, Color.Black), h * 0.78f, h))
        val all = Rect(0f, 0f, w, h)
        // Four see-through layers over the whole map, so these are painted once too.
        val dark = still("shell fade $edge ${x.toPx()} ${y.toPx()} ${s.w} ${s.h}", t, 0f, large = true) {
            for (side in sides) {
                drawContext.canvas.saveLayer(all, androidx.compose.ui.graphics.Paint())
                translate(-x.toPx(), -y.toPx()) { drawRect(dusk, size = Size(s.w, s.h)) }
                drawRect(side, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                drawContext.canvas.restore()
            }
        }
        onDrawBehind { dark() }
    })
}

/** The way left while a trip runs, else the drive so far, in the notch at the top. */
@Composable
private fun Notch(c: Cabin, high: Dp, wide: Dp) {
    val t = LocalHelm.current
    val going = c.k.trek() as? Trek.Going
    val (a, b) = if (going != null) { val (v, u) = minutes(going.progress.secondsLeft); val (d, du) = Guide.shown(going.progress.left, c.k.config.speedUnit); (Icon.Clock to "$v ${Words.tr(u)}") to (Icon.Pin to "$d ${Words.tr(du)}") }
    else (Icon.Route to c.tripText()) to (Icon.Gauge to c.averageText())
    Column(Modifier.width(wide).height(high), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        if (high >= 74.dp) HText(if (going != null) "Remaining to destination" else "This drive", t.label(17.sp, lerp(t.colors.muted, t.colors.text, 0.5f)))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((icon, text) in listOf(a, b)) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { HelmIcon(icon, lerp(t.colors.muted, t.colors.text, 0.5f), 25.dp); Plain(text, t.title(if (high >= 74.dp) 21.sp else 18.sp)) }
        }
    }
}

/** The next turn, small enough to stand under the number of the dial. */
@Composable
private fun TurnNote(c: Cabin) {
    val t = LocalHelm.current
    val going = c.k.trek() as? Trek.Going
    val outside = c.k.nextTurn()
    if (going == null && outside == null) return
    Column(Modifier.widthIn(max = 190.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (going != null) {
            val (d, u) = Guide.shown(going.progress.toNext, c.k.config.speedUnit)
            val next = going.progress.next
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Arrow(c.k, next?.turn ?: com.helm.launcher.map.Turn.Straight, 38.dp, Color.White); Plain("$d ${Words.tr(u)}", t.title(24.sp)) }
            Plain(next?.road?.ifEmpty { next.say(Words.hindi) } ?: Words.name(going.route.dest.name), t.label(17.sp), align = TextAlign.Center)
        } else if (outside != null) { Plain(outside.headline, t.title(22.sp)); Plain(outside.detail, t.label(17.sp), align = TextAlign.Center) }
    }
}

/** The song down the left of the cockpit, without any frame. */
@Composable
private fun OpenPlayer(c: Cabin, high: Dp, modifier: Modifier) = BoxWithConstraints(modifier, Alignment.Center) { Player(c, Modifier.fillMaxWidth().height(minOf(maxHeight, high))) }

@Composable
private fun Visor(c: Cabin, w: Dp, h: Dp) {
    val t = LocalHelm.current
    val col = t.colors
    val low = h < 560.dp
    val busy by remember(c.k, c.space) { derivedStateOf { c.choosing } }
    val open = c.onMap && !low
    val full = t.look.full
    val cut = if (full) 0.dp else if (open) w * 0.115f else w * 0.045f
    val shell = remember(w, h, cut) { { d: Float -> Shell(w.value * d, h.value * d, d, cut.value * d, true) } }
    val top = minOf(h * 0.135f, 92.dp) + 12.dp
    val ends = w >= 1160.dp && !low
    val foot = if (low) 86.dp else 96.dp
    ShellFrame(shell, true, 0.dp, 0.dp, Modifier.fillMaxSize())

    val note = t.gauge == GaugeStyle.Cockpit && c.panelled
    val dial = when { !c.panelled -> 0.dp; low -> (w * 0.32f).coerceIn(236.dp, 400.dp); else -> minOf(w * 0.33f, h - top - foot + 10.dp) }
    val song = open && c.panelled && w >= 1000.dp && !busy
    val player = if (song) (w * if (full) 0.205f else 0.175f).coerceIn(176.dp, 340.dp) else 0.dp
    val side = if (full) 22.dp else cut + 6.dp
    val lead = if (full) 26.dp else if (open) cut * 0.62f + 10.dp else side
    val near = lead + player + (if (song) 14.dp else 0.dp) + dial + 6.dp
    // Song, dial, map, as drawn: the map always opens towards the far end.
    if (c.onMap) {
        val high = h - top - foot + 26.dp
        val x = if (c.left) near else 0.dp
        Box(Modifier.offset(x = x, y = top - 6.dp).size(w - near, high)) {
            val safe = if (full) 22.dp else if (low) 26.dp else cut * 0.75f
            MapSpace(c.k, c.map, c.form, if (c.left) 6.dp else safe, if (c.left) safe else 6.dp, c.moving, top = if (low) 0.dp else 14.dp, bottom = if (low) 14.dp else 30.dp, quiet = note, veil = { Fade(shell, x, top - 6.dp, if (!full) 0 else if (c.left) 1 else -1) })
        }
    }
    val body: @Composable () -> Unit = {
        CompositionLocalProvider(LocalDialNote provides if (note) ({ TurnNote(c) }) else null) {
            Sides(c.left, Modifier.fillMaxSize().padding(start = if (c.left) lead else if (c.onMap) 0.dp else side, end = if (c.left) (if (c.onMap) 0.dp else side) else lead, top = top, bottom = foot), 14.dp,
                if (!song) null else ({ OpenPlayer(c, h * if (full) 0.62f else 0.54f, Modifier.width(player).fillMaxHeight()) }),
                if (!c.panelled) null else ({
                    Column(Modifier.width(dial).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) {
                        Speed(c, Modifier.weight(1f).fillMaxWidth())
                        if (!song) Box(Modifier.fillMaxWidth().padding(start = if (open && c.left) cut * 0.3f else 6.dp, end = if (open && !c.left) cut * 0.3f else 6.dp)) { Shelf(c.k, c.space, false, false) }
                    }
                }),
                { if (c.onMap) Spacer(Modifier.weight(1f)) else c.main(Modifier.weight(1f).fillMaxHeight().padding(top = 4.dp).enter(c.space)) },
            )
        }
    }
    body()
    if (c.onMap) VisorEdge(shell, if (c.left) near else 0.dp, top - 6.dp, w - near, h - top - foot + 26.dp, !c.left)

    // What stands around it: weather and car at the top, trip and clock at the foot.
    val inset = if (full) 34.dp else cut + if (low) 30.dp else 44.dp
    Box(Modifier.fillMaxWidth().height(top), Alignment.TopCenter) { Notch(c, top - 12.dp, minOf(w * 0.27f, 380.dp)) }
    if (w >= 960.dp && !low) Row(Modifier.fillMaxWidth().padding(horizontal = inset).padding(top = 26.dp), Arrangement.SpaceBetween) { SkySpot(c); if (ends) CarSpot(c) else ClockSpot(c) }
    else Row(Modifier.fillMaxWidth().padding(horizontal = inset).height(top - 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Small(c, true); Small(c, false) }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        Row(Modifier.fillMaxWidth().padding(horizontal = if (low && !full) 40.dp else inset).padding(bottom = if (low) 18.dp else 26.dp).height(if (low) 68.dp else 70.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            if (ends) Box(Modifier.width(150.dp)) { Spot(Icon.Car, Color(0xFF7FA9F0), c.tripText(), "Trip") }
            ThemedRail(c.items, false, Modifier.weight(1f).widthIn(max = 640.dp).fillMaxHeight())
            if (ends) Box(Modifier.width(150.dp), Alignment.CenterEnd) { ClockSpot(c) }
        }
    }
}

@Composable
private fun Small(c: Cabin, sky: Boolean) {
    val t = LocalHelm.current
    val s = c.k.weather()?.takeIf { c.k.config.weatherEnabled }
    if (!sky) return HText(time(c.k).first, t.title(26.sp))
    if (s != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { HelmIcon(s.sky.icon(s.isDay), Color(0xFFF5B63F), 30.dp, description = s.sky.label); HText(c.k.config.temp(s.tempC), t.title(22.sp)) } else Spacer(Modifier.size(1.dp))
}

/** The piece of the frame that lies over the map. */
@Composable
private fun VisorEdge(shell: (Float) -> Shell, x: Dp, y: Dp, w: Dp, h: Dp, flip: Boolean) = Box(Modifier.offset(x = x, y = y).size(w, h).graphicsLayer { scaleX = if (flip) -1f else 1f }) {
    // The shell is the same on both sides, so the other side is this one in a mirror.
    val full = with(androidx.compose.ui.platform.LocalDensity.current) { shell(1f).w.dp }
    ShellFrame(shell, false, full - w, y, Modifier.fillMaxSize())
}

/** The arrangement in miniature, for the theme gallery. */
@Composable
internal fun ShowSketch(t: HelmTheme, w: Dp, speed: @Composable (Modifier) -> Unit, map: @Composable (Modifier) -> Unit, rail: @Composable (Modifier, Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val gap = t.gap.dp
    val h = maxHeight
    val c = t.colors
    val road = @Composable { m: Modifier -> map(m.clip(t.shape)) }
    val rest = Modifier.fillMaxHeight()
    val song = @Composable { m: Modifier, tall: Boolean -> SketchPlayer(t, m.tileBody(t).padding(horizontal = 14.dp, vertical = 10.dp), tall) }
    val full = Modifier.fillMaxSize().padding(gap)
    @Composable fun Under(high: Dp = 72.dp, body: @Composable RowScope.() -> Unit) = Column(full, Arrangement.spacedBy(gap)) { Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap), content = body); rail(Modifier.fillMaxWidth().height(high), false) }
    when (t.look.cabin) {
        CabinStyle.Visor -> {
            val shell = remember(w, h) { { d: Float -> Shell(w.value * d, h.value * d, d, if (t.look.full) 0f else w.value * d * 0.115f, true) } }
            ShellFrame(shell, true, 0.dp, 0.dp, Modifier.fillMaxSize())
            val d = minOf(h * 0.70f, w * 0.44f)
            Box(Modifier.offset(x = w * 0.50f, y = h * 0.16f).size(w * 0.50f, h * 0.66f)) { map(Modifier.fillMaxSize()); Fade(shell, w * 0.50f, h * 0.16f, if (t.look.full) 1 else 0) }
            VisorEdge(shell, w * 0.50f, h * 0.16f, w * 0.50f, h * 0.66f, false)
            speed(Modifier.offset(x = w * 0.10f, y = h * 0.15f).size(d))
            Box(Modifier.fillMaxSize().padding(horizontal = w * 0.16f, vertical = 24.dp), Alignment.BottomCenter) { rail(Modifier.fillMaxWidth().height(56.dp), false) }
        }
        CabinStyle.Showroom -> Row(Modifier.fillMaxSize(), Arrangement.spacedBy(gap)) {
            rail(rest.width(80.dp).background(if (c.isLight) Color.White else lerp(c.surface, c.surfaceHigh, 0.25f)), true)
            speed(rest.width(w * 0.33f).padding(vertical = gap).tileBody(t).padding(start = 14.dp, end = 14.dp, bottom = 14.dp))
            Box(rest.weight(1f).padding(top = gap, bottom = gap, end = gap)) { road(Modifier.fillMaxSize()); song(Modifier.align(Alignment.BottomEnd).padding(10.dp).fillMaxWidth(0.8f).height(76.dp), false) }
        }
        CabinStyle.Quarters -> Column(Modifier.fillMaxSize()) {
            Row(Modifier.weight(1f).fillMaxWidth().padding(gap), Arrangement.spacedBy(gap)) { Column(rest.width(w * 0.40f), Arrangement.spacedBy(gap)) { speed(Modifier.weight(1f).fillMaxWidth().tileBody(t).padding(12.dp)); song(Modifier.fillMaxWidth().height(84.dp), false) }; road(rest.weight(1f)) }
            rail(Modifier.fillMaxWidth().height(70.dp), false)
        }
        CabinStyle.Parade -> Under(78.dp) { speed(rest.width(w * 0.36f).tileBody(t).padding(12.dp)); Column(rest.weight(1f), Arrangement.spacedBy(gap)) { road(Modifier.weight(1f).fillMaxWidth()); song(Modifier.fillMaxWidth().height(80.dp), false) } }
        CabinStyle.Arena -> Under { speed(rest.width(w * 0.42f)); Column(rest.weight(1f), Arrangement.spacedBy(gap)) { road(Modifier.weight(1f).fillMaxWidth()); song(Modifier.fillMaxWidth().height(80.dp), false) } }
        CabinStyle.Trio -> Under { speed(rest.width(w * 0.38f)); Spacer(rest.width(w * 0.16f).drawWithCache { val o = Offset(size.width / 2, size.height / 2); val car = CarTop(o, minOf(size.height * 0.9f, size.width * 1.9f), t.look.paint, t.look.signs); onDrawBehind { car.outline(this, lerp(c.muted, Color.White, 0.2f), c.surface, c.primary, Color(0xFFFF3B34)) } }); road(rest.weight(1f)) }
        CabinStyle.Lens -> Box(Modifier.fillMaxSize().drawBehind { drawRoundRect(c.primary, Offset(4 * density, 4 * density), Size(size.width - 8 * density, size.height - 8 * density), CornerRadius(54 * density), style = Stroke(8 * density)) }.padding(24.dp)) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp)) { Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(gap)) { speed(rest.width(w * 0.42f)); road(rest.weight(1f)) }; rail(Modifier.fillMaxWidth().height(60.dp), false) }
        }
        CabinStyle.Atelier -> Under(74.dp) { speed(rest.width(w * 0.44f)); Column(rest.weight(1f), Arrangement.spacedBy(gap)) { road(Modifier.weight(1f).fillMaxWidth()); song(Modifier.fillMaxWidth().height(82.dp), false) } }
        else -> Under { speed(rest.width(w * 0.50f)); Column(rest.weight(1f), Arrangement.spacedBy(gap)) { road(Modifier.weight(1f).fillMaxWidth()); song(Modifier.fillMaxWidth().height(80.dp), false) } }
    }
}
