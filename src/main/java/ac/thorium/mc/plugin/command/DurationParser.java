package ac.thorium.mc.plugin.command;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DurationParser {
    private DurationParser() {}

    public static final long PERMANENT = 0;
    public static final long INVALID = -1;
    public static final long MAX_MS = 3650L * 86_400_000L;
    public static final List<String> PRESETS = List.of("30m", "1h", "6h", "1d", "7d", "30d", "perm");

    private static final Pattern PART = Pattern.compile("(\\d{1,9})([smhdw])");

    public static long parse(String text) {
        if (text == null) return INVALID;
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return INVALID;
        if (s.equals("perm") || s.equals("permanent") || s.equals("forever")) return PERMANENT;
        Matcher m = PART.matcher(s);
        long total = 0;
        int end = 0;
        while (m.find()) {
            if (m.start() != end) return INVALID;
            end = m.end();
            total += Long.parseLong(m.group(1)) * unit(m.group(2).charAt(0));
            if (total > MAX_MS) total = MAX_MS;
        }
        if (end != s.length() || end == 0 || total == 0) return INVALID;
        return total;
    }

    public static boolean isDuration(String text) { return parse(text) != INVALID; }

    private static long unit(char c) {
        return switch (c) {
            case 's' -> 1_000L;
            case 'm' -> 60_000L;
            case 'h' -> 3_600_000L;
            case 'd' -> 86_400_000L;
            default -> 7 * 86_400_000L;
        };
    }

    public static String format(long ms) { return ms <= 0 ? "permanent" : join(ms, " "); }

    public static String compact(long ms) { return ms <= 0 ? "perm" : join(ms, ""); }

    private static String join(long ms, String sep) {
        long s = Math.max(1, (ms + 999) / 1000);
        long[] size = {604_800, 86_400, 3_600, 60, 1};
        char[] name = {'w', 'd', 'h', 'm', 's'};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < size.length; i++) {
            long n = s / size[i];
            if (n == 0) continue;
            s -= n * size[i];
            if (sb.length() > 0) sb.append(sep);
            sb.append(n).append(name[i]);
        }
        return sb.toString();
    }
}
