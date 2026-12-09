package ac.thorium.mc.plugin.command;

import ac.thorium.mc.proto.ModerationResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PendingRequestsTest {
    private final ScheduledExecutorService sched = Executors.newSingleThreadScheduledExecutor();

    @AfterEach
    void down() { sched.shutdownNow(); }

    @Test
    void completesWithTheEnginesReply() throws Exception {
        PendingRequests p = new PendingRequests(sched, 5_000, () -> "timeout");
        long id = p.nextId();
        CompletableFuture<ModerationResult> f = p.await(id);
        assertEquals(1, p.size());
        assertTrue(p.complete(ModerationResult.newBuilder().setRequestId(id).setOk(true).addLines("done").build()));
        ModerationResult r = f.get(1, TimeUnit.SECONDS);
        assertTrue(r.getOk());
        assertEquals(0, p.size());
        assertFalse(p.complete(ModerationResult.newBuilder().setRequestId(id).build()), "a duplicate reply is ignored");
    }

    @Test
    void timesOutWithAFailedResult() throws Exception {
        PendingRequests p = new PendingRequests(sched, 40, () -> "&cThorium did not respond.");
        long id = p.nextId();
        ModerationResult r = p.await(id).get(2, TimeUnit.SECONDS);
        assertFalse(r.getOk());
        assertEquals("&cThorium did not respond.", r.getLines(0));
        assertEquals(id, r.getRequestId());
        assertEquals(0, p.size());
        assertFalse(p.complete(ModerationResult.newBuilder().setRequestId(id).setOk(true).build()), "a late reply is dropped");
    }

    @Test
    void idsAreUniqueAndCancelForgets() {
        PendingRequests p = new PendingRequests(sched, 5_000, () -> "t");
        long a = p.nextId(), b = p.nextId();
        assertNotEquals(a, b);
        assertTrue(a > 0 && b > 0, "0 means no reply is wanted");
        p.await(a);
        p.cancel(a);
        assertEquals(0, p.size());
    }
}
