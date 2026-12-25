// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * An item that can live in the phone's bottom navigation dock, in its default order. Stored by name.
 * [Notes] stays visible so the person always has a way back to all notes; the rest can be added, removed and reordered.
 */
enum class DockItem {
    Notes,
    Todos,
    Calendar,
    Pinned,
    Pictures,
    Unfiled,
    Search,
    ;

    /** Notes always stays in the dock so the person is never stranded. */
    val canHide: Boolean get() = this != Notes

    /** Shown in the default dock before any customisation. */
    val shownByDefault: Boolean get() = this == Notes || this == Todos || this == Search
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

    /** The same items in another order. */
    fun inOrder(items: List<DockItem>): DockLayout = of(items.mapNotNull { item -> entries.find { it.item == item } })

    override fun equals(other: Any?): Boolean = other is DockLayout && other.entries == entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = entries.joinToString(" ") { (if (it.shown) "" else "-") + it.item }

    companion object {
        /** The most items the bottom pill bar holds comfortably alongside the detached create button. */
        const val MAX_SHOWN = 5

        val Default = DockLayout(DockItem.entries.map { DockEntry(it) })

        /** [entries] normalised: each item once, [DockItem.Notes] always shown, and at most [MAX_SHOWN] shown. */
        fun of(entries: List<DockEntry>): DockLayout {
            val placed = entries.distinctBy { it.item }.mapTo(ArrayList()) { it.copy(shown = it.shown || !it.item.canHide) }
            for (item in DockItem.entries) {
                if (placed.any { it.item == item }) continue
                val before = DockItem.entries.take(item.ordinal).lastOrNull { usual -> placed.any { it.item == usual } }
                placed.add(placed.indexOfFirst { it.item == before } + 1, DockEntry(item))
            }
            // Respect the cap while keeping Notes shown.
            var visible = 0
            val capped = placed.map { entry ->
                if (!entry.shown) {
                    entry
                } else if (visible < MAX_SHOWN || !entry.item.canHide) {
                    visible++
                    entry
                } else {
                    entry.copy(shown = false)
                }
            }
            return DockLayout(capped)
        }

        /** What [toString] wrote; names this version doesn't know are passed over. */
        fun parse(stored: String): DockLayout = of(
            stored.split(' ').mapNotNull { word ->
                DockItem.entries.find { it.name == word.removePrefix("-") }?.let { DockEntry(it, shown = !word.startsWith('-')) }
            },
        )
    }
}
