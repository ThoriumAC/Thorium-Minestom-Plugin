package ac.thorium.mc.api;

import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface ThoriumApi {
    enum Action { BAN, TEMPBAN, UNBAN, MUTE, UNMUTE, WARN, KICK }

    record PunishRequest(Action action, UUID targetUuid, String targetName, long durationMs, String reason, String issuerName) {
        public PunishRequest {
            if (action == null) throw new IllegalArgumentException("action");
            if (targetUuid == null && (targetName == null || targetName.isBlank())) throw new IllegalArgumentException("a target uuid or name is required");
            reason = reason == null ? "" : reason;
            issuerName = issuerName == null || issuerName.isBlank() ? "API" : issuerName;
        }
        public static PunishRequest of(Action action, UUID target, long durationMs, String reason, String issuer) {
            return new PunishRequest(action, target, null, durationMs, reason, issuer);
        }
    }

    record Result(boolean ok, List<String> lines) {}

    record Entry(Action action, String reason, String issuer, long atMs, long expiresAtMs, boolean revoked, String source, String sourcePlugin) {}

    boolean isMuted(UUID player);

    OptionalLong muteExpiry(UUID player);

    CompletableFuture<Result> punish(PunishRequest request);

    CompletableFuture<Result> record(Action action, UUID targetUuid, String targetName, String reason, String issuerName,
                                     long expiresAtMs, String sourcePlugin, String externalId);

    CompletableFuture<List<Entry>> history(UUID player);
}
