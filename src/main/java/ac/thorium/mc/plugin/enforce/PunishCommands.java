package ac.thorium.mc.plugin.enforce;

import ac.thorium.mc.plugin.command.DurationParser;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PunishCommands {
    private PunishCommands() {}

    private static final Pattern PLACEHOLDER = Pattern.compile("%(player|uuid|reason|issuer|duration_seconds|duration|check)%");
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern UUID_FORM = Pattern.compile("[0-9a-fA-F]{8}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{4}-?[0-9a-fA-F]{12}");
    /** U+2010 HYPHEN: a plain '-' would be read as a flag. */
    private static final String HYPHEN = "‐";

    public static boolean validUsername(String s) { return s != null && USERNAME.matcher(s).matches(); }

    public static boolean validTarget(String s) { return validUsername(s) || (s != null && UUID_FORM.matcher(s).matches()); }

    public static String expand(String template, String player, UUID uuid, String reason, String issuer, long expiresAtMs, long nowMs) {
        return expand(template, player, uuid, reason, issuer, expiresAtMs, nowMs, "");
    }

    public static String expand(String template, String player, UUID uuid, String reason, String issuer, long expiresAtMs, long nowMs, String check) {
        if (template.contains("%player%") && !validUsername(player)) return null;
        long remaining = expiresAtMs > 0 ? Math.max(1_000, expiresAtMs - nowMs) : 0;
        Matcher m = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String v = switch (m.group(1)) {
                case "player" -> player;
                case "uuid" -> uuid == null ? "" : uuid.toString();
                case "reason" -> sanitize(reason);
                case "issuer" -> issuer == null || issuer.isEmpty() ? "Thorium" : sanitize(issuer);
                case "check" -> sanitize(check);
                case "duration_seconds" -> String.valueOf(remaining / 1000);
                default -> DurationParser.compact(remaining);
            };
            m.appendReplacement(out, Matcher.quoteReplacement(v));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static String sanitize(String s) {
        if (s == null) return "";
        String t = s.replace('§', ' ').replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        if (t.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String w : t.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w.startsWith("-") ? HYPHEN + w.substring(1) : w);
        }
        return sb.toString();
    }
}
