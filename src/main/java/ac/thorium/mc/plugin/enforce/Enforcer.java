package ac.thorium.mc.plugin.enforce;

import ac.thorium.mc.api.ThoriumApi;
import ac.thorium.mc.api.events.ThoriumPunishEvent;
import ac.thorium.mc.api.events.ThoriumPunishedEvent;
import ac.thorium.mc.plugin.compat.ErrorGate;
import ac.thorium.mc.plugin.config.NetworkSettings;
import ac.thorium.mc.plugin.config.PluginConfig;
import ac.thorium.mc.plugin.telemetry.Names;
import ac.thorium.mc.proto.Verdict;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.network.ConnectionManager;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;

public final class Enforcer implements Consumer<Verdict> {
    private final ErrorGate gate;
    private final StaffAlerts alerts;
    private final PluginConfig cfg;
    private final NetworkSettings settings;
    private final MuteCache mutes;
    private final Logger log;
    private final IdSet punishSeen = new IdSet(4096), punishedSeen = new IdSet(4096), vetoed = new IdSet(4096);
    private final IdSet announced = new IdSet(1024), pushedMutes = new IdSet(1024);

    static final String STAFF_NOTIFY = "&8[&cThorium&8] &f%issuer% &7%action% &f%player%&7: %reason%";
    static final String JOIN_BANNED = "&8[&cThorium&8] &f%player% &7tried to join while banned";

    public Enforcer(ErrorGate gate, StaffAlerts alerts, PluginConfig cfg, NetworkSettings settings, MuteCache mutes, Logger log) {
        this.gate = gate; this.alerts = alerts; this.cfg = cfg; this.settings = settings; this.mutes = mutes; this.log = log;
    }

    @Override
    public void accept(Verdict v) {
        Outcome o = EnforcementDecision.decide(v, cfg.enforce, !cfg.banCommand.isEmpty(), !cfg.unbanCommand.isEmpty());
        log.info(MessageFormat.consoleLine(v, o));
        if (o == Outcome.LOG_ONLY) return;
        MinecraftServer.getSchedulerManager().scheduleNextTick(() -> gate.run("enforce", () -> apply(v, o)));
    }

    private void apply(Verdict v, Outcome o) {
        String name = v.getPlayer().getUsername();
        ConnectionManager players = MinecraftServer.getConnectionManager();
        UUID id = Names.uuid(v.getPlayer().getUuid());
        long now = System.currentTimeMillis();
        String pid = key(v);

        if (v.getStaff()) {
            Component line = staffLine(v, o);
            if (line != null) for (Player staff : alerts.recipients(players.getOnlinePlayers())) staff.sendMessage(line);
        }

        if (o != Outcome.STAFF_ALERT) {
            ThoriumApi.Action action = action(v, o);
            if (action != null) {
                if (vetoed.contains(pid)) return;
                if (punishSeen.first(pid)) {
                    ThoriumPunishEvent event = new ThoriumPunishEvent(id, name, action, v.getReason(), v.getIssuer(), v.getExpiresAtMs());
                    EventDispatcher.call(event);
                    if (event.isCancelled()) { vetoed.first(pid); return; }
                }
            }
        }

        if (o == Outcome.UNBAN_COMMAND || o == Outcome.UNBAN_BUKKIT) {
            boolean ran = pushed(v, "unban", id, now);
            if (!ran && o == Outcome.UNBAN_COMMAND && (v.getPush() || pid.isEmpty())) ran = run(PunishCommands.expand(cfg.unbanCommand, name, id, v.getReason(), v.getIssuer(), 0, now));
            if (!ran && (v.getPush() || pid.isEmpty())) log.warning("Thorium: dashboard unbanned " + name + ", but Minestom has no ban list; set unban-command or punish-commands.unban to lift bans made by a ban command");
            punished(v, o, id, ran);
            return;
        }

        UUID lookup = id;
        Player target = lookup == null ? null : players.getOnlinePlayerByUuid(lookup);
        if (target == null) target = players.getOnlinePlayerByUsername(name);

        if (o == Outcome.MUTE) {
            UUID muteId = id != null ? id : target != null ? target.getUuid() : null;
            boolean ran = pushed(v, "mute", id, now);
            if (ran) pushedMutes.first(pid);
            boolean silent = ran || pushedMutes.contains(pid);
            if (muteId != null) mutes.mute(muteId, v.getExpiresAtMs(), v.getReason(), v.getIssuer(), silent);
            if (target != null && !silent) target.sendMessage(MessageFormat.format(settings.muteMessage(cfg.muteMessage), v, now));
            punished(v, o, id, muteId != null || ran);
            return;
        }
        if (o == Outcome.UNMUTE) {
            if (id != null) mutes.unmute(id);
            if (target != null) mutes.unmute(target.getUuid());
            boolean ran = pushed(v, "unmute", id, now);
            punished(v, o, id, id != null || target != null || ran);
            return;
        }
        if (o == Outcome.WARN_PLAYER) {
            if (target != null) {
                target.sendMessage(MessageFormat.format(settings.warnMessage(cfg.warnMessage), v, now));
                target.showTitle(Title.title(MessageFormat.legacy("&eWarning"), MessageFormat.legacy("&f" + v.getReason())));
            }
            boolean ran = pushed(v, "warn", id, now);
            punished(v, o, id, target != null || ran);
            return;
        }

        if (!v.getStaff()) {
            Component alertLine = MessageFormat.format(cfg.alertFormat, v);
            for (Player staff : alerts.recipients(players.getOnlinePlayers())) staff.sendMessage(alertLine);
        }
        if (o == Outcome.STAFF_ALERT) return;

        if (o == Outcome.BAN_COMMAND) {
            boolean ran = run(PunishCommands.expand(cfg.banCommand, name, id, v.getReason(), v.getIssuer(), v.getExpiresAtMs(), now, v.getAlertType()));
            punished(v, o, id, ran);
            return;
        }
        boolean ran = o == Outcome.BAN_BUKKIT ? pushed(v, v.getExpiresAtMs() > 0 ? "tempban" : "ban", id, now) : pushed(v, "kick", id, now);
        if (o == Outcome.BAN_BUKKIT && !ran && v.getExpiresAtMs() <= 0) log.warning("Thorium: ban for " + name + " only kicks: Minestom has no ban list, set ban-command or punish-commands.ban to persist bans");
        if (target == null) { punished(v, o, id, ran); return; }
        Player p = target;
        p.scheduleNextTick(e -> gate.run("enforce:player", () -> {
            switch (o) {
                case KICK -> p.kick(MessageFormat.format(settings.kickMessage(), v, System.currentTimeMillis()));
                case BAN_BUKKIT -> p.kick(banScreen(v));
                default -> { }
            }
            punished(v, o, id, true);
        }));
    }

    Component staffLine(Verdict v, Outcome o) {
        ThoriumApi.Action a = action(v, o);
        if (a == null) return null;
        String pid = key(v);
        if (v.getIssuer().isEmpty()) {
            if (a != ThoriumApi.Action.BAN && a != ThoriumApi.Action.TEMPBAN) return null;
            if (!pid.isEmpty() && !announced.first("join:" + pid)) return null;
            return MessageFormat.legacy(joinBannedLine(v.getPlayer().getUsername(), v.getReason()));
        }
        if (!announced.first(pid)) return null;
        return MessageFormat.format(STAFF_NOTIFY.replace("%action%", pastTense(a)), v);
    }

    static String joinBannedLine(String player, String reason) {
        String line = JOIN_BANNED.replace("%player%", player == null ? "" : player);
        return reason == null || reason.isEmpty() ? line : line + " (" + reason + ")";
    }

    static String pastTense(ThoriumApi.Action a) {
        return switch (a) {
            case BAN -> "banned";
            case TEMPBAN -> "temp-banned";
            case UNBAN -> "unbanned";
            case MUTE -> "muted";
            case UNMUTE -> "unmuted";
            case WARN -> "warned";
            case KICK -> "kicked";
        };
    }

    private Component banScreen(Verdict v) {
        long now = System.currentTimeMillis();
        String template = v.getExpiresAtMs() > 0 ? settings.tempbanMessage(cfg.tempbanMessage) : settings.banMessage(settings.kickMessage());
        return MessageFormat.format(template, v, now);
    }

    private boolean pushed(Verdict v, String action, UUID id, long now) {
        if (!v.getPush()) return false;
        if (v.getStaff() && v.getPunishmentId().isEmpty() && v.getExpiresAtMs() > 0) return false;
        if (action.equals("mute") && v.getExpiresAtMs() > 0) action = "tempmute";
        String template = cfg.punishTemplate(action);
        if (template.isEmpty()) return false;
        return run(PunishCommands.expand(template, v.getPlayer().getUsername(), id, v.getReason(), v.getIssuer(), v.getExpiresAtMs(), now));
    }

    private void punished(Verdict v, Outcome o, UUID id, boolean applied) {
        if (!applied || !punishedSeen.first(key(v))) return;
        ThoriumApi.Action action = action(v, o);
        if (action != null) EventDispatcher.call(new ThoriumPunishedEvent(id, v.getPlayer().getUsername(), action, v.getReason(), v.getIssuer(), v.getExpiresAtMs()));
    }

    static String key(Verdict v) { return java.util.HexFormat.of().formatHex(v.getPunishmentId().toByteArray()); }

    static ThoriumApi.Action action(Verdict v, Outcome o) {
        return switch (o) {
            case KICK -> ThoriumApi.Action.KICK;
            case BAN_BUKKIT, BAN_COMMAND -> v.getExpiresAtMs() > 0 ? ThoriumApi.Action.TEMPBAN : ThoriumApi.Action.BAN;
            case UNBAN_BUKKIT, UNBAN_COMMAND -> ThoriumApi.Action.UNBAN;
            case MUTE -> ThoriumApi.Action.MUTE;
            case UNMUTE -> ThoriumApi.Action.UNMUTE;
            case WARN_PLAYER -> ThoriumApi.Action.WARN;
            default -> null;
        };
    }

    private boolean run(String cmd) {
        if (cmd == null) { log.warning("Thorium: skipped a punish command: the player name is not a valid username"); return false; }
        MinecraftServer.getCommandManager().executeServerCommand(cmd);
        return true;
    }
}
