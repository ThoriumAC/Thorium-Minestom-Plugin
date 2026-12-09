package ac.thorium.mc.plugin.command;

import ac.thorium.mc.plugin.enforce.PunishCommands;
import ac.thorium.mc.plugin.telemetry.Names;
import ac.thorium.mc.proto.ModAction;
import ac.thorium.mc.proto.ModerationRequest;
import ac.thorium.mc.proto.ModerationResult;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.minestom.server.MinecraftServer;
import net.minestom.server.command.CommandManager;
import net.minestom.server.command.CommandSender;
import net.minestom.server.command.builder.Command;
import net.minestom.server.command.builder.arguments.ArgumentStringArray;
import net.minestom.server.command.builder.arguments.ArgumentType;
import net.minestom.server.command.builder.arguments.ArgumentWord;
import net.minestom.server.command.builder.suggestion.SuggestionEntry;
import net.minestom.server.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;

public abstract class ModerationCommand extends Command {
    public static final int MAX_REASON = 256;
    private static final String PREFIX = "&8[&cThorium&8] ";

    protected record Parsed(long durationMs, String reason, int page) {
        static Parsed of(long durationMs, String reason) { return new Parsed(durationMs, clamp(reason), 1); }
    }

    protected static final class UsageException extends Exception {
        UsageException(String message) { super(message); }
    }

    protected final ModerationClient client;
    private final String usage;
    private final boolean suggestDurations;

    protected ModerationCommand(String[] names, String node, String usage, boolean suggestDurations, BiPredicate<CommandSender, String> allowed, ModerationClient client) {
        super(names[0], Arrays.copyOfRange(names, 1, names.length));
        this.client = client; this.usage = usage; this.suggestDurations = suggestDurations;
        setCondition((sender, input) -> allowed.test(sender, node));
        ArgumentWord target = ArgumentType.Word("player");
        target.setSuggestionCallback((sender, ctx, suggestion) -> {
            for (Player p : MinecraftServer.getConnectionManager().getOnlinePlayers()) suggestion.addEntry(new SuggestionEntry(p.getUsername()));
        });
        ArgumentStringArray rest = ArgumentType.StringArray("args");
        rest.setSuggestionCallback((sender, ctx, suggestion) -> {
            if (!this.suggestDurations) return;
            String raw = ctx.getRaw(rest);
            if (raw != null && raw.contains(" ")) return;
            for (String d : DurationParser.PRESETS) if (d.startsWith(raw == null ? "" : raw.toLowerCase(Locale.ROOT))) suggestion.addEntry(new SuggestionEntry(d));
        });
        setDefaultExecutor((sender, ctx) -> reply(sender, "&7Usage: " + usage));
        addSyntax((sender, ctx) -> run(sender, ctx.get(target), List.of()), target);
        addSyntax((sender, ctx) -> run(sender, ctx.get(target), Arrays.asList(ctx.get(rest))), target, rest);
    }

    protected abstract ModAction action();

    protected abstract Parsed parse(List<String> args) throws UsageException;

    protected List<String> feedback(String target, ModerationResult result, Parsed parsed) {
        List<String> lines = new ArrayList<>(result.getLinesList());
        if (lines.isEmpty()) lines.add(result.getOk() ? "&aDone." : "&cThat did not work.");
        return lines;
    }

    private void run(CommandSender sender, String targetName, List<String> args) {
        Parsed parsed;
        try { parsed = parse(args); }
        catch (UsageException e) { reply(sender, "&c" + e.getMessage() + " &7Usage: " + usage); return; }
        Player online = MinecraftServer.getConnectionManager().getOnlinePlayerByUsername(targetName);
        if (online == null && !PunishCommands.validTarget(targetName)) { reply(sender, "&cThat is not a valid player name or UUID."); return; }
        ModerationRequest.Builder b = client.requestFor(sender).setAction(action()).setTargetName(targetName)
                .setDurationMs(parsed.durationMs()).setReason(parsed.reason());
        if (online != null) b.setTargetName(online.getUsername()).setTargetUuid(Names.bytes(online.getUuid()));
        client.send(b).whenComplete((result, error) -> {
            if (error != null || result == null) { reply(sender, "&cThorium did not respond."); return; }
            for (String line : feedback(online != null ? online.getUsername() : targetName, result, parsed)) reply(sender, line);
        });
    }

    protected static String clamp(String reason) {
        String r = reason == null ? "" : reason.trim();
        return r.length() > MAX_REASON ? r.substring(0, MAX_REASON) : r;
    }

    protected static String join(List<String> words, int from) { return String.join(" ", words.subList(Math.min(from, words.size()), words.size())); }

    protected static void reply(CommandSender to, String ampersandText) {
        to.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(ampersandText.startsWith("&8[") ? ampersandText : PREFIX + ampersandText));
    }

    public static final class Ban extends ModerationCommand {
        public Ban(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.ban", "/ban <player> [reason]", false, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_BAN; }
        @Override protected Parsed parse(List<String> a) { return Parsed.of(0, join(a, 0)); }
    }

    public static final class Tempban extends ModerationCommand {
        public Tempban(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.tempban", "/tempban <player> <duration> [reason]", true, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_TEMPBAN; }
        @Override protected Parsed parse(List<String> a) throws UsageException {
            long ms = a.isEmpty() ? DurationParser.INVALID : DurationParser.parse(a.get(0));
            if (ms <= 0) throw new UsageException("A duration like 30m, 1d2h or 1w is required (use /ban for permanent).");
            return Parsed.of(ms, join(a, 1));
        }
    }

    public static final class Unban extends ModerationCommand {
        public Unban(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.unban", "/unban <player> [reason]", false, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_UNBAN; }
        @Override protected Parsed parse(List<String> a) { return Parsed.of(0, join(a, 0)); }
    }

    public static final class Mute extends ModerationCommand {
        public Mute(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.mute", "/mute <player> [duration] [reason]", true, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_MUTE; }
        @Override protected Parsed parse(List<String> a) {
            long ms = a.isEmpty() ? DurationParser.INVALID : DurationParser.parse(a.get(0));
            return ms == DurationParser.INVALID ? Parsed.of(0, join(a, 0)) : Parsed.of(ms, join(a, 1));
        }
    }

    public static final class Unmute extends ModerationCommand {
        public Unmute(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.unmute", "/unmute <player> [reason]", false, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_UNMUTE; }
        @Override protected Parsed parse(List<String> a) { return Parsed.of(0, join(a, 0)); }
    }

    public static final class Warn extends ModerationCommand {
        public Warn(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.warn", "/warn <player> <reason>", false, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_WARN; }
        @Override protected Parsed parse(List<String> a) throws UsageException {
            if (a.isEmpty()) throw new UsageException("A warning needs a reason.");
            return Parsed.of(0, join(a, 0));
        }
    }

    public static final class Kick extends ModerationCommand {
        public Kick(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.kick", "/kick <player> [reason]", false, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_KICK; }
        @Override protected Parsed parse(List<String> a) { return Parsed.of(0, join(a, 0)); }
    }

    public static final class History extends ModerationCommand {
        public History(String[] names, BiPredicate<CommandSender, String> allowed, ModerationClient c) { super(names, "thorium.history", "/history <player> [page]", false, allowed, c); }
        @Override protected ModAction action() { return ModAction.MOD_ACTION_HISTORY; }
        @Override protected Parsed parse(List<String> a) throws UsageException {
            if (a.isEmpty()) return new Parsed(0, "", 1);
            if (a.size() > 1) throw new UsageException("Too many arguments.");
            try {
                int page = Integer.parseInt(a.get(0));
                if (page < 1) throw new NumberFormatException();
                return new Parsed(0, "", page);
            } catch (NumberFormatException e) { throw new UsageException("The page must be a number from 1."); }
        }
        @Override protected List<String> feedback(String target, ModerationResult result, Parsed parsed) {
            if (!result.getOk()) return super.feedback(target, result, parsed);
            String name = result.hasTarget() && !result.getTarget().getUsername().isEmpty() ? result.getTarget().getUsername() : target;
            return HistoryRenderer.reply(result.getLinesList(), name, result.getHistoryList(), parsed.page(), System.currentTimeMillis());
        }
    }

    public static List<ModerationCommand> registerAll(CommandManager manager, boolean takeOver, BiPredicate<CommandSender, String> allowed, ModerationClient client) {
        List<ModerationCommand> out = new ArrayList<>();
        for (String name : List.of("ban", "tempban", "unban", "mute", "unmute", "warn", "kick", "history")) {
            List<String> names = new ArrayList<>();
            if (takeOver && !manager.commandExists(name)) names.add(name);
            if (!manager.commandExists("t" + name)) names.add("t" + name);
            if (names.isEmpty()) continue;
            String[] n = names.toArray(String[]::new);
            ModerationCommand c = switch (name) {
                case "ban" -> new Ban(n, allowed, client);
                case "tempban" -> new Tempban(n, allowed, client);
                case "unban" -> new Unban(n, allowed, client);
                case "mute" -> new Mute(n, allowed, client);
                case "unmute" -> new Unmute(n, allowed, client);
                case "warn" -> new Warn(n, allowed, client);
                case "kick" -> new Kick(n, allowed, client);
                default -> new History(n, allowed, client);
            };
            manager.register(c);
            out.add(c);
        }
        return out;
    }
}
