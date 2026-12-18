package com.nothinglauncher

/**
 * Shared parser and mutator for lightweight checklist lines (`[ ]`, `[x]`, `- `, `* `)
 * inside [NothingPrefs.essentialNote], shared across Essential Space, Pip Hub, and Home whispers.
 */
object EssentialChecklist {

    data class Entry(
        val lineIndex: Int,
        val checked: Boolean,
        val text: String
    )

    fun parseLine(line: String): Pair<Boolean, String>? {
        val trimmed = line.trimStart()
        return when {
            trimmed.startsWith("[x] ", ignoreCase = true) -> true to trimmed.drop(4).trim()
            trimmed.startsWith("[ ] ") -> false to trimmed.drop(4).trim()
            trimmed.startsWith("- [x] ", ignoreCase = true) -> true to trimmed.drop(6).trim()
            trimmed.startsWith("- [ ] ") -> false to trimmed.drop(6).trim()
            trimmed.startsWith("- ") -> false to trimmed.drop(2).trim()
            trimmed.startsWith("* ") -> false to trimmed.drop(2).trim()
            else -> null
        }
    }

    fun toggleLine(raw: String, lineIndex: Int): String {
        val lines = raw.lines().toMutableList()
        if (lineIndex !in lines.indices) return raw
        val current = lines[lineIndex]
        val parsed = parseLine(current) ?: return raw
        val indent = current.takeWhile { it == ' ' || it == '\t' }
        val nextPrefix = if (parsed.first) "[ ] " else "[x] "
        lines[lineIndex] = indent + nextPrefix + parsed.second
        return lines.joinToString("\n")
    }

    fun entries(raw: String): List<Entry> {
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<Entry>()
        raw.lines().forEachIndexed { idx, line ->
            val parsed = parseLine(line) ?: return@forEachIndexed
            if (parsed.second.isNotBlank()) {
                out += Entry(idx, parsed.first, parsed.second)
            }
        }
        return out
    }

    fun nextPending(raw: String): Entry? = entries(raw).firstOrNull { !it.checked }

    fun appendTask(raw: String, taskText: String): String {
        val clean = taskText.trim()
        if (clean.isEmpty()) return raw
        val line = "[ ] $clean"
        return if (raw.isBlank()) line else "${raw.trimEnd()}\n$line"
    }
}
