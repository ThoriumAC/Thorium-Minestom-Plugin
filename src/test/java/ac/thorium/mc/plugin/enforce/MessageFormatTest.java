package ac.thorium.mc.plugin.enforce;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MessageFormatTest {
    private static final long NOW = 1_800_000_000_000L;

    @Test
    void fillsPunishmentPlaceholders() {
        String s = MessageFormat.punishment("%player% %reason% by %issuer% for %duration% until %expires%", "Steve", "fly", "Alex", NOW + 9_000_000, NOW);
        assertTrue(s.startsWith("Steve fly by Alex for 2h 30m until 20"), s);
        assertTrue(s.endsWith(" UTC"), s);
    }

    @Test
    void punishCommandTemplates() {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        assertEquals("tempban Steve 2h30m fly now -s 9000 " + id + " Alex",
                PunishCommands.expand("tempban %player% %duration% %reason% -s %duration_seconds% %uuid% %issuer%", "Steve", id, "fly\nnow", "Alex", NOW + 9_000_000, NOW));
        assertEquals("ban S perm 0", PunishCommands.expand("ban %player% %duration% %duration_seconds%", "S", id, "", "", 0, NOW));
    }

    @Test
    void punishCommandSanitisation() {
        UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
        assertEquals("kick Steve \u2010s fly \u2010-x c now Al",
                PunishCommands.expand("kick %player% %reason% %issuer%", "Steve", id, " -s  fly\t--x\u00a7c now\u0000", "Al", 0, NOW));
        assertEquals("ban Steve \u2010x Thorium", PunishCommands.expand("ban %player% %reason% %issuer%", "Steve", id, "-x", "", 0, NOW));
        assertEquals("say %uuid% a b", PunishCommands.expand("say %reason%", "S", id, "%uuid%\na\r\nb", "", 0, NOW));
        assertNull(PunishCommands.expand("ban %player%", "bad name; op x", id, "", "", 0, NOW));
        assertNull(PunishCommands.expand("ban %player%", "", id, "", "", 0, NOW));
        assertNull(PunishCommands.expand("ban %player%", "ThisNameIsWayTooLongForMc", id, "", "", 0, NOW));
        assertEquals("ban x", PunishCommands.expand("ban x", "bad name", id, "", "", 0, NOW));
        assertEquals("a b", PunishCommands.sanitize("  a\n\n b "));
    }

    @Test
    void targetValidation() {
        assertTrue(PunishCommands.validTarget("Steve_1"));
        assertTrue(PunishCommands.validTarget("11111111-1111-1111-1111-111111111111"));
        assertTrue(PunishCommands.validTarget("11111111111111111111111111111111"));
        assertFalse(PunishCommands.validTarget("Steve; op"));
        assertFalse(PunishCommands.validTarget("-s"));
        assertFalse(PunishCommands.validTarget(""));
    }

    @Test
    void idSetRemembersOnceAndIgnoresEmpty() {
        IdSet s = new IdSet(2);
        assertTrue(s.first("a")); assertFalse(s.first("a"));
        assertTrue(s.first("")); assertTrue(s.first(""));
        s.first("b"); s.first("c");
        assertTrue(s.first("a"));
    }
}
