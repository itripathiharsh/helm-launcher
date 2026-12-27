package com.helm.launcher.data

import com.helm.launcher.data.WidgetType.*

/** Ready-made dashboards. Written for a left-side driver; [pages] mirrors them for right-hand drive. */
enum class LayoutPreset(val title: String, val blurb: String) {
    Cockpit("Cockpit", "Big speed gauge, music and navigation"),
    Navigator("Navigator", "Destinations first, everything else to the side"),
    Studio("Studio", "Large now-playing with quick controls"),
    Calm("Calm", "Just the time, speed and music"),
    Control("Control room", "A bit of everything on one page");

    fun pages(form: FormFactor, side: Side): List<Page> {
        val raw = when (form) {
            FormFactor.Landscape -> landscape()
            FormFactor.UltraWide -> ultraWide()
            FormFactor.Portrait -> portrait()
        }
        return if (side == Side.Right) raw.map { GridEngine.mirror(it, form) } else raw
    }

    private fun landscape(): List<Page> = when (this) {
        Cockpit -> listOf(
            page(t(Speed, 0, 0, 5, 6), t(Clock, 5, 0, 4, 2), t(Weather, 9, 0, 3, 2), t(Music, 5, 2, 7, 2), t(Navigate, 5, 4, 7, 2)),
            page(t(Apps, 0, 0, 7, 6), t(Trip, 7, 0, 5, 3), t(Quick, 7, 3, 5, 3)),
        )
        Navigator -> listOf(
            page(t(Navigate, 0, 0, 7, 4), t(Music, 0, 4, 7, 2), t(Speed, 7, 0, 5, 4), t(Clock, 7, 4, 5, 2)),
            page(t(Trip, 0, 0, 6, 3), t(Compass, 6, 0, 3, 3), t(Parking, 9, 0, 3, 3), t(Apps, 0, 3, 7, 3), t(Quick, 7, 3, 5, 3)),
        )
        Studio -> listOf(
            page(t(Music, 0, 0, 8, 4), t(Clock, 8, 0, 4, 2), t(Speed, 8, 2, 4, 4), t(Quick, 0, 4, 8, 2)),
            page(t(Apps, 0, 0, 8, 6), t(Navigate, 8, 0, 4, 3), t(Weather, 8, 3, 4, 3)),
        )
        Calm -> listOf(
            page(t(Clock, 0, 0, 7, 4), t(Speed, 7, 0, 5, 4), t(Music, 0, 4, 12, 2)),
            page(t(Navigate, 0, 0, 7, 3), t(Weather, 7, 0, 5, 3), t(Trip, 0, 3, 7, 3), t(Parking, 7, 3, 5, 3)),
        )
        Control -> listOf(
            page(
                t(Speed, 0, 0, 4, 4), t(Music, 4, 0, 5, 3), t(Clock, 9, 0, 3, 2), t(Weather, 9, 2, 3, 2),
                t(Navigate, 4, 3, 5, 3), t(Trip, 0, 4, 4, 2), t(Quick, 9, 4, 3, 2),
            ),
            page(t(Apps, 0, 0, 8, 6), t(Compass, 8, 0, 4, 3), t(Parking, 8, 3, 4, 3)),
        )
    }

    private fun ultraWide(): List<Page> = when (this) {
        Cockpit -> listOf(
            page(t(Speed, 0, 0, 5, 6), t(Navigate, 5, 0, 7, 3), t(Music, 5, 3, 7, 3), t(Clock, 12, 0, 6, 2), t(Weather, 12, 2, 6, 2), t(Trip, 12, 4, 6, 2)),
            page(t(Apps, 0, 0, 10, 6), t(Quick, 10, 0, 8, 3), t(Compass, 10, 3, 4, 3), t(Parking, 14, 3, 4, 3)),
        )
        Navigator -> listOf(
            page(t(Navigate, 0, 0, 8, 6), t(Speed, 8, 0, 5, 6), t(Clock, 13, 0, 5, 2), t(Music, 13, 2, 5, 4)),
            page(t(Apps, 0, 0, 9, 6), t(Trip, 9, 0, 5, 3), t(Compass, 14, 0, 4, 3), t(Weather, 9, 3, 5, 3), t(Parking, 14, 3, 4, 3)),
        )
        Studio -> listOf(
            page(t(Speed, 0, 0, 4, 6), t(Music, 4, 0, 9, 6), t(Clock, 13, 0, 5, 3), t(Quick, 13, 3, 5, 3)),
            page(t(Apps, 0, 0, 10, 6), t(Navigate, 10, 0, 8, 3), t(Weather, 10, 3, 8, 3)),
        )
        Calm -> listOf(
            page(t(Speed, 0, 0, 5, 6), t(Clock, 5, 0, 7, 6), t(Music, 12, 0, 6, 6)),
            page(t(Navigate, 0, 0, 8, 6), t(Weather, 8, 0, 5, 6), t(Trip, 13, 0, 5, 3), t(Parking, 13, 3, 5, 3)),
        )
        Control -> listOf(
            page(
                t(Speed, 0, 0, 4, 4), t(Trip, 0, 4, 4, 2), t(Navigate, 4, 0, 6, 3), t(Music, 4, 3, 6, 3), t(Clock, 10, 0, 4, 2),
                t(Weather, 14, 0, 4, 2), t(Quick, 10, 2, 4, 4), t(Compass, 14, 2, 4, 4),
            ),
            page(t(Apps, 0, 0, 14, 6), t(Parking, 14, 0, 4, 6)),
        )
    }

    private fun portrait(): List<Page> = when (this) {
        Cockpit -> listOf(
            page(t(Clock, 0, 0, 3, 2), t(Weather, 3, 0, 3, 2), t(Speed, 0, 2, 6, 5), t(Music, 0, 7, 6, 2), t(Navigate, 0, 9, 6, 3)),
            page(t(Apps, 0, 0, 6, 6), t(Trip, 0, 6, 6, 3), t(Quick, 0, 9, 6, 3)),
        )
        Navigator -> listOf(
            page(t(Navigate, 0, 0, 6, 5), t(Speed, 0, 5, 3, 3), t(Clock, 3, 5, 3, 3), t(Music, 0, 8, 6, 4)),
            page(t(Apps, 0, 0, 6, 6), t(Trip, 0, 6, 6, 3), t(Compass, 0, 9, 3, 3), t(Parking, 3, 9, 3, 3)),
        )
        Studio -> listOf(
            page(t(Clock, 0, 0, 6, 2), t(Music, 0, 2, 6, 6), t(Speed, 0, 8, 3, 4), t(Quick, 3, 8, 3, 4)),
            page(t(Apps, 0, 0, 6, 6), t(Navigate, 0, 6, 6, 3), t(Weather, 0, 9, 6, 3)),
        )
        Calm -> listOf(
            page(t(Clock, 0, 0, 6, 4), t(Speed, 0, 4, 6, 5), t(Music, 0, 9, 6, 3)),
            page(t(Navigate, 0, 0, 6, 4), t(Weather, 0, 4, 6, 3), t(Trip, 0, 7, 6, 3), t(Parking, 0, 10, 6, 2)),
        )
        Control -> listOf(
            page(
                t(Clock, 0, 0, 3, 2), t(Weather, 3, 0, 3, 2), t(Speed, 0, 2, 3, 3), t(Trip, 3, 2, 3, 3),
                t(Music, 0, 5, 6, 3), t(Navigate, 0, 8, 3, 4), t(Quick, 3, 8, 3, 4),
            ),
            page(t(Apps, 0, 0, 6, 8), t(Compass, 0, 8, 3, 4), t(Parking, 3, 8, 3, 4)),
        )
    }

    private fun t(type: WidgetType, x: Int, y: Int, w: Int, h: Int) = Tile(0, type, x, y, w, h)
    private fun page(vararg tiles: Tile) = Page(tiles.mapIndexed { i, tile -> tile.copy(id = i + 1) })
}
