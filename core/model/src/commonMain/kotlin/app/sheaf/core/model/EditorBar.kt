// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.model

/**
 * What can be in the bar over the keyboard while a note is written, in the order it comes in. Stored by name. [Format]
 * opens all the rest, so it always stays; the others can be added, taken out and put in another order.
 */
enum class EditorTool {
    Format,
    Checklist,
    Bullets,
    Numbers,
    Attach,
    MoveLine,
    Undo,
    Redo,
    Heading,
    Bold,
    Italic,
    Underline,
    Strikethrough,
    Highlight,
    Quote,
    Callout,
    Code,
    NoteLink,
    Outdent,
    Indent,
    Drawing,
    Table,
    Divider,
    ;

    val canHide: Boolean get() = this != Format

    val shownByDefault: Boolean get() = ordinal <= MoveLine.ordinal
}

/** The writing bar's tools in order, each once, hidden ones keeping their place. What doesn't fit the screen scrolls. */
class EditorBarLayout private constructor(val entries: List<Entry>) {
    data class Entry(val tool: EditorTool, val shown: Boolean = tool.shownByDefault)

    val shown: List<EditorTool> get() = entries.filter { it.shown }.map { it.tool }

    val hidden: List<EditorTool> get() = entries.filterNot { it.shown }.map { it.tool }

    /** One that is added comes last, where it is looked for. */
    fun show(tool: EditorTool, on: Boolean): EditorBarLayout {
        if (!on) return of(entries.map { if (it.tool == tool) it.copy(shown = false) else it })
        if (entries.any { it.tool == tool && it.shown }) return this
        val rest = entries.filter { it.tool != tool }
        val after = rest.indexOfLast { it.shown } + 1
        return of(rest.take(after) + Entry(tool, true) + rest.drop(after))
    }

    /** With [tools] in this order, in the places they have between them. */
    fun inOrder(tools: List<EditorTool>): EditorBarLayout {
        val next = tools.mapNotNull { tool -> entries.find { it.tool == tool } }.iterator()
        return of(entries.map { if (it.tool in tools) next.next() else it })
    }

    override fun equals(other: Any?): Boolean = other is EditorBarLayout && other.entries == entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = entries.joinToString(" ") { (if (it.shown) "" else "-") + it.tool }

    companion object {
        val Default = EditorBarLayout(EditorTool.entries.map { Entry(it) })

        /** [entries] with each tool once, [EditorTool.Format] always shown, and those not named hidden or shown as they come. */
        fun of(entries: List<Entry>): EditorBarLayout {
            val placed = entries.distinctBy { it.tool }.mapTo(ArrayList()) { it.copy(shown = it.shown || !it.tool.canHide) }
            for (tool in EditorTool.entries) {
                if (placed.any { it.tool == tool }) continue
                val before = EditorTool.entries.take(tool.ordinal).lastOrNull { usual -> placed.any { it.tool == usual } }
                placed.add(placed.indexOfFirst { it.tool == before } + 1, Entry(tool))
            }
            return EditorBarLayout(placed)
        }

        /** What [toString] wrote; names this version doesn't know are passed over. */
        fun parse(stored: String): EditorBarLayout = of(
            stored.split(' ').mapNotNull { word ->
                EditorTool.entries.find { it.name == word.removePrefix("-") }?.let { Entry(it, shown = !word.startsWith('-')) }
            },
        )
    }
}

/** On which side of a line the grip that moves it is, where the margins are narrow. */
enum class GripSide {
    /** Where the line ends: on the left of Arabic, on the right of English. */
    LineEnd,
    Right,
    Left,
}
