package com.pocketdesk.app

sealed interface Edit {
    data class Backspace(val count: Int) : Edit
    data class Insert(val text: String) : Edit
}

/**
 * Turns phone text-field states into PC edits. Only committed text is sent, so a
 * half-composed Bengali word never reaches the PC.
 */
class TextSync {
    private var sent = ""

    fun reset() {
        sent = ""
    }

    /** composingStart/End are null when the keyboard is not composing. */
    fun update(text: String, composingStart: Int?, composingEnd: Int?): List<Edit> {
        if (composingStart == null) return flush(text)
        if (composingEnd != text.length) return emptyList()
        val stable = text.substring(0, composingStart)
        // While composing only append; deletions wait for the commit.
        return if (stable.startsWith(sent)) flush(stable) else emptyList()
    }

    fun flush(text: String): List<Edit> {
        val clean = text.filter { !it.isISOControl() || it == '\n' || it == '\t' }
        val old = units(sent)
        val new = units(clean)
        var same = 0
        while (same < old.size && same < new.size && old[same] == new[same]) same++
        sent = clean

        val edits = mutableListOf<Edit>()
        if (old.size > same) edits.add(Edit.Backspace(old.size - same))
        val chunk = StringBuilder()
        for (unit in new.drop(same)) {
            if (chunk.isNotEmpty() && chunk.length + unit.length > 500) {
                edits.add(Edit.Insert(chunk.toString()))
                chunk.clear()
            }
            chunk.append(unit)
        }
        if (chunk.isNotEmpty()) edits.add(Edit.Insert(chunk.toString()))
        return edits
    }

    companion object {
        /**
         * One unit per expected Backspace: a code point, or a whole emoji sequence.
         * How Windows apps delete is not yet verified on a real PC.
         */
        fun units(text: String): List<String> {
            val result = mutableListOf<String>()
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val part = String(Character.toChars(cp))
                val last = result.lastOrNull()
                val joins = last != null && isEmoji(last.codePointAt(0)) && (
                    cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F ||
                        last.last() == '\u200D' ||
                        (isFlagLetter(cp) && isFlagLetter(last.codePointAt(0)) && last.length == 2)
                    )
                if (joins) result[result.lastIndex] = last + part else result.add(part)
                i += part.length
            }
            return result
        }

        private fun isEmoji(cp: Int) = cp >= 0x1F000 || cp in 0x2600..0x27BF
        private fun isFlagLetter(cp: Int) = cp in 0x1F1E6..0x1F1FF
    }
}
