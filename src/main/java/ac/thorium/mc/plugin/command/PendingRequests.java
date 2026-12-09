package ac.thorium.mc.plugin.command;

import ac.thorium.mc.proto.ModerationResult;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

public final class PendingRequests {
    public static final long TIMEOUT_MS = 10_000;

    private record Entry(CompletableFuture<ModerationResult> future, ScheduledFuture<?> timer) {}

    private final Map<Long, Entry> pending = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();
    private final ScheduledExecutorService scheduler;
    private final long timeoutMs;
    private final Supplier<String> timeoutLine;

    public PendingRequests(ScheduledExecutorService scheduler, long timeoutMs, Supplier<String> timeoutLine) {
        this.scheduler = scheduler; this.timeoutMs = timeoutMs; this.timeoutLine = timeoutLine;
    }

    public long nextId() { return ids.incrementAndGet(); }

    public CompletableFuture<ModerationResult> await(long id) {
        CompletableFuture<ModerationResult> f = new CompletableFuture<>();
        ScheduledFuture<?> t = scheduler.schedule(() -> {
            Entry e = pending.remove(id);
            if (e != null) e.future().complete(failed(id, timeoutLine.get()));
        }, timeoutMs, TimeUnit.MILLISECONDS);
        pending.put(id, new Entry(f, t));
        return f;
    }

    public boolean complete(ModerationResult r) {
        Entry e = pending.remove(r.getRequestId());
        if (e == null) return false;
        e.timer().cancel(false);
        e.future().complete(r);
        return true;
    }

    public void cancel(long id) {
        Entry e = pending.remove(id);
        if (e != null) e.timer().cancel(false);
    }

    public int size() { return pending.size(); }

    public static ModerationResult failed(long id, String line) {
        return ModerationResult.newBuilder().setRequestId(id).setOk(false).addAllLines(List.of(line)).build();
    }
}
