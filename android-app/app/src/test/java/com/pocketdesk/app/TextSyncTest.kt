package com.pocketdesk.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSyncTest {
    private fun insert(s: String) = Edit.Insert(s)

    @Test
    fun composingTextIsHeldUntilCommit() {
        val sync = TextSync()
        assertEquals(emptyList<Edit>(), sync.update("বাং", 0, 3))
        assertEquals(listOf(insert("বাংলা ")), sync.update("বাংলা ", null, null))
        assertEquals(emptyList<Edit>(), sync.update("বাংলা ভা", 6, 8))
    }

    @Test
    fun autocorrectReplacesOnlyTheChangedTail() {
        val sync = TextSync()
        sync.flush("teh")
        assertEquals(listOf(Edit.Backspace(2), insert("he")), sync.flush("the"))
    }

    @Test
    fun emojiSequencesAreOneUnit() {
        assertEquals(listOf("a", "👨‍👩‍👧", "🇧🇩", "👍🏽"), TextSync.units("a👨‍👩‍👧🇧🇩👍🏽"))
    }

    @Test
    fun bengaliConjunctIsDeletedByCodePoint() {
        val sync = TextSync()
        sync.flush("ক্ষ")
        assertEquals(listOf(Edit.Backspace(3)), sync.flush(""))
    }

    @Test
    fun longTextIsSplitWithoutBreakingEmoji() {
        val edits = TextSync().flush("a" + "😀".repeat(400))
        assertEquals(2, edits.size)
        assertEquals(499, (edits[0] as Edit.Insert).text.length)
    }
}
