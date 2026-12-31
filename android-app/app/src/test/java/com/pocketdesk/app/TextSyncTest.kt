package com.pocketdesk.app

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSyncTest {
    private fun insert(s: String) = Edit.Insert(s)

    @Test
    fun everyKeystrokeIsSentImmediately() {
        val sync = TextSync()
        assertEquals(listOf(insert("ব")), sync.flush("ব"))
        assertEquals(listOf(insert("া")), sync.flush("বা"))
        assertEquals(listOf(insert("ং")), sync.flush("বাং"))
        assertEquals(listOf(Edit.Backspace(1)), sync.flush("বা"))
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
