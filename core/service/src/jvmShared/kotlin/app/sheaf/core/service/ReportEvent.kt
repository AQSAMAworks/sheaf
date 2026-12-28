// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

/** One event as it waits to be sent, whole: nothing is added on the way out but whose copy it is from. */
@Serializable
internal class ReportEvent(val event: String, val properties: JsonObject, val at: Long, val uuid: String = UUID.randomUUID().toString())

private val Name = Regex("[a-z][a-z0-9_]{0,39}")
private val Word = Regex("[A-Za-z0-9._+/:,()#-]{0,40}")

/**
 * An event of numbers, yes and no, and single words of the app's own such as the name of a theme. The rule is here, in the
 * one place all of them pass: anything else is refused, so a mistake elsewhere can't let through what somebody wrote.
 */
internal fun usageEvent(name: String, properties: Map<String, Any?>, at: Long): ReportEvent {
    require(Name.matches(name)) { "not the name of an event" }
    return ReportEvent(
        name,
        JsonObject(
            properties.filterValues { it != null }.entries.associate { (key, value) ->
                require(Name.matches(key)) { "not the name of a property" }
                key to when (value) {
                    is Boolean -> JsonPrimitive(value)
                    is Number -> JsonPrimitive(value)
                    is Enum<*> -> JsonPrimitive(value.name)
                    is String -> JsonPrimitive(value).also { require(Word.matches(value)) { "$key isn't one of the app's own words" } }
                    else -> throw IllegalArgumentException("$key is neither a number, a yes or no, nor a word")
                }
            },
        ),
        at,
    )
}

/** All that [event] says, in lines a person can read. */
internal fun ReportEvent.asSent() = SentReport(event.removePrefix("$"), at, lines("", properties))

private fun lines(before: String, value: JsonElement): List<Pair<String, String>> = when (value) {
    is JsonObject -> value.entries.flatMap { (key, inside) -> lines(if (before.isEmpty()) key.removePrefix("$") else "$before.$key", inside) }
    is JsonPrimitive -> listOf(before to value.content)
    // Only the lists of a crash: what broke and where, one line for each place.
    is kotlinx.serialization.json.JsonArray -> value.flatMapIndexed { i, inside -> lines("$before ${i + 1}", inside) }
}

/** How many, roughly: 1, 2-5, 6-20 and so on. The number itself could tell one person from another. */
fun roughly(count: Int): String = when {
    count <= 0 -> "0"
    count == 1 -> "1"
    count <= 5 -> "2-5"
    count <= 20 -> "6-20"
    count <= 50 -> "21-50"
    count <= 100 -> "51-100"
    count <= 300 -> "101-300"
    count <= 1000 -> "301-1000"
    count <= 3000 -> "1001-3000"
    else -> "3000+"
}
