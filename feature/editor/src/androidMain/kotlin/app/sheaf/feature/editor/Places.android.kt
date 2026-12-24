// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.feature.editor

import android.net.Uri
import app.sheaf.core.data.GeoPoint

/** `geo:` opens whichever maps app the person uses, with a pin and its name on it. */
internal actual fun mapsLink(at: GeoPoint, zoom: Int, name: String): String {
    val point = "${degrees(at.latitude)},${degrees(at.longitude)}"
    // The name goes in brackets, so it can't have any itself.
    val label = name.filter { it != '(' && it != ')' }.trim()
    return "geo:$point?z=$zoom&q=" + Uri.encode(if (label.isEmpty()) point else "$point($label)", ",")
}
