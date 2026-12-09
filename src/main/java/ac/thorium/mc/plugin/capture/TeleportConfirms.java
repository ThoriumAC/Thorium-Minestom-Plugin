package ac.thorium.mc.plugin.capture;

import net.minestom.server.entity.Player;

public final class TeleportConfirms {
    public enum Kind {
        OUTSTANDING,
        REPLAY,
        STALE
    }

    private TeleportConfirms() {}

    public static Kind classify(Player p, int id) {
        int sent = p.getLastSentTeleportId();
        if (id != sent) return Kind.STALE;
        return p.getLastReceivedTeleportId() != sent ? Kind.OUTSTANDING : Kind.REPLAY;
    }
}
