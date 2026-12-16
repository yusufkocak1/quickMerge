package com.quickmerge.app.data

import com.quickmerge.app.data.diff.UnifiedDiffParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnifiedDiffParserTest {

    private val sample = """
        diff --git a/src/App.kt b/src/App.kt
        index 1111111..2222222 100644
        --- a/src/App.kt
        +++ b/src/App.kt
        @@ -1,4 +1,5 @@ class App
         fun main() {
        -    println("hi")
        +    println("hello")
        +    println("world")
         }
         
        diff --git a/docs/new.md b/docs/new.md
        new file mode 100644
        --- /dev/null
        +++ b/docs/new.md
        @@ -0,0 +1,2 @@
        +# Title
        +Body
        diff --git a/old.txt b/old.txt
        deleted file mode 100644
        --- a/old.txt
        +++ /dev/null
        @@ -1 +0,0 @@
        -bye
    """.trimIndent()

    @Test
    fun parsesFilesHunksAndLineNumbers() {
        val files = UnifiedDiffParser.parse(sample)
        assertEquals(3, files.size)

        val app = files[0]
        assertEquals("src/App.kt", app.path)
        assertEquals(ChangeKind.MODIFIED, app.changeKind)
        assertEquals(2, app.added)
        assertEquals(1, app.removed)
        val lines = app.hunks.single().lines
        assertEquals(DiffLine(DiffLineType.REMOVED, 2, null, "    println(\"hi\")"), lines[1])
        assertEquals(DiffLine(DiffLineType.ADDED, null, 3, "    println(\"world\")"), lines[3])
        assertEquals(DiffLine(DiffLineType.CONTEXT, 3, 4, "}"), lines[4])

        assertNull(files[1].oldPath)
        assertEquals(ChangeKind.ADDED, files[1].changeKind)
        assertEquals(2, files[1].added)

        assertNull(files[2].newPath)
        assertEquals(ChangeKind.DELETED, files[2].changeKind)
        assertEquals(1, files[2].removed)
    }
}
