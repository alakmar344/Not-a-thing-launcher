package com.nothinglauncher.feature.space

/**
 * Pure checklist line helpers shared between `:feature:space` (`NowBriefEngine`) and the launcher's
 * `-1` Essential Space overlay. Zero Android dependencies for fast JVM unit testing.
 */
object ChecklistLogic {

    const val UNCHECKED = "[ ]"
    const val CHECKED = "[x]"

    /** Toggles the checkbox on 0-based line [index] while leaving all other lines untouched. */
    fun toggleLine(raw: String, index: Int): String {
        val lines = raw.split("\n").toMutableList()
        if (index !in lines.indices) return raw
        val line = lines[index]
        val trimmed = line.trimStart()
        val indent = line.substring(0, line.length - trimmed.length)
        lines[index] = when {
            trimmed.equals("[x]", ignoreCase = true) -> "$indent[ ]"
            trimmed.equals("[ ]") -> "$indent[x]"
            trimmed.startsWith("[x] ", ignoreCase = true) -> "$indent[ ] ${trimmed.substring(4)}"
            trimmed.startsWith("[ ] ") -> "$indent[x] ${trimmed.substring(4)}"
            trimmed.startsWith("• ") -> "$indent[x] ${trimmed.substring(2)}"
            trimmed.startsWith("- ") -> "$indent[x] ${trimmed.substring(2)}"
            trimmed.isNotEmpty() -> "$indent[x] $trimmed"
            else -> line
        }
        return lines.joinToString("\n")
    }

    /** Counts `(checked, total)` checklist lines inside [raw]. */
    fun progress(raw: String): Pair<Int, Int> {
        var checked = 0
        var total = 0
        for (line in raw.lineSequence()) {
            val t = line.trimStart()
            if (t.isEmpty()) continue
            if (t.equals("[x]", ignoreCase = true) || t.startsWith("[x] ", ignoreCase = true)) {
                checked++
                total++
            } else if (t.equals("[ ]") || t.startsWith("[ ] ")) {
                total++
            }
        }
        return checked to total
    }
}
