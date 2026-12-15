package dev.luis.asyncDisplay.tour;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NarratorTest {

    @Test
    void typesCharacterByCharacter() {
        Narrator narrator = new Narrator(List.of("Hello world"), 50, 0);
        assertEquals("", narrator.text());
        narrator.tick(100, 1);
        assertEquals("He", narrator.text());
        narrator.tick(200, 1);
        assertEquals("Hello ", narrator.text());
    }

    @Test
    void countsOneWordAtATime() {
        Narrator narrator = new Narrator(List.of("one two three"), 10, 0);
        int total = 0;
        for (int i = 0; i < 20; i++) {
            narrator.tick(10, 1);
            total += narrator.words();
        }
        assertEquals(3, total);
    }

    @Test
    void movesThroughPagesAndFinishes() {
        Narrator narrator = new Narrator(List.of("ab", "cd"), 100, 300);
        narrator.tick(200, 1);
        assertEquals(0, narrator.page());
        assertFalse(narrator.done());
        narrator.tick(300, 1);
        assertEquals(1, narrator.page());
        assertEquals("", narrator.text());
        narrator.tick(500, 1);
        assertTrue(narrator.done());
        assertEquals("cd", narrator.text());
    }

    @Test
    void fastModeShortensTheTyping() {
        Narrator slow = new Narrator(List.of("abcdefghij"), 100, 0);
        Narrator fast = new Narrator(List.of("abcdefghij"), 100, 0);
        slow.tick(300, 1);
        fast.tick(300, 3);
        assertEquals(3, slow.shown());
        assertEquals(9, fast.shown());
    }

    @Test
    void tagsDoNotCountAsCharacters() {
        Narrator narrator = new Narrator(List.of("<#FF0000>ab</#FF0000>"), 100, 0);
        narrator.tick(100, 1);
        assertEquals(1, narrator.shown());
        narrator.tick(100, 1);
        assertTrue(narrator.done());
    }

    @Test
    void noPagesIsAlreadyDone() {
        Narrator narrator = new Narrator(List.of(), 50, 0);
        assertTrue(narrator.done());
        assertEquals("", narrator.text());
        assertEquals(0, narrator.words());
    }

    @Test
    void theUntypedRestIsPaddedInTheBubbleColourSoTheBubbleKeepsItsSize() {
        Narrator narrator = new Narrator(java.util.List.of("Hello there"), 40, 0);
        String empty = narrator.padded("#16212B");
        assertTrue(empty.endsWith("<#16212B>Hello there"));
        narrator.tick(200, 1);
        String typed = narrator.padded("#16212B");
        assertTrue(typed.endsWith("<#16212B>" + "Hello there".substring(narrator.shown())));
        assertEquals("Hello there", narrator.plainPage());
    }
}
