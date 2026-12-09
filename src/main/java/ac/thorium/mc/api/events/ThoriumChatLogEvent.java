package ac.thorium.mc.api.events;

import net.minestom.server.entity.Player;
import net.minestom.server.event.trait.CancellableEvent;

public final class ThoriumChatLogEvent implements CancellableEvent {
    private final Player player;
    private final boolean cancelledByThorium, cancelledByOther;
    private String message;
    private boolean cancelled;

    public ThoriumChatLogEvent(Player player, String message, boolean cancelledByThorium, boolean cancelledByOther) {
        this.player = player; this.message = message; this.cancelledByThorium = cancelledByThorium; this.cancelledByOther = cancelledByOther;
    }

    public Player player() { return player; }
    public String message() { return message; }
    public void setMessage(String message) { this.message = message == null ? "" : message; }
    public boolean cancelledByThorium() { return cancelledByThorium; }
    public boolean cancelledByOther() { return cancelledByOther; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }
}
