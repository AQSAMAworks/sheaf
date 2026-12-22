// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.designsystem

/** [base] with every time of day on the 24-hour clock. */
internal class ClockStrings(private val base: SheafStrings) : SheafStrings by base {
    override fun stamp(stamp: Stamp): String = when (stamp) {
        is Stamp.Time -> stamp.hour.toString().padStart(2, '0') + ":" + stamp.minute.toString().padStart(2, '0')
        else -> base.stamp(stamp)
    }

    override fun editedStamp(day: Int, month: Int, year: Int, hour: Int, minute: Int): String =
        base.editedStamp(day, month, year, hour, minute).replace(base.stamp(Stamp.Time(hour, minute)), stamp(Stamp.Time(hour, minute)))
}
