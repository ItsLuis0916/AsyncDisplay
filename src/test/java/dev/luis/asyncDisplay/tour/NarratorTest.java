package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NarratorTest {

    @Test
    void typesCharacterByCharacter() {
        Narrator narrator = new Narrator(List.of("Hello world"), 50);
        assertEquals("", narrator.text());
        narrator.tick(100, 1);
        assertEquals("He", narrator.text());
        narrator.tick(200, 1);
        assertEquals("Hello ", narrator.text());
    }

    @Test
    void countsOneWordAtATime() {
        Narrator narrator = new Narrator(List.of("one two three"), 10);
        int total = 0;
        for (int i = 0; i < 20; i++) {
            narrator.tick(10, 1);
            total += narrator.words();
        }
        assertEquals(3, total);
    }

    @Test
    void aClickSkipsTheTypingThenTurnsThePageThenEnds() {
        Narrator narrator = new Narrator(List.of("ab", "cd"), 100);
        narrator.tick(100, 1);
        assertFalse(narrator.waiting());
        narrator.click();
        assertEquals("ab", narrator.text());
        assertTrue(narrator.waiting());
        narrator.tick(5000, 1);
        assertEquals(0, narrator.page());
        narrator.click();
        assertEquals(1, narrator.page());
        assertEquals("", narrator.text());
        narrator.click();
        narrator.click();
        assertTrue(narrator.done());
    }

    @Test
    void fastModeShortensTheTyping() {
        Narrator slow = new Narrator(List.of("abcdefghij"), 100);
        Narrator fast = new Narrator(List.of("abcdefghij"), 100);
        slow.tick(300, 1);
        fast.tick(300, 3);
        assertEquals(3, slow.shown());
        assertEquals(9, fast.shown());
    }

    @Test
    void tagsDoNotCountAsCharacters() {
        Narrator narrator = new Narrator(List.of("<#FF0000>ab</#FF0000>"), 100);
        narrator.tick(100, 1);
        assertEquals(1, narrator.shown());
        narrator.tick(100, 1);
        assertEquals(2, narrator.shown());
    }

    @Test
    void noPagesIsAlreadyDone() {
        Narrator narrator = new Narrator(List.of(), 50);
        assertTrue(narrator.done());
        assertEquals("", narrator.text());
        assertEquals(0, narrator.words());
    }

    @Test
    void theUntypedRestIsPaddedWithSpacesSoTheBubbleKeepsItsSize() {
        Narrator narrator = new Narrator(java.util.List.of("Hello\nthere"), 40);
        String empty = narrator.padded();
        assertEquals(2, empty.split("\n", -1).length);
        assertTrue(empty.trim().isEmpty() || empty.replace("\n", "").isBlank());
        narrator.tick(200, 1);
        assertEquals("Hello\nthere", narrator.plainPage());
        assertTrue(narrator.padded().startsWith(narrator.text()));
    }
}
