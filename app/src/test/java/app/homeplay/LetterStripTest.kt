package app.homeplay

import app.homeplay.ui.letterStarts
import org.junit.Assert.assertEquals
import org.junit.Test

class LetterStripTest {
    @Test fun followsAListThatIgnoresThe() {
        val list = listOf("ABBA", "The Beatles", "Blur", "The Cure", "Daft Punk")
        assertEquals(listOf('A' to 0, 'B' to 1, 'C' to 3, 'D' to 4), letterStarts(list))
    }

    @Test fun followsAListThatDoesNot() {
        val list = listOf("ABBA", "Blur", "Daft Punk", "Tame Impala", "The Beatles", "The Cure", "Underworld")
        assertEquals(listOf('A' to 0, 'B' to 1, 'D' to 2, 'T' to 3, 'U' to 6), letterStarts(list))
    }

    @Test fun numbersAndAccents() {
        assertEquals(listOf('#' to 0, 'E' to 1, 'S' to 2), letterStarts(listOf("2Pac", "Édith Piaf", "Sigur Rós")))
    }
}
