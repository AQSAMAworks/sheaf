// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import app.sheaf.core.data.GeoPoint

/** A desktop has no maps app that every system knows how to ask, but each has a browser. */
internal actual fun mapsLink(at: GeoPoint, zoom: Int, name: String): String = webMapLink(at, zoom)
