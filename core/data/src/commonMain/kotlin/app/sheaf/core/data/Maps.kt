// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.data

/** A point on earth, in millionths of a degree, as a note keeps it. */
data class GeoPoint(val latitude: Int, val longitude: Int)

/** A place the map knows: what it is called, where that is in words, and how near to look at it. */
data class FoundPlace(val name: String, val address: String, val at: GeoPoint, val zoom: Int = 16)

/** Where a note's map comes from. Everything here is asked only while someone is looking at a map. */
interface MapSource {
    /** The picture of one square of the map, or null when it can't be had now. */
    suspend fun tile(zoom: Int, x: Int, y: Int): ByteArray?

    /** Places called [text], the likeliest first, preferring those near [around]. Null when there is no answer. */
    suspend fun search(text: String, around: GeoPoint?, language: String): List<FoundPlace>?

    /** What is at [at] as seen from [zoom]: a house from near, a country from afar. Null when nothing is known there, or there is no answer. */
    suspend fun nameOf(at: GeoPoint, zoom: Int, language: String): FoundPlace?
}

/** Finds where the device is. */
fun interface WhereAmI {
    suspend fun find(): Whereabouts
}

sealed interface Whereabouts {
    data class Here(val at: GeoPoint) : Whereabouts

    /** The person doesn't let the app know. */
    data object Denied : Whereabouts

    data object Unknown : Whereabouts
}
