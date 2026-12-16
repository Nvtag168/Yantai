package com.ren.yantai

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SafeStoreTest {
    @Test fun unreadableCannotOverwrite() {
        assertFalse(commitEdit(emptyList<String>(), false, { error("changed") }, { error("wrote") }))
    }

    @Test fun failedSaveKeepsOldList() {
        val old = mutableListOf("old")
        assertFalse(commitEdit(old, true, { it.add("new") }, { false }))
        assertEquals(listOf("old"), old)
    }

    @Test fun failedWritePreservesFile() {
        val file = File.createTempFile("snips", ".json")
        val tmp = JsonFiles.tmpOf(file)
        try {
            assertTrue(JsonFiles.write(file, "old"))
            assertTrue(JsonFiles.write(file, "old"))
            assertTrue(tmp.mkdir())
            assertFalse(JsonFiles.write(file, "new"))
            assertEquals("old", file.readText())
        } finally { tmp.delete(); file.delete() }
    }
}
