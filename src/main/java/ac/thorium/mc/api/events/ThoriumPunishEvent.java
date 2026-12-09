package ac.thorium.mc.api.events;

import ac.thorium.mc.api.ThoriumApi;
import net.minestom.server.event.trait.CancellableEvent;

import java.util.UUID;

public final class ThoriumPunishEvent implements CancellableEvent {
    private final UUID player;
    private final String username;
    private final ThoriumApi.Action action;
    private final String reason, issuer;
    private final long expiresAtMs;
    private boolean cancelled;

    public ThoriumPunishEvent(UUID player, String username, ThoriumApi.Action action, String reason, String issuer, long expiresAtMs) {
        this.player = player; this.username = username; this.action = action; this.reason = reason; this.issuer = issuer; this.expiresAtMs = expiresAtMs;
    }

    public UUID player() { return player; }
    public String username() { return username; }
    public ThoriumApi.Action action() { return action; }
    public String reason() { return reason; }
    public String issuer() { return issuer; }
    public long expiresAtMs() { return expiresAtMs; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
}
