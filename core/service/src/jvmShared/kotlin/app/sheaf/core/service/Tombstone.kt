// SPDX-License-Identifier: GPL-3.0-or-later
package app.sheaf.core.service

import java.io.InputStream

/*
 * What Android keeps of a process it ended, read down to where it stood: a "tombstone" when native code broke, and a list
 * of threads when the app stopped answering. Both also hold memory, registers and file names, none of which is looked at.
 */

private const val MAX_TRACE_BYTES = 8 * 1024 * 1024
private const val MAX_NATIVE_FRAMES = 40

/**
 * A tombstone: a protobuf message, `tombstone.proto` in Android's debuggerd. Only these of its fields are read: tid (6),
 * signal_info (10: name 2, code_name 4), and in threads (16: key 1, thread 2) the current_backtrace (4) of the one that
 * broke, as frames of rel_pc (1), function_name (4), file_name (6) and build_id (8).
 */
internal fun readTombstone(input: InputStream): CrashCause? = runCatching {
    val bytes = input.use { it.readAtMost(MAX_TRACE_BYTES) }
    var broken = 0L
    var signal = "signal"
    val threads = HashMap<Long, List<CrashFrame>>()
    Message(bytes).each { field, number, inside ->
        when (field) {
            6 -> broken = number
            10 -> {
                var name = ""
                var code = ""
                inside?.each { f, _, text -> if (f == 2) name = text.string() else if (f == 4) code = text.string() }
                signal = listOf(name, code).filter { it.isNotEmpty() }.joinToString(" ")
            }
            16 -> {
                var id = 0L
                var frames = emptyList<CrashFrame>()
                inside?.each { f, n, thread -> if (f == 1) id = n else if (f == 2) frames = thread.frames() }
                threads[id] = frames
            }
        }
    }
    CrashCause(signal, threads[broken] ?: threads.values.firstOrNull().orEmpty())
}.getOrNull()

private fun Message?.frames(): List<CrashFrame> = buildList {
    this@frames?.each { field, _, frame ->
        if (field != 4 || size >= MAX_NATIVE_FRAMES) return@each
        var at = 0L
        var function = ""
        var file = ""
        var build = ""
        frame?.each { f, n, text ->
            when (f) {
                1 -> at = n
                4 -> function = text.string()
                6 -> file = text.string()
                8 -> build = text.string()
            }
        }
        // With the build id and the place in it, the library kept from the build says the line (docs/services.md).
        add(CrashFrame(file.substringAfterLast('/'), function.ifEmpty { "0x%x".format(at) }, "${file.substringAfterLast('/')}@${build.take(16)}+0x${"%x".format(at)}", native = true))
    }
}

/** Where the main thread stood when the app stopped answering, from the text Android writes of all threads. */
internal fun readFreeze(input: InputStream): CrashCause? = runCatching {
    val lines = input.use { it.readAtMost(MAX_TRACE_BYTES) }.decodeToString().lineSequence()
    val main = lines.dropWhile { !it.startsWith("\"main\"") }.drop(1).takeWhile { it.isNotBlank() }
    CrashCause("NotAnswering", main.mapNotNull(::freezeFrame).take(60).toList()).takeIf { it.frames.isNotEmpty() }
}.getOrNull()

private val Managed = Regex("""\s*at ([\w.$/-]+)\.([\w$<>-]+)\((?:([^:)]+)(?::(\d+))?)?\)""")
private val Native = Regex("""\s*native: #\d+ pc ([0-9a-f]+)\s+\S*?([^/\s]+)(?: \(([^)+]*).*)?""")

private fun freezeFrame(line: String): CrashFrame? =
    Managed.matchEntire(line)?.let { (where, function, file, number) -> CrashFrame(where, function, file.ifEmpty { null }, number.toIntOrNull()) }
        ?: Native.matchEntire(line)?.let { (at, file, function) -> CrashFrame(file, function.ifEmpty { "0x$at" }, file, native = true) }

private operator fun MatchResult.component1() = groupValues[1]
private operator fun MatchResult.component2() = groupValues[2]
private operator fun MatchResult.component3() = groupValues[3]
private operator fun MatchResult.component4() = groupValues[4]

/** A protobuf message, looked through field by field; what it doesn't know it passes over. */
private class Message(private val bytes: ByteArray, private var at: Int = 0, private val end: Int = bytes.size) {
    fun string(): String = bytes.decodeToString(at, end).take(200)

    /** Each field's number, its value if it is a number, and what is inside if it is text or a message. */
    fun each(see: (field: Int, number: Long, inside: Message?) -> Unit) {
        while (at < end) {
            val tag = varint()
            val field = (tag ushr 3).toInt()
            when ((tag and 7).toInt()) {
                0 -> see(field, varint(), null)
                1 -> at += 8
                5 -> at += 4
                2 -> {
                    val length = varint()
                    require(length in 0..(end - at).toLong())
                    val from = at
                    at += length.toInt()
                    see(field, 0, Message(bytes, from, at))
                }
                else -> error("no such kind of field")
            }
        }
    }

    private fun varint(): Long {
        var value = 0L
        var shift = 0
        while (true) {
            require(at < end && shift < 64)
            val b = bytes[at++].toInt()
            value = value or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return value
            shift += 7
        }
    }
}

private fun Message?.string(): String = this?.string().orEmpty()

private fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
