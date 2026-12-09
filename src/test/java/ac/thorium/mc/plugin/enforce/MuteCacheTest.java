package ac.thorium.mc.plugin.enforce;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class MuteCacheTest {
    private final AtomicLong now = new AtomicLong(1_000);
    private final MuteCache cache = new MuteCache(now::get);
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();

    @Test
    void permanentMuteHasZeroExpiry() {
        cache.mute(a, 0, "spam", "Alex");
        now.set(Long.MAX_VALUE / 2);
        assertTrue(cache.isMuted(a));
        assertEquals(0, cache.expiry(a).getAsLong());
        assertEquals("spam", cache.get(a).orElseThrow().reason());
        assertFalse(cache.isMuted(b));
        assertTrue(cache.expiry(b).isEmpty());
    }

    @Test
    void expiresLazilyAndIsRemoved() {
        cache.mute(a, 5_000, "r", "i");
        assertTrue(cache.isMuted(a));
        now.set(4_999);
        assertTrue(cache.isMuted(a));
        now.set(5_000);
        assertFalse(cache.isMuted(a));
        assertEquals(0, cache.size());
    }

    @Test
    void unmuteAndForgetClear() {
        cache.mute(a, 0, "", "");
        cache.mute(b, 0, "", "");
        cache.unmute(a);
        cache.forget(b);
        assertFalse(cache.isMuted(a));
        assertFalse(cache.isMuted(b));
        assertFalse(cache.isMuted(null));
    }

    @Test
    void newMuteReplacesTheOld() {
        cache.mute(a, 2_000, "old", "x");
        cache.mute(a, 0, "new", "y");
        assertEquals("new", cache.get(a).orElseThrow().reason());
        assertEquals(0, cache.expiry(a).getAsLong());
    }

    @Test
    void silentFlagIsKeptPerMute() {
        MuteCache c = new MuteCache();
        UUID id = UUID.randomUUID();
        c.mute(id, 0, "spam", "Mod", true);
        assertTrue(c.get(id).orElseThrow().silent());
        c.mute(id, 0, "spam", "Mod");
        assertFalse(c.get(id).orElseThrow().silent());
    }
}
