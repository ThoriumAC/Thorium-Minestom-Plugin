package ac.thorium.mc.plugin.config;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class PluginConfig {
    public final String gatewayUrl;
    public final String serverToken;
    public final String serverName;
    public final int flushIntervalMs;
    public final boolean enforce;
    public final boolean mitigate;
    public final String banCommand;
    public final String unbanCommand;
    public final String alertFormat;
    public final String devSessionToken;
    public final int entityRadius;
    public final boolean takeOverCommands;
    public final Map<String, String> punishCommands;
    public final String muteMessage, tempbanMessage, warnMessage, offlineMessage, timeoutMessage;

    public final Set<String> muteBlockedCommands;

    public static final List<String> PUNISH_ACTIONS = List.of("ban", "tempban", "unban", "mute", "tempmute", "unmute", "warn", "kick");
    public static final String DEFAULT_MUTE_BLOCKED = "msg,tell,w,whisper,me,r,reply,m,pm,dm";

    private PluginConfig(Properties c) {
        String url = str(c, "gateway-url", "https://gateway.thorium.ac");
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        this.gatewayUrl = url;
        this.serverToken = str(c, "server-token", "");
        this.serverName = str(c, "server-name", "");
        this.flushIntervalMs = Math.max(25, Math.min(1000, num(c, "flush-interval-ms", 75)));
        this.enforce = bool(c, "enforce", true);
        this.mitigate = bool(c, "mitigate", true);
        this.banCommand = str(c, "ban-command", "");
        this.unbanCommand = str(c, "unban-command", "");
        this.alertFormat = c.getProperty("alert-format", "&8[&cThorium&8] &f%player% &7failed &e%check% &7(VL %vl%, %confidence%%)");
        this.devSessionToken = str(c, "dev.session-token", "");
        this.entityRadius = Math.max(4, Math.min(32, num(c, "entity-radius", 12)));
        this.takeOverCommands = !str(c, "commands.take-over", "always").equalsIgnoreCase("never");
        Map<String, String> pc = new LinkedHashMap<>();
        for (String a : PUNISH_ACTIONS) pc.put(a, str(c, "punish-commands." + a, ""));
        this.punishCommands = Map.copyOf(pc);
        this.muteBlockedCommands = parseCommandList(str(c, "mute-blocked-commands", DEFAULT_MUTE_BLOCKED));
        this.muteMessage = msg(c, "mute", NetworkSettings.DEFAULT_MUTE_MESSAGE);
        this.tempbanMessage = msg(c, "tempban", NetworkSettings.DEFAULT_TEMPBAN_MESSAGE);
        this.warnMessage = msg(c, "warn", NetworkSettings.DEFAULT_WARN_MESSAGE);
        this.offlineMessage = msg(c, "offline", "&cThorium is offline.");
        this.timeoutMessage = msg(c, "timeout", "&cThorium did not respond.");
    }

    private static String msg(Properties c, String k, String def) {
        String v = str(c, "messages." + k, "");
        return v.isEmpty() ? def : v;
    }

    static Set<String> parseCommandList(String csv) {
        Set<String> out = new LinkedHashSet<>();
        for (String part : csv.split(",")) {
            String n = part.trim().toLowerCase(Locale.ROOT);
            while (n.startsWith("/")) n = n.substring(1);
            if (!n.isEmpty()) out.add(n);
        }
        return Set.copyOf(out);
    }

    public boolean canPush() {
        if (!unbanCommand.isEmpty()) return true;
        for (String t : punishCommands.values()) if (!t.isEmpty()) return true;
        return false;
    }

    public String punishTemplate(String action) { return punishCommands.getOrDefault(action, ""); }

    public static PluginConfig from(Properties c) { return new PluginConfig(c); }

    private static String str(Properties c, String k, String def) { return c.getProperty(k, def).trim(); }

    private static boolean bool(Properties c, String k, boolean def) { return Boolean.parseBoolean(str(c, k, String.valueOf(def))); }

    private static int num(Properties c, String k, int def) {
        try { return Integer.parseInt(str(c, k, String.valueOf(def))); } catch (NumberFormatException e) { return def; }
    }

    public boolean isConfigured() { return !serverToken.isEmpty() || !devSessionToken.isEmpty(); }

    public boolean usesNetworkToken() { return serverToken.startsWith("org_"); }

    public boolean needsServerName() { return usesNetworkToken() && serverName.isEmpty(); }
    public boolean useBanCommand() { return !banCommand.isEmpty(); }
    public boolean useUnbanCommand() { return !unbanCommand.isEmpty(); }
}
