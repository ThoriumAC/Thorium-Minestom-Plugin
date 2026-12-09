package ac.thorium.mc.plugin.command;

import ac.thorium.mc.plugin.config.PluginConfig;
import ac.thorium.mc.plugin.telemetry.Telemetry;
import ac.thorium.mc.plugin.transport.ConnectionState;
import ac.thorium.mc.plugin.transport.EngineConnection;
import ac.thorium.mc.proto.ModerationRequest;
import ac.thorium.mc.proto.ModerationResult;
import ac.thorium.mc.proto.UpStream;
import net.minestom.server.command.CommandSender;
import net.minestom.server.entity.Player;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class ModerationClient {
    private final Supplier<EngineConnection> connection;
    private final Supplier<Telemetry> telemetry;
    private final Supplier<PluginConfig> config;
    private final PendingRequests pending;

    public ModerationClient(Supplier<EngineConnection> connection, Supplier<Telemetry> telemetry, Supplier<PluginConfig> config, PendingRequests pending) {
        this.connection = connection; this.telemetry = telemetry; this.config = config; this.pending = pending;
    }

    public ModerationRequest.Builder requestFor(CommandSender sender) {
        ModerationRequest.Builder b = ModerationRequest.newBuilder();
        if (sender instanceof Player p) {
            Telemetry t = telemetry.get();
            b.setIssuerName(p.getUsername());
            if (t != null) b.setIssuer(t.ref(p));
        } else {
            b.setIssuerName("Console");
        }
        return b;
    }

    public boolean online() {
        EngineConnection c = connection.get();
        return c != null && c.state() == ConnectionState.READY;
    }

    public CompletableFuture<ModerationResult> send(ModerationRequest.Builder request) {
        EngineConnection c = connection.get();
        if (c == null || c.state() != ConnectionState.READY) return CompletableFuture.completedFuture(PendingRequests.failed(0, config.get().offlineMessage));
        long id = pending.nextId();
        CompletableFuture<ModerationResult> f = pending.await(id);
        request.setRequestId(id);
        if (!c.send(UpStream.newBuilder().setModeration(request).build())) {
            pending.cancel(id);
            return CompletableFuture.completedFuture(PendingRequests.failed(id, config.get().offlineMessage));
        }
        return f;
    }

    public boolean complete(ModerationResult r) { return pending.complete(r); }
}
