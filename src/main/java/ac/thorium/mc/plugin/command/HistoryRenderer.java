package ac.thorium.mc.plugin.command;

import ac.thorium.mc.proto.HistoryEntry;
import ac.thorium.mc.proto.ModAction;

import java.util.ArrayList;
import java.util.List;

public final class HistoryRenderer {
    private HistoryRenderer() {}

    public static final int PER_PAGE = 8;

    public static int pages(int entries) { return Math.max(1, (entries + PER_PAGE - 1) / PER_PAGE); }

    public static List<String> render(String player, List<HistoryEntry> entries, int page, long nowMs) {
        int pages = pages(entries.size());
        int p = Math.max(1, Math.min(page, pages));
        List<String> out = new ArrayList<>();
        out.add("&8[&cThorium&8] &fHistory of &c" + player + " &7(page " + p + "/" + pages + ", " + entries.size() + " entries)");
        if (entries.isEmpty()) { out.add("&7Nothing on record."); return out; }
        int from = (p - 1) * PER_PAGE, to = Math.min(entries.size(), from + PER_PAGE);
        for (int i = from; i < to; i++) out.add(line(i + 1, entries.get(i), nowMs));
        if (p < pages) out.add("&7Next page: &f/history " + player + " " + (p + 1));
        return out;
    }

    public static List<String> reply(List<String> engineLines, String player, List<HistoryEntry> entries, int page, long nowMs) {
        if (entries.isEmpty() && engineLines != null && !engineLines.isEmpty()) return new ArrayList<>(engineLines);
        return render(player, entries, page, nowMs);
    }

    static String line(int n, HistoryEntry e, long nowMs) {
        StringBuilder sb = new StringBuilder("&8#").append(n).append(' ').append(color(e.getAction())).append('[').append(label(e.getAction())).append("] ");
        sb.append("&f").append(e.getReason().isEmpty() ? "no reason" : e.getReason());
        sb.append(" &7by &f").append(e.getIssuer().isEmpty() ? "?" : e.getIssuer());
        sb.append(" &8- &7").append(DurationParser.format(Math.max(0, nowMs - e.getAtMs()))).append(" ago");
        if (e.getExpiresAtMs() > 0) {
            long left = e.getExpiresAtMs() - nowMs;
            sb.append(left > 0 ? " &7(expires in " + DurationParser.format(left) + ")" : " &8(expired)");
        } else if (e.getAction() == ModAction.MOD_ACTION_BAN || e.getAction() == ModAction.MOD_ACTION_MUTE) {
            sb.append(" &7(permanent)");
        }
        if (e.getRevoked()) sb.append(" &8[lifted]");
        if (!e.getSourcePlugin().isEmpty()) sb.append(" &8via ").append(e.getSourcePlugin());
        else if (!e.getSource().isEmpty() && !e.getSource().equals("ingame")) sb.append(" &8via ").append(e.getSource());
        return sb.toString();
    }

    static String label(ModAction a) {
        String n = a.name();
        return n.startsWith("MOD_ACTION_") ? n.substring(11) : n;
    }

    static String color(ModAction a) {
        return switch (a) {
            case MOD_ACTION_BAN, MOD_ACTION_TEMPBAN -> "&c";
            case MOD_ACTION_MUTE -> "&6";
            case MOD_ACTION_WARN -> "&e";
            case MOD_ACTION_KICK -> "&d";
            case MOD_ACTION_UNBAN, MOD_ACTION_UNMUTE -> "&a";
            default -> "&7";
        };
    }
}
