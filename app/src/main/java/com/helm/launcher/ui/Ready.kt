package com.helm.launcher.ui

import android.os.SystemClock
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.Page
import com.helm.launcher.data.Space
import com.helm.launcher.map.MapState
import com.helm.launcher.system.AppInfo
import com.helm.launcher.theme.LocalHelm
import kotlinx.coroutines.delay

/** Whether the page this is on can be seen, or only waits behind the one that can. */
internal val LocalShown = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

/** When a finger last touched the screen, so that nothing heavy is prepared in the middle of a swipe. */
internal object LastTouch { @Volatile var at = 0L }

/** Pages take memory. A unit with little of it keeps the map and the page in front, and builds nothing ahead. */
private val roomy = Runtime.getRuntime().maxMemory() >= 160L shl 20

/**
 * Every page, built once and then only shown. Building one takes a head unit a tenth of a second or more, and doing
 * that under the driver's finger was the lag. The others are built one by one while the car is parked and nobody touches the screen.
 */
@Composable
internal fun ReadyPages(
    k: Cockpit, map: MapState, space: Space, pages: List<Page>, form: FormFactor, pager: PagerState, moving: Boolean, apps: List<AppInfo>, actions: HomeActions, w: Dp, h: Dp,
) {
    val theme = LocalHelm.current
    val built = remember(theme, form, w, h) { linkedSetOf<Space>() }
    var more by remember(built) { mutableIntStateOf(0) }
    built += space
    if (!roomy) built.retainAll { it == space || it == Space.Map }
    LaunchedEffect(built, moving) {
        if (moving || !roomy) return@LaunchedEffect
        delay(5_000)
        for (s in Space.entries) {
            if (s in built) continue
            do delay(1_200) while (SystemClock.uptimeMillis() - LastTouch.at < 2_500)
            built += s; more++
        }
    }
    val latest = rememberUpdatedState(actions)
    val steady = remember { Steady { latest.value } }
    // Equal lists are the same list, so that a page behind has no reason to be worked out again.
    val board = remember(pages) { pages }
    val drawer = remember(apps) { apps }
    // Read here, so that a page built ahead is put in.
    val count = more
    Space.entries.forEach { s -> if (s in built && count >= 0) key(s) { Leaf(k, map, s, s == space, board, form, pager, moving, drawer, steady) } }
}

@Composable
private fun Leaf(k: Cockpit, map: MapState, s: Space, shown: Boolean, pages: List<Page>, form: FormFactor, pager: PagerState, moving: Boolean, apps: List<AppInfo>, actions: HomeActions) {
    val on = rememberUpdatedState(shown)
    val mine = remember(k) { Behind(k) }
    LaunchedEffect(mine) { snapshotFlow { if (on.value) mine.ask() else null }.collect { it?.let(mine::tell) } }
    CompositionLocalProvider(LocalShown provides on) {
        // A page behind keeps its place and size, but far outside the screen, where no finger and no key reaches it. It is also left
        // out of the picture: a weak graphics chip goes through everything that is in there, seen or not, thirty times a second.
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = if (on.value) 0f else -8f * size.height; clip = true }
            .drawWithContent { if (on.value) drawContent() }.graphicsLayer { }
            .focusProperties { onEnter = { if (!on.value) cancelFocusChange() } }.focusGroup()
            .then(if (shown) Modifier else Modifier.clearAndSetSemantics { })) { Body(mine, map, s, pages, form, pager, moving, apps, actions) }
    }
}

/** On its own, so that showing or hiding the page doesn't touch what is on it. */
@Composable
private fun Body(k: Cockpit, map: MapState, s: Space, pages: List<Page>, form: FormFactor, pager: PagerState, moving: Boolean, apps: List<AppInfo>, actions: HomeActions) =
    Spaces(k, map, s, pages, form, pager, false, false, moving, apps, actions, railItems(k, s, actions), Modifier)

/**
 * The cockpit as one page sees it. While the page is behind, speed, song and clock stop there. When it is shown it hears what is
 * new, and only what really changed is drawn again.
 */
private class Behind(k: Cockpit) : Cockpit by k {
    private inner class Rest<T>(val live: () -> T) { val state = mutableStateOf(live()); @Suppress("UNCHECKED_CAST") fun tell(v: Any?) { state.value = v as T } }
    private val all = mutableListOf<Rest<*>>()
    private fun <T> resting(live: () -> T): () -> T { val r = Snapshot.withoutReadObservation { Rest(live) }; all += r; return { r.state.value } }

    fun ask(): List<Any?> = all.map { it.live() }
    fun tell(now: List<Any?>) = all.forEachIndexed { i, r -> r.tell(now[i]) }

    override val drive = resting(k.drive)
    override val trip = resting(k.trip)
    override val now = resting(k.now)
    override val weather = resting(k.weather)
    override val minute = resting(k.minute)
    override val volume = resting(k.volume)
    override val brightness = resting(k.brightness)
    override val road = resting(k.road)
    override val health = resting(k.health)
    override val messages = resting(k.messages)
    override val songs = resting(k.songs)
}

/** Always the same object, whatever the screen around it does. */
private class Steady(private val a: () -> HomeActions) : HomeActions {
    override fun openSettings() = a().openSettings()
    override fun startEditing() = a().startEditing()
    override fun stopEditing() = a().stopEditing()
    override fun addWidget() = a().addWidget()
    override fun addPage() = a().addPage()
    override fun removePage(index: Int) = a().removePage(index)
    override fun undo() = a().undo()
    override fun changePage(index: Int, change: (Page) -> Page?) = a().changePage(index, change)
    override fun appMenu(app: AppInfo) = a().appMenu(app)
}
