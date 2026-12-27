// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.notes.map

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/** Where the map is looked at from: the spot in the middle of the window, and how large a unit of the map is there, in dp. */
@Immutable
internal data class MapCamera(val x: Float = 0f, val y: Float = 0f, val scale: Float = 0.3f) {
    /** Is this near enough to [other] that nobody would tell them apart, seen in [window]? */
    fun isAt(other: MapCamera): Boolean = abs(ln(scale / other.scale)) < 0.12f && hypot(x - other.x, y - other.y) * scale < 50f

    companion object {
        /** On the way from [a] to [b]: the middle keeps pace with the zoom, so it is one movement and not two. */
        fun between(a: MapCamera, b: MapCamera, t: Float): MapCamera {
            val scale = exp(ln(a.scale) + (ln(b.scale) - ln(a.scale)) * t)
            val way = if (abs(a.scale - b.scale) < 1e-4f) t else (1 / scale - 1 / a.scale) / (1 / b.scale - 1 / a.scale)
            return MapCamera(a.x + (b.x - a.x) * way, a.y + (b.y - a.y) * way, scale)
        }
    }
}

/** The window the map is seen through, in dp: its size, and how much at each side lies under buttons and cards. */
@Immutable
internal data class MapWindow(val width: Float, val height: Float, val top: Float = 0f, val bottom: Float = 0f, val left: Float = 0f, val right: Float = 0f) {
    val clearWidth get() = max(1f, width - left - right)
    val clearHeight get() = max(1f, height - top - bottom)

    fun across(camera: MapCamera, x: Float): Float = (x - camera.x) * camera.scale + width / 2

    fun down(camera: MapCamera, y: Float): Float = (y - camera.y) * camera.scale + height / 2

    /** The camera that shows [bounds] in the clear part of the window, no closer than [most] and no further than [least]. */
    fun fit(bounds: MapBounds, most: Float = 1.1f, least: Float = 0.02f): MapCamera {
        val scale = min((clearWidth - 20f) / bounds.width, clearHeight / bounds.height).coerceIn(least, max(least, most))
        return at((bounds.left + bounds.right) / 2, (bounds.top + bounds.bottom) / 2, scale)
    }

    /** The camera that has the spot [x], [y] in the middle of the clear part. */
    fun at(x: Float, y: Float, scale: Float): MapCamera = MapCamera(x + (right - left) / 2 / scale, y + (bottom - top) / 2 / scale, scale)

    /** [camera] with [by] times its zoom, where what is at [px], [py] in the window stays there. */
    fun zoom(camera: MapCamera, px: Float, py: Float, by: Float, least: Float, most: Float): MapCamera {
        val scale = (camera.scale * by).coerceIn(least, most)
        val x = (px - width / 2) / camera.scale + camera.x
        val y = (py - height / 2) / camera.scale + camera.y
        return MapCamera(x - (px - width / 2) / scale, y - (py - height / 2) / scale, scale)
    }

    /** Whether a sheet at [x], [y] is wholly in the clear part. */
    fun shows(camera: MapCamera, x: Float, y: Float, margin: Float = 0f): Boolean {
        val halfWidth = SHEET_WIDTH / 2 * camera.scale + margin
        val halfHeight = SHEET_HEIGHT / 2 * camera.scale + margin
        val at = across(camera, x)
        val down = down(camera, y)
        return at - halfWidth >= left && at + halfWidth <= width - right && down - halfHeight >= top && down + halfHeight <= height - bottom
    }

    /** How large the map is where a sheet is as wide as the window. */
    val pageScale get() = width / SHEET_WIDTH

    /** Closer than this, someone is on their way into the note. */
    val enterScale get() = min(1.75f, pageScale * 0.75f)
}

/**
 * The camera for a chosen note with its [near] ones: as many of them as fit without going further than [least], the closest
 * first. The others are told of at the edges, and with none that fits the note itself is in the middle, large enough to read.
 */
internal fun MapWindow.focus(sheet: MapSheet, near: List<MapSheet>, now: MapCamera, least: Float, most: Float = 0.95f): MapCamera {
    val shown = arrayListOf(sheet)
    // The widest it may be, with room at the sides for the names under the sheets.
    val inside = copy(left = left + 12f, right = right + 12f, bottom = bottom + 18f)
    for (other in near.sortedBy { hypot(it.x - sheet.x, it.y - sheet.y) }) {
        val bounds = MapBounds.around(shown + other)!!
        if (inside.clearWidth - 20f >= bounds.width * least && inside.clearHeight >= bounds.height * least) shown += other
    }
    if (shown.size == 1 && near.isNotEmpty()) return at(sheet.x, sheet.y, now.scale.coerceIn(0.62f, 0.95f))
    val bounds = MapBounds.around(shown)!!
    val scale = inside.fit(bounds, max(least, most), least).legible().scale
    return inside.at((bounds.left + bounds.right) / 2, (bounds.top + bounds.bottom) / 2, scale)
}

/** The camera for two sheets and their names. */
internal fun MapWindow.pair(one: MapSheet, other: MapSheet, least: Float): MapCamera =
    copy(left = left + 30f, right = right + 30f, bottom = bottom + 18f).fit(MapBounds.around(listOf(one, other))!!, most = 0.95f, least = least)

/** This camera, but not where the words are only half there: a step further away then. */
internal fun MapCamera.legible(): MapCamera = if (scale > WORDS_FROM && scale < WORDS_FROM * 1.12f) copy(scale = WORDS_FROM) else this

/** From here on a sheet is close enough to read. */
internal const val WORDS_FROM = 0.7f
