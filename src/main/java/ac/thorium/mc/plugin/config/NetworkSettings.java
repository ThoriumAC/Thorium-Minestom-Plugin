package ac.thorium.mc.plugin.config;

import ac.thorium.mc.proto.NetworkConfig;

public final class NetworkSettings {
    private volatile NetworkConfig current;

    public void apply(NetworkConfig c) { current = c; }

    public boolean sendIps() { NetworkConfig c = current; return c != null && c.getSendIps(); }

    public boolean advancedAnalytics() { NetworkConfig c = current; return c != null && c.getAdvancedAnalytics(); }

    public boolean reportsEnabled() { NetworkConfig c = current; return c != null && c.getReportsEnabled(); }

    public static final String DEFAULT_KICK_MESSAGE = "&cKicked by Thorium anti-cheat\n&7%reason%";

    public String kickMessage() { NetworkConfig c = current; return c == null || c.getKickMessage().isEmpty() ? DEFAULT_KICK_MESSAGE : c.getKickMessage(); }

    public String banMessage(String fallback) { NetworkConfig c = current; return c == null || c.getBanMessage().isEmpty() ? fallback : c.getBanMessage(); }

    public static final String DEFAULT_MUTE_MESSAGE = "&cYou are muted.\n&7%reason%";
    public static final String DEFAULT_TEMPBAN_MESSAGE = "&cDetected by Thorium Anti-Cheat\n&7%reason%\n&7Expires: %expires%";
    public static final String DEFAULT_WARN_MESSAGE = "&eWarning: &f%reason%";

    public boolean storeChat() { NetworkConfig c = current; return c != null && c.getStoreChat(); }

    public String muteMessage(String local) { NetworkConfig c = current; return c == null || c.getMuteMessage().isEmpty() ? local : c.getMuteMessage(); }

    public String warnMessage(String local) { NetworkConfig c = current; return c == null || c.getWarnMessage().isEmpty() ? local : c.getWarnMessage(); }

    public String tempbanMessage(String local) {
        NetworkConfig c = current;
        if (c == null) return local;
        if (!c.getTempbanMessage().isEmpty()) return c.getTempbanMessage();
        if (!c.getBanMessage().isEmpty()) return c.getBanMessage() + "\n&7Expires: %expires%";
        return local;
    }
}
