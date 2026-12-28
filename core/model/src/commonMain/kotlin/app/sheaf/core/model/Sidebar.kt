// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * A part of the drawer that can be moved and hidden, in the order it starts out in. Stored by name. Settings and the
 * trash are not among them: they stay at the drawer's foot, so nothing hidden here can be out of reach for good.
 */
enum class SidebarItem {
    Week,
    All,
    Todos,
    Calendar,
    Pinned,
    Pictures,

    /** With the notes in no folder as the last of them. */
    Folders,
    Tags,
    ;

    /** A smart view, drawn as a tile two to a line; the others take the whole width. */
    val isTile: Boolean get() = this in All..Pictures

    /** The way back to every note stays, wherever it is put. */
    val canHide: Boolean get() = this != All
}

data class SidebarEntry(val item: SidebarItem, val shown: Boolean = true)

/** The drawer's parts from the top down, each once, hidden ones keeping their place. */
class SidebarLayout private constructor(val entries: List<SidebarEntry>) {
    /** What the drawer shows, in order. */
    val shown: List<SidebarItem> get() = entries.filter { it.shown }.map { it.item }

    fun show(item: SidebarItem, on: Boolean): SidebarLayout = of(entries.map { if (it.item == item) it.copy(shown = on) else it })

    /** The same parts in another order. */
    fun inOrder(items: List<SidebarItem>): SidebarLayout = of(items.mapNotNull { item -> entries.find { it.item == item } })

    override fun equals(other: Any?): Boolean = other is SidebarLayout && other.entries == entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = entries.joinToString(" ") { (if (it.shown) "" else "-") + it.item }

    companion object {
        val Default = SidebarLayout(SidebarItem.entries.map { SidebarEntry(it) })

        /** [entries] put right: each part once, and one that is missing (a newer version's) after its usual neighbour. */
        fun of(entries: List<SidebarEntry>): SidebarLayout {
            val placed = entries.distinctBy { it.item }.mapTo(ArrayList()) { it.copy(shown = it.shown || !it.item.canHide) }
            for (item in SidebarItem.entries) {
                if (placed.any { it.item == item }) continue
                val before = SidebarItem.entries.take(item.ordinal).lastOrNull { usual -> placed.any { it.item == usual } }
                placed.add(placed.indexOfFirst { it.item == before } + 1, SidebarEntry(item))
            }
            return SidebarLayout(placed)
        }

        /** What [toString] wrote; names this version doesn't know are passed over. */
        fun parse(stored: String): SidebarLayout = of(
            stored.split(' ').mapNotNull { word ->
                SidebarItem.entries.find { it.name == word.removePrefix("-") }?.let { SidebarEntry(it, shown = !word.startsWith('-')) }
            },
        )
    }
}
