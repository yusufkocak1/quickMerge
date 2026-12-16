package com.quickmerge.app.data.diff

import com.quickmerge.app.data.DiffHunk
import com.quickmerge.app.data.DiffLine
import com.quickmerge.app.data.DiffLineType
import com.quickmerge.app.data.FileDiff

object UnifiedDiffParser {

    private val hunkHeader = Regex("""^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@(.*)$""")

    fun parse(text: String): List<FileDiff> {
        val files = mutableListOf<FileDiff>()
        var oldPath: String? = null
        var newPath: String? = null
        var binary = false
        var hunks = mutableListOf<DiffHunk>()
        var hunkHeaderText: String? = null
        var lines = mutableListOf<DiffLine>()
        var oldNo = 0
        var newNo = 0
        var inFile = false

        fun closeHunk() {
            hunkHeaderText?.let { hunks.add(DiffHunk(it, lines)) }
            hunkHeaderText = null
            lines = mutableListOf()
        }

        fun closeFile() {
            closeHunk()
            if (inFile) files.add(FileDiff(oldPath, newPath, hunks, binary))
            oldPath = null; newPath = null; binary = false
            hunks = mutableListOf()
            inFile = false
        }

        for (raw in text.lineSequence()) {
            when {
                raw.startsWith("diff --git ") -> {
                    closeFile()
                    inFile = true
                    val parts = raw.removePrefix("diff --git ").split(" b/", limit = 2)
                    oldPath = parts.getOrNull(0)?.removePrefix("a/")
                    newPath = parts.getOrNull(1)
                }
                hunkHeaderText == null && raw.startsWith("--- ") -> {
                    val p = raw.removePrefix("--- ").substringBefore('\t')
                    oldPath = if (p == "/dev/null") null else p.removePrefix("a/")
                }
                hunkHeaderText == null && raw.startsWith("+++ ") -> {
                    val p = raw.removePrefix("+++ ").substringBefore('\t')
                    newPath = if (p == "/dev/null") null else p.removePrefix("b/")
                }
                hunkHeaderText == null && raw.startsWith("new file mode") -> oldPath = null
                hunkHeaderText == null && raw.startsWith("deleted file mode") -> newPath = null
                raw.startsWith("rename from ") -> oldPath = raw.removePrefix("rename from ")
                raw.startsWith("rename to ") -> newPath = raw.removePrefix("rename to ")
                raw.startsWith("Binary files") -> binary = true
                raw.startsWith("@@") -> {
                    closeHunk()
                    val m = hunkHeader.find(raw)
                    oldNo = m?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    newNo = m?.groupValues?.get(3)?.toIntOrNull() ?: 0
                    hunkHeaderText = raw
                }
                hunkHeaderText != null -> when {
                    raw.startsWith("+") -> lines.add(DiffLine(DiffLineType.ADDED, null, newNo++, raw.substring(1)))
                    raw.startsWith("-") -> lines.add(DiffLine(DiffLineType.REMOVED, oldNo++, null, raw.substring(1)))
                    raw.startsWith(" ") -> lines.add(DiffLine(DiffLineType.CONTEXT, oldNo++, newNo++, raw.substring(1)))
                    raw.startsWith("\\") -> Unit
                    raw.isEmpty() -> Unit
                    else -> closeHunk()
                }
            }
        }
        closeFile()
        return files
    }
}
