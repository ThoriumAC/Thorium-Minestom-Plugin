package ac.thorium.mc.plugin.command;

import ac.thorium.mc.api.ThoriumApi;
import ac.thorium.mc.plugin.enforce.MuteCache;
import ac.thorium.mc.plugin.telemetry.Names;
import ac.thorium.mc.proto.HistoryEntry;
import ac.thorium.mc.proto.ModAction;
import ac.thorium.mc.proto.ModerationRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class ModerationApi implements ThoriumApi {
    private final ModerationClient client;
    private final MuteCache mutes;

    public ModerationApi(ModerationClient client, MuteCache mutes) { this.client = client; this.mutes = mutes; }

    @Override public boolean isMuted(UUID player) { return mutes.isMuted(player); }

    @Override public OptionalLong muteExpiry(UUID player) { return mutes.expiry(player); }

    @Override public CompletableFuture<Result> punish(PunishRequest r) {
        ModerationRequest.Builder b = base(r.action(), r.targetUuid(), r.targetName(), r.reason(), r.issuerName());
        b.setDurationMs(r.action() == Action.TEMPBAN || r.action() == Action.MUTE ? Math.max(0, r.durationMs()) : 0);
        return client.send(b).thenApply(res -> new Result(res.getOk(), List.copyOf(res.getLinesList())));
    }

    @Override public CompletableFuture<Result> record(Action action, UUID targetUuid, String targetName, String reason, String issuerName,
                                                     long expiresAtMs, String sourcePlugin, String externalId) {
        PunishRequest checked = new PunishRequest(action, targetUuid, targetName, 0, reason, issuerName);
        ModerationRequest.Builder b = base(action, checked.targetUuid(), checked.targetName(), checked.reason(), checked.issuerName())
                .setRecordOnly(true).setExpiresAtMs(Math.max(0, expiresAtMs))
                .setSourcePlugin(sourcePlugin == null ? "" : sourcePlugin).setExternalId(externalId == null ? "" : externalId);
        return client.send(b).thenApply(res -> new Result(res.getOk(), List.copyOf(res.getLinesList())));
    }

    @Override public CompletableFuture<List<Entry>> history(UUID player) {
        ModerationRequest.Builder b = ModerationRequest.newBuilder().setIssuerName("API").setAction(ModAction.MOD_ACTION_HISTORY).setTargetUuid(Names.bytes(player));
        return client.send(b).thenApply(res -> {
            if (!res.getOk()) throw new IllegalStateException(res.getLinesCount() == 0 ? "history unavailable" : res.getLines(0));
            List<Entry> out = new ArrayList<>();
            for (HistoryEntry e : res.getHistoryList()) {
                Action a = action(e.getAction());
                if (a != null) out.add(new Entry(a, e.getReason(), e.getIssuer(), e.getAtMs(), e.getExpiresAtMs(), e.getRevoked(), e.getSource(), e.getSourcePlugin()));
            }
            return out;
        });
    }

    private ModerationRequest.Builder base(Action action, UUID uuid, String name, String reason, String issuer) {
        ModerationRequest.Builder b = ModerationRequest.newBuilder().setIssuerName(issuer).setAction(wire(action)).setReason(reason);
        if (uuid != null) b.setTargetUuid(Names.bytes(uuid));
        if (name != null) b.setTargetName(name);
        return b;
    }

    static ModAction wire(Action a) {
        return switch (a) {
            case BAN -> ModAction.MOD_ACTION_BAN;
            case TEMPBAN -> ModAction.MOD_ACTION_TEMPBAN;
            case UNBAN -> ModAction.MOD_ACTION_UNBAN;
            case MUTE -> ModAction.MOD_ACTION_MUTE;
            case UNMUTE -> ModAction.MOD_ACTION_UNMUTE;
            case WARN -> ModAction.MOD_ACTION_WARN;
            case KICK -> ModAction.MOD_ACTION_KICK;
        };
    }

    static Action action(ModAction a) {
        return switch (a) {
            case MOD_ACTION_BAN -> Action.BAN;
            case MOD_ACTION_TEMPBAN -> Action.TEMPBAN;
            case MOD_ACTION_UNBAN -> Action.UNBAN;
            case MOD_ACTION_MUTE -> Action.MUTE;
            case MOD_ACTION_UNMUTE -> Action.UNMUTE;
            case MOD_ACTION_WARN -> Action.WARN;
            case MOD_ACTION_KICK -> Action.KICK;
            default -> null;
        };
    }
}
