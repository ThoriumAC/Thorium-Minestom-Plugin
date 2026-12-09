package ac.thorium.mc.plugin.command;

import org.junit.jupiter.api.Test;

import static ac.thorium.mc.plugin.command.DurationParser.*;
import static org.junit.jupiter.api.Assertions.*;

class DurationParserTest {
    @Test
    void parsesUnitsAndCombinations() {
        assertEquals(30 * 60_000L, parse("30m"));
        assertEquals(86_400_000L + 2 * 3_600_000L, parse("1d2h"));
        assertEquals(7 * 86_400_000L, parse("1w"));
        assertEquals(45_000L, parse("45S"));
        assertEquals(90 * 60_000L, parse(" 1h30m "));
    }

    @Test
    void permanentWords() {
        assertEquals(PERMANENT, parse("perm"));
        assertEquals(PERMANENT, parse("Permanent"));
        assertEquals(PERMANENT, parse("forever"));
    }

    @Test
    void rejectsGarbage() {
        for (String s : new String[]{null, "", "  ", "30", "m", "1x", "1h 30m", "h1", "-5m", "0m", "1d,2h", "spamming"}) assertEquals(INVALID, parse(s), String.valueOf(s));
        assertFalse(isDuration("hello"));
        assertTrue(isDuration("5m"));
    }

    @Test
    void clampsHugeValues() {
        assertEquals(MAX_MS, parse("999999999w"));
    }

    @Test
    void formatsBothWays() {
        assertEquals("2h 30m", format(150 * 60_000L));
        assertEquals("2h30m", compact(150 * 60_000L));
        assertEquals("1w 1d", format(8 * 86_400_000L));
        assertEquals("permanent", format(0));
        assertEquals("perm", compact(0));
        assertEquals("1s", format(1));
        assertEquals(parse("1d2h30m"), parse(compact(parse("1d2h30m"))));
    }
}
