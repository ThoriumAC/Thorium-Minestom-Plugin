package ac.thorium.mc.plugin.enforce;

import ac.thorium.mc.plugin.command.DurationParser;
import ac.thorium.mc.proto.Verdict;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class MessageFormat {
    private MessageFormat() {}

    public static String actionName(Verdict v) {
        String n = v.getAction().name();
        return n.startsWith("ACTION_") ? n.substring(7) : n;
    }

    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);

    public static Component format(String template, Verdict v) { return format(template, v, System.currentTimeMillis()); }

    public static Component format(String template, Verdict v, long nowMs) {
        String s = template == null ? "" : template;
        s = punishment(s, v.getPlayer().getUsername(), v.getReason(), v.getIssuer(), v.getExpiresAtMs(), nowMs);
        s = s.replace("%player%", v.getPlayer().getUsername())
             .replace("%check%", v.getAlertType())
             .replace("%vl%", String.valueOf(Math.round(v.getVl())))
             .replace("%confidence%", String.valueOf(Math.round(v.getConfidence() * 100)))
             .replace("%reason%", v.getReason())
             .replace("%action%", actionName(v).toLowerCase(Locale.ROOT));
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }

    public static String punishment(String template, String player, String reason, String issuer, long expiresAtMs, long nowMs) {
        String duration = expiresAtMs > 0 ? DurationParser.format(Math.max(1_000, expiresAtMs - nowMs)) : "permanent";
        String expires = expiresAtMs > 0 ? UTC.format(Instant.ofEpochMilli(expiresAtMs)) : "never";
        return (template == null ? "" : template)
                .replace("%player%", player == null ? "" : player)
                .replace("%reason%", reason == null ? "" : reason)
                .replace("%issuer%", issuer == null || issuer.isEmpty() ? "Thorium" : issuer)
                .replace("%duration%", duration)
                .replace("%expires%", expires);
    }

    public static Component legacy(String text) { return LegacyComponentSerializer.legacyAmpersand().deserialize(text); }

    public static String consoleLine(Verdict v, Outcome o) {
        return String.format(Locale.ROOT, "[Thorium] %s %s %s conf=%.2f vl=%.1f shadow=%s -> %s",
                actionName(v), v.getAlertType(), v.getPlayer().getUsername(), v.getConfidence(), v.getVl(), v.getShadow(), o);
    }
}
