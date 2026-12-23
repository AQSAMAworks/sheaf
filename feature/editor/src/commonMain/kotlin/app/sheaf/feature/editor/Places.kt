// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.FoundPlace
import app.sheaf.core.data.GeoPoint

/** The place in a maps app, as the platform hands it over. */
internal expect fun mapsLink(at: GeoPoint, zoom: Int, name: String): String

/** The same place on the web, where no maps app answers. */
internal fun webMapLink(at: GeoPoint, zoom: Int): String {
    val (lat, lon) = degrees(at.latitude) to degrees(at.longitude)
    return "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=$zoom/$lat/$lon"
}

/** Millionths of a degree as a plain decimal number, whatever the language: "-33.8568". */
internal fun degrees(millionths: Int): String {
    val size = kotlin.math.abs(millionths.toLong())
    val rest = (size % 1_000_000).toString().padStart(6, '0').trimEnd('0')
    return (if (millionths < 0) "-" else "") + size / 1_000_000 + if (rest.isEmpty()) "" else ".$rest"
}

/** Where the map was last looked at while the app has run: the next place is likely near it. */
internal object LastLook {
    var at: GeoPoint? = null
    var zoom = 15f
}

/** What the map screen gives back: the place, named when the map or the person knew a name, and how near it was seen. */
internal class ChosenPlace(val at: GeoPoint, val zoom: Int, val name: String, val address: String) {
    constructor(at: GeoPoint, zoom: Int, found: FoundPlace?) : this(at, zoom, found?.name.orEmpty(), found?.address.orEmpty())
}
