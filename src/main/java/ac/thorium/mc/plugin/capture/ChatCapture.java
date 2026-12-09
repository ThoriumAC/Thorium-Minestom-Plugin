package ac.thorium.mc.plugin.capture;

import ac.thorium.mc.plugin.compat.ErrorGate;
import ac.thorium.mc.plugin.transport.ConnectionState;
import ac.thorium.mc.plugin.transport.EngineConnection;
import ac.thorium.mc.proto.Chat;
import ac.thorium.mc.proto.ChatLine;
import ac.thorium.mc.proto.UpStream;
import net.minestom.server.MinecraftServer;
import net.minestom.server.timer.Task;
import net.minestom.server.timer.TaskSchedule;

import java.util.ArrayList;
import java.util.List;
import java.util.Deque;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class ChatCapture {
    private static final int MAX_QUEUED = 5_000;
    private static final int MAX_PER_FRAME = 200;

    private final Supplier<EngineConnection> connection;
    private final ErrorGate gate;
    private final Deque<ChatLine> queue = new ConcurrentLinkedDeque<>();
    private final AtomicInteger size = new AtomicInteger();
    private Task timer;

    public ChatCapture(Supplier<EngineConnection> connection, ErrorGate gate) { this.connection = connection; this.gate = gate; }

    public void add(ChatLine line) {
        if (size.incrementAndGet() > MAX_QUEUED) { size.decrementAndGet(); return; }
        queue.add(line);
    }

    public int pending() { return size.get(); }

    public List<ChatLine> drain(int max) {
        List<ChatLine> out = new ArrayList<>();
        ChatLine l;
        while (out.size() < max && (l = queue.poll()) != null) out.add(l);
        size.addAndGet(-out.size());
        return out;
    }

    public void start() {
        timer = MinecraftServer.getSchedulerManager().buildTask(() -> gate.run("chat:flush", this::flush)).repeat(TaskSchedule.tick(20)).schedule();
    }

    public void stop() { if (timer != null) timer.cancel(); timer = null; queue.clear(); size.set(0); }

    void flush() {
        EngineConnection c = connection.get();
        if (c == null || c.state() != ConnectionState.READY) return;
        while (size.get() > 0) {
            List<ChatLine> batch = drain(MAX_PER_FRAME);
            if (batch.isEmpty()) return;
            if (!c.send(UpStream.newBuilder().setChat(Chat.newBuilder().addAllLines(batch)).build())) { requeue(batch); return; }
        }
    }

    void requeue(List<ChatLine> batch) {
        for (int i = batch.size() - 1; i >= 0; i--) queue.addFirst(batch.get(i));
        int over = size.addAndGet(batch.size()) - MAX_QUEUED;
        while (over-- > 0 && queue.pollLast() != null) size.decrementAndGet();
    }
}
