// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * What can be in the bar at the bottom of a phone, in the order it comes in. Stored by name. [Notes] is the way back
 * to every note, so it always stays; the rest can be added, taken out and put in another order.
 */
enum class DockItem {
    Notes,
    Todos,
    Calendar,
    Pinned,
    Pictures,
    Unfiled,
    Search,

    /** There only with [Experiment.NoteMap] on, as it is at first; see [AppSettings.trying]. */
    Map,
    ;

    /** Notes always stays in the dock so the person is never stranded. */
    val canHide: Boolean get() = this != Notes

    /** Shown in the default dock before any customisation. */
    val shownByDefault: Boolean get() = this == Notes || this == Todos || this == Search || this == Map
}

data class DockEntry(val item: DockItem, val shown: Boolean = item.shownByDefault)

/** The phone dock's items in order, each once, hidden ones keeping their place. */
class DockLayout private constructor(val entries: List<DockEntry>) {
    /** What the dock shows, in order. */
    val shown: List<DockItem> get() = entries.filter { it.shown }.map { it.item }

    /** Items not currently shown in the dock, ready to be added. */
    val hidden: List<DockItem> get() = entries.filterNot { it.shown }.map { it.item }

    /** Whether another item can be added without crowding the bar. */
    val canAddMore: Boolean get() = shown.size < MAX_SHOWN

    fun show(item: DockItem, on: Boolean): DockLayout {
        if (on && !canAddMore && entries.none { it.item == item && it.shown }) return this
        return of(entries.map { if (it.item == item) it.copy(shown = on) else it })
    }

    /** With [items] in this order, in the places they have between them; an item that isn't among them stays where it is. */
    fun inOrder(items: List<DockItem>): DockLayout {
        val next = items.mapNotNull { item -> entries.find { it.item == item } }.iterator()
        return of(entries.map { if (it.item in items) next.next() else it })
    }

    override fun equals(other: Any?): Boolean = other is DockLayout && other.entries == entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = entries.joinToString(" ") { (if (it.shown) "" else "-") + it.item }

    companion object {
        /** The most items the bottom pill bar holds comfortably alongside the detached create button. */
        const val MAX_SHOWN = 5

        val Default = DockLayout(DockItem.entries.map { DockEntry(it) })

        /** [entries] normalised: each item once, [DockItem.Notes] always shown, and at most [MAX_SHOWN] shown. One they don't name is new, and shown only where there is room: it pushes nothing out. */
        fun of(entries: List<DockEntry>): DockLayout {
            val placed = entries.distinctBy { it.item }.mapTo(ArrayList()) { it.copy(shown = it.shown || !it.item.canHide) }
            for (item in DockItem.entries) {
                if (placed.any { it.item == item }) continue
                val before = DockItem.entries.take(item.ordinal).lastOrNull { usual -> placed.any { it.item == usual } }
                placed.add(placed.indexOfFirst { it.item == before } + 1, DockEntry(item, item.shownByDefault && placed.count { it.shown } < MAX_SHOWN))
            }
            // Notes has its place whatever else is there, so the others share what is left.
            var left = MAX_SHOWN - 1
            return DockLayout(placed.map { if (it.shown && it.item.canHide && --left < 0) it.copy(shown = false) else it })
        }

        /** What [toString] wrote; names this version doesn't know are passed over. */
        fun parse(stored: String): DockLayout = of(
            stored.split(' ').mapNotNull { word ->
                DockItem.entries.find { it.name == word.removePrefix("-") }?.let { DockEntry(it, shown = !word.startsWith('-')) }
            },
        )
    }
}
