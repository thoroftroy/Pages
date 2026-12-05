package dev.wonderdesk.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTest {
    @Test fun short_text_is_one_piece() {
        assertEquals(listOf("Hello there."), Speech.chunks("  Hello there. ", 500))
    }

    @Test fun long_text_splits_at_sentence_ends_and_keeps_every_word() {
        val text = (1..400).joinToString(" ") { "Sentence number $it is here." }
        val pieces = Speech.chunks(text, 1000)
        assertTrue(pieces.size > 1)
        assertTrue(pieces.all { it.length <= 1000 })
        assertTrue(pieces.dropLast(1).all { it.endsWith(".") })
        assertEquals(text.split(" ").size, pieces.sumOf { it.split(" ").size })
    }

    @Test fun text_without_spaces_is_cut_hard() {
        val pieces = Speech.chunks("x".repeat(2500), 1000)
        assertEquals(listOf(1000, 1000, 500), pieces.map { it.length })
    }
}
