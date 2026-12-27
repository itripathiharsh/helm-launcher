package com.helm.launcher

import com.helm.launcher.data.FormFactor
import com.helm.launcher.data.GridEngine
import com.helm.launcher.data.LayoutPreset
import com.helm.launcher.data.Page
import com.helm.launcher.data.Side
import com.helm.launcher.data.Tile
import com.helm.launcher.data.WidgetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GridEngineTest {
    private val form = FormFactor.Landscape

    @Test fun everyPresetIsValidAndFillsTheFirstPage() {
        for (p in LayoutPreset.entries) for (f in FormFactor.entries) for (s in Side.entries) {
            p.pages(f, s).forEachIndexed { i, page ->
                assertTrue("$p $f $s page $i", GridEngine.isValid(page, f))
                val area = page.tiles.sumOf { it.w * it.h }
                assertEquals("$p $f page $i leaves a hole", f.cols * f.rows, area)
            }
        }
    }

    @Test fun droppingOnANeighbourSwapsThem() {
        val a = Tile(1, WidgetType.Clock, 0, 0, 4, 2)
        val b = Tile(2, WidgetType.Trip, 4, 0, 4, 2)
        val out = GridEngine.place(Page(listOf(a, b)), a.copy(x = 4), form)!!
        assertEquals(4, out.tiles.first { it.id == 1 }.x)
        assertEquals(0, out.tiles.first { it.id == 2 }.x)
    }

    @Test fun dropIsRefusedWhenNothingCanMove() {
        val full = Page(listOf(Tile(1, WidgetType.Music, 0, 0, 12, 4), Tile(2, WidgetType.Clock, 0, 4, 12, 2)))
        assertNull(GridEngine.place(full, full.tiles[0].copy(h = 6), form))
    }

    @Test fun resizeStopsAtTheNeighbourAndTheMinimum() {
        val page = Page(listOf(Tile(1, WidgetType.Clock, 0, 0, 4, 2), Tile(2, WidgetType.Trip, 6, 0, 4, 2)))
        assertEquals(6, GridEngine.resize(page, 1, 12, 2, form).tiles.first { it.id == 1 }.w)
        assertEquals(WidgetType.Clock.minW, GridEngine.resize(page, 1, 0, 0, form).tiles.first { it.id == 1 }.w)
    }

    @Test fun addingShrinksToFitThenGivesUp() {
        val nearlyFull = Page(listOf(Tile(1, WidgetType.Music, 0, 0, 12, 4), Tile(2, WidgetType.Clock, 0, 4, 10, 2)))
        val added = GridEngine.add(nearlyFull, WidgetType.Trip, form)
        assertNotNull(added)
        assertEquals(2, added!!.tiles.first { it.type == WidgetType.Trip }.w)
        assertNull(GridEngine.add(added, WidgetType.Clock, form))
    }

    @Test fun mirrorTwiceIsIdentity() {
        val p = LayoutPreset.Cockpit.pages(form, Side.Left)[0]
        assertEquals(p.tiles.toSet(), GridEngine.mirror(GridEngine.mirror(p, form), form).tiles.toSet())
    }

    @Test fun randomEditingNeverBreaksThePage() {
        val rnd = Random(42)
        for (f in FormFactor.entries) {
            var page = LayoutPreset.Control.pages(f, Side.Left)[0]
            repeat(3000) {
                val tile = page.tiles.randomOrNull(rnd)
                page = when (rnd.nextInt(5)) {
                    0 -> GridEngine.add(page, WidgetType.entries.random(rnd), f) ?: page
                    1 -> if (tile != null && page.tiles.size > 3) GridEngine.remove(page, tile.id) else page
                    2 -> if (tile != null) GridEngine.resize(page, tile.id, rnd.nextInt(-2, 20), rnd.nextInt(-2, 14), f) else page
                    else -> if (tile != null) GridEngine.place(page, tile.copy(x = rnd.nextInt(-5, 20), y = rnd.nextInt(-5, 14)), f) ?: page else page
                }
                assertTrue("step $it on $f", GridEngine.isValid(page, f))
            }
        }
    }

    @Test fun sanitiseRepairsRubbish() {
        val rubbish = Page(listOf(
            Tile(1, WidgetType.Music, -3, 9, 40, 1), Tile(1, WidgetType.Clock, 0, 0, 4, 2), Tile(2, WidgetType.Clock, 0, 0, 4, 2),
        ))
        val fixed = GridEngine.sanitise(rubbish, form)
        assertTrue(GridEngine.isValid(fixed, form))
        assertEquals(fixed.tiles.size, fixed.tiles.map { it.id }.toSet().size)
    }
}
