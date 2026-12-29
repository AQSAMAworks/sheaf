// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/** Where a copy of the app comes from. The same code everywhere; this decides what it may do by itself. */
enum class BuildSource {
    /** Built at night from main, from a pull request or on a developer's machine. An app of its own on Android. */
    Preview,

    /** The releases page. It can update itself. */
    GitHub,

    /** F-Droid updates it, and nothing is sent before the person says yes. */
    FDroid,
    Desktop,
}

/** Which build of Sheaf this is, and where its people can be found. */
data class AppBuild(
    val source: BuildSource,
    /** `0.2.0`, `0.2.0-beta.3`, `0.2.0-nightly.20261227`, `0.2.0-pr42.20261227`. */
    val version: String,
    /** The day and pair of minutes it was numbered, such as 261227612; see `scripts/ship.py`. */
    val code: Long = 0,
    val commit: String = "",
    /** The pull request it was made of, or the last one merged into it. */
    val pull: String = "",
    val sourceUrl: String = "",
    val privacyUrl: String = "",
    val donateUrl: String = "",
) {
    /** On the way to a version: what is still being worked out shows itself here. */
    val trial: Boolean get() = source != BuildSource.FDroid && (source == BuildSource.Preview || '-' in version)

    /** What main was on some night, and not somebody's try at something. */
    val nightly: Boolean get() = source == BuildSource.Preview && "-nightly." in version

    /** Nothing may be sent before it is asked for, not even what says nothing of anyone. */
    val asksFirst: Boolean get() = source == BuildSource.FDroid

    /** The day in [code] as year, month and day; null for a code that holds none. */
    val day: Triple<Int, Int, Int>?
        get() {
            val day = (code / 1000).toInt()
            val month = day / 100 % 100
            return Triple(2000 + day / 10_000, month, day % 100).takeIf { day in 200_000..999_999 && month in 1..12 && it.third in 1..31 }
        }

    /** What tells one build from another in a report: `261227612-github`. R8's names are looked up by it. */
    val mark: String get() = "$code-${source.name.lowercase()}"
}
